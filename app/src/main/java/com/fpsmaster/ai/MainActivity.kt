package com.fpsmaster.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GamingBackdrop
import com.fpsmaster.ai.ui.navigation.Route
import com.fpsmaster.ai.ui.screens.AiAssistantScreen
import com.fpsmaster.ai.ui.screens.FloatingPanelConfigScreen
import com.fpsmaster.ai.ui.screens.GfxCenterScreen
import com.fpsmaster.ai.ui.screens.HomeDashboardScreen
import com.fpsmaster.ai.ui.screens.MyGamesScreen
import com.fpsmaster.ai.ui.screens.OnboardingPermissionScreen
import com.fpsmaster.ai.ui.screens.OptimizationProfilesScreen
import com.fpsmaster.ai.ui.screens.PerformanceCenterScreen
import com.fpsmaster.ai.ui.screens.PermissionCenterScreen
import com.fpsmaster.ai.ui.screens.SettingsScreen
import com.fpsmaster.ai.ui.screens.ShizukuControlCenterScreen
import com.fpsmaster.ai.ui.theme.FpsMasterTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            FpsMasterTheme {
                val vm: MainViewModel = viewModel()
                val settings by vm.settings.collectAsState()
                val banner by vm.statusBanner.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }
                val navController = rememberNavController()

                LaunchedEffect(banner) {
                    if (!banner.isNullOrBlank()) {
                        snackbarHostState.showSnackbar(banner!!)
                        vm.clearBanner()
                    }
                }

                val startDestination = if (settings.onboardingCompleted) Route.HOME.path else Route.ONBOARDING.path

                GamingBackdrop {
                    Scaffold(
                        containerColor = Color.Transparent,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        modifier = Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = startDestination
                            ) {
                                composable(Route.ONBOARDING.path) {
                                    OnboardingPermissionScreen(
                                        vm = vm,
                                        onFinish = {
                                            navController.navigate(Route.HOME.path) {
                                                popUpTo(Route.ONBOARDING.path) { inclusive = true }
                                            }
                                        }
                                    )
                                }
                                composable(Route.HOME.path) {
                                    HomeDashboardScreen(
                                        vm = vm,
                                        onNavigate = { route -> navController.navigate(route.path) }
                                    )
                                }
                                composable(Route.MY_GAMES.path) {
                                    MyGamesScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.PERFORMANCE.path) {
                                    PerformanceCenterScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.PROFILES.path) {
                                    OptimizationProfilesScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.GFX_CENTER.path) {
                                    GfxCenterScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.SHIZUKU.path) {
                                    ShizukuControlCenterScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.OVERLAY.path) {
                                    FloatingPanelConfigScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.AI_ASSISTANT.path) {
                                    AiAssistantScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.PERMISSIONS.path) {
                                    PermissionCenterScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.SETTINGS.path) {
                                    SettingsScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onOpenOnboarding = { navController.navigate(Route.ONBOARDING.path) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as? FpsMasterApp)?.container?.shizukuManager?.refreshStatus(autoBindIfAuthorized = true)
    }
}
