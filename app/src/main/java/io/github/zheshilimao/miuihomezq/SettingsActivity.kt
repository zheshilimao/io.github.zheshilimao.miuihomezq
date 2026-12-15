package io.github.zheshilimao.miuihomezq

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import io.github.zheshilimao.miuihomezq.feats.hook.DesktopFeatures

/**
 * 设置页。
 *
 * 布局规则：
 * - 顶部标题区：大标题 + 一行灰色副标题
 * - 状态卡：左侧圆形状态图标、中间状态与版本行、右侧 API 徽标
 * - 浅灰页面背景，白色圆角卡片垂直堆叠，统一内边距
 * - 文字分主 / 次 / 辅助三级，强调色用于可交互控件
 */
class SettingsActivity : Activity() {

    private lateinit var root: FrameLayout

    private lateinit var statusCard: LinearLayout
    private lateinit var statusCircle: FrameLayout
    private lateinit var statusIcon: ImageView
    private lateinit var statusTitle: TextView
    private lateinit var statusDetail: TextView
    private lateinit var apiBadge: TextView

    private lateinit var enabledSwitch: Switch
    private val modeRows = mutableListOf<ModeRow>()
    private val featureSwitches = mutableListOf<Pair<String, Switch>>()

    private var binding = false

    private val prefs by lazy {
        getSharedPreferences(ModuleSettings.PREFS_NAME, MODE_PRIVATE)
    }

    private val serviceStateListener: (Boolean) -> Unit = {
        runOnUiThread { refreshStatus() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildPage())
        Immersive.apply(this, root)
        refresh()
        RemoteSettingsSync.requestPush()
    }

    override fun onStart() {
        super.onStart()
        RemoteSettingsSync.addServiceStateListener(serviceStateListener)
        refresh()
    }

    override fun onStop() {
        RemoteSettingsSync.removeServiceStateListener(serviceStateListener)
        super.onStop()
    }

    // ── 页面骨架 ─────────────────────────────────────────────────────────────

