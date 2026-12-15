package io.github.zheshilimao.miuihomezq

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController

/**
 * 沉浸式骨架：内容延伸到状态栏 / 导航栏下面，再把系统栏的 inset 转成根视图 padding。
 * 设置页与「关于」页共用，避免两份相同的系统栏处理代码。
 */
internal object Immersive {
    fun apply(activity: Activity, root: View) {
        configure(activity)
        applyInsets(activity, root)
    }

    private fun configure(activity: Activity) {
        runCatching {
            val window = activity.window
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
            val night = (activity.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Api30.setup(window, night)
            } else {
                var flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                if (!night) {
                    flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                        View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                }
                window.decorView.systemUiVisibility = flags
            }
        }
    }

    private fun applyInsets(activity: Activity, root: View) {
        runCatching {
            root.setOnApplyWindowInsetsListener { view, insets ->
                val bars = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Api30.systemBars(insets)
                } else {
                    @Suppress("DEPRECATION")
                    intArrayOf(
                        insets.systemWindowInsetLeft,
                        insets.systemWindowInsetTop,
                        insets.systemWindowInsetRight,
                        insets.systemWindowInsetBottom,
                    )
                }
                view.setPadding(bars[0], bars[1], bars[2], bars[3])
                insets
            }
            root.requestApplyInsets()
        }
    }

    private object Api30 {
        fun setup(window: Window, night: Boolean) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.apply {
                val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                setSystemBarsAppearance(if (night) 0 else mask, mask)
            }
        }

        fun systemBars(insets: WindowInsets): IntArray {
            val bars = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
            )
            return intArrayOf(bars.left, bars.top, bars.right, bars.bottom)
        }
    }
}
