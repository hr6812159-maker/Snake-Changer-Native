package com.sadiastudio.snakechanger

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.startapp.sdk.ads.banner.*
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
    private var bannerView: View? = null
    private var isSdkInitialized = false
    private var isInitInProgress = false
    private var isLoadingFinished = false
    private var pendingTopBannerRequest = false
    private var pendingSpinCallback: (() -> Unit)? = null
    private var isDestroyed = false

    private fun initStartIoSdk() {
        if (isDestroyed || activity.isFinishing) return
        if (isSdkInitialized || isInitInProgress) return
        isInitInProgress = true
        try {
            StartAppSDK.setTestAdsEnabled(true)
            StartAppSDK.initParams(activity.applicationContext, STARTIO_APP_ID)
                .setCallback {
                    isInitInProgress = false
                    if (isDestroyed || activity.isFinishing) return@setCallback
                    isSdkInitialized = true
                    if (pendingTopBannerRequest) {
                        pendingTopBannerRequest = false
                        loadTopBanner()
                    }
                    pendingSpinCallback?.let { cb ->
                        pendingSpinCallback = null
                        showSpinRewardedAd(cb)
                    }
                }
                .init()
        } catch (_: Throwable) {
            isInitInProgress = false
            isSdkInitialized = false
        }
    }

    fun onLoadingFinished() {
        if (isDestroyed || activity.isFinishing) return
        isLoadingFinished = true
        pendingTopBannerRequest = true
        initStartIoSdk()
    }

    fun triggerTopBannerAd() {
        if (isDestroyed || activity.isFinishing) return
        if (!isSdkInitialized) {
            pendingTopBannerRequest = true
            initStartIoSdk()
            return
        }
        if (bannerView != null) return
        loadTopBanner()
    }

    private fun loadTopBanner() {
        if (isDestroyed || activity.isFinishing || bannerView != null) return
        val rootGroup: ViewGroup = activity.findViewById(android.R.id.content) ?: return
        try {
            BannerRequest(activity.applicationContext)
                .setAdFormat(BannerFormat.BANNER)
                .load { creator: BannerCreator?, error: String? ->
                    handler.post {
                        if (isDestroyed || activity.isFinishing) return@post
                        if (creator == null) {
                            android.util.Log.d("AdManager", "Banner error: $error")
                            handler.postDelayed({
                                if (!isDestroyed && bannerView == null) loadTopBanner()
                            }, 2000L)
                            return@post
                        }
                        try {
                            val adView = creator.create(activity.applicationContext, null) ?: return@post
                            bannerView = adView
                            adView.visibility = if (isLoadingFinished) View.VISIBLE else View.GONE
                            adView.layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                Gravity.TOP or Gravity.CENTER_HORIZONTAL
                            ).apply { topMargin = dp(4) }
                            rootGroup.addView(adView)
                            adView.bringToFront()
                        } catch (_: Throwable) {
                            handler.postDelayed({
                                if (!isDestroyed && bannerView == null) loadTopBanner()
                            }, 2000L)
                        }
                    }
                }
        } catch (_: Throwable) {
            handler.postDelayed({
                if (!isDestroyed && bannerView == null) loadTopBanner()
            }, 2000L)
        }
    }

    fun showSpinRewardedAd(onProceedToSpin: () -> Unit) {
        if (isDestroyed || activity.isFinishing) {
            onProceedToSpin()
            return
        }
        if (!isSdkInitialized) {
            pendingSpinCallback = onProceedToSpin
            initStartIoSdk()
            handler.postDelayed({
                if (pendingSpinCallback != null) {
                    val cb = pendingSpinCallback
                    pendingSpinCallback = null
                    cb?.invoke()
                }
            }, 8000L)
            return
        }

        var proceeded = false
        fun proceedOnce() {
            if (proceeded) return
            proceeded = true
            handler.post {
                if (!isDestroyed && !activity.isFinishing) onProceedToSpin()
            }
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
                            override fun onVideoCompleted() { proceedOnce() }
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
        if (bannerView == null && isLoadingFinished && isSdkInitialized) {
            loadTopBanner()
        }
        bannerView?.visibility = if (isLoadingFinished) View.VISIBLE else View.GONE
    }

    fun onPause() {
        bannerView?.visibility = View.GONE
    }

    fun onDestroy() {
        isDestroyed = true
        pendingTopBannerRequest = false
        pendingSpinCallback = null
        handler.removeCallbacksAndMessages(null)
        bannerView = null
    }

    private fun dp(value: Int): Int =
        (value * activity.resources.displayMetrics.density).toInt()
}
