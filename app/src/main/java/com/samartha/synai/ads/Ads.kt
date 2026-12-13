package com.samartha.synai.ads

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.*
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.samartha.synai.BuildConfig
import java.util.concurrent.atomic.AtomicBoolean

/** Handles the GDPR/UMP consent form (required in EEA/UK) before any ad is requested. */
class ConsentGate(private val activity: Activity) {
    private val info: ConsentInformation = UserMessagingPlatform.getConsentInformation(activity)

    fun gather(onReady: () -> Unit) {
        val params = ConsentRequestParameters.Builder().build()
        info.requestConsentInfoUpdate(activity, params, {
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                if (info.canRequestAds()) onReady()
            }
        }, {
            if (info.canRequestAds()) onReady()
        })
        if (info.canRequestAds()) onReady() // consent from a previous session
    }

    val privacyOptionsRequired: Boolean
        get() = info.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun showPrivacyOptions() { UserMessagingPlatform.showPrivacyOptionsForm(activity) { } }
}

object Ads {
    /** Compose-observable: banners only render after the SDK is initialised with user consent. */
    var ready by mutableStateOf(false)
        private set

    private val started = AtomicBoolean(false)
    private var interstitial: InterstitialAd? = null
    private var lastShown = 0L
    private var replies = 0

    // Frequency caps keep ads tolerable: one interstitial every 4 AI replies, at least 3 minutes apart.
    private const val EVERY_N_REPLIES = 4
    private const val MIN_GAP_MS = 3 * 60 * 1000L

    fun init(activity: Activity) {
        if (!started.compareAndSet(false, true)) return
        MobileAds.initialize(activity) {
            ready = true
            preload(activity)
        }
    }

    private fun preload(ctx: Context) {
        if (interstitial != null) return
        InterstitialAd.load(ctx, BuildConfig.INTERSTITIAL_ID, AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad }
                override fun onAdFailedToLoad(e: LoadAdError) { interstitial = null }
            })
    }

    /** Call after an AI reply has fully finished (a natural pause – never mid-typing). */
    fun onReplyFinished(activity: Activity) {
        if (!ready) return
        replies++
        val now = System.currentTimeMillis()
        if (replies % EVERY_N_REPLIES != 0 || now - lastShown < MIN_GAP_MS) return
        val ad = interstitial ?: run { preload(activity); return }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() { interstitial = null; preload(activity) }
            override fun onAdFailedToShowFullScreenContent(e: AdError) { interstitial = null; preload(activity) }
        }
        lastShown = now
        ad.show(activity)
    }
}

@Composable
fun BannerAd(modifier: Modifier = Modifier) {
    if (!Ads.ready) return
    val ctx = LocalContext.current
    val widthDp = LocalConfiguration.current.screenWidthDp
    val adView = remember {
        AdView(ctx).apply {
            setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(ctx, widthDp))
            adUnitId = BuildConfig.BANNER_ID
            loadAd(AdRequest.Builder().build())
        }
    }
    DisposableEffect(adView) { onDispose { adView.destroy() } }
    AndroidView(modifier = modifier.fillMaxWidth(), factory = { adView })
}
