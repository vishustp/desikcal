package com.desikcal.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.desikcal.app.core.navigation.AppNavHost
import com.desikcal.app.core.navigation.AppRoutes
import com.desikcal.app.core.theme.DesiKcalTheme
import com.desikcal.app.data.remote.AuthDataSource
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var authDataSource: AuthDataSource

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val startDestination = if (authDataSource.currentUid != null) {
            AppRoutes.HOME
        } else {
            AppRoutes.ONBOARDING
        }
        setContent {
            DesiKcalTheme {
                AppNavHost(startDestination = startDestination)
            }
        }
    }
}
