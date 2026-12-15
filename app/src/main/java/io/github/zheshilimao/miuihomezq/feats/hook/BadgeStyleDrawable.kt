package io.github.zheshilimao.miuihomezq.feats.hook

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable

/**
 * 替换 MIUI 桌面原生的双开角标。
 *
 * 桌面会把角标层的 bounds 直接设为整个图标矩形，所以这里拿到的是图标矩形。
 *
 * 新风格统一使用**白色玻璃材质**，只画图标左下圆角的一小段弧，不含文字/符号：
 * - [BadgeStyle.GLASS]：白色玻璃弧，弧带更宽、边缘更亮；
 * - [BadgeStyle.FROST]：清透磨砂弧，更细更透，只留一圈雾面白边。
 *
 * 所有双开应用共享同一段白色玻璃弧，本身就是稳定的“双开标识”，
 * 因此不再从图标取色，避免和普通图标混在一起认不出来。
 */
class BadgeStyleDrawable(private val source: Drawable?) : Drawable() {

    private val glassArc = GlassArcPainter()

    private var ownAlpha = 255

    override fun draw(canvas: Canvas) {
        val b = bounds
        val size = b.width().toFloat()
        if (size <= 0f || b.height() <= 0f) return

        when (BadgeStyle.style) {
            BadgeStyle.HIDDEN -> Unit
            BadgeStyle.GLASS -> glassArc.draw(
                canvas,
                b.left.toFloat(),
                b.top.toFloat(),
                b.right.toFloat(),
                b.bottom.toFloat(),
                frosted = false,
                alpha = ownAlpha,
            )
            BadgeStyle.FROST -> glassArc.draw(
                canvas,
                b.left.toFloat(),
                b.top.toFloat(),
                b.right.toFloat(),
                b.bottom.toFloat(),
                frosted = true,
                alpha = ownAlpha,
            )
            BadgeStyle.DIM -> drawSource(canvas, b, scale = 0.8f, alpha = DIM_ALPHA)
            else -> drawSource(canvas, b, scale = 1f, alpha = 255)
        }
    }

    private fun drawSource(canvas: Canvas, b: Rect, scale: Float, alpha: Int) {
        val src = source ?: return
        canvas.save()
        if (scale != 1f) {
            // 以左下角为锚点缩小，角标仍然贴着图标左下角
            canvas.scale(scale, scale, b.left.toFloat(), b.bottom.toFloat())
        }
        src.setBounds(b)
        src.alpha = alpha * ownAlpha / 255
        src.draw(canvas)
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {
        if (ownAlpha != alpha) {
            ownAlpha = alpha
            invalidateSelf()
        }
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        // 玻璃弧用固定白色，不跟随宿主传来的滤镜，避免被图标染色逻辑影响。
        invalidateSelf()
    }

    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun getIntrinsicWidth(): Int = source?.intrinsicWidth ?: -1

    override fun getIntrinsicHeight(): Int = source?.intrinsicHeight ?: -1

    override fun getConstantState(): ConstantState = State(source?.constantState)

    private class State(private val sourceState: ConstantState?) : ConstantState() {
        override fun newDrawable(): Drawable = BadgeStyleDrawable(sourceState?.newDrawable())

        override fun getChangingConfigurations(): Int = 0
    }

    private companion object {
        const val DIM_ALPHA = 0x5A
    }
}
