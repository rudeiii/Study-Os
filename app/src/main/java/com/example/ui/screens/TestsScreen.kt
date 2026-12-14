package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AcademicTest
import com.example.data.model.ExamCategory
import com.example.data.model.StudentProfile
import com.example.data.model.StudyDates
import com.example.data.model.SyllabusChapter
import com.example.data.model.SyllabusSubject
import com.example.data.model.TestQuestionItem
import com.example.data.model.TestType
import com.example.ui.components.StatusPill
import com.example.ui.components.formatDurationHms
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoseAlert
import com.example.viewmodel.AiActionState
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TestsScreen(
    profile: StudentProfile,
    subjects: List<SyllabusSubject>,
    chapters: List<SyllabusChapter>,
    tests: List<AcademicTest>,
    aiState: AiActionState,
    onCreateAiTest: (String, TestType, String, List<String>, Int, Int, Double, Double, String) -> Unit,
    onSaveProgress: (AcademicTest, List<TestQuestionItem>) -> Unit,
    onSubmitTest: (AcademicTest, List<TestQuestionItem>) -> Unit
) {
    var activeTestId by remember { mutableStateOf<String?>(null) }
    var viewingResultTestId by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val activeTest = tests.firstOrNull { it.id == activeTestId }
    val resultTest = tests.firstOrNull { it.id == viewingResultTestId }

    when {
        activeTest != null -> {
            BackHandler { activeTestId = null }
            InAppTestRunner(
                test = activeTest,
                onSaveAndExit = { updated ->
                    onSaveProgress(activeTest, updated)
                    activeTestId = null
                },
                onSubmit = { finalQ ->
                    onSubmitTest(activeTest, finalQ)
                    activeTestId = null
                    viewingResultTestId = activeTest.id
                }
            )
        }

        resultTest != null -> {
            BackHandler { viewingResultTestId = null }
            TestResultAnalysisView(
                test = resultTest,
                onBack = { viewingResultTestId = null }
            )
        }

        else -> {
            val isBusy = aiState is AiActionState.Busy
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "${profile.examEnum().label} Test & Mock Center",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Generate original AI practice tests calibrated to your saved syllabus chapters with editable marking schemes. Authentic official PYQs are referenced separately—never falsely labeled.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Button(
                                onClick = { showCreateDialog = true },
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_ai_test_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isBusy) "Generating Original Questions..." else "Create New Practice / Mock Test")
                            }
                        }
                    }
                }

                if (tests.isEmpty()) {
                    item {
                        Card(shape = RoundedCornerShape(16.dp)) {
                            Text(
                                text = "No tests scheduled or completed yet. Create a chapter test, subject test, or full mock test above to benchmark your accuracy and pinpoint weak topics.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(tests, key = { it.id }) { test ->
                        val completed = test.status == "COMPLETED"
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
                                    Text(test.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    StatusPill(
                                        text = if (completed) "${String.format(Locale.US, "%.1f", test.marksObtained)}/${test.maxMarks.toInt()}" else test.status,
                                        accentColor = if (completed) EmeraldSuccess else GoldHighlight
                                    )
                                }
                                Text(
                                    text = "${TestType.fromCode(test.testType).label} • ${test.subjectName} • ${test.totalQuestions} Qs • ${test.durationMinutes} min • +${test.positiveMarks.toInt()}/-${test.negativeMarks.toInt()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (completed) {
                                    Text(
                                        text = "Accuracy: ${test.accuracyPercent.toInt()}% • Correct: ${test.correctCount} • Incorrect: ${test.incorrectCount} • Unattempted: ${test.unattemptedCount}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldSuccess
                                    )
                                    OutlinedButton(onClick = { viewingResultTestId = test.id }) {
                                        Text("View Result Analysis & Solutions")
                                    }
                                } else {
                                    Button(
                                        onClick = { activeTestId = test.id },
                                        enabled = test.questions.isNotEmpty()
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (test.status == "IN_PROGRESS") "Resume Test" else "Start Test")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create Test Dialog with customizable pattern settings
    if (showCreateDialog) {
        val defaultPos = if (profile.examEnum() in listOf(ExamCategory.NEET_UG, ExamCategory.JEE_MAIN, ExamCategory.JEE_ADVANCED)) "4" else "1"
        val defaultNeg = if (profile.examEnum() in listOf(ExamCategory.NEET_UG, ExamCategory.JEE_MAIN, ExamCategory.JEE_ADVANCED)) "1" else "0"

        var testTitle by remember { mutableStateOf("") }
        var selectedType by remember { mutableStateOf(TestType.CHAPTER_TEST) }
        var selectedSubject by remember { mutableStateOf(subjects.firstOrNull()?.name ?: "Physics") }
        val selectedChaps = remember { mutableStateListOf<String>() }
        var qCountStr by remember { mutableStateOf("10") }
        var durationStr by remember { mutableStateOf("15") }
        var posMarksStr by remember { mutableStateOf(defaultPos) }
        var negMarksStr by remember { mutableStateOf(defaultNeg) }

        val subjectChaps = chapters.filter { it.subjectName == selectedSubject }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Configure Practice / Mock Test") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        OutlinedTextField(value = testTitle, onValueChange = { testTitle = it }, label = { Text("Test Title (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    item {
                        Text("Test Type", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            TestType.entries.forEach { t ->
                                FilterChip(selected = selectedType == t, onClick = { selectedType = t }, label = { Text(t.label) })
                            }
                        }
                    }
                    item {
                        Text("Subject", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            subjects.forEach { s ->
                                FilterChip(
                                    selected = selectedSubject == s.name,
                                    onClick = {
                                        selectedSubject = s.name
                                        selectedChaps.clear()
                                    },
                                    label = { Text(s.name) }
                                )
                            }
                        }
                    }
                    if (subjectChaps.isNotEmpty()) {
                        item {
                            Text("Chapters (Tap to include)", style = MaterialTheme.typography.labelMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                subjectChaps.take(8).forEach { c ->
                                    val picked = c.name in selectedChaps
                                    FilterChip(
                                        selected = picked,
                                        onClick = { if (picked) selectedChaps.remove(c.name) else selectedChaps.add(c.name) },
                                        label = { Text(c.name) }
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = qCountStr, onValueChange = { qCountStr = it.filter(Char::isDigit).take(2) }, label = { Text("Questions (5-25)") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = durationStr, onValueChange = { durationStr = it.filter(Char::isDigit).take(3) }, label = { Text("Minutes") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = posMarksStr, onValueChange = { posMarksStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("+ Marks") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = negMarksStr, onValueChange = { negMarksStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("- Negative") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val chaps = if (selectedChaps.isEmpty()) subjectChaps.take(3).map { it.name } else selectedChaps.toList()
                    onCreateAiTest(
                        testTitle.trim(),
                        selectedType,
                        selectedSubject,
                        chaps,
                        (qCountStr.toIntOrNull() ?: 10).coerceIn(5, 25),
                        (durationStr.toIntOrNull() ?: 15).coerceIn(5, 180),
                        posMarksStr.toDoubleOrNull() ?: 4.0,
                        negMarksStr.toDoubleOrNull() ?: 1.0,
                        StudyDates.todayKey()
                    )
                    showCreateDialog = false
                }) { Text("Generate Test") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun InAppTestRunner(
    test: AcademicTest,
    onSaveAndExit: (List<TestQuestionItem>) -> Unit,
    onSubmit: (List<TestQuestionItem>) -> Unit
) {
    val questions = remember(test.id) { mutableStateListOf(*test.parsedQuestions().toTypedArray()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var remainingSec by remember(test.id) { mutableLongStateOf(test.durationMinutes * 60L) }
    var showSubmitConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(test.id) {
        while (remainingSec > 0L) {
            delay(1000L)
            remainingSec--
        }
        if (remainingSec <= 0L) {
            onSubmit(questions.toList())
        }
    }

    val currentQ = questions.getOrNull(currentIndex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Countdown Timer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onSaveAndExit(questions.toList()) }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Save progress and exit")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(test.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                Text("Q ${currentIndex + 1} of ${questions.size}", style = MaterialTheme.typography.labelSmall)
            }
            Surface(
                color = if (remainingSec < 120) RoseAlert.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = formatDurationHms(remainingSec),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily)
                    )
                }
            }
        }

        // Question Palette Navigation
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(questions.indices.toList()) { idx ->
                val q = questions[idx]
                val bg = when {
                    idx == currentIndex -> MaterialTheme.colorScheme.primary
                    q.markedForReview -> GoldHighlight
                    q.selectedIndex >= 0L -> EmeraldSuccess
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val fg = if (idx == currentIndex || q.markedForReview || q.selectedIndex >= 0L) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    onClick = { currentIndex = idx },
                    color = bg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(38.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${idx + 1}", style = MaterialTheme.typography.labelMedium, color = fg)
                    }
                }
            }
        }

        if (currentQ != null) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill("${currentQ.chapterName} • ${currentQ.difficulty}", MaterialTheme.colorScheme.primary)
                                IconButton(onClick = {
                                    questions[currentIndex] = currentQ.copy(markedForReview = !currentQ.markedForReview)
                                }) {
                                    Icon(
                                        imageVector = if (currentQ.markedForReview) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = "Mark for review",
                                        tint = if (currentQ.markedForReview) GoldHighlight else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(currentQ.prompt, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                items(currentQ.options.indices.toList()) { optIdx ->
                    val selected = currentQ.selectedIndex == optIdx.toLong()
                    val labelChar = ('A' + optIdx)
                    Surface(
                        onClick = {
                            val nextSel = if (selected) -1L else optIdx.toLong()
                            questions[currentIndex] = currentQ.copy(selectedIndex = nextSel)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "$labelChar.",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(currentQ.options[optIdx], style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // Bottom Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { if (currentIndex > 0) currentIndex-- },
                enabled = currentIndex > 0,
                modifier = Modifier.weight(1f)
            ) { Text("Prev") }
            OutlinedButton(
                onClick = { onSaveAndExit(questions.toList()) }
            ) { Text("Save") }
            if (currentIndex < questions.lastIndex) {
                Button(
                    onClick = { currentIndex++ },
                    modifier = Modifier.weight(1f)
                ) { Text("Next") }
            } else {
                Button(
                    onClick = { showSubmitConfirm = true },
                    modifier = Modifier.weight(1f).testTag("submit_test_button")
                ) { Text("Submit") }
            }
        }
    }

    if (showSubmitConfirm) {
        val answered = questions.count { it.selectedIndex >= 0L }
        val reviewed = questions.count { it.markedForReview }
        AlertDialog(
            onDismissRequest = { showSubmitConfirm = false },
            title = { Text("Submit Test?") },
            text = { Text("Answered: $answered / ${questions.size}\nMarked for review: $reviewed\nUnattempted: ${questions.size - answered}\n\nResults will be permanently saved to your test history.") },
            confirmButton = {
                Button(onClick = {
                    showSubmitConfirm = false
                    onSubmit(questions.toList())
                }) { Text("Confirm Submit") }
            },
            dismissButton = { TextButton(onClick = { showSubmitConfirm = false }) { Text("Review More") } }
        )
    }
}

@Composable
private fun TestResultAnalysisView(
    test: AcademicTest,
    onBack: () -> Unit
) {
    val questions = remember(test.id) { test.parsedQuestions() }
    val chapterBreakdown = remember(questions) {
        questions.groupBy { it.chapterName.ifBlank { test.subjectName } }.map { (chap, list) ->
            val cor = list.count { it.selectedIndex == it.correctIndex }
            Triple(chap, cor, list.size)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Tests")
                }
                Text("Test Result Analysis", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }

        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(test.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Score: ${String.format(Locale.US, "%.1f", test.marksObtained)} / ${test.maxMarks.toInt()}  •  Accuracy: ${test.accuracyPercent.toInt()}%",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Correct: ${test.correctCount}  •  Incorrect: ${test.incorrectCount}  •  Unattempted: ${test.unattemptedCount}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (test.weakTopics.isNotEmpty()) {
                        Text(
                            text = "Weak Topics Flagged: ${test.weakTopics.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = RoseAlert
                        )
                    }
                    if (test.recommendedRevision.isNotBlank()) {
                        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Recommended Revision: ${test.recommendedRevision}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Text(
                        text = test.pyqReferenceNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (chapterBreakdown.isNotEmpty()) {
            item {
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Chapter-Wise Performance", style = MaterialTheme.typography.titleSmall)
                        chapterBreakdown.forEach { (chap, cor, tot) ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(chap, style = MaterialTheme.typography.bodySmall)
                                Text("$cor / $tot correct", style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily))
                            }
                        }
                    }
                }
            }
        }

        item { Text("Answer Key & Explanations", style = MaterialTheme.typography.titleMedium) }
        items(questions) { q ->
            val isCorrect = q.selectedIndex == q.correctIndex
            val accent = when {
                q.selectedIndex < 0L -> GoldHighlight
                isCorrect -> EmeraldSuccess
                else -> RoseAlert
            }
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Q${q.index + 1} • ${q.topicName}", style = MaterialTheme.typography.titleSmall)
                        StatusPill(if (q.selectedIndex < 0L) "Skipped" else if (isCorrect) "Correct" else "Incorrect", accent)
                    }
                    Text(q.prompt, style = MaterialTheme.typography.bodyMedium)
                    val correctText = q.options.getOrNull(q.correctIndex.toInt()).orEmpty()
                    Text("Correct Answer: ${('A' + q.correctIndex.toInt())}. $correctText", style = MaterialTheme.typography.labelMedium, color = EmeraldSuccess)
                    if (q.explanation.isNotBlank()) {
                        Text("Explanation: ${q.explanation}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
