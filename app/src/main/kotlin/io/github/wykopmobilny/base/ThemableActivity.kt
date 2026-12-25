package io.github.wykopmobilny.base

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withCreated
import io.github.wykopmobilny.WykopApp
import io.github.wykopmobilny.styles.ApplicableStyleUi
import io.github.wykopmobilny.styles.StylesDependencies
import io.github.wykopmobilny.utils.applyImeInsetsToContent
import io.github.wykopmobilny.utils.applyStatusBarInsets
import io.github.wykopmobilny.utils.syncStatusBarWithScrollingToolbar
import io.github.wykopmobilny.utils.applyStatusBarInsetsToFragmentToolbars
import io.github.wykopmobilny.utils.requireDependency
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import io.github.wykopmobilny.ui.base.android.R as BaseR

internal abstract class ThemableActivity : AppCompatActivity() {
    private val settingsPreferences
        get() = (application as WykopApp).settingsPreferencesApi.get()

    // Ustawienia wygladu zastosowane przy tworzeniu ekranu (do wykrycia zmiany w onResume).
    private var appliedAppearance: AppearanceSnapshot? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val getAppStyle = requireDependency<StylesDependencies>().getAppStyle()
        val initialStyle = runBlocking { getAppStyle().first() }.style
        updateTheme(initialStyle)
        applyStatusBarInsetsToFragmentToolbars(settingsPreferences.fullscreenMode)
        super.onCreate(savedInstanceState ?: intent.getBundleExtra("saved_State"))

        // Bez przezroczystego okna (było potrzebne tylko slidrowi) ekrany są
        // nieprzezroczyste - system pokazuje wtedy predykcyjny "podgląd" poprzedniego
        // ekranu przy cofaniu (Android 13+, enableOnBackInvokedCallback w manifeście).

        lifecycleScope.launch {
            withCreated { }
            val shared = getAppStyle().stateIn(this)
            launch {
                shared
                    .map { it.style }
                    .distinctUntilChanged()
                    .dropWhile { it == initialStyle }
                    .collect {
                        updateTheme(it)
                        recreate()
                    }
            }
        }
    }

    // Wolane przy kazdym setContentView() - rowniez tym opoznionym z ActivityViewBindingDelegate,
    // ktory ustawia content view dopiero po zakonczeniu onCreate().
    override fun onContentChanged() {
        super.onContentChanged()
        findViewById<Toolbar>(io.github.wykopmobilny.R.id.toolbar)?.let { toolbar ->
            toolbar.applyStatusBarInsets()
            toolbar.syncStatusBarWithScrollingToolbar(settingsPreferences.fullscreenMode)
        }
        applyImeInsetsToContent()
    }

    // Ekrany nowego stacku pomijaly nakladke z rozmiarem czcionki (robil ja tylko
    // BaseActivity), wiec ustawienie nie dzialalo tu wcale. Sprawdzamy tez zmiane
    // ustawien wygladu po powrocie - tak samo jak stary stack.
    override fun onResume() {
        super.onResume()
        if (appliedAppearance != settingsPreferences.appearanceSnapshot()) {
            recreate()
        }
    }

    private fun updateTheme(theme: ApplicableStyleUi) {
        val themeRes =
            when (theme) {
                ApplicableStyleUi.Light -> io.github.wykopmobilny.R.style.WykopAppTheme
                ApplicableStyleUi.Dark -> io.github.wykopmobilny.R.style.WykopAppTheme_Dark
                ApplicableStyleUi.DarkAmoled -> io.github.wykopmobilny.R.style.WykopAppTheme_Amoled
            }
        setTheme(themeRes)
        val appearance = settingsPreferences.appearanceSnapshot()
        // getTheme() - parametr `theme` przyslania tu wlasciwosc Activity.
        getTheme().applyFontSize(appearance.fontSize)
        getTheme().applyAmoledTextBrightness(theme, appearance.amoledTextBrightness)
        appliedAppearance = appearance
    }
}