    private fun buildPage(): View {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(10f), dp(16f), dp(8f))
        }

        content.addView(buildHeader())
        content.addView(
            buildStatusCard(),
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(12f) },
        )

        content.addView(sectionTitle(R.string.section_style))
        content.addView(buildStyleCard())

        val drawerCard = buildDrawerCard()
        content.addView(
            collapsibleSectionTitle(R.string.section_drawer) { expanded ->
                drawerCard.visibility = if (expanded) View.VISIBLE else View.GONE
            },
        )
        content.addView(drawerCard)
        drawerCard.visibility = View.GONE

        content.addView(sectionTitle(R.string.section_other))
        content.addView(buildOtherCard())

        content.addView(
            buildAboutEntry(),
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(10f) },
        )

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            addView(content)
        }

        root = FrameLayout(this).apply {
            setBackgroundColor(getColor(R.color.db_surface))
            addView(
                scroll,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }
        return root
    }

    private fun buildHeader(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(4f), dp(2f), dp(4f), 0)
        addView(
            TextView(this@SettingsActivity).apply {
                text = getString(R.string.app_name)
                textSize = 26f
                setTextColor(getColor(R.color.db_text_primary))
                setTypeface(Typeface.DEFAULT_BOLD)
            },
        )
        addView(
            TextView(this@SettingsActivity).apply {
                text = getString(R.string.app_subtitle)
                textSize = 12f
                setTextColor(getColor(R.color.db_text_secondary))
                setPadding(0, dp(2f), 0, 0)
            },
        )
    }

    // ── 状态卡 ───────────────────────────────────────────────────────────────

    private fun buildStatusCard(): View = LinearLayout(this).apply {
        statusCard = this
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = rounded(getColor(R.color.db_bad_bg), dp(20f))
        setPadding(dp(16f), dp(10f), dp(16f), dp(10f))

        statusCircle = FrameLayout(this@SettingsActivity).apply {
            background = oval(getColor(R.color.db_bad))
        }
        statusIcon = ImageView(this@SettingsActivity).apply {
            setImageResource(R.drawable.ic_status_alert)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
        }
        statusCircle.addView(
            statusIcon,
            FrameLayout.LayoutParams(dp(22f), dp(22f), Gravity.CENTER),
        )
        addView(statusCircle, LinearLayout.LayoutParams(dp(40f), dp(40f)))

        val texts = LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.VERTICAL
        }
        statusTitle = TextView(this@SettingsActivity).apply {
            text = getString(R.string.status_disconnected)
            textSize = 20f
            setTextColor(getColor(R.color.db_text_primary))
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        statusDetail = TextView(this@SettingsActivity).apply {
            text = getString(R.string.status_detail_disconnected)
            textSize = 12f
            setTextColor(getColor(R.color.db_text_secondary))
            setPadding(0, dp(2f), 0, 0)
        }
        texts.addView(statusTitle)
        texts.addView(statusDetail)
        addView(
            texts,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12f)
            },
        )

        apiBadge = TextView(this@SettingsActivity).apply {
            text = getString(R.string.api_none)
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(dp(10f), dp(5f), dp(10f), dp(5f))
            background = rounded(getColor(R.color.db_badge_bad), dp(8f))
        }
        addView(apiBadge)
    }

    // ── 角标样式 ─────────────────────────────────────────────────────────────

    private fun buildStyleCard(): LinearLayout = card().apply {
        enabledSwitch = switchRow(
            this,
            title = getString(R.string.enable_title),
            summary = getString(R.string.enable_summary),
            checked = ModuleSettings.isEnabled(prefs),
        ) { checked ->
            write { it.putBoolean(ModuleSettings.KEY_ENABLED, checked) }
        }
        addView(divider())

        modeRows.clear()
        val entries = listOf(
            Triple(ModuleSettings.MODE_HIDDEN, R.string.mode_hidden_title, R.string.mode_hidden_summary),
            Triple(ModuleSettings.MODE_GLASS, R.string.mode_glass_title, R.string.mode_glass_summary),
            Triple(ModuleSettings.MODE_FROST, R.string.mode_frost_title, R.string.mode_frost_summary),
            Triple(ModuleSettings.MODE_DIM, R.string.mode_dim_title, R.string.mode_dim_summary),
        )
        entries.forEachIndexed { index, (mode, titleRes, summaryRes) ->
            if (index > 0) addView(divider())
            addView(buildModeRow(mode, getString(titleRes), getString(summaryRes)))
        }
    }

    private fun buildModeRow(mode: String, title: String, summary: String): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16f), dp(6f), dp(16f), dp(6f))
            minimumHeight = dp(48f)
            isClickable = true
            isFocusable = true
            background = selectableBackground()
        }

        val radio = RadioButton(this).apply {
            isClickable = false
            isFocusable = false
            buttonTintList = ColorStateList(
                arrayOf(
                    intArrayOf(android.R.attr.state_checked),
                    intArrayOf(),
                ),
                intArrayOf(
                    getColor(R.color.db_accent),
                    getColor(R.color.db_radio_track),
                ),
            )
        }
        row.addView(radio)

        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(
            TextView(this).apply {
                text = title
                textSize = 15f
                setTextColor(getColor(R.color.db_text_primary))
                setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            },
        )
        texts.addView(
            TextView(this).apply {
                text = summary
                textSize = 11.5f
                setTextColor(getColor(R.color.db_text_secondary))
                setPadding(0, dp(2f), 0, 0)
            },
        )
        row.addView(
            texts,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10f)
            },
        )

        row.setOnClickListener {
            if (!ModuleSettings.isEnabled(prefs)) return@setOnClickListener
            write { it.putString(ModuleSettings.KEY_MODE, mode) }
            toast(getString(R.string.mode_toast, title))
        }

        modeRows += ModeRow(mode, radio, row)
        return row
    }

    // ── 抽屉 / 其他 ───────────────────────────────────────────────────────────

    private fun buildDrawerCard(): LinearLayout = card().apply {
        addFeatureSwitch(
            this,
            ModuleSettings.KEY_DRAWER_ALL,
            R.string.drawer_all_title,
            R.string.drawer_all_summary,
        )
        addView(divider())
        addFeatureSwitch(
            this,
            ModuleSettings.KEY_DRAWER_EDITOR,
            R.string.drawer_editor_title,
            R.string.drawer_editor_summary,
        )
        addView(divider())
        addFeatureSwitch(
            this,
            ModuleSettings.KEY_DRAWER_PINYIN,
            R.string.drawer_pinyin_title,
            R.string.drawer_pinyin_summary,
        )
        addView(divider())
        addFeatureSwitch(
            this,
            ModuleSettings.KEY_DRAWER_SEARCH_PINYIN_INITIAL,
            R.string.drawer_search_pinyin_title,
            R.string.drawer_search_pinyin_summary,
        )
    }

    private fun buildOtherCard(): LinearLayout = card().apply {
        addFeatureSwitch(
            this,
            ModuleSettings.KEY_DISABLE_PRESTART,
            R.string.prestart_title,
            R.string.prestart_summary,
        )
        addView(divider())
        addView(
            actionRow(
                getString(R.string.shortcut_manage_title),
                getString(R.string.shortcut_manage_summary),
            ) { openShortcutManager() },
        )
    }

    private fun addFeatureSwitch(
        parent: LinearLayout,
        key: String,
        titleRes: Int,
        summaryRes: Int,
    ) {
        val toggle = switchRow(
            parent,
            title = getString(titleRes),
            summary = getString(summaryRes),
            checked = prefs.getBoolean(key, false),
        ) { checked -> write { it.putBoolean(key, checked) } }
        featureSwitches += key to toggle
    }

    private fun actionRow(title: String, summary: String, onClick: () -> Unit): View {
        val arrow = TextView(this).apply {
            text = "›"
            textSize = 22f
            setTextColor(getColor(R.color.db_text_secondary))
        }
        return row(title, summary, arrow).apply {
            isClickable = true
            isFocusable = true
            background = selectableBackground()
            setOnClickListener { onClick() }
        }
    }

    private fun openShortcutManager() {
        runCatching {
            startActivity(
                Intent().apply {
                    component = ComponentName(
                        ModuleSettings.HOST_PACKAGE,
                        "com.miui.home.settings.AllHideAppActivity",
                    )
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }.onFailure {
            toast(getString(R.string.shortcut_manage_failed))
        }
    }

    // ── 关于入口 ─────────────────────────────────────────────────────────────

    private fun buildAboutEntry(): LinearLayout = card().apply {
        addView(
            actionRow(
                getString(R.string.section_about),
                getString(R.string.about_entry_summary),
            ) { openAbout() },
        )
    }

    private fun openAbout() {
        runCatching { startActivity(Intent(this, AboutActivity::class.java)) }
    }

    // ── 状态刷新 ─────────────────────────────────────────────────────────────

    private fun refresh() {
        val enabled = ModuleSettings.isEnabled(prefs)
        val mode = ModuleSettings.getMode(prefs)

        binding = true
        try {
            enabledSwitch.isChecked = enabled
            modeRows.forEach { row ->
                row.radio.isChecked = row.mode == mode
                row.container.isEnabled = enabled
                row.container.alpha = if (enabled) 1f else 0.4f
            }
            featureSwitches.forEach { (key, toggle) ->
                toggle.isChecked = prefs.getBoolean(key, false)
            }
        } finally {
            binding = false
        }

        refreshStatus()
    }

    private fun refreshStatus() {
        if (!::statusTitle.isInitialized) return
        val connected = RemoteSettingsSync.isServiceBound
        val api = if (connected) RemoteSettingsSync.apiVersion else 0

        statusTitle.text = getString(
            if (connected) R.string.status_connected else R.string.status_disconnected,
        )
        statusDetail.text = if (connected) {
            listOf(
                RemoteSettingsSync.frameworkName,
                RemoteSettingsSync.frameworkVersion,
                "v${BuildConfig.VERSION_NAME}",
            )
                .filter { it.isNotBlank() }
                .joinToString(" · ")
                .ifBlank { getString(R.string.status_detail_connected) }
        } else {
            getString(R.string.status_detail_disconnected)
        }

        statusCard.background = rounded(
            getColor(if (connected) R.color.db_ok_bg else R.color.db_bad_bg),
            dp(20f),
        )
        statusCircle.background = oval(getColor(if (connected) R.color.db_ok else R.color.db_bad))
        statusIcon.setImageResource(
            if (connected) R.drawable.ic_status_check else R.drawable.ic_status_alert,
        )
        apiBadge.text = if (api > 0) {
            getString(R.string.api_format, api)
        } else {
            getString(R.string.api_none)
        }
        apiBadge.background = rounded(
            getColor(if (connected) R.color.db_badge_ok else R.color.db_badge_bad),
            dp(8f),
        )
        apiBadge.setTextColor(Color.WHITE)
    }

    // ── 通用控件 ─────────────────────────────────────────────────────────────

    private fun sectionTitle(res: Int): TextView = TextView(this).apply {
        text = getString(res)
        textSize = 12.5f
        letterSpacing = 0.04f
        setTextColor(getColor(R.color.db_text_secondary))
        setTypeface(Typeface.DEFAULT_BOLD)
        setPadding(dp(6f), dp(10f), dp(6f), dp(4f))
    }

    /** 可折叠分区的标题：标题后紧跟一个小三角，点击整行展开 / 收起。 */
    private fun collapsibleSectionTitle(res: Int, onToggle: (Boolean) -> Unit): View {
        val title = sectionTitle(res)
        var expanded = false

        fun render() {
            val text = SpannableStringBuilder(getString(res))
            text.append(" ")
            val start = text.length
            text.append(if (expanded) "▼" else "▶")
            text.setSpan(
                RelativeSizeSpan(0.6f),
                start,
                text.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            title.setText(text, TextView.BufferType.SPANNABLE)
        }

        render()
        return title.apply {
            isClickable = true
            isFocusable = true
            background = selectableBackground()
            setOnClickListener {
                expanded = !expanded
                render()
                onToggle(expanded)
            }
        }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(getColor(R.color.db_card), dp(20f))
        elevation = dp(1f).toFloat()
        setPadding(0, dp(2f), 0, dp(2f))
    }

    private fun switchRow(
        parent: LinearLayout,
        title: String,
        summary: String,
        checked: Boolean,
        onChange: (Boolean) -> Unit,
    ): Switch {
        val toggle = Switch(this).apply {
            isChecked = checked
            splitTrack = false
            thumbTintList = ColorStateList.valueOf(getColor(R.color.db_switch_thumb))
            trackTintList = ColorStateList(
                arrayOf(
                    intArrayOf(android.R.attr.state_checked),
                    intArrayOf(),
                ),
                intArrayOf(
                    getColor(R.color.db_accent),
                    getColor(R.color.db_switch_track_off),
                ),
            )
            setOnCheckedChangeListener { _, isChecked ->
                if (!binding) onChange(isChecked)
            }
        }

        val container = row(title, summary, toggle).apply {
            isClickable = true
            isFocusable = true
            background = selectableBackground()
            setOnClickListener { if (toggle.isEnabled) toggle.toggle() }
        }
        parent.addView(container)
        return toggle
    }

    private fun row(title: String, summary: String?, control: View): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16f), dp(8f), dp(16f), dp(8f))
            minimumHeight = dp(50f)
        }

        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(
            TextView(this).apply {
                text = title
                textSize = 15f
                setTextColor(getColor(R.color.db_text_primary))
                setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            },
        )
        if (summary != null) {
            texts.addView(
                TextView(this).apply {
                    text = summary
                    textSize = 11.5f
                    setTextColor(getColor(R.color.db_text_secondary))
                    setPadding(0, dp(2f), 0, 0)
                },
            )
        }
        container.addView(
            texts,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        container.addView(
            control,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { marginStart = dp(10f) },
        )
        return container
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(getColor(R.color.db_divider))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(0.7f).coerceAtLeast(1),
        ).apply { setMargins(dp(16f), 0, dp(16f), 0) }
    }

    // ── 写入设置 ─────────────────────────────────────────────────────────────

    private fun write(block: (SharedPreferences.Editor) -> Unit) {
        val editor = prefs.edit()
        block(editor)
        editor.apply()

        val enabled = ModuleSettings.isEnabled(prefs)
        val mode = ModuleSettings.getMode(prefs)
        val dualOnly = ModuleSettings.isDualOnly(prefs)

        RemoteSettingsSync.requestPush()
        RemoteSettingsSync.broadcastApply(
            this,
            enabled,
            mode,
            dualOnly,
            DesktopFeatures.snapshot(prefs),
        )
        refresh()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private data class ModeRow(
        val mode: String,
        val radio: RadioButton,
        val container: View,
    )

    // ── 工具方法 ─────────────────────────────────────────────────────────────

    private fun rounded(color: Int, radius: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun oval(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun selectableBackground(): Drawable? {
        val value = TypedValue()
        return if (theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)) {
            getDrawable(value.resourceId)
        } else {
            null
        }
    }

    private fun dp(value: Float): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

}
