package dev.classycam

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp

private val steel = listOf(Color(0xff8a8883), Color.White, Color(0xff96948e), Color(0xffeae6db),
    Color(0xff888785), Color.White, Color(0xff8a8883))
private val rubber = Color(0xff1c1d1e)

@Composable
internal fun CameraMiniature(model: Preset, modifier: Modifier) {
    val paint = Color(model.body)
    val disposable = model.leak > 0f
    val rangefinder = model.name == "Amber" || model.name == "Five"
    val bridge = model.name == "Midnight"
    val pearl = model.name == "Glow"
    Canvas(modifier.aspectRatio(1.52f)) {
        scale(size.width / 152, size.height / 100, Offset.Zero) {
            fun panel(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) {
                drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(r))
            }
            val corner = when { pearl -> 21f; disposable -> 14f; model.flash || rangefinder -> 6f; else -> 10f }
            val lens = when {
                disposable -> Offset(72f, 56f)
                bridge || pearl -> Offset(81f, 54f)
                model.flash -> Offset(101f, 52f)
                else -> Offset(91f, 52f)
            }
            panel(8f, 15f, 139f, 78f, corner, Color.Black.copy(alpha = .6f))
            panel(20f, 5f, 25f, 8f, 3f, Color(0xff999894))
            panel(21f, 5f, 23f, 3f, 2f, Color(0xffeeeae1))
            val shell = Brush.verticalGradient(listOf(
                lerp(paint, Color.White, .54f), paint, lerp(paint, Color.Black, .29f),
                lerp(paint, Color.White, .04f), lerp(paint, Color.Black, .55f)), 10f, 90f)
            drawRoundRect(shell, Offset(5f, 10f), Size(142f, 80f), CornerRadius(corner))
            panel(12f, 11f, 127f, 1.5f, 1f, Color.White.copy(alpha = .65f))
            panel(11f, 86f, 129f, 1f, 1f, Color.Black.copy(alpha = .35f))
            if (rangefinder) {
                val metal = Brush.horizontalGradient(steel, 5f, 150f)
                drawRoundRect(metal, Offset(5f, 9f), Size(142f, 23f), CornerRadius(5f))
                drawRoundRect(metal, Offset(6f, 82f), Size(140f, 8f), CornerRadius(4f))
                panel(5f, 30f, 142f, 3f, 1f, rubber)
                for (i in 0..9) panel(110f + i*2, 3f, 1.6f, 7f, 0f, Color.LightGray)
                for (i in 0..10) panel(8f, 35f + i*4, 136f, 1f, 0f, Color.Black.copy(alpha = .09f))
            }
            if (bridge) {
                panel(58f, 0f, 49f, 25f, 8f, rubber)
                panel(65f, 4f, 35f, 5f, 2f, paint)
                panel(4f, 18f, 38f, 73f, 9f, rubber)
                panel(8f, 25f, 26f, 3f, 1f, ember)
            }
            if (disposable) {
                panel(6f, 35f, 140f, 41f, 2f, rubber)
                for (i in 0..3) panel(10f, 51f + 4f*i, 36f, 3f, 0f, Color(0xffffbc4e))
            } else if (pearl) {
                drawCircle(Brush.sweepGradient(steel, Offset(27f, 50f)), 14f, Offset(27f, 50f))
                drawCircle(Color(0xffdce6ee), 11f, Offset(27f, 50f))
                drawLine(Color.White, Offset(21f, 54f), Offset(29f, 43f), 3f)
            } else if (!bridge) {
                val grip = if (model.flash || model.mm == 29) rubber else paint
                panel(9f, 28f, 17f, 54f, 7f, lerp(grip, Color.Black, .5f))
                panel(9f, 27f, 15f, 53f, 6f, grip)
                for (i in 0..3) panel(11f + 3*i, 33f, 1f, 40f, 1f, Color.White.copy(alpha = .28f))
                for (i in 0..2) drawLine(Color.White, Offset(34f + 5*i, 47f), Offset(37f + 5*i, 38f), 3f)
            }
            panel(30f, 17f, 29f, 11f, 3f, rubber)
            panel(32f, 18.5f, 25f, 7f, 1.4f, Color(0xfffff3cd))
            for (i in 0..7) panel(33f + i*3, 19f, 1f, 6f, 0f, Color(0xffaca699))
            panel(120f, 16f, 19f, 12f, 3f, rubber)
            panel(123f, 18f, 12f, 7f, 1f, Color(0xff415568))
            drawCircle(Color(0xfffb5123), 2.8f, Offset(65f, 22f))
            drawCircle(Color.White, 1.1f, Offset(64f, 21f))
            translate(lens.x, lens.y) {
                val radius = when { disposable -> 22f; bridge -> 39f; model.flash -> 23f; else -> model.mm.toFloat().coerceAtMost(36f) }
                scale(radius / 36f, pivot = Offset.Zero) {
                    fun ring(radius: Float, color: Color) = drawCircle(color, radius, Offset.Zero)
                    drawCircle(Color.Black.copy(alpha = .6f), 37f, Offset(0f, 2f))
                    drawCircle(Brush.sweepGradient(steel, Offset.Zero), 36f, Offset.Zero)
                    ring(33f, rubber)
                    drawCircle(Brush.sweepGradient(steel, Offset.Zero), 31f, Offset.Zero)
                    ring(28f, if (pearl) Color(0xfff4decd) else Color(0xff181819))
                    for (i in 0..43) rotate(i * 360f/44, Offset.Zero) {
                        drawLine(Color(0xff787776), Offset(0f, 23.5f), Offset(0f, 26f), 1.3f)
                    }
                    ring(21f, Color.Black)
                    ring(18f, Color(0xff4b5457))
                    drawCircle(Brush.radialGradient(listOf(Color(0xff060717), Color(0xff132644),
                        Color(0xff516786), Color(0xff151721)), Offset.Zero, 17f), 17f, Offset.Zero)
                    ring(10f, Color(0xff08081b))
                    drawCircle(Color(0xb4b9f2ff), 4.6f, Offset(-6f, -7f))
                    drawCircle(Color(0xff8176bc), 2.4f, Offset(7f, 8f))
                }
            }
        }
    }
}

