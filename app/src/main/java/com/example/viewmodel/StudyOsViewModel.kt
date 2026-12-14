package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.StudyAiEngine
import com.example.ai.SyllabusAttachmentInput
import com.example.ai.SyllabusFileReader
import com.example.data.model.AcademicTest
import com.example.data.model.ChapterDifficulty
import com.example.data.model.DraftChapter
import com.example.data.model.DraftSubject
import com.example.data.model.DraftTopic
import com.example.data.model.ExamCategory
import com.example.data.model.RoadmapPhase
import com.example.data.model.SleepLog
import com.example.data.model.StudentProfile
import com.example.data.model.StudyDates
import com.example.data.model.StudyIdGen
import com.example.data.model.StudySession
import com.example.data.model.SyllabusChapter
import com.example.data.model.SyllabusExtractionPreview
import com.example.data.model.SyllabusSubject
import com.example.data.model.SyllabusTopic
import com.example.data.model.TaskStatus
import com.example.data.model.TestQuestionItem
import com.example.data.model.TestType
import com.example.data.model.TimetableTask
import com.example.data.model.TopicStatus
import com.example.data.model.WeeklyPlanAndReport
import com.example.data.repository.StudyRepository
import com.example.service.PersistedCountdownState
import com.example.service.PersistedStopwatchState
import com.example.service.ReminderScheduleStatus
import com.example.service.StudyNotificationHelper
import com.example.service.StudyReminderScheduler
import com.example.service.StudyTimerService
import com.example.service.TimerPersistenceStore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val VM_TAG = "StudyOsViewModel"

sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Success<T>(val data: T) : LoadState<T>
    data class Error(val message: String) : LoadState<Nothing>
}

sealed interface AiActionState {
    data object Idle : AiActionState
    data class Busy(val statusLabel: String) : AiActionState
    data class Error(val message: String) : AiActionState
    data class Message(val text: String) : AiActionState
}

data class TimerUiSnapshot(
    val stopwatch: PersistedStopwatchState = PersistedStopwatchState(),
    val stopwatchElapsedMs: Long = 0L,
    val countdown: PersistedCountdownState = PersistedCountdownState(),
    val countdownRemainingMs: Long = 25 * 60_000L
)

