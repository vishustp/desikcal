package com.desikcal.app.core.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.desikcal.app.domain.model.MealSlot
import com.desikcal.app.ui.history.HistoryScreen
import com.desikcal.app.ui.home.HomeScreen
import com.desikcal.app.ui.onboarding.OnboardingScreen
import com.desikcal.app.ui.settings.SettingsScreen

object AppRoutes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val SCAN = "scan/{mealSlot}"
    const val REVIEW = "review/{mealId}/{mealSlot}"
    const val SEARCH = "search/{mealSlot}"

    fun scan(mealSlot: MealSlot): String = "scan/${mealSlot.wireName}"

    fun review(mealId: String, mealSlot: MealSlot): String = "review/$mealId/${mealSlot.wireName}"

    fun search(mealSlot: MealSlot): String = "search/${mealSlot.wireName}"
}

private data class BottomNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomNavItems = listOf(
    BottomNavItem(route = AppRoutes.HOME, label = "Home", icon = Icons.Default.Home),
    BottomNavItem(route = AppRoutes.HISTORY, label = "History", icon = Icons.Default.BarChart),
    BottomNavItem(route = AppRoutes.SETTINGS, label = "Settings", icon = Icons.Default.Settings)
)

@Composable
fun AppNavHost(
    startDestination: String = AppRoutes.ONBOARDING,
    navController: NavHostController = rememberNavController(),
    onGoogleSignInClick: () -> Unit = {}
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in bottomNavItems.map { it.route }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomNavItems.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(imageVector = item.icon, contentDescription = item.label) },
                            label = { Text(text = item.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            composable(AppRoutes.ONBOARDING) {
                OnboardingScreen(
                    onOnboardingComplete = {
                        navController.navigate(AppRoutes.HOME) {
                            popUpTo(AppRoutes.ONBOARDING) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onGoogleSignInClick = onGoogleSignInClick
                )
            }

            composable(AppRoutes.HOME) {
                HomeScreen(
                    onScanClick = { mealSlot ->
                        navController.navigate(AppRoutes.scan(mealSlot))
                    },
                    onSearchClick = { mealSlot ->
                        navController.navigate(AppRoutes.search(mealSlot))
                    },
                    onMealClick = { mealId, mealSlot ->
                        navController.navigate(AppRoutes.review(mealId, mealSlot))
                    }
                )
            }

            composable(AppRoutes.HISTORY) {
                HistoryScreen()
            }

            composable(AppRoutes.SETTINGS) {
                SettingsScreen(
                    onSignedOut = {
                        navController.navigate(AppRoutes.ONBOARDING) {
                            popUpTo(navController.graph.id) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(
                route = AppRoutes.SCAN,
                arguments = listOf(navArgument("mealSlot") { type = NavType.StringType })
            ) { entry ->
                val mealSlot = MealSlot.fromWireName(
                    entry.arguments?.getString("mealSlot") ?: MealSlot.SNACK.wireName
                )
                PlaceholderScreen(
                    title = "Scan ${mealSlot.label}",
                    subtitle = "Camera AI meal scanner will be connected in Task 8.",
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable(
                route = AppRoutes.REVIEW,
                arguments = listOf(
                    navArgument("mealId") { type = NavType.StringType },
                    navArgument("mealSlot") { type = NavType.StringType }
                )
            ) { entry ->
                val mealId = entry.arguments?.getString("mealId").orEmpty()
                val mealSlot = MealSlot.fromWireName(
                    entry.arguments?.getString("mealSlot") ?: MealSlot.SNACK.wireName
                )
                PlaceholderScreen(
                    title = "Review ${mealSlot.label}",
                    subtitle = "Meal ID: $mealId. Portion editor will be connected in Task 8.",
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable(
                route = AppRoutes.SEARCH,
                arguments = listOf(navArgument("mealSlot") { type = NavType.StringType })
            ) { entry ->
                val mealSlot = MealSlot.fromWireName(
                    entry.arguments?.getString("mealSlot") ?: MealSlot.SNACK.wireName
                )
                PlaceholderScreen(
                    title = "Search ${mealSlot.label}",
                    subtitle = "Indian food search will be connected in Task 8.",
                    onBackClick = { navController.popBackStack() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaceholderScreen(
    title: String,
    subtitle: String,
    onBackClick: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(text = title) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
