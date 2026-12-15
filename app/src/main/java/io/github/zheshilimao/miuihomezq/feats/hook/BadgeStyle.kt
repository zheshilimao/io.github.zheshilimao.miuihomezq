package io.github.zheshilimao.miuihomezq.feats.hook

import android.content.SharedPreferences
import android.os.UserHandle
import io.github.zheshilimao.miuihomezq.ModuleSettings

/**
 * 运行在桌面进程里的样式状态。
 *
 * 角标由桌面在图标加载时创建、但每帧单独绘制（不进 LayerAdaptiveIconDrawable 的位图缓存），
 * 所以这里用 @Volatile 保存当前样式，绘制时实时读取，切换设置后无需重启桌面。
 */
object BadgeStyle {
    const val ORIGINAL = 0
    const val HIDDEN = 1
    const val GLASS = 2
    const val FROST = 3
    const val DIM = 4

    @Volatile
    var enabled: Boolean = true
        private set

    @Volatile
    var style: Int = GLASS
        private set

    @Volatile
    var dualOnly: Boolean = true
        private set

    fun load(prefs: SharedPreferences?) {
        if (prefs == null) return
        enabled = ModuleSettings.isEnabled(prefs)
        style = toStyle(ModuleSettings.getMode(prefs))
        dualOnly = ModuleSettings.isDualOnly(prefs)
    }

    fun update(enabled: Boolean, mode: String?, dualOnly: Boolean) {
        this.enabled = enabled
        if (mode != null) style = toStyle(mode)
        this.dualOnly = dualOnly
    }

    fun shouldAffect(user: UserHandle?): Boolean {
        if (!enabled || style == ORIGINAL) return false
        if (!dualOnly) return true
        // getIdentifier() 不在公开 SDK 里；UserHandle.hashCode() 就是 userId（AOSP 实现）
        return user?.hashCode() == ModuleSettings.DUAL_USER_ID
    }

    fun toStyle(mode: String?): Int = when (mode) {
        ModuleSettings.MODE_HIDDEN -> HIDDEN
        ModuleSettings.MODE_GLASS -> GLASS
        ModuleSettings.MODE_FROST -> FROST
        ModuleSettings.MODE_DIM -> DIM
        ModuleSettings.MODE_ORIGINAL -> ORIGINAL
        else -> GLASS
    }
}
