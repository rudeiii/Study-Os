package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.AcademicTest
import com.example.data.model.DraftSubject
import com.example.data.model.RoadmapPhase
import com.example.data.model.SleepLog
import com.example.data.model.StudentProfile
import com.example.data.model.StudyDates
import com.example.data.model.StudyIdGen
import com.example.data.model.StudySession
import com.example.data.model.SyllabusChapter
import com.example.data.model.SyllabusSubject
import com.example.data.model.SyllabusTopic
import com.example.data.model.TimetableTask
import com.example.data.model.TopicStatus
import com.example.data.model.WeeklyPlanAndReport
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun <T> observeCollection(
        uid: String,
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        val path = "users/$uid/$collectionName"
        emitAll(
            userDoc(uid).collection(collectionName)
                .snapshots()
                .map { snap -> snap.toObjects(clazz, ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeProfile(uid: String): Flow<StudentProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(StudentProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeSubjects(uid: String): Flow<List<SyllabusSubject>> =
        observeCollection(uid, "syllabus_subjects", SyllabusSubject::class.java)
            .map { list -> list.sortedBy { it.orderIndex } }

    fun observeChapters(uid: String): Flow<List<SyllabusChapter>> =
        observeCollection(uid, "syllabus_chapters", SyllabusChapter::class.java)
            .map { list -> list.sortedBy { it.orderIndex } }

    fun observeTopics(uid: String): Flow<List<SyllabusTopic>> =
        observeCollection(uid, "syllabus_topics", SyllabusTopic::class.java)
            .map { list -> list.sortedBy { it.orderIndex } }

    fun observeRoadmapPhases(uid: String): Flow<List<RoadmapPhase>> =
        observeCollection(uid, "roadmap_phases", RoadmapPhase::class.java)
            .map { list -> list.sortedBy { it.phaseNumber } }

    fun observeTimetableTasks(uid: String): Flow<List<TimetableTask>> =
        observeCollection(uid, "timetable_tasks", TimetableTask::class.java)
            .map { list -> list.sortedWith(compareBy({ it.dateKey }, { it.startTime })) }

    fun observeStudySessions(uid: String): Flow<List<StudySession>> =
        observeCollection(uid, "study_sessions", StudySession::class.java)
            .map { list -> list.sortedByDescending { it.startedAtEpochMs } }

    fun observeTests(uid: String): Flow<List<AcademicTest>> =
        observeCollection(uid, "tests", AcademicTest::class.java)
            .map { list -> list.sortedByDescending { it.scheduledDateKey } }

    fun observeWeeklyPlans(uid: String): Flow<List<WeeklyPlanAndReport>> =
        observeCollection(uid, "weekly_plans", WeeklyPlanAndReport::class.java)
            .map { list -> list.sortedByDescending { it.weekStartKey } }

    fun observeSleepLogs(uid: String): Flow<List<SleepLog>> =
        observeCollection(uid, "sleep_logs", SleepLog::class.java)
            .map { list -> list.sortedByDescending { it.dateKey } }

    // --- Profile ---

    suspend fun upsertProfile(profile: StudentProfile): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid"
        return try {
            val docRef = userDoc(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val updates = profile.toCreateMap(uid).toMutableMap().apply {
                    remove("userId")
                    remove("createdAt")
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates).await()
            } else {
                docRef.set(profile.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfileFields(fields: Map<String, Any>): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid"
        return try {
            val payload = fields.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            userDoc(uid).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Permanent One-Time Syllabus Commit ---

    suspend fun saveConfirmedSyllabus(
        profile: StudentProfile,
        draftSubjects: List<DraftSubject>
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val basePath = "users/$uid/syllabus"
        return try {
            // Upsert profile with syllabusConfirmed = true
            val confirmedProfile = profile.copy(syllabusConfirmed = true)
            upsertProfile(confirmedProfile).getOrThrow()

            // Write subjects, chapters, topics in batches of 400 (Firestore max 500 per batch)
            val ops = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

            draftSubjects.forEachIndexed { sIdx, sub ->
                val subId = sub.id.ifBlank { StudyIdGen.makeId("sub") }
                val subjectModel = SyllabusSubject(
                    userId = uid,
                    name = sub.name,
                    examCategory = profile.examCategory,
                    estimatedHours = sub.estimatedHours,
                    weightageNote = sub.weightageNote,
                    orderIndex = sIdx.toLong()
                )
                ops.add(userDoc(uid).collection("syllabus_subjects").document(subId) to subjectModel.toCreateMap(uid))

                sub.chapters.forEachIndexed { cIdx, chap ->
                    val chapId = chap.id.ifBlank { StudyIdGen.makeId("chap") }
                    val chapterModel = SyllabusChapter(
                        userId = uid,
                        subjectId = subId,
                        subjectName = sub.name,
                        name = chap.name,
                        difficulty = chap.difficulty.code,
                        estimatedHours = chap.estimatedHours,
                        weightageNote = chap.weightageNote,
                        dependencies = chap.dependencies,
                        orderIndex = (sIdx * 50 + cIdx).toLong()
                    )
                    ops.add(userDoc(uid).collection("syllabus_chapters").document(chapId) to chapterModel.toCreateMap(uid))

                    val topicsList = chap.topics.ifEmpty {
                        listOf(
                            com.example.data.model.DraftTopic(
                                name = "${chap.name} Core Concepts",
                                estimatedMinutes = (chap.estimatedHours * 60).toLong().coerceIn(30L, 360L)
                            )
                        )
                    }
                    topicsList.forEachIndexed { tIdx, top ->
                        val topId = top.id.ifBlank { StudyIdGen.makeId("top") }
                        val topicModel = SyllabusTopic(
                            userId = uid,
                            subjectId = subId,
                            subjectName = sub.name,
                            chapterId = chapId,
                            chapterName = chap.name,
                            name = top.name,
                            subtopics = top.subtopics,
                            status = TopicStatus.NOT_STARTED.code,
                            estimatedMinutes = top.estimatedMinutes,
                            targetQuestions = top.targetQuestions,
                            pyqsTarget = top.pyqsTarget,
                            orderIndex = (sIdx * 200 + cIdx * 20 + tIdx).toLong()
                        )
                        ops.add(userDoc(uid).collection("syllabus_topics").document(topId) to topicModel.toCreateMap(uid))
                    }
                }
            }

            ops.chunked(380).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, map) -> batch.set(ref, map) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, basePath)
            Result.failure(e)
        }
    }

    suspend fun addManualChapterWithTopic(
        subject: SyllabusSubject,
        chapterName: String,
        topicName: String,
        difficulty: String,
        estimatedHours: Double
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid/syllabus_chapters"
        return try {
            val chapId = StudyIdGen.makeId("chap")
            val topId = StudyIdGen.makeId("top")
            val chap = SyllabusChapter(
                userId = uid,
                subjectId = subject.id,
                subjectName = subject.name,
                name = chapterName,
                difficulty = difficulty,
                estimatedHours = estimatedHours,
                orderIndex = 99L
            )
            val top = SyllabusTopic(
                userId = uid,
                subjectId = subject.id,
                subjectName = subject.name,
                chapterId = chapId,
                chapterName = chapterName,
                name = topicName.ifBlank { "$chapterName Overview" },
                estimatedMinutes = (estimatedHours * 60).toLong().coerceIn(30L, 480L),
                orderIndex = 99L
            )
            val batch = db.batch()
            batch.set(userDoc(uid).collection("syllabus_chapters").document(chapId), chap.toCreateMap(uid))
            batch.set(userDoc(uid).collection("syllabus_topics").document(topId), top.toCreateMap(uid))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addTopicToChapter(chapter: SyllabusChapter, topicName: String, subtopics: List<String>, targetQuestions: Long): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val topId = StudyIdGen.makeId("top")
        val path = "users/$uid/syllabus_topics/$topId"
        return try {
            val topic = SyllabusTopic(
                userId = uid,
                subjectId = chapter.subjectId,
                subjectName = chapter.subjectName,
                chapterId = chapter.id,
                chapterName = chapter.name,
                name = topicName,
                subtopics = subtopics,
                targetQuestions = targetQuestions.coerceIn(5L, 500L),
                orderIndex = 99L
            )
            userDoc(uid).collection("syllabus_topics").document(topId).set(topic.toCreateMap(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTopic(topicId: String, updates: Map<String, Any>): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid/syllabus_topics/$topicId"
        return try {
            require(topicId.isNotBlank())
            val payload = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            userDoc(uid).collection("syllabus_topics").document(topicId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateChapter(chapterId: String, updates: Map<String, Any>): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid/syllabus_chapters/$chapterId"
        return try {
            require(chapterId.isNotBlank())
            val payload = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            userDoc(uid).collection("syllabus_chapters").document(chapterId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTopic(topicId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid/syllabus_topics/$topicId"
        return try {
            userDoc(uid).collection("syllabus_topics").document(topicId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Roadmap ---

    suspend fun replaceRoadmapPhases(phases: List<RoadmapPhase>): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid/roadmap_phases"
        return try {
            val col = userDoc(uid).collection("roadmap_phases")
            val existing = col.get().await()
            val batch = db.batch()
            existing.documents.forEach { batch.delete(it.reference) }
            phases.forEachIndexed { idx, phase ->
                val docId = "phase_${phase.phaseNumber.coerceIn(1L, 5L)}_${idx + 1}"
                batch.set(col.document(docId), phase.toCreateMap(uid))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Timetable & Weekly Plan ---

    suspend fun saveWeeklyScheduleAndPlan(
        weekStartKey: String,
        tasks: List<TimetableTask>,
        weeklyPlan: WeeklyPlanAndReport
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid/timetable_tasks"
        return try {
            val tasksCol = userDoc(uid).collection("timetable_tasks")
            // Remove only PENDING future/current tasks for this week (preserve completed history)
            val existing = tasksCol.whereEqualTo("weekStartKey", weekStartKey).get().await()
            val batch = db.batch()
            existing.documents.forEach { doc ->
                val st = doc.getString("status")
                if (st == "PENDING") {
                    batch.delete(doc.reference)
                }
            }
            tasks.forEach { task ->
                val taskId = StudyIdGen.makeId("task")
                batch.set(tasksCol.document(taskId), task.toCreateMap(uid))
            }
            batch.commit().await()

            // Upsert weekly plan (never deletes historical record)
            val weekDocId = "week_${weekStartKey.replace("-", "_")}"
            val weekRef = userDoc(uid).collection("weekly_plans").document(weekDocId)
            val weekSnap = weekRef.get().await()
            if (weekSnap.exists()) {
                val updates = weeklyPlan.toCreateMap(uid).toMutableMap().apply {
                    remove("userId")
                    remove("weekStartKey")
                    remove("createdAt")
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                weekRef.update(updates).await()
            } else {
                weekRef.set(weeklyPlan.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addTimetableTask(task: TimetableTask): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val taskId = StudyIdGen.makeId("task")
        val path = "users/$uid/timetable_tasks/$taskId"
        return try {
            userDoc(uid).collection("timetable_tasks").document(taskId)
                .set(task.toCreateMap(uid)).await()
            Result.success(taskId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTimetableTask(taskId: String, updates: Map<String, Any>): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid/timetable_tasks/$taskId"
        return try {
            require(taskId.isNotBlank())
            val payload = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            userDoc(uid).collection("timetable_tasks").document(taskId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWeeklyPlanReport(weekStartKey: String, updates: Map<String, Any>): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val weekDocId = "week_${weekStartKey.replace("-", "_")}"
        val path = "users/$uid/weekly_plans/$weekDocId"
        return try {
            val ref = userDoc(uid).collection("weekly_plans").document(weekDocId)
            val snap = ref.get().await()
            if (snap.exists()) {
                val payload = updates.toMutableMap().apply {
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                ref.update(payload).await()
            } else {
                val base = WeeklyPlanAndReport(
                    userId = uid,
                    weekStartKey = weekStartKey,
                    plannedTotalHours = 30.0
                ).toCreateMap(uid).toMutableMap()
                base.putAll(updates)
                base["createdAt"] = FieldValue.serverTimestamp()
                base["updatedAt"] = FieldValue.serverTimestamp()
                ref.set(base).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Study Sessions (Overlap-protected) ---

    suspend fun recordStudySession(
        session: StudySession,
        existingSessionsToday: List<StudySession>,
        profile: StudentProfile?
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val sessionId = StudyIdGen.makeId("sess")
        val path = "users/$uid/study_sessions/$sessionId"
        return try {
            // Overlap protection: clamp start time after any overlapping existing session so study hours aren't double-counted
            val adjustedStart = existingSessionsToday
                .filter { it.endedAtEpochMs > session.startedAtEpochMs && it.startedAtEpochMs < session.endedAtEpochMs }
                .maxOfOrNull { it.endedAtEpochMs }
                ?.coerceAtLeast(session.startedAtEpochMs)
                ?: session.startedAtEpochMs

            val effectiveDuration = ((session.endedAtEpochMs - adjustedStart) / 1000L)
                .coerceAtLeast(1L)
                .coerceAtMost(session.durationSeconds)

            val cleanSession = session.copy(
                startedAtEpochMs = adjustedStart,
                durationSeconds = effectiveDuration
            )

            userDoc(uid).collection("study_sessions").document(sessionId)
                .set(cleanSession.toCreateMap(uid)).await()

            // Update study streak if today is a new study day
            if (profile != null) {
                val today = StudyDates.todayKey()
                val yesterday = StudyDates.dateKeyOffset(-1)
                if (profile.lastStudyDateKey != today) {
                    val newStreak = if (profile.lastStudyDateKey == yesterday) profile.currentStreakDays + 1L else 1L
                    updateProfileFields(
                        mapOf(
                            "currentStreakDays" to newStreak,
                            "lastStudyDateKey" to today
                        )
                    )
                }
            }

            // If linked to a timetable task, accumulate actualMinutes
            if (session.linkedTaskId.isNotBlank()) {
                val mins = (effectiveDuration / 60L).coerceAtLeast(1L)
                val taskRef = userDoc(uid).collection("timetable_tasks").document(session.linkedTaskId)
                val snap = taskRef.get().await()
                if (snap.exists()) {
                    val prev = snap.getLong("actualMinutes") ?: 0L
                    taskRef.update(
                        mapOf(
                            "actualMinutes" to (prev + mins).coerceAtMost(1440L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Tests ---

    suspend fun createTest(test: AcademicTest): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val testId = StudyIdGen.makeId("test")
        val path = "users/$uid/tests/$testId"
        return try {
            userDoc(uid).collection("tests").document(testId)
                .set(test.toCreateMap(uid)).await()
            Result.success(testId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTest(testId: String, updates: Map<String, Any>): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val path = "users/$uid/tests/$testId"
        return try {
            require(testId.isNotBlank())
            val payload = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            userDoc(uid).collection("tests").document(testId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Sleep Logs ---

    suspend fun upsertSleepLog(log: SleepLog): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val logId = "sleep_${log.dateKey.replace("-", "_")}"
        val path = "users/$uid/sleep_logs/$logId"
        return try {
            val ref = userDoc(uid).collection("sleep_logs").document(logId)
            val snap = ref.get().await()
            if (snap.exists()) {
                val updates = log.toCreateMap(uid).toMutableMap().apply {
                    remove("userId")
                    remove("dateKey")
                    remove("createdAt")
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                ref.update(updates).await()
            } else {
                ref.set(log.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
