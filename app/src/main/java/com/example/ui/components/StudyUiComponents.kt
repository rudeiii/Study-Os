package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.HistoryEdu
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityType
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoseAlert
import com.example.ui.theme.SkyInfo
import com.example.ui.theme.VioletConcept
import com.example.viewmodel.AiActionState
import java.util.Locale

@Composable
fun StudyProgressRing(
    progress: Float,
    centerValue: String,
    label: String,
    ringColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    strokeWidth: Dp = 8.dp
) {
    val clamped = progress.coerceIn(0f, 1f)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
            Canvas(modifier = Modifier.size(size)) {
                val strokePx = strokeWidth.toPx()
                val inset = strokePx / 2f
                val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * clamped,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
            Text(
                text = centerValue,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun AiStatusBanner(
    aiState: AiActionState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = aiState !is AiActionState.Idle, modifier = modifier) {
        val (container, content, icon) = when (aiState) {
            is AiActionState.Busy -> Triple(
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.onPrimaryContainer,
                Icons.Outlined.AutoAwesome
            )
            is AiActionState.Error -> Triple(
                MaterialTheme.colorScheme.errorContainer,
                MaterialTheme.colorScheme.onErrorContainer,
                Icons.Outlined.ErrorOutline
            )
            is AiActionState.Message -> Triple(
                MaterialTheme.colorScheme.tertiaryContainer,
                MaterialTheme.colorScheme.onTertiaryContainer,
                Icons.Outlined.AutoAwesome
            )
            AiActionState.Idle -> Triple(
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.onSurfaceVariant,
                Icons.Outlined.AutoAwesome
            )
        }
        Surface(
            color = container,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (aiState is AiActionState.Busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = content
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = content,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = when (aiState) {
                        is AiActionState.Busy -> aiState.statusLabel
                        is AiActionState.Error -> aiState.message
                        is AiActionState.Message -> aiState.text
                        AiActionState.Idle -> ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = content,
                    modifier = Modifier.weight(1f)
                )
                if (aiState !is AiActionState.Busy) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Dismiss status banner",
                            tint = content,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

fun activityIcon(type: ActivityType): ImageVector = when (type) {
    ActivityType.LECTURE -> Icons.Rounded.PlayCircle
    ActivityType.TEXTBOOK_READING -> Icons.Rounded.Book
    ActivityType.CONCEPT_LEARNING -> Icons.Rounded.Lightbulb
    ActivityType.NOTES -> Icons.Rounded.EditNote
    ActivityType.QUESTION_PRACTICE -> Icons.Rounded.Quiz
    ActivityType.PYQS -> Icons.Rounded.HistoryEdu
    ActivityType.REVISION -> Icons.Rounded.Refresh
    ActivityType.CHAPTER_TEST, ActivityType.MOCK_TEST -> Icons.Rounded.School
    ActivityType.BREAK -> Icons.Rounded.Coffee
}

fun activityAccentColor(type: ActivityType): Color = when (type) {
    ActivityType.LECTURE -> SkyInfo
    ActivityType.TEXTBOOK_READING -> EmeraldSuccess
    ActivityType.CONCEPT_LEARNING -> VioletConcept
    ActivityType.NOTES -> GoldHighlight
    ActivityType.QUESTION_PRACTICE -> Color(0xFF2563EB)
    ActivityType.PYQS -> Color(0xFFD97706)
    ActivityType.REVISION -> Color(0xFF0D9488)
    ActivityType.CHAPTER_TEST, ActivityType.MOCK_TEST -> RoseAlert
    ActivityType.BREAK -> Color(0xFF64748B)
}

@Composable
fun StatusPill(text: String, accentColor: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(accentColor.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accentColor,
            maxLines = 1
        )
    }
}

fun formatDurationHms(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hrs = safe / 3600L
    val mins = (safe % 3600L) / 60L
    val secs = safe % 60L
    return if (hrs > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

fun formatHoursCompact(hours: Double): String =
    String.format(Locale.US, "%.1fh", hours.coerceAtLeast(0.0))
