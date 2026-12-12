package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.nexus.model.DiagnosticStatus
import com.example.ui.theme.CriticalCrimson
import com.example.ui.theme.DeepGraphite
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.HighAmber
import com.example.ui.theme.IceWhite
import com.example.ui.theme.InspectSlate
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NexusPurple
import com.example.ui.theme.NexusPurpleSoft
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TacticalOutline

fun diagnosticStatusColor(status: DiagnosticStatus): Color = when (status) {
    DiagnosticStatus.HEALTHY -> NeonEmerald
    DiagnosticStatus.WARNING -> HighAmber
    DiagnosticStatus.CRITICAL -> CriticalCrimson
    DiagnosticStatus.UNABLE_TO_INSPECT -> InspectSlate
}

@Composable
fun NexusCard(
    modifier: Modifier = Modifier,
    borderColor: Color = TacticalOutline,
    containerColor: Color = ObsidianCard,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ElectricBlue.copy(alpha = 0.05f),
                            Color.Transparent,
                            NexusPurple.copy(alpha = 0.03f),
                        ),
                    ),
                )
                .padding(16.dp),
            content = content,
        )
    }
}

@Composable
fun DiagnosticStatusBadge(
    status: DiagnosticStatus,
    modifier: Modifier = Modifier,
) {
    val color = diagnosticStatusColor(status)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.48f)),
    ) {
        Text(
            text = status.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun NexusHealthRing(
    score: Int?,
    subtitle: String,
    size: Dp = 144.dp,
    modifier: Modifier = Modifier,
) {
    val targetFraction = ((score ?: 0).coerceIn(0, 100)) / 100f
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "nexus_health_ring",
    )
    val accent = when {
        score == null -> InspectSlate
        score >= 82 -> NeonEmerald
        score >= 60 -> ElectricBlueBright
        score >= 40 -> HighAmber
        else -> CriticalCrimson
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 11.dp.toPx()
            val inset = strokePx / 2f + 2.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Outer faint halo ring
            drawCircle(
                color = ElectricBlue.copy(alpha = 0.12f),
                radius = this.size.minDimension / 2f - 1.dp.toPx(),
                style = Stroke(width = 1.dp.toPx()),
            )

            // Track arc
            drawArc(
                color = DeepGraphite,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            // Active sweep gradient arc
            if (score != null) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(NexusPurpleSoft, ElectricBlueBright, accent),
                    ),
                    startAngle = 140f,
                    sweepAngle = 260f * animatedFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = score?.let { "$it" } ?: "--",
                style = MaterialTheme.typography.displayMedium,
                color = accent,
            )
            Text(
                text = subtitle.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel,
            )
        }
    }
}

@Composable
fun ResourceBarMeter(
    label: String,
    valueText: String,
    detailText: String,
    fraction: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "resource_bar",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = IceWhite,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(DeepGraphite),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animated.coerceAtLeast(0.02f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(ElectricBlue, accentColor),
                        ),
                    ),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = detailText,
            style = MaterialTheme.typography.bodySmall,
            color = MutedSteel,
        )
    }
}

@Composable
fun LiveLatencySparklineChart(
    samplesMs: List<Int>,
    modifier: Modifier = Modifier,
) {
    val maxVal = (samplesMs.maxOrNull() ?: 100).coerceAtLeast(60).toFloat()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(128.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(DeepNavy)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (samplesMs.isEmpty()) {
            Text(
                text = "Waiting for live TCP latency probes...",
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height
                val gridLines = 3
                for (i in 0..gridLines) {
                    val y = height * (i.toFloat() / gridLines)
                    drawLine(
                        color = TacticalOutline.copy(alpha = 0.6f),
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                val count = samplesMs.size
                val stepX = if (count > 1) width / (count - 1).toFloat() else width
                val linePath = Path()
                val fillPath = Path()

                samplesMs.forEachIndexed { idx, ms ->
                    val x = if (count > 1) idx * stepX else width / 2f
                    val normalized = (ms.toFloat() / maxVal).coerceIn(0.04f, 0.96f)
                    val y = height - (normalized * height)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, height)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    if (idx == count - 1) {
                        fillPath.lineTo(x, height)
                        fillPath.close()
                    }
                }

                if (count > 1) {
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                ElectricBlueBright.copy(alpha = 0.28f),
                                NexusPurple.copy(alpha = 0.04f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    drawPath(
                        path = linePath,
                        brush = Brush.horizontalGradient(
                            colors = listOf(NexusPurpleSoft, ElectricBlueBright),
                        ),
                        style = Stroke(
                            width = 2.4.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                // Draw sample nodes
                samplesMs.forEachIndexed { idx, ms ->
                    val x = if (count > 1) idx * stepX else width / 2f
                    val normalized = (ms.toFloat() / maxVal).coerceIn(0.04f, 0.96f)
                    val y = height - (normalized * height)
                    val pointColor = when {
                        ms <= 60 -> NeonEmerald
                        ms <= 120 -> ElectricBlueBright
                        else -> HighAmber
                    }
                    drawCircle(
                        color = pointColor,
                        radius = 3.2.dp.toPx(),
                        center = Offset(x, y),
                    )
                }
            }
        }
    }
}
