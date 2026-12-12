package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.IssueSeverity
import com.example.model.RepairCapability
import com.example.model.RepairOutcome
import com.example.ui.theme.CriticalCrimson
import com.example.ui.theme.CriticalCrimsonContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.HighAmber
import com.example.ui.theme.HighAmberContainer
import com.example.ui.theme.LowSky
import com.example.ui.theme.LowSkyContainer
import com.example.ui.theme.MediumGold
import com.example.ui.theme.MediumGoldContainer
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonEmeraldContainer
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TacticalOutline
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun severityColor(severity: IssueSeverity): Color = when (severity) {
    IssueSeverity.CRITICAL -> CriticalCrimson
    IssueSeverity.HIGH -> HighAmber
    IssueSeverity.MEDIUM -> MediumGold
    IssueSeverity.LOW -> LowSky
}

fun severityContainerColor(severity: IssueSeverity): Color = when (severity) {
    IssueSeverity.CRITICAL -> CriticalCrimsonContainer
    IssueSeverity.HIGH -> HighAmberContainer
    IssueSeverity.MEDIUM -> MediumGoldContainer
    IssueSeverity.LOW -> LowSkyContainer
}

fun healthColor(score: Int): Color = when {
    score >= 82 -> NeonEmerald
    score >= 60 -> ElectricCyan
    score >= 38 -> HighAmber
    else -> CriticalCrimson
}

fun outcomeColor(outcome: RepairOutcome): Color = when (outcome) {
    RepairOutcome.FIXED -> NeonEmerald
    RepairOutcome.PARTIALLY_FIXED -> HighAmber
    RepairOutcome.MANUAL_REQUIRED -> LowSky
    RepairOutcome.CANNOT_FIX -> CriticalCrimson
    RepairOutcome.RUNNING, RepairOutcome.VERIFYING -> ElectricCyan
    RepairOutcome.AWAITING_USER_ACTION -> MediumGold
    RepairOutcome.PENDING -> MutedSteel
}

@Composable
fun TacticalCard(
    modifier: Modifier = Modifier,
    borderColor: Color = TacticalOutline,
    containerColor: Color = ObsidianCard,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content,
        )
    }
}

@Composable
fun SeverityBadge(
    severity: IssueSeverity,
    modifier: Modifier = Modifier,
) {
    val fg = severityColor(severity)
    val bg = severityContainerColor(severity)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = severity.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun RepairCapabilityBadge(
    capability: RepairCapability,
    modifier: Modifier = Modifier,
) {
    val (fg, bg) = when (capability) {
        RepairCapability.AUTO_FIXABLE -> NeonEmerald to NeonEmeraldContainer
        RepairCapability.PARTIAL_GUIDED -> ElectricCyan to ElectricCyanContainer
        RepairCapability.MANUAL_REQUIRED -> HighAmber to HighAmberContainer
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = capability.badgeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.5f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun HealthGaugeArc(
    score: Int,
    modifier: Modifier = Modifier,
    size: Dp = 116.dp,
    label: String = "HEALTH",
) {
    val accent = healthColor(score)
    val sweep = (score.coerceIn(0, 100) / 100f) * 260f

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 10.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)

            // Track
            drawArc(
                color = TacticalOutline,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            // Value glow arc
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(ElectricCyan, accent, accent),
                ),
                startAngle = 140f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score%",
                style = MaterialTheme.typography.headlineLarge,
                color = accent,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel,
            )
        }
    }
}

@Composable
fun LatencySparkline(
    samplesMs: List<Int>,
    accentColor: Color = ElectricCyan,
    modifier: Modifier = Modifier,
) {
    if (samplesMs.isEmpty()) return
    val maxVal = (samplesMs.maxOrNull() ?: 100).coerceAtLeast(30)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp),
    ) {
        val count = samplesMs.size
        val spacing = 4.dp.toPx()
        val barWidth = ((size.width - spacing * (count - 1)) / count).coerceAtLeast(4.dp.toPx())
        samplesMs.forEachIndexed { idx, value ->
            val ratio = (value.toFloat() / maxVal.toFloat()).coerceIn(0.12f, 1f)
            val barH = size.height * ratio
            val x = idx * (barWidth + spacing)
            val barColor = when {
                value <= 55 -> NeonEmerald
                value <= 105 -> accentColor
                value <= 165 -> HighAmber
                else -> CriticalCrimson
            }
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, size.height - barH),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
        }
    }
}

@Composable
fun RadarSweepCanvas(
    progressFraction: Float,
    modifier: Modifier = Modifier,
    accentColor: Color = ElectricCyan,
) {
    val infinite = rememberInfiniteTransition(label = "radar_sweep")
    val sweepAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sweep_angle",
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f - 8.dp.toPx()

        // Concentric radar rings
        listOf(1f, 0.72f, 0.45f).forEach { factor ->
            drawCircle(
                color = accentColor.copy(alpha = 0.22f),
                radius = radius * factor,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        // Crosshair axes
        drawLine(
            color = accentColor.copy(alpha = 0.14f),
            start = Offset(center.x - radius, center.y),
            end = Offset(center.x + radius, center.y),
            strokeWidth = 1.dp.toPx(),
        )
        drawLine(
            color = accentColor.copy(alpha = 0.14f),
            start = Offset(center.x, center.y - radius),
            end = Offset(center.x, center.y + radius),
            strokeWidth = 1.dp.toPx(),
        )

        // Rotating sweep wedge
        rotate(degrees = sweepAngle, pivot = center) {
            drawArc(
                brush = Brush.sweepGradient(
                    0.0f to Color.Transparent,
                    0.72f to Color.Transparent,
                    0.96f to accentColor.copy(alpha = 0.38f),
                    1.0f to accentColor.copy(alpha = 0.85f),
                    center = center,
                ),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = true,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2f, radius * 2f),
            )
            // Leading beam line
            val rad = 0.0
            val beamEnd = Offset(
                center.x + (radius * cos(rad)).toFloat(),
                center.y + (radius * sin(rad)).toFloat(),
            )
            drawLine(
                color = accentColor,
                start = center,
                end = beamEnd,
                strokeWidth = 2.dp.toPx(),
            )
        }

        // Outer progress ring
        drawArc(
            color = NeonEmerald,
            startAngle = -90f,
            sweepAngle = (progressFraction.coerceIn(0f, 1f) * 360f),
            useCenter = false,
            topLeft = Offset(center.x - radius - 4.dp.toPx(), center.y - radius - 4.dp.toPx()),
            size = Size((radius + 4.dp.toPx()) * 2f, (radius + 4.dp.toPx()) * 2f),
            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}
