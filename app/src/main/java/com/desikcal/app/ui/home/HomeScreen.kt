package com.desikcal.app.ui.home

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desikcal.app.core.theme.DesiKcalColors
import com.desikcal.app.domain.model.Meal
import com.desikcal.app.domain.model.MealSlot
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    onScanClick: (MealSlot) -> Unit,
    onSearchClick: (MealSlot) -> Unit,
    onMealClick: (String, MealSlot) -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    HomeContent(
        state = state,
        onPreviousDay = viewModel::selectPreviousDay,
        onNextDay = viewModel::selectNextDay,
        onTodayClick = viewModel::selectToday,
        onScanClick = onScanClick,
        onSearchClick = onSearchClick,
        onMealClick = onMealClick,
        onDeleteMeal = viewModel::deleteMeal
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeContent(
    state: HomeUiState,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onTodayClick: () -> Unit,
    onScanClick: (MealSlot) -> Unit,
    onSearchClick: (MealSlot) -> Unit,
    onMealClick: (String, MealSlot) -> Unit,
    onDeleteMeal: (String) -> Unit
) {
    val defaultSlot = suggestCurrentMealSlot()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "DesiKcal",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                actions = {
                    IconButton(onClick = { onSearchClick(defaultSlot) }) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search Indian foods"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onScanClick(defaultSlot) },
                icon = {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null
                    )
                },
                text = { Text(text = "Scan Meal") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                DateSelectorRow(
                    selectedDate = state.selectedDate,
                    onPreviousDay = onPreviousDay,
                    onNextDay = onNextDay,
                    onTodayClick = onTodayClick
                )
            }

            if (state.errorMessage != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            item {
                CalorieRingCard(
                    consumed = state.totals.calories,
                    target = state.targets.calories,
                    remaining = state.remainingCalories,
                    progress = state.calorieProgress
                )
            }

            item {
                MacrosProgressCard(state = state)
            }

            MealSlot.entries.forEach { slot ->
                val mealsForSlot = state.mealsBySlot[slot].orEmpty()
                item(key = slot.name) {
                    MealSlotCard(
                        slot = slot,
                        meals = mealsForSlot,
                        onAddClick = { onSearchClick(slot) },
                        onMealClick = { mealId -> onMealClick(mealId, slot) },
                        onDeleteMeal = onDeleteMeal
                    )
                }
            }
        }
    }
}

@Composable
private fun DateSelectorRow(
    selectedDate: LocalDate,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onTodayClick: () -> Unit
) {
    val today = LocalDate.now(HomeUiState.IST_ZONE)
    val label = when (selectedDate) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        today.plusDays(1) -> "Tomorrow"
        else -> selectedDate.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onPreviousDay) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Previous day"
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onTodayClick)
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )
        IconButton(onClick = onNextDay) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Next day"
            )
        }
    }
}

@Composable
private fun CalorieRingCard(
    consumed: Int,
    target: Int,
    remaining: Int,
    progress: Float
) {
    val isOver = remaining < 0
    val ringColor = if (isOver) DesiKcalColors.OverTarget else MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Box(
                modifier = Modifier.size(128.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = stroke
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        style = stroke
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (isOver) "${-remaining}" else "$remaining",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isOver) DesiKcalColors.OverTarget else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isOver) "kcal over" else "kcal left",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Daily Calories",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "$consumed / $target kcal",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Estimated from your logged Indian meals",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MacrosProgressCard(state: HomeUiState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Macros",
                style = MaterialTheme.typography.titleMedium
            )
            MacroProgressRow(
                label = "Protein",
                currentG = state.totals.proteinG,
                targetG = state.targets.proteinG,
                progress = state.proteinProgress,
                color = DesiKcalColors.Protein
            )
            MacroProgressRow(
                label = "Carbs",
                currentG = state.totals.carbsG,
                targetG = state.targets.carbsG,
                progress = state.carbsProgress,
                color = DesiKcalColors.Carbs
            )
            MacroProgressRow(
                label = "Fat",
                currentG = state.totals.fatG,
                targetG = state.targets.fatG,
                progress = state.fatProgress,
                color = DesiKcalColors.Fat
            )
            MacroProgressRow(
                label = "Fiber",
                currentG = state.totals.fiberG,
                targetG = state.fiberTargetG,
                progress = state.fiberProgress,
                color = DesiKcalColors.Fiber
            )
        }
    }
}

@Composable
private fun MacroProgressRow(
    label: String,
    currentG: Double,
    targetG: Int,
    progress: Float,
    color: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "${formatGrams(currentG)} / $targetG g",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
private fun MealSlotCard(
    slot: MealSlot,
    meals: List<Meal>,
    onAddClick: () -> Unit,
    onMealClick: (String) -> Unit,
    onDeleteMeal: (String) -> Unit
) {
    val slotCalories = meals.sumOf { it.totals.calories }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = slot.label,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "$slotCalories kcal",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onAddClick) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add food to ${slot.label}"
                    )
                }
            }

            if (meals.isEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "No meals logged yet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                meals.forEachIndexed { index, meal ->
                    if (index > 0) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    }
                    MealItemRow(
                        meal = meal,
                        onClick = { onMealClick(meal.mealId) },
                        onDeleteClick = { onDeleteMeal(meal.mealId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MealItemRow(
    meal: Meal,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val totals = meal.totals
    val title = meal.items.joinToString(", ") { it.name }.ifEmpty { "Logged Meal" }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${totals.calories} kcal · P ${formatGrams(totals.proteinG)}g · C ${formatGrams(totals.carbsG)}g · F ${formatGrams(totals.fatG)}g",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = onDeleteClick) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "Delete meal",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatGrams(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.ENGLISH, "%.1f", value)

private fun suggestCurrentMealSlot(): MealSlot {
    val hour = LocalTime.now(HomeUiState.IST_ZONE).hour
    return when (hour) {
        in 5..10 -> MealSlot.BREAKFAST
        in 11..15 -> MealSlot.LUNCH
        in 18..22 -> MealSlot.DINNER
        else -> MealSlot.SNACK
    }
}
