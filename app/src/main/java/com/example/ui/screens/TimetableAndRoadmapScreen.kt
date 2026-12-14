package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.RoadmapPhase
import com.example.data.model.StudentProfile
import com.example.data.model.StudyDates
import com.example.data.model.TaskStatus
import com.example.data.model.TimetableTask
import com.example.data.model.WeeklyPlanAndReport
import com.example.ui.components.StatusPill
import com.example.ui.components.activityAccentColor
import com.example.ui.components.activityIcon
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoseAlert
import com.example.viewmodel.AiActionState
import java.util.Locale

@Composable
fun TimetableAndRoadmapScreen(
    profile: StudentProfile,
    tasks: List<TimetableTask>,
    phases: List<RoadmapPhase>,
    weeklyPlans: List<WeeklyPlanAndReport>,
    aiState: AiActionState,
    onGenerateWeeklySchedule: (Double, Map<String, Double>) -> Unit,
    onStartTaskInTimer: (TimetableTask) -> Unit,
    onCompleteTask: (TimetableTask, Boolean) -> Unit,
    onSkipTask: (TimetableTask) -> Unit,
    onRescheduleTask: (TimetableTask) -> Unit,
    onEditTask: (String, String, String, String, String, String) -> Unit,
    onRegenerateRoadmap: () -> Unit
) {
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Timetable, 1 = Weekly Hours, 2 = Roadmap
    val weekStartKey = remember { StudyDates.currentWeekStartKey() }
    val weekDates = remember(weekStartKey) { StudyDates.weekDateKeys(weekStartKey) }
    var selectedDateKey by remember { mutableStateOf(StudyDates.todayKey().let { if (it in weekDates) it else weekDates.first() }) }

    var editingTask by remember { mutableStateOf<TimetableTask?>(null) }
    var completingTaskDialog by remember { mutableStateOf<TimetableTask?>(null) }

    val currentWeekPlan = weeklyPlans.firstOrNull { it.weekStartKey == weekStartKey }
    val isBusy = aiState is AiActionState.Busy

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            listOf("Daily Plan", "Weekly Hours", "5-Phase Roadmap").forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = selectedSection == idx,
                    onClick = { selectedSection = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                    modifier = Modifier.testTag("plan_tab_$idx")
                ) {
                    Text(label, maxLines = 1)
                }
            }
        }

        when (selectedSection) {
            0 -> {
                // Day chips Mon–Sun
                val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(weekDates.indices.toList()) { idx ->
                        val dateKey = weekDates[idx]
                        val dayCount = tasks.count { it.dateKey == dateKey && it.activityType != "BREAK" }
                        FilterChip(
                            selected = selectedDateKey == dateKey,
                            onClick = { selectedDateKey = dateKey },
                            label = {
                                Text("${dayLabels[idx]} ${dateKey.takeLast(2)} ($dayCount)")
                            }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                val dayTasks = tasks.filter { it.dateKey == selectedDateKey }
                if (currentWeekPlan != null && currentWeekPlan.overflowExplanation.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Weekly Scope Note: ${currentWeekPlan.overflowExplanation}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (dayTasks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "No sessions scheduled for ${StudyDates.formatShortDate(selectedDateKey)}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Enter how many hours you can study this week and AI will generate your chronological timetable automatically from your saved syllabus.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { selectedSection = 1 },
                                    modifier = Modifier.testTag("empty_timetable_setup_cta")
                                ) {
                                    Text("Set Weekly Availability")
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(dayTasks, key = { it.id }) { task ->
                            TimetableTaskCard(
                                task = task,
                                onStart = { onStartTaskInTimer(task) },
                                onComplete = {
                                    if (task.topicId.isNotBlank()) {
                                        completingTaskDialog = task
                                    } else {
                                        onCompleteTask(task, false)
                                    }
                                },
                                onSkip = { onSkipTask(task) },
                                onReschedule = { onRescheduleTask(task) },
                                onEdit = { editingTask = task }
                            )
                        }
                    }
                }
            }

            1 -> {
                WeeklyAvailabilityPane(
                    profile = profile,
                    isBusy = isBusy,
                    onGenerate = { totalHours, dailyMap ->
                        onGenerateWeeklySchedule(totalHours, dailyMap)
                        selectedSection = 0
                    }
                )
            }

            2 -> {
                RoadmapPane(
                    profile = profile,
                    phases = phases,
                    isBusy = isBusy,
                    onRegenerate = onRegenerateRoadmap
                )
            }
        }
    }

    // Complete + Offer Topic Status Update Dialog (Part 12)
    completingTaskDialog?.let { task ->
        AlertDialog(
            onDismissRequest = { completingTaskDialog = null },
            title = { Text("Mark Session Completed") },
            text = {
                Text("Do you also want to update '${task.topicName}' in your permanent Syllabus Tracker and schedule its spaced-repetition revision?")
            },
            confirmButton = {
                Button(onClick = {
                    onCompleteTask(task, true)
                    completingTaskDialog = null
                }) {
                    Text("Complete & Update Syllabus")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onCompleteTask(task, false)
                    completingTaskDialog = null
                }) {
                    Text("Session Only")
                }
            }
        )
    }

    // Edit Task Dialog (Part 7 + Part 4A manual lecture link)
    editingTask?.let { task ->
        var editTopic by remember(task.id) { mutableStateOf(task.topicName) }
        var editStart by remember(task.id) { mutableStateOf(task.startTime) }
        var editEnd by remember(task.id) { mutableStateOf(task.endTime) }
        var editLink by remember(task.id) { mutableStateOf(task.lectureLink) }
        var editDetails by remember(task.id) { mutableStateOf(task.details) }

        AlertDialog(
            onDismissRequest = { editingTask = null },
            title = { Text("Edit Scheduled Activity") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editTopic, onValueChange = { editTopic = it }, label = { Text("Topic") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = editStart, onValueChange = { editStart = it }, label = { Text("Start") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = editEnd, onValueChange = { editEnd = it }, label = { Text("End") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = editLink, onValueChange = { editLink = it }, label = { Text("Lecture Link (Optional)") }, singleLine = true)
                    OutlinedTextField(value = editDetails, onValueChange = { editDetails = it }, label = { Text("Study Instructions / Notes") }, maxLines = 3)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onEditTask(task.id, editTopic, editStart, editEnd, editLink, editDetails)
                    editingTask = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingTask = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TimetableTaskCard(
    task: TimetableTask,
    onStart: () -> Unit,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
    onReschedule: () -> Unit,
    onEdit: () -> Unit
) {
    val type = task.activityEnum()
    val accent = activityAccentColor(type)
    val isBreak = type.code == "BREAK"
    val isDone = task.status == TaskStatus.COMPLETED.code

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isBreak) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(activityIcon(type), contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                    Text(
                        text = "${task.startTime} – ${task.endTime}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "• ${task.estimatedMinutes}m",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!isBreak) {
                        StatusPill(
                            text = task.priorityEnum().label,
                            accentColor = when (task.priority) {
                                "HIGH" -> RoseAlert
                                "LOW" -> EmeraldSuccess
                                else -> GoldHighlight
                            }
                        )
                    }
                    StatusPill(
                        text = task.statusEnum().label,
                        accentColor = if (isDone) EmeraldSuccess else accent
                    )
                }
            }

            Text(
                text = task.topicName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (!isBreak) {
                Text(
                    text = buildString {
                        append(task.subjectName)
                        if (task.chapterName.isNotBlank()) append(" • ${task.chapterName}")
                        append(" • ${type.label}")
                        if (task.targetQuestionCount > 0L) append(" • Target: ${task.targetQuestionCount} Qs")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (task.details.isNotBlank()) {
                Text(
                    text = task.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (task.lectureLink.isNotBlank()) {
                Text(
                    text = "Lecture Link: ${task.lectureLink}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (!isBreak) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!isDone) {
                            OutlinedButton(
                                onClick = onStart,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Start")
                            }
                            Button(
                                onClick = onComplete,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Done")
                            }
                        }
                    }
                    Row {
                        IconButton(onClick = onReschedule) {
                            Icon(Icons.Rounded.EventRepeat, contentDescription = "Smart reschedule task")
                        }
                        if (!isDone) {
                            IconButton(onClick = onSkip) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Skip task")
                            }
                        }
                        IconButton(onClick = onEdit) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit task")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyAvailabilityPane(
    profile: StudentProfile,
    isBusy: Boolean,
    onGenerate: (Double, Map<String, Double>) -> Unit
) {
    var totalHours by remember { mutableFloatStateOf(profile.defaultWeeklyHours.toFloat().coerceIn(7f, 84f)) }
    var useCustomDaily by remember { mutableStateOf(false) }
    val days = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
    val dailyHours = remember {
        mutableStateMapOf<String, Float>().apply {
            val perDay = (profile.defaultWeeklyHours / 7.0).toFloat().coerceIn(1f, 12f)
            days.forEach { put(it, perDay) }
        }
    }

    val effectiveTotal = if (useCustomDaily) dailyHours.values.sum().toDouble() else totalHours.toDouble()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "How much time can you study this week?",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Your sleep routine (${profile.sleepWakeHour}:00 wake, ${profile.sleepBedtimeHour}:00 bed) and fixed commitments (${profile.fixedCommitmentsSummary.ifBlank { "Saved" }}) are already remembered automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Customize individual days (Optional)", style = MaterialTheme.typography.titleSmall)
                            Text("Leave off to just set total weekly hours", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = useCustomDaily, onCheckedChange = { useCustomDaily = it })
                    }

                    if (!useCustomDaily) {
                        Text(
                            text = "Total Available This Week: ${String.format(Locale.US, "%.0f", totalHours)} hours (~${String.format(Locale.US, "%.1f", totalHours / 7f)}h/day)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Slider(
                            value = totalHours,
                            onValueChange = { totalHours = it },
                            valueRange = 7f..84f,
                            steps = 76
                        )
                    } else {
                        Text(
                            text = "Combined Weekly Total: ${String.format(Locale.US, "%.1f", effectiveTotal)} hours",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        days.forEach { day ->
                            val value = dailyHours[day] ?: 4f
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(day, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(42.dp))
                                Slider(
                                    value = value,
                                    onValueChange = { dailyHours[day] = it },
                                    valueRange = 0f..14f,
                                    steps = 27,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%.1f", value)}h",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    modifier = Modifier.width(38.dp)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val map = if (useCustomDaily) {
                                days.associateWith { (dailyHours[it] ?: 4f).toDouble() }
                            } else {
                                val avg = totalHours.toDouble() / 7.0
                                days.associateWith { avg }
                            }
                            onGenerate(effectiveTotal, map)
                        },
                        enabled = !isBusy && effectiveTotal >= 1.0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("generate_weekly_timetable_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isBusy) "Generating 7-Day Timetable..." else "Generate Smart 7-Day Timetable")
                    }
                }
            }
        }
    }
}

@Composable
private fun RoadmapPane(
    profile: StudentProfile,
    phases: List<RoadmapPhase>,
    isBusy: Boolean,
    onRegenerate: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${profile.examEnum().label} Full-Year Roadmap",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "${StudyDates.daysRemainingUntil(profile.examDateMillis)} days left • Built from your permanent syllabus",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    OutlinedButton(
                        onClick = onRegenerate,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("regenerate_roadmap_button")
                    ) {
                        Text(if (isBusy) "Working..." else "Refresh")
                    }
                }
            }
        }

        if (phases.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Your 5-Phase Roadmap is Ready to Build", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Tap below to let AI sequence Concept Building, Question Practice, Revision & PYQs, Subject & Full Mock Tests, and Final Revision until your exam date.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onRegenerate, enabled = !isBusy) {
                            Text("Generate 5-Phase Roadmap")
                        }
                    }
                }
            }
        } else {
            items(phases, key = { it.id }) { phase ->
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
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill("PHASE ${phase.phaseNumber}", MaterialTheme.colorScheme.primary)
                            Text(
                                text = "${phase.startDateKey} → ${phase.endDateKey} • ${phase.estimatedHours.toInt()}h",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(phase.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (phase.description.isNotBlank()) {
                            Text(phase.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (phase.strategySummary.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Strategy: ${phase.strategySummary}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        if (phase.keyMilestones.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Key Milestones", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                phase.keyMilestones.forEach { m ->
                                    Text("• $m", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
