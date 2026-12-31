package com.desikcal.app.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desikcal.app.core.theme.DesiKcalColors
import java.util.Locale
import kotlin.math.max

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    HistoryContent(
        state = state,
        onSelectRange = viewModel::selectRange
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryContent(
    state: HistoryUiState,
    onSelectRange: (HistoryRange) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = "History") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HistoryRange.entries.forEach { range ->
                    FilterChip(
                        selected = state.selectedRange == range,
                        onClick = { onSelectRange(range) },
                        label = { Text(text = range.label) }
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Daily Calories vs Target",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Target: ${state.targetCalories} kcal",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    CalorieBarChart(
                        points = state.dailyPoints,
                        targetCalories = state.targetCalories,
                        isThirtyDay = state.selectedRange == HistoryRange.THIRTY_DAYS
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendItem(
                            color = MaterialTheme.colorScheme.primary,
                            label = "Within Target"
                        )
                        LegendItem(
                            color = DesiKcalColors.OverTarget,
                            label = "Over Target"
                        )
                        LegendItem(
                            color = MaterialTheme.colorScheme.secondary,
                            label = "Target Line"
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Averages",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${state.daysLogged} / ${state.selectedRange.days} days logged",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = "${state.averageCalories} kcal / day",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MacroAverageCell("Protein", formatGrams(state.averageProteinG))
                        MacroAverageCell("Carbs", formatGrams(state.averageCarbsG))
                        MacroAverageCell("Fat", formatGrams(state.averageFatG))
                        MacroAverageCell("Fiber", formatGrams(state.averageFiberG))
                    }
                }
            }
        }
    }
}

@Composable
private fun CalorieBarChart(
    points: List<DailyCaloriePoint>,
    targetCalories: Int,
    isThirtyDay: Boolean
) {
    val barColor = MaterialTheme.colorScheme.primary
    val overTargetColor = DesiKcalColors.OverTarget
    val emptyBarColor = MaterialTheme.colorScheme.surfaceVariant
    val targetLineColor = MaterialTheme.colorScheme.secondary

    val maxCalorieValue = max(
        targetCalories,
        points.maxOfOrNull { it.calories } ?: targetCalories
    ).coerceAtLeast(1)
    val chartMax = maxCalorieValue * 1.15f

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
        ) {
            if (points.isEmpty()) return@Canvas

            val chartHeight = size.height
            val slotWidth = size.width / points.size.toFloat()
            val barWidth = slotWidth * (if (isThirtyDay) 0.65f else 0.55f)

            // Draw daily bars
            points.forEachIndexed { index, point ->
                val x = index * slotWidth + (slotWidth - barWidth) / 2f
                val fraction = (point.calories.toFloat() / chartMax).coerceIn(0f, 1f)
                val barHeight = if (point.calories == 0) 4.dp.toPx() else (fraction * chartHeight).coerceAtLeast(4.dp.toPx())
                val y = chartHeight - barHeight

                val fillColor = when {
                    point.calories == 0 -> emptyBarColor
                    point.calories > targetCalories -> overTargetColor
                    else -> barColor
                }

                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(x = x, y = y),
                    size = Size(width = barWidth, height = barHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }

            // Draw dashed target line
            val targetY = chartHeight - ((targetCalories.toFloat() / chartMax).coerceIn(0f, 1f) * chartHeight)
            drawLine(
                color = targetLineColor,
                start = Offset(0f, targetY),
                end = Offset(size.width, targetY),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            )
        }

        // X-axis labels
        Row(modifier = Modifier.fillMaxWidth()) {
            val step = if (isThirtyDay) 5 else 1
            points.forEachIndexed { index, point ->
                val showLabel = !isThirtyDay || index % step == 0 || index == points.lastIndex
                Text(
                    text = if (showLabel) point.label else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color = color, shape = RoundedCornerShape(2.dp))
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MacroAverageCell(label: String, grams: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "${grams}g",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatGrams(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.ENGLISH, "%.1f", value)
