package io.github.wykopmobilny.utils

import android.app.Activity
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.color.MaterialColors
import io.github.wykopmobilny.R
import io.github.wykopmobilny.debug.DiagnosticCheckpoint

/**
 * Ustawia gorny padding widoku na rzeczywista wysokosc status bar
 * uzywajac WindowInsetsCompat API zamiast stalej wartosci 24dp.
 *
 * Toolbar wymaga android:fitsSystemWindows="true" w XML,
 * aby view uczestniczyl w dystrybucji window insets.
 * Listener nadpisuje domyslne zachowanie fitsSystemWindows
 * (oraz wewnetrzny listener NavigationView/ScrimInsetsFrameLayout)
 * i aplikuje wylacznie gorny inset status bar.
 */
fun View.applyStatusBarInsets() {
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, windowInsets ->
        // IgnoringVisibility: w podgladzie mediow status bar bywa chowany tapnieciem
        // (MediaChromeController) - padding nie moze wtedy skakac do 0 i z powrotem.
        val statusBarInsets = windowInsets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars())
        view.setPadding(
            view.paddingLeft,
            statusBarInsets.top,
            view.paddingRight,
            view.paddingBottom,
        )
        DiagnosticCheckpoint.log(
            "StatusBarInsets",
            "${view.javaClass.simpleName} paddingTop=${statusBarInsets.top}px applied",
        )
        windowInsets
    }
    ViewCompat.requestApplyInsets(this)
}

/**
 * Dosuwa content aktywnosci nad klawiature ekranowa i belke nawigacji systemowej.
 *
 * Od targetSdk 35 (wymuszony edge-to-edge) manifestowe adjustResize jest ignorowane -
 * okno nie zmniejsza sie po otwarciu IME i klawiatura rysuje sie NA polu odpowiedzi,
 * a belka nawigacji (gesty/3 przyciski) zaslania dolne kontrolki (InputToolbar, FAB).
 * Listener na android.R.id.content odtwarza zachowanie sprzed edge-to-edge: dolny
 * padding = max(IME, navigationBars), boczne = navigationBars (belka w landscape
 * laduje z boku ekranu).
 */
fun AppCompatActivity.applyImeInsetsToContent() {
    val content = findViewById<View>(android.R.id.content) ?: return
    ViewCompat.setOnApplyWindowInsetsListener(content) { view, windowInsets ->
        val imeBottom = windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom
        val navBars = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars())
        val bottom = maxOf(imeBottom, navBars.bottom)
        if (view.paddingBottom != bottom || view.paddingLeft != navBars.left || view.paddingRight != navBars.right) {
            view.setPadding(navBars.left, view.paddingTop, navBars.right, bottom)
            DiagnosticCheckpoint.log(
                "ImeInsets",
                "content paddingBottom=${bottom}px (ime=$imeBottom, nav=${navBars.bottom})",
            )
        }
        windowInsets
    }
    ViewCompat.requestApplyInsets(content)
}

/**
 * Aplikuje inset status bar na toolbarach tworzonych w layoutach fragmentow
 * (np. LinkDetailsFragment). Toolbary z layoutu activity obsluguje
 * onContentChanged() w klasach bazowych - fragmenty tworza swoje widoki
 * pozniej, wiec wymagaja osobnego callbacku.
 */
fun AppCompatActivity.applyStatusBarInsetsToFragmentToolbars(fullscreenMode: Boolean) {
    supportFragmentManager.registerFragmentLifecycleCallbacks(
        object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentViewCreated(
                fm: FragmentManager,
                f: Fragment,
                v: View,
                savedInstanceState: Bundle?,
            ) {
                v.findViewById<Toolbar>(R.id.toolbar)?.let { toolbar ->
                    toolbar.applyStatusBarInsets()
                    toolbar.syncStatusBarWithScrollingToolbar(fullscreenMode)
                }
            }
        },
        true,
    )
}

