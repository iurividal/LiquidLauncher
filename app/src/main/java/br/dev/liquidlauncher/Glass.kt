package br.dev.liquidlauncher

import android.graphics.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

class Wallpaper(val sharp: Bitmap, val blurred: Bitmap)

val LocalWallpaper = staticCompositionLocalOf<Wallpaper> { error("sem wallpaper") }

fun createWallpaper(w: Int, h: Int): Wallpaper {
    val sharp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(sharp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
        0xFF0B1D51.toInt(), 0xFF3A0CA3.toInt(), Shader.TileMode.CLAMP)
    canvas.drawPaint(paint)
    fun blob(x: Float, y: Float, r: Float, color: Int) {
        paint.shader = RadialGradient(w * x, h * y, w * r, color, color and 0x00FFFFFF, Shader.TileMode.CLAMP)
        canvas.drawCircle(w * x, h * y, w * r, paint)
    }
    blob(0.1f, 0.2f, 0.8f, 0xFF00C2FF.toInt())
    blob(0.95f, 0.45f, 0.7f, 0xFFFF3D9A.toInt())
    blob(0.2f, 0.85f, 0.75f, 0xFFFF9E2C.toInt())
    blob(0.8f, 0.95f, 0.6f, 0xFF7B2FF7.toInt())

    // desfoque barato: reduz em etapas e amplia com filtro
    var small = sharp
    repeat(4) { small = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true) }
    return Wallpaper(sharp, Bitmap.createScaledBitmap(small, w, h, true))
}

private const val GLASS = """
uniform shader background;
uniform float2 size;
uniform float2 origin;
uniform float radius;
uniform float bezel;

float sdf(float2 p) {
    float2 q = abs(p) - size * 0.5 + radius;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

half4 main(float2 xy) {
    float2 p = xy - size * 0.5;
    float d = sdf(p);
    if (d > 1.0) return half4(0.0);

    float2 n = normalize(float2(
        sdf(p + float2(1.0, 0.0)) - sdf(p - float2(1.0, 0.0)),
        sdf(p + float2(0.0, 1.0)) - sdf(p - float2(0.0, 1.0))) + 0.0001);

    // refração: entorta o fundo perto da borda, com leve aberração cromática
    float t = clamp(1.0 + d / bezel, 0.0, 1.0);
    float2 shift = -n * t * t * bezel * 1.4;
    float2 uv = origin + xy + shift;
    half3 c = half3(
        background.eval(uv + shift * 0.08).r,
        background.eval(uv).g,
        background.eval(uv - shift * 0.08).b);

    c = mix(c, half3(1.0), 0.14);
    float rim = smoothstep(-3.0, 0.0, d);
    float light = pow(abs(dot(n, normalize(float2(-0.6, -0.8)))), 3.0);
    c += rim * (0.15 + 0.65 * light);

    float a = 1.0 - smoothstep(-0.5, 0.5, d);
    return half4(c * a, a);
}
"""

@Composable
fun Glass(
    modifier: Modifier = Modifier,
    corner: Dp = 32.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val wallpaper = LocalWallpaper.current
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val shader = remember(wallpaper) {
        RuntimeShader(GLASS).apply {
            setInputShader("background",
                BitmapShader(wallpaper.blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
        }
    }
    val paint = remember(shader) { Paint().apply { this.shader = shader } }

    Box(
        modifier
            .onGloballyPositioned { origin = it.positionInRoot() }
            .drawBehind {
                val radius = with(density) { corner.toPx() }.coerceAtMost(size.minDimension / 2)
                shader.setFloatUniform("size", size.width, size.height)
                shader.setFloatUniform("origin", origin.x, origin.y)
                shader.setFloatUniform("radius", radius)
                shader.setFloatUniform("bezel", with(density) { 20.dp.toPx() })
                drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) }
            },
        content = content
    )
}
