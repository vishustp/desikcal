package com.desikcal.app.ui.settings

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.desikcal.app.BuildConfig
import com.desikcal.app.domain.model.DietaryPref
import com.desikcal.app.ui.onboarding.ESTIMATION_DISCLAIMER

@Composable
fun SettingsScreen(
    onSignedOut: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.signedOut) {
        if (state.signedOut) {
            onSignedOut()
        }
    }

    SettingsContent(
        state = state,
        onDietaryPrefSelected = viewModel::updateDietaryPref,
        onCheckForUpdates = viewModel::checkForUpdates,
        onDismissUpdateDialog = viewModel::dismissUpdateDialog,
        onSignOutClick = viewModel::signOut,
        onRequestDeleteAccount = viewModel::requestDeleteAccount,
        onDismissDeleteDialog = viewModel::dismissDeleteDialog,
        onConfirmDeleteAccount = viewModel::confirmDeleteAccount
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SettingsContent(
    state: SettingsUiState,
    onDietaryPrefSelected: (DietaryPref) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDismissUpdateDialog: () -> Unit,
    onSignOutClick: () -> Unit,
    onRequestDeleteAccount: () -> Unit,
    onDismissDeleteDialog: () -> Unit,
    onConfirmDeleteAccount: () -> Unit
) {
    val uriHandler = LocalUriHandler.current

    val pendingUpdate = state.availableUpdate
    if (pendingUpdate != null) {
        AlertDialog(
            onDismissRequest = onDismissUpdateDialog,
            title = { Text(text = "Update Available (v${pendingUpdate.latestVersion})") },
            text = { Text(text = pendingUpdate.releaseNotes) },
            confirmButton = {
                Button(
                    onClick = {
                        onDismissUpdateDialog()
                        uriHandler.openUri(pendingUpdate.downloadUrl)
                    }
                ) {
                    Text(text = "Download APK")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissUpdateDialog) {
                    Text(text = "Later")
                }
            }
        )
    }
    if (state.showDeleteDialog) {
        AlertDialog(
            onDismissRequest = onDismissDeleteDialog,
            title = { Text(text = "Delete Account & Data?") },
            text = {
                Text(
                    text = "This permanently deletes your account, meal history, and saved profile data from our servers and this device. This action cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmDeleteAccount,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(text = "Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDeleteDialog) {
                    Text(text = "Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = "Settings") }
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

            // Profile & Daily Targets Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Profile & Daily Targets",
                        style = MaterialTheme.typography.titleMedium
                    )

                    val profile = state.profile
                    if (profile == null) {
                        Text(
                            text = if (state.isLoading) "Loading profile..." else "No profile saved yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${profile.age} yrs · ${profile.heightCm.toInt()} cm · ${profile.weightKg} kg · ${profile.activityLevel.label}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Goal: ${profile.goalType.label}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TargetSummaryStat("Calories", "${profile.dailyTargets.calories} kcal")
                            TargetSummaryStat("Protein", "${profile.dailyTargets.proteinG} g")
                            TargetSummaryStat("Carbs", "${profile.dailyTargets.carbsG} g")
                            TargetSummaryStat("Fat", "${profile.dailyTargets.fatG} g")
                        }
                    }
                }
            }

            // Dietary Preference Selector
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Indian Dietary Preference",
                        style = MaterialTheme.typography.titleMedium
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
                                selected = state.profile?.dietaryPref == pref,
                                onClick = { onDietaryPrefSelected(pref) },
                                enabled = state.profile != null && !state.isSaving,
                                label = { Text(text = chipLabel) }
                            )
                        }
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
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Nutrition Disclaimer",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = ESTIMATION_DISCLAIMER,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // App Updates (direct from GitHub Releases)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "App Updates",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Installed version: v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onCheckForUpdates,
                        enabled = !state.isCheckingUpdate && !state.isDeleting,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (state.isCheckingUpdate) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.height(18.dp).width(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(text = "Check for Updates")
                    }
                }
            }

            // Sign Out
            OutlinedButton(
                onClick = onSignOutClick,
                enabled = !state.isDeleting,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = "Sign Out")
            }

            // Delete Account & Data
            Button(
                onClick = onRequestDeleteAccount,
                enabled = !state.isDeleting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.isDeleting) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.height(18.dp).width(18.dp),
                        color = MaterialTheme.colorScheme.onError
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(text = "Delete Account & Data")
            }
        }
    }
}

@Composable
private fun TargetSummaryStat(label: String, value: String) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
