package com.wordtek.telegrab

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.wordtek.telegrab.data.ThemeMode
import com.wordtek.telegrab.ui.Destination
import com.wordtek.telegrab.ui.Routes
import com.wordtek.telegrab.ui.browser.BrowserScreen
import com.wordtek.telegrab.ui.browser.BrowserViewModel
import com.wordtek.telegrab.ui.common.AppViewModelFactory
import com.wordtek.telegrab.ui.dedupe.DedupeScreen
import com.wordtek.telegrab.ui.dedupe.DedupeViewModel
import com.wordtek.telegrab.ui.explorer.ExplorerScreen
import com.wordtek.telegrab.ui.explorer.ExplorerViewModel
import com.wordtek.telegrab.ui.queue.QueueScreen
import com.wordtek.telegrab.ui.settings.SettingsScreen
import com.wordtek.telegrab.ui.settings.SettingsViewModel
import com.wordtek.telegrab.ui.telegram.TelegramScreen
import com.wordtek.telegrab.ui.telegram.TelegramViewModel
import com.wordtek.telegrab.ui.theme.TeleGrabTheme
import com.wordtek.telegrab.ui.viewer.ViewerScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as TeleGrabApp).container
        val factory = AppViewModelFactory(container)

        setContent {
            val settings by container.settings.settings
                .collectAsStateWithLifecycle(initialValue = com.wordtek.telegrab.data.AppSettings())

            TeleGrabTheme(
                darkTheme = when (settings.themeMode) {
                    ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                },
                dynamicColor = settings.dynamicColor,
            ) {
                RequestNotificationPermission()
                AppRoot(factory = factory)
            }
        }
    }

    /** Android 13+ needs an explicit grant before the download notification shows. */
    @Composable
    private fun RequestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val launcher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { /* The queue runs either way; the notification is a convenience. */ }
        LaunchedEffect(Unit) { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }

    /** Send the user to the system page that grants all-files access. */
    fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        runCatching {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName"),
                )
            )
        }.onFailure {
            startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }
}

@Composable
private fun AppRoot(factory: AppViewModelFactory) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    Scaffold(
        bottomBar = {
            // Hide the bar on full-screen routes so the viewer and browser get
            // the whole window.
            val route = currentDestination?.route
            val showBar = Destination.entries.any { dest ->
                currentDestination?.hierarchy?.any { it.route == dest.route } == true
            } && route?.startsWith("viewer/") != true

            if (showBar) {
                NavigationBar {
                    Destination.entries.forEach { destination ->
                        val selected = currentDestination?.hierarchy
                            ?.any { it.route == destination.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(destination.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(destination.icon, contentDescription = destination.label) },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Destination.TELEGRAM.route,
            modifier = Modifier.padding(padding),
        ) {
            composable(Destination.TELEGRAM.route) {
                val vm: TelegramViewModel = viewModel(factory = factory)
                TelegramScreen(
                    viewModel = vm,
                    onOpenQueue = { navController.navigate(Routes.QUEUE) },
                )
            }

            composable(Destination.FILES.route) {
                val vm: ExplorerViewModel = viewModel(factory = factory)
                ExplorerScreen(
                    viewModel = vm,
                    onOpenFile = { path -> navController.navigate(Routes.viewer(path)) },
                )
            }

            composable(Destination.DEDUPE.route) {
                val vm: DedupeViewModel = viewModel(factory = factory)
                DedupeScreen(
                    viewModel = vm,
                    onOpenFile = { path -> navController.navigate(Routes.viewer(path)) },
                )
            }

            composable(Destination.BROWSER.route) {
                val vm: BrowserViewModel = viewModel(factory = factory)
                BrowserScreen(viewModel = vm)
            }

            composable(Destination.SETTINGS.route) {
                val vm: SettingsViewModel = viewModel(factory = factory)
                SettingsScreen(viewModel = vm, factory = factory)
            }

            composable(Routes.QUEUE) {
                QueueScreen(onBack = { navController.popBackStack() })
            }

            composable(
                route = Routes.VIEWER,
                arguments = listOf(navArgument("path") { type = NavType.StringType }),
            ) { entry ->
                val path = entry.arguments?.getString("path").orEmpty()
                ViewerScreen(
                    path = Uri.decode(path),
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
