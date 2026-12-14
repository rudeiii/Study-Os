package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AcademicTest
import com.example.data.model.SleepLog
import com.example.data.model.StudentProfile
import com.example.data.model.StudyDates
import com.example.data.model.StudySession
import com.example.data.model.SyllabusTopic
import com.example.data.model.TimetableTask
import com.example.data.model.WeeklyPlanAndReport
import com.example.service.ReminderScheduleStatus
import com.example.ui.components.StatusPill
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoseAlert
import com.example.viewmodel.AiActionState
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsightsAndMoreScreen(
    profile: StudentProfile,
    weeklyPlans: List<WeeklyPlanAndReport>,
    tasks: List<TimetableTask>,
    sessions: List<StudySession>,
    topics: List<SyllabusTopic>,
    tests: List<AcademicTest>,
    sleepLogs: List<SleepLog>,
    reminderStatus: ReminderScheduleStatus,
    aiState: AiActionState,
    onGenerateWeeklyReport: (WeeklyPlanAndReport) -> Unit,
    onSaveSleepLog: (String, String, String, Long, Long, Long, String, String) -> Unit,
    onUpdateRoutineAndNotifications: (Map<String, Any>) -> Unit,
    onSyncRemindersNow: () -> Unit,
    onRefreshReminderPermissions: () -> Unit,
    onSignOut: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) } // 0 = Weekly Planned vs Actual, 1 = Sleep & Rest, 2 = Reminders & Profile
    val isBusy = aiState is AiActionState.Busy

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            listOf("Weekly Report", "Sleep & Rest", "Reminders").forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = tab == idx,
                    onClick = { tab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                    modifier = Modifier.testTag("insights_tab_$idx")
                ) {
                    Text(label, maxLines = 1)
                }
            }
        }

        when (tab) {
            0 -> WeeklyPlannedVsActualPane(
                weeklyPlans = weeklyPlans,
                tasks = tasks,
                sessions = sessions,
                topics = topics,
                tests = tests,
                isBusy = isBusy,
                onGenerateReport = onGenerateWeeklyReport
            )

            1 -> SleepAndRestPane(
                sleepLogs = sleepLogs,
                onSaveSleepLog = onSaveSleepLog
            )

            2 -> RemindersAndRoutinePane(
                profile = profile,
                reminderStatus = reminderStatus,
                onUpdate = onUpdateRoutineAndNotifications,
                onSyncNow = onSyncRemindersNow,
                onRefreshPermissions = onRefreshReminderPermissions,
                onSignOut = onSignOut
            )
        }
    }
}

