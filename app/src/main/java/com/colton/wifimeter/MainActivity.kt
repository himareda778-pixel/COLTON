package com.colton.wifimeter

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : AppCompatActivity() {
    companion object { /** يحفظ مكدس الشاشات عبر إعادة إنشاء النشاط (تبديل الوضع/السمة) داخل نفس العملية */ private var keptStacks: List<List<Screen>>? = null }
    private val stacks = List(4) { ArrayList<Screen>() }
    private var tab = 0
    private lateinit var content: FrameLayout
    private lateinit var title: TextView
    private lateinit var back: TextView
    private lateinit var menuBtn: TextView
    private lateinit var root: FrameLayout
    private lateinit var navView: BottomNavigationView
    private lateinit var p: Theme.P

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        T.load(this)
        p = Theme.current(this)
        window.statusBarColor = p.bgTop; window.navigationBarColor = p.bgBottom
        if (Theme.isLight(p)) { var f = window.decorView.systemUiVisibility or android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR; if (android.os.Build.VERSION.SDK_INT >= 26) f = f or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR; window.decorView.systemUiVisibility = f }
        val kept = keptStacks
        if (savedInstanceState != null && kept != null && kept.size == 4 && kept.all { it.isNotEmpty() }) kept.forEachIndexed { i, l -> stacks[i].addAll(l) }
        else { stacks[0].add(HomeScreen()); stacks[1].add(UsageScreen()); stacks[2].add(SpeedScreen()); stacks[3].add(SettingsScreen()) }
        tab = savedInstanceState?.getInt("tab") ?: 0

        root = FrameLayout(this).apply { background = Theme.background(p); layoutDirection = Lang.dir() }
        root.addView(BubblesView(this, p, Theme.animations(this)), ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        if (p.family == "vice") root.addView(android.widget.ImageView(this).apply { setImageResource(R.drawable.bg_palms); alpha = 0.16f; scaleType = android.widget.ImageView.ScaleType.CENTER_CROP }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; fitsSystemWindows = true }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; layoutDirection = Lang.dir(); setPadding(dp(8), dp(6), dp(8), dp(6)) }
        back = text("›", 30f, Theme.accentText(p), true, Gravity.CENTER).apply { setOnClickListener { pop() }; pressable(); contentDescription = T.back }
        menuBtn = text("☰", 26f, Theme.accentText(p), true, Gravity.CENTER).apply { contentDescription = T.themesMenu; pressable(); setOnClickListener { openMenu() } }
        bar.addView(menuBtn, LinearLayout.LayoutParams(dp(48), dp(48)))
        bar.addView(back, LinearLayout.LayoutParams(dp(48), dp(48)))
        title = text("", 20f, p.text, true)
        bar.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        // زر تبديل لغة الواجهة بين العربية والإنجليزية
        bar.addView(text(if (T.en) "ع" else "EN", 15f, Theme.accentText(p), true, Gravity.CENTER).apply {
            contentDescription = if (T.en) T.toArabic else T.toEnglish
            pressable(); setOnClickListener { Lang.setEn(this@MainActivity, !T.en); recreate() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        val dk = Theme.isDarkMode(this)
        bar.addView(text(if (dk) "☀" else "☾", 24f, Theme.accentText(p), true, Gravity.CENTER).apply {
            contentDescription = if (dk) T.toLight else T.toDark
            pressable(); setOnClickListener { Theme.setDarkMode(this@MainActivity, !dk); recreate() }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        col.addView(bar)
        content = FrameLayout(this)
        col.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        navView = BottomNavigationView(this).apply {
            setBackgroundColor(Theme.withAlpha(p.bgTop, 0xEE)); itemIconTintList = tint(); itemTextColor = tint()
            labelVisibilityMode = com.google.android.material.navigation.NavigationBarView.LABEL_VISIBILITY_LABELED
            menu.add(0, 0, 0, T.home).setIcon(R.drawable.ic_nav_home)
            menu.add(0, 1, 1, T.usage).setIcon(R.drawable.ic_nav_usage)
            menu.add(0, 2, 2, T.speed).setIcon(R.drawable.ic_nav_speed)
            menu.add(0, 3, 3, T.settings).setIcon(R.drawable.ic_nav_settings)
            setItemTextAppearanceActive(R.style.NavText); setItemTextAppearanceInactive(R.style.NavText)
            itemActiveIndicatorColor = ColorStateList.valueOf(Theme.withAlpha(p.accent, 60))
            setOnItemSelectedListener { switchTab(it.itemId); true }
        }
        col.addView(navView)
        root.addView(col, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (stacks[tab].size > 1) pop() else if (tab != 0) selectTab(0) else finish() }
        })
        navView.selectedItemId = tab
        show()
    }

    private fun tint() = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Theme.legible(Theme.accentText(p), p, p.bgTop, p.bgBottom, p.card), Theme.legible(p.dim, p, p.bgTop, p.bgBottom, p.card)))
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putInt("tab", tab); keptStacks = stacks.map { ArrayList(it) } }
    override fun onResume() { super.onResume(); NetStats.clearCache(); show() }

    private fun switchTab(i: Int) { if (i != tab) { tab = i; show() } }
    fun selectTab(i: Int) { navView.selectedItemId = i }
    fun push(s: Screen) { stacks[tab].add(s); show() }
    fun pop() { if (stacks[tab].size > 1) { stacks[tab].removeAt(stacks[tab].size - 1); show() } }
    /** يفتح يوم في تبويب الاستهلاك. replace=true لما بنتنقل بين الأيام من غير ما نكدّس شاشات. */
    fun openUsageDay(day: Long, replace: Boolean = false) {
        if (tab != 1) { tab = 1; navView.menu.getItem(1).isChecked = true }
        if (replace && stacks[1].size > 1) stacks[1].removeAt(stacks[1].size - 1)
        stacks[1].add(DayScreen(day)); show()
    }

    /** قائمة جانبية تفتح من اليمين (زر الثلاث شرطات): السمات واختصار الإعدادات. */
    private fun openMenu() {
        val layer = FrameLayout(this)
        val scrim = View(this).apply { setBackgroundColor(0x99000000.toInt()); setOnClickListener { root.removeView(layer) } }
        layer.addView(scrim, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        val w = minOf(resources.displayMetrics.widthPixels - dp(56), dp(320))
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = Lang.dir(); fitsSystemWindows = true
            setPadding(dp(16), dp(24), dp(16), dp(16)); setBackgroundColor(p.card)
            addView(text(T.themes, 20f, p.text, true).apply { setPadding(0, 0, 0, dp(10)) })
            addView(themeGrid(this@MainActivity, p, 2, w - dp(32)))
            addView(pill(p, T.settings, filled = false) { root.removeView(layer); selectTab(3) }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = dp(12) })
        }
        layer.addView(panel, FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT))
        if (Theme.animations(this)) { panel.translationX = w.toFloat(); panel.animate().translationX(0f).setDuration(200).start() }
        root.addView(layer, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    private fun show() {
        val s = stacks[tab].last()
        title.text = s.title
        // اسم التطبيق بخط Quantico المختار من المستخدم؛ باقي العناوين بخط الواجهة العادي
        if (s.title == "COLTON") { title.typeface = Fonts.wordmark(this); title.letterSpacing = 0.15f; title.textSize = 21f }
        else { title.typeface = Fonts.bold(this); title.letterSpacing = 0f; title.textSize = 20f }
        back.visibility = if (stacks[tab].size > 1) View.VISIBLE else View.GONE; menuBtn.visibility = if (stacks[tab].size > 1) View.GONE else View.VISIBLE
        content.removeAllViews()
        val v = s.view(this)
        content.addView(v, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        if (Theme.animations(this)) { v.alpha = 0f; v.translationY = dp(14).toFloat(); v.animate().alpha(1f).translationY(0f).setDuration(220).start() }
    }
}
