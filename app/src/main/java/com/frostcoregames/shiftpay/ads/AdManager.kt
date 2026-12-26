package com.frostcoregames.shiftpay.ads

import android.app.Activity
import android.content.Context
import android.util.DisplayMetrics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.frostcoregames.shiftpay.R
import com.frostcoregames.shiftpay.ui.theme.LocalShiftColors
import com.google.android.gms.ads.*
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAd
import com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object AdManager {
    private const val PREFS = "shiftpay_ad_prefs"
    private const val KEY_HAS_LAUNCHED = "has_launched_before"

    private val _adsInitialized = MutableStateFlow(false)
    val adsInitialized: StateFlow<Boolean> = _adsInitialized

    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var rewardedInterstitialAd: RewardedInterstitialAd? = null
    private var appOpenAd: AppOpenAd? = null

    private var isLoadingInterstitial = false
    private var isLoadingRewarded = false
    private var isLoadingRewardedInterstitial = false
    private var isLoadingAppOpen = false

    private var isFirstLaunchSession: Boolean = true
    private var lastInterstitialShownMs: Long = 0L
    private var lastRewardedInterstitialShownMs: Long = 0L
    private var lastAppOpenShownMs: Long = 0L
    private var isShowingFullScreenAd: Boolean = false

    fun initialize(context: Context) {
        if (_adsInitialized.value) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        isFirstLaunchSession = !prefs.getBoolean(KEY_HAS_LAUNCHED, false)
        prefs.edit().putBoolean(KEY_HAS_LAUNCHED, true).apply()

        AdConfig.assertConfigValid()
        MobileAds.initialize(context) {
            _adsInitialized.value = true
            val appCtx = context.applicationContext
            preloadInterstitial(appCtx)
            preloadRewarded(appCtx)
            preloadRewardedInterstitial(appCtx)
            preloadAppOpen(appCtx)
        }
    }

    fun preloadInterstitial(context: Context) {
        if (!_adsInitialized.value || isLoadingInterstitial || interstitialAd != null) return
        isLoadingInterstitial = true
        InterstitialAd.load(
            context,
            AdConfig.interstitialId,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    isLoadingInterstitial = false
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                    isLoadingInterstitial = false
                }
            }
        )
    }

    fun maybeShowInterstitial(activity: Activity, savedShiftCount: Int) {
        if (!_adsInitialized.value || isShowingFullScreenAd || isFirstLaunchSession) return
        if (savedShiftCount < 1) return
        val now = System.currentTimeMillis()
        if (now - lastInterstitialShownMs < AdConfig.INTERSTITIAL_COOLDOWN_MS) return

        val ad = interstitialAd
        if (ad == null) {
            preloadInterstitial(activity.applicationContext)
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                isShowingFullScreenAd = true
                lastInterstitialShownMs = System.currentTimeMillis()
            }
            override fun onAdDismissedFullScreenContent() {
                isShowingFullScreenAd = false
                interstitialAd = null
                preloadInterstitial(activity.applicationContext)
            }
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                isShowingFullScreenAd = false
                interstitialAd = null
                preloadInterstitial(activity.applicationContext)
            }
        }
        ad.show(activity)
    }

    fun preloadRewarded(context: Context) {
        if (!_adsInitialized.value || isLoadingRewarded || rewardedAd != null) return
        isLoadingRewarded = true
        RewardedAd.load(
            context,
            AdConfig.rewardedId,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    isLoadingRewarded = false
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedAd = null
                    isLoadingRewarded = false
                }
            }
        )
    }

    fun showRewardedAd(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onUnavailable: () -> Unit
    ) {
        if (!_adsInitialized.value || isShowingFullScreenAd) {
            onUnavailable()
            return
        }
        val ad = rewardedAd
        if (ad == null) {
            preloadRewarded(activity.applicationContext)
            onUnavailable()
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                isShowingFullScreenAd = true
            }
            override fun onAdDismissedFullScreenContent() {
                isShowingFullScreenAd = false
                rewardedAd = null
                preloadRewarded(activity.applicationContext)
            }
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                isShowingFullScreenAd = false
                rewardedAd = null
                preloadRewarded(activity.applicationContext)
            }
        }
        ad.show(activity) {
            onRewardEarned()
        }
    }

    fun preloadRewardedInterstitial(context: Context) {
        if (!_adsInitialized.value || isLoadingRewardedInterstitial || rewardedInterstitialAd != null) return
        isLoadingRewardedInterstitial = true
        RewardedInterstitialAd.load(
            context,
            AdConfig.rewardedInterstitialId,
            AdRequest.Builder().build(),
            object : RewardedInterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedInterstitialAd) {
                    rewardedInterstitialAd = ad
                    isLoadingRewardedInterstitial = false
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedInterstitialAd = null
                    isLoadingRewardedInterstitial = false
                }
            }
        )
    }

    fun shouldOfferRewardedInterstitial(): Boolean {
        if (!_adsInitialized.value || isShowingFullScreenAd || rewardedInterstitialAd == null) return false
        return (System.currentTimeMillis() - lastRewardedInterstitialShownMs) >= AdConfig.REWARDED_INTERSTITIAL_COOLDOWN_MS
    }

    fun showRewardedInterstitial(
        activity: Activity,
        onComplete: () -> Unit
    ) {
        val ad = rewardedInterstitialAd
        if (!_adsInitialized.value || isShowingFullScreenAd || ad == null) {
            preloadRewardedInterstitial(activity.applicationContext)
            onComplete()
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                isShowingFullScreenAd = true
                lastRewardedInterstitialShownMs = System.currentTimeMillis()
            }
            override fun onAdDismissedFullScreenContent() {
                isShowingFullScreenAd = false
                rewardedInterstitialAd = null
                preloadRewardedInterstitial(activity.applicationContext)
                onComplete()
            }
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                isShowingFullScreenAd = false
                rewardedInterstitialAd = null
                preloadRewardedInterstitial(activity.applicationContext)
                onComplete()
            }
        }
        ad.show(activity) { _ ->
            // Reward granted; onComplete fires on dismiss
        }
    }

    fun preloadAppOpen(context: Context) {
        if (!_adsInitialized.value || isLoadingAppOpen || appOpenAd != null) return
        isLoadingAppOpen = true
        AppOpenAd.load(
            context,
            AdConfig.appOpenId,
            AdRequest.Builder().build(),
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    appOpenAd = ad
                    isLoadingAppOpen = false
                }
                override fun onAdFailedToLoad(error: LoadAdError) {
                    appOpenAd = null
                    isLoadingAppOpen = false
                }
            }
        )
    }

    fun maybeShowAppOpen(activity: Activity, onboardingCompleted: Boolean) {
        if (!_adsInitialized.value || !onboardingCompleted || isShowingFullScreenAd) return
        val now = System.currentTimeMillis()
        if (lastAppOpenShownMs == 0L) {
            lastAppOpenShownMs = now - AdConfig.APP_OPEN_COOLDOWN_MS + (2 * 60 * 1000L)
            return
        }
        if (now - lastAppOpenShownMs < AdConfig.APP_OPEN_COOLDOWN_MS) return

        val ad = appOpenAd
        if (ad == null) {
            preloadAppOpen(activity.applicationContext)
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                isShowingFullScreenAd = true
                lastAppOpenShownMs = System.currentTimeMillis()
            }
            override fun onAdDismissedFullScreenContent() {
                isShowingFullScreenAd = false
                appOpenAd = null
                preloadAppOpen(activity.applicationContext)
            }
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                isShowingFullScreenAd = false
                appOpenAd = null
                preloadAppOpen(activity.applicationContext)
            }
        }
        ad.show(activity)
    }
}

