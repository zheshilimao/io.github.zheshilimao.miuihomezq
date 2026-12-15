package io.github.zheshilimao.miuihomezq

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * 「关于」二级页，版式对齐 BiliRoamingX 的 About 模板：
 * 版本信息（只读）+ 鸣谢（可点击跳转）。由设置页的「关于」卡片进入。
 */
class AboutActivity : Activity() {

    private lateinit var root: FrameLayout

    private companion object {
        private const val PROJECT_URL =
            "https://github.com/zheshilimao/io.github.zheshilimao.miuihomezq"
        private const val DONATE_URL = "$PROJECT_URL#打赏"

        private const val HYPERCEILER_URL = "https://github.com/ReChronoRain/HyperCeiler"
        private const val LSPOSED_URL = "https://github.com/LSPosed/LSPosed"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = buildPage()
        setContentView(root)
        Immersive.apply(this, root)
    }

    // ── 页面骨架 ─────────────────────────────────────────────────────────────

    private fun buildPage(): FrameLayout {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(8f), dp(16f), dp(20f))
        }

        content.addView(buildHeader())
        content.addView(sectionTitle(R.string.about_section_version))
        content.addView(buildVersionCard())

        content.addView(sectionTitle(R.string.about_section_credits))
        content.addView(buildCreditsCard())

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            clipToPadding = false
            addView(content)
        }

        return FrameLayout(this).apply {
            setBackgroundColor(getColor(R.color.db_surface))
            addView(
                scroll,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }
    }

    private fun buildHeader(): View {
        val arrow = TextView(this).apply {
            text = "‹"
            textSize = 24f
            setTextColor(getColor(R.color.db_text_secondary))
            gravity = Gravity.CENTER
            contentDescription = getString(R.string.about_back)
            setPadding(dp(10f), dp(2f), dp(10f), dp(2f))
            isClickable = true
            isFocusable = true
            setOnClickListener { finish() }
        }
        val title = TextView(this).apply {
            text = getString(R.string.section_about)
            textSize = 28f
            setTextColor(getColor(R.color.db_text_primary))
            setTypeface(Typeface.DEFAULT_BOLD)
            gravity = Gravity.CENTER
        }
        return FrameLayout(this).apply {
            setPadding(dp(4f), dp(6f), dp(4f), dp(4f))
            addView(
                title,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { gravity = Gravity.CENTER_HORIZONTAL },
            )
            addView(
                arrow,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL },
            )
        }
    }

    // ── 版本 ─────────────────────────────────────────────────────────────────

    private fun buildVersionCard(): LinearLayout = card().apply {
        addView(
            infoRow(
                getString(R.string.about_version_label),
                "${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
            ),
        )
        addView(divider())
        addView(
            infoRow(
                getString(R.string.about_host_label),
                getString(R.string.about_host_value),
            ),
        )
        addView(divider())
        addView(
            infoRow(
                getString(R.string.about_adapted_label),
                getString(R.string.about_adapted_value),
            ),
        )
        addView(divider())
        addView(
            linkRow(
                getString(R.string.about_project_title),
                getString(R.string.about_project_summary),
                PROJECT_URL,
            ),
        )
        addView(divider())
        addView(
            linkRow(
                getString(R.string.about_donate_title),
                getString(R.string.about_donate_summary),
                DONATE_URL,
            ),
        )
    }

    // ── 鸣谢 ─────────────────────────────────────────────────────────────────

    private fun buildCreditsCard(): LinearLayout = card().apply {
        addView(
            linkRow(
                "HyperCeiler",
                getString(R.string.about_credit_hyperceiler_summary),
                HYPERCEILER_URL,
            ),
        )
        addView(divider())
        addView(
            linkRow(
                "LSPosed",
                getString(R.string.about_credit_lsposed_summary),
                LSPOSED_URL,
            ),
        )
    }

    private fun linkRow(title: String, summary: String, url: String): View {
        val arrow = TextView(this).apply {
            text = "›"
            textSize = 22f
            setTextColor(getColor(R.color.db_text_secondary))
        }
        return row(title, summary, arrow).apply {
            isClickable = true
            isFocusable = true
            background = selectableBackground()
            setOnClickListener { openLink(url) }
        }
    }

    private fun openLink(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { toast(getString(R.string.about_link_failed)) }
    }

    // ── 通用控件 ─────────────────────────────────────────────────────────────

    private fun sectionTitle(res: Int): TextView = TextView(this).apply {
        text = getString(res)
        textSize = 12.5f
        letterSpacing = 0.04f
        setTextColor(getColor(R.color.db_text_secondary))
        setTypeface(Typeface.DEFAULT_BOLD)
        setPadding(dp(6f), dp(14f), dp(6f), dp(6f))
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(getColor(R.color.db_card), dp(20f))
        elevation = dp(1f).toFloat()
        setPadding(0, dp(2f), 0, dp(2f))
    }

    private fun row(title: String, summary: String?, control: View): LinearLayout {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            minimumHeight = dp(58f)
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

    private fun infoRow(title: String, value: String): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
        addView(
            TextView(this@AboutActivity).apply {
                text = title
                textSize = 12f
                setTextColor(getColor(R.color.db_text_secondary))
            },
        )
        addView(
            TextView(this@AboutActivity).apply {
                text = value
                textSize = 13f
                setTextColor(getColor(R.color.db_text_primary))
                setPadding(0, dp(2f), 0, 0)
            },
        )
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(getColor(R.color.db_divider))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(0.7f).coerceAtLeast(1),
        ).apply { setMargins(dp(16f), 0, dp(16f), 0) }
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(color)
        cornerRadius = radius.toFloat()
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

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
