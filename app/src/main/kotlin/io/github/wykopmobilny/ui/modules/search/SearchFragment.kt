package io.github.wykopmobilny.ui.modules.search

import android.content.Context
import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.View
import android.widget.AdapterView
import androidx.appcompat.widget.SearchView
import androidx.lifecycle.lifecycleScope
import com.google.android.material.tabs.TabLayoutMediator
import io.github.wykopmobilny.R
import io.github.wykopmobilny.api.suggest.SuggestApi
import io.github.wykopmobilny.base.BaseActivity
import io.github.wykopmobilny.base.BaseFragment
import io.github.wykopmobilny.base.BlacklistFilteringAware
import io.github.wykopmobilny.databinding.ActivitySearchBinding
import io.github.wykopmobilny.models.dataclass.Author
import io.github.wykopmobilny.models.dataclass.TagSuggestion
import io.github.wykopmobilny.ui.modules.profile.ProfileActivity
import io.github.wykopmobilny.ui.modules.tag.TagActivity
import io.github.wykopmobilny.ui.search.GetSearchDetails
import io.github.wykopmobilny.ui.search.SearchDependencies
import io.github.wykopmobilny.utils.destroyDependency
import io.github.wykopmobilny.utils.hideKeyboard
import io.github.wykopmobilny.utils.requireDependency
import io.github.wykopmobilny.utils.viewBinding
import io.reactivex.subjects.PublishSubject
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.rx2.await
import kotlinx.coroutines.runBlocking
import javax.inject.Inject
import androidx.appcompat.R as AppcompatR

class SearchFragment :
    BaseFragment(R.layout.activity_search),
    BlacklistFilteringAware {
    companion object {
        private const val SUGGEST_DEBOUNCE_MS = 300L
        private const val HISTORY_LIMIT = 3
        private const val MIXED_LIMIT = 5
        private const val MIN_MIXED_QUERY_LENGTH = 3
        private val SUGGEST_QUERY_REGEX = Regex("[\\p{L}\\p{N}_-]+")

        fun newInstance() = SearchFragment()
    }

    @Inject
    lateinit var suggestApi: SuggestApi

    val querySubject by lazy { PublishSubject.create<String>() }

    private var lastQuery: String? = null

    private lateinit var getSearchDetails: GetSearchDetails
    private lateinit var suggestionsAdapter: SearchSuggestionsListAdapter
    private var suggestJob: Job? = null

    private val binding by viewBinding(ActivitySearchBinding::bind)

    override fun onAttach(context: Context) {
        super.onAttach(context)
        getSearchDetails = context.requireDependency<SearchDependencies>().searchDetails()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(true)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        suggestionsAdapter = SearchSuggestionsListAdapter(requireContext())

        val adapter = SearchPagerAdapter(this)
        binding.pager.adapter = adapter
        binding.pager.offscreenPageLimit = adapter.itemCount
        TabLayoutMediator(binding.tabLayout, binding.pager) { tab, position ->
            tab.setText(adapter.getTitle(position))
        }.attach()

        (activity as BaseActivity).supportActionBar?.setTitle(R.string.search)
    }

    override fun onBlacklistFilteringChanged() {
        lastQuery?.let(querySubject::onNext)
    }

    override fun onCreateOptionsMenu(
        menu: Menu,
        inflater: MenuInflater,
    ) {
        inflater.inflate(R.menu.search_menu, menu)
        val item = menu.findItem(R.id.action_search) ?: return
        val searchView = item.actionView as SearchView

        val autoComplete = searchView.findViewById<SearchView.SearchAutoComplete>(AppcompatR.id.search_src_text)
        autoComplete.apply {
            setAdapter(suggestionsAdapter)
            onItemClickListener =
                AdapterView.OnItemClickListener { _, _, position, _ ->
                    val item = suggestionsAdapter.getItem(position)
                    if (item !is SearchSuggestion.History) {
                        openSuggestion(item)
                        return@OnItemClickListener
                    }
                    val clicked = item.text

                    runBlocking {
                        getSearchDetails()
                            .first()
                            .searchResults
                            .firstOrNull { it.text == clicked }
                            ?.onClick
                            ?.invoke()
                    }
                    searchView.setQuery(clicked, true)
                }
        }

        searchView.setOnQueryTextListener(
            object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String): Boolean {
                    val callback = runBlocking { getSearchDetails().first().onQuerySubmitted } ?: return false

                    callback()
                    searchView.clearFocus()
                    lastQuery = query
                    querySubject.onNext(query)
                    activity?.hideKeyboard()

                    return true
                }

                override fun onQueryTextChange(newText: String?): Boolean {
                    val results =
                        runBlocking {
                            val searchDetails = getSearchDetails().first()
                            searchDetails.onQueryChanged(newText.orEmpty())
                            getSearchDetails().first().searchResults.map { it.text }
                        }
                    updateSuggestions(newText.orEmpty().trim(), results, autoComplete)

                    return true
                }
            },
        )
        searchView.setIconifiedByDefault(false)
        item.expandActionView()
    }

    private fun updateSuggestions(
        query: String,
        historyResults: List<String>,
        autoComplete: SearchView.SearchAutoComplete,
    ) {
        suggestJob?.cancel()
        val usersOnly = query.startsWith("@")
        val tagsOnly = query.startsWith("#")
        val history =
            if (usersOnly || tagsOnly) {
                emptyList()
            } else {
                historyResults.take(HISTORY_LIMIT).map { SearchSuggestion.History(it) }
            }
        suggestionsAdapter.setData(history)

        val term = query.removePrefix("@").removePrefix("#")
        val shouldFetch =
            when {
                term.isEmpty() || !term.matches(SUGGEST_QUERY_REGEX) -> false
                usersOnly || tagsOnly -> true
                else -> term.length >= MIN_MIXED_QUERY_LENGTH
            }
        if (!shouldFetch) return

        suggestJob =
            lifecycleScope.launch {
                delay(SUGGEST_DEBOUNCE_MS)
                val users: Deferred<List<Author>>? =
                    if (!tagsOnly) {
                        async { runCatching { suggestApi.getUserSuggestions(term).await() }.getOrDefault(emptyList()) }
                    } else {
                        null
                    }
                val tags: Deferred<List<TagSuggestion>>? =
                    if (!usersOnly) {
                        async { runCatching { suggestApi.getTagSuggestions(term).await() }.getOrDefault(emptyList()) }
                    } else {
                        null
                    }
                val limit = if (usersOnly || tagsOnly) Int.MAX_VALUE else MIXED_LIMIT
                val userItems = users?.await().orEmpty().take(limit).map { SearchSuggestion.User(it) }
                val tagItems =
                    tags
                        ?.await()
                        .orEmpty()
                        .take(limit)
                        .map { SearchSuggestion.Tag(it.tag.removePrefix("#")) }
                val data = history + userItems + tagItems
                suggestionsAdapter.setData(data)
                if (data.isNotEmpty() && autoComplete.hasFocus() && autoComplete.windowToken != null) {
                    autoComplete.showDropDown()
                }
            }
    }

    private fun openSuggestion(item: SearchSuggestion) {
        val context = context ?: return
        val intent =
            when (item) {
                is SearchSuggestion.User -> ProfileActivity.createIntent(context, item.author.nick)
                is SearchSuggestion.Tag -> TagActivity.createIntent(context, item.tag)
                is SearchSuggestion.History -> return
            }
        suggestJob?.cancel()
        lifecycleScope.launch { getSearchDetails().first().onAddToHistory(item.text) }
        startActivity(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        context?.destroyDependency<SearchDependencies>()
    }
}
