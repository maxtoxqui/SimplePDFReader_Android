package com.simpleopen.reader.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.simpleopen.reader.R
import com.simpleopen.reader.ui.home.HomeScreen
import com.simpleopen.reader.ui.reader.ReaderScreen
import com.simpleopen.reader.ui.settings.SettingsScreen
import com.simpleopen.reader.ui.tools.ToolsScreen
import kotlinx.coroutines.launch

private enum class RootTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    LIBRARY(
        R.string.nav_library,
        Icons.AutoMirrored.Filled.LibraryBooks,
        Icons.AutoMirrored.Outlined.LibraryBooks
    ),
    TOOLS(R.string.nav_tools, Icons.Filled.Build, Icons.Outlined.Build),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
}

@Composable
fun SimpleReaderNavHost(
    externalUri: Uri?,
    onExternalUriConsumed: () -> Unit,
    viewModel: NavHostViewModel = hiltViewModel()
) {
    val navController = rememberNavController()
    val coroutineScope = rememberCoroutineScope()

    val navigateToReader: (Uri) -> Unit = remember(navController) {
        { uri ->
            navController.navigate(Routes.reader(uri.toString())) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(externalUri) {
        val targetUri = externalUri ?: return@LaunchedEffect
        onExternalUriConsumed()
        runCatching { viewModel.recordOpened(targetUri) }
        navigateToReader(targetUri)
    }

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        modifier = Modifier.fillMaxSize()
    ) {
        composable(route = Routes.HOME) {
            RootHomeShell(
                onOpenLibraryDocument = navigateToReader,
                onOpenToolsDocument = { uri ->
                    coroutineScope.launch {
                        runCatching { viewModel.recordOpened(uri) }
                        navigateToReader(uri)
                    }
                }
            )
        }

        composable(
            route = Routes.READER,
            arguments = listOf(
                navArgument(Routes.READER_URI_ARG) { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val encodedUri = backStackEntry.arguments?.getString(Routes.READER_URI_ARG).orEmpty()
            val decodedUri = remember(encodedUri) { decodeUriRouteArg(encodedUri) }

            ReaderScreen(
                uriString = decodedUri,
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Routes.HOME) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun RootHomeShell(
    onOpenLibraryDocument: (Uri) -> Unit,
    onOpenToolsDocument: (Uri) -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(RootTab.LIBRARY) }

    // Insets are consumed once here; child screens only add what is left (e.g. the status bar).
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar {
                RootTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    val label = stringResource(tab.labelRes)
                    NavigationBarItem(
                        selected = selected,
                        onClick = { selectedTab = tab },
                        icon = {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = label
                            )
                        },
                        label = { Text(text = label, maxLines = 1) },
                        alwaysShowLabel = true
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            when (selectedTab) {
                RootTab.LIBRARY -> HomeScreen(onOpenDocument = onOpenLibraryDocument)
                RootTab.TOOLS -> ToolsScreen(onOpenDocument = onOpenToolsDocument)
                RootTab.SETTINGS -> SettingsScreen()
            }
        }
    }
}