/** Policy-required intro/skip dialog shown before a Rewarded Interstitial ad. */
@Composable
fun RewardedInterstitialIntroDialog(
    onWatch: () -> Unit,
    onSkip: () -> Unit
) {
    val colors = LocalShiftColors.current
    AlertDialog(
        onDismissRequest = onSkip,
        containerColor = colors.surface,
        title = { Text(stringResource(R.string.rewarded_interstitial_title), color = colors.textPrimary, fontWeight = FontWeight.Bold) },
        text = { Text(stringResource(R.string.rewarded_interstitial_body), color = colors.textSecondary) },
        confirmButton = {
            TextButton(onClick = onWatch) {
                Text(stringResource(R.string.rewarded_interstitial_watch), color = colors.emerald, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onSkip) {
                Text(stringResource(R.string.rewarded_interstitial_skip), color = colors.textSecondary)
            }
        }
    )
}

@Composable
fun AdaptiveBannerAd(modifier: Modifier = Modifier) {
    val initialized by AdManager.adsInitialized.collectAsState()
    if (!initialized) return

    val context = LocalContext.current
    val adWidthDp = remember(context) {
        val dm: DisplayMetrics = context.resources.displayMetrics
        (dm.widthPixels / dm.density).toInt().coerceAtLeast(320)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { ctx ->
                AdView(ctx).apply {
                    adUnitId = AdConfig.bannerId
                    setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(ctx, adWidthDp))
                    loadAd(AdRequest.Builder().build())
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun NativeHistoryAdCard(
    cardBg: Color,
    borderColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val initialized by AdManager.adsInitialized.collectAsState()
    if (!initialized) return

    val context = LocalContext.current
    var nativeAd by remember { mutableStateOf<NativeAd?>(null) }

    DisposableEffect(initialized) {
        val loader = AdLoader.Builder(context, AdConfig.nativeId)
            .forNativeAd { ad ->
                nativeAd?.destroy()
                nativeAd = ad
            }
            .withNativeAdOptions(NativeAdOptions.Builder().build())
            .build()
        loader.loadAd(AdRequest.Builder().build())

        onDispose {
            nativeAd?.destroy()
            nativeAd = null
        }
    }

    val ad = nativeAd ?: return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        AndroidView(
            factory = { ctx ->
                NativeAdView(ctx).apply {
                    val container = android.widget.LinearLayout(ctx).apply {
                        orientation = android.widget.LinearLayout.VERTICAL
                        layoutParams = android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    }
                    val badge = android.widget.TextView(ctx).apply {
                        text = "Ad"
                        textSize = 10f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(android.graphics.Color.parseColor("#4CFF2E"))
                    }
                    val headlineView = android.widget.TextView(ctx).apply {
                        textSize = 14f
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setTextColor(
                            if (isDark) android.graphics.Color.parseColor("#F4F8FF")
                            else android.graphics.Color.parseColor("#0F172A")
                        )
                        maxLines = 1
                    }
                    val bodyView = android.widget.TextView(ctx).apply {
                        textSize = 12f
                        setTextColor(android.graphics.Color.parseColor("#A9B8D4"))
                        maxLines = 2
                    }
                    val ctaView = android.widget.Button(ctx).apply {
                        textSize = 12f
                        isAllCaps = false
                    }
                    container.addView(badge)
                    container.addView(headlineView)
                    container.addView(bodyView)
                    container.addView(ctaView)
                    addView(container)

                    this.headlineView = headlineView
                    this.bodyView = bodyView
                    this.callToActionView = ctaView

                    headlineView.text = ad.headline
                    bodyView.text = ad.body ?: ""
                    ctaView.text = ad.callToAction ?: "Learn More"
                    setNativeAd(ad)
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
