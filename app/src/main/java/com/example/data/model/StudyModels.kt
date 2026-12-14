package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class ExamCategory(
    val code: String,
    val label: String,
    val shortLabel: String,
    val defaultSubjects: List<String>,
    val supportsBoard: Boolean,
    val supportsStream: Boolean
) {
    NEET_UG(
        code = "NEET_UG",
        label = "NEET UG",
        shortLabel = "NEET UG",
        defaultSubjects = listOf("Physics", "Chemistry", "Biology"),
        supportsBoard = false,
        supportsStream = false
    ),
    JEE_MAIN(
        code = "JEE_MAIN",
        label = "JEE Main",
        shortLabel = "JEE Main",
        defaultSubjects = listOf("Physics", "Chemistry", "Mathematics"),
        supportsBoard = false,
        supportsStream = false
    ),
    JEE_ADVANCED(
        code = "JEE_ADVANCED",
        label = "JEE Advanced",
        shortLabel = "JEE Adv",
        defaultSubjects = listOf("Physics", "Chemistry", "Mathematics"),
        supportsBoard = false,
        supportsStream = false
    ),
    CLASS_10_BOARD(
        code = "CLASS_10_BOARD",
        label = "Class 10 Board",
        shortLabel = "Class 10",
        defaultSubjects = listOf("Mathematics", "Science", "Social Science", "English"),
        supportsBoard = true,
        supportsStream = false
    ),
    CLASS_12_BOARD(
        code = "CLASS_12_BOARD",
        label = "Class 12 Board",
        shortLabel = "Class 12",
        defaultSubjects = listOf("Physics", "Chemistry", "Mathematics", "English"),
        supportsBoard = true,
        supportsStream = true
    );

    companion object {
        fun fromCode(raw: String): ExamCategory =
            entries.firstOrNull { it.code == raw } ?: NEET_UG

        fun subjectsForClass12Stream(stream: String): List<String> = when (stream) {
            "Commerce" -> listOf("Accountancy", "Business Studies", "Economics", "English", "Mathematics")
            "Arts / Humanities" -> listOf("History", "Political Science", "Geography", "Economics", "English")
            else -> listOf("Physics", "Chemistry", "Mathematics", "Biology", "English")
        }
    }
}

enum class TopicStatus(val code: String, val label: String) {
    NOT_STARTED("NOT_STARTED", "Not Started"),
    IN_PROGRESS("IN_PROGRESS", "In Progress"),
    COMPLETED("COMPLETED", "Completed"),
    NEEDS_REVISION("NEEDS_REVISION", "Needs Revision");

    companion object {
        fun fromCode(raw: String): TopicStatus =
            entries.firstOrNull { it.code == raw } ?: NOT_STARTED
    }
}

enum class ChapterDifficulty(val code: String, val label: String) {
    EASY("EASY", "Easy"),
    MODERATE("MODERATE", "Moderate"),
    HARD("HARD", "Hard");

    companion object {
        fun fromCode(raw: String): ChapterDifficulty =
            entries.firstOrNull { it.code == raw } ?: MODERATE
    }
}

enum class ActivityType(val code: String, val label: String) {
    LECTURE("LECTURE", "Lecture"),
    TEXTBOOK_READING("TEXTBOOK_READING", "Textbook / NCERT"),
    CONCEPT_LEARNING("CONCEPT_LEARNING", "Concept Learning"),
    NOTES("NOTES", "Short Notes & Formulas"),
    QUESTION_PRACTICE("QUESTION_PRACTICE", "Question Practice"),
    PYQS("PYQS", "PYQ Practice"),
    REVISION("REVISION", "Spaced Revision"),
    CHAPTER_TEST("CHAPTER_TEST", "Chapter Test"),
    MOCK_TEST("MOCK_TEST", "Mock Test"),
    BREAK("BREAK", "Rest Break");

    companion object {
        fun fromCode(raw: String): ActivityType =
            entries.firstOrNull { it.code == raw } ?: CONCEPT_LEARNING
    }
}

