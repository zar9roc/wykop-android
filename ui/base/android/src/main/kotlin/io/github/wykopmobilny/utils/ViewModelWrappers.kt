package io.github.wykopmobilny.utils

import android.app.Application
import androidx.fragment.app.Fragment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

inline fun <reified TDependency : Any> Fragment.viewModelWrapperFactory() =
    object : ViewModelProvider.AndroidViewModelFactory(context?.applicationContext as Application) {
        @kotlin.Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>) =
            viewModelWrapper<TDependency>(context?.applicationContext as Application) as T
    }

inline fun <TKey : Any, reified TDependency : Any> Fragment.viewModelWrapperFactoryKeyed(key: TKey) =
    object : ViewModelProvider.AndroidViewModelFactory(context?.applicationContext as Application) {
        @kotlin.Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>) =
            viewModelWrapperKeyed<TKey, TDependency>(context?.applicationContext as Application, key) as T
    }

inline fun <TKey : Any, reified TDependency : Any> viewModelWrapperKeyed(
    application: Application,
    key: TKey,
) = object : InjectableViewModel<TDependency>(application) {
    override val dependency = getApplication<Application>().requireKeyedDependency<TDependency>(key = key)

    init {
        ScopeOwners.acquire(TDependency::class to key)
    }

    override fun onCleared() {
        super.onCleared()
        if (ScopeOwners.release(TDependency::class to key)) {
            getApplication<Application>().destroyKeyedDependency<TDependency>(key = key)
        }
    }
}

inline fun <reified TDependency : Any> viewModelWrapper(application: Application) =
    object : InjectableViewModel<TDependency>(application) {
        override val dependency = getApplication<Application>().requireDependency<TDependency>()

        init {
            ScopeOwners.acquire(TDependency::class)
        }

        override fun onCleared() {
            super.onCleared()
            if (ScopeOwners.release(TDependency::class)) {
                getApplication<Application>().destroyDependency<TDependency>()
            }
        }
    }

abstract class InjectableViewModel<TDependency : Any>(
    application: Application,
) : AndroidViewModel(application) {
    abstract val dependency: TDependency

    public override fun onCleared() {
        super.onCleared()
    }
}

/**
 * Licznik ViewModeli korzystajacych z tego samego scope'u. Scope'y sa wspoldzielone
 * per klucz (getOrPut), wiec dwa ekrany z tym samym kluczem (np. ponownie otwarty
 * feed Gorace albo ten sam wpis otwarty drugi raz) dostaja ten sam scope. Bez licznika
 * onCleared() starszego ekranu niszczyl scope nowszego - kolejne akcje (doladowanie
 * strony, odswiezenie, sortowanie) gubily sie z "launchScoped didn't find scope".
 * Scope niszczymy dopiero, gdy zwolni go ostatni wlasciciel.
 */
@PublishedApi
internal object ScopeOwners {
    private val counts = mutableMapOf<Any, Int>()

    @Synchronized
    fun acquire(key: Any) {
        counts[key] = (counts[key] ?: 0) + 1
    }

    /** @return true, gdy byl to ostatni wlasciciel i scope mozna zniszczyc. */
    @Synchronized
    fun release(key: Any): Boolean {
        val remaining = (counts[key] ?: 1) - 1
        if (remaining <= 0) counts.remove(key) else counts[key] = remaining
        return remaining <= 0
    }
}
