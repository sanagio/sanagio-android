package com.sanagio.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Insets
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import org.json.JSONObject

/**
 * The diary in web views: every page is the server's own, so the app
 * changes with the website and holds no copy of it. What a web view does
 * not do by itself is done here: the tabs as a bar of the app's own with a
 * page kept for each, choosing and taking photos for a form, the
 * microphone for a voice memo, downloads, links that lead elsewhere, the
 * way back, photos and texts shared from other apps, the app's own
 * updates and notifications (Notifier), and the links of the widgets and
 * shortcuts ("fooddiary:/quick/add"). And what makes it feel like an app
 * of the phone: a page that goes with the back gesture, a pull down that
 * draws a page again, tabs that change softly, and the phone's haptics.
 */
class MainActivity : Activity() {
    private lateinit var pagesBox: FrameLayout
    private lateinit var pageArea: View
    private lateinit var slideView: ImageView
    private lateinit var loading: View
    private lateinit var waiting: LoadingView
    private lateinit var tabBox: View
    private lateinit var tabRow: LinearLayout
    private lateinit var tabLine: View
    private lateinit var errorBox: View
    private lateinit var busy: TextView
    private lateinit var busyBox: View
    private lateinit var pullView: PullView
    private var installing = false // a new version is with Android's installer: the page stays dimmed behind its question
    private var away = false
    private var root: View? = null
    private var server = ""

    // The tabs: a web view each, made when its tab is first shown.
    private val pages = arrayOfNulls<WebView>(Tabs.paths.size)
    private val stale = BooleanArray(Tabs.paths.size)
    private val shown = BooleanArray(Tabs.paths.size) // a tab's page has shown something
    private val failed = BooleanArray(Tabs.paths.size) // a tab's last page could not be had: what the web view shows is its own error page
    private var keptView: WebView? = null // the diary's offline day page, over a tab whose page could not be had (Offline)
    private var active = Tabs.TODAY
    private var tabsOn = false
    private var day = Days.today()
    private val tabIcons = intArrayOf(R.drawable.ic_tab_today, R.drawable.ic_tab_history, R.drawable.ic_tab_foods, R.drawable.ic_tab_trends, R.drawable.ic_tab_settings)
    private val tabNames = intArrayOf(R.string.tab_today, R.string.tab_history, R.string.tab_foods, R.string.tab_trends, R.string.tab_settings)

    private var pagePads = true
    private var updating = false
    private var chooser: ValueCallback<Array<Uri>>? = null
    private var chooserPhoto: Uri? = null
    private var snapPhoto: Uri? = null
    private var micRequest: PermissionRequest? = null
    private var notifyAsker: WebView? = null // the page that asked for leave to notify, which hears Android's answer
    private val bridges = HashMap<WebView, Bridge>()
    private var typing = false // the keyboard is up

    /** The page that shows. */
    private val web: WebView get() = page(active)

    override fun onCreate(saved: Bundle?) {
        super.onCreate(saved)
        server = Store.server(this)
        if (server.isEmpty()) {
            startActivity(Intent(this, ServerActivity::class.java))
            finish()
            return
        }
        setContentView(R.layout.activity_main)
        pagesBox = findViewById(R.id.pages)
        pageArea = findViewById(R.id.page_area)
        slideView = findViewById(R.id.slide)
        loading = findViewById(R.id.loading)
        waiting = findViewById(R.id.waiting)
        tabBox = findViewById(R.id.tab_box)
        tabRow = findViewById(R.id.tabs)
        tabLine = findViewById(R.id.tab_line)
        errorBox = findViewById(R.id.error)
        busy = findViewById(R.id.busy)
        busyBox = findViewById(R.id.busy_box)
        pullView = findViewById(R.id.pull)
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        tabsOn = Store.tabsOn(this)
        buildTabs()
        keepClearOfBars(findViewById(R.id.root))
        findViewById<Button>(R.id.retry).setOnClickListener { retry() }
        findViewById<Button>(R.id.change_server).apply {
            visibility = if (Store.serverChoice) View.VISIBLE else View.GONE
            setOnClickListener { openServerScreen() }
        }
        snapPhoto = saved?.getString("snap")?.let(Uri::parse)
        chooserPhoto = saved?.getString("chooser")?.let(Uri::parse)
        if (saved != null) {
            // Every tab that had a page gets it back, and the one that showed shows.
            active = saved.getInt("tab", Tabs.TODAY).coerceIn(0, pages.size - 1)
            for (i in pages.indices) {
                val state = saved.getBundle("page$i") ?: continue
                if (page(i, load = false).restoreState(state) == null) page(i).loadUrl(server + Tabs.paths[i])
            }
            page(active).visibility = View.VISIBLE
            paintTabs()
            syncBack()
            return
        }
        if (!follow(intent)) page(Tabs.TODAY)
        syncBack()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (server.isNotEmpty()) follow(intent)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        if (server.isEmpty()) return
        out.putInt("tab", active)
        for (i in pages.indices) {
            val state = Bundle()
            if (pages[i]?.saveState(state) != null) out.putBundle("page$i", state)
        }
        snapPhoto?.let { out.putString("snap", it.toString()) }
        chooserPhoto?.let { out.putString("chooser", it.toString()) }
    }

    override fun onResume() {
        super.onResume()
        if (server.isEmpty()) return
        // Back from Android's question about an update that was not installed.
        if (installing && away) {
            installing = false
            busy(0)
        }
        // A new day since the app was last looked at: Today's tab goes to it.
        val today = Days.today()
        if (today != day) {
            day = today
            pages[Tabs.TODAY]?.let { if (Tabs.atStart(Tabs.TODAY, it.url)) it.loadUrl("$server/") }
        }
        pages[active]?.let { view -> main.post { shownAgain(view) } }
    }

    /**
     * A page that was kept shows again, after the app was opened or its tab
     * picked: it drew its bell when it was loaded, which may be hours ago,
     * so it is told to ask for the bell once more (the page's script,
     * 045-notices.js). That is how an app that was never closed learns on
     * its first page that a newer version is ready.
     */
    private fun shownAgain(view: WebView) {
        view.evaluateJavascript("document.dispatchEvent(new Event('app-shown'))", null)
    }

    override fun onPause() {
        super.onPause()
        if (server.isEmpty()) return
        if (installing) away = true
        CookieManager.getInstance().flush()
        // What was logged while the app was open shows on the widgets.
        Widgets.refresh(applicationContext)
        // And the app asks for its notices: reminder times set a moment ago are known from now.
        Notifier.syncSoon(applicationContext)
    }

    override fun onDestroy() {
        dropHeld()
        bridges.clear()
        for (i in pages.indices) {
            pages[i]?.let {
                pagesBox.removeView(it)
                it.destroy()
            }
            pages[i] = null
        }
        keptView?.let {
            pagesBox.removeView(it)
            it.destroy()
        }
        keptView = null
        super.onDestroy()
    }

    // ---- The tabs

