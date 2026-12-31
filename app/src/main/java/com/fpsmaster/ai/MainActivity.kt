package com.fpsmaster.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.fpsmaster.ai.ui.MainViewModel
import com.fpsmaster.ai.ui.components.GamingBackdrop
import com.fpsmaster.ai.ui.navigation.Route
import com.fpsmaster.ai.ui.screens.AiAssistantScreen
import com.fpsmaster.ai.ui.screens.CpuControlScreen
import com.fpsmaster.ai.ui.screens.DisplayRefreshScreen
import com.fpsmaster.ai.ui.screens.FloatingPanelConfigScreen
import com.fpsmaster.ai.ui.screens.GamingModeScreen
import com.fpsmaster.ai.ui.screens.GfxCenterScreen
import com.fpsmaster.ai.ui.screens.GpuInfoScreen
import com.fpsmaster.ai.ui.screens.HomeDashboardScreen
import com.fpsmaster.ai.ui.screens.MyGamesScreen
import com.fpsmaster.ai.ui.screens.NetworkMonitorScreen
import com.fpsmaster.ai.ui.screens.OnboardingPermissionScreen
import com.fpsmaster.ai.ui.screens.OptimizationProfilesScreen
import com.fpsmaster.ai.ui.screens.PerformanceCenterScreen
import com.fpsmaster.ai.ui.screens.PermissionCenterScreen
import com.fpsmaster.ai.ui.screens.SettingsScreen
import com.fpsmaster.ai.ui.screens.ShizukuControlCenterScreen
import com.fpsmaster.ai.ui.screens.SystemOpsLogScreen
import com.fpsmaster.ai.ui.screens.TemperatureMonitorScreen
import com.fpsmaster.ai.ui.screens.TouchOptimizationScreen
import com.fpsmaster.ai.ui.theme.FpsMasterTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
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
                                startDestination = startDestination,
                                enterTransition = { fadeIn() + slideInHorizontally { it / 12 } },
                                exitTransition = { fadeOut() },
                                popEnterTransition = { fadeIn() },
                                popExitTransition = { fadeOut() + slideOutHorizontally { it / 12 } }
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
                                    HomeDashboardScreen(vm = vm, onNavigate = { navController.navigate(it.path) })
                                }
                                composable(Route.GAMING_MODE.path) {
                                    GamingModeScreen(vm = vm, onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it.path) })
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
                                composable(Route.CPU_CONTROL.path) {
                                    CpuControlScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.GPU_INFO.path) {
                                    GpuInfoScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.DISPLAY_REFRESH.path) {
                                    DisplayRefreshScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.TOUCH_OPT.path) {
                                    TouchOptimizationScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.NETWORK_MONITOR.path) {
                                    NetworkMonitorScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.TEMP_MONITOR.path) {
                                    TemperatureMonitorScreen(vm = vm, onBack = { navController.popBackStack() })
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
                                composable(Route.SYSTEM_LOG.path) {
                                    SystemOpsLogScreen(vm = vm, onBack = { navController.popBackStack() })
                                }
                                composable(Route.SETTINGS.path) {
                                    SettingsScreen(
                                        vm = vm,
                                        onBack = { navController.popBackStack() },
                                        onOpenOnboarding = { navController.navigate(Route.ONBOARDING.path) },
                                        onOpenSystemLog = { navController.navigate(Route.SYSTEM_LOG.path) }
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
