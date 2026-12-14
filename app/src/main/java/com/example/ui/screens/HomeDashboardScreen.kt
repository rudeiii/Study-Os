package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AcademicTest
import com.example.data.model.StudentProfile
import com.example.data.model.StudyDates
import com.example.data.model.StudySession
import com.example.data.model.SyllabusTopic
import com.example.data.model.TaskStatus
import com.example.data.model.TimetableTask
import com.example.data.model.WeeklyPlanAndReport
import com.example.ui.components.StatusPill
import com.example.ui.components.StudyProgressRing
import com.example.ui.components.activityAccentColor
import com.example.ui.components.activityIcon
import com.example.ui.components.formatHoursCompact
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.HeroNavyDeep
import com.example.ui.theme.HeroNavyMid
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoseAlert
import java.util.Calendar

@Composable
fun HomeDashboardScreen(
    profile: StudentProfile,
    topics: List<SyllabusTopic>,
    tasks: List<TimetableTask>,
    sessions: List<StudySession>,
    tests: List<AcademicTest>,
    weeklyPlans: List<WeeklyPlanAndReport>,
    onStartStudyingTask: (TimetableTask?) -> Unit,
    onOpenStopwatch: () -> Unit,
    onOpenTimer: () -> Unit,
    onOpenTodaysPlan: () -> Unit,
    onOpenSyllabus: () -> Unit,
    onOpenTests: () -> Unit,
    onCompleteTask: (TimetableTask) -> Unit
) {
    val todayKey = StudyDates.todayKey()
    val weekStartKey = StudyDates.currentWeekStartKey()
    val todayTasks = tasks.filter { it.dateKey == todayKey }
    val todayStudyTasks = todayTasks.filter { it.activityType != "BREAK" }
    val todayTargetHours = todayStudyTasks.sumOf { it.estimatedMinutes } / 60.0
    val todayCompletedHours = sessions.filter { it.dateKey == todayKey }.sumOf { it.durationSeconds } / 3600.0
    val todayRemainingHours = (todayTargetHours - todayCompletedHours).coerceAtLeast(0.0)

    val completedTopicsCount = topics.count { it.status == "COMPLETED" }
    val syllabusProgress = if (topics.isNotEmpty()) completedTopicsCount.toFloat() / topics.size.toFloat() else 0f

    val currentWeekPlan = weeklyPlans.firstOrNull { it.weekStartKey == weekStartKey }
    val weekTargetHours = currentWeekPlan?.plannedTotalHours ?: profile.defaultWeeklyHours
    val weekActualHours = sessions.filter { it.weekStartKey == weekStartKey }.sumOf { it.durationSeconds } / 3600.0
    val weekProgress = if (weekTargetHours > 0.0) (weekActualHours / weekTargetHours).toFloat().coerceIn(0f, 1f) else 0f

    val nextSession = todayStudyTasks.firstOrNull { it.status == "PENDING" || it.status == "IN_PROGRESS" }
    val pendingTasksCount = todayStudyTasks.count { it.status == "PENDING" }
    val upcomingTests = tests.filter { it.status != "COMPLETED" }.take(3)
    val dueRevisions = topics.filter {
        it.status == "NEEDS_REVISION" || (it.nextRevisionDateKey.isNotBlank() && it.nextRevisionDateKey <= todayKey)
    }.take(4)

    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 4..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
    val daysToExam = StudyDates.daysRemainingUntil(profile.examDateMillis)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Editorial Midnight Indigo Hero Header Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(HeroNavyDeep, HeroNavyMid)))
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = StudyDates.todayDisplay(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "$greeting, ${profile.displayName.substringBefore(" ")}",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            color = GoldHighlight.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                    contentDescription = "Study streak",
                                    tint = GoldHighlight,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${profile.currentStreakDays}d streak",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val examSubtitle = buildString {
                            append(profile.examEnum().label)
                            if (profile.board.isNotBlank()) append(" • ${profile.board}")
                            if (profile.stream.isNotBlank()) append(" • ${profile.stream}")
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = examSubtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = EmeraldSuccess.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${daysToExam}d to exam",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HeroMetricItem("Today Target", formatHoursCompact(todayTargetHours))
                        HeroMetricItem("Completed", formatHoursCompact(todayCompletedHours))
                        HeroMetricItem("Remaining", formatHoursCompact(todayRemainingHours))
                    }
                }
            }
        }

        // Visual Progress Rings Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val todayRatio = if (todayTargetHours > 0) (todayCompletedHours / todayTargetHours).toFloat() else 0f
                    StudyProgressRing(
                        progress = todayRatio,
                        centerValue = "${(todayRatio.coerceIn(0f, 1f) * 100).toInt()}%",
                        label = "Today Goal",
                        ringColor = MaterialTheme.colorScheme.primary
                    )
                    StudyProgressRing(
                        progress = syllabusProgress,
                        centerValue = "${(syllabusProgress * 100).toInt()}%",
                        label = "Syllabus",
                        ringColor = EmeraldSuccess
                    )
                    StudyProgressRing(
                        progress = weekProgress,
                        centerValue = "${(weekProgress * 100).toInt()}%",
                        label = "Weekly Plan",
                        ringColor = GoldHighlight
                    )
                }
            }
        }

        // Quick-Access Action Strip
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    QuickActionTile(
                        title = "Start Studying",
                        icon = Icons.Rounded.PlayArrow,
                        tint = MaterialTheme.colorScheme.primary,
                        testTag = "quick_start_studying",
                        onClick = { onStartStudyingTask(nextSession) }
                    )
                }
                item {
                    QuickActionTile(
                        title = "Stopwatch",
                        icon = Icons.Rounded.Timelapse,
                        tint = EmeraldSuccess,
                        testTag = "quick_stopwatch",
                        onClick = onOpenStopwatch
                    )
                }
                item {
                    QuickActionTile(
                        title = "Study Timer",
                        icon = Icons.Rounded.Timer,
                        tint = GoldHighlight,
                        testTag = "quick_timer",
                        onClick = onOpenTimer
                    )
                }
                item {
                    QuickActionTile(
                        title = "Today's Plan",
                        icon = Icons.Rounded.CalendarToday,
                        tint = MaterialTheme.colorScheme.tertiary,
                        testTag = "quick_plan",
                        onClick = onOpenTodaysPlan
                    )
                }
                item {
                    QuickActionTile(
                        title = "Syllabus",
                        icon = Icons.Rounded.MenuBook,
                        tint = MaterialTheme.colorScheme.secondary,
                        testTag = "quick_syllabus",
                        onClick = onOpenSyllabus
                    )
                }
            }
        }

        // Next Upcoming Session Card (or prompt to generate weekly timetable if empty)
        item {
            if (nextSession != null) {
                val accent = activityAccentColor(nextSession.activityEnum())
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Next Up Today", style = MaterialTheme.typography.titleMedium)
                            StatusPill("${nextSession.startTime} – ${nextSession.endTime}", accent)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = accent.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = activityIcon(nextSession.activityEnum()),
                                        contentDescription = null,
                                        tint = accent
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = nextSession.topicName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${nextSession.subjectName} • ${nextSession.activityEnum().label} • ${nextSession.estimatedMinutes}m",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onStartStudyingTask(nextSession) },
                                modifier = Modifier.weight(1f).testTag("next_session_start_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Start Session")
                            }
                            FilledTonalButton(
                                onClick = { onCompleteTask(nextSession) },
                                modifier = Modifier.testTag("next_session_done_button")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Done")
                            }
                        }
                    }
                }
            } else {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (todayStudyTasks.isEmpty()) "Ready to Plan Your Week?" else "All Today's Planned Blocks Complete!",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (todayStudyTasks.isEmpty()) {
                                "Tell Study OS how many hours you can study this week. AI will build your 7-day timetable directly from your permanent syllabus."
                            } else {
                                "You finished every scheduled task for today. Start an extra focus stopwatch session or review upcoming revisions."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Button(
                            onClick = onOpenTodaysPlan,
                            modifier = Modifier.testTag("dashboard_generate_week_cta")
                        ) {
                            Text(if (todayStudyTasks.isEmpty()) "Enter Weekly Hours" else "Open Weekly Plan")
                        }
                    }
                }
            }
        }

        // Today's Timetable Summary
        if (todayTasks.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Today's Timetable ($pendingTasksCount pending)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "View All",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onOpenTodaysPlan).padding(4.dp)
                    )
                }
            }
            items(todayTasks.take(4), key = { it.id }) { task ->
                val accent = activityAccentColor(task.activityEnum())
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = task.startTime,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(task.topicName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${task.subjectName} • ${task.activityEnum().label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(
                            text = task.statusEnum().label,
                            accentColor = if (task.status == TaskStatus.COMPLETED.code) EmeraldSuccess else accent
                        )
                    }
                }
            }
        }

        // Revision Reminders & Upcoming Tests Row
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(20.dp))
                        Text("Spaced-Repetition Reminders", style = MaterialTheme.typography.titleMedium)
                    }
                    if (dueRevisions.isEmpty()) {
                        Text(
                            text = "No revisions due right now. Completing topics automatically schedules 1d, 3d, 7d, and 14d spaced revisions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        dueRevisions.forEach { topic ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenSyllabus)
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(topic.name, style = MaterialTheme.typography.titleSmall)
                                    Text("${topic.subjectName} • ${topic.chapterName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(
                                    text = if (topic.status == "NEEDS_REVISION") "Priority" else "Stage ${topic.revisionStage}",
                                    accentColor = if (topic.status == "NEEDS_REVISION") RoseAlert else GoldHighlight
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.School, contentDescription = null, tint = RoseAlert, modifier = Modifier.size(20.dp))
                            Text("Upcoming Tests", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "Manage",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClick = onOpenTests).padding(4.dp)
                        )
                    }
                    if (upcomingTests.isEmpty()) {
                        Text(
                            text = "No scheduled tests yet. Generate a chapter, subject, or full mock test in the Tests tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        upcomingTests.forEach { test ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenTests)
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(test.title, style = MaterialTheme.typography.titleSmall)
                                    Text("${test.subjectName} • ${test.totalQuestions} Qs • ${test.durationMinutes} min", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(StudyDates.formatShortDate(test.scheduledDateKey), RoseAlert)
                            }
                        }
                    }
                }
            }
        }

        // Weekly Target Bar
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Weekly Study Progress", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${formatHoursCompact(weekActualHours)} / ${formatHoursCompact(weekTargetHours)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { weekProgress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetricItem(label: String, value: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f)
        )
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    icon: ImageVector,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(tint.copy(alpha = 0.14f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = title, tint = tint, modifier = Modifier.size(20.dp))
            }
            Text(text = title, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}
