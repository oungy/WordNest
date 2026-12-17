package io.github.oungy.wordnest.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import io.github.oungy.wordnest.ui.theme.LocalNight

/** A quiet corner of the lake. All paths are cached for the measured card size. */
@Composable
internal fun LakeArt(modifier: Modifier) {
    val night = LocalNight.current
    Box(modifier.clipToBounds().drawWithCache {
        val base = if (night) Color(0xff19191c) else Color(0xfff5f5f7)
        val sky = Brush.linearGradient(
            if (night) listOf(Color(0xff212c50), Color(0xff374b74), Color(0xff906969))
            else listOf(Color(0xffbad8ff), Color(0xfffdeccf), Color(0xffffd59f)),
            Offset(size.width * .88f, 0f), Offset(size.width * .75f, size.height * .66f),
        )
        val lake = Brush.verticalGradient(
            if (night) listOf(Color(0xff59719f), Color(0xff2c385f))
            else listOf(Color(0xffd9e6f8), Color(0xff7fa9da)),
            132f, 208f,
        )
        val mist = Brush.horizontalGradient(
            0f to base, .55f to base, .65f to base.copy(alpha = .88f),
            .78f to base.copy(alpha = .04f), 1f to base.copy(alpha = 0f),
        )
        val haze = Brush.verticalGradient(
            0f to base.copy(alpha = 0f), .76f to base.copy(alpha = 0f), 1f to base,
        )
        val sun = if (night) Color(0xfff6e7c5) else Color(0xfff4a25e)
        val ink = if (night) Color(0xff151c39) else Color(0xff314e87)
        val wing = if (night) Color(0xffd0e0f9) else Color(0xff2e4167)
        val far = if (night) Color(0xff525c85) else Color(0xffb0c6e6)
        val mid = if (night) Color(0xff32406b) else Color(0xff7c9bcc)
        val near = if (night) Color(0xff242e55) else Color(0xff5d83bf)
        fun path(d: String) = PathParser().parsePathString(d).toPath()
        val ridges = listOf(
            path("M0 90Q72 80 126 69T211 89Q231 103 249 99Q264 94 280 98Q299 97 321 81T367 75V132H0Z") to far,
            path("M0 98Q106 72 172 91Q206 100 232 109T287 116Q305 113 333 99T370 94V135H0Z") to mid,
            path("M195 131Q253 115 286 119Q302 122 327 111Q344 103 366 104V135H195Z") to near,
            path("M0 140Q87 97 145 101T242 122L272 135H0Z") to near,
        )
        val front = path("M120 209Q169 185 211 191Q245 200 282 191Q311 168 338 169L365 155V213H120Z")
        val trees = Path()
        for ((x, h) in listOf(286 to 20, 293 to 23, 300 to 36, 308 to 28, 315 to 49,
            324 to 41, 334 to 70, 344 to 56, 352 to 78, 361 to 64)) {
            val y = 196f - (x - 282f) * .46f
            val tip = y - h
            for (i in 1..5) {
                val foot = tip + h * (.27f + i * .15f)
                val w = h * (.028f + i * .029f)
                trees.moveTo(x.toFloat(), foot - h * .38f)
                trees.lineTo(x - w, foot)
                trees.lineTo(x + w, foot - 1f)
                trees.close()
            }
        }
        val birds = path("M218 49Q224 46 229 51Q234 42 241 42Q234 45 230 55Q225 50 218 49ZM248 59Q252 57 256 60Q260 54 265 55Q260 57 257 63Q253 60 248 59ZM238 32Q242 30 245 33Q248 28 253 28Q247 31 246 36Q243 33 238 32Z")
        val sx = size.width / 360f
        val sy = (size.height / 208f).coerceAtMost(sx * 1.24f)
        val top = size.height - sy * 208f
        onDrawBehind {
            drawRect(sky)
            drawCircle(sun, 23f * sx, Offset(292f * sx, top + 64f * sy))
            drawCircle(sun.copy(alpha = .15f), 31f * sx, Offset(292f * sx, top + 64f * sy))
            if (night) {
                for ((x, y) in listOf(189 to 30, 315 to 27, 221 to 19, 276 to 36, 336 to 62, 257 to 76)) {
                    drawCircle(sun.copy(alpha = .72f), sx, Offset(x * sx, top + y * sy))
                }
            }
            translate(left = 0f, top = top) {
                scale(sx, sy, pivot = Offset.Zero) {
                    ridges.forEach { (p, color) -> drawPath(p, color) }
                    drawPath(birds, wing)
                    drawRect(lake, Offset(0f, 132f), androidx.compose.ui.geometry.Size(360f, 78f))
                    for (i in 0..15) {
                        val x = 290f + ((i * 19) % 29 - 14)
                        val y = 134f + 2.55f * i
                        val length = 14f - i * .64f
                        drawLine(sun.copy(alpha = if (night) .40f else .62f), Offset(x - length, y),
                            Offset(x + length, y), 1.55f, StrokeCap.Round)
                    }
                    for (i in 1..24) {
                        val x = 160f + (i * 67 % 208)
                        val y = 134f + (i * 29 % 67)
                        drawLine(Color.White.copy(alpha = .4f), Offset(x, y), Offset(x + 12f, y), .8f)
                    }
                    drawPath(front, ink)
                    drawPath(trees, ink)
                }
            }
            drawRect(mist)
            drawRect(haze)
        }
    })
}