enum class TaskPriority(val code: String, val label: String) {
    HIGH("HIGH", "High"),
    MEDIUM("MEDIUM", "Medium"),
    LOW("LOW", "Low");

    companion object {
        fun fromCode(raw: String): TaskPriority =
            entries.firstOrNull { it.code == raw } ?: MEDIUM
    }
}

enum class TaskStatus(val code: String, val label: String) {
    PENDING("PENDING", "Pending"),
    IN_PROGRESS("IN_PROGRESS", "In Progress"),
    COMPLETED("COMPLETED", "Completed"),
    SKIPPED("SKIPPED", "Skipped"),
    MISSED("MISSED", "Missed");

    companion object {
        fun fromCode(raw: String): TaskStatus =
            entries.firstOrNull { it.code == raw } ?: PENDING
    }
}

enum class TestType(val code: String, val label: String) {
    TOPIC_TEST("TOPIC_TEST", "Topic Test"),
    CHAPTER_TEST("CHAPTER_TEST", "Chapter Test"),
    SUBJECT_TEST("SUBJECT_TEST", "Subject Test"),
    WEEKLY_TEST("WEEKLY_TEST", "Weekly Test"),
    MIXED_TEST("MIXED_TEST", "Mixed-Topic Test"),
    FULL_MOCK("FULL_MOCK", "Full Mock Test");

    companion object {
        fun fromCode(raw: String): TestType =
            entries.firstOrNull { it.code == raw } ?: CHAPTER_TEST
    }
}

object StudyIdGen {
    fun makeId(prefix: String): String {
        val raw = UUID.randomUUID().toString().replace("-", "").take(14)
        return "${prefix}_$raw"
    }
}

object StudyDates {
    private val keyFormat get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val displayFormat get() = SimpleDateFormat("EEE, dd MMM yyyy", Locale.US)
    private val shortDisplayFormat get() = SimpleDateFormat("EEE, dd MMM", Locale.US)

    fun todayKey(): String = keyFormat.format(Date())

    fun todayDisplay(): String = displayFormat.format(Date())

    fun dateKeyOffset(daysOffset: Int, fromDateKey: String? = null): String {
        val cal = Calendar.getInstance()
        if (!fromDateKey.isNullOrBlank()) {
            try {
                val parsed = keyFormat.parse(fromDateKey)
                if (parsed != null) cal.time = parsed
            } catch (_: Exception) {
            }
        }
        cal.add(Calendar.DAY_OF_YEAR, daysOffset)
        return keyFormat.format(cal.time)
    }

    fun formatShortDate(dateKey: String): String = try {
        val parsed = keyFormat.parse(dateKey)
        if (parsed != null) shortDisplayFormat.format(parsed) else dateKey
    } catch (_: Exception) {
        dateKey
    }

    fun currentWeekStartKey(): String {
        val cal = Calendar.getInstance()
        cal.firstDayOfWeek = Calendar.MONDAY
        val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
        val delta = if (dayOfWeek == Calendar.SUNDAY) -6 else Calendar.MONDAY - dayOfWeek
        cal.add(Calendar.DAY_OF_YEAR, delta)
        return keyFormat.format(cal.time)
    }

    fun weekDateKeys(weekStartKey: String): List<String> =
        (0..6).map { offset -> dateKeyOffset(offset, weekStartKey) }

    fun daysRemainingUntil(examDateMillis: Long): Long {
        if (examDateMillis <= 0L) return 0L
        val diff = examDateMillis - System.currentTimeMillis()
        return (diff / 86_400_000L).coerceAtLeast(0L)
    }

    fun nextSpacedRevisionDateKey(stage: Int): String {
        val days = when (stage) {
            0 -> 1
            1 -> 3
            2 -> 7
            3 -> 14
            else -> 21
        }
        return dateKeyOffset(days)
    }
}

