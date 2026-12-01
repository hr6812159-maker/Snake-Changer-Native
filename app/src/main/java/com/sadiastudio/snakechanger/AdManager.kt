package com.sadiastudio.snakechanger

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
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
        val rootGroup: ViewGroup? = activity.findViewById(android.R.id.content)
        if (rootGroup == null) {
            hasTriggeredTopAd = false
            return
        }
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
                adListener = object : AdListener() {
                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        if (!isDestroyed && !activity.isFinishing) {
                            handler.postDelayed({
                                if (!isDestroyed && !activity.isFinishing) {
                                    topBannerView?.loadAd(AdRequest.Builder().build())
                                }
                            }, 5000)
                        }
                    }
                }
            }
            topBannerView = adView
            rootGroup.addView(adView)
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
                        if (!isDestroyed && !activity.isFinishing) {
                            handler.postDelayed({
                                preloadSpinRewardedAd()
                            }, 4000)
                        }
                    }
                }
            )
        } catch (_: Throwable) {
            isLoadingRewarded = false
            spinRewardedAd = null
        }
    }

    fun showSpinRewardedAd(onProceedToSpin: () -> Unit) {
        if (isDestroyed || activity.isFinishing) {
            onProceedToSpin()
            return
        }

        val adToShow = spinRewardedAd
        if (adToShow == null) {
            preloadSpinRewardedAd()
            handler.post {
                if (!isDestroyed && !activity.isFinishing) {
                    onProceedToSpin()
                }
            }
            return
        }

        spinRewardedAd = null
        var proceeded = false

        fun proceedOnce() {
            if (proceeded) return
            proceeded = true
            preloadSpinRewardedAd()
            handler.post {
                if (!isDestroyed && !activity.isFinishing) {
                    onProceedToSpin()
                }
            }
        }

        adToShow.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                proceedOnce()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                proceedOnce()
            }
        }

        try {
            adToShow.show(activity) {
                // Reward earned; wheel will spin after ad closes
            }
        } catch (_: Throwable) {
            proceedOnce()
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
