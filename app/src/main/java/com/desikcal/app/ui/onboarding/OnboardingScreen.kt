package com.desikcal.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desikcal.app.domain.model.ActivityLevel
import com.desikcal.app.domain.model.DietaryPref
import com.desikcal.app.domain.model.GoalType
import com.desikcal.app.domain.model.Sex

const val ESTIMATION_DISCLAIMER =
    "Calorie estimates vary by home recipe, oil/ghee, and portion size — not medical advice."

@Composable
fun OnboardingScreen(
    onOnboardingComplete: () -> Unit,
    onGoogleSignInClick: () -> Unit = {},
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.isCompleted) {
        if (state.isCompleted) {
            onOnboardingComplete()
        }
    }

    OnboardingContent(
        state = state,
        onEmailChange = viewModel::updateEmail,
        onPasswordChange = viewModel::updatePassword,
        onToggleAuthMode = viewModel::toggleAuthMode,
        onSubmitEmailAuth = viewModel::submitEmailAuth,
        onGoogleSignInClick = onGoogleSignInClick,
        onContinueAsGuest = viewModel::continueAsGuest,
        onDisplayNameChange = viewModel::updateDisplayName,
        onAgeChange = viewModel::updateAge,
        onSexSelected = viewModel::updateSex,
        onHeightChange = viewModel::updateHeight,
        onWeightChange = viewModel::updateWeight,
        onActivitySelected = viewModel::updateActivityLevel,
        onGoalSelected = viewModel::updateGoalType,
        onDietaryPrefSelected = viewModel::updateDietaryPref,
        onCompleteClick = viewModel::completeOnboarding
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnboardingContent(
    state: OnboardingUiState,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onToggleAuthMode: () -> Unit,
    onSubmitEmailAuth: () -> Unit,
    onGoogleSignInClick: () -> Unit,
    onContinueAsGuest: () -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onAgeChange: (String) -> Unit,
    onSexSelected: (Sex) -> Unit,
    onHeightChange: (String) -> Unit,
    onWeightChange: (String) -> Unit,
    onActivitySelected: (ActivityLevel) -> Unit,
    onGoalSelected: (GoalType) -> Unit,
    onDietaryPrefSelected: (DietaryPref) -> Unit,
    onCompleteClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "DesiKcal",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Indian AI Calorie & Macro Counter",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (state.errorMessage != null) {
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

        if (state.statusMessage != null) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {
                Text(
                    text = state.statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Auth Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (state.isSignUpMode) "Create Account" else "Sign In",
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(onClick = onToggleAuthMode) {
                        Text(
                            text = if (state.isSignUpMode) "Have an account? Sign In" else "New? Sign Up"
                        )
                    }
                }

                OutlinedTextField(
                    value = state.email,
                    onValueChange = onEmailChange,
                    label = { Text("Email") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = state.password,
                    onValueChange = onPasswordChange,
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = onSubmitEmailAuth,
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = if (state.isSignUpMode) "Sign Up with Email" else "Sign In with Email")
                }

                OutlinedButton(
                    onClick = onGoogleSignInClick,
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "Continue with Google")
                }

                if (!state.isSignedIn) {
                    TextButton(
                        onClick = onContinueAsGuest,
                        enabled = !state.isLoading,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(text = "Continue as Guest")
                    }
                } else {
                    Text(
                        text = "Signed in and ready to configure your targets.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }

        // Body Metrics & Profile Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Your Profile",
                    style = MaterialTheme.typography.titleMedium
                )

                OutlinedTextField(
                    value = state.displayName,
                    onValueChange = onDisplayNameChange,
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = state.ageInput,
                        onValueChange = onAgeChange,
                        label = { Text("Age") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Sex.entries.forEach { sex ->
                            FilterChip(
                                selected = state.sex == sex,
                                onClick = { onSexSelected(sex) },
                                label = { Text(if (sex == Sex.MALE) "Male" else "Female") }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = state.heightCmInput,
                        onValueChange = onHeightChange,
                        label = { Text("Height (cm)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = state.weightKgInput,
                        onValueChange = onWeightChange,
                        label = { Text("Weight (kg)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "Activity Level",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ActivityLevel.entries.forEach { level ->
                        FilterChip(
                            selected = state.activityLevel == level,
                            onClick = { onActivitySelected(level) },
                            label = { Text(level.label) }
                        )
                    }
                }

                Text(
                    text = "Goal",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GoalType.entries.forEach { goal ->
                        FilterChip(
                            selected = state.goalType == goal,
                            onClick = { onGoalSelected(goal) },
                            label = { Text(goal.label) }
                        )
                    }
                }

                Text(
                    text = "Indian Dietary Preference",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DietaryPref.entries.forEach { pref ->
                        val chipLabel = when (pref) {
                            DietaryPref.VEG -> "Veg"
                            DietaryPref.EGGETARIAN -> "Eggetarian"
                            DietaryPref.NON_VEG -> "Non-Veg"
                            DietaryPref.VEGAN -> "Vegan"
                            DietaryPref.JAIN -> "Jain"
                        }
                        FilterChip(
                            selected = state.dietaryPref == pref,
                            onClick = { onDietaryPrefSelected(pref) },
                            label = { Text(chipLabel) }
                        )
                    }
                }
            }
        }

        // Live TDEE Preview Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Your Daily Target Preview",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "${state.previewTargets.calories} kcal / day",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TargetMacroStat("Protein", "${state.previewTargets.proteinG} g")
                    TargetMacroStat("Carbs", "${state.previewTargets.carbsG} g")
                    TargetMacroStat("Fat", "${state.previewTargets.fatG} g")
                }
            }
        }

        // Estimation Disclaimer
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Text(
                text = ESTIMATION_DISCLAIMER,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }

        Button(
            onClick = onCompleteClick,
            enabled = !state.isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    modifier = Modifier.height(20.dp).width(20.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(text = "Save & Start Tracking")
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun TargetMacroStat(label: String, value: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}
