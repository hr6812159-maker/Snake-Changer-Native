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
        const val STARTIO_APP_ID = "209186654"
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
            StartAppSDK.init(activity, STARTIO_APP_ID, false)
            StartAppSDK.enableReturnAds(activity, false)
            isSdkInitialized = true
            if (pendingTopBannerRequest) {
                pendingTopBannerRequest = false
                createAndLoadTopBanner()
            }
        } catch (_: Throwable) {
            isSdkInitialized = false
        }
    }

    fun onLoadingFinished() {
        if (isDestroyed || activity.isFinishing) return
        isLoadingFinished = true
        topBannerView?.visibility = View.VISIBLE
        if (!hasTriggeredTopAd) {
            triggerTopBannerAd()
        }
    }

    fun triggerTopBannerAd() {
        if (isDestroyed || activity.isFinishing) return
        val rootGroup: ViewGroup? = activity.findViewById(android.R.id.content) ?: return

        if (!isSdkInitialized) {
            pendingTopBannerRequest = true
            initStartIoSdk()
            return
        }

        if (topBannerView != null) {
            topBannerView?.visibility = if (isLoadingFinished) View.VISIBLE else View.GONE
            return
        }

        hasTriggeredTopAd = true
        createAndLoadTopBanner()
    }

    private fun createAndLoadTopBanner() {
        if (isDestroyed || activity.isFinishing) return
        val rootGroup: ViewGroup? = activity.findViewById(android.R.id.content) ?: return

        try {
            val banner = Banner(activity).apply {
                visibility = if (isLoadingFinished) View.VISIBLE else View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.CENTER_HORIZONTAL
                ).apply {
                    topMargin = dp(4)
                }
            }
            topBannerView = banner
            rootGroup.addView(banner)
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
            handler.postDelayed(timeoutRunnable, 3500L)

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
        try {
            StartAppAd.onResume(activity)
        } catch (_: Throwable) {
        }
    }

    fun onPause() {
        try {
            StartAppAd.onPause(activity)
        } catch (_: Throwable) {
        }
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
