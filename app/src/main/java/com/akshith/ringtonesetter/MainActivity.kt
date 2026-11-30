package com.akshith.ringtonesetter

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.akshith.ringtonesetter.ui.screens.MainScreen
import com.akshith.ringtonesetter.ui.theme.RingtoneSetterTheme

/** Discriminated union for whatever the user shared into the app. */
sealed interface Shared {
    data class Media(val uri: Uri)   : Shared
    data class Link(val url: String) : Shared
}

class MainActivity : ComponentActivity() {

    private var sharedIntent    by mutableStateOf<Shared?>(null)
    private var currentLanguage by mutableStateOf(Language.English)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedIntent = readShared(intent)

        val prefs = getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
        val savedDark = if (prefs.contains("dark_mode")) prefs.getBoolean("dark_mode", false) else null

        setContent {
            val systemDark = isSystemInDarkTheme()
            var isDarkTheme by remember { mutableStateOf(savedDark ?: systemDark) }

            val strings = if (currentLanguage == Language.English) EnglishStrings else TeluguStrings
            CompositionLocalProvider(LocalStrings provides strings) {
                RingtoneSetterTheme(darkTheme = isDarkTheme) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color    = MaterialTheme.colorScheme.background
                    ) {
                        MainScreen(
                            shared           = sharedIntent,
                            currentLanguage  = currentLanguage,
                            onLanguageChange = { currentLanguage = it },
                            isDarkTheme      = isDarkTheme,
                            onToggleTheme    = {
                                val next = !isDarkTheme
                                isDarkTheme = next
                                prefs.edit().putBoolean("dark_mode", next).apply()
                            },
                            onFilePicked     = { sharedIntent = Shared.Media(it) },
                            onLinkEntered    = { sharedIntent = Shared.Link(it) },
                            onClearShared    = { sharedIntent = null }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        sharedIntent = readShared(intent)
    }

    private fun readShared(intent: Intent?): Shared? {
        if (intent?.action != Intent.ACTION_SEND) return null

        // Text share (URL from YouTube / Instagram / browser)
        if (intent.type?.startsWith("text/") == true) {
            return Downloader.findUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
                ?.let { Shared.Link(it) }
        }

        // File share (audio / video from gallery or file manager)
        val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        return uri?.let { Shared.Media(it) }
    }
}
