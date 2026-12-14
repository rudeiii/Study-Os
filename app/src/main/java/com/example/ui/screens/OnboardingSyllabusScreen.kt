package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.SyllabusAttachmentInput
import com.example.data.model.ChapterDifficulty
import com.example.data.model.DraftChapter
import com.example.data.model.DraftTopic
import com.example.data.model.ExamCategory
import com.example.data.model.StudentProfile
import com.example.data.model.SyllabusExtractionPreview
import com.example.ui.components.AiStatusBanner
import com.example.viewmodel.AiActionState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingSyllabusScreen(
    defaultDisplayName: String,
    existingProfile: StudentProfile?,
    attachments: List<SyllabusAttachmentInput>,
    preview: SyllabusExtractionPreview?,
    aiState: AiActionState,
    onDismissAiBanner: () -> Unit,
    onAddFiles: (List<android.net.Uri>) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onExtractSyllabus: (ExamCategory, String, String, String, String) -> Unit,
    onInitManualEditor: (ExamCategory, String) -> Unit,
    onUpdatePreviewSubjects: (List<com.example.data.model.DraftSubject>) -> Unit,
    onConfirmPermanentSyllabus: (StudentProfile) -> Unit,
    onSignOut: () -> Unit
) {
    var step by remember(preview) { mutableIntStateOf(if (preview != null) 2 else 0) }
    var displayName by remember { mutableStateOf(existingProfile?.displayName?.ifBlank { defaultDisplayName } ?: defaultDisplayName) }
    var selectedExam by remember { mutableStateOf(existingProfile?.examEnum() ?: ExamCategory.NEET_UG) }
    var selectedBoard by remember { mutableStateOf(existingProfile?.board?.ifBlank { "CBSE" } ?: "CBSE") }
    var customStateBoard by remember { mutableStateOf("") }
    var selectedStream by remember { mutableStateOf(existingProfile?.stream?.ifBlank { "Science" } ?: "Science") }
    var academicYear by remember { mutableStateOf(existingProfile?.academicYear?.ifBlank { "2026-27" } ?: "2026-27") }
    var monthsUntilExam by remember { mutableFloatStateOf(6f) }
    var defaultWeeklyHours by remember { mutableFloatStateOf((existingProfile?.defaultWeeklyHours ?: 35.0).toFloat()) }
    var commitments by remember { mutableStateOf(existingProfile?.fixedCommitmentsSummary ?: "School / Coaching: 09:00–15:00") }
    var pastedSyllabusText by remember { mutableStateOf("") }

    // Zero-permission SAF multi-document picker (PDFs + text documents)
    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris -> if (uris.isNotEmpty()) onAddFiles(uris) }
    )

    // Zero-permission Android Photo Picker (multiple syllabus page photos)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10),
        onResult = { uris -> if (uris.isNotEmpty()) onAddFiles(uris) }
    )

    val resolvedBoard = when {
        !selectedExam.supportsBoard -> ""
        selectedBoard == "State Board" && customStateBoard.isNotBlank() -> customStateBoard.trim()
        else -> selectedBoard
    }
    val resolvedStream = if (selectedExam.supportsStream) selectedStream else ""

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AiStatusBanner(aiState = aiState, onDismiss = onDismissAiBanner)

        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "One-Time Academic Setup",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Step ${step + 1} of 3 • Saved permanently to your account",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onSignOut) {
                    Text("Sign Out")
                }
            }

            // Step indicator pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("1. Exam & Routine", "2. Full Syllabus Upload", "3. Verify & Lock").forEachIndexed { idx, label ->
                    val active = step == idx
                    Surface(
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                            maxLines = 1
                        )
                    }
                }
            }

            when (step) {
                0 -> {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { displayName = it },
                                label = { Text("Your Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("onboarding_name_input")
                            )

                            Text("Select Target Examination (4 Supported Categories)", style = MaterialTheme.typography.titleSmall)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ExamCategory.entries.forEach { exam ->
                                    FilterChip(
                                        selected = selectedExam == exam,
                                        onClick = { selectedExam = exam },
                                        label = { Text(exam.label) },
                                        modifier = Modifier.testTag("exam_chip_${exam.code.lowercase()}")
                                    )
                                }
                            }

                            if (selectedExam.supportsBoard) {
                                Text("Select Academic Board", style = MaterialTheme.typography.titleSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("CBSE", "ICSE", "State Board").forEach { b ->
                                        FilterChip(
                                            selected = selectedBoard == b,
                                            onClick = { selectedBoard = b },
                                            label = { Text(b) }
                                        )
                                    }
                                }
                                if (selectedBoard == "State Board") {
                                    OutlinedTextField(
                                        value = customStateBoard,
                                        onValueChange = { customStateBoard = it },
                                        label = { Text("State Board Name (e.g., Maharashtra HSC, UP Board)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            if (selectedExam.supportsStream) {
                                Text("Select Class 12 Stream", style = MaterialTheme.typography.titleSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("Science", "Commerce", "Arts / Humanities").forEach { st ->
                                        FilterChip(
                                            selected = selectedStream == st,
                                            onClick = { selectedStream = st },
                                            label = { Text(st) }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = academicYear,
                                onValueChange = { academicYear = it },
                                label = { Text("Academic Year (e.g., 2026-27)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text(
                                text = "Exam Timeline: ~${monthsUntilExam.toInt()} months remaining",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Slider(
                                value = monthsUntilExam,
                                onValueChange = { monthsUntilExam = it },
                                valueRange = 1f..24f,
                                steps = 22
                            )

                            Text(
                                text = "Typical Weekly Study Availability: ${defaultWeeklyHours.toInt()} hrs/week",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Slider(
                                value = defaultWeeklyHours,
                                onValueChange = { defaultWeeklyHours = it },
                                valueRange = 10f..70f,
                                steps = 11
                            )

                            OutlinedTextField(
                                value = commitments,
                                onValueChange = { commitments = it },
                                label = { Text("Fixed Daily Commitments (saved permanently)") },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = { step = 1 },
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("onboarding_next_to_upload")
                            ) {
                                Text("Continue to One-Time Syllabus Upload")
                            }
                        }
                    }
                }

                1 -> {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text(
                                        text = "Upload your complete academic year syllabus ONCE. Study OS stores it permanently in your account and never asks you to re-upload.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        docPickerLauncher.launch(arrayOf("application/pdf", "text/*"))
                                    },
                                    modifier = Modifier.weight(1f).height(50.dp).testTag("pick_syllabus_pdfs_button")
                                ) {
                                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("PDFs / Docs")
                                }
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.weight(1f).height(50.dp).testTag("pick_syllabus_images_button")
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Page Photos")
                                }
                            }

                            if (attachments.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Attached Files (${attachments.size})", style = MaterialTheme.typography.labelLarge)
                                    attachments.forEach { att ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = att.displayName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(
                                                    onClick = { onRemoveAttachment(att.displayName) },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Rounded.Close, contentDescription = "Remove file", modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = pastedSyllabusText,
                                onValueChange = { pastedSyllabusText = it },
                                label = { Text("Or paste full syllabus text / chapter list here") },
                                placeholder = {
                                    Text("Example:\nPhysics: Kinematics, Laws of Motion, Work Energy Power, Rotational Motion...\nChemistry: Atomic Structure, Chemical Bonding, Thermodynamics...\nBiology: Cell Biology, Genetics, Human Physiology...")
                                },
                                minLines = 5,
                                maxLines = 10,
                                modifier = Modifier.fillMaxWidth().testTag("syllabus_paste_input")
                            )

                            val isBusy = aiState is AiActionState.Busy
                            Button(
                                onClick = {
                                    onExtractSyllabus(
                                        selectedExam,
                                        resolvedBoard,
                                        resolvedStream,
                                        academicYear,
                                        pastedSyllabusText
                                    )
                                },
                                enabled = !isBusy && (attachments.isNotEmpty() || pastedSyllabusText.isNotBlank()),
                                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("extract_syllabus_ai_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isBusy) "Extracting Syllabus..." else "Extract Full Syllabus with AI")
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(onClick = { step = 0 }) {
                                    Text("Back")
                                }
                                TextButton(
                                    onClick = {
                                        onInitManualEditor(selectedExam, resolvedStream)
                                        step = 2
                                    },
                                    modifier = Modifier.testTag("build_manual_syllabus_button")
                                ) {
                                    Text("Enter Chapters Manually")
                                }
                            }
                        }
                    }
                }

                2 -> {
                    val currentPreview = preview
                    if (currentPreview == null) {
                        Text("No syllabus preview loaded yet.")
                        OutlinedButton(onClick = { step = 1 }) { Text("Back to Upload") }
                    } else {
                        if (currentPreview.detectedExamNotes.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = currentPreview.detectedExamNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        if (currentPreview.duplicateWarnings.isNotEmpty() || currentPreview.uncertainPortions.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(18.dp))
                                        Text("Verification Required", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                    currentPreview.duplicateWarnings.forEach { w ->
                                        Text("• Duplicate removed: $w", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                    currentPreview.uncertainPortions.forEach { u ->
                                        Text("• Please verify: $u", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                                    }
                                }
                            }
                        }

                        currentPreview.subjects.forEachIndexed { sIdx, subject ->
                            var newChapterName by remember(subject.id) { mutableStateOf("") }
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${subject.name} (${subject.chapters.size} chapters)",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "~${subject.estimatedHours.toInt()}h",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    subject.chapters.forEachIndexed { cIdx, chap ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    OutlinedTextField(
                                                        value = chap.name,
                                                        onValueChange = { renamed ->
                                                            val updatedSubjects = currentPreview.subjects.toMutableList()
                                                            val updatedChaps = subject.chapters.toMutableList()
                                                            updatedChaps[cIdx] = chap.copy(name = renamed)
                                                            updatedSubjects[sIdx] = subject.copy(chapters = updatedChaps)
                                                            onUpdatePreviewSubjects(updatedSubjects)
                                                        },
                                                        label = { Text("Chapter ${cIdx + 1} (${chap.difficulty.label})") },
                                                        singleLine = true,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    IconButton(
                                                        onClick = {
                                                            val updatedSubjects = currentPreview.subjects.toMutableList()
                                                            val updatedChaps = subject.chapters.toMutableList().apply { removeAt(cIdx) }
                                                            updatedSubjects[sIdx] = subject.copy(chapters = updatedChaps)
                                                            onUpdatePreviewSubjects(updatedSubjects)
                                                        }
                                                    ) {
                                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove chapter")
                                                    }
                                                }
                                                Text(
                                                    text = "Topics: ${chap.topics.joinToString(", ") { it.name }.ifBlank { "General overview" }}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (chap.dependencies.isNotEmpty()) {
                                                    Text(
                                                        text = "Prereqs: ${chap.dependencies.joinToString(", ")}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.secondary
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = newChapterName,
                                            onValueChange = { newChapterName = it },
                                            label = { Text("Add missing chapter to ${subject.name}") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                if (newChapterName.isNotBlank()) {
                                                    val updatedSubjects = currentPreview.subjects.toMutableList()
                                                    val added = DraftChapter(
                                                        name = newChapterName.trim(),
                                                        difficulty = ChapterDifficulty.MODERATE,
                                                        estimatedHours = 8.0,
                                                        topics = listOf(DraftTopic(name = "${newChapterName.trim()} Core Concepts"))
                                                    )
                                                    updatedSubjects[sIdx] = subject.copy(chapters = subject.chapters + added)
                                                    onUpdatePreviewSubjects(updatedSubjects)
                                                    newChapterName = ""
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = "Add chapter")
                                        }
                                    }
                                }
                            }
                        }

                        val isBusy = aiState is AiActionState.Busy
                        Button(
                            onClick = {
                                val examMillis = System.currentTimeMillis() + (monthsUntilExam.toLong() * 30L * 86_400_000L)
                                val profile = StudentProfile(
                                    displayName = displayName.trim().ifBlank { "Student" },
                                    examCategory = selectedExam.code,
                                    board = resolvedBoard,
                                    stream = resolvedStream,
                                    academicYear = academicYear.trim().ifBlank { "2026-27" },
                                    examDateMillis = examMillis,
                                    syllabusConfirmed = true,
                                    fixedCommitmentsSummary = commitments.trim(),
                                    defaultWeeklyHours = defaultWeeklyHours.toDouble()
                                )
                                onConfirmPermanentSyllabus(profile)
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("confirm_permanent_syllabus_button")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isBusy) "Saving & Building Roadmap..." else "Confirm & Save Complete Syllabus Permanently")
                        }

                        TextButton(onClick = { step = 1 }) {
                            Text("Back to Syllabus Upload")
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
