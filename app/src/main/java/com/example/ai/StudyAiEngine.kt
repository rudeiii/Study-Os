package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.ActivityType
import com.example.data.model.ChapterDifficulty
import com.example.data.model.DraftChapter
import com.example.data.model.DraftSubject
import com.example.data.model.DraftTopic
import com.example.data.model.ExamCategory
import com.example.data.model.RoadmapPhase
import com.example.data.model.StudentProfile
import com.example.data.model.StudyDates
import com.example.data.model.StudyIdGen
import com.example.data.model.SyllabusChapter
import com.example.data.model.SyllabusExtractionPreview
import com.example.data.model.SyllabusSubject
import com.example.data.model.SyllabusTopic
import com.example.data.model.TaskPriority
import com.example.data.model.TaskStatus
import com.example.data.model.TestQuestionItem
import com.example.data.model.TimetableTask
import com.example.data.model.WeeklyPlanAndReport
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val AI_TAG = "StudyAiEngine"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class SyllabusAttachmentInput(
    val displayName: String,
    val mimeType: String,
    val pdfBytes: ByteArray? = null,
    val bitmap: Bitmap? = null,
    val extractedText: String? = null
)

data class GeneratedWeeklySchedule(
    val tasks: List<TimetableTask>,
    val overflowExplanation: String,
    val plannedQuestionsTotal: Long,
    val plannedPyqsTotal: Long
)

data class GeneratedWeeklyReport(
    val wentWell: String,
    val incomplete: String,
    val attentionSubjects: String,
    val weakChapters: String,
    val lectureBalance: String,
    val practiceSufficiency: String,
    val nextWeekAdjustments: String
)

