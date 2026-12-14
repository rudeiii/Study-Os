package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.StudyDates
import com.example.data.model.StudySession
import com.example.data.model.SyllabusChapter
import com.example.data.model.SyllabusSubject
import com.example.data.model.SyllabusTopic
import com.example.data.model.TimetableTask
import com.example.ui.components.StatusPill
import com.example.ui.components.StudyProgressRing
import com.example.ui.components.formatDurationHms
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoseAlert
import com.example.viewmodel.TimerUiSnapshot

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusTimerScreen(
    initialModeTab: Int,
    timerSnapshot: TimerUiSnapshot,
    subjects: List<SyllabusSubject>,
    chapters: List<SyllabusChapter>,
    topics: List<SyllabusTopic>,
    todayTasks: List<TimetableTask>,
    sessions: List<StudySession>,
    onSelectStopwatchContext: (String, String, String, String, String, String, String) -> Unit,
    onStartStopwatch: () -> Unit,
    onPauseStopwatch: () -> Unit,
    onLapStopwatch: () -> Unit,
    onResetStopwatch: () -> Unit,
    onStopAndSaveStopwatch: (String) -> Unit,
    onSetCountdownPreset: (Int, Boolean) -> Unit,
    onUpdateCountdownPrefs: (Boolean, Boolean, Int) -> Unit,
    onSelectCountdownContext: (String, String, String, String) -> Unit,
    onStartCountdown: () -> Unit,
    onPauseCountdown: () -> Unit,
    onResetCountdown: () -> Unit
) {
    var modeTab by remember(initialModeTab) { mutableIntStateOf(initialModeTab) } // 0 = Stopwatch, 1 = Countdown Timer
    var customMinutesInput by remember { mutableStateOf("30") }
    var sessionNotes by remember { mutableStateOf("") }

    val sw = timerSnapshot.stopwatch
    val cd = timerSnapshot.countdown

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            listOf("Study Stopwatch", "Countdown Timer").forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = modeTab == idx,
                    onClick = { modeTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                    modifier = Modifier.testTag("focus_mode_tab_$idx")
                ) {
                    Text(label)
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (modeTab == 0) {
                // Monotonic Study Stopwatch Card
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            StatusPill(
                                text = if (sw.running) "LIVE • MONOTONIC CLOCK" else if (timerSnapshot.stopwatchElapsedMs > 0) "PAUSED" else "READY",
                                accentColor = if (sw.running) EmeraldSuccess else MaterialTheme.colorScheme.primary
                            )

                            Text(
                                text = formatDurationHms(timerSnapshot.stopwatchElapsedMs / 1000L),
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontFamily = MonoFontFamily,
                                    fontSize = 48.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("stopwatch_display")
                            )

                            if (sw.subjectName.isNotBlank()) {
                                Text(
                                    text = buildString {
                                        append(sw.subjectName)
                                        if (sw.chapterName.isNotBlank()) append(" • ${sw.chapterName}")
                                        if (sw.topicName.isNotBlank()) append(" • ${sw.topicName}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (!sw.running) {
                                    Button(
                                        onClick = onStartStopwatch,
                                        modifier = Modifier.weight(1f).height(50.dp).testTag("stopwatch_start_btn")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (timerSnapshot.stopwatchElapsedMs > 0) "Resume" else "Start")
                                    }
                                } else {
                                    Button(
                                        onClick = onPauseStopwatch,
                                        colors = ButtonDefaults.buttonColors(containerColor = GoldHighlight),
                                        modifier = Modifier.weight(1f).height(50.dp).testTag("stopwatch_pause_btn")
                                    ) {
                                        Icon(Icons.Rounded.Pause, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Pause")
                                    }
                                }
                                OutlinedButton(
                                    onClick = onLapStopwatch,
                                    enabled = timerSnapshot.stopwatchElapsedMs > 0,
                                    modifier = Modifier.height(50.dp).testTag("stopwatch_lap_btn")
                                ) {
                                    Icon(Icons.Rounded.Flag, contentDescription = "Record lap", modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Lap")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        onStopAndSaveStopwatch(sessionNotes)
                                        sessionNotes = ""
                                    },
                                    enabled = timerSnapshot.stopwatchElapsedMs >= 5000L,
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("stopwatch_stop_save_btn")
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Stop & Save Session")
                                }
                                OutlinedButton(
                                    onClick = onResetStopwatch,
                                    enabled = timerSnapshot.stopwatchElapsedMs > 0,
                                    modifier = Modifier.height(48.dp).testTag("stopwatch_reset_btn")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset stopwatch", modifier = Modifier.size(18.dp))
                                }
                            }

                            if (sw.lapSeconds.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("Recorded Laps", style = MaterialTheme.typography.labelLarge)
                                    sw.lapSeconds.forEachIndexed { idx, sec ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Lap ${idx + 1}", style = MaterialTheme.typography.bodySmall)
                                            Text(formatDurationHms(sec), style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Subject / Chapter / Topic / Task Linker
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Tag Study Context", style = MaterialTheme.typography.titleMedium)

                            if (todayTasks.isNotEmpty()) {
                                Text("Link to Today's Timetable Task", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    todayTasks.filter { it.activityType != "BREAK" }.take(6).forEach { t ->
                                        FilterChip(
                                            selected = sw.linkedTaskId == t.id,
                                            onClick = {
                                                onSelectStopwatchContext(t.subjectId, t.subjectName, t.chapterId, t.chapterName, t.topicId, t.topicName, t.id)
                                            },
                                            label = { Text("${t.subjectName}: ${t.topicName.take(20)}") }
                                        )
                                    }
                                }
                            }

                            Text("Subject", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                subjects.forEach { sub ->
                                    FilterChip(
                                        selected = sw.subjectId == sub.id,
                                        onClick = { onSelectStopwatchContext(sub.id, sub.name, "", "", "", "", "") },
                                        label = { Text(sub.name) }
                                    )
                                }
                            }

                            val subChaps = chapters.filter { it.subjectId == sw.subjectId }
                            if (subChaps.isNotEmpty()) {
                                Text("Chapter", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    subChaps.take(10).forEach { chap ->
                                        FilterChip(
                                            selected = sw.chapterId == chap.id,
                                            onClick = { onSelectStopwatchContext(sw.subjectId, sw.subjectName, chap.id, chap.name, "", "", "") },
                                            label = { Text(chap.name) }
                                        )
                                    }
                                }
                            }

                            val chapTopics = topics.filter { it.chapterId == sw.chapterId }
                            if (chapTopics.isNotEmpty()) {
                                Text("Topic", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    chapTopics.take(8).forEach { top ->
                                        FilterChip(
                                            selected = sw.topicId == top.id,
                                            onClick = { onSelectStopwatchContext(sw.subjectId, sw.subjectName, sw.chapterId, sw.chapterName, top.id, top.name, "") },
                                            label = { Text(top.name) }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = sessionNotes,
                                onValueChange = { sessionNotes = it },
                                label = { Text("Session Notes (Optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            } else {
                // Countdown Study Timer Card (Part 10)
                item {
                    val progress = if (cd.totalDurationMs > 0) {
                        (timerSnapshot.countdownRemainingMs.toFloat() / cd.totalDurationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            StatusPill(
                                text = if (cd.breakMode) "REST BREAK TIMER" else "DEEP FOCUS COUNTDOWN",
                                accentColor = if (cd.breakMode) EmeraldSuccess else GoldHighlight
                            )

                            StudyProgressRing(
                                progress = progress,
                                centerValue = formatDurationHms(timerSnapshot.countdownRemainingMs / 1000L),
                                label = if (cd.subjectName.isNotBlank()) cd.subjectName else if (cd.breakMode) "Recharge" else "Focus Block",
                                ringColor = if (cd.breakMode) EmeraldSuccess else MaterialTheme.colorScheme.primary,
                                size = 164.dp,
                                strokeWidth = 12.dp
                            )

                            // Presets: 25, 45, 50, 60 min + Break
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(25, 45, 50, 60).forEach { min ->
                                    FilterChip(
                                        selected = !cd.breakMode && cd.totalDurationMs == min * 60_000L,
                                        onClick = { onSetCountdownPreset(min, false) },
                                        label = { Text("${min}m") },
                                        modifier = Modifier.testTag("timer_preset_$min")
                                    )
                                }
                                FilterChip(
                                    selected = cd.breakMode,
                                    onClick = { onSetCountdownPreset(10, true) },
                                    label = { Text("10m Break") }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = customMinutesInput,
                                    onValueChange = { customMinutesInput = it.filter(Char::isDigit).take(3) },
                                    label = { Text("Custom minutes") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        val m = customMinutesInput.toIntOrNull()?.coerceIn(1, 240) ?: 30
                                        onSetCountdownPreset(m, false)
                                    }
                                ) { Text("Set") }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (!cd.running) {
                                    Button(
                                        onClick = onStartCountdown,
                                        modifier = Modifier.weight(1f).height(50.dp).testTag("countdown_start_btn")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (timerSnapshot.countdownRemainingMs < cd.totalDurationMs) "Resume" else "Start Timer")
                                    }
                                } else {
                                    Button(
                                        onClick = onPauseCountdown,
                                        colors = ButtonDefaults.buttonColors(containerColor = GoldHighlight),
                                        modifier = Modifier.weight(1f).height(50.dp).testTag("countdown_pause_btn")
                                    ) {
                                        Icon(Icons.Rounded.Pause, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Pause")
                                    }
                                }
                                OutlinedButton(
                                    onClick = onResetCountdown,
                                    modifier = Modifier.height(50.dp).testTag("countdown_reset_btn")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset countdown timer")
                                }
                            }

                            // Subject picker for countdown
                            if (subjects.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    subjects.forEach { sub ->
                                        FilterChip(
                                            selected = cd.subjectName == sub.name,
                                            onClick = { onSelectCountdownContext(sub.name, "", "", "") },
                                            label = { Text(sub.name) }
                                        )
                                    }
                                }
                            }

                            // Sound, Vibration & Auto-break toggles
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Completion Alert Sound", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = cd.soundEnabled,
                                        onCheckedChange = { onUpdateCountdownPrefs(it, cd.vibrationEnabled, cd.autoBreakMinutes) }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Completion Vibration", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = cd.vibrationEnabled,
                                        onCheckedChange = { onUpdateCountdownPrefs(cd.soundEnabled, it, cd.autoBreakMinutes) }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Auto-queue 5 min Break Timer", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = cd.autoBreakMinutes > 0,
                                        onCheckedChange = { onUpdateCountdownPrefs(cd.soundEnabled, cd.vibrationEnabled, if (it) 5 else 0) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Study Session History (Shared for both Stopwatch & Timer)
            item {
                Text("Recent Study Session History (${sessions.size})", style = MaterialTheme.typography.titleMedium)
            }
            if (sessions.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Text(
                            text = "No saved sessions yet. Completed stopwatch and countdown blocks automatically update your daily & weekly study hours without double-counting overlapping time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(sessions.take(15), key = { it.id }) { sess ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sess.subjectName.ifBlank { "Self Study" } +
                                        if (sess.topicName.isNotBlank()) " • ${sess.topicName}" else "",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${StudyDates.formatShortDate(sess.dateKey)} • ${if (sess.mode == "TIMER") "Countdown Timer" else "Stopwatch"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = formatDurationHms(sess.durationSeconds),
                                accentColor = if (sess.mode == "TIMER") GoldHighlight else EmeraldSuccess
                            )
                        }
                    }
                }
            }
        }
    }
}
