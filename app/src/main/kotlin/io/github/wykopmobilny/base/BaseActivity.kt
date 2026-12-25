package io.github.wykopmobilny.base

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withCreated
import androidx.appcompat.widget.Toolbar
import dagger.android.AndroidInjection
import dagger.android.DispatchingAndroidInjector
import dagger.android.HasAndroidInjector
import io.github.wykopmobilny.R
import io.github.wykopmobilny.storage.api.SettingsPreferencesApi
import io.github.wykopmobilny.styles.ApplicableStyleUi
import io.github.wykopmobilny.styles.StylesDependencies
import io.github.wykopmobilny.ui.dialogs.showExceptionDialog
import io.github.wykopmobilny.utils.applyStatusBarInsets
import io.github.wykopmobilny.utils.syncStatusBarWithScrollingToolbar
import io.github.wykopmobilny.utils.applyImeInsetsToContent
import io.github.wykopmobilny.utils.applyStatusBarInsetsToFragmentToolbars
import io.github.wykopmobilny.utils.requireDependency
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

/**
 * This class should be extended in all activities in this app. Place global-activity settings here.
 */
abstract class BaseActivity :
    AppCompatActivity(),
    HasAndroidInjector {
    open val enableSwipeBackLayout: Boolean = false
    open val isActivityTransfluent: Boolean = false

    // Pelnoekranowe widoki mediow (photo view, player) nadpisuja na false -
    // padding od belki nawigacji robilby im letterbox zamiast fullscreenu.
    open val applyWindowInsetsToContent: Boolean = true
    var isRunning = false

    @Inject
    lateinit var themeSettingsPreferences: SettingsPreferencesApi

    @Inject
    lateinit var androidInjector: DispatchingAndroidInjector<Any>

    override fun onCreate(savedInstanceState: Bundle?) {
        AndroidInjection.inject(this)
        val getAppStyle = application.requireDependency<StylesDependencies>().getAppStyle()
        val initialStyle = runBlocking { getAppStyle().first() }.style
        initTheme(initialStyle)
        applyStatusBarInsetsToFragmentToolbars(themeSettingsPreferences.fullscreenMode)
        super.onCreate(savedInstanceState)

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
    // ktory ustawia content view dopiero po zakonczeniu onCreate() (findViewById w onCreate zwracalby null).
    override fun onContentChanged() {
        super.onContentChanged()
        findViewById<Toolbar>(R.id.toolbar)?.let { toolbar ->
            toolbar.applyStatusBarInsets()
            toolbar.syncStatusBarWithScrollingToolbar(themeSettingsPreferences.fullscreenMode)
        }
        if (applyWindowInsetsToContent) {
            applyImeInsetsToContent()
        }
    }

    override fun onResume() {
        isRunning = true
        super.onResume()
        // Ustawienia wygladu sa zapiekane przy tworzeniu ekranu (motyw + cache w
        // adapterach), wiec zmiana w ustawieniach nie odswieza otwartych ekranow.
        // Po powrocie porownujemy migawke i przy roznicy odtwarzamy Activity -
        // wczesniej sprawdzany byl tylko rozmiar czcionki, przez co np. zmiana
        // wygladu listy znalezisk dzialala dopiero po ubiciu aplikacji.
        if (appliedAppearance != themeSettingsPreferences.appearanceSnapshot()) {
            recreate()
        }
    }

    override fun onPause() {
        isRunning = false
        super.onPause()
    }

    // Ustawienia wygladu zastosowane przy ostatnim initTheme (do wykrycia zmiany w onResume).
    private var appliedAppearance: AppearanceSnapshot? = null

    // This function initializes activity theme based on settings
    private fun initTheme(style: ApplicableStyleUi) {
        updateTheme(style)
        appliedAppearance = themeSettingsPreferences.appearanceSnapshot()
        // Tylko realne nakładki (media-viewery) są przezroczyste. enableSwipeBackLayout
        // było kiedyś tłem dla slidra - po jego usunięciu NIE robi już okna
        // przezroczystym, żeby ekran był nieprzezroczysty i system pokazywał
        // predykcyjny podgląd poprzedniego ekranu przy cofaniu (spójnie z resztą).
        if (isActivityTransfluent) {
            theme.applyStyle(R.style.TransparentActivityTheme, true)
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        theme.applyFontSize(themeSettingsPreferences.fontSize)
        theme.applyAmoledTextBrightness(style, themeSettingsPreferences.amoledTextBrightness)
    }

    private fun updateTheme(newTheme: ApplicableStyleUi) {
        val appTheme =
            when (newTheme) {
                ApplicableStyleUi.Light -> R.style.WykopAppTheme
                ApplicableStyleUi.Dark -> R.style.WykopAppTheme_Dark
                ApplicableStyleUi.DarkAmoled -> R.style.WykopAppTheme_Amoled
            }
        setTheme(appTheme)
    }

    fun showErrorDialog(e: Throwable) {
        if (isRunning) showExceptionDialog(e)
    }

    override fun androidInjector() = androidInjector
}