/**
 * Chowa ikony status bara razem z przewijanym toolbarem, zeby tresc zajmowala caly ekran.
 *
 * - przewijanie w dol: toolbar (scroll|enterAlways) zjezdza z ekranu; gdy zniknie CALY,
 *   chowamy status bar,
 * - przewijanie w gore: najpierw wraca toolbar, a status bar pokazujemy dopiero gdy
 *   toolbar jest w pelni rozwiniety - pojawia sie w miejscu, ktore toolbar mu robi
 *   (gorny padding toolbara = inset status bara liczony IgnoringVisibility, wiec nic
 *   nie skacze przy chowaniu/pokazywaniu).
 *
 * Miedzy skrajnymi pozycjami stan sie nie zmienia (histereza) - brak migotania przy
 * drobnych ruchach palca. Systemowy swipe od gory pokazuje pasek tymczasowo.
 *
 * Dziala, gdy toolbar lezy w dziecku AppBarLayout z flaga SCROLL (sam toolbar na listach
 * albo caly naglowek z toolbarem na profilu); ekrany z przypietym toolbarem sa pomijane.
 */
fun Toolbar.syncStatusBarWithScrollingToolbar(fullscreenMode: Boolean) {
    // Toolbar bezposrednio w AppBarLayout (listy) albo wewnatrz przewijanego naglowka
    // (profil: AppBarLayout > ConstraintLayout[scroll] > toolbar) - liczy sie flaga SCROLL
    // na tym dziecku AppBarLayout, w ktorym siedzi toolbar.
    var scrollingChild: View = this
    var ancestor = parent
    while (ancestor is View && ancestor !is AppBarLayout) {
        scrollingChild = ancestor
        ancestor = ancestor.parent
    }
    val appBar = ancestor as? AppBarLayout ?: return
    val scrollingParams = scrollingChild.layoutParams as? AppBarLayout.LayoutParams ?: return
    val scrollFlags = scrollingParams.scrollFlags
    if (scrollFlags and AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL == 0) return
    if (appBar.getTag(R.id.status_bar_scroll_sync) != null) return
    if (!fullscreenMode) {
        val pinToolbar =
            scrollingChild === this || scrollFlags and AppBarLayout.LayoutParams.SCROLL_FLAG_ENTER_ALWAYS != 0
        if (pinToolbar) {
            scrollingParams.scrollFlags = 0
            scrollingChild.layoutParams = scrollingParams
            appBar.setExpanded(true, false)
        } else {
            appBar.setTag(R.id.status_bar_scroll_sync, true)
            appBar.statusBarForeground =
                ColorDrawable(MaterialColors.getColor(appBar, androidx.appcompat.R.attr.colorPrimaryDark))
            ViewCompat.setOnApplyWindowInsetsListener(scrollingChild) { _, windowInsets -> windowInsets }
            scrollingChild.fitsSystemWindows = true
            appBar.fitsSystemWindows = true
            ViewCompat.requestApplyInsets(appBar)
        }
        DiagnosticCheckpoint.log(
            "StatusBarScroll",
            "fullscreen off: ${if (pinToolbar) "toolbar pinned" else "header scrim"}",
        )
        return
    }
    val activity = context.findActivity() ?: return
    val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

    var statusBarHidden = false
    fun setStatusBarHidden(hidden: Boolean) {
        if (statusBarHidden == hidden) return
        statusBarHidden = hidden
        if (hidden) {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
        DiagnosticCheckpoint.log(
            "StatusBarScroll",
            "${activity.javaClass.simpleName} statusBar ${if (hidden) "hidden" else "shown"}",
        )
    }

    val listener =
        AppBarLayout.OnOffsetChangedListener { layout, verticalOffset ->
            val range = layout.totalScrollRange
            when {
                range <= 0 || verticalOffset == 0 -> setStatusBarHidden(false)
                -verticalOffset >= range -> setStatusBarHidden(true)
            }
        }
    appBar.addOnOffsetChangedListener(listener)
    appBar.setTag(R.id.status_bar_scroll_sync, listener)
    // Widok znika (zamkniety fragment, zmiana zakladki z innym toolbarem) - nie zostawiamy
    // schowanego status bara ekranowi, ktory nie umie go przywrocic.
    appBar.addOnAttachStateChangeListener(
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit

            override fun onViewDetachedFromWindow(v: View) {
                setStatusBarHidden(false)
            }
        },
    )
}

private fun android.content.Context.findActivity(): Activity? {
    var current: android.content.Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