    /**
     * The page of a tab, made on its first use: a web view of its own that
     * stays when another tab shows, so coming back needs no loading and
     * finds the page where it was left. A new one starts at its tab's
     * address unless load is false (a kept state is put back instead).
     */
    private fun page(i: Int, load: Boolean = true): WebView {
        pages[i]?.let { return it }
        val view = PageView(this, puller)
        setUp(view)
        view.visibility = if (i == active) View.VISIBLE else View.GONE
        pagesBox.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        pages[i] = view
        if (load) view.loadUrl(server + Tabs.paths[i])
        return view
    }

    /**
     * Shows a tab. A tap on the tab that shows leads to its start, or to
     * the top of the page when it is there already; Today's tab on another
     * day leads to today. A tab whose page was drawn before something was
     * logged elsewhere draws it again.
     */
    private fun select(i: Int, tapped: Boolean) {
        if (i == active) {
            if (!tapped) return
            val view = web
            if (Tabs.atHome(i, view.url, Days.today())) {
                view.evaluateJavascript("window.scrollTo({top:0,behavior:'smooth'})", null)
            } else {
                view.loadUrl(server + Tabs.paths[i])
            }
            return
        }
        dropSlide()
        dropHeld()
        settleBack()
        pullAway()
        main.removeCallbacks(showLoading)
        loadingDue = false
        loading.visibility = View.GONE
        val before = pages[active]
        active = i
        mend()
        val fresh = pages[i] == null
        val view = page(i)
        swap(before, view)
        if (!fresh && stale[i]) view.reload()
        stale[i] = false
        paintTabs()
        whileWaiting()
        // The bar and the system's bars take the colours of the page that shows now.
        if (!fresh) view.evaluateJavascript(Bars.PROBE) { probed(view, it) }
        if (!fresh) shownAgain(view)
        syncBack()
    }

    private val gentle = DecelerateInterpolator(1.6f)

    private fun still(): Boolean = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

    /**
     * One tab's page gives way to another's: the one fades out and the
     * other in, shortly, as a bar of tabs changes its pages on a phone.
     * Whatever came before, every other page ends out of sight and the one
     * that shows ends whole.
     */
    private fun swap(from: WebView?, to: WebView) {
        for (v in pages) {
            if (v == null || v === to || v === from) continue
            v.animate().cancel()
            v.alpha = 1f
            v.visibility = View.GONE
        }
        to.animate().cancel()
        from?.animate()?.cancel()
        if (from == null || from === to || still()) {
            if (from != null && from !== to) {
                from.alpha = 1f
                from.visibility = View.GONE
            }
            to.alpha = 1f
            to.visibility = View.VISIBLE
            return
        }
        from.animate().alpha(0f).setStartDelay(0).setDuration(90).setInterpolator(gentle).withEndAction {
            if (pages[active] !== from) from.visibility = View.GONE
            from.alpha = 1f
        }.start()
        to.alpha = 0f
        to.visibility = View.VISIBLE
        to.animate().alpha(1f).setStartDelay(50).setDuration(170).setInterpolator(gentle).withEndAction { to.alpha = 1f }.start()
    }

    /** Loads an address in a tab and shows that tab. */
    private fun show(i: Int, url: String) {
        val fresh = pages[i] == null
        val view = page(i, load = false)
        if (i != active) {
            dropHeld()
            settleBack()
            pullAway()
            val before = pages[active]
            active = i
            swap(before, view)
            paintTabs()
            whileWaiting()
        }
        stale[i] = false
        if (fresh || view.url != url) view.loadUrl(url) else view.reload()
        syncBack()
    }

    /**
     * The waiting screen (LoadingView) shows while the tab that shows has
     * no page yet, the first one of the app above all, and goes with a
     * short fade once its page is there or could not be had.
     */
    private fun whileWaiting() {
        val want = !shown[active] && !broken()
        if (want) {
            waiting.animate().cancel()
            waiting.alpha = 1f
            waiting.scaleX = 1f
            waiting.scaleY = 1f
            waiting.visibility = View.VISIBLE
        } else if (waiting.visibility == View.VISIBLE && waiting.alpha == 1f) {
            waiting.animate().alpha(0f).scaleX(1.06f).scaleY(1.06f).setDuration(260).withEndAction {
                waiting.visibility = View.GONE
                waiting.alpha = 1f
                waiting.scaleX = 1f
                waiting.scaleY = 1f
            }.start()
        }
    }

    /** Something was logged in one tab: the pages of the others are of before it. */
    private fun changedIn(view: WebView) {
        for (i in pages.indices) if (pages[i] != null && pages[i] !== view) stale[i] = true
        Widgets.refreshSoon(applicationContext)
    }

