package io.github.zheshilimao.miuihomezq.feats.hook

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader

/**
 * 白色玻璃角弧的绘制器。
 *
 * 桌面端的 [BadgeStyleDrawable] 与设置页预览共用这一份实现，避免两处参数漂移。
 * 渐变按“位置 + 尺寸 + 磨砂开关”缓存，图标反复重绘时不会重复创建 Shader。
 */
class GlassArcPainter {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val clipPath = Path()
    private val rect = RectF()

    private var cacheValid = false
    private var cacheLeft = 0f
    private var cacheTop = 0f
    private var cacheRight = 0f
    private var cacheBottom = 0f
    private var cacheFrosted = false
    private var bloomShader: Shader? = null
    private var bandShader: Shader? = null

    /**
     * 只沿图标左下圆角画一段玻璃弧（约 86°），不会绕满整圈。
     * 圆心就是图标左下圆角的圆心，所以弧线与图标圆角完全贴合。
     */
    fun draw(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        frosted: Boolean,
        alpha: Int = 255,
    ) {
        val size = minOf(right - left, bottom - top)
        if (size <= 0f) return

        paint.alpha = alpha.coerceIn(0, 255)

        val radius = size * ICON_CORNER_RATIO
        val cx = left + radius
        val cy = bottom - radius
        val band = size * if (frosted) FROST_BAND_RATIO else GLASS_BAND_RATIO
        val inner = (radius - band).coerceAtLeast(radius * 0.4f)

        ensureShaders(left, top, right, bottom, size, cx, cy, radius, inner, frosted)

        canvas.save()
        clipPath.reset()
        rect.set(left, top, right, bottom)
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(clipPath)

        // 1. 角落一小团柔光，让玻璃有“透出来”的感觉
        val bloom = size * BLOOM_RATIO
        paint.style = Paint.Style.FILL
        paint.shader = bloomShader
        canvas.drawCircle(left, bottom, bloom, paint)

        // 2. 沿圆角的玻璃弧带：内侧透、靠近边缘更亮
        path.reset()
        rect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        path.addArc(rect, ARC_START, ARC_SWEEP)
        rect.set(cx - inner, cy - inner, cx + inner, cy + inner)
        path.arcTo(rect, ARC_START + ARC_SWEEP, -ARC_SWEEP, false)
        path.close()
        paint.shader = bandShader
        canvas.drawPath(path, paint)
        paint.shader = null

        // 3. 深色打底弧：白图标上也能看清轮廓
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        val baseWidth = size * if (frosted) FROST_BASE_WIDTH else GLASS_BASE_WIDTH
        paint.strokeWidth = baseWidth
        paint.color = Color.argb(0x24, 0x00, 0x00, 0x00)
        val baseRadius = radius - baseWidth * 0.5f
        rect.set(cx - baseRadius, cy - baseRadius, cx + baseRadius, cy + baseRadius)
        canvas.drawArc(rect, ARC_START, ARC_SWEEP, false, paint)

        // 4. 亮白玻璃弧
        val whiteWidth = size * if (frosted) FROST_WHITE_WIDTH else GLASS_WHITE_WIDTH
        paint.strokeWidth = whiteWidth
        paint.color = Color.argb(if (frosted) 0x9C else 0xEE, 255, 255, 255)
        val whiteRadius = radius - whiteWidth * 0.55f
        rect.set(cx - whiteRadius, cy - whiteRadius, cx + whiteRadius, cy + whiteRadius)
        canvas.drawArc(rect, ARC_START, ARC_SWEEP, false, paint)

        // 5. 内侧一小段更柔的高光，增加玻璃层次
        if (!frosted) {
            paint.strokeWidth = size * 0.01f
            paint.color = Color.argb(0x5A, 255, 255, 255)
            val hiRadius = inner + band * 0.3f
            rect.set(cx - hiRadius, cy - hiRadius, cx + hiRadius, cy + hiRadius)
            canvas.drawArc(rect, ARC_START + 14f, ARC_SWEEP - 28f, false, paint)
        }

        paint.strokeCap = Paint.Cap.BUTT
        paint.alpha = 255
        canvas.restore()
    }

    private fun ensureShaders(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        size: Float,
        cx: Float,
        cy: Float,
        radius: Float,
        inner: Float,
        frosted: Boolean,
    ) {
        if (cacheValid &&
            cacheLeft == left && cacheTop == top && cacheRight == right &&
            cacheBottom == bottom && cacheFrosted == frosted
        ) {
            return
        }
        cacheValid = true
        cacheLeft = left
        cacheTop = top
        cacheRight = right
        cacheBottom = bottom
        cacheFrosted = frosted

        bloomShader = RadialGradient(
            left,
            bottom,
            size * BLOOM_RATIO,
            intArrayOf(
                Color.argb(if (frosted) 0x1C else 0x2E, 255, 255, 255),
                Color.argb(0x00, 255, 255, 255),
            ),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        bandShader = RadialGradient(
            cx,
            cy,
            radius,
            intArrayOf(
                Color.argb(if (frosted) 0x12 else 0x20, 255, 255, 255),
                Color.argb(if (frosted) 0x34 else 0x62, 255, 255, 255),
            ),
            floatArrayOf((inner / radius).coerceIn(0f, 1f), 1f),
            Shader.TileMode.CLAMP,
        )
    }

    private companion object {
        /** 图标圆角约占边长，弧线的圆心与半径都由它决定 */
        const val ICON_CORNER_RATIO = 0.235f

        /** 弧带宽度占图标边长 */
        const val GLASS_BAND_RATIO = 0.115f
        const val FROST_BAND_RATIO = 0.075f

        /** 弧线角度：只覆盖左下圆角，不绕满整圈 */
        const val ARC_START = 92f
        const val ARC_SWEEP = 86f

        const val BLOOM_RATIO = 0.42f
        const val GLASS_BASE_WIDTH = 0.052f
        const val FROST_BASE_WIDTH = 0.040f
        const val GLASS_WHITE_WIDTH = 0.024f
        const val FROST_WHITE_WIDTH = 0.016f
    }
}
