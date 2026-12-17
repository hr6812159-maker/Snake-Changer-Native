package com.sadiastudio.snakechanger

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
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

    companion object {
        // Official Google AdMob test ad unit IDs (replace with your live IDs before store release)
        private const val TEST_BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
        private const val TEST_REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var topBannerView: AdView? = null
    private var rewardedAd: RewardedAd? = null

    private var isSdkInitialized = false
    private var isInitializingSdk = false
    private var isLoadingRewarded = false
    private var isDestroyed = false
    private var isLoadingFinished = false
    private var hasTriggeredTopAd = false
    private var pendingTopBannerRequest = false
    private var pendingBannerShowAfterLoading = false
    private var pendingRewardedPreload = false

    init {
        initMobileAdsSdk()
    }

    private fun initMobileAdsSdk() {
        if (isDestroyed || activity.isFinishing || isSdkInitialized || isInitializingSdk) return
        isInitializingSdk = true
        try {
            MobileAds.initialize(activity.applicationContext) {
                handler.post {
                    isInitializingSdk = false
                    if (isDestroyed || activity.isFinishing) return@post
                    isSdkInitialized = true
                    if (pendingTopBannerRequest) {
                        pendingTopBannerRequest = false
                        createAndLoadTopBanner()
                    }
                    if (pendingRewardedPreload || (!isLoadingRewarded && rewardedAd == null)) {
                        pendingRewardedPreload = false
                        loadRewardedInternal()
                    }
                }
            }
        } catch (_: Throwable) {
            isInitializingSdk = false
        }
    }

    fun onLoadingFinished() {
        if (isDestroyed || activity.isFinishing) return
        isLoadingFinished = true
        if (pendingBannerShowAfterLoading || hasTriggeredTopAd) {
            pendingBannerShowAfterLoading = false
            topBannerView?.visibility = View.VISIBLE
            if (!hasTriggeredTopAd) {
                triggerTopBannerAd()
            }
        }
    }

    fun triggerTopBannerAd() {
        if (isDestroyed || activity.isFinishing) return
        if (!isLoadingFinished) {
            pendingBannerShowAfterLoading = true
            if (!hasTriggeredTopAd) {
                val rootGroup: ViewGroup? = activity.findViewById(android.R.id.content)
                if (rootGroup != null) {
                    hasTriggeredTopAd = true
                    if (!isSdkInitialized) {
                        pendingTopBannerRequest = true
                        initMobileAdsSdk()
                    } else {
                        createAndLoadTopBanner(initiallyVisible = false)
                    }
                }
            }
            return
        }

        topBannerView?.visibility = View.VISIBLE
        if (hasTriggeredTopAd) return
        val rootGroup: ViewGroup? = activity.findViewById(android.R.id.content)
        if (rootGroup == null) return

        hasTriggeredTopAd = true
        if (!isSdkInitialized) {
            pendingTopBannerRequest = true
            initMobileAdsSdk()
            return
        }
        createAndLoadTopBanner(initiallyVisible = true)
    }

    private fun createAndLoadTopBanner(initiallyVisible: Boolean = isLoadingFinished) {
        if (isDestroyed || activity.isFinishing) return
        val rootGroup: ViewGroup? = activity.findViewById(android.R.id.content)
        if (rootGroup == null) {
            hasTriggeredTopAd = false
            return
        }

        try {
            val adView = AdView(activity).apply {
                setAdSize(AdSize.BANNER)
                adUnitId = TEST_BANNER_AD_UNIT_ID
                visibility = if (isLoadingFinished && initiallyVisible) View.VISIBLE else View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.CENTER_HORIZONTAL
                ).apply {
                    topMargin = dp(4)
                }
                adListener = object : AdListener() {
                    override fun onAdLoaded() {
                        if (!isDestroyed && !activity.isFinishing && isLoadingFinished) {
                            visibility = View.VISIBLE
                        }
                    }

                    override fun onAdFailedToLoad(adError: LoadAdError) {
                        if (!isDestroyed && !activity.isFinishing) {
                            handler.postDelayed({
                                if (!isDestroyed && !activity.isFinishing && isSdkInitialized) {
                                    try {
                                        topBannerView?.loadAd(AdRequest.Builder().build())
                                    } catch (_: Throwable) {
                                    }
                                }
                            }, 6000L)
                        }
                    }
                }
            }

            topBannerView = adView
            rootGroup.addView(adView)
            adView.loadAd(AdRequest.Builder().build())
        } catch (_: Throwable) {
            hasTriggeredTopAd = false
        }
    }

    fun preloadSpinRewardedAd() {
        if (isDestroyed || activity.isFinishing || isLoadingRewarded || rewardedAd != null) return
        if (!isSdkInitialized) {
            pendingRewardedPreload = true
            initMobileAdsSdk()
            return
        }
        loadRewardedInternal()
    }

    private fun loadRewardedInternal() {
        if (isDestroyed || activity.isFinishing || isLoadingRewarded || rewardedAd != null) return
        isLoadingRewarded = true
        try {
            val adRequest = AdRequest.Builder().build()
            RewardedAd.load(
                activity,
                TEST_REWARDED_AD_UNIT_ID,
                adRequest,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        isLoadingRewarded = false
                        if (isDestroyed || activity.isFinishing) {
                            rewardedAd = null
                            return
                        }
                        rewardedAd = ad
                    }

                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        isLoadingRewarded = false
                        rewardedAd = null
                        if (!isDestroyed && !activity.isFinishing) {
                            handler.postDelayed({
                                if (!isDestroyed && !activity.isFinishing && isSdkInitialized) {
                                    loadRewardedInternal()
                                }
                            }, 5000L)
                        }
                    }
                }
            )
        } catch (_: Throwable) {
            isLoadingRewarded = false
            rewardedAd = null
        }
    }

    fun showSpinRewardedAd(onProceedToSpin: () -> Unit) {
        if (isDestroyed || activity.isFinishing) {
            onProceedToSpin()
            return
        }

        val adToShow = rewardedAd
        if (adToShow == null) {
            preloadSpinRewardedAd()
            handler.post {
                if (!isDestroyed && !activity.isFinishing) {
                    onProceedToSpin()
                }
            }
            return
        }

        rewardedAd = null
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
            adToShow.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    proceedOnce()
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    proceedOnce()
                }
            }

            adToShow.show(activity) {
                // User earned reward from ad; spin wheel proceeds and grants spin coin reward
            }
        } catch (_: Throwable) {
            proceedOnce()
        }
    }

    fun onResume() {
        try {
            topBannerView?.resume()
        } catch (_: Throwable) {
        }
    }

    fun onPause() {
        try {
            topBannerView?.pause()
        } catch (_: Throwable) {
        }
    }

    fun onDestroy() {
        isDestroyed = true
        pendingTopBannerRequest = false
        pendingBannerShowAfterLoading = false
        pendingRewardedPreload = false
        handler.removeCallbacksAndMessages(null)
        try {
            topBannerView?.destroy()
        } catch (_: Throwable) {
        }
        topBannerView = null
        rewardedAd = null
    }

    private fun dp(value: Int): Int {
        return (value * activity.resources.displayMetrics.density).toInt()
    }
}