@Composable
internal fun ShutterDial(pressed: Boolean, enabled: Boolean, modifier: Modifier, video: Boolean = false) {
    Canvas(modifier.aspectRatio(1f)) {
        val r = size.minDimension / 2
        drawCircle(Color.Black.copy(alpha = .26f), r, center + Offset(0f, r * .036f))
        drawCircle(Brush.sweepGradient(steel, center), r)
        drawCircle(rubber, .973f * r)
        for (i in 0..71) rotate(i * 5f) {
            drawLine(if (i % 6 == 0) Color(0xffeadfce) else Color(0xff84827d),
                center + Offset(0f, r * if (i % 6 == 0) .82f else .88f),
                center + Offset(0f, r * .935f), r * .019f)
        }
        drawCircle(Brush.sweepGradient(steel, center), r * .78f)
        drawCircle(Color(0x80181816), r * .72f, style = Stroke(r * .012f))
        drawCircle(rubber, r * .67f)
        val top = when { !enabled -> Color(0xffb1a99e); pressed -> Color(0xffd34811)
            video -> Color(0xffff514c); else -> Color(0xffff8e4b) }
        val bottom = when { !enabled -> Color(0xff77716b); video -> Color(0xffac0f1a); else -> Color(0xffc33508) }
        val cap = if (pressed) .575f else .61f
        drawCircle(Brush.verticalGradient(listOf(top, lerp(top, bottom, .25f), bottom),
            r * .4f, r * 1.6f), cap * r)
        drawCircle(Color.White.copy(alpha = .46f), (cap - .012f) * r, style = Stroke(.018f * r))
        drawCircle(Color.Black.copy(alpha = .16f), (cap - .067f) * r, style = Stroke(.01f * r))
    }
}
