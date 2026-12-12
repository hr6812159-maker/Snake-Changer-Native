package com.sadiastudio.snakechanger

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import com.startapp.sdk.ads.banner.Banner
import com.startapp.sdk.ads.banner.BannerListener
import com.startapp.sdk.adsbase.Ad
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.StartAppSDK
import com.startapp.sdk.adsbase.adlisteners.AdDisplayListener
import com.startapp.sdk.adsbase.adlisteners.AdEventListener

class AdManager(private val activity: Activity) {

    private val handler = Handler(Looper.getMainLooper())
    private var topBannerView: Banner? = null
    private var rewardedAd: StartAppAd? = null
    private var isRewardedReady = false
    private var isLoadingRewarded = false
    private var isDestroyed = false
    private var hasTriggeredTopAd = false

    init {
        try {
            StartAppSDK.init(activity, GameData.START_IO_APP_ID, false)
            StartAppAd.disableSplash()
            if (!isDestroyed && !activity.isFinishing) {
                preloadSpinRewardedAd()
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
            val banner = Banner(activity, object : BannerListener {
                override fun onReceiveAd(banner: android.view.View?) {}
                override fun onFailedToReceiveAd(banner: android.view.View?) {
                    if (!isDestroyed && !activity.isFinishing) {
                        handler.postDelayed({
                            if (!isDestroyed && !activity.isFinishing) {
                                try { topBannerView?.loadAd() } catch (_: Throwable) {}
                            }
                        }, 5000)
                    }
                }
                override fun onImpression(banner: android.view.View?) {}
                override fun onClick(banner: android.view.View?) {}
            }).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.CENTER_HORIZONTAL
                ).apply {
                    topMargin = dp(2)
                }
            }
            topBannerView = banner
            rootGroup.addView(banner)
            banner.loadAd()
        } catch (_: Throwable) {
        }
    }

    fun preloadSpinRewardedAd() {
        if (isDestroyed || activity.isFinishing || isLoadingRewarded || isRewardedReady) return
        isLoadingRewarded = true
        try {
            val ad = StartAppAd(activity)
            ad.loadAd(StartAppAd.AdMode.REWARDED_VIDEO, object : AdEventListener {
                override fun onReceiveAd(adObj: Ad) {
                    isLoadingRewarded = false
                    if (isDestroyed || activity.isFinishing) {
                        rewardedAd = null
                        isRewardedReady = false
                        return
                    }
                    rewardedAd = ad
                    isRewardedReady = true
                }

                override fun onFailedToReceiveAd(adObj: Ad?) {
                    isLoadingRewarded = false
                    rewardedAd = null
                    isRewardedReady = false
                    if (!isDestroyed && !activity.isFinishing) {
                        handler.postDelayed({
                            preloadSpinRewardedAd()
                        }, 4000)
                    }
                }
            })
        } catch (_: Throwable) {
            isLoadingRewarded = false
            rewardedAd = null
            isRewardedReady = false
        }
    }

    fun showSpinRewardedAd(onProceedToSpin: () -> Unit) {
        if (isDestroyed || activity.isFinishing) {
            onProceedToSpin()
            return
        }

        val adToShow = rewardedAd
        if (adToShow == null || !isRewardedReady) {
            preloadSpinRewardedAd()
            handler.post {
                if (!isDestroyed && !activity.isFinishing) {
                    onProceedToSpin()
                }
            }
            return
        }

        rewardedAd = null
        isRewardedReady = false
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

        try {
            adToShow.setVideoListener {
                // Video completed
            }
            val shown = adToShow.showAd(object : AdDisplayListener {
                override fun adHidden(ad: Ad) {
                    proceedOnce()
                }
                override fun adDisplayed(ad: Ad) {}
                override fun adClicked(ad: Ad) {}
                override fun adNotDisplayed(ad: Ad) {
                    proceedOnce()
                }
            })
            if (!shown) {
                proceedOnce()
            }
        } catch (_: Throwable) {
            proceedOnce()
        }
    }

    fun onResume() {
        try { topBannerView?.showBanner() } catch (_: Throwable) {}
    }

    fun onPause() {
        try { topBannerView?.hideBanner() } catch (_: Throwable) {}
    }

    fun onDestroy() {
        isDestroyed = true
        handler.removeCallbacksAndMessages(null)
        topBannerView = null
        rewardedAd = null
        isRewardedReady = false
    }

    private fun dp(value: Int): Int {
        return (value * activity.resources.displayMetrics.density).toInt()
    }
}
