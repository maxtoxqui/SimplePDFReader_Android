package com.simpleopen.reader

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simpleopen.reader.data.SettingsRepository
import com.simpleopen.reader.simpleopen.theme.SimpleOpenTheme
import com.simpleopen.reader.simpleopen.theme.isEffectivelyDark
import com.simpleopen.reader.ui.navigation.SimpleReaderNavHost
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    private val pendingExternalUri = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            extractViewUri(intent)?.let { uri ->
                pendingExternalUri.value = uri
            }
        }

        // Start from the persisted value so the very first frame already uses the chosen theme.
        val initialSettings = settingsRepository.snapshotBlocking()

        setContent {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle(
                initialValue = initialSettings
            )
            val themeMode = settings.themeMode
            val isDark = isEffectivelyDark(themeMode)

            // System bar icons must follow the *effective* theme, not just the system one.
            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT
                    ) { isDark },
                    navigationBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT
                    ) { isDark }
                )
                onDispose { }
            }

            SimpleOpenTheme(
                themeMode = themeMode,
                dynamicColor = settings.dynamicColor
            ) {
                val externalUri by pendingExternalUri.collectAsState()

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SimpleReaderNavHost(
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
