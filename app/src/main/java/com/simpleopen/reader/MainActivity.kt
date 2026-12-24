package com.simpleopen.reader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.simpleopen.reader.data.DocumentRepository
import com.simpleopen.reader.ui.home.HomeScreen
import com.simpleopen.reader.ui.home.rememberHomeStrings
import com.simpleopen.reader.ui.home.resolveCurrentLanguageOption
import com.simpleopen.reader.ui.reader.ReaderScreen
import com.simpleopen.reader.ui.theme.SimplePdfTheme
import com.simpleopen.reader.ui.tools.ToolsScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val pendingExternalUri = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            extractViewUri(intent)?.let { uri ->
                pendingExternalUri.value = uri
            }
        }

        setContent {
            SimplePdfTheme {
                val repository = remember { DocumentRepository.getInstance(applicationContext) }
                val externalUri by pendingExternalUri.collectAsState()

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SimpleReaderNavHost(
                        repository = repository,
                        externalUri = externalUri,
                        onExternalUriConsumed = { pendingExternalUri.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractViewUri(intent)?.let { uri ->
            pendingExternalUri.value = uri
        }
    }

    @Suppress("DEPRECATION")
    private fun extractViewUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                } ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }
            else -> intent.data
        }
    }
}

private fun encodeUriRouteArg(uriString: String): String {
    return Base64.encodeToString(
        uriString.toByteArray(Charsets.UTF_8),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    )
}

private fun decodeUriRouteArg(encoded: String): String {
    if (encoded.isEmpty()) return ""
    return runCatching {
        String(
            Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
            Charsets.UTF_8
        )
    }.getOrElse { Uri.decode(encoded) }
}

private enum class RootHomeTab {
    LIBRARY,
    TOOLS
}

@Composable
private fun SimpleReaderNavHost(
    repository: DocumentRepository,
    externalUri: Uri?,
    onExternalUriConsumed: () -> Unit
) {
    val navController = rememberNavController()
    val coroutineScope = rememberCoroutineScope()

    val navigateToReader: (Uri) -> Unit = remember(navController) {
        { uri ->
            val encodedUri = encodeUriRouteArg(uri.toString())
            navController.navigate("reader/$encodedUri") {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(externalUri) {
        val targetUri = externalUri ?: return@LaunchedEffect
        onExternalUriConsumed()
        runCatching { repository.openAndRecordDocument(targetUri) }
        navigateToReader(targetUri)
    }

    NavHost(
        navController = navController,
        startDestination = "home",
        modifier = Modifier.fillMaxSize()
    ) {
        composable(route = "home") {
            RootHomeShell(
                repository = repository,
                onOpenLibraryDocument = navigateToReader,
                onOpenToolsDocument = { uri ->
                    coroutineScope.launch {
                        runCatching { repository.openAndRecordDocument(uri) }
                        navigateToReader(uri)
                    }
                }
            )
        }

        composable(
            route = "reader/{encodedUri}",
            arguments = listOf(
                navArgument("encodedUri") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val encodedUri = backStackEntry.arguments?.getString("encodedUri").orEmpty()
            val decodedUri = remember(encodedUri) { decodeUriRouteArg(encodedUri) }

            ReaderScreen(
                uriString = decodedUri,
                repository = repository,
                onNavigateBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate("home") {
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
    repository: DocumentRepository,
    onOpenLibraryDocument: (Uri) -> Unit,
    onOpenToolsDocument: (Uri) -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(RootHomeTab.LIBRARY) }
    val configuration = LocalConfiguration.current
    var currentLanguageOption by remember {
        mutableStateOf(resolveCurrentLanguageOption())
    }
    LaunchedEffect(configuration) {
        currentLanguageOption = resolveCurrentLanguageOption()
    }
    val strings = rememberHomeStrings(currentLanguageOption)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            EditorialRootNavigationBar(
                selectedTab = selectedTab,
                libraryLabel = strings.navLibrary,
                toolsLabel = strings.navTools,
                onSelectTab = { selectedTab = it }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            when (selectedTab) {
                RootHomeTab.LIBRARY -> {
                    HomeScreen(
                        repository = repository,
                        onOpenDocument = onOpenLibraryDocument
                    )
                }

                RootHomeTab.TOOLS -> {
                    ToolsScreen(
                        onOpenDocument = onOpenToolsDocument
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorialRootNavigationBar(
    selectedTab: RootHomeTab,
    libraryLabel: String,
    toolsLabel: String,
    onSelectTab: (RootHomeTab) -> Unit
) {
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedTextColor = MaterialTheme.colorScheme.onSurface,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Column {
        HorizontalDivider(
            thickness = 0.8.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp,
            windowInsets = NavigationBarDefaults.windowInsets
        ) {
            NavigationBarItem(
                selected = selectedTab == RootHomeTab.LIBRARY,
                onClick = { onSelectTab(RootHomeTab.LIBRARY) },
                icon = {
                    Icon(
                        imageVector = if (selectedTab == RootHomeTab.LIBRARY) {
                            Icons.AutoMirrored.Filled.LibraryBooks
                        } else {
                            Icons.AutoMirrored.Outlined.LibraryBooks
                        },
                        contentDescription = libraryLabel,
                        modifier = Modifier.size(22.dp)
                    )
                },
                label = {
                    Text(
                        text = libraryLabel,
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 0.2.sp,
                        maxLines = 1
                    )
                },
                alwaysShowLabel = true,
                colors = itemColors
            )

            NavigationBarItem(
                selected = selectedTab == RootHomeTab.TOOLS,
                onClick = { onSelectTab(RootHomeTab.TOOLS) },
                icon = {
                    Icon(
                        imageVector = if (selectedTab == RootHomeTab.TOOLS) {
                            Icons.Filled.Build
                        } else {
                            Icons.Outlined.Build
                        },
                        contentDescription = toolsLabel,
                        modifier = Modifier.size(22.dp)
                    )
                },
                label = {
                    Text(
                        text = toolsLabel,
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 0.2.sp,
                        maxLines = 1
                    )
                },
                alwaysShowLabel = true,
                colors = itemColors
            )
        }
    }
}
