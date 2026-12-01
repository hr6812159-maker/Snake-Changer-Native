package com.sadiastudio.snakechanger

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

class AdManager(private val activity: Activity) {

    private val handler = Handler(Looper.getMainLooper())
    private var topBannerView: AdView? = null
    private var spinRewardedAd: RewardedAd? = null
    private var isLoadingRewarded = false
    private var isDestroyed = false
    private var hasTriggeredTopAd = false

    private val bannerAdUnitId = "ca-app-pub-1979345767950579/8941038595"
    private val spinRewardedAdUnitId = "ca-app-pub-1979345767950579/1720938408"

    init {
        try {
            MobileAds.initialize(activity) {
                if (!isDestroyed && !activity.isFinishing) {
                    preloadSpinRewardedAd()
                }
            }
        } catch (_: Throwable) {
        }
    }

    fun triggerTopBannerAd() {
        if (isDestroyed || activity.isFinishing || hasTriggeredTopAd) return
        hasTriggeredTopAd = true
        val rootGroup: ViewGroup? = activity.findViewById(android.R.id.content) ?: return
        try {
            val adView = AdView(activity).apply {
                setAdSize(AdSize.BANNER)
                adUnitId = bannerAdUnitId
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.CENTER_HORIZONTAL
                ).apply {
                    topMargin = dp(2)
                }
            }
            topBannerView = adView
            rootGroup?.addView(adView)
            adView.loadAd(AdRequest.Builder().build())
        } catch (_: Throwable) {
        }
    }

    fun preloadSpinRewardedAd() {
        if (isDestroyed || activity.isFinishing || isLoadingRewarded || spinRewardedAd != null) return
        isLoadingRewarded = true
        try {
            RewardedAd.load(
                activity,
                spinRewardedAdUnitId,
                AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        isLoadingRewarded = false
                        if (isDestroyed || activity.isFinishing) {
                            spinRewardedAd = null
                            return
                        }
                        spinRewardedAd = ad
                    }
                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        isLoadingRewarded = false
                        spinRewardedAd = null
                        handler.postDelayed({
                            preloadSpinRewardedAd()
                        }, 3000)
                    }
                }
            )
        } catch (_: Throwable) {
            isLoadingRewarded = false
            spinRewardedAd = null
        }
    }

    fun showSpinRewardedAd(
        onRewardGranted: () -> Unit,
        onAdNotReadyOrFailed: (() -> Unit)? = null
    ) {
        if (isDestroyed || activity.isFinishing) {
            onAdNotReadyOrFailed?.invoke()
            return
        }
        val adToShow = spinRewardedAd
        if (adToShow == null) {
            preloadSpinRewardedAd()
            Toast.makeText(activity, "Ad loading, please try again", Toast.LENGTH_SHORT).show()
            onAdNotReadyOrFailed?.invoke()
            return
        }
        spinRewardedAd = null
        var rewardEarned = false
        adToShow.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                preloadSpinRewardedAd()
                if (rewardEarned) {
                    handler.post {
                        if (!isDestroyed && !activity.isFinishing) {
                            onRewardGranted()
                        }
                    }
                } else {
                    handler.post {
                        if (!isDestroyed && !activity.isFinishing) {
                            onAdNotReadyOrFailed?.invoke()
                        }
                    }
                }
            }
            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                preloadSpinRewardedAd()
                Toast.makeText(activity, "Ad failed to show, try again", Toast.LENGTH_SHORT).show()
                handler.post {
                    if (!isDestroyed && !activity.isFinishing) {
                        onAdNotReadyOrFailed?.invoke()
                    }
                }
            }
        }
        try {
            adToShow.show(activity) {
                rewardEarned = true
            }
        } catch (_: Throwable) {
            preloadSpinRewardedAd()
            onAdNotReadyOrFailed?.invoke()
        }
    }

    fun onResume() {
        try { topBannerView?.resume() } catch (_: Throwable) {}
    }
    fun onPause() {
        try { topBannerView?.pause() } catch (_: Throwable) {}
    }
    fun onDestroy() {
        isDestroyed = true
        handler.removeCallbacksAndMessages(null)
        try { topBannerView?.destroy() } catch (_: Throwable) {}
        topBannerView = null
        spinRewardedAd = null
    }
    private fun dp(value: Int): Int {
        return (value * activity.resources.displayMetrics.density).toInt()
    }
}
