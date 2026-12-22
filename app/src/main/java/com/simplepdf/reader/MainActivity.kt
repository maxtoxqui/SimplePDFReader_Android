package com.simplepdf.reader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.simplepdf.reader.data.DocumentRepository
import com.simplepdf.reader.ui.home.HomeScreen
import com.simplepdf.reader.ui.reader.ReaderScreen
import com.simplepdf.reader.ui.theme.SimplePdfTheme
import kotlinx.coroutines.flow.MutableStateFlow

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
                    SimplePdfNavHost(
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

    private fun extractViewUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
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

@Composable
private fun SimplePdfNavHost(
    repository: DocumentRepository,
    externalUri: Uri?,
    onExternalUriConsumed: () -> Unit
) {
    val navController = rememberNavController()

    LaunchedEffect(externalUri) {
        val targetUri = externalUri ?: return@LaunchedEffect
        onExternalUriConsumed()
        runCatching { repository.openAndRecordDocument(targetUri) }
        val encodedUri = encodeUriRouteArg(targetUri.toString())
        navController.navigate("reader/$encodedUri") {
            launchSingleTop = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = "home",
        modifier = Modifier.fillMaxSize()
    ) {
        composable(route = "home") {
            HomeScreen(
                repository = repository,
                onOpenDocument = { uri ->
                    val encodedUri = encodeUriRouteArg(uri.toString())
                    navController.navigate("reader/$encodedUri") {
                        launchSingleTop = true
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
