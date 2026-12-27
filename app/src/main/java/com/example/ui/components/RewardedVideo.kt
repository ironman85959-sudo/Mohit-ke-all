package com.example.ui.components

import com.example.util.L
import android.app.Activity
import android.content.pm.ApplicationInfo
import android.widget.Toast
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

private const val REWARDED = "ca-app-pub-6080361506559612/1159394063"
private const val TEST_REWARDED = "ca-app-pub-3940256099942544/5224354917"
private var loading = false

/** Video load karke dikhata hai; onReward sirf tab jab AdMob reward de. */
fun showRewardedVideo(activity: Activity, onReward: () -> Unit) {
    if (loading) return
    loading = true
    fun say(t: String) = Toast.makeText(activity, t, Toast.LENGTH_LONG).show()
    say(L("Loading video...", "Video load ho raha hai..."))
    val debug = activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
    RewardedAd.load(activity, if (debug) TEST_REWARDED else REWARDED, AdRequest.Builder().build(),
        object : RewardedAdLoadCallback() {
            override fun onAdFailedToLoad(error: LoadAdError) {
                loading = false
                say(if (error.code == AdRequest.ERROR_CODE_NETWORK_ERROR)
                    L("Video did not load. Check your internet, or turn off your ad blocker / Private DNS.", "Video load nahi hua. Internet check karo, ya ad blocker / Private DNS band karo.")
                else L("No video available right now. Try again later.", "Abhi koi video available nahi. Thodi der baad try karo."))
            }

            override fun onAdLoaded(ad: RewardedAd) {
                loading = false
                if (activity.isFinishing || activity.isDestroyed) return
                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdFailedToShowFullScreenContent(error: AdError) = say(L("The video could not play.", "Video nahi chal paaya."))
                }
                ad.show(activity) { onReward() }
            }
        })
}
