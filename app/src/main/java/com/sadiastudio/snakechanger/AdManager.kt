package com.sadiastudio.snakechanger

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.startapp.sdk.ads.banner.Banner
import com.startapp.sdk.adsbase.Ad
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.StartAppSDK
import com.startapp.sdk.adsbase.adlisteners.AdEventListener
import com.startapp.sdk.adsbase.adlisteners.VideoListener

class AdManager(private val activity: Activity) {

    companion object {
        const val STARTIO_APP_ID = "205489527"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var topBannerView: Banner? = null
    private var isSdkInitialized = false
    private var isLoadingFinished = false
    private var hasTriggeredTopAd = false
    private var pendingTopBannerRequest = false
    private var isDestroyed = false

    init {
        initStartIoSdk()
    }

    private fun initStartIoSdk() {
        if (isDestroyed || activity.isFinishing || isSdkInitialized) return
        try {
            StartAppSDK.setTestAdsEnabled(true)
            StartAppSDK.initParams(activity.applicationContext, STARTIO_APP_ID)
                .setCallback {
                    if (isDestroyed || activity.isFinishing) return@setCallback
                    isSdkInitialized = true
                    if (pendingTopBannerRequest) {
                        pendingTopBannerRequest = false
                        createAndLoadTopBanner()
                    }
                }
                .init()
            isSdkInitialized = true
        } catch (_: Throwable) {
            isSdkInitialized = false
        }
    }

    fun onLoadingFinished() {
        if (isDestroyed || activity.isFinishing) return
        isLoadingFinished = true
        topBannerView?.visibility = View.VISIBLE
        topBannerView?.bringToFront()
        if (!hasTriggeredTopAd) {
            triggerTopBannerAd()
        }
    }

    fun triggerTopBannerAd() {
        if (isDestroyed || activity.isFinishing) return
        activity.findViewById<ViewGroup>(android.R.id.content) ?: return

        if (!isSdkInitialized) {
            pendingTopBannerRequest = true
            initStartIoSdk()
            return
        }

        if (topBannerView != null) {
            topBannerView?.visibility = if (isLoadingFinished) View.VISIBLE else View.GONE
            topBannerView?.bringToFront()
            return
        }

        hasTriggeredTopAd = true
        createAndLoadTopBanner()
    }

    private fun createAndLoadTopBanner() {
        if (isDestroyed || activity.isFinishing) return
        val rootGroup: ViewGroup = activity.findViewById(android.R.id.content) ?: return

        try {
            val banner = Banner(activity).apply {
                visibility = if (isLoadingFinished) View.VISIBLE else View.GONE
                minimumHeight = dp(50)
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.CENTER_HORIZONTAL
                ).apply {
                    topMargin = dp(4)
                }
            }
            topBannerView = banner
            rootGroup.addView(banner)
            banner.bringToFront()
            banner.loadAd()
        } catch (_: Throwable) {
            hasTriggeredTopAd = false
        }
    }

    fun showSpinRewardedAd(onProceedToSpin: () -> Unit) {
        if (isDestroyed || activity.isFinishing) {
            onProceedToSpin()
            return
        }

        var proceeded = false
        fun proceedOnce() {
            if (proceeded) return
            proceeded = true
            handler.post {
                if (!isDestroyed && !activity.isFinishing) {
                    onProceedToSpin()
                }
            }
        }

        if (!isSdkInitialized) {
            initStartIoSdk()
            proceedOnce()
            return
        }

        try {
            val rewardedAd = StartAppAd(activity)
            val timeoutRunnable = Runnable { proceedOnce() }
            handler.postDelayed(timeoutRunnable, 8000L)

            rewardedAd.loadAd(StartAppAd.AdMode.REWARDED_VIDEO, object : AdEventListener {
                override fun onReceiveAd(ad: Ad) {
                    handler.removeCallbacks(timeoutRunnable)
                    if (isDestroyed || activity.isFinishing) {
                        proceedOnce()
                        return
                    }
                    try {
                        rewardedAd.setVideoListener(object : VideoListener {
                            override fun onVideoCompleted() {
                                proceedOnce()
                            }
                        })
                        rewardedAd.showAd()
                    } catch (_: Throwable) {
                        proceedOnce()
                    }
                }

                override fun onFailedToReceiveAd(ad: Ad?) {
                    handler.removeCallbacks(timeoutRunnable)
                    proceedOnce()
                }
            })
        } catch (_: Throwable) {
            proceedOnce()
        }
    }

    fun onResume() {
        topBannerView?.showBanner()
        if (isLoadingFinished) topBannerView?.visibility = View.VISIBLE
    }

    fun onPause() {
        topBannerView?.hideBanner()
    }

    fun onDestroy() {
        isDestroyed = true
        pendingTopBannerRequest = false
        handler.removeCallbacksAndMessages(null)
        try {
            topBannerView?.hideBanner()
        } catch (_: Throwable) {
        }
        topBannerView = null
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()
}
