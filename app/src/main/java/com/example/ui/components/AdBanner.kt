package com.example.ui.components

import com.example.util.L
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration

/** App me 10+ users hain, isliye sirf G rated ads. */
fun initAds(context: Context) {
    MobileAds.setRequestConfiguration(
        RequestConfiguration.Builder()
            .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_G)
            .build()
    )
    MobileAds.initialize(context.applicationContext)
}

private const val FEED_BANNER = "ca-app-pub-6080361506559612/6327979749"
private const val TEST_BANNER = "ca-app-pub-3940256099942544/6300978111"

/** Debug build me hamesha Google ka test ad, taaki account safe rahe. */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    if (com.example.util.AppControl.isOn("ads")) return
    var blocked by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (blocked) {
        androidx.compose.material3.Text(
            L("The ad did not load. If an ad blocker or Private DNS is on, turn it off for Filtrom; ads keep the app free.", "Ad load nahi hua. Ad blocker ya Private DNS on ho to Filtrom ke liye band kar do, isi se app free chalti hai."),
            modifier = modifier.fillMaxWidth()
        )
    }
    AndroidView(
        modifier = modifier.fillMaxWidth().height(50.dp),
        factory = { context ->
            val debug = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
            AdView(context).apply {
                setAdSize(AdSize.BANNER)
                adUnitId = if (debug) TEST_BANNER else FEED_BANNER
                adListener = object : com.google.android.gms.ads.AdListener() {
                    override fun onAdLoaded() { blocked = false }
                    override fun onAdFailedToLoad(error: com.google.android.gms.ads.LoadAdError) {
                        blocked = error.code == AdRequest.ERROR_CODE_NETWORK_ERROR
                    }
                }
                loadAd(AdRequest.Builder().build())
            }
        },
        onRelease = { it.destroy() }
    )
}