class StudyOsViewModel(
    private val repository: StudyRepository,
    private val aiEngine: StudyAiEngine,
    private val timerStore: TimerPersistenceStore,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    private fun <T> Flow<T>.toLoadState(label: String): StateFlow<LoadState<T>> =
        this.map<T, LoadState<T>> { LoadState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(VM_TAG, "Error observing $label", root)
                emit(LoadState.Error(root.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = LoadState.Loading
            )

    val profileState: StateFlow<LoadState<StudentProfile?>> =
        repository.observeProfile(currentUserId).toLoadState("profile")

    val subjectsState: StateFlow<LoadState<List<SyllabusSubject>>> =
        repository.observeSubjects(currentUserId).toLoadState("subjects")

    val chaptersState: StateFlow<LoadState<List<SyllabusChapter>>> =
        repository.observeChapters(currentUserId).toLoadState("chapters")

    val topicsState: StateFlow<LoadState<List<SyllabusTopic>>> =
        repository.observeTopics(currentUserId).toLoadState("topics")

    val roadmapState: StateFlow<LoadState<List<RoadmapPhase>>> =
        repository.observeRoadmapPhases(currentUserId).toLoadState("roadmap")

    val timetableState: StateFlow<LoadState<List<TimetableTask>>> =
        repository.observeTimetableTasks(currentUserId).toLoadState("timetable")

    val sessionsState: StateFlow<LoadState<List<StudySession>>> =
        repository.observeStudySessions(currentUserId).toLoadState("study sessions")

    val testsState: StateFlow<LoadState<List<AcademicTest>>> =
        repository.observeTests(currentUserId).toLoadState("tests")

    val weeklyPlansState: StateFlow<LoadState<List<WeeklyPlanAndReport>>> =
        repository.observeWeeklyPlans(currentUserId).toLoadState("weekly plans")

    val sleepLogsState: StateFlow<LoadState<List<SleepLog>>> =
        repository.observeSleepLogs(currentUserId).toLoadState("sleep logs")

    private val _aiState = MutableStateFlow<AiActionState>(AiActionState.Idle)
    val aiState: StateFlow<AiActionState> = _aiState.asStateFlow()

    private val _syllabusPreview = MutableStateFlow<SyllabusExtractionPreview?>(null)
    val syllabusPreview: StateFlow<SyllabusExtractionPreview?> = _syllabusPreview.asStateFlow()

    private val _selectedAttachments = MutableStateFlow<List<SyllabusAttachmentInput>>(emptyList())
    val selectedAttachments: StateFlow<List<SyllabusAttachmentInput>> = _selectedAttachments.asStateFlow()

    private val _reminderStatus = MutableStateFlow(StudyReminderScheduler.getStatus(appContext))
    val reminderStatus: StateFlow<ReminderScheduleStatus> = _reminderStatus.asStateFlow()

    private val _timerSnapshot = MutableStateFlow(
        TimerUiSnapshot(
            stopwatch = timerStore.loadStopwatch(),
            stopwatchElapsedMs = timerStore.loadStopwatch().currentElapsedMs(),
            countdown = timerStore.loadCountdown(),
            countdownRemainingMs = timerStore.loadCountdown().currentRemainingMs()
        )
    )
    val timerSnapshot: StateFlow<TimerUiSnapshot> = _timerSnapshot.asStateFlow()

    init {
        startMonotonicClockTicker()
    }

    private fun startMonotonicClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                val nowElapsed = SystemClock.elapsedRealtime()
                val cur = _timerSnapshot.value
                val swElapsed = cur.stopwatch.currentElapsedMs(nowElapsed)
                val cdRem = cur.countdown.currentRemainingMs(nowElapsed)

                if (cur.countdown.running && cdRem <= 0L) {
                    onCountdownCompleted(cur.countdown)
                } else if (cur.stopwatch.running || cur.countdown.running) {
                    _timerSnapshot.value = cur.copy(
                        stopwatchElapsedMs = swElapsed,
                        countdownRemainingMs = cdRem
                    )
                }
                delay(250L)
            }
        }
    }

    fun clearAiBanner() {
        _aiState.value = AiActionState.Idle
    }

    // --- One-Time Syllabus Upload & Extraction ---

    fun addSyllabusUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _aiState.value = AiActionState.Busy("Reading ${uris.size} syllabus file(s)...")
            val loaded = mutableListOf<SyllabusAttachmentInput>()
            uris.forEach { uri ->
                SyllabusFileReader.readAttachment(appContext, uri)?.let { loaded.add(it) }
            }
            _selectedAttachments.update { existing -> (existing + loaded).distinctBy { it.displayName } }
            _aiState.value = if (loaded.isNotEmpty()) {
                AiActionState.Message("Attached ${loaded.size} file(s). Ready to extract full syllabus.")
            } else {
                AiActionState.Error("Could not read selected file(s). Try PDF, image, or text files.")
            }
        }
    }

    fun removeAttachment(displayName: String) {
        _selectedAttachments.update { list -> list.filterNot { it.displayName == displayName } }
    }

    fun extractCompleteSyllabus(
        exam: ExamCategory,
        board: String,
        stream: String,
        academicYear: String,
        pastedText: String
    ) {
        val attachments = _selectedAttachments.value
        if (attachments.isEmpty() && pastedText.isBlank()) {
            _aiState.value = AiActionState.Error("Attach your syllabus PDFs/images or paste your syllabus text first.")
            return
        }
        viewModelScope.launch {
            _aiState.value = AiActionState.Busy("AI is extracting subjects, chapters, topics & dependencies...")
            try {
                val preview = aiEngine.extractSyllabus(
                    exam = exam,
                    board = board,
                    stream = stream,
                    academicYear = academicYear,
                    pastedText = pastedText,
                    attachments = attachments
                )
                if (preview.subjects.isEmpty()) {
                    _aiState.value = AiActionState.Error("No subjects could be extracted. Please add clearer syllabus pages or text.")
                } else {
                    _syllabusPreview.value = preview
                    _aiState.value = AiActionState.Message("Syllabus extracted! Review, edit if needed, and confirm permanently.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(VM_TAG, "Syllabus extraction timed out", e)
                _aiState.value = AiActionState.Error("Extraction timed out. Try fewer files or paste key syllabus sections.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Syllabus extraction failed", e)
                _aiState.value = AiActionState.Error(e.localizedMessage ?: "Syllabus extraction failed.")
            }
        }
    }

    fun buildManualStarterPreview(exam: ExamCategory, stream: String) {
        val subjectNames = if (exam == ExamCategory.CLASS_12_BOARD) {
            ExamCategory.subjectsForClass12Stream(stream)
        } else {
            exam.defaultSubjects
        }
        val subjects = subjectNames.map { sName ->
            DraftSubject(
                name = sName,
                estimatedHours = 60.0,
                chapters = listOf(
                    DraftChapter(
                        name = "$sName – Unit 1",
                        difficulty = ChapterDifficulty.MODERATE,
                        estimatedHours = 10.0,
                        topics = listOf(
                            DraftTopic(name = "Core Foundations", estimatedMinutes = 90L, targetQuestions = 35L, pyqsTarget = 10L)
                        )
                    )
                )
            )
        }
        _syllabusPreview.value = SyllabusExtractionPreview(
            detectedExamNotes = "Manual syllabus editor initialized for ${exam.label}. Add your actual chapters and topics below before confirming.",
            subjects = subjects
        )
    }

    fun updatePreviewSubjects(updated: List<DraftSubject>) {
        _syllabusPreview.update { cur -> (cur ?: SyllabusExtractionPreview()).copy(subjects = updated) }
    }

    fun confirmAndSavePermanentSyllabus(profile: StudentProfile) {
        val preview = _syllabusPreview.value
        if (preview == null || preview.subjects.isEmpty()) {
            _aiState.value = AiActionState.Error("Add at least one subject before confirming.")
            return
        }
        viewModelScope.launch {
            _aiState.value = AiActionState.Busy("Saving your permanent syllabus to cloud...")
            val saveResult = repository.saveConfirmedSyllabus(profile, preview.subjects)
            if (saveResult.isFailure) {
                _aiState.value = AiActionState.Error(saveResult.exceptionOrNull()?.localizedMessage ?: "Failed to save syllabus.")
                return@launch
            }
            _syllabusPreview.value = null
            _selectedAttachments.value = emptyList()

            // Immediately generate the 5-phase full-year AI roadmap!
            _aiState.value = AiActionState.Busy("Analyzing full academic year & generating 5-phase AI roadmap...")
            try {
                val subList = preview.subjects.mapIndexed { idx, s ->
                    SyllabusSubject(id = s.id, userId = currentUserId, name = s.name, examCategory = profile.examCategory, estimatedHours = s.estimatedHours, weightageNote = s.weightageNote, orderIndex = idx.toLong())
                }
                val chapList = preview.subjects.flatMapIndexed { sIdx, s ->
                    s.chapters.mapIndexed { cIdx, c ->
                        SyllabusChapter(id = c.id, userId = currentUserId, subjectId = s.id, subjectName = s.name, name = c.name, difficulty = c.difficulty.code, estimatedHours = c.estimatedHours, weightageNote = c.weightageNote, dependencies = c.dependencies, orderIndex = (sIdx * 50 + cIdx).toLong())
                    }
                }
                val topList = preview.subjects.flatMap { s ->
                    s.chapters.flatMap { c ->
                        c.topics.map { t ->
                            SyllabusTopic(id = t.id, userId = currentUserId, subjectId = s.id, subjectName = s.name, chapterId = c.id, chapterName = c.name, name = t.name, subtopics = t.subtopics, estimatedMinutes = t.estimatedMinutes, targetQuestions = t.targetQuestions, pyqsTarget = t.pyqsTarget)
                        }
                    }
                }
                val phases = aiEngine.generateFullYearRoadmap(profile.copy(syllabusConfirmed = true), subList, chapList, topList)
                repository.replaceRoadmapPhases(phases)
                _aiState.value = AiActionState.Message("Syllabus saved permanently & full-year 5-phase roadmap ready!")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Initial roadmap generation failed", e)
                _aiState.value = AiActionState.Message("Syllabus saved permanently! Tap 'Generate Roadmap' in Plan tab anytime.")
            }
        }
    }

    // --- Roadmap Regeneration (uses permanent saved syllabus, NEVER asks for upload) ---

    fun regenerateRoadmap() {
        val profile = (profileState.value as? LoadState.Success)?.data ?: return
        val subjects = (subjectsState.value as? LoadState.Success)?.data.orEmpty()
        val chapters = (chaptersState.value as? LoadState.Success)?.data.orEmpty()
        val topics = (topicsState.value as? LoadState.Success)?.data.orEmpty()
        if (subjects.isEmpty()) {
            _aiState.value = AiActionState.Error("No saved syllabus found.")
            return
        }
        viewModelScope.launch {
            _aiState.value = AiActionState.Busy("Updating your 5-phase full-year roadmap...")
            try {
                val phases = aiEngine.generateFullYearRoadmap(profile, subjects, chapters, topics)
                val res = repository.replaceRoadmapPhases(phases)
                _aiState.value = if (res.isSuccess) {
                    AiActionState.Message("5-phase roadmap updated from your permanent syllabus.")
                } else {
                    AiActionState.Error(res.exceptionOrNull()?.localizedMessage ?: "Could not save roadmap.")
                }
            } catch (e: TimeoutCancellationException) {
                _aiState.value = AiActionState.Error("Roadmap generation timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Roadmap regeneration failed", e)
                _aiState.value = AiActionState.Error(e.localizedMessage ?: "Failed to generate roadmap.")
            }
        }
    }

    // --- Weekly Availability Input & AI 7-Day Smart Timetable ---

    fun generateWeeklyTimetable(
        totalWeeklyHours: Double,
        dailyHoursMap: Map<String, Double>
    ) {
        val profile = (profileState.value as? LoadState.Success)?.data ?: return
        val topics = (topicsState.value as? LoadState.Success)?.data.orEmpty()
        val existingPlans = (weeklyPlansState.value as? LoadState.Success)?.data.orEmpty()
        val weekStartKey = StudyDates.currentWeekStartKey()
        val previousWeek = existingPlans.firstOrNull { it.weekStartKey < weekStartKey }

        if (topics.isEmpty()) {
            _aiState.value = AiActionState.Error("Add at least one topic in your Syllabus Tracker first.")
            return
        }

        viewModelScope.launch {
            _aiState.value = AiActionState.Busy("AI is crafting your 7-day ${profile.examEnum().shortLabel} timetable...")
            try {
                repository.updateProfileFields(mapOf("defaultWeeklyHours" to totalWeeklyHours.coerceIn(1.0, 120.0)))
                val generated = aiEngine.generateWeeklySchedule(
                    profile = profile,
                    weekStartKey = weekStartKey,
                    totalWeeklyHours = totalWeeklyHours,
                    dailyHoursMap = dailyHoursMap,
                    topics = topics,
                    previousWeekReport = previousWeek
                )
                val tasks = generated.tasks
                val studyTasks = tasks.filter { it.activityType != "BREAK" }
                val weeklyPlan = WeeklyPlanAndReport(
                    userId = currentUserId,
                    weekStartKey = weekStartKey,
                    plannedTotalHours = totalWeeklyHours,
                    dailyPlannedHours = dailyHoursMap,
                    overflowExplanation = generated.overflowExplanation,
                    plannedChaptersCount = studyTasks.map { it.chapterName }.filter { it.isNotBlank() }.distinct().size.toLong(),
                    plannedTopicsCount = studyTasks.map { it.topicName }.distinct().size.toLong(),
                    plannedLecturesCount = studyTasks.count { it.activityType == "LECTURE" }.toLong(),
                    plannedReadingsCount = studyTasks.count { it.activityType == "TEXTBOOK_READING" }.toLong(),
                    plannedQuestionsCount = generated.plannedQuestionsTotal,
                    plannedPyqsCount = generated.plannedPyqsTotal,
                    plannedRevisionsCount = studyTasks.count { it.activityType == "REVISION" }.toLong(),
                    plannedTestsCount = studyTasks.count { it.activityType == "CHAPTER_TEST" || it.activityType == "MOCK_TEST" }.toLong()
                )
                val res = repository.saveWeeklyScheduleAndPlan(weekStartKey, tasks, weeklyPlan)
                if (res.isSuccess) {
                    syncSmartReminders(profile, tasks)
                    val msg = if (generated.overflowExplanation.isNotBlank()) {
                        "7-day timetable generated! Note: ${generated.overflowExplanation.take(120)}"
                    } else {
                        "7-day smart timetable generated (${studyTasks.size} sessions)!"
                    }
                    _aiState.value = AiActionState.Message(msg)
                } else {
                    _aiState.value = AiActionState.Error(res.exceptionOrNull()?.localizedMessage ?: "Failed to save schedule.")
                }
            } catch (e: TimeoutCancellationException) {
                _aiState.value = AiActionState.Error("Schedule generation timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Weekly schedule generation failed", e)
                _aiState.value = AiActionState.Error(e.localizedMessage ?: "Failed to generate weekly timetable.")
            }
        }
    }

    // --- Timetable Task Actions ---

    fun updateTaskStatus(task: TimetableTask, newStatus: TaskStatus, alsoUpdateTopic: Boolean = false) {
        viewModelScope.launch {
            repository.updateTimetableTask(task.id, mapOf("status" to newStatus.code))
            if (alsoUpdateTopic && newStatus == TaskStatus.COMPLETED && task.topicId.isNotBlank()) {
                val topic = (topicsState.value as? LoadState.Success)?.data?.firstOrNull { it.id == task.topicId }
                if (topic != null) {
                    val updates = mutableMapOf<String, Any>()
                    when (task.activityType) {
                        "LECTURE" -> updates["lectureCompleted"] = true
                        "TEXTBOOK_READING" -> updates["readingCompleted"] = true
                        "NOTES" -> updates["notesCompleted"] = true
                        "REVISION" -> {
                            val nextStage = (topic.revisionStage + 1L).coerceAtMost(5L)
                            updates["revisionStage"] = nextStage
                            updates["nextRevisionDateKey"] = StudyDates.nextSpacedRevisionDateKey(nextStage.toInt())
                            updates["status"] = TopicStatus.COMPLETED.code
                        }
                        else -> {
                            updates["status"] = TopicStatus.COMPLETED.code
                            if (topic.revisionStage == 0L) {
                                updates["revisionStage"] = 1L
                                updates["nextRevisionDateKey"] = StudyDates.nextSpacedRevisionDateKey(0)
                            }
                        }
                    }
                    repository.updateTopic(topic.id, updates)
                }
            }
        }
    }

    fun smartRescheduleTask(task: TimetableTask) {
        val allTasks = (timetableState.value as? LoadState.Success)?.data.orEmpty()
        // Pick the lightest upcoming day within the next 4 days so tomorrow is never overloaded
        val candidateDays = (1..4).map { StudyDates.dateKeyOffset(it, task.dateKey) }
        val chosenDay = candidateDays.minByOrNull { day ->
            allTasks.filter { it.dateKey == day && it.status == "PENDING" && it.activityType != "BREAK" }
                .sumOf { it.estimatedMinutes }
        } ?: StudyDates.dateKeyOffset(1, task.dateKey)

        viewModelScope.launch {
            val res = repository.updateTimetableTask(
                task.id,
                mapOf(
                    "dateKey" to chosenDay,
                    "status" to TaskStatus.PENDING.code
                )
            )
            if (res.isSuccess) {
                _aiState.value = AiActionState.Message("Rescheduled '${task.topicName}' to lightest slot on ${StudyDates.formatShortDate(chosenDay)}.")
            }
        }
    }

    fun editTask(taskId: String, topicName: String, startTime: String, endTime: String, lectureLink: String, details: String) {
        viewModelScope.launch {
            repository.updateTimetableTask(
                taskId,
                mapOf(
                    "topicName" to topicName.trim().ifBlank { "Study Session" }.take(160),
                    "startTime" to startTime.trim().take(10),
                    "endTime" to endTime.trim().take(10),
                    "lectureLink" to lectureLink.trim().take(400),
                    "details" to details.trim().take(1200)
                )
            )
        }
    }

    // --- Syllabus & Question Practice Updates ---

    fun updateTopicStatus(topic: SyllabusTopic, status: TopicStatus) {
        viewModelScope.launch {
            val updates = mutableMapOf<String, Any>("status" to status.code)
            if (status == TopicStatus.COMPLETED && topic.nextRevisionDateKey.isBlank()) {
                updates["revisionStage"] = 1L
                updates["nextRevisionDateKey"] = StudyDates.nextSpacedRevisionDateKey(0)
            } else if (status == TopicStatus.NEEDS_REVISION) {
                updates["nextRevisionDateKey"] = StudyDates.dateKeyOffset(1)
            }
            repository.updateTopic(topic.id, updates)
        }
    }

    fun updateTopicChecklist(topicId: String, lectureDone: Boolean, readingDone: Boolean, notesDone: Boolean, lectureUrl: String) {
        viewModelScope.launch {
            repository.updateTopic(
                topicId,
                mapOf(
                    "lectureCompleted" to lectureDone,
                    "readingCompleted" to readingDone,
                    "notesCompleted" to notesDone,
                    "lectureUrl" to lectureUrl.trim().take(400)
                )
            )
        }
    }

    fun logQuestionPractice(
        topic: SyllabusTopic,
        attemptedDelta: Long,
        correctDelta: Long,
        incorrectDelta: Long,
        unattemptedDelta: Long,
        pyqsDelta: Long,
        difficultyTier: String
    ) {
        if (attemptedDelta <= 0L && pyqsDelta <= 0L) return
        val newAttempted = topic.attemptedQuestions + attemptedDelta
        val newCorrect = (topic.correctQuestions + correctDelta).coerceAtMost(newAttempted)
        val newIncorrect = topic.incorrectQuestions + incorrectDelta
        val newUnattempted = topic.unattemptedQuestions + unattemptedDelta
        val newPyqs = topic.pyqsCompleted + pyqsDelta
        val accuracy = if (newAttempted > 0) (newCorrect.toDouble() / newAttempted.toDouble()) * 100.0 else 0.0

        val updates = mutableMapOf<String, Any>(
            "attemptedQuestions" to newAttempted,
            "correctQuestions" to newCorrect,
            "incorrectQuestions" to newIncorrect,
            "unattemptedQuestions" to newUnattempted,
            "pyqsCompleted" to newPyqs
        )
        when (difficultyTier) {
            "BASIC" -> {
                updates["basicAttempted"] = topic.basicAttempted + attemptedDelta
                updates["basicCorrect"] = topic.basicCorrect + correctDelta
            }
            "ADVANCED" -> {
                updates["advancedAttempted"] = topic.advancedAttempted + attemptedDelta
                updates["advancedCorrect"] = topic.advancedCorrect + correctDelta
            }
            else -> {
                updates["moderateAttempted"] = topic.moderateAttempted + attemptedDelta
                updates["moderateCorrect"] = topic.moderateCorrect + correctDelta
            }
        }
        // Weak accuracy (<60%) automatically flags for revision!
        if (newAttempted >= 5L && accuracy < 60.0) {
            updates["status"] = TopicStatus.NEEDS_REVISION.code
            updates["nextRevisionDateKey"] = StudyDates.dateKeyOffset(1)
            updates["confidenceScore"] = 2L
        } else if (newAttempted >= topic.targetQuestions && accuracy >= 75.0) {
            updates["confidenceScore"] = 4L
        }

        viewModelScope.launch {
            val res = repository.updateTopic(topic.id, updates)
            if (res.isSuccess) {
                val msg = if (newAttempted >= 5L && accuracy < 60.0) {
                    "Logged! Accuracy ${accuracy.toInt()}% — flagged '${topic.name}' for priority revision."
                } else {
                    "Logged practice for '${topic.name}' (Accuracy: ${accuracy.toInt()}%)."
                }
                _aiState.value = AiActionState.Message(msg)
            }
        }
    }

    fun addManualChapter(subject: SyllabusSubject, chapterName: String, topicName: String, difficulty: ChapterDifficulty, hours: Double) {
        viewModelScope.launch {
            repository.addManualChapterWithTopic(subject, chapterName, topicName, difficulty.code, hours)
        }
    }

    fun addManualTopic(chapter: SyllabusChapter, topicName: String, subtopicsCsv: String, targetQuestions: Long) {
        val subs = subtopicsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
        viewModelScope.launch {
            repository.addTopicToChapter(chapter, topicName, subs, targetQuestions)
        }
    }

    fun deleteTopic(topicId: String) {
        viewModelScope.launch { repository.deleteTopic(topicId) }
    }

    // --- Stopwatch (Monotonic Clock + Foreground Service + Overlap-safe save) ---

    fun selectStopwatchContext(
        subjectId: String,
        subjectName: String,
        chapterId: String,
        chapterName: String,
        topicId: String,
        topicName: String,
        linkedTaskId: String = ""
    ) {
        val updated = _timerSnapshot.value.stopwatch.copy(
            subjectId = subjectId,
            subjectName = subjectName,
            chapterId = chapterId,
            chapterName = chapterName,
            topicId = topicId,
            topicName = topicName,
            linkedTaskId = linkedTaskId
        )
        timerStore.saveStopwatch(updated)
        _timerSnapshot.update { it.copy(stopwatch = updated) }
    }

    fun startOrResumeStopwatch() {
        val cur = _timerSnapshot.value.stopwatch
        if (cur.running) return
        val nowElapsed = SystemClock.elapsedRealtime()
        val wallNow = System.currentTimeMillis()
        val updated = cur.copy(
            running = true,
            lastStartedElapsedRealtimeMs = nowElapsed,
            sessionStartedWallMs = if (cur.sessionStartedWallMs == 0L) wallNow else cur.sessionStartedWallMs
        )
        timerStore.saveStopwatch(updated)
        _timerSnapshot.update { it.copy(stopwatch = updated) }
        val label = updated.subjectName.ifBlank { "Stopwatch Session" } +
            if (updated.topicName.isNotBlank()) " • ${updated.topicName}" else ""
        StudyTimerService.start(appContext, label)
    }

    fun pauseStopwatch() {
        val cur = _timerSnapshot.value.stopwatch
        if (!cur.running) return
        val elapsed = cur.currentElapsedMs()
        val updated = cur.copy(running = false, accumulatedMs = elapsed)
        timerStore.saveStopwatch(updated)
        _timerSnapshot.update { it.copy(stopwatch = updated, stopwatchElapsedMs = elapsed) }
        if (!_timerSnapshot.value.countdown.running) {
            StudyTimerService.stop(appContext)
        }
    }

    fun recordStopwatchLap() {
        val cur = _timerSnapshot.value.stopwatch
        val elapsedSec = (cur.currentElapsedMs() / 1000L).coerceAtLeast(1L)
        val updated = cur.copy(lapSeconds = (cur.lapSeconds + elapsedSec).takeLast(50))
        timerStore.saveStopwatch(updated)
        _timerSnapshot.update { it.copy(stopwatch = updated) }
    }

    fun resetStopwatch() {
        val cur = _timerSnapshot.value.stopwatch
        val updated = cur.copy(
            running = false,
            accumulatedMs = 0L,
            lastStartedElapsedRealtimeMs = 0L,
            sessionStartedWallMs = 0L,
            lapSeconds = emptyList()
        )
        timerStore.saveStopwatch(updated)
        _timerSnapshot.update { it.copy(stopwatch = updated, stopwatchElapsedMs = 0L) }
        if (!_timerSnapshot.value.countdown.running) StudyTimerService.stop(appContext)
    }

    fun stopAndSaveStopwatchSession(notes: String = "") {
        val cur = _timerSnapshot.value.stopwatch
        val elapsedMs = cur.currentElapsedMs()
        val durationSec = (elapsedMs / 1000L)
        if (durationSec < 5L) {
            resetStopwatch()
            _aiState.value = AiActionState.Message("Session under 5 seconds was not saved.")
            return
        }
        val endWall = System.currentTimeMillis()
        val startWall = if (cur.sessionStartedWallMs > 0L && cur.sessionStartedWallMs < endWall) {
            cur.sessionStartedWallMs
        } else {
            endWall - elapsedMs
        }
        val today = StudyDates.todayKey()
        val session = StudySession(
            userId = currentUserId,
            mode = "STOPWATCH",
            dateKey = today,
            weekStartKey = StudyDates.currentWeekStartKey(),
            subjectId = cur.subjectId,
            subjectName = cur.subjectName.ifBlank { "Self Study" },
            chapterId = cur.chapterId,
            chapterName = cur.chapterName,
            topicId = cur.topicId,
            topicName = cur.topicName,
            linkedTaskId = cur.linkedTaskId,
            startedAtEpochMs = startWall,
            endedAtEpochMs = endWall,
            durationSeconds = durationSec,
            lapSeconds = cur.lapSeconds,
            notes = notes
        )
        resetStopwatch()
        viewModelScope.launch {
            val todaySessions = (sessionsState.value as? LoadState.Success)?.data
                ?.filter { it.dateKey == today }.orEmpty()
            val profile = (profileState.value as? LoadState.Success)?.data
            val res = repository.recordStudySession(session, todaySessions, profile)
            if (res.isSuccess) {
                val mins = (durationSec / 60L).coerceAtLeast(1L)
                _aiState.value = AiActionState.Message("Saved ${mins}m stopwatch session to your study log!")
            } else {
                _aiState.value = AiActionState.Error(res.exceptionOrNull()?.localizedMessage ?: "Failed to save study session.")
            }
        }
    }

    // --- Countdown Study Timer ---

    fun setCountdownPreset(minutes: Int, breakMode: Boolean = false) {
        val ms = minutes.coerceIn(1, 240) * 60_000L
        val cur = _timerSnapshot.value.countdown
        val updated = cur.copy(
            running = false,
            breakMode = breakMode,
            totalDurationMs = ms,
            remainingAtPauseMs = ms,
            endElapsedRealtimeMs = 0L,
            sessionStartedWallMs = 0L
        )
        timerStore.saveCountdown(updated)
        _timerSnapshot.update { it.copy(countdown = updated, countdownRemainingMs = ms) }
        if (!_timerSnapshot.value.stopwatch.running) StudyTimerService.stop(appContext)
    }

    fun updateCountdownPreferences(sound: Boolean, vibration: Boolean, autoBreakMin: Int) {
        val updated = _timerSnapshot.value.countdown.copy(
            soundEnabled = sound,
            vibrationEnabled = vibration,
            autoBreakMinutes = autoBreakMin.coerceIn(0, 30)
        )
        timerStore.saveCountdown(updated)
        _timerSnapshot.update { it.copy(countdown = updated) }
    }

    fun selectCountdownContext(subjectName: String, chapterName: String, topicName: String, linkedTaskId: String = "") {
        val updated = _timerSnapshot.value.countdown.copy(
            subjectName = subjectName,
            chapterName = chapterName,
            topicName = topicName,
            linkedTaskId = linkedTaskId
        )
        timerStore.saveCountdown(updated)
        _timerSnapshot.update { it.copy(countdown = updated) }
    }

    fun startOrResumeCountdown() {
        val cur = _timerSnapshot.value.countdown
        if (cur.running) return
        val rem = cur.remainingAtPauseMs.coerceAtLeast(1000L)
        val nowElapsed = SystemClock.elapsedRealtime()
        val updated = cur.copy(
            running = true,
            endElapsedRealtimeMs = nowElapsed + rem,
            sessionStartedWallMs = if (cur.sessionStartedWallMs == 0L) System.currentTimeMillis() else cur.sessionStartedWallMs
        )
        timerStore.saveCountdown(updated)
        _timerSnapshot.update { it.copy(countdown = updated, countdownRemainingMs = rem) }
        val modeLabel = if (updated.breakMode) "Break Timer" else updated.subjectName.ifBlank { "Focus Timer" }
        StudyTimerService.start(appContext, "$modeLabel (${rem / 60_000L}m left)")
    }

    fun pauseCountdown() {
        val cur = _timerSnapshot.value.countdown
        if (!cur.running) return
        val rem = cur.currentRemainingMs()
        val updated = cur.copy(running = false, remainingAtPauseMs = rem)
        timerStore.saveCountdown(updated)
        _timerSnapshot.update { it.copy(countdown = updated, countdownRemainingMs = rem) }
        if (!_timerSnapshot.value.stopwatch.running) StudyTimerService.stop(appContext)
    }

    fun resetCountdown() {
        val cur = _timerSnapshot.value.countdown
        val updated = cur.copy(
            running = false,
            remainingAtPauseMs = cur.totalDurationMs,
            endElapsedRealtimeMs = 0L,
            sessionStartedWallMs = 0L
        )
        timerStore.saveCountdown(updated)
        _timerSnapshot.update { it.copy(countdown = updated, countdownRemainingMs = cur.totalDurationMs) }
        if (!_timerSnapshot.value.stopwatch.running) StudyTimerService.stop(appContext)
    }

    private fun onCountdownCompleted(completedState: PersistedCountdownState) {
        val wasBreak = completedState.breakMode
        val durationSec = (completedState.totalDurationMs / 1000L).coerceAtLeast(1L)
        val nextBreakMode = !wasBreak && completedState.autoBreakMinutes > 0
        val nextDurationMs = if (nextBreakMode) {
            completedState.autoBreakMinutes * 60_000L
        } else {
            completedState.totalDurationMs
        }
        val resetState = completedState.copy(
            running = false,
            breakMode = nextBreakMode,
            totalDurationMs = nextDurationMs,
            remainingAtPauseMs = nextDurationMs,
            endElapsedRealtimeMs = 0L,
            sessionStartedWallMs = 0L
        )
        timerStore.saveCountdown(resetState)
        _timerSnapshot.update { it.copy(countdown = resetState, countdownRemainingMs = nextDurationMs) }
        if (!_timerSnapshot.value.stopwatch.running) StudyTimerService.stop(appContext)

        StudyNotificationHelper.triggerTimerCompletionAlert(
            context = appContext,
            title = if (wasBreak) "Break Complete!" else "Study Session Complete!",
            body = if (wasBreak) "Ready to resume your next study block."
            else "Completed ${durationSec / 60} min of ${completedState.subjectName.ifBlank { "focused study" }}.",
            sound = completedState.soundEnabled,
            vibrate = completedState.vibrationEnabled
        )

        if (!wasBreak) {
            val endWall = System.currentTimeMillis()
            val startWall = (endWall - completedState.totalDurationMs).coerceAtLeast(0L)
            val today = StudyDates.todayKey()
            val session = StudySession(
                userId = currentUserId,
                mode = "TIMER",
                dateKey = today,
                weekStartKey = StudyDates.currentWeekStartKey(),
                subjectName = completedState.subjectName.ifBlank { "Focus Timer" },
                chapterName = completedState.chapterName,
                topicName = completedState.topicName,
                linkedTaskId = completedState.linkedTaskId,
                startedAtEpochMs = startWall,
                endedAtEpochMs = endWall,
                durationSeconds = durationSec
            )
            viewModelScope.launch {
                val todaySessions = (sessionsState.value as? LoadState.Success)?.data
                    ?.filter { it.dateKey == today }.orEmpty()
                val profile = (profileState.value as? LoadState.Success)?.data
                repository.recordStudySession(session, todaySessions, profile)
            }
        }
    }

    // --- Tests & Mock Test Engine ---

    fun createAndGenerateAiTest(
        title: String,
        testType: TestType,
        subjectName: String,
        chapters: List<String>,
        questionCount: Int,
        durationMinutes: Int,
        positiveMarks: Double,
        negativeMarks: Double,
        scheduledDateKey: String
    ) {
        val profile = (profileState.value as? LoadState.Success)?.data ?: return
        viewModelScope.launch {
            _aiState.value = AiActionState.Busy("Generating $questionCount original ${profile.examEnum().shortLabel} practice questions...")
            try {
                val (refNote, questions) = aiEngine.generateOriginalTestQuestions(
                    exam = profile.examEnum(),
                    board = profile.board,
                    subjectName = subjectName,
                    chapters = chapters,
                    questionCount = questionCount
                )
                val qCount = questions.size.coerceAtLeast(1)
                val test = AcademicTest(
                    userId = currentUserId,
                    title = title.ifBlank { "$subjectName ${testType.label}" },
                    testType = testType.code,
                    examCategory = profile.examCategory,
                    subjectName = subjectName,
                    chaptersIncluded = chapters,
                    totalQuestions = qCount.toLong(),
                    maxMarks = qCount * positiveMarks,
                    durationMinutes = durationMinutes.toLong().coerceIn(5L, 240L),
                    positiveMarks = positiveMarks,
                    negativeMarks = negativeMarks,
                    scheduledDateKey = scheduledDateKey,
                    status = "SCHEDULED",
                    pyqReferenceNote = refNote,
                    questions = questions.map { it.toMap() }
                )
                val res = repository.createTest(test)
                _aiState.value = if (res.isSuccess) {
                    AiActionState.Message("Test '${test.title}' created with $qCount original questions!")
                } else {
                    AiActionState.Error(res.exceptionOrNull()?.localizedMessage ?: "Failed to save test.")
                }
            } catch (e: TimeoutCancellationException) {
                _aiState.value = AiActionState.Error("Test generation timed out. Try 5–10 questions.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Test generation failed", e)
                _aiState.value = AiActionState.Error(e.localizedMessage ?: "Could not generate test questions.")
            }
        }
    }

    fun saveTestProgress(test: AcademicTest, updatedQuestions: List<TestQuestionItem>) {
        viewModelScope.launch {
            repository.updateTest(
                test.id,
                mapOf(
                    "status" to "IN_PROGRESS",
                    "questions" to updatedQuestions.map { it.toMap() }
                )
            )
        }
    }

    fun submitTest(test: AcademicTest, finalQuestions: List<TestQuestionItem>) {
        var correct = 0L
        var incorrect = 0L
        var unattempted = 0L
        val wrongTopics = mutableMapOf<String, Int>()

        finalQuestions.forEach { q ->
            when {
                q.selectedIndex < 0L -> unattempted++
                q.selectedIndex == q.correctIndex -> correct++
                else -> {
                    incorrect++
                    val key = q.topicName.ifBlank { q.chapterName }
                    if (key.isNotBlank()) wrongTopics[key] = (wrongTopics[key] ?: 0) + 1
                }
            }
        }
        val attempted = correct + incorrect
        val accuracy = if (attempted > 0L) (correct.toDouble() / attempted.toDouble()) * 100.0 else 0.0
        val marks = (correct * test.positiveMarks) - (incorrect * test.negativeMarks)
        val weakTopicsList = wrongTopics.entries.sortedByDescending { it.value }.map { it.key }.take(10)
        val recRevision = if (weakTopicsList.isEmpty()) {
            "Strong mastery! Schedule a light spaced revision in 7 days to retain peak recall."
        } else {
            "Prioritize concept review and 20 targeted questions on: ${weakTopicsList.joinToString(", ")} within 24–48 hours."
        }

        viewModelScope.launch {
            val res = repository.updateTest(
                test.id,
                mapOf(
                    "status" to "COMPLETED",
                    "marksObtained" to marks,
                    "correctCount" to correct,
                    "incorrectCount" to incorrect,
                    "unattemptedCount" to unattempted,
                    "accuracyPercent" to accuracy,
                    "weakTopics" to weakTopicsList,
                    "recommendedRevision" to recRevision,
                    "questions" to finalQuestions.map { it.toMap() }
                )
            )
            // Flag weak syllabus topics automatically for revision
            val allTopics = (topicsState.value as? LoadState.Success)?.data.orEmpty()
            weakTopicsList.forEach { weakName ->
                allTopics.firstOrNull {
                    it.name.contains(weakName, ignoreCase = true) || weakName.contains(it.name, ignoreCase = true)
                }?.let { matched ->
                    repository.updateTopic(
                        matched.id,
                        mapOf(
                            "status" to TopicStatus.NEEDS_REVISION.code,
                            "nextRevisionDateKey" to StudyDates.dateKeyOffset(1)
                        )
                    )
                }
            }
            if (res.isSuccess) {
                _aiState.value = AiActionState.Message("Test submitted! Score: ${String.format(java.util.Locale.US, "%.1f", marks)} / ${test.maxMarks.toInt()} (${accuracy.toInt()}% accuracy)")
            }
        }
    }

    // --- Weekly Planned vs Actual AI Report ---

    fun generateWeeklyPerformanceReport(weekPlan: WeeklyPlanAndReport) {
        val profile = (profileState.value as? LoadState.Success)?.data ?: return
        val tasks = (timetableState.value as? LoadState.Success)?.data.orEmpty()
            .filter { it.weekStartKey == weekPlan.weekStartKey && it.activityType != "BREAK" }
        val sessions = (sessionsState.value as? LoadState.Success)?.data.orEmpty()
            .filter { it.weekStartKey == weekPlan.weekStartKey }
        val topics = (topicsState.value as? LoadState.Success)?.data.orEmpty()
        val tests = (testsState.value as? LoadState.Success)?.data.orEmpty()
            .filter { it.status == "COMPLETED" }

        val actualHours = sessions.sumOf { it.durationSeconds } / 3600.0
        val completedTasks = tasks.filter { it.status == "COMPLETED" }
        val lecturesWatched = completedTasks.count { it.activityType == "LECTURE" }.toLong()
        val readingsDone = completedTasks.count { it.activityType == "TEXTBOOK_READING" }.toLong()
        val revisionsDone = completedTasks.count { it.activityType == "REVISION" }.toLong()
        val testsTaken = tests.count { it.scheduledDateKey >= weekPlan.weekStartKey }.toLong()
        val attemptedQ = topics.sumOf { it.attemptedQuestions }
        val pyqsDone = topics.sumOf { it.pyqsCompleted }
        val completedTopicsCount = completedTasks.map { it.topicName }.distinct().size.toLong()
        val completedChaptersCount = completedTasks.map { it.chapterName }.filter { it.isNotBlank() }.distinct().size.toLong()
        val weakChaptersSummary = topics
            .filter { it.attemptedQuestions >= 5L && it.accuracyPercent < 65.0 }
            .take(8)
            .joinToString(", ") { "${it.subjectName}: ${it.chapterName} (${it.accuracyPercent.toInt()}%)" }
            .ifBlank { "No weak chapters flagged yet." }

        val summary = """
            Week starting: ${weekPlan.weekStartKey}
            Planned study hours: ${String.format(java.util.Locale.US, "%.1f", weekPlan.plannedTotalHours)}h | Actual logged hours: ${String.format(java.util.Locale.US, "%.1f", actualHours)}h
            Planned chapters: ${weekPlan.plannedChaptersCount} | Completed chapters: $completedChaptersCount
            Planned topics: ${weekPlan.plannedTopicsCount} | Completed topics: $completedTopicsCount
            Planned lectures: ${weekPlan.plannedLecturesCount} | Watched: $lecturesWatched
            Planned textbook readings: ${weekPlan.plannedReadingsCount} | Completed: $readingsDone
            Planned questions: ${weekPlan.plannedQuestionsCount} | Cumulative attempted: $attemptedQ
            Planned PYQs: ${weekPlan.plannedPyqsCount} | Cumulative PYQs: $pyqsDone
            Planned revisions: ${weekPlan.plannedRevisionsCount} | Completed: $revisionsDone
            Planned tests: ${weekPlan.plannedTestsCount} | Attempted: $testsTaken
            Weak accuracy areas: $weakChaptersSummary
        """.trimIndent()

        viewModelScope.launch {
            _aiState.value = AiActionState.Busy("Generating constructive AI Weekly Performance Report...")
            try {
                val report = aiEngine.generateWeeklyReport(profile, summary)
                val res = repository.updateWeeklyPlanReport(
                    weekStartKey = weekPlan.weekStartKey,
                    updates = mapOf(
                        "actualHours" to actualHours,
                        "actualChaptersCount" to completedChaptersCount,
                        "actualTopicsCount" to completedTopicsCount,
                        "actualLecturesCount" to lecturesWatched,
                        "actualReadingsCount" to readingsDone,
                        "actualQuestionsCount" to attemptedQ,
                        "actualPyqsCount" to pyqsDone,
                        "actualRevisionsCount" to revisionsDone,
                        "actualTestsCount" to testsTaken,
                        "aiReportGenerated" to true,
                        "aiWentWell" to report.wentWell,
                        "aiIncomplete" to report.incomplete,
                        "aiAttentionSubjects" to report.attentionSubjects,
                        "aiWeakChapters" to report.weakChapters,
                        "aiLectureBalance" to report.lectureBalance,
                        "aiPracticeSufficiency" to report.practiceSufficiency,
                        "aiNextWeekAdjustments" to report.nextWeekAdjustments
                    )
                )
                _aiState.value = if (res.isSuccess) {
                    AiActionState.Message("AI Weekly Report saved! Adjustments will auto-inform next week's timetable.")
                } else {
                    AiActionState.Error(res.exceptionOrNull()?.localizedMessage ?: "Failed to save weekly report.")
                }
            } catch (e: TimeoutCancellationException) {
                _aiState.value = AiActionState.Error("Weekly report generation timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Weekly report failed", e)
                _aiState.value = AiActionState.Error(e.localizedMessage ?: "Failed to generate weekly report.")
            }
        }
    }

    // --- Sleep & Rest Tracker ---

    fun saveSleepLog(
        dateKey: String,
        bedtime: String,
        wakeTime: String,
        durationMinutes: Long,
        napMinutes: Long,
        qualityRating: Long,
        wakingMood: String,
        notes: String
    ) {
        viewModelScope.launch {
            val log = SleepLog(
                userId = currentUserId,
                dateKey = dateKey,
                bedtime = bedtime,
                wakeTime = wakeTime,
                durationMinutes = durationMinutes,
                napMinutes = napMinutes,
                qualityRating = qualityRating,
                wakingMood = wakingMood,
                dreamOrRestNotes = notes
            )
            val res = repository.upsertSleepLog(log)
            _aiState.value = if (res.isSuccess) {
                AiActionState.Message("Sleep log saved for ${StudyDates.formatShortDate(dateKey)}.")
            } else {
                AiActionState.Error(res.exceptionOrNull()?.localizedMessage ?: "Could not save sleep log.")
            }
        }
    }

    // --- Routine & Smart Notification Engine ---

    fun updateRoutineAndNotifications(fields: Map<String, Any>) {
        viewModelScope.launch {
            val res = repository.updateProfileFields(fields)
            if (res.isSuccess) {
                val profile = (profileState.value as? LoadState.Success)?.data
                val tasks = (timetableState.value as? LoadState.Success)?.data.orEmpty()
                if (profile != null) {
                    syncSmartReminders(profile, tasks)
                }
                _aiState.value = AiActionState.Message("Routine & reminder settings updated.")
            }
        }
    }

    fun syncSmartRemindersNow() {
        val profile = (profileState.value as? LoadState.Success)?.data ?: return
        val tasks = (timetableState.value as? LoadState.Success)?.data.orEmpty()
        val status = syncSmartReminders(profile, tasks)
        _aiState.value = if (!status.notificationPermissionGranted) {
            AiActionState.Error("Notification permission not granted. Grant permission first so reminders can actually fire.")
        } else {
            AiActionState.Message("Synced ${status.scheduledCount} active study reminders with Android AlarmManager & WorkManager.")
        }
    }

    fun refreshReminderPermissionStatus() {
        _reminderStatus.value = StudyReminderScheduler.getStatus(appContext)
    }

    private fun syncSmartReminders(profile: StudentProfile, tasks: List<TimetableTask>): ReminderScheduleStatus {
        val status = StudyReminderScheduler.syncReminders(appContext, profile, tasks)
        _reminderStatus.value = status
        return status
    }
}