    /** Nobody is signed in on the page that shows: the other tabs' pages go. */
    private fun dropOthers() {
        for (i in pages.indices) {
            if (i == active) continue
            pages[i]?.let {
                bridges.remove(it)
                pagesBox.removeView(it)
                it.destroy()
            }
            pages[i] = null
            stale[i] = false
            shown[i] = false
            failed[i] = false
        }
        syncBack()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    /** The bar: for every tab its icon on a soft pill and its name under it, as the website draws them. */
    private fun buildTabs() {
        tabRow.removeAllViews()
        val ripple = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)
        val names = Store.tabNames(this)
        for (i in pages.indices) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setBackgroundResource(ripple.resourceId)
                setOnClickListener { select(i, true) }
            }
            val box = FrameLayout(this)
            box.addView(View(this), FrameLayout.LayoutParams(dp(52), dp(30)))
            box.addView(
                ImageView(this).apply { setImageResource(tabIcons[i]) },
                FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER),
            )
            item.addView(box, LinearLayout.LayoutParams(dp(52), dp(30)))
            item.addView(
                TextView(this).apply {
                    text = names.getOrNull(i)?.takeIf { it.isNotEmpty() } ?: getString(tabNames[i])
                    textSize = 11.5f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2) },
            )
            item.contentDescription = (item.getChildAt(1) as TextView).text
            tabRow.addView(item, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        painted = -1
        paintTabs()
    }

    private var painted = -1 // the tab the bar was last drawn for

    /** Draws the bar in the page's colours, the tab that shows in the accent on its pill. */
    private fun paintTabs() {
        val c = Store.barColours(this)
        val surface = c["surface"] ?: getColor(R.color.surface)
        val accent = c["accent"] ?: getColor(R.color.accent)
        val soft = c["accent-soft"] ?: getColor(R.color.ring_track)
        val muted = c["muted"] ?: getColor(R.color.muted)
        waiting.colours(Store.pageColour(this) ?: getColor(R.color.page), accent, soft)
        tabBox.setBackgroundColor(surface)
        tabLine.setBackgroundColor(c["line"] ?: getColor(R.color.ring_track))
        for (i in 0 until tabRow.childCount) {
            val item = tabRow.getChildAt(i) as LinearLayout
            val box = item.getChildAt(0) as FrameLayout
            val on = i == active
            val pill = box.getChildAt(0)
            val icon = box.getChildAt(1) as ImageView
            pill.animate().cancel()
            icon.animate().cancel()
            pill.background = if (on) GradientDrawable().apply { cornerRadius = dp(15).toFloat(); setColor(soft) } else null
            pill.scaleX = 1f
            pill.alpha = 1f
            icon.scaleX = 1f
            icon.scaleY = 1f
            // The tab that was just picked: its pill grows from its middle and its icon lands with a small bounce.
            if (on && painted >= 0 && painted != i && !still()) {
                pill.scaleX = 0.35f
                pill.alpha = 0f
                pill.animate().scaleX(1f).alpha(1f).setStartDelay(0).setDuration(220).setInterpolator(gentle).start()
                icon.scaleX = 0.8f
                icon.scaleY = 0.8f
                icon.animate().scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(280).setInterpolator(OvershootInterpolator(2.4f)).start()
            }
            icon.setColorFilter(if (on) accent else muted)
            (item.getChildAt(1) as TextView).apply {
                setTextColor(if (on) accent else muted)
                typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
        }
        painted = active
        pullView.colours(surface, accent, soft)
    }

    // ---- From page to page

    /** A step to another page that waits for that page: the picture of the page that is left, and the way it goes. */
    private class Slide(val view: WebView, val forward: Boolean, val from: String?) {
        var shot: Bitmap? = null
    }

    private var slide: Slide? = null
    private val main = Handler(Looper.getMainLooper())

    /** What the page's script asks (the bridge's sliding): whether the app slides the page that is coming. */
    @Volatile
    private var sliding = false

    /**
     * Gets ready to slide the next page of a view in: takes a picture of
     * the page that shows, which stays as it is and can be used until the
     * next one is there, and then runs what starts the step (the way back;
     * a link has started already). With the phone's animations off, or a
     * picture that cannot be had, the step just happens.
     */
    private fun prepare(view: WebView, forward: Boolean, then: (() -> Unit)? = null) {
        dropSlide()
        dropHeld()
        settleBack()
        val w = pageArea.width
        val h = pageArea.height
        val off = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        if (off || w <= 0 || h <= 0 || view !== pages[active]) {
            then?.invoke()
            return
        }
        val pending = Slide(view, forward, view.url)
        slide = pending
        sliding = true
        val at = IntArray(2)
        pageArea.getLocationInWindow(at)
        val shot = try {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        } catch (e: OutOfMemoryError) {
            null
        }
        if (shot == null) {
            dropSlide()
            then?.invoke()
            return
        }
        try {
            PixelCopy.request(window, Rect(at[0], at[1], at[0] + w, at[1] + h), shot, { result ->
                if (result == PixelCopy.SUCCESS && slide === pending) pending.shot = shot else shot.recycle()
                then?.invoke()
            }, main)
        } catch (e: IllegalArgumentException) {
            shot.recycle()
            dropSlide()
            then?.invoke()
            return
        }
        // A page that does not come (a download, a part of the same page, a
        // dead connection) leaves nothing waiting.
        main.postDelayed({ if (slide === pending) dropSlide() }, 12_000)
    }

    private fun dropSlide() {
        slide?.shot?.recycle()
        slide = null
        sliding = false
    }

    /**
     * The next page is there: it slides in. Forward it comes from the right
     * over the page that is left, which gives way a little; back, the page
     * that is left goes out to the right and the one under it comes up from
     * a little to the left. The pages move as a whole, header and all; the
     * bar of tabs stands.
     */
    private fun runSlide(pending: Slide) {
        val shot = pending.shot
        if (shot == null || pending.view !== pages[active] || pageArea.width <= 0) {
            dropSlide()
            return
        }
        slide = null
        val w = pageArea.width.toFloat()
        val ease = PathInterpolator(0.2f, 0f, 0f, 1f)
        slideView.animate().cancel()
        pagesBox.animate().cancel()
        slideView.setImageBitmap(shot)
        slideView.alpha = 1f
        slideView.translationX = 0f
        // The picture lies under the coming page on the way forward, over it on the way back.
        slideView.translationZ = if (pending.forward) -1f else 1f
        slideView.visibility = View.VISIBLE
        pagesBox.translationX = if (pending.forward) w else -w * 0.25f
        pagesBox.animate().translationX(0f).setDuration(SLIDE_MS).setInterpolator(ease).start()
        slideView.animate()
            .translationX(if (pending.forward) -w * 0.25f else w)
            .alpha(if (pending.forward) 0.6f else 1f)
            .setDuration(SLIDE_MS).setInterpolator(ease)
            .withEndAction {
                slideView.visibility = View.GONE
                slideView.setImageDrawable(null)
                slideView.alpha = 1f
                slideView.translationX = 0f
                // The picture of the page that was left is the page a step
                // back leads to: kept, the back gesture shows it under the
                // finger (backStarted).
                if (pending.forward && pending.view === pages[active]) hold(shot, pending.from) else shot.recycle()
                pagesBox.translationX = 0f
                sliding = false
            }.start()
    }

    // ---- The back gesture

    /**
     * The way back is the app's own only while there is a step back to
     * make in it: then the gesture leads a page back, or to Today's tab.
     * At the start of Today it is left to Android, which then shows its
     * own way out of an app, the home screen coming up under the finger.
     */
    private var backOn = false
    private val backCallback: OnBackInvokedCallback? by lazy {
        when {
            Build.VERSION.SDK_INT >= 34 -> BackSteps(backHost)
            Build.VERSION.SDK_INT >= 33 -> OnBackInvokedCallback { goBack() }
            else -> null
        }
    }

    private fun stepsBack(): Boolean {
        val view = pages[active]
        return (!broken() && view != null && view.canGoBack()) || (tabsOn && active != Tabs.TODAY)
    }

    private fun syncBack() {
        if (Build.VERSION.SDK_INT < 33 || server.isEmpty()) return
        val callback = backCallback ?: return
        val want = stepsBack()
        if (want == backOn) return
        if (want) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
        } else {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback)
        }
        backOn = want
    }

    // The picture of the page one step back in the tab that shows, taken
    // when that page was left (runSlide), with its address.
    private var held: Bitmap? = null
    private var heldUrl: String? = null

    private fun hold(shot: Bitmap, url: String?) {
        dropHeld()
        held = shot
        heldUrl = url
    }

    private fun dropHeld() {
        if (backMode == BACK_PAGE) return // it is on the screen
        held?.recycle()
        held = null
        heldUrl = null
    }

    private var backMode = BACK_NONE

    // A step back that waits for its page: the picture stands in until it is there.
    private class Awaited(val view: WebView, val shot: Bitmap?)

    private var awaited: Awaited? = null

    /**
     * The back gesture while it is made (Android 14 and later). When the
     * page a step back leads to was pictured as it was left, the page that
     * shows goes out to the right with the finger and that picture comes
     * up from under it, as the step itself slides; letting go finishes the
     * slide and the real page takes the picture's place. Without a picture
     * (the first page of a tab, a step to another tab) the page only gives
     * way a little, to say that the gesture is seen.
     */
    private val backHost = object : BackHost {
        override fun backStarted() {
            backMode = BACK_NONE
            val view = pages[active] ?: return
            if (still() || slide != null || awaited != null || pageArea.width <= 0) return
            pullAway()
            val shot = held
            val before = if (!broken() && view.canGoBack()) {
                val list = view.copyBackForwardList()
                list.getItemAtIndex(list.currentIndex - 1)?.url
            } else {
                null
            }
            pagesBox.animate().cancel()
            slideView.animate().cancel()
            if (shot != null && !shot.isRecycled && before != null && before == heldUrl && Tabs.slides(view.url, before)) {
                backMode = BACK_PAGE
                slideView.setImageBitmap(shot)
                slideView.translationZ = -1f
                slideView.alpha = 0.6f
                slideView.translationX = -pageArea.width * 0.25f
                slideView.visibility = View.VISIBLE
            } else {
                backMode = BACK_HINT
            }
        }

        override fun backProgress(progress: Float) {
            val w = pageArea.width.toFloat()
            when (backMode) {
                BACK_PAGE -> {
                    pagesBox.translationX = w * progress * 0.85f
                    slideView.translationX = -w * 0.25f * (1f - progress)
                    slideView.alpha = 0.6f + 0.4f * progress
                }
                BACK_HINT -> {
                    val s = 1f - 0.05f * progress
                    pagesBox.scaleX = s
                    pagesBox.scaleY = s
                    pagesBox.translationX = dp(10) * progress
                }
            }
        }

        override fun backCancelled() {
            val mode = backMode
            backMode = BACK_NONE
            if (mode == BACK_NONE) return
            pagesBox.animate().translationX(0f).scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(180).setInterpolator(gentle).withEndAction {
                if (backMode == BACK_NONE && slide == null && awaited == null) {
                    slideView.visibility = View.GONE
                    slideView.setImageDrawable(null)
                    slideView.alpha = 1f
                    slideView.translationX = 0f
                }
            }.start()
            if (mode == BACK_PAGE) {
                slideView.animate().translationX(-pageArea.width * 0.25f).alpha(0.6f).setStartDelay(0).setDuration(180).setInterpolator(gentle).start()
            }
        }

        override fun backDone() {
            val mode = backMode
            backMode = BACK_NONE
            val view = pages[active]
            if (mode != BACK_PAGE || view == null || !view.canGoBack()) {
                // No picture under the page: it comes to rest, and the step is made the usual way.
                pagesBox.animate().cancel()
                pagesBox.scaleX = 1f
                pagesBox.scaleY = 1f
                pagesBox.translationX = 0f
                if (mode == BACK_PAGE) {
                    slideView.visibility = View.GONE
                    slideView.setImageDrawable(null)
                }
                // A frame on, so the picture the step takes of the page is of the page at rest.
                main.postDelayed({ goBack() }, 34)
                return
            }
            // The page goes out the rest of the way; the picture stands for
            // the page before until that page is there (settleBack).
            val shot = held
            held = null
            heldUrl = null
            val waits = Awaited(view, shot)
            awaited = waits
            sliding = true
            val w = pageArea.width.toFloat()
            slideView.animate().translationX(0f).alpha(1f).setStartDelay(0).setDuration(150).setInterpolator(gentle).start()
            pagesBox.animate().translationX(w).setStartDelay(0).setDuration(150).setInterpolator(gentle).withEndAction {
                if (awaited === waits) view.goBack()
            }.start()
            main.postDelayed({ if (awaited === waits) settleBack() }, 3_000)
        }
    }

    /** The page a step back led to is there (or did not come): it takes the place of its picture. */
    private fun settleBack() {
        val waits = awaited ?: return
        awaited = null
        pagesBox.animate().cancel()
        slideView.animate().cancel()
        pagesBox.translationX = 0f
        pagesBox.scaleX = 1f
        pagesBox.scaleY = 1f
        slideView.visibility = View.GONE
        slideView.setImageDrawable(null)
        slideView.alpha = 1f
        slideView.translationX = 0f
        waits.shot?.recycle()
        sliding = false
        syncBack()
    }

    // ---- A pull down at the top of a page

    private var refreshing: WebView? = null
    private val pullAt get() = dp(104).toFloat() // how far the finger pulls before letting go draws the page again

    private fun pullTop(): Float {
        val bar = if (Build.VERSION.SDK_INT >= 30 && pagePads) {
            root?.rootWindowInsets?.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())?.top ?: 0
        } else {
            0
        }
        return (bar + dp(52)).toFloat()
    }

    /**
     * A pull down at the top of the page that shows draws that page again:
     * the ring comes down with the finger and fills, and turns from the
     * moment the finger lets go far enough until the page is there.
     */
    private val puller = object : PageView.Pull {
        override fun mayPull(view: PageView): Boolean =
            view === pages[active] && !typing && refreshing == null && slide == null && awaited == null && backMode == BACK_NONE &&
                !broken() && busyBox.visibility != View.VISIBLE

        override fun pulled(view: PageView, distance: Float) {
            if (view !== pages[active] || refreshing != null) return
            val share = (distance / pullAt).coerceIn(0f, 1f)
            pullView.animate().cancel()
            pullView.fill(share)
            pullView.alpha = share.coerceAtLeast(0.15f)
            pullView.scaleX = 0.6f + 0.4f * share
            pullView.scaleY = 0.6f + 0.4f * share
            pullView.translationY = pullTop() - dp(40) + minOf(distance * 0.5f, dp(64).toFloat())
            pullView.visibility = View.VISIBLE
        }

        override fun released(view: PageView, distance: Float) {
            if (view !== pages[active] || refreshing != null) return
            if (distance < pullAt) {
                pullAway()
                return
            }
            refreshing = view
            view.performHapticFeedback(Feel.of("ok", Build.VERSION.SDK_INT))
            pullView.turn()
            pullView.animate().translationY(pullTop()).scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(0).setDuration(160).setInterpolator(gentle).start()
            view.reload()
            main.postDelayed({ if (refreshing === view) pullAway() }, 10_000)
        }
    }

    /** The ring goes: the page was drawn again, or the pull was let go early. */
    private fun pullAway() {
        refreshing = null
        if (pullView.visibility != View.VISIBLE) return
        pullView.animate().cancel()
        pullView.animate().alpha(0f).scaleX(0.5f).scaleY(0.5f).setStartDelay(0).setDuration(160).setInterpolator(gentle).withEndAction {
            pullView.visibility = View.GONE
            pullView.rest()
        }.start()
    }

    /**
     * The line at the foot of the page that says a page is on its way: it
     * shows once a page has taken a moment, so a quick page shows none.
     */
    private fun loadingAt(view: WebView, percent: Int) {
        if (view !== pages[active]) return
        if (percent >= 100) {
            main.removeCallbacks(showLoading)
            loadingDue = false
            loading.visibility = View.GONE
            return
        }
        loading.pivotX = 0f
        loading.scaleX = (percent.coerceIn(8, 100)) / 100f
        if (loading.visibility != View.VISIBLE && !loadingDue) {
            loadingDue = true
            main.postDelayed(showLoading, 350)
        }
    }

    private var loadingDue = false
    private val showLoading = Runnable {
        loadingDue = false
        loading.setBackgroundColor(Store.barColours(this)["accent"] ?: getColor(R.color.accent))
        loading.visibility = View.VISIBLE
    }

    // ---- The system's bars

    /**
     * The system's bars lie over the page, which makes room for them itself
     * and so gives them its own colours, whatever theme the member reads
     * the diary in: its header runs up under the status bar (the page's
     * safe-area insets, which the web view tells it). At the foot the
     * app's bar of tabs runs down under the navigation bar; a page without
     * tabs (signing in) runs down there itself. The app makes room for the
     * keyboard, and for a cutout at a side.
     *
     * A web view that tells its page nothing of the bars would leave the
     * page under them. So each page is asked what it sees (Bars.PROBE, in
     * onPageFinished): one that sees no room at the top while the bar is
     * there gets the room from the app after all (pagePads false), in the
     * colour the page has. The room is only ever what the view really
     * overlaps of a bar, so it is never made twice: 0.1 made it in both
     * places, which showed as an empty band above the header.
     *
     * The padding is only ever set from a posted call (fit), outside a
     * layout pass; see the layout listener below.
     */
    private fun keepClearOfBars(root: View) {
        this.root = root
        if (Build.VERSION.SDK_INT >= 30) {
            @Suppress("DEPRECATION")
            window.setDecorFitsSystemWindows(false)
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.TRANSPARENT
            window.isNavigationBarContrastEnforced = false
        } else {
            // Before Android 11 the window keeps clear of its bars itself.
            pagePads = false
        }
        root.setOnApplyWindowInsetsListener { v, insets ->
            v.post(fit)
            when {
                pagePads && Build.VERSION.SDK_INT >= 30 -> forPages(insets)
                pagePads -> insets
                Build.VERSION.SDK_INT >= 30 -> WindowInsets.CONSUMED
                else -> {
                    @Suppress("DEPRECATION")
                    insets.consumeSystemWindowInsets()
                }
            }
        }
        // After a layout, never in it: padding set while a view is being
        // laid out asks for a new layout that the view then forgets (it
        // clears the request when its own layout ends), and the page stays
        // at its old size with its top and bottom cut off. 0.1.1 and 0.2
        // did that, and lost the header and the tabs' labels.
        root.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> v.post(fit) }
        paint(Store.pageColour(this))
    }

    /**
     * What the pages hear of the window's edges: the bars, but not the
     * keyboard, for which the app makes the room (a web view that made it
     * too would leave a gap above the keys), and nothing of the foot while
     * the app's own bar stands there.
     */
    private fun forPages(insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT < 30) return insets
        val b = WindowInsets.Builder(insets).setInsets(WindowInsets.Type.ime(), Insets.NONE)
        if (tabsOn) {
            for (type in intArrayOf(WindowInsets.Type.navigationBars(), WindowInsets.Type.tappableElement(), WindowInsets.Type.mandatorySystemGestures(), WindowInsets.Type.systemGestures())) {
                val i = insets.getInsets(type)
                b.setInsets(type, Insets.of(i.left, i.top, i.right, 0))
            }
        }
        return b.build()
    }

    /** Pads the frame and the bar of tabs by what they overlap of the bars and the keyboard, as far as the page does not see to it. */
    private val fit = Runnable {
        val root = this.root ?: return@Runnable
        val insets = root.rootWindowInsets ?: return@Runnable
        val bars: Insets
        val keys: Insets
        if (Build.VERSION.SDK_INT >= 30) {
            bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            keys = insets.getInsets(WindowInsets.Type.ime())
        } else {
            @Suppress("DEPRECATION")
            bars = insets.systemWindowInsets
            keys = Insets.NONE
        }
        val at = IntArray(2)
        root.getLocationInWindow(at)
        val frame = root.rootView
        val over = { inset: Int -> (at[1] + root.height - (frame.height - inset)).coerceAtLeast(0) }
        typing = over(keys.bottom) > 0
        // The bar of tabs stands on the navigation bar, and goes while the keyboard is up.
        val wanted = if (tabsOn && !typing) View.VISIBLE else View.GONE
        if (tabBox.visibility != wanted) tabBox.visibility = wanted
        val foot = if (Build.VERSION.SDK_INT >= 30 && pagePads) over(bars.bottom) else 0
        if (tabBox.paddingBottom != foot) tabBox.setPadding(0, 0, 0, foot)
        val left = (bars.left - at[0]).coerceAtLeast(0)
        val right = (at[0] + root.width - (frame.width - bars.right)).coerceAtLeast(0)
        val top = if (pagePads) 0 else (bars.top - at[1]).coerceAtLeast(0)
        val bottom = maxOf(over(keys.bottom), if (pagePads) 0 else over(bars.bottom))
        if (left != root.paddingLeft || top != root.paddingTop || right != root.paddingRight || bottom != root.paddingBottom) {
            root.setPadding(left, top, right, bottom)
        }
    }

    /**
     * The window behind the page, and the bars' icons, in the page's colour:
     * dark icons on a light page and light ones on a dark page. Kept, so
     * the next start opens in it before the page is there.
     */
    private fun paint(colour: Int?) {
        val c = colour ?: getColor(R.color.page)
        window.decorView.setBackgroundColor(c)
        if (Build.VERSION.SDK_INT >= 30) {
            val both = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (Bars.light(c)) both else 0, both)
        }
    }

    /**
     * What a page answered to Bars.PROBE: the room it sees for the bars, its
     * colours, and its tabs. Only the page that shows decides how the
     * window looks.
     */
    private fun probed(view: WebView, answer: String?) {
        if (view !== pages[active]) return
        val seen = Bars.read(answer) ?: return
        seen.ground?.let {
            Store.setPageColour(this, it)
            paint(it)
        }
        if (seen.colours.isNotEmpty()) Store.setBarColours(this, seen.colours)
        // A page with the member's tabs in it gets the app's bar; the names
        // are the page's, in the member's language.
        val on = seen.tabs.map { it.path } == Tabs.paths
        if (on) {
            val names = seen.tabs.map { it.name }
            if (names != Store.tabNames(this)) {
                Store.setTabNames(this, names)
                buildTabs()
            }
        } else if (Tabs.signedOut(view.url)) {
            dropOthers()
        }
        paintTabs()
        val root = this.root ?: return
        val barTop = if (Build.VERSION.SDK_INT >= 30) {
            root.rootWindowInsets?.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())?.top ?: 0
        } else {
            0
        }
        val pads = !(pagePads && barTop > 0 && !seen.top)
        if (on != tabsOn || (pagePads && !pads)) {
            tabsOn = on
            Store.setTabsOn(this, on)
            if (!pads) pagePads = false
            root.requestApplyInsets()
            root.post(fit)
            syncBack()
        }
    }

    // ---- A page that could not be had

    /** Whether the tab that shows has no page: the words that say so stand over it, or the offline day page. */
    private fun broken(): Boolean = errorBox.visibility == View.VISIBLE || keptView?.visibility == View.VISIBLE

    /** A page is on its way again: what stood over the tab goes. */
    private fun mend() {
        errorBox.visibility = View.GONE
        keptView?.visibility = View.GONE
    }

    /** Asks once more for the page that could not be had. */
    private fun retry() {
        mend()
        web.reload()
        syncBack()
    }

    /**
     * Shows the diary's offline day page over the tab whose page could not
     * be had, at that page's address, so the diary's script finds what the
     * web view keeps for it and posts to the right place. It is a view of
     * its own: the tab's page and its way back stay as they were, and a
     * link on the kept page (its "Try again") asks for the tab's page once
     * more. False when the app has no copy of the page.
     */
    private fun showKept(url: String): Boolean {
        if (!Address.onServer(server, url)) return false
        val html = Offline.page(this, server) ?: return false
        val view = keptView ?: WebView(this).also {
            setUp(it)
            it.webViewClient = KeptPage()
            pagesBox.addView(it, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            keptView = it
            root?.requestApplyInsets()
        }
        view.setBackgroundColor(Store.pageColour(this) ?: Color.WHITE)
        bridges[view]?.own = true
        view.loadDataWithBaseURL(url, html, "text/html", "UTF-8", null)
        view.visibility = View.VISIBLE
        view.bringToFront()
        return true
    }

    private inner class KeptPage : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (request.isForMainFrame) retry()
            return true
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
            Offline.file(applicationContext, server, request.method, request.url)
    }

    // ---- A page

    @SuppressLint("SetJavaScriptEnabled")
    private fun setUp(view: WebView) {
        val s = view.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.allowFileAccess = false
        s.setSupportMultipleWindows(false)
        // The server knows the app by this: it decides what a page offers,
        // whether the page leaves its own tabs out, and whether the bell
        // says that a newer version is ready.
        // An edition other than the website's says which it is, so the
        // server offers it no update of its own.
        s.userAgentString = s.userAgentString + " FoodDiaryApp/" + BuildConfig.VERSION_NAME + " (build " + BuildConfig.VERSION_CODE + ")" +
            (if (BuildConfig.COMMIT.isEmpty()) "" else " commit/" + BuildConfig.COMMIT) +
            (if (BuildConfig.FLAVOR == "site") "" else " edition/" + BuildConfig.FLAVOR)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, false)
        view.setBackgroundColor(Color.TRANSPARENT)
        val bridge = Bridge(view)
        bridges[view] = bridge
        view.addJavascriptInterface(bridge, "FoodDiaryApp")
        view.webViewClient = Pages()
        view.webChromeClient = Chrome()
        view.setDownloadListener { url, _, disposition, mime, _ -> download(url, disposition, mime) }
    }

    /**
     * What the page's script may ask of the app (js/410-app.js). Any page in
     * the web view could call it, so each call checks that the page shown
     * in it is the server's own.
     */
    private inner class Bridge(private val view: WebView) {
        /**
         * Whether the page that shows in the view is the server's own, as
         * the view's client last saw it: for the calls that answer at once,
         * on the bridge's own thread, where the view cannot be asked.
         */
        @Volatile
        var own = false

        /**
         * The Reminders card asks for leave to show notifications
         * (js/420-app-notify.js). Android asks the member, once; the page
         * hears the answer as the event app-notify.
         */
        @JavascriptInterface
        fun notifyAsk() {
            runOnUiThread {
                if (view !== pages[active] || !Address.onServer(server, view.url)) return@runOnUiThread
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    notifyAsker = view
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFY)
                } else {
                    notifyAnswer(view, Notifier.allowed(this@MainActivity))
                }
            }
        }

        /** A key for the app's notifications, made and kept here: the page gets its hash to post. */
        @JavascriptInterface
        fun notifyNew(): String = if (own) Notifier.newKey(applicationContext) else ""

        /** The app asks the server for its notices now: the page changed what is due, or sent a test. */
        @JavascriptInterface
        fun notifySync() {
            if (own) Notifier.syncSoon(applicationContext)
        }

        /** What the card says of this phone: notifications on, shown by Android, and rung on the minute. */
        @JavascriptInterface
        fun notifyState(): String {
            val c = applicationContext
            return JSONObject().put("on", Notifier.on(c)).put("allowed", Notifier.allowed(c)).put("exact", Notifier.exact(c)).toString()
        }

        /** Android's own settings for this app's notifications. */
        @JavascriptInterface
        fun notifySettings() {
            runOnUiThread {
                if (!Address.onServer(server, view.url)) return@runOnUiThread
                try {
                    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(this@MainActivity, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
                }
            }
        }

        /** Android's question whether this app may ring on the minute ("Alarms & reminders"). */
        @JavascriptInterface
        fun exactAsk() {
            runOnUiThread {
                if (!Address.onServer(server, view.url) || Build.VERSION.SDK_INT < 31) return@runOnUiThread
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(this@MainActivity, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
                }
            }
        }

        /** The phone's name, for the list of devices. */
        @JavascriptInterface
        fun device(): String = Build.MODEL ?: ""

        /** A moment in the page that is felt: the phone's own haptic for it (Feel). */
        @JavascriptInterface
        fun haptic(kind: String) {
            runOnUiThread {
                if (view === pages[active]) view.performHapticFeedback(Feel.of(kind, Build.VERSION.SDK_INT))
            }
        }

        /** The token made on /app/connect, handed over once. */
        @JavascriptInterface
        fun connected(token: String, name: String) {
            runOnUiThread {
                val onPage = Address.onServer(server, view.url) && Tabs.pathOf(view.url) == Address.CONNECT
                if (onPage && token.startsWith("fd_") && token.length in 20..200) {
                    Store.setToken(this@MainActivity, token)
                    Widgets.refresh(applicationContext)
                }
            }
        }

        /** "Update now" on the server's page about the app. */
        @JavascriptInterface
        fun update() {
            runOnUiThread { if (Address.onServer(server, view.url)) this@MainActivity.update() }
        }

        /**
         * Whether the member has let the app install its updates already. The
         * page then starts an update from the bell by itself; before that it
         * waits for a tap on "Update now", so Android's question about
         * installing follows something the member did.
         */
        @JavascriptInterface
        fun updates(): Boolean = Edition.installs(this@MainActivity)

        /**
         * The page put the cursor in a field by itself (the log form of the
         * widget's Log button): a web view shows no keyboard for that, so
         * the app asks for it, once the window has the focus.
         */
        @JavascriptInterface
        fun keyboard() {
            runOnUiThread {
                if (view !== pages[active] || !Address.onServer(server, view.url)) return@runOnUiThread
                val show = Runnable {
                    if (view === pages[active] && !isFinishing) {
                        view.requestFocus()
                        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
                    }
                }
                view.postDelayed(show, 250)
                view.postDelayed(show, 900)
            }
        }

        /** The page's own back button: the app goes back, as for its gesture. */
        @JavascriptInterface
        fun back() {
            runOnUiThread { if (view === pages[active] && Address.onServer(server, view.url)) goBack() }
        }

        /** Whether the app slides the page that is coming in, so the page leaves its own transition out. */
        @JavascriptInterface
        fun sliding(): Boolean = sliding

        /** Something was logged or changed on the page. */
        @JavascriptInterface
        fun changed() {
            runOnUiThread { if (Address.onServer(server, view.url)) changedIn(view) }
        }

        /**
         * The page asks to be drawn again: what waited on the device was
         * sent, or the connection is back (js/180-offline.js). From the
         * offline day page that is the tab's own page, asked for once more.
         */
        @JavascriptInterface
        fun again() {
            runOnUiThread {
                when {
                    view === keptView -> if (view.visibility == View.VISIBLE) retry()
                    view === pages[active] && Address.onServer(server, view.url) -> view.reload()
                }
            }
        }
    }

    private inner class Pages : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url.toString()
            if (Address.onServer(server, url)) {
                // A link to where another tab starts shows that tab, as the
                // website's own bar would lead there.
                val to = Tabs.startOf(url)
                if (tabsOn && to >= 0 && to != active && request.isForMainFrame && request.hasGesture() && !request.isRedirect) {
                    val there = pages[to]
                    if (there == null || url.contains('?') || url.contains('#') || !Tabs.atHome(to, there.url, Days.today())) show(to, url) else select(to, false)
                    return true
                }
                // A tap that leads to another page: that page slides in.
                if (request.isForMainFrame && request.hasGesture() && !request.isRedirect && Tabs.slides(view.url, url)) {
                    prepare(view, !Tabs.goesUp(active, view.url, url))
                }
                return false
            }
            // "Update now" on the server's page about the app.
            if (url == "fooddiary:" + Address.UPDATE) {
                if (Address.onServer(server, view.url)) update()
                return true
            }
            // Everything that is not the diary opens where links open.
            try {
                startActivity(Intent(Intent.ACTION_VIEW, request.url))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this@MainActivity, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
            }
            return true
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            bridges[view]?.own = Address.onServer(server, url)
            if (view === pages[active]) syncBack()
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            bridges[view]?.own = Address.onServer(server, url)
            val i = pages.indexOf(view)
            if (i >= 0) failed[i] = false
            if (view === pages[active]) {
                mend()
                whileWaiting()
            }
        }

        override fun onPageCommitVisible(view: WebView, url: String?) {
            val i = pages.indexOf(view)
            if (i >= 0 && !shown[i] && !failed[i]) {
                shown[i] = true
                if (i == active) whileWaiting()
            }
            if (refreshing === view) pullAway()
            if (awaited?.view === view) settleBack()
            val pending = slide ?: return
            if (pending.view === view) runSlide(pending)
        }

        override fun onPageFinished(view: WebView, url: String?) {
            bridges[view]?.own = Address.onServer(server, url)
            if (Address.onServer(server, url)) view.evaluateJavascript(Bars.PROBE) { probed(view, it) }
            if (view === pages[active]) syncBack()
            // A page of the server came: the offline day page is fetched
            // for a day without a connection, when the copy is old.
            val i = pages.indexOf(view)
            if (i >= 0 && !failed[i] && Address.onServer(server, url)) {
                Offline.keepSoon(applicationContext, server, view.settings.userAgentString, CookieManager.getInstance().getCookie(server))
            }
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            val i = pages.indexOf(view)
            if (i >= 0) {
                // Trying again waits behind the waiting screen, not on the web view's own error page.
                failed[i] = true
                shown[i] = false
            }
            if (view !== pages[active]) return
            // The diary's offline day page when the app has it, else the
            // words that the server cannot be reached.
            if (!showKept(request.url.toString())) {
                findViewById<TextView>(R.id.error_text).text = getString(R.string.cannot_reach, server)
                errorBox.visibility = View.VISIBLE
            }
            whileWaiting()
            if (refreshing === view) pullAway()
            settleBack()
            syncBack()
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, percent: Int) = loadingAt(view, percent)

        override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            chooser?.onReceiveValue(null)
            chooser = callback
            chooserPhoto = null
            val types = params.acceptTypes.filter { it.isNotBlank() }
            val pick = params.createIntent().apply {
                if (params.mode == FileChooserParams.MODE_OPEN_MULTIPLE) putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            // A field that asks for the camera or the recorder gets it at
            // once, as in a browser; any other field the phone's chooser.
            val direct = when {
                params.isCaptureEnabled && types.any { it.startsWith("image/") } -> CaptureProvider.newPhoto(this@MainActivity).let { chooserPhoto = it; CaptureProvider.camera(it) }
                params.isCaptureEnabled && types.any { it.startsWith("audio/") } -> Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION)
                else -> null
            }
            for (intent in listOfNotNull(direct, pick)) {
                try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(intent, REQ_CHOOSE)
                    return true
                } catch (e: ActivityNotFoundException) {
                    chooserPhoto = null
                } catch (e: SecurityException) {
                    chooserPhoto = null
                }
            }
            chooser = null
            return false
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            runOnUiThread {
                val mic = request.resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)
                when {
                    !mic || !Address.onServer(server, request.origin.toString().trimEnd('/')) -> request.deny()
                    checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
                        request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                    else -> {
                        micRequest?.deny()
                        micRequest = request
                        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
                    }
                }
            }
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code == REQ_NOTIFY) {
            val view = notifyAsker ?: return
            notifyAsker = null
            notifyAnswer(view, results.firstOrNull() == PackageManager.PERMISSION_GRANTED && Notifier.allowed(this))
            return
        }
        if (code != REQ_MIC) return
        val request = micRequest ?: return
        micRequest = null
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
        } else {
            request.deny()
        }
    }

    /** Tells the page that asked whether Android lets the app show notifications. */
    private fun notifyAnswer(view: WebView, allowed: Boolean) {
        if (bridges[view] == null) return
        view.evaluateJavascript("document.dispatchEvent(new CustomEvent('app-notify',{detail:{allowed:$allowed}}))", null)
    }

    @Deprecated("The platform's own way to get an activity's result, without a library")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(code, result, data)
        when (code) {
            REQ_CHOOSE -> {
                val callback = chooser
                chooser = null
                val photo = chooserPhoto
                chooserPhoto = null
                callback?.onReceiveValue(if (result == RESULT_OK) chosen(data, photo) else null)
            }
            REQ_SNAP -> {
                val photo = snapPhoto
                snapPhoto = null
                if (result == RESULT_OK && photo != null && CaptureProvider.written(this, photo)) share(listOf(photo), null)
            }
        }
    }

    /** What a chooser or the camera brought back, as addresses for the page. */
    private fun chosen(data: Intent?, photo: Uri?): Array<Uri>? {
        val out = mutableListOf<Uri>()
        data?.clipData?.let { clip -> for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let(out::add) }
        if (out.isEmpty()) data?.data?.let(out::add)
        if (out.isEmpty() && photo != null && CaptureProvider.written(this, photo)) out += photo
        return if (out.isEmpty()) null else out.toTypedArray()
    }

    // ---- From outside the pages

    /**
     * Goes where an intent leads: one of the app's own links, or what
     * another app shared. What it opens, it opens in Today's tab. False
     * when it leads nowhere, and the start page is due.
     */
    private fun follow(intent: Intent?): Boolean {
        if (intent == null) return false
        when (intent.action) {
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> return shared(intent)
        }
        val link = intent.dataString ?: return false
        when (link.removePrefix("fooddiary:")) {
            Address.SNAP -> {
                snap()
                return pages[Tabs.TODAY] != null
            }
            Address.SERVER -> {
                openServerScreen()
                return Store.serverChoice
            }
            Address.UPDATE -> {
                update()
                return pages[Tabs.TODAY] != null
            }
            Address.CONNECT -> {
                show(Tabs.TODAY, server + Address.CONNECT + "?device=" + Uri.encode(Build.MODEL))
                return true
            }
        }
        val page = Address.pageOf(link) ?: return false
        // A page that is where a tab starts opens in that tab (a notice that leads to the settings).
        val tab = Tabs.startOf(server + page).takeIf { it >= 0 && tabsOn } ?: Tabs.TODAY
        show(tab, server + page)
        return true
    }

    /** A photo for the diary straight from a widget or a shortcut. */
    private fun snap() {
        val photo = CaptureProvider.newPhoto(this)
        snapPhoto = photo
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(CaptureProvider.camera(photo), REQ_SNAP)
        } catch (e: Exception) {
            snapPhoto = null
            Toast.makeText(this, R.string.no_camera, Toast.LENGTH_SHORT).show()
        }
    }

    /** Photos or a text another app shared with the diary. */
    private fun shared(intent: Intent): Boolean {
        val photos = mutableListOf<Uri>()
        @Suppress("DEPRECATION")
        if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let(photos::addAll)
        } else {
            intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let(photos::add)
        }
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        if (photos.isEmpty() && text.isNullOrBlank()) return false
        share(photos.take(6), text)
        return true
    }

    /** Sends photos or a text to the server's share target and shows where it leads. */
    private fun share(photos: List<Uri>, text: String?) {
        busy(R.string.sending)
        val agent = page(Tabs.TODAY).settings.userAgentString
        Thread {
            val to = Share.send(applicationContext, server, agent, photos, text)
            runOnUiThread {
                busy(0)
                if (to == null) Toast.makeText(this, R.string.not_shared, Toast.LENGTH_LONG).show()
                show(Tabs.TODAY, to ?: "$server/")
                for (i in pages.indices) if (i != Tabs.TODAY && pages[i] != null) stale[i] = true
            }
        }.start()
    }

    /**
     * Fetches a newer version of the app from the server's website and
     * hands it to Android's installer, saying what came of it: the website's
     * edition does (Edition, Updater); the other says where its updates come
     * from.
     */
    private fun update() {
        if (updating) return
        updating = true
        busy(R.string.update_fetching)
        val agent = web.settings.userAgentString
        Thread {
            val result = Edition.fetch(applicationContext, server, agent)
            runOnUiThread {
                updating = false
                busy(0)
                val said = when (result.outcome) {
                    UpdateOutcome.READY -> try {
                        Edition.install(applicationContext, result.apk!!)
                        // Android asks or installs next: the page stays dimmed
                        // behind it until the app is back, or nothing came.
                        installing = true
                        away = false
                        busy(R.string.update_installing)
                        busyBox.postDelayed({ if (installing) { installing = false; busy(0) } }, 20_000)
                        0
                    } catch (e: Exception) {
                        R.string.update_unreachable
                    }
                    UpdateOutcome.NEWEST -> R.string.update_newest
                    UpdateOutcome.NONE -> R.string.update_none
                    UpdateOutcome.BROKEN -> R.string.update_broken
                    UpdateOutcome.UNREACHABLE -> R.string.update_unreachable
                    UpdateOutcome.ELSEWHERE -> R.string.update_elsewhere
                }
                if (said != 0) Toast.makeText(this, said, Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    /**
     * The box that says the app is busy with something of its own (sending
     * a photo, fetching a new version), over a backdrop that dims the page
     * and takes its taps; 0 takes it away.
     */
    private fun busy(text: Int) {
        if (text != 0) busy.setText(text)
        busyBox.visibility = if (text != 0) View.VISIBLE else View.GONE
    }

    private fun download(url: String, disposition: String?, mime: String?) {
        if (!Address.onServer(server, url)) return
        try {
            val name = URLUtil.guessFileName(url, disposition, mime)
            val request = DownloadManager.Request(Uri.parse(url))
                .addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url) ?: "")
                .setMimeType(mime)
                .setTitle(name)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            Toast.makeText(this, getString(R.string.downloading, name), Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.not_downloaded, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openServerScreen() {
        if (!Store.serverChoice) return
        startActivity(Intent(this, ServerActivity::class.java))
    }

    /** Back in the page that shows; from the start of another tab to Today; from there out of the app. */
    private fun goBack() {
        val view = pages[active]
        when {
            !broken() && view != null && view.canGoBack() -> {
                val list = view.copyBackForwardList()
                val before = list.getItemAtIndex(list.currentIndex - 1)?.url
                if (Tabs.slides(view.url, before)) prepare(view, false) { view.goBack() } else view.goBack()
            }
            tabsOn && active != Tabs.TODAY -> select(Tabs.TODAY, false)
            else -> finish()
        }
    }

    // Lint wants a library for this; the callback registered in onCreate is
    // the platform's own way from Android 13 on, and this one serves the
    // versions before it.
    @SuppressLint("GestureBackNavigation")
    @Deprecated("Before Android 13; later the callback registered in onCreate")
    override fun onBackPressed() {
        if (server.isEmpty()) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        } else {
            goBack()
        }
    }

    companion object {
        private const val REQ_CHOOSE = 1
        private const val REQ_SNAP = 2
        private const val REQ_MIC = 3
        private const val REQ_NOTIFY = 4
        private const val SLIDE_MS = 280L

        // The back gesture while it is made: nothing of it shows, the page
        // goes out over the picture of the one before, or it only gives way.
        private const val BACK_NONE = 0
        private const val BACK_PAGE = 1
        private const val BACK_HINT = 2
    }
}
