package com.frostcoregames.shiftpay.ads

/**
 * Single configuration point for all 6 AdMob ad formats:
 * Banner, Interstitial, Rewarded, Rewarded Interstitial, Native, and App Open.
 * Flip USE_TEST_ADS = false ONLY after replacing every PROD_* ID below AND admobAppId in app/build.gradle.kts.
 */
object AdConfig {
    const val USE_TEST_ADS: Boolean = true

    private const val TEST_PREFIX = "ca-app-pub-3940256099942544"

    // Official Google AdMob TEST Ad Unit IDs (all 6 formats)
    private const val TEST_BANNER_ID = "ca-app-pub-3940256099942544/9214589741"
    private const val TEST_INTERSTITIAL_ID = "ca-app-pub-3940256099942544/1033173712"
    private const val TEST_REWARDED_ID = "ca-app-pub-3940256099942544/5224354917"
    private const val TEST_REWARDED_INTERSTITIAL_ID = "ca-app-pub-3940256099942544/5354046379"
    private const val TEST_APP_OPEN_ID = "ca-app-pub-3940256099942544/9257395921"
    private const val TEST_NATIVE_ID = "ca-app-pub-3940256099942544/2247696110"

    // Replace with your real AdMob Ad Unit IDs from AdMob Console before flipping USE_TEST_ADS = false
    private const val PROD_BANNER_ID = "REPLACE_WITH_PROD_BANNER_ID"
    private const val PROD_INTERSTITIAL_ID = "REPLACE_WITH_PROD_INTERSTITIAL_ID"
    private const val PROD_REWARDED_ID = "REPLACE_WITH_PROD_REWARDED_ID"
    private const val PROD_REWARDED_INTERSTITIAL_ID = "REPLACE_WITH_PROD_REWARDED_INTERSTITIAL_ID"
    private const val PROD_APP_OPEN_ID = "REPLACE_WITH_PROD_APP_OPEN_ID"
    private const val PROD_NATIVE_ID = "REPLACE_WITH_PROD_NATIVE_ID"

    val bannerId: String get() = if (USE_TEST_ADS) TEST_BANNER_ID else PROD_BANNER_ID
    val interstitialId: String get() = if (USE_TEST_ADS) TEST_INTERSTITIAL_ID else PROD_INTERSTITIAL_ID
    val rewardedId: String get() = if (USE_TEST_ADS) TEST_REWARDED_ID else PROD_REWARDED_ID
    val rewardedInterstitialId: String get() = if (USE_TEST_ADS) TEST_REWARDED_INTERSTITIAL_ID else PROD_REWARDED_INTERSTITIAL_ID
    val appOpenId: String get() = if (USE_TEST_ADS) TEST_APP_OPEN_ID else PROD_APP_OPEN_ID
    val nativeId: String get() = if (USE_TEST_ADS) TEST_NATIVE_ID else PROD_NATIVE_ID

    // Frequency caps (policy-friendly)
    const val INTERSTITIAL_COOLDOWN_MS: Long = 75 * 1000L                 // 75 seconds (60–90 s range)
    const val REWARDED_INTERSTITIAL_COOLDOWN_MS: Long = 5 * 60 * 1000L    // 5 minutes
    const val APP_OPEN_COOLDOWN_MS: Long = 4 * 60 * 60 * 1000L            // 4 hours
    const val PDF_REWARD_UNLOCK_MS: Long = 24 * 60 * 60 * 1000L           // 24 hours

    fun assertConfigValid() {
        if (!USE_TEST_ADS) {
            val all = listOf(
                PROD_BANNER_ID,
                PROD_INTERSTITIAL_ID,
                PROD_REWARDED_ID,
                PROD_REWARDED_INTERSTITIAL_ID,
                PROD_APP_OPEN_ID,
                PROD_NATIVE_ID
            )
            check(all.none { it.startsWith("REPLACE_") || it.contains(TEST_PREFIX) }) {
                "USE_TEST_ADS is false, but one or more AdMob IDs are still placeholders or Google test IDs."
            }
        }
    }
}