@Composable
private fun WeeklyPlannedVsActualPane(
    weeklyPlans: List<WeeklyPlanAndReport>,
    tasks: List<TimetableTask>,
    sessions: List<StudySession>,
    topics: List<SyllabusTopic>,
    tests: List<AcademicTest>,
    isBusy: Boolean,
    onGenerateReport: (WeeklyPlanAndReport) -> Unit
) {
    val currentWeekKey = StudyDates.currentWeekStartKey()
    var selectedWeekKey by remember(weeklyPlans) {
        mutableStateOf(weeklyPlans.firstOrNull()?.weekStartKey ?: currentWeekKey)
    }
    val activePlan = weeklyPlans.firstOrNull { it.weekStartKey == selectedWeekKey }
        ?: WeeklyPlanAndReport(weekStartKey = currentWeekKey, plannedTotalHours = 30.0)

    // Compute live actuals for the selected week (never faked)
    val weekTasks = tasks.filter { it.weekStartKey == activePlan.weekStartKey && it.activityType != "BREAK" }
    val doneTasks = weekTasks.filter { it.status == "COMPLETED" }
    val actualHours = sessions.filter { it.weekStartKey == activePlan.weekStartKey }.sumOf { it.durationSeconds } / 3600.0
    val actualChapters = doneTasks.map { it.chapterName }.filter { it.isNotBlank() }.distinct().size.toLong()
    val actualTopics = doneTasks.map { it.topicName }.distinct().size.toLong()
    val actualLectures = doneTasks.count { it.activityType == "LECTURE" }.toLong()
    val actualReadings = doneTasks.count { it.activityType == "TEXTBOOK_READING" }.toLong()
    val actualRevisions = doneTasks.count { it.activityType == "REVISION" }.toLong()
    val actualTests = tests.count { it.status == "COMPLETED" && it.scheduledDateKey >= activePlan.weekStartKey }.toLong()
    val actualQuestions = maxOf(activePlan.actualQuestionsCount, topics.sumOf { it.attemptedQuestions })
    val actualPyqs = maxOf(activePlan.actualPyqsCount, topics.sumOf { it.pyqsCompleted })

    val hoursAchievement = if (activePlan.plannedTotalHours > 0) {
        ((actualHours / activePlan.plannedTotalHours) * 100).toInt().coerceIn(0, 200)
    } else 0

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (weeklyPlans.size > 1) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    weeklyPlans.take(4).forEach { wp ->
                        FilterChip(
                            selected = wp.weekStartKey == selectedWeekKey,
                            onClick = { selectedWeekKey = wp.weekStartKey },
                            label = { Text("Wk ${wp.weekStartKey.takeLast(5)}") }
                        )
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("PLANNED VS ACTUAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text("Week of ${StudyDates.formatShortDate(activePlan.weekStartKey)}", style = MaterialTheme.typography.titleLarge)
                        }
                        StatusPill("$hoursAchievement% achieved", if (hoursAchievement >= 75) EmeraldSuccess else GoldHighlight)
                    }

                    ComparisonBar("Study Hours", actualHours, activePlan.plannedTotalHours, "h")
                    ComparisonBar("Chapters", actualChapters.toDouble(), activePlan.plannedChaptersCount.toDouble(), "")
                    ComparisonBar("Topics", actualTopics.toDouble(), activePlan.plannedTopicsCount.toDouble(), "")
                    ComparisonBar("Lectures Watched", actualLectures.toDouble(), activePlan.plannedLecturesCount.toDouble(), "")
                    ComparisonBar("Textbook / NCERT Reading", actualReadings.toDouble(), activePlan.plannedReadingsCount.toDouble(), "")
                    ComparisonBar("Questions Attempted", actualQuestions.toDouble(), activePlan.plannedQuestionsCount.toDouble(), "")
                    ComparisonBar("PYQs Completed", actualPyqs.toDouble(), activePlan.plannedPyqsCount.toDouble(), "")
                    ComparisonBar("Revisions Done", actualRevisions.toDouble(), activePlan.plannedRevisionsCount.toDouble(), "")
                    ComparisonBar("Tests Taken", actualTests.toDouble(), activePlan.plannedTestsCount.toDouble(), "")

                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = { onGenerateReport(activePlan) },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("generate_weekly_ai_report_btn")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isBusy) "Analyzing Weekly Performance..." else "Generate AI Weekly Coach Report")
                    }
                }
            }
        }

        if (activePlan.aiReportGenerated) {
            item {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Detailed AI Weekly Coach Report", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        ReportSection("1. What Went Well", activePlan.aiWentWell)
                        ReportSection("2. What Remained Incomplete", activePlan.aiIncomplete)
                        ReportSection("3. Subjects Needing Attention", activePlan.aiAttentionSubjects)
                        ReportSection("4. Weak Chapters & Topics", activePlan.aiWeakChapters)
                        ReportSection("5. Lecture vs Active Study Balance", activePlan.aiLectureBalance)
                        ReportSection("6. Question & PYQ Sufficiency", activePlan.aiPracticeSufficiency)
                        ReportSection("7. Next Week's Automatic Adjustments", activePlan.aiNextWeekAdjustments)
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonBar(label: String, actual: Double, planned: Double, unit: String) {
    val ratio = if (planned > 0.0) (actual / planned).toFloat().coerceIn(0f, 1f) else if (actual > 0.0) 1f else 0f
    val actualFmt = if (unit == "h") String.format(Locale.US, "%.1fh", actual) else "${actual.toInt()}"
    val plannedFmt = if (unit == "h") String.format(Locale.US, "%.1fh", planned) else "${planned.toInt()}"
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                text = "$actualFmt / $plannedFmt",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = if (ratio >= 0.75f) EmeraldSuccess else MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun ReportSection(title: String, body: String) {
    if (body.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepAndRestPane(
    sleepLogs: List<SleepLog>,
    onSaveSleepLog: (String, String, String, Long, Long, Long, String, String) -> Unit
) {
    var bedtime by remember { mutableStateOf("23:00") }
    var wakeTime by remember { mutableStateOf("06:30") }
    var napMinStr by remember { mutableStateOf("0") }
    var quality by remember { mutableIntStateOf(4) }
    var wakingMood by remember { mutableStateOf("Refreshed") }
    var dreamNotes by remember { mutableStateOf("") }

    val computedMinutes = remember(bedtime, wakeTime) { computeSleepMinutes(bedtime, wakeTime) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Log Today's Sleep & Rest", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = bedtime, onValueChange = { bedtime = it.take(5) }, label = { Text("Bedtime (HH:mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = wakeTime, onValueChange = { wakeTime = it.take(5) }, label = { Text("Wake-up (HH:mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sleep Duration: ${computedMinutes / 60}h ${computedMinutes % 60}m",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = napMinStr,
                            onValueChange = { napMinStr = it.filter(Char::isDigit).take(3) },
                            label = { Text("Nap (min)") },
                            singleLine = true,
                            modifier = Modifier.width(120.dp)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Sleep Quality: ", style = MaterialTheme.typography.labelLarge)
                        (1..5).forEach { star ->
                            IconButton(onClick = { quality = star }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = if (star <= quality) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Quality $star stars",
                                    tint = GoldHighlight
                                )
                            }
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Refreshed", "Focused", "Calm", "Groggy", "Tired").forEach { mood ->
                            FilterChip(selected = wakingMood == mood, onClick = { wakingMood = mood }, label = { Text(mood) })
                        }
                    }

                    OutlinedTextField(
                        value = dreamNotes,
                        onValueChange = { dreamNotes = it },
                        label = { Text("Dream or Waking Mood Notes (Optional)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            onSaveSleepLog(
                                StudyDates.todayKey(),
                                bedtime,
                                wakeTime,
                                computedMinutes,
                                napMinStr.toLongOrNull() ?: 0L,
                                quality.toLong(),
                                wakingMood,
                                dreamNotes.trim()
                            )
                            dreamNotes = ""
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_sleep_log_btn")
                    ) { Text("Save Sleep Record") }
                }
            }
        }

        // Weekly Sleep Trends visual bars
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val last7 = sleepLogs.take(7).reversed()
                    val avgHours = if (last7.isNotEmpty()) last7.map { it.durationMinutes }.average() / 60.0 else 0.0
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Weekly Sleep Trend", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (last7.isEmpty()) "No logs yet" else "Avg ${String.format(Locale.US, "%.1fh", avgHours)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                            color = EmeraldSuccess
                        )
                    }
                    if (last7.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(110.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            last7.forEach { log ->
                                val hrs = (log.durationMinutes / 60.0).coerceIn(0.5, 11.0)
                                val barHeight = (hrs / 10.0 * 78.0).dp
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                    Text(String.format(Locale.US, "%.1f", hrs), style = MaterialTheme.typography.labelSmall)
                                    Spacer(Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(24.dp)
                                            .height(barHeight)
                                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                            .background(if (hrs >= 7.0) EmeraldSuccess else GoldHighlight)
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(log.dateKey.takeLast(2), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        items(sleepLogs.take(10), key = { it.id }) { log ->
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(StudyDates.formatShortDate(log.dateKey), style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${log.durationMinutes / 60}h ${log.durationMinutes % 60}m • ${log.qualityRating}★",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "${log.bedtime} → ${log.wakeTime}" +
                            (if (log.napMinutes > 0) " • Nap ${log.napMinutes}m" else "") +
                            " • Mood: ${log.wakingMood}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (log.dreamOrRestNotes.isNotBlank()) {
                        Text(log.dreamOrRestNotes, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RemindersAndRoutinePane(
    profile: StudentProfile,
    reminderStatus: ReminderScheduleStatus,
    onUpdate: (Map<String, Any>) -> Unit,
    onSyncNow: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { onRefreshPermissions() }
    )

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Explicit Permission & Active Reminder Status (Part 11)
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Smart Reminder Engine Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Notifications Permission", style = MaterialTheme.typography.bodyMedium)
                        StatusPill(
                            text = if (reminderStatus.notificationPermissionGranted) "Granted" else "Not Granted",
                            accentColor = if (reminderStatus.notificationPermissionGranted) EmeraldSuccess else RoseAlert
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Exact Alarm Scheduling", style = MaterialTheme.typography.bodyMedium)
                        StatusPill(
                            text = if (reminderStatus.exactAlarmPermitted) "Exact Ready" else "Standard Mode",
                            accentColor = if (reminderStatus.exactAlarmPermitted) EmeraldSuccess else GoldHighlight
                        )
                    }
                    Text(
                        text = if (reminderStatus.scheduledCount > 0 && reminderStatus.notificationPermissionGranted) {
                            "${reminderStatus.scheduledCount} reminders actively scheduled via AlarmManager & WorkManager (auto-restores after reboot)."
                        } else {
                            "0 active reminders scheduled yet. Grant notification permission and tap Sync Reminders."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!reminderStatus.notificationPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Button(
                                onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Grant Permission") }
                        }
                        if (!reminderStatus.exactAlarmPermitted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            OutlinedButton(
                                onClick = {
                                    try {
                                        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                                    } catch (_: Exception) {
                                    }
                                }
                            ) { Text("Exact Alarms") }
                        }
                        Button(
                            onClick = onSyncNow,
                            modifier = Modifier.weight(1f).testTag("sync_reminders_btn")
                        ) { Text("Sync Reminders") }
                    }
                }
            }
        }

        // Advance Timing & Sound/Vibration/Quiet Hours
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Advance Notice & Quiet Hours", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5L, 10L, 15L, 20L, 30L).forEach { mins ->
                            FilterChip(
                                selected = profile.reminderAdvanceMinutes == mins,
                                onClick = { onUpdate(mapOf("reminderAdvanceMinutes" to mins)) },
                                label = { Text("${mins}m before") }
                            )
                        }
                    }
                    ToggleRow("Sound Alerts", profile.reminderSoundEnabled) { onUpdate(mapOf("reminderSoundEnabled" to it)) }
                    ToggleRow("Vibration Alerts", profile.reminderVibrationEnabled) { onUpdate(mapOf("reminderVibrationEnabled" to it)) }
                    ToggleRow("Respect Sleep Quiet Hours (${profile.sleepBedtimeHour}:00–${profile.sleepWakeHour}:00)", profile.quietHoursEnabled) {
                        onUpdate(mapOf("quietHoursEnabled" to it))
                    }
                }
            }
        }

        // All 8 Notification Types individually toggleable
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Notification Categories", style = MaterialTheme.typography.titleMedium)
                    ToggleRow("1. Advance session reminder", profile.notifAdvanceEnabled) { onUpdate(mapOf("notifAdvanceEnabled" to it)) }
                    ToggleRow("2. Session-start alert", profile.notifSessionStartEnabled) { onUpdate(mapOf("notifSessionStartEnabled" to it)) }
                    ToggleRow("3. Missed-session check-in", profile.notifMissedEnabled) { onUpdate(mapOf("notifMissedEnabled" to it)) }
                    ToggleRow("4. Spaced-repetition revision reminder", profile.notifRevisionEnabled) { onUpdate(mapOf("notifRevisionEnabled" to it)) }
                    ToggleRow("5. Upcoming test reminder", profile.notifTestEnabled) { onUpdate(mapOf("notifTestEnabled" to it)) }
                    ToggleRow("6. Daily study summary", profile.notifDailySummaryEnabled) { onUpdate(mapOf("notifDailySummaryEnabled" to it)) }
                    ToggleRow("7. Weekly planning prompt", profile.notifWeeklyPlanEnabled) { onUpdate(mapOf("notifWeeklyPlanEnabled" to it)) }
                    ToggleRow("8. Weekly performance report", profile.notifWeeklyReportEnabled) { onUpdate(mapOf("notifWeeklyReportEnabled" to it)) }
                }
            }
        }

        // Account & Sign Out
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Account & Cloud Sync", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Signed in as ${profile.displayName} • ${profile.examEnum().label} (${profile.academicYear}). Your complete syllabus, roadmap, test history, and weekly records stay synced across reinstalls and devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
                    ) { Text("Sign Out") }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun computeSleepMinutes(bedtime: String, wakeTime: String): Long {
    fun parseMin(hhmm: String): Int? {
        val parts = hhmm.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }
    val b = parseMin(bedtime) ?: (23 * 60)
    val w = parseMin(wakeTime) ?: (6 * 60 + 30)
    val diff = if (w >= b) w - b else (24 * 60 - b) + w
    return diff.toLong().coerceIn(0L, 1440L)
}
