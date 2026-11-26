package com.example.ads

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdTelemetry(
    val isSdkInitialized: Boolean = false,
    val isTestMode: Boolean = true,
    val appId: String = "",
    val bannerUnitId: String = "",
    val interstitialUnitId: String = "",
    val bannerStatus: String = "Initializing…",
    val interstitialStatus: String = "Preparing…",
    val interstitialsShown: Int = 0
)

class AdManager(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val appId = appContext.getString(R.string.admob_app_id)
    private val bannerUnitId = appContext.getString(R.string.admob_banner_unit_id)
    private val interstitialUnitId = appContext.getString(R.string.admob_interstitial_unit_id)

    private val _telemetry = MutableStateFlow(
        AdTelemetry(
            isTestMode = appId.startsWith(TEST_PREFIX) ||
                bannerUnitId.startsWith(TEST_PREFIX) ||
                interstitialUnitId.startsWith(TEST_PREFIX),
            appId = appId,
            bannerUnitId = bannerUnitId,
            interstitialUnitId = interstitialUnitId
        )
    )
    val telemetry: StateFlow<AdTelemetry> = _telemetry.asStateFlow()

    private var interstitialAd: InterstitialAd? = null
    private var isInterstitialLoading = false
    private var interactionCount = 0
    private var lastInterstitialShownElapsedMs = 0L

    fun initialize() {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                MobileAds.initialize(appContext) {
                    scope.launch {
                        _telemetry.update {
                            it.copy(
                                isSdkInitialized = true,
                                interstitialStatus = "Loading interstitial…"
                            )
                        }
                        preloadInterstitial()
                    }
                }
            }.onFailure {
                scope.launch {
                    _telemetry.update {
                        it.copy(
                            isSdkInitialized = false,
                            bannerStatus = "SDK unavailable",
                            interstitialStatus = "SDK unavailable"
                        )
                    }
                }
            }
        }
    }

    fun preloadInterstitial() {
        if (isInterstitialLoading || interstitialAd != null) return
        isInterstitialLoading = true
        _telemetry.update { it.copy(interstitialStatus = "Loading…") }

        val adRequest = AdRequest.Builder().build()
        runCatching {
            InterstitialAd.load(
                appContext,
                interstitialUnitId,
                adRequest,
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        isInterstitialLoading = false
                        interstitialAd = ad
                        _telemetry.update { it.copy(interstitialStatus = "Ready (Preloaded)") }
                    }

                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        isInterstitialLoading = false
                        interstitialAd = null
                        _telemetry.update {
                            it.copy(interstitialStatus = "Waiting (${loadAdError.code})")
                        }
                    }
                }
            )
        }.onFailure {
            isInterstitialLoading = false
        }
    }

    fun onBannerStatusChanged(status: String) {
        _telemetry.update { it.copy(bannerStatus = status) }
    }

    fun maybeShowInterstitial(activity: Activity?, onFinished: () -> Unit = {}) {
        interactionCount += 1
        val now = SystemClock.elapsedRealtime()
        val cooldownPassed = lastInterstitialShownElapsedMs == 0L ||
            (now - lastInterstitialShownElapsedMs) >= INTERSTITIAL_COOLDOWN_MS

        val ad = interstitialAd
        val shouldShow = activity != null &&
            !activity.isFinishing &&
            ad != null &&
            interactionCount >= 3 &&
            (interactionCount % 3 == 0) &&
            cooldownPassed

        if (!shouldShow) {
            if (ad == null && !isInterstitialLoading && _telemetry.value.isSdkInitialized) {
                preloadInterstitial()
            }
            onFinished()
            return
        }

        ad!!.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                interstitialAd = null
                lastInterstitialShownElapsedMs = SystemClock.elapsedRealtime()
                _telemetry.update {
                    it.copy(
                        interstitialsShown = it.interstitialsShown + 1,
                        interstitialStatus = "Reloading…"
                    )
                }
                preloadInterstitial()
                onFinished()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                interstitialAd = null
                preloadInterstitial()
                onFinished()
            }
        }
        ad.show(activity!!)
    }

    fun showInterstitialNowForTest(activity: Activity?, onUnavailable: () -> Unit) {
        val ad = interstitialAd
        if (activity == null || activity.isFinishing || ad == null) {
            preloadInterstitial()
            onUnavailable()
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                interstitialAd = null
                lastInterstitialShownElapsedMs = SystemClock.elapsedRealtime()
                _telemetry.update {
                    it.copy(
                        interstitialsShown = it.interstitialsShown + 1,
                        interstitialStatus = "Reloading…"
                    )
                }
                preloadInterstitial()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                interstitialAd = null
                preloadInterstitial()
            }
        }
        ad.show(activity)
    }

    companion object {
        private const val TEST_PREFIX = "ca-app-pub-3940256099942544"
        private const val INTERSTITIAL_COOLDOWN_MS = 75_000L
    }
}

@Composable
fun AnchoredAdaptiveBannerAd(
    adManager: AdManager,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val telemetry by adManager.telemetry.collectAsState()
    val bannerUnitId = remember { context.getString(R.string.admob_banner_unit_id) }

    var isAdVisible by remember { mutableStateOf(true) }
    var hasLoadedOnce by remember { mutableStateOf(false) }
    var retryAttempt by remember { mutableIntStateOf(0) }

    AnimatedVisibility(visible = isAdVisible, modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .testTag("admob_banner_container"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            if (!hasLoadedOnce) {
                Text(
                    text = stringResource(R.string.ad_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                val adWidthDp = maxWidth.value.toInt().coerceAtLeast(320)
                val adView = remember(adWidthDp) {
                    AdView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                        adUnitId = bannerUnitId
                        setAdSize(
                            AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(
                                context,
                                adWidthDp
                            )
                        )
                        adListener = object : AdListener() {
                            override fun onAdLoaded() {
                                hasLoadedOnce = true
                                isAdVisible = true
                                adManager.onBannerStatusChanged("Active (Loaded)")
                            }

                            override fun onAdFailedToLoad(error: LoadAdError) {
                                adManager.onBannerStatusChanged("No fill (${error.code})")
                                if (!hasLoadedOnce) {
                                    isAdVisible = false
                                }
                                if (retryAttempt < 2) {
                                    retryAttempt += 1
                                }
                            }
                        }
                    }
                }

                LaunchedEffect(adView, telemetry.isSdkInitialized, retryAttempt) {
                    if (telemetry.isSdkInitialized) {
                        if (retryAttempt > 0 && !hasLoadedOnce) {
                            delay(15_000L)
                            isAdVisible = true
                        }
                        if (!hasLoadedOnce || retryAttempt == 0) {
                            adView.loadAd(AdRequest.Builder().build())
                        }
                    }
                }

                DisposableEffect(lifecycleOwner, adView) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> adView.resume()
                            Lifecycle.Event.ON_PAUSE -> adView.pause()
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        adView.destroy()
                    }
                }

                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AndroidView(
                        factory = { adView },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