class StudyAiEngine {

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxTokens: Int = 8192
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private suspend fun streamJsonWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        promptContent: Content
    ): String {
        suspend fun execute(model: GenerativeModel): String {
            val sb = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val text = chunk.text
                if (!text.isNullOrEmpty()) sb.append(text)
            }
            return sb.toString()
        }

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { execute(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(AI_TAG, "Primary model timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(AI_TAG, "Primary model transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { execute(fallback) }
    }

    // --- 1. One-Time Complete Syllabus Extraction ---

    private val syllabusSchema: Schema = Schema.obj(
        properties = mapOf(
            "detectedExamNotes" to Schema.string("Summary of detected exam, board, year, and syllabus scope."),
            "duplicateWarnings" to Schema.array(Schema.string(), "Duplicate chapters or topics detected across uploaded files."),
            "uncertainPortions" to Schema.array(Schema.string(), "Unreadable, missing, or uncertain sections requiring student verification."),
            "subjects" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string("Subject name"),
                        "estimatedHours" to Schema.double("Estimated total study hours"),
                        "weightageNote" to Schema.string("Reliable exam weightage note or empty string if unknown"),
                        "chapters" to Schema.array(
                            Schema.obj(
                                properties = mapOf(
                                    "name" to Schema.string("Chapter name"),
                                    "difficulty" to Schema.enumeration(listOf("EASY", "MODERATE", "HARD")),
                                    "estimatedHours" to Schema.double("Estimated chapter hours"),
                                    "weightageNote" to Schema.string("Reliable chapter weightage or empty string"),
                                    "dependencies" to Schema.array(Schema.string(), "Prerequisite chapter names"),
                                    "topics" to Schema.array(
                                        Schema.obj(
                                            properties = mapOf(
                                                "name" to Schema.string("Topic name"),
                                                "subtopics" to Schema.array(Schema.string(), "Subtopics"),
                                                "estimatedMinutes" to Schema.integer("Estimated study minutes"),
                                                "targetQuestions" to Schema.integer("Recommended practice questions"),
                                                "pyqsTarget" to Schema.integer("Recommended PYQ count")
                                            )
                                        )
                                    )
                                )
                            )
                        )
                    )
                )
            )
        )
    )

    private val primarySyllabusModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, syllabusSchema, 8192) }
    private val fallbackSyllabusModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, syllabusSchema, 8192) }

    suspend fun extractSyllabus(
        exam: ExamCategory,
        board: String,
        stream: String,
        academicYear: String,
        pastedText: String,
        attachments: List<SyllabusAttachmentInput>
    ): SyllabusExtractionPreview {
        val promptContent = content {
            text(
                """
                You are an academic syllabus parser for Indian examinations (${exam.label}, Board: ${board.ifBlank { "National" }}, Stream: ${stream.ifBlank { "N/A" }}, Year: $academicYear).
                Analyze ALL attached syllabus documents (PDFs, images, scanned pages, text) and pasted syllabus notes in one pass.
                STRICT RULES:
                1. Organize cleanly into Subjects -> Chapters -> Topics -> Subtopics.
                2. Detect duplicate chapters/topics across multiple files and list them in duplicateWarnings, keeping only deduplicated clean entries in subjects.
                3. Detect missing pages, cropped/unreadable images, or unclear portions and list them in uncertainPortions so the student can verify ONLY those unclear parts.
                4. NEVER invent missing syllabus topics that are not present in the provided input. If the input is a brief chapter list, keep topics strictly faithful to those chapters.
                5. Add chapter dependencies (prerequisites), estimated difficulty (EASY/MODERATE/HARD), realistic estimatedHours, and weightageNote ONLY where reliably known for ${exam.label}; otherwise leave weightageNote empty.
                6. Recommend realistic targetQuestions and pyqsTarget per topic aligned specifically to ${exam.label} strategy (do not mix NEET, JEE, and Board styles).
                """.trimIndent()
            )
            if (pastedText.isNotBlank()) {
                text("Pasted syllabus text from student:\n$pastedText")
            }
            attachments.forEach { att ->
                text("Attached file: ${att.displayName} (${att.mimeType})")
                att.pdfBytes?.let { inlineData(it, "application/pdf") }
                att.bitmap?.let { image(it) }
                att.extractedText?.takeIf { it.isNotBlank() }?.let { text(it) }
            }
        }

        val rawJson = streamJsonWithFallback(primarySyllabusModel, fallbackSyllabusModel, promptContent)
        if (rawJson.isBlank()) throw IllegalStateException("AI returned an empty syllabus response.")

        val root = JSONObject(rawJson)
        val notes = root.optString("detectedExamNotes", "")
        val duplicates = root.optJSONArray("duplicateWarnings")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
        } ?: emptyList()
        val uncertain = root.optJSONArray("uncertainPortions")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
        } ?: emptyList()

        val subjectsArr = root.optJSONArray("subjects")
        val subjects = mutableListOf<DraftSubject>()
        if (subjectsArr != null) {
            for (i in 0 until subjectsArr.length()) {
                val sObj = subjectsArr.getJSONObject(i)
                val chaptersArr = sObj.optJSONArray("chapters")
                val chapters = mutableListOf<DraftChapter>()
                if (chaptersArr != null) {
                    for (j in 0 until chaptersArr.length()) {
                        val cObj = chaptersArr.getJSONObject(j)
                        val deps = cObj.optJSONArray("dependencies")?.let { dArr ->
                            (0 until dArr.length()).mapNotNull { dArr.optString(it).takeIf(String::isNotBlank) }
                        } ?: emptyList()
                        val topicsArr = cObj.optJSONArray("topics")
                        val topics = mutableListOf<DraftTopic>()
                        if (topicsArr != null) {
                            for (k in 0 until topicsArr.length()) {
                                val tObj = topicsArr.getJSONObject(k)
                                val subs = tObj.optJSONArray("subtopics")?.let { stArr ->
                                    (0 until stArr.length()).mapNotNull { stArr.optString(it).takeIf(String::isNotBlank) }
                                } ?: emptyList()
                                topics.add(
                                    DraftTopic(
                                        id = StudyIdGen.makeId("top"),
                                        name = tObj.optString("name", "Topic ${k + 1}").trim(),
                                        subtopics = subs,
                                        estimatedMinutes = tObj.optLong("estimatedMinutes", 60L).coerceIn(15L, 600L),
                                        targetQuestions = tObj.optLong("targetQuestions", 35L).coerceIn(5L, 300L),
                                        pyqsTarget = tObj.optLong("pyqsTarget", 10L).coerceIn(0L, 100L)
                                    )
                                )
                            }
                        }
                        chapters.add(
                            DraftChapter(
                                id = StudyIdGen.makeId("chap"),
                                name = cObj.optString("name", "Chapter ${j + 1}").trim(),
                                difficulty = ChapterDifficulty.fromCode(cObj.optString("difficulty", "MODERATE")),
                                estimatedHours = cObj.optDouble("estimatedHours", 8.0).coerceIn(1.0, 120.0),
                                weightageNote = cObj.optString("weightageNote", ""),
                                dependencies = deps,
                                topics = topics
                            )
                        )
                    }
                }
                subjects.add(
                    DraftSubject(
                        id = StudyIdGen.makeId("sub"),
                        name = sObj.optString("name", "Subject ${i + 1}").trim(),
                        estimatedHours = sObj.optDouble("estimatedHours", chapters.sumOf { it.estimatedHours }).coerceIn(1.0, 1000.0),
                        weightageNote = sObj.optString("weightageNote", ""),
                        chapters = chapters
                    )
                )
            }
        }

        return SyllabusExtractionPreview(
            detectedExamNotes = notes,
            duplicateWarnings = duplicates,
            uncertainPortions = uncertain,
            subjects = subjects
        )
    }

    // --- 2. Full-Year 5-Phase AI Academic Roadmap ---

    private val roadmapSchema: Schema = Schema.obj(
        properties = mapOf(
            "phases" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "phaseNumber" to Schema.integer("1 to 5"),
                        "title" to Schema.string("Phase title"),
                        "description" to Schema.string("Phase goal and scope"),
                        "startDateKey" to Schema.string("YYYY-MM-DD"),
                        "endDateKey" to Schema.string("YYYY-MM-DD"),
                        "estimatedHours" to Schema.double("Hours allocated to this phase"),
                        "focusSubjects" to Schema.array(Schema.string()),
                        "keyMilestones" to Schema.array(Schema.string()),
                        "strategySummary" to Schema.string("Exam-specific lecture, textbook, practice, PYQ, revision, and test strategy")
                    )
                )
            )
        )
    )

    private val primaryRoadmapModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, roadmapSchema, 6144) }
    private val fallbackRoadmapModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, roadmapSchema, 6144) }

    suspend fun generateFullYearRoadmap(
        profile: StudentProfile,
        subjects: List<SyllabusSubject>,
        chapters: List<SyllabusChapter>,
        topics: List<SyllabusTopic>
    ): List<RoadmapPhase> {
        val today = StudyDates.todayKey()
        val daysLeft = StudyDates.daysRemainingUntil(profile.examDateMillis).coerceAtLeast(30L)
        val completedTopics = topics.count { it.status == "COMPLETED" }
        val syllabusSummary = subjects.joinToString("\n") { sub ->
            val subChaps = chapters.filter { it.subjectId == sub.id }
            "- ${sub.name} (${subChaps.size} chapters, ~${sub.estimatedHours.toInt()}h): " +
                subChaps.take(12).joinToString(", ") { "${it.name}[${it.difficulty}]" }
        }

        val prompt = content {
            text(
                """
                Create a personalized 5-phase full-year academic roadmap for a student preparing for ${profile.examEnum().label} (Board: ${profile.board.ifBlank { "N/A" }}, Stream: ${profile.stream.ifBlank { "N/A" }}, Academic Year: ${profile.academicYear}).
                Today's date: $today. Days remaining until exam: $daysLeft. Weekly study budget: ~${profile.defaultWeeklyHours}h/week.
                Progress so far: $completedTopics / ${topics.size} topics completed across ${subjects.size} subjects and ${chapters.size} chapters.
                Permanent Syllabus Summary:
                $syllabusSummary

                Required 5 Phases (adapt dates dynamically between $today and exam date; do not force identical timings):
                PHASE 1 – Concept Building and Syllabus Completion
                PHASE 2 – Question Practice and Chapter Completion
                PHASE 3 – Revision and Previous Year Questions
                PHASE 4 – Subject Tests and Full Mock Tests
                PHASE 5 – Final Revision and Examination Preparation

                Strictly apply ${profile.examEnum().label}-specific preparation logic (lectures, NCERT/textbooks, numericals, mechanisms, diagrams, answer writing, PYQs, spaced revisions, chapter tests, full mock tests).
                """.trimIndent()
            )
        }

        val rawJson = streamJsonWithFallback(primaryRoadmapModel, fallbackRoadmapModel, prompt)
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("phases") ?: throw IllegalStateException("AI roadmap response missing phases.")
        val result = mutableListOf<RoadmapPhase>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val focus = obj.optJSONArray("focusSubjects")?.let { a ->
                (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotBlank) }
            } ?: emptyList()
            val milestones = obj.optJSONArray("keyMilestones")?.let { a ->
                (0 until a.length()).mapNotNull { a.optString(it).takeIf(String::isNotBlank) }
            } ?: emptyList()
            result.add(
                RoadmapPhase(
                    phaseNumber = obj.optLong("phaseNumber", (i + 1).toLong()).coerceIn(1L, 5L),
                    title = obj.optString("title", "Phase ${i + 1}"),
                    description = obj.optString("description", ""),
                    startDateKey = obj.optString("startDateKey", today),
                    endDateKey = obj.optString("endDateKey", StudyDates.dateKeyOffset(30 * (i + 1))),
                    estimatedHours = obj.optDouble("estimatedHours", 80.0).coerceIn(5.0, 2000.0),
                    focusSubjects = focus,
                    keyMilestones = milestones,
                    strategySummary = obj.optString("strategySummary", "")
                )
            )
        }
        return result.sortedBy { it.phaseNumber }
    }

    // --- 3. Weekly Smart 7-Day Timetable Generation ---

    private val timetableSchema: Schema = Schema.obj(
        properties = mapOf(
            "overflowExplanation" to Schema.string("Clear explanation if available hours could not fit all desired items, or empty string if all fit."),
            "plannedQuestionsTotal" to Schema.integer("Total planned practice questions across the week"),
            "plannedPyqsTotal" to Schema.integer("Total planned PYQs across the week"),
            "tasks" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "dateKey" to Schema.string("YYYY-MM-DD within the requested week"),
                        "startTime" to Schema.string("HH:mm 24-hour format"),
                        "endTime" to Schema.string("HH:mm 24-hour format"),
                        "subjectName" to Schema.string("Exact subject name from permanent syllabus"),
                        "chapterName" to Schema.string("Exact chapter name from permanent syllabus"),
                        "topicName" to Schema.string("Specific topic or activity title"),
                        "activityType" to Schema.enumeration(
                            listOf(
                                "LECTURE", "TEXTBOOK_READING", "CONCEPT_LEARNING", "NOTES",
                                "QUESTION_PRACTICE", "PYQS", "REVISION", "CHAPTER_TEST", "MOCK_TEST", "BREAK"
                            )
                        ),
                        "estimatedMinutes" to Schema.integer("Duration in minutes (10 to 180)"),
                        "priority" to Schema.enumeration(listOf("HIGH", "MEDIUM", "LOW")),
                        "details" to Schema.string("Actionable study instructions including difficulty breakdown for question practice or NCERT/textbook sections."),
                        "targetQuestionCount" to Schema.integer("Target questions if QUESTION_PRACTICE or PYQS, else 0")
                    )
                )
            )
        )
    )

    private val primaryTimetableModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, timetableSchema, 8192) }
    private val fallbackTimetableModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, timetableSchema, 8192) }

    suspend fun generateWeeklySchedule(
        profile: StudentProfile,
        weekStartKey: String,
        totalWeeklyHours: Double,
        dailyHoursMap: Map<String, Double>,
        topics: List<SyllabusTopic>,
        previousWeekReport: WeeklyPlanAndReport?
    ): GeneratedWeeklySchedule {
        val weekDates = StudyDates.weekDateKeys(weekStartKey)
        val dayLabels = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
        val dailySpec = dayLabels.zip(weekDates).joinToString(", ") { (day, date) ->
            val hrs = dailyHoursMap[day] ?: (totalWeeklyHours / 7.0)
            "$day($date): ${String.format(java.util.Locale.US, "%.1f", hrs)}h"
        }

        val pendingTopics = topics
            .filter { it.status != "COMPLETED" }
            .sortedWith(compareBy({ it.status == "NEEDS_REVISION" }, { it.confidenceScore }, { it.orderIndex }))
            .take(25)

        val dueRevisions = topics
            .filter { it.nextRevisionDateKey.isNotBlank() && it.nextRevisionDateKey <= weekDates.last() }
            .take(10)

        val topicContext = pendingTopics.joinToString("\n") { t ->
            "- ${t.subjectName} > ${t.chapterName} > ${t.name} | status=${t.status} | est=${t.estimatedMinutes}m | Q=${t.attemptedQuestions}/${t.targetQuestions} | acc=${t.accuracyPercent.toInt()}% | conf=${t.confidenceScore}/5"
        }

        val revisionContext = if (dueRevisions.isEmpty()) "None due yet." else {
            dueRevisions.joinToString("\n") { t ->
                "- REVISE ${t.subjectName} > ${t.chapterName} > ${t.name} (Stage ${t.revisionStage}, due ${t.nextRevisionDateKey}, acc ${t.accuracyPercent.toInt()}%)"
            }
        }

        val prevAdjustment = previousWeekReport?.aiNextWeekAdjustments?.takeIf { it.isNotBlank() }
            ?: "First planned week — build steady rhythm."

        val examGuidance = when (profile.examEnum()) {
            ExamCategory.NEET_UG -> "NEET UG rules: Biology emphasizes NCERT reading + diagrams + Assertion-Reasoning + MCQs; Physics emphasizes lectures + formula notes + numericals + MCQs; Chemistry splits Physical numericals, Organic mechanisms, Inorganic NCERT."
            ExamCategory.JEE_MAIN -> "JEE Main rules: Speed + broad syllabus coverage, NCERT Inorganic Chemistry, structured numerical drills, chapter-wise PYQs."
            ExamCategory.JEE_ADVANCED -> "JEE Advanced rules: Deep multi-concept derivations, advanced problem sets, analytical Physics/Math sets, Organic synthesis."
            ExamCategory.CLASS_10_BOARD -> "Class 10 Board (${profile.board}) rules: Prescribed textbook exercises, Science diagrams & numericals, Mathematics problem sets, Social Science revision, answer-writing & sample papers."
            ExamCategory.CLASS_12_BOARD -> "Class 12 Board (${profile.board} - ${profile.stream}) rules: Textbook reading, derivations, numericals/case-studies, answer-writing practice, board sample & previous papers."
        }

        val prompt = content {
            text(
                """
                Generate a realistic, chronological 7-day study timetable for week starting $weekStartKey.
                Exam: ${profile.examEnum().label}. $examGuidance
                Student routine: Wake ${profile.sleepWakeHour}:${profile.sleepWakeMinute.toString().padStart(2, '0')}, Sleep ${profile.sleepBedtimeHour}:${profile.sleepBedtimeMinute.toString().padStart(2, '0')}, Preferred study start ${profile.preferredStudyStartHour}:00, Fixed commitments: ${profile.fixedCommitmentsSummary}.
                STRICT TIME BUDGET: Total study time across the 7 days MUST NOT exceed ${String.format(java.util.Locale.US, "%.1f", totalWeeklyHours)} hours.
                Daily availability: $dailySpec.
                Include short 10-15 min BREAK blocks between intense sessions (breaks do not count as study hours).
                Do NOT invent YouTube URLs.
                Do NOT schedule unrealistic question targets.
                If available hours are insufficient for everything pending, prioritize weak/high-impact topics and clearly explain what could not fit in overflowExplanation.

                Previous week AI adjustment guidance:
                $prevAdjustment

                Due Spaced-Repetition Revisions:
                $revisionContext

                Priority Topics from Permanent Saved Syllabus:
                $topicContext

                Generate 2 to 5 focused tasks per study day (roughly 20-32 total tasks across the 7 days, including breaks, lectures/readings, question practice, spaced revision, and 1 weekly/chapter test).
                """.trimIndent()
            )
        }

        val rawJson = streamJsonWithFallback(primaryTimetableModel, fallbackTimetableModel, prompt)
        val root = JSONObject(rawJson)
        val overflow = root.optString("overflowExplanation", "")
        val plannedQ = root.optLong("plannedQuestionsTotal", 0L).coerceAtLeast(0L)
        val plannedPyq = root.optLong("plannedPyqsTotal", 0L).coerceAtLeast(0L)
        val tasksArr = root.optJSONArray("tasks") ?: throw IllegalStateException("AI schedule missing tasks array.")

        val topicLookupByName = topics.associateBy { it.name.lowercase() }
        val resultTasks = mutableListOf<TimetableTask>()

        for (i in 0 until tasksArr.length()) {
            val obj = tasksArr.getJSONObject(i)
            val dateKey = obj.optString("dateKey", weekDates.first()).let { dk ->
                if (dk in weekDates) dk else weekDates[i % weekDates.size]
            }
            val tName = obj.optString("topicName", "Study Session")
            val matched = topicLookupByName[tName.lowercase()]
                ?: topics.firstOrNull {
                    it.subjectName.equals(obj.optString("subjectName", ""), ignoreCase = true) &&
                        it.chapterName.equals(obj.optString("chapterName", ""), ignoreCase = true)
                }

            resultTasks.add(
                TimetableTask(
                    weekStartKey = weekStartKey,
                    dateKey = dateKey,
                    startTime = obj.optString("startTime", "08:00").take(10),
                    endTime = obj.optString("endTime", "09:00").take(10),
                    subjectId = matched?.subjectId ?: "",
                    subjectName = obj.optString("subjectName", matched?.subjectName ?: "General"),
                    chapterId = matched?.chapterId ?: "",
                    chapterName = obj.optString("chapterName", matched?.chapterName ?: ""),
                    topicId = matched?.id ?: "",
                    topicName = tName,
                    activityType = ActivityType.fromCode(obj.optString("activityType", "CONCEPT_LEARNING")).code,
                    estimatedMinutes = obj.optLong("estimatedMinutes", 45L).coerceIn(10L, 180L),
                    priority = TaskPriority.fromCode(obj.optString("priority", "MEDIUM")).code,
                    status = TaskStatus.PENDING.code,
                    details = obj.optString("details", ""),
                    targetQuestionCount = obj.optLong("targetQuestionCount", 0L).coerceIn(0L, 200L)
                )
            )
        }

        val computedQ = resultTasks.filter { it.activityType == "QUESTION_PRACTICE" }.sumOf { it.targetQuestionCount }
        val computedPyq = resultTasks.filter { it.activityType == "PYQS" }.sumOf { it.targetQuestionCount }

        return GeneratedWeeklySchedule(
            tasks = resultTasks.sortedWith(compareBy({ it.dateKey }, { it.startTime })),
            overflowExplanation = overflow,
            plannedQuestionsTotal = maxOf(plannedQ, computedQ),
            plannedPyqsTotal = maxOf(plannedPyq, computedPyq)
        )
    }

    // --- 4. Original AI-Generated Practice Test Questions ---

    private val testQuestionsSchema: Schema = Schema.obj(
        properties = mapOf(
            "pyqReferenceNote" to Schema.string("Clarification noting these are original AI practice questions and referencing official archive portals for PYQs."),
            "questions" to Schema.array(
                Schema.obj(
                    properties = mapOf(
                        "prompt" to Schema.string("Clear exam-standard question stem"),
                        "options" to Schema.array(Schema.string(), "Exactly 4 distinct answer choices"),
                        "correctIndex" to Schema.integer("0, 1, 2, or 3"),
                        "explanation" to Schema.string("Concise step-by-step solution and concept explanation"),
                        "chapterName" to Schema.string("Chapter name"),
                        "topicName" to Schema.string("Specific topic tested"),
                        "difficulty" to Schema.enumeration(listOf("BASIC", "MODERATE", "ADVANCED"))
                    )
                )
            )
        )
    )

    private val primaryTestModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, testQuestionsSchema, 8192) }
    private val fallbackTestModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, testQuestionsSchema, 8192) }

    suspend fun generateOriginalTestQuestions(
        exam: ExamCategory,
        board: String,
        subjectName: String,
        chapters: List<String>,
        questionCount: Int
    ): Pair<String, List<TestQuestionItem>> {
        val count = questionCount.coerceIn(5, 25)
        val prompt = content {
            text(
                """
                Create $count ORIGINAL, academically accurate multiple-choice practice questions for ${exam.label} (Board: ${board.ifBlank { "National" }}).
                Subject: $subjectName
                Chapters covered: ${chapters.joinToString(", ").ifBlank { subjectName }}
                Rules:
                - Include a balanced mix of BASIC, MODERATE, and ADVANCED questions appropriate for ${exam.label}.
                - Every question must have exactly 4 clear options, one mathematically/scientifically verified correctIndex (0..3), and a crisp step-by-step explanation.
                - NEVER falsely label these as official PYQs; explicitly state in pyqReferenceNote that these are original AI-generated practice questions calibrated to the student's syllabus, and point students to official NTA / CBSE / ICSE / State Board archives for authentic past-year papers.
                """.trimIndent()
            )
        }

        val rawJson = streamJsonWithFallback(primaryTestModel, fallbackTestModel, prompt)
        val root = JSONObject(rawJson)
        val refNote = root.optString(
            "pyqReferenceNote",
            "Original AI-generated practice questions. For official past papers, consult NTA, CBSE, or your official state board archive."
        )
        val arr = root.optJSONArray("questions") ?: throw IllegalStateException("AI test response missing questions.")
        val items = mutableListOf<TestQuestionItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val optsArr = obj.optJSONArray("options")
            val opts = if (optsArr != null) {
                (0 until optsArr.length()).map { optsArr.optString(it) }.take(4)
            } else {
                listOf("Option A", "Option B", "Option C", "Option D")
            }
            if (opts.size >= 4) {
                items.add(
                    TestQuestionItem(
                        index = i.toLong(),
                        prompt = obj.optString("prompt", ""),
                        options = opts,
                        correctIndex = obj.optLong("correctIndex", 0L).coerceIn(0L, 3L),
                        selectedIndex = -1L,
                        markedForReview = false,
                        explanation = obj.optString("explanation", ""),
                        chapterName = obj.optString("chapterName", chapters.firstOrNull() ?: subjectName),
                        topicName = obj.optString("topicName", subjectName),
                        difficulty = obj.optString("difficulty", "MODERATE")
                    )
                )
            }
        }
        return refNote to items
    }

    // --- 5. Detailed AI Weekly Planned vs Actual Performance Report ---

    private val weeklyReportSchema: Schema = Schema.obj(
        properties = mapOf(
            "wentWell" to Schema.string("1. What went well this week"),
            "incomplete" to Schema.string("2. What was incomplete, stated constructively without shaming"),
            "attentionSubjects" to Schema.string("3. Which subjects need attention"),
            "weakChapters" to Schema.string("4. Which chapters/topics are weak based on accuracy and tests"),
            "lectureBalance" to Schema.string("5. Whether lecture time is excessive vs active practice"),
            "practiceSufficiency" to Schema.string("6. Whether question practice and PYQs are sufficient"),
            "nextWeekAdjustments" to Schema.string("7. Concrete changes to apply automatically to next week's timetable")
        )
    )

    private val primaryReportModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, weeklyReportSchema, 4096) }
    private val fallbackReportModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, weeklyReportSchema, 4096) }

    suspend fun generateWeeklyReport(
        profile: StudentProfile,
        weekSummaryText: String
    ): GeneratedWeeklyReport {
        val prompt = content {
            text(
                """
                You are an empathetic, data-driven academic coach for ${profile.examEnum().label}.
                Analyze the student's Planned vs Actual performance for the week below.
                NEVER shame, scold, or punish the student for incomplete targets — be encouraging, honest, and practical.
                Provide clear, concise insights across all 7 required dimensions.

                Weekly Metrics & Context:
                $weekSummaryText
                """.trimIndent()
            )
        }

        val rawJson = streamJsonWithFallback(primaryReportModel, fallbackReportModel, prompt)
        val root = JSONObject(rawJson)
        return GeneratedWeeklyReport(
            wentWell = root.optString("wentWell", ""),
            incomplete = root.optString("incomplete", ""),
            attentionSubjects = root.optString("attentionSubjects", ""),
            weakChapters = root.optString("weakChapters", ""),
            lectureBalance = root.optString("lectureBalance", ""),
            practiceSufficiency = root.optString("practiceSufficiency", ""),
            nextWeekAdjustments = root.optString("nextWeekAdjustments", "")
        )
    }
}
