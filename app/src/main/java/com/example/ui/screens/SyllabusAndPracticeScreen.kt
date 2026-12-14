package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ChapterDifficulty
import com.example.data.model.StudentProfile
import com.example.data.model.SyllabusChapter
import com.example.data.model.SyllabusSubject
import com.example.data.model.SyllabusTopic
import com.example.data.model.TopicStatus
import com.example.ui.components.StatusPill
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.SkyInfo

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SyllabusAndPracticeScreen(
    profile: StudentProfile,
    subjects: List<SyllabusSubject>,
    chapters: List<SyllabusChapter>,
    topics: List<SyllabusTopic>,
    onUpdateTopicStatus: (SyllabusTopic, TopicStatus) -> Unit,
    onUpdateTopicChecklist: (String, Boolean, Boolean, Boolean, String) -> Unit,
    onLogQuestionPractice: (SyllabusTopic, Long, Long, Long, Long, Long, String) -> Unit,
    onAddManualChapter: (SyllabusSubject, String, String, ChapterDifficulty, Double) -> Unit,
    onAddManualTopic: (SyllabusChapter, String, String, Long) -> Unit,
    onDeleteTopic: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Syllabus Tree, 1 = Question Practice
    var selectedSubjectId by remember(subjects) { mutableStateOf(subjects.firstOrNull()?.id ?: "") }
    val expandedChapters = remember { mutableStateMapOf<String, Boolean>() }

    var showAddChapterDialog by remember { mutableStateOf(false) }
    var addTopicChapter by remember { mutableStateOf<SyllabusChapter?>(null) }
    var logPracticeTopic by remember { mutableStateOf<SyllabusTopic?>(null) }

    val totalTopics = topics.size
    val completedTopics = topics.count { it.status == TopicStatus.COMPLETED.code }
    val completedChapters = chapters.count { chap ->
        val chapTopics = topics.filter { it.chapterId == chap.id }
        chapTopics.isNotEmpty() && chapTopics.all { it.status == TopicStatus.COMPLETED.code }
    }
    val overallProgress = if (totalTopics > 0) completedTopics.toFloat() / totalTopics.toFloat() else 0f
    val activeSubject = subjects.firstOrNull { it.id == selectedSubjectId } ?: subjects.firstOrNull()
    val subjectChapters = chapters.filter { it.subjectId == activeSubject?.id }

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            listOf("Syllabus Tracker", "Question Practice").forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                    modifier = Modifier.testTag("syllabus_tab_$idx")
                ) {
                    Text(label)
                }
            }
        }

        // Subject Filter Row
        if (subjects.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(subjects, key = { it.id }) { sub ->
                    val subTopics = topics.filter { it.subjectId == sub.id }
                    val subDone = subTopics.count { it.status == TopicStatus.COMPLETED.code }
                    val pct = if (subTopics.isNotEmpty()) (subDone * 100 / subTopics.size) else 0
                    FilterChip(
                        selected = selectedSubjectId == sub.id,
                        onClick = { selectedSubjectId = sub.id },
                        label = { Text("${sub.name} ($pct%)") }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (selectedTab == 0) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Overall Permanent Syllabus Summary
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
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${profile.examEnum().label} Permanent Syllabus",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${(overallProgress * 100).toInt()}%",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                    color = EmeraldSuccess
                                )
                            }
                            LinearProgressIndicator(
                                progress = { overallProgress },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                color = EmeraldSuccess
                            )
                            Text(
                                text = "Chapters: $completedChapters/${chapters.size} done • Topics: $completedTopics/$totalTopics done (${totalTopics - completedTopics} remaining)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (activeSubject != null) {
                                OutlinedButton(
                                    onClick = { showAddChapterDialog = true },
                                    modifier = Modifier.testTag("edit_syllabus_add_chapter")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Edit Syllabus: Add Chapter to ${activeSubject.name}")
                                }
                            }
                        }
                    }
                }

                // Hierarchical Chapters -> Topics -> Subtopics
                items(subjectChapters, key = { it.id }) { chap ->
                    val chapTopics = topics.filter { it.chapterId == chap.id }
                    val chapDone = chapTopics.count { it.status == TopicStatus.COMPLETED.code }
                    val expanded = expandedChapters[chap.id] ?: (subjectChapters.indexOf(chap) == 0)

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expandedChapters[chap.id] = !expanded },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(chap.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${chap.difficultyEnum().label} • ~${chap.estimatedHours.toInt()}h • $chapDone/${chapTopics.size} topics" +
                                            if (chap.weightageNote.isNotBlank()) " • ${chap.weightageNote}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (expanded) "Collapse chapter" else "Expand chapter"
                                )
                            }

                            if (expanded) {
                                chapTopics.forEach { topic ->
                                    TopicHierarchyCard(
                                        topic = topic,
                                        onStatusChange = { onUpdateTopicStatus(topic, it) },
                                        onToggleChecklist = { lec, read, notes ->
                                            onUpdateTopicChecklist(topic.id, lec, read, notes, topic.lectureUrl)
                                        },
                                        onLogPractice = { logPracticeTopic = topic },
                                        onDelete = { onDeleteTopic(topic.id) }
                                    )
                                }
                                TextButton(onClick = { addTopicChapter = chap }) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Topic to ${chap.name}")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Question Practice Tracker Tab (Part 13)
            val totalPlannedQ = topics.sumOf { it.targetQuestions }
            val totalAttemptedQ = topics.sumOf { it.attemptedQuestions }
            val totalCorrectQ = topics.sumOf { it.correctQuestions }
            val totalPyqsDone = topics.sumOf { it.pyqsCompleted }
            val overallAcc = if (totalAttemptedQ > 0L) (totalCorrectQ * 100.0 / totalAttemptedQ) else 0.0

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Question Practice Overview", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                PracticeMetric("Attempted", "$totalAttemptedQ / $totalPlannedQ")
                                PracticeMetric("Accuracy", "${overallAcc.toInt()}%")
                                PracticeMetric("PYQs Done", "$totalPyqsDone")
                            }
                        }
                    }
                }

                items(subjectChapters, key = { "prac_${it.id}" }) { chap ->
                    val chapTopics = topics.filter { it.chapterId == chap.id }
                    val planned = chapTopics.sumOf { it.targetQuestions }
                    val attempted = chapTopics.sumOf { it.attemptedQuestions }
                    val correct = chapTopics.sumOf { it.correctQuestions }
                    val incorrect = chapTopics.sumOf { it.incorrectQuestions }
                    val remaining = (planned - attempted).coerceAtLeast(0L)
                    val pyqs = chapTopics.sumOf { it.pyqsCompleted }
                    val acc = if (attempted > 0L) (correct * 100.0 / attempted) else 0.0

                    val basicAtt = chapTopics.sumOf { it.basicAttempted }
                    val modAtt = chapTopics.sumOf { it.moderateAttempted }
                    val advAtt = chapTopics.sumOf { it.advancedAttempted }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                                Text("${chap.subjectName} – ${chap.name}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                StatusPill(
                                    text = if (attempted == 0L) "No attempts" else "${acc.toInt()}% acc",
                                    accentColor = when {
                                        attempted == 0L -> MaterialTheme.colorScheme.onSurfaceVariant
                                        acc >= 75.0 -> EmeraldSuccess
                                        acc >= 55.0 -> GoldHighlight
                                        else -> RoseAlert
                                    }
                                )
                            }

                            Text(
                                text = "Target: $planned • Attempted: $attempted • Correct: $correct • Incorrect: $incorrect • Remaining: $remaining • PYQs: $pyqs",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Difficulty solved: Basic $basicAtt • Moderate $modAtt • Advanced $advAtt",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )

                            val ratio = if (planned > 0L) (attempted.toFloat() / planned.toFloat()).coerceIn(0f, 1f) else 0f
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                            )

                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                chapTopics.forEach { top ->
                                    OutlinedButton(
                                        onClick = { logPracticeTopic = top },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Rounded.Quiz, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Log: ${top.name.take(18)}", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Manual Chapter Dialog
    if (showAddChapterDialog && activeSubject != null) {
        var cName by remember { mutableStateOf("") }
        var tName by remember { mutableStateOf("") }
        var diff by remember { mutableStateOf(ChapterDifficulty.MODERATE) }
        var hoursStr by remember { mutableStateOf("8") }

        AlertDialog(
            onDismissRequest = { showAddChapterDialog = false },
            title = { Text("Add Chapter to ${activeSubject.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = cName, onValueChange = { cName = it }, label = { Text("Chapter Name") }, singleLine = true)
                    OutlinedTextField(value = tName, onValueChange = { tName = it }, label = { Text("First Topic Name") }, singleLine = true)
                    OutlinedTextField(value = hoursStr, onValueChange = { hoursStr = it.filter { ch -> ch.isDigit() || ch == '.' } }, label = { Text("Estimated Hours") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChapterDifficulty.entries.forEach { d ->
                            FilterChip(selected = diff == d, onClick = { diff = d }, label = { Text(d.label) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (cName.isNotBlank()) {
                            onAddManualChapter(activeSubject, cName.trim(), tName.trim(), diff, hoursStr.toDoubleOrNull() ?: 8.0)
                            showAddChapterDialog = false
                        }
                    }
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddChapterDialog = false }) { Text("Cancel") } }
        )
    }

    // Add Topic Dialog
    addTopicChapter?.let { chap ->
        var tName by remember { mutableStateOf("") }
        var subsCsv by remember { mutableStateOf("") }
        var qTarget by remember { mutableStateOf("40") }
        AlertDialog(
            onDismissRequest = { addTopicChapter = null },
            title = { Text("Add Topic to ${chap.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = tName, onValueChange = { tName = it }, label = { Text("Topic Name") }, singleLine = true)
                    OutlinedTextField(value = subsCsv, onValueChange = { subsCsv = it }, label = { Text("Subtopics (comma-separated)") })
                    OutlinedTextField(value = qTarget, onValueChange = { qTarget = it.filter(Char::isDigit) }, label = { Text("Target Questions") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (tName.isNotBlank()) {
                        onAddManualTopic(chap, tName.trim(), subsCsv, qTarget.toLongOrNull() ?: 40L)
                        addTopicChapter = null
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { addTopicChapter = null }) { Text("Cancel") } }
        )
    }

    // Log Question Practice Dialog (Part 4D + Part 13)
    logPracticeTopic?.let { topic ->
        var attemptedStr by remember { mutableStateOf("20") }
        var correctStr by remember { mutableStateOf("15") }
        var unattemptedStr by remember { mutableStateOf("0") }
        var pyqsStr by remember { mutableStateOf("5") }
        var difficultyTier by remember { mutableStateOf("MODERATE") }

        val att = attemptedStr.toLongOrNull() ?: 0L
        val cor = (correctStr.toLongOrNull() ?: 0L).coerceAtMost(att)
        val inc = (att - cor).coerceAtLeast(0L)
        val accPreview = if (att > 0L) (cor * 100 / att) else 0L

        AlertDialog(
            onDismissRequest = { logPracticeTopic = null },
            title = { Text("Log Practice: ${topic.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Auto-calculated: Incorrect = $inc • Session Accuracy = $accPreview%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (accPreview < 60 && att >= 5) RoseAlert else EmeraldSuccess
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = attemptedStr, onValueChange = { attemptedStr = it.filter(Char::isDigit) }, label = { Text("Attempted") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = correctStr, onValueChange = { correctStr = it.filter(Char::isDigit) }, label = { Text("Correct") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = unattemptedStr, onValueChange = { unattemptedStr = it.filter(Char::isDigit) }, label = { Text("Unattempted") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = pyqsStr, onValueChange = { pyqsStr = it.filter(Char::isDigit) }, label = { Text("PYQs Done") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("BASIC", "MODERATE", "ADVANCED").forEach { tier ->
                            FilterChip(selected = difficultyTier == tier, onClick = { difficultyTier = tier }, label = { Text(tier.lowercase().replaceFirstChar(Char::uppercase)) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onLogQuestionPractice(
                        topic,
                        att,
                        cor,
                        inc,
                        unattemptedStr.toLongOrNull() ?: 0L,
                        pyqsStr.toLongOrNull() ?: 0L,
                        difficultyTier
                    )
                    logPracticeTopic = null
                }) { Text("Save Practice") }
            },
            dismissButton = { TextButton(onClick = { logPracticeTopic = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopicHierarchyCard(
    topic: SyllabusTopic,
    onStatusChange: (TopicStatus) -> Unit,
    onToggleChecklist: (Boolean, Boolean, Boolean) -> Unit,
    onLogPractice: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(topic.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete topic", modifier = Modifier.size(16.dp))
                }
            }
            if (topic.subtopics.isNotEmpty()) {
                Text(
                    text = "Subtopics: ${topic.subtopics.joinToString(" • ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TopicStatus.entries.forEach { st ->
                    FilterChip(
                        selected = topic.status == st.code,
                        onClick = { onStatusChange(st) },
                        label = { Text(st.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = topic.lectureCompleted, onCheckedChange = { onToggleChecklist(it, topic.readingCompleted, topic.notesCompleted) })
                    Text("Lecture", style = MaterialTheme.typography.labelSmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = topic.readingCompleted, onCheckedChange = { onToggleChecklist(topic.lectureCompleted, it, topic.notesCompleted) })
                    Text("NCERT/Book", style = MaterialTheme.typography.labelSmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = topic.notesCompleted, onCheckedChange = { onToggleChecklist(topic.lectureCompleted, topic.readingCompleted, it) })
                    Text("Notes", style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Qs: ${topic.attemptedQuestions}/${topic.targetQuestions} (${topic.accuracyPercent.toInt()}%)" +
                        if (topic.nextRevisionDateKey.isNotBlank()) " • Next Rev: ${topic.nextRevisionDateKey}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = SkyInfo
                )
                TextButton(onClick = onLogPractice) {
                    Text("Log Qs")
                }
            }
        }
    }
}

@Composable
private fun PracticeMetric(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily), fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