@Keep
@IgnoreExtraProperties
data class StudentProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Student",
    val examCategory: String = ExamCategory.NEET_UG.code,
    val board: String = "",
    val stream: String = "",
    val academicYear: String = "2026-27",
    val examDateMillis: Long = System.currentTimeMillis() + 180L * 86_400_000L,
    val syllabusConfirmed: Boolean = false,
    val sleepBedtimeHour: Long = 23L,
    val sleepBedtimeMinute: Long = 0L,
    val sleepWakeHour: Long = 6L,
    val sleepWakeMinute: Long = 30L,
    val preferredStudyStartHour: Long = 7L,
    val fixedCommitmentsSummary: String = "School / Coaching: 09:00-15:00",
    val defaultWeeklyHours: Double = 35.0,
    val currentStreakDays: Long = 0L,
    val lastStudyDateKey: String = "",
    val quietHoursEnabled: Boolean = true,
    val reminderAdvanceMinutes: Long = 10L,
    val reminderSoundEnabled: Boolean = true,
    val reminderVibrationEnabled: Boolean = true,
    val notifAdvanceEnabled: Boolean = true,
    val notifSessionStartEnabled: Boolean = true,
    val notifMissedEnabled: Boolean = true,
    val notifRevisionEnabled: Boolean = true,
    val notifTestEnabled: Boolean = true,
    val notifDailySummaryEnabled: Boolean = true,
    val notifWeeklyPlanEnabled: Boolean = true,
    val notifWeeklyReportEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun examEnum(): ExamCategory = ExamCategory.fromCode(examCategory)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "displayName" to displayName.trim().ifBlank { "Student" }.take(80),
        "examCategory" to examCategory,
        "board" to board.take(60),
        "stream" to stream.take(40),
        "academicYear" to academicYear.ifBlank { "2026-27" }.take(20),
        "examDateMillis" to examDateMillis.coerceAtLeast(0L),
        "syllabusConfirmed" to syllabusConfirmed,
        "sleepBedtimeHour" to sleepBedtimeHour.coerceIn(0L, 23L),
        "sleepBedtimeMinute" to sleepBedtimeMinute.coerceIn(0L, 59L),
        "sleepWakeHour" to sleepWakeHour.coerceIn(0L, 23L),
        "sleepWakeMinute" to sleepWakeMinute.coerceIn(0L, 59L),
        "preferredStudyStartHour" to preferredStudyStartHour.coerceIn(0L, 23L),
        "fixedCommitmentsSummary" to fixedCommitmentsSummary.take(300),
        "defaultWeeklyHours" to defaultWeeklyHours.coerceIn(0.0, 140.0),
        "currentStreakDays" to currentStreakDays.coerceAtLeast(0L),
        "lastStudyDateKey" to lastStudyDateKey.take(16),
        "quietHoursEnabled" to quietHoursEnabled,
        "reminderAdvanceMinutes" to reminderAdvanceMinutes.coerceIn(1L, 60L),
        "reminderSoundEnabled" to reminderSoundEnabled,
        "reminderVibrationEnabled" to reminderVibrationEnabled,
        "notifAdvanceEnabled" to notifAdvanceEnabled,
        "notifSessionStartEnabled" to notifSessionStartEnabled,
        "notifMissedEnabled" to notifMissedEnabled,
        "notifRevisionEnabled" to notifRevisionEnabled,
        "notifTestEnabled" to notifTestEnabled,
        "notifDailySummaryEnabled" to notifDailySummaryEnabled,
        "notifWeeklyPlanEnabled" to notifWeeklyPlanEnabled,
        "notifWeeklyReportEnabled" to notifWeeklyReportEnabled,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class SyllabusSubject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val examCategory: String = ExamCategory.NEET_UG.code,
    val estimatedHours: Double = 40.0,
    val weightageNote: String = "",
    val orderIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "name" to name.trim().ifBlank { "Subject" }.take(100),
        "examCategory" to examCategory.take(40),
        "estimatedHours" to estimatedHours.coerceIn(0.0, 2000.0),
        "weightageNote" to weightageNote.take(200),
        "orderIndex" to orderIndex.coerceIn(0L, 200L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class SyllabusChapter(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val name: String = "",
    val difficulty: String = ChapterDifficulty.MODERATE.code,
    val estimatedHours: Double = 8.0,
    val weightageNote: String = "",
    val dependencies: List<String> = emptyList(),
    val lectureUrl: String = "",
    val orderIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun difficultyEnum(): ChapterDifficulty = ChapterDifficulty.fromCode(difficulty)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "subjectId" to subjectId,
        "subjectName" to subjectName.trim().ifBlank { "Subject" }.take(100),
        "name" to name.trim().ifBlank { "Chapter" }.take(140),
        "difficulty" to difficultyEnum().code,
        "estimatedHours" to estimatedHours.coerceIn(0.0, 300.0),
        "weightageNote" to weightageNote.take(160),
        "dependencies" to dependencies.take(20),
        "lectureUrl" to lectureUrl.take(400),
        "orderIndex" to orderIndex.coerceIn(0L, 500L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class SyllabusTopic(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val chapterId: String = "",
    val chapterName: String = "",
    val name: String = "",
    val subtopics: List<String> = emptyList(),
    val status: String = TopicStatus.NOT_STARTED.code,
    val estimatedMinutes: Long = 60L,
    val lectureRequired: Boolean = true,
    val lectureCompleted: Boolean = false,
    val lectureUrl: String = "",
    val readingRequired: Boolean = true,
    val readingCompleted: Boolean = false,
    val notesCompleted: Boolean = false,
    val targetQuestions: Long = 40L,
    val attemptedQuestions: Long = 0L,
    val correctQuestions: Long = 0L,
    val incorrectQuestions: Long = 0L,
    val unattemptedQuestions: Long = 0L,
    val pyqsTarget: Long = 15L,
    val pyqsCompleted: Long = 0L,
    val basicAttempted: Long = 0L,
    val basicCorrect: Long = 0L,
    val moderateAttempted: Long = 0L,
    val moderateCorrect: Long = 0L,
    val advancedAttempted: Long = 0L,
    val advancedCorrect: Long = 0L,
    val revisionStage: Long = 0L,
    val nextRevisionDateKey: String = "",
    val confidenceScore: Long = 3L,
    val orderIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): TopicStatus = TopicStatus.fromCode(status)

    val accuracyPercent: Double
        get() = if (attemptedQuestions > 0) (correctQuestions.toDouble() / attemptedQuestions.toDouble()) * 100.0 else 0.0

    val remainingQuestions: Long
        get() = (targetQuestions - attemptedQuestions).coerceAtLeast(0L)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "subjectId" to subjectId,
        "subjectName" to subjectName.trim().ifBlank { "Subject" }.take(100),
        "chapterId" to chapterId,
        "chapterName" to chapterName.trim().ifBlank { "Chapter" }.take(140),
        "name" to name.trim().ifBlank { "Topic" }.take(160),
        "subtopics" to subtopics.take(40),
        "status" to statusEnum().code,
        "estimatedMinutes" to estimatedMinutes.coerceIn(5L, 10000L),
        "lectureRequired" to lectureRequired,
        "lectureCompleted" to lectureCompleted,
        "lectureUrl" to lectureUrl.take(400),
        "readingRequired" to readingRequired,
        "readingCompleted" to readingCompleted,
        "notesCompleted" to notesCompleted,
        "targetQuestions" to targetQuestions.coerceIn(0L, 5000L),
        "attemptedQuestions" to attemptedQuestions.coerceIn(0L, 50000L),
        "correctQuestions" to correctQuestions.coerceIn(0L, 50000L),
        "incorrectQuestions" to incorrectQuestions.coerceIn(0L, 50000L),
        "unattemptedQuestions" to unattemptedQuestions.coerceIn(0L, 50000L),
        "pyqsTarget" to pyqsTarget.coerceIn(0L, 2000L),
        "pyqsCompleted" to pyqsCompleted.coerceIn(0L, 20000L),
        "basicAttempted" to basicAttempted.coerceIn(0L, 10000L),
        "basicCorrect" to basicCorrect.coerceIn(0L, 10000L),
        "moderateAttempted" to moderateAttempted.coerceIn(0L, 10000L),
        "moderateCorrect" to moderateCorrect.coerceIn(0L, 10000L),
        "advancedAttempted" to advancedAttempted.coerceIn(0L, 10000L),
        "advancedCorrect" to advancedCorrect.coerceIn(0L, 10000L),
        "revisionStage" to revisionStage.coerceIn(0L, 20L),
        "nextRevisionDateKey" to nextRevisionDateKey.take(16),
        "confidenceScore" to confidenceScore.coerceIn(1L, 5L),
        "orderIndex" to orderIndex.coerceIn(0L, 1000L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class RoadmapPhase(
    @DocumentId val id: String = "",
    val userId: String = "",
    val phaseNumber: Long = 1L,
    val title: String = "",
    val description: String = "",
    val startDateKey: String = "",
    val endDateKey: String = "",
    val estimatedHours: Double = 100.0,
    val focusSubjects: List<String> = emptyList(),
    val keyMilestones: List<String> = emptyList(),
    val strategySummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "phaseNumber" to phaseNumber.coerceIn(1L, 5L),
        "title" to title.trim().ifBlank { "Phase $phaseNumber" }.take(140),
        "description" to description.take(1500),
        "startDateKey" to startDateKey.take(20),
        "endDateKey" to endDateKey.take(20),
        "estimatedHours" to estimatedHours.coerceIn(0.0, 3000.0),
        "focusSubjects" to focusSubjects.take(20),
        "keyMilestones" to keyMilestones.take(20),
        "strategySummary" to strategySummary.take(2000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class TimetableTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val weekStartKey: String = StudyDates.currentWeekStartKey(),
    val dateKey: String = StudyDates.todayKey(),
    val startTime: String = "08:00",
    val endTime: String = "09:00",
    val subjectId: String = "",
    val subjectName: String = "",
    val chapterId: String = "",
    val chapterName: String = "",
    val topicId: String = "",
    val topicName: String = "",
    val activityType: String = ActivityType.CONCEPT_LEARNING.code,
    val estimatedMinutes: Long = 60L,
    val actualMinutes: Long = 0L,
    val priority: String = TaskPriority.MEDIUM.code,
    val status: String = TaskStatus.PENDING.code,
    val details: String = "",
    val targetQuestionCount: Long = 0L,
    val lectureLink: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun activityEnum(): ActivityType = ActivityType.fromCode(activityType)
    fun priorityEnum(): TaskPriority = TaskPriority.fromCode(priority)
    fun statusEnum(): TaskStatus = TaskStatus.fromCode(status)

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "weekStartKey" to weekStartKey.take(16),
        "dateKey" to dateKey.take(16),
        "startTime" to startTime.take(10),
        "endTime" to endTime.take(10),
        "subjectId" to subjectId.take(128),
        "subjectName" to subjectName.trim().ifBlank { "General" }.take(100),
        "chapterId" to chapterId.take(128),
        "chapterName" to chapterName.take(140),
        "topicId" to topicId.take(128),
        "topicName" to topicName.trim().ifBlank { "Study Session" }.take(160),
        "activityType" to activityEnum().code,
        "estimatedMinutes" to estimatedMinutes.coerceIn(5L, 600L),
        "actualMinutes" to actualMinutes.coerceIn(0L, 1440L),
        "priority" to priorityEnum().code,
        "status" to statusEnum().code,
        "details" to details.take(1200),
        "targetQuestionCount" to targetQuestionCount.coerceIn(0L, 1000L),
        "lectureLink" to lectureLink.take(400),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class StudySession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mode: String = "STOPWATCH",
    val dateKey: String = StudyDates.todayKey(),
    val weekStartKey: String = StudyDates.currentWeekStartKey(),
    val subjectId: String = "",
    val subjectName: String = "",
    val chapterId: String = "",
    val chapterName: String = "",
    val topicId: String = "",
    val topicName: String = "",
    val linkedTaskId: String = "",
    val startedAtEpochMs: Long = 0L,
    val endedAtEpochMs: Long = 0L,
    val durationSeconds: Long = 1L,
    val lapSeconds: List<Long> = emptyList(),
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "mode" to if (mode == "TIMER") "TIMER" else "STOPWATCH",
        "dateKey" to dateKey.take(16),
        "weekStartKey" to weekStartKey.take(16),
        "subjectId" to subjectId.take(128),
        "subjectName" to subjectName.take(100),
        "chapterId" to chapterId.take(128),
        "chapterName" to chapterName.take(140),
        "topicId" to topicId.take(128),
        "topicName" to topicName.take(160),
        "linkedTaskId" to linkedTaskId.take(128),
        "startedAtEpochMs" to startedAtEpochMs.coerceAtLeast(0L),
        "endedAtEpochMs" to endedAtEpochMs.coerceAtLeast(startedAtEpochMs),
        "durationSeconds" to durationSeconds.coerceIn(1L, 86400L),
        "lapSeconds" to lapSeconds.take(50),
        "notes" to notes.take(500),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class TestQuestionItem(
    val index: Long = 0L,
    val prompt: String = "",
    val options: List<String> = emptyList(),
    val correctIndex: Long = 0L,
    val selectedIndex: Long = -1L,
    val markedForReview: Boolean = false,
    val explanation: String = "",
    val chapterName: String = "",
    val topicName: String = "",
    val difficulty: String = "MODERATE"
) {
    fun toMap(): Map<String, Any> = mapOf(
        "index" to index,
        "prompt" to prompt.take(800),
        "options" to options.take(4),
        "correctIndex" to correctIndex.coerceIn(0L, 3L),
        "selectedIndex" to selectedIndex.coerceIn(-1L, 3L),
        "markedForReview" to markedForReview,
        "explanation" to explanation.take(800),
        "chapterName" to chapterName.take(140),
        "topicName" to topicName.take(140),
        "difficulty" to difficulty.take(20)
    )

    companion object {
        fun fromMap(map: Map<String, Any?>): TestQuestionItem = TestQuestionItem(
            index = (map["index"] as? Number)?.toLong() ?: 0L,
            prompt = map["prompt"] as? String ?: "",
            options = (map["options"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
            correctIndex = (map["correctIndex"] as? Number)?.toLong() ?: 0L,
            selectedIndex = (map["selectedIndex"] as? Number)?.toLong() ?: -1L,
            markedForReview = map["markedForReview"] as? Boolean ?: false,
            explanation = map["explanation"] as? String ?: "",
            chapterName = map["chapterName"] as? String ?: "",
            topicName = map["topicName"] as? String ?: "",
            difficulty = map["difficulty"] as? String ?: "MODERATE"
        )
    }
}

@Keep
@IgnoreExtraProperties
data class AcademicTest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val testType: String = TestType.CHAPTER_TEST.code,
    val examCategory: String = ExamCategory.NEET_UG.code,
    val subjectName: String = "",
    val chaptersIncluded: List<String> = emptyList(),
    val totalQuestions: Long = 10L,
    val maxMarks: Double = 40.0,
    val durationMinutes: Long = 20L,
    val positiveMarks: Double = 4.0,
    val negativeMarks: Double = 1.0,
    val scheduledDateKey: String = StudyDates.todayKey(),
    val status: String = "SCHEDULED",
    val marksObtained: Double = 0.0,
    val correctCount: Long = 0L,
    val incorrectCount: Long = 0L,
    val unattemptedCount: Long = 0L,
    val accuracyPercent: Double = 0.0,
    val weakTopics: List<String> = emptyList(),
    val recommendedRevision: String = "",
    val pyqReferenceNote: String = "Original AI-generated practice questions calibrated to syllabus. Official PYQs should be verified via NTA / CBSE / ICSE archives.",
    val questions: List<Map<String, Any?>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedQuestions(): List<TestQuestionItem> = questions.map { TestQuestionItem.fromMap(it) }

    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "title" to title.trim().ifBlank { "Practice Test" }.take(160),
        "testType" to TestType.fromCode(testType).code,
        "examCategory" to examCategory.take(40),
        "subjectName" to subjectName.trim().ifBlank { "General" }.take(100),
        "chaptersIncluded" to chaptersIncluded.take(50),
        "totalQuestions" to totalQuestions.coerceIn(1L, 300L),
        "maxMarks" to maxMarks.coerceIn(1.0, 1500.0),
        "durationMinutes" to durationMinutes.coerceIn(5L, 360L),
        "positiveMarks" to positiveMarks.coerceIn(0.0, 20.0),
        "negativeMarks" to negativeMarks.coerceIn(0.0, 10.0),
        "scheduledDateKey" to scheduledDateKey.take(16),
        "status" to if (status in listOf("SCHEDULED", "IN_PROGRESS", "COMPLETED")) status else "SCHEDULED",
        "marksObtained" to marksObtained.coerceIn(-500.0, 1500.0),
        "correctCount" to correctCount.coerceIn(0L, 300L),
        "incorrectCount" to incorrectCount.coerceIn(0L, 300L),
        "unattemptedCount" to unattemptedCount.coerceIn(0L, 300L),
        "accuracyPercent" to accuracyPercent.coerceIn(0.0, 100.0),
        "weakTopics" to weakTopics.take(30),
        "recommendedRevision" to recommendedRevision.take(2000),
        "pyqReferenceNote" to pyqReferenceNote.take(800),
        "questions" to questions.take(60),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class WeeklyPlanAndReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val weekStartKey: String = StudyDates.currentWeekStartKey(),
    val plannedTotalHours: Double = 30.0,
    val dailyPlannedHours: Map<String, Double> = emptyMap(),
    val overflowExplanation: String = "",
    val plannedChaptersCount: Long = 0L,
    val plannedTopicsCount: Long = 0L,
    val plannedLecturesCount: Long = 0L,
    val plannedReadingsCount: Long = 0L,
    val plannedQuestionsCount: Long = 0L,
    val plannedPyqsCount: Long = 0L,
    val plannedRevisionsCount: Long = 0L,
    val plannedTestsCount: Long = 0L,
    val actualHours: Double = 0.0,
    val actualChaptersCount: Long = 0L,
    val actualTopicsCount: Long = 0L,
    val actualLecturesCount: Long = 0L,
    val actualReadingsCount: Long = 0L,
    val actualQuestionsCount: Long = 0L,
    val actualPyqsCount: Long = 0L,
    val actualRevisionsCount: Long = 0L,
    val actualTestsCount: Long = 0L,
    val aiReportGenerated: Boolean = false,
    val aiWentWell: String = "",
    val aiIncomplete: String = "",
    val aiAttentionSubjects: String = "",
    val aiWeakChapters: String = "",
    val aiLectureBalance: String = "",
    val aiPracticeSufficiency: String = "",
    val aiNextWeekAdjustments: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "weekStartKey" to weekStartKey.take(16),
        "plannedTotalHours" to plannedTotalHours.coerceIn(0.0, 168.0),
        "dailyPlannedHours" to dailyPlannedHours,
        "overflowExplanation" to overflowExplanation.take(1500),
        "plannedChaptersCount" to plannedChaptersCount.coerceIn(0L, 200L),
        "plannedTopicsCount" to plannedTopicsCount.coerceIn(0L, 500L),
        "plannedLecturesCount" to plannedLecturesCount.coerceIn(0L, 200L),
        "plannedReadingsCount" to plannedReadingsCount.coerceIn(0L, 200L),
        "plannedQuestionsCount" to plannedQuestionsCount.coerceIn(0L, 10000L),
        "plannedPyqsCount" to plannedPyqsCount.coerceIn(0L, 5000L),
        "plannedRevisionsCount" to plannedRevisionsCount.coerceIn(0L, 200L),
        "plannedTestsCount" to plannedTestsCount.coerceIn(0L, 50L),
        "actualHours" to actualHours.coerceIn(0.0, 168.0),
        "actualChaptersCount" to actualChaptersCount.coerceIn(0L, 200L),
        "actualTopicsCount" to actualTopicsCount.coerceIn(0L, 500L),
        "actualLecturesCount" to actualLecturesCount.coerceIn(0L, 200L),
        "actualReadingsCount" to actualReadingsCount.coerceIn(0L, 200L),
        "actualQuestionsCount" to actualQuestionsCount.coerceIn(0L, 50000L),
        "actualPyqsCount" to actualPyqsCount.coerceIn(0L, 20000L),
        "actualRevisionsCount" to actualRevisionsCount.coerceIn(0L, 200L),
        "actualTestsCount" to actualTestsCount.coerceIn(0L, 50L),
        "aiReportGenerated" to aiReportGenerated,
        "aiWentWell" to aiWentWell.take(1500),
        "aiIncomplete" to aiIncomplete.take(1500),
        "aiAttentionSubjects" to aiAttentionSubjects.take(1500),
        "aiWeakChapters" to aiWeakChapters.take(1500),
        "aiLectureBalance" to aiLectureBalance.take(1500),
        "aiPracticeSufficiency" to aiPracticeSufficiency.take(1500),
        "aiNextWeekAdjustments" to aiNextWeekAdjustments.take(2000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class SleepLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = StudyDates.todayKey(),
    val bedtime: String = "23:00",
    val wakeTime: String = "06:30",
    val durationMinutes: Long = 450L,
    val napMinutes: Long = 0L,
    val qualityRating: Long = 4L,
    val wakingMood: String = "Refreshed",
    val dreamOrRestNotes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> = mapOf(
        "userId" to uid,
        "dateKey" to dateKey.take(16),
        "bedtime" to bedtime.take(10),
        "wakeTime" to wakeTime.take(10),
        "durationMinutes" to durationMinutes.coerceIn(0L, 1440L),
        "napMinutes" to napMinutes.coerceIn(0L, 480L),
        "qualityRating" to qualityRating.coerceIn(1L, 5L),
        "wakingMood" to wakingMood.take(80),
        "dreamOrRestNotes" to dreamOrRestNotes.take(1000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

// Draft models used during one-time syllabus extraction & confirmation preview
data class DraftTopic(
    val id: String = StudyIdGen.makeId("top"),
    val name: String,
    val subtopics: List<String> = emptyList(),
    val estimatedMinutes: Long = 60L,
    val targetQuestions: Long = 35L,
    val pyqsTarget: Long = 10L
)

data class DraftChapter(
    val id: String = StudyIdGen.makeId("chap"),
    val name: String,
    val difficulty: ChapterDifficulty = ChapterDifficulty.MODERATE,
    val estimatedHours: Double = 8.0,
    val weightageNote: String = "",
    val dependencies: List<String> = emptyList(),
    val topics: List<DraftTopic> = emptyList()
)

data class DraftSubject(
    val id: String = StudyIdGen.makeId("sub"),
    val name: String,
    val estimatedHours: Double = 60.0,
    val weightageNote: String = "",
    val chapters: List<DraftChapter> = emptyList()
)

data class SyllabusExtractionPreview(
    val detectedExamNotes: String = "",
    val duplicateWarnings: List<String> = emptyList(),
    val uncertainPortions: List<String> = emptyList(),
    val subjects: List<DraftSubject> = emptyList()
)
