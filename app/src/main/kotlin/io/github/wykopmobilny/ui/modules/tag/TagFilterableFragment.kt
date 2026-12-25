package io.github.wykopmobilny.ui.modules.tag

/**
 * Implementowane przez zakladki tagu. Pozwala aktywnosci (ktora jest wlascicielem
 * filtrow) narzucic wspolny stan - sortowanie (najnowsze/najlepsze), opcjonalne
 * archiwum (rok + opcjonalny miesiac) i "tylko multimedia" - na wszystkie zakladki
 * i przeladowac liste.
 */
interface TagFilterableFragment {
    fun applyTagFilter(
        sort: String,
        year: Int?,
        month: Int?,
        multimedia: Boolean,
    )
}
