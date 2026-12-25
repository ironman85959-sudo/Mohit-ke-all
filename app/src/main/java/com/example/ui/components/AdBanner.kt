package com.example.ui.components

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

private const val FEED_BANNER = "ca-app-pub-9430602064687665/5858272118"
private const val TEST_BANNER = "ca-app-pub-3940256099942544/6300978111"

/** Debug build me hamesha Google ka test ad, taaki account safe rahe. */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier.fillMaxWidth().height(50.dp),
        factory = { context ->
            val debug = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
            AdView(context).apply {
                setAdSize(AdSize.BANNER)
                adUnitId = if (debug) TEST_BANNER else FEED_BANNER
                loadAd(AdRequest.Builder().build())
            }
        },
        onRelease = { it.destroy() }
    )
}
