package com.example

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ads.AdManager
import com.example.ads.AnchoredAdaptiveBannerAd
import com.example.data.local.PreferencesManager
import com.example.data.local.ThemePreference
import com.example.ui.screens.DirectWebAppScreen
import com.example.ui.screens.SettingsAndAdsSheet
import com.example.ui.theme.CscSevaTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as CscSevaApp

        setContent {
            val themePreference by app.preferencesManager.themePreference.collectAsStateWithLifecycle(
                initialValue = ThemePreference.SYSTEM
            )
            val darkTheme = when (themePreference) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }

            CscSevaTheme(darkTheme = darkTheme) {
                CscSevaDirectApp(
                    adManager = app.adManager,
                    preferencesManager = app.preferencesManager,
                    themePreference = themePreference
                )
            }
        }
    }
}

@Composable
private fun CscSevaDirectApp(
    adManager: AdManager,
    preferencesManager: PreferencesManager,
    themePreference: ThemePreference
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val adTelemetry by adManager.telemetry.collectAsStateWithLifecycle()

    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }

    fun shareLink(title: String, url: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, "$title\n$url")
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, "Share via"))
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            AnchoredAdaptiveBannerAd(
                adManager = adManager,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            DirectWebAppScreen(
                onShareUrl = ::shareLink,
                onPageNavigated = {
                    adManager.maybeShowInterstitial(activity)
                },
                onOpenAdSettings = { showSettingsSheet = true }
            )
        }
    }

    if (showSettingsSheet) {
        SettingsAndAdsSheet(
            adTelemetry = adTelemetry,
            themePreference = themePreference,
            onThemeChange = { pref ->
                coroutineScope.launch {
                    preferencesManager.setThemePreference(pref)
                }
            },
            onTestInterstitial = {
                adManager.showInterstitialNowForTest(activity) {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Interstitial is still loading. Try again in a moment.")
                    }
                }
            },
            onDismiss = { showSettingsSheet = false }
        )
    }
}
