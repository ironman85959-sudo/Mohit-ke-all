package com.example.data.video

import android.graphics.Bitmap
import android.graphics.Color

/** Web ke ADJD jaisa: color + geometry adjust. Sab 1/0 default par "kuch nahi". */
data class EditAdjust(
    val b: Float = 1f,    // brightness 0.4..1.8
    val c: Float = 1f,    // contrast 0.4..1.8
    val s: Float = 1f,    // saturation 0..2.5
    val h: Float = 0f,    // hue degrees -180..180
    val bl: Float = 0f,   // blur px (720 wide frame par) 0..8
    val z: Float = 1f,    // zoom 1..3
    val px: Float = 0f,   // pan X -1..1
    val py: Float = 0f,   // pan Y -1..1
    val rot: Float = 0f,  // rotate degrees
    val op: Float = 1f,   // opacity 0..1
    val mir: Boolean = false
) {
    val isDefault: Boolean get() = this == EditAdjust()
}

/** Video par green/blue screen hatana. Hata hua hissa bg colour se bhar jata hai. */
data class ChromaSettings(
    val enabled: Boolean = false,
    val blue: Boolean = false,
    val similarity: Float = 0.25f,
    val smooth: Float = 0.1f,
    val bg: Int = Color.BLACK
)

/** Web TPL me effects (x/t) ka ek item. Render D3c me judega, abhi sirf save hota hai. */
data class EditEvent(val kind: String, val name: String, val at: Float, val dur: Float)

data class EditTemplate(
    val label: String,
    val filter: String,       // Android filterName
    val transition: String,
    val adjust: EditAdjust,
    val events: List<Triple<String, String, Pair<Float, Float>>> // (k, name, (atFraction, durSec; -1 = poora))
)

object EditTemplates {
    val ALL = listOf(
        EditTemplate("♻ Reset", "Normal", "None", EditAdjust(), emptyList()),
        EditTemplate(
            "🎬 Cinematic", "Vintage", "Fade", EditAdjust(c = 1.2f, s = 0.9f, b = 0.95f),
            listOf(Triple("x", "Vignette", 0f to -1f))
        ),
        EditTemplate(
            "⚡ Glitch", "Vivid", "Glitch", EditAdjust(c = 1.15f),
            listOf(
                Triple("x", "Glitch", 0f to 1f),
                Triple("x", "Glitch", 0.5f to 0.8f),
                Triple("x", "Shake", 0.75f to 0.6f)
            )
        ),
        EditTemplate(
            "🔥 Beat drop", "Vivid", "Flash", EditAdjust(s = 1.3f, c = 1.1f),
            listOf(
                Triple("x", "Pulse", 0.25f to 0.7f),
                Triple("x", "Zoom drift", 0.5f to 1.5f),
                Triple("t", "Flash", 0.75f to 0.8f)
            )
        ),
        EditTemplate(
            "☁ Dreamy", "Warm", "Blur", EditAdjust(b = 1.1f, bl = 0.6f, s = 1.2f),
            listOf(Triple("x", "Sway", 0f to -1f))
        ),
        EditTemplate(
            "🌃 Neon night", "Cool", "Slide", EditAdjust(s = 1.8f, c = 1.25f, b = 0.9f, h = 20f),
            listOf(Triple("x", "Flicker", 0f to -1f), Triple("x", "Vignette", 0f to -1f))
        ),
        EditTemplate(
            "🖤 B&W drama", "Mono", "Zoom", EditAdjust(c = 1.4f, b = 0.95f),
            listOf(Triple("x", "Vignette", 0f to -1f), Triple("x", "Pulse", 0.4f to 0.6f))
        ),
        EditTemplate(
            "📼 Retro VHS", "Vintage", "Glitch", EditAdjust(s = 1.4f, h = -10f, bl = 0.4f),
            listOf(Triple("x", "Glitch", 0.2f to 0.6f), Triple("x", "Flicker", 0f to -1f))
        ),
        EditTemplate(
            "💥 Zoom punch", "Vivid", "Pop", EditAdjust(c = 1.15f),
            listOf(
                Triple("t", "Zoom", 0.33f to 0.8f),
                Triple("x", "Shake", 0.33f to 0.5f),
                Triple("t", "Pop", 0.66f to 0.8f)
            )
        )
    )

    /** Web tplApply jaisa: at fraction * length, d<0 ka matlab poori length. */
    fun buildEvents(t: EditTemplate, length: Float): List<EditEvent> {
        val d0 = maxOf(length, 0.5f)
        return t.events.map { (k, n, p) ->
            val dd = if (p.second < 0f) d0 else minOf(p.second, d0)
            EditEvent(k, n, minOf(p.first * d0, maxOf(0f, d0 - dd)), dd)
        }
    }
}

/** Web keyImg ka port: overlay image se green pixels hatata hai. */
object GreenKey {
    class Result(val keyed: Bitmap, val auto: Boolean)

    private fun isGreen(r: Int, g: Int, b: Int) = g > 90 && g > r * 1.3f && g > b * 1.3f

    fun process(src: Bitmap): Result {
        val w = minOf(src.width, 720)
        val h = maxOf(1, Math.round(w.toFloat() * src.height / src.width))
        val scaled = if (w == src.width) src else Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        scaled.getPixels(px, 0, w, 0, 0, w, h)

        // 8 jagah check: kone + beech ke kinare. 60%+ green ho to auto-detect.
        val pts = listOf(
            0 to 0, w - 1 to 0, 0 to h - 1, w - 1 to h - 1,
            (w shr 1) to 0, (w shr 1) to h - 1, 0 to (h shr 1), w - 1 to (h shr 1)
        )
        var n = 0
        var tot = 0
        for ((x, y) in pts) {
            val c = px[y * w + x]
            if (Color.alpha(c) > 200) {
                tot++
                if (isGreen(Color.red(c), Color.green(c), Color.blue(c))) n++
            }
        }
        val auto = tot >= 3 && n.toFloat() / tot >= 0.6f

        for (i in px.indices) {
            val c = px[i]
            val r = Color.red(c)
            var g = Color.green(c)
            val b = Color.blue(c)
            var a0 = Color.alpha(c)
            if (isGreen(r, g, b)) {
                val m = g - maxOf(r, b)
                val a = if (m > 60) 0 else maxOf(0, 255 - (m - 12) * 5)
                a0 = minOf(a0, a)
                if (a > 0) g = maxOf(r, b)
                px[i] = Color.argb(a0, r, g, b)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return Result(out, auto)
    }
}
