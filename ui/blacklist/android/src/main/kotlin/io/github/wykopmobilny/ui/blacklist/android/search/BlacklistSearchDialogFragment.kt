package io.github.wykopmobilny.ui.blacklist.android.search

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import io.github.wykopmobilny.kotlin.blacklistNameKey
import io.github.wykopmobilny.kotlin.isOnBlacklist
import io.github.wykopmobilny.kotlin.normalizeBlacklistDomain
import io.github.wykopmobilny.kotlin.shouldOfferTypedBlacklistName
import io.github.wykopmobilny.ui.blacklist.BlacklistDependencies
import io.github.wykopmobilny.ui.blacklist.BlacklistedDetailsUi
import io.github.wykopmobilny.ui.blacklist.BlacklistedElementUi
import io.github.wykopmobilny.ui.blacklist.GetBlacklistDetails
import io.github.wykopmobilny.ui.blacklist.android.R
import io.github.wykopmobilny.ui.blacklist.android.databinding.DialogBlacklistSearchBinding
import io.github.wykopmobilny.ui.blacklist.android.page.BlacklistPageType
import io.github.wykopmobilny.utils.requireDependency
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import io.github.wykopmobilny.ui.base.android.R as BaseR

internal class BlacklistSearchDialogFragment : AppCompatDialogFragment(R.layout.dialog_blacklist_search) {
    private lateinit var getBlacklistDetails: GetBlacklistDetails
    private var binding: DialogBlacklistSearchBinding? = null
    private var adapter: BlacklistSearchAdapter? = null
    private var page: BlacklistedDetailsUi.ElementPage? = null
    private var query = ""
    private var suggestions = emptyList<String>()
    private var suggestStatus = SuggestStatus.Idle
    private var suggestJob: Job? = null
    private val pending = mutableMapOf<String, BlacklistSearchRow>()

    private val pageType by lazy {
        BlacklistPageType.valueOf(requireArguments().getString(ARG_TYPE) ?: BlacklistPageType.USERS.name)
    }

    private val prefix
        get() =
            when (pageType) {
                BlacklistPageType.USERS -> "@"
                BlacklistPageType.TAGS -> "#"
                BlacklistPageType.DOMAINS -> ""
            }

    override fun onAttach(context: Context) {
        getBlacklistDetails = context.requireDependency<BlacklistDependencies>().blacklistDetails()
        super.onAttach(context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_FRAME, R.style.ThemeOverlay_Blacklist_FullScreenDialog)
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        val binding = DialogBlacklistSearchBinding.bind(view).also { binding = it }

        requireDialog().window?.let { window ->
            WindowCompat.setDecorFitsSystemWindows(window, false)
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE,
            )
        }
        ViewCompat.setOnApplyWindowInsetsListener(view) { root, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            binding.toolbar.updatePadding(top = bars.top)
            root.updatePadding(left = bars.left, right = bars.right, bottom = maxOf(ime.bottom, bars.bottom))
            insets
        }

        binding.toolbar.setNavigationOnClickListener { dismiss() }

        val adapter =
            BlacklistSearchAdapter(
                iconRes =
                    when (pageType) {
                        BlacklistPageType.USERS -> BaseR.drawable.ic_profile
                        BlacklistPageType.TAGS -> R.drawable.ic_blacklist_tag
                        BlacklistPageType.DOMAINS -> R.drawable.ic_blacklist_domain
                    },
                onBlock = ::block,
            ).also { adapter = it }
        binding.results.layoutManager = LinearLayoutManager(view.context)
        binding.results.itemAnimator = null
        binding.results.adapter = adapter

        binding.input.setHint(
            when (pageType) {
                BlacklistPageType.USERS -> R.string.blacklist_search_user_hint
                BlacklistPageType.TAGS -> R.string.blacklist_search_tag_hint
                BlacklistPageType.DOMAINS -> R.string.blacklist_search_domain_hint
            },
        )
        if (pageType == BlacklistPageType.DOMAINS) {
            binding.input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            binding.input.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        }
        binding.input.setOnEditorActionListener { _, actionId, _ ->
            when {
                actionId == EditorInfo.IME_ACTION_DONE && pageType == BlacklistPageType.DOMAINS -> {
                    adapter.currentList.firstOrNull()?.let(::block)
                    true
                }

                else -> false
            }
        }
        binding.input.doAfterTextChanged { editable -> onQueryChanged(editable?.toString().orEmpty()) }
        binding.input.requestFocus()
        binding.retry.setOnClickListener { loadSuggestions(debounce = false) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                getBlacklistDetails()
                    .map { ui ->
                        when (pageType) {
                            BlacklistPageType.USERS -> ui.users
                            BlacklistPageType.DOMAINS -> ui.domains
                            BlacklistPageType.TAGS -> ui.tags
                        }
                    }.collect { newPage ->
                        val first = page == null
                        page = newPage
                        announceFinished(newPage)
                        if (first) loadSuggestions(debounce = false) else render()
                    }
            }
        }
    }

    override fun onDestroyView() {
        suggestJob?.cancel()
        binding = null
        adapter = null
        super.onDestroyView()
    }

    private fun onQueryChanged(text: String) {
        val newQuery = text.trim().removePrefix(prefix).trim()
        if (newQuery == query) return
        query = newQuery
        loadSuggestions(debounce = true)
    }

    private fun loadSuggestions(debounce: Boolean) {
        suggestJob?.cancel()
        val suggest = page?.add?.suggestions
        val currentQuery = query
        if (suggest == null || currentQuery.length < MIN_QUERY_LENGTH) {
            suggestions = emptyList()
            suggestStatus = SuggestStatus.Idle
            render()
            return
        }
        suggestStatus = SuggestStatus.Loading
        render()
        suggestJob =
            viewLifecycleOwner.lifecycleScope.launch {
                if (debounce) delay(SUGGESTION_DEBOUNCE_MS)
                try {
                    suggestions = suggest(currentQuery)
                    suggestStatus = SuggestStatus.Loaded
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (ignored: Exception) {
                    suggestions = emptyList()
                    suggestStatus = SuggestStatus.Error
                }
                render()
            }
    }

    private fun block(row: BlacklistSearchRow) {
        if (!row.canBlock) return
        val add = page?.add ?: return
        pending[blacklistNameKey(row.name)] = row
        add.submit(row.name)
    }

    private fun announceFinished(page: BlacklistedDetailsUi.ElementPage) {
        val host = binding?.snackbarHost ?: return
        val finished = pending.filterKeys { page.add.states[it] != BlacklistedDetailsUi.AddStateUi.InProgress }
        finished.forEach { (key, row) ->
            pending.remove(key)
            if (page.add.states[key] == BlacklistedDetailsUi.AddStateUi.Done) {
                Snackbar
                    .make(host, getString(R.string.blacklist_search_blocked_name, row.label), Snackbar.LENGTH_LONG)
                    .setAction(R.string.blacklist_search_undo) { this.page?.add?.undo(row.name) }
                    .show()
            }
        }
    }

    private fun statusOf(
        name: String,
        page: BlacklistedDetailsUi.ElementPage,
    ): BlacklistSearchRow.Status {
        val key = blacklistNameKey(name)
        val addState = page.add.states[key]
        val removing = page.elements.any { it.state is BlacklistedElementUi.StateUi.InProgress && blacklistNameKey(it.name) == key }
        return when {
            addState == BlacklistedDetailsUi.AddStateUi.InProgress || removing -> BlacklistSearchRow.Status.InProgress
            isOnBlacklist(name, page.elements.map { it.name }) ->
                if (addState == BlacklistedDetailsUi.AddStateUi.Done) BlacklistSearchRow.Status.Done else BlacklistSearchRow.Status.OnList
            addState == BlacklistedDetailsUi.AddStateUi.Failed -> BlacklistSearchRow.Status.Failed
            else -> BlacklistSearchRow.Status.Available
        }
    }

    private fun render() {
        val binding = binding ?: return
        val page = page ?: return
        val rows: List<BlacklistSearchRow>
        val message: Int?
        if (pageType == BlacklistPageType.DOMAINS) {
            val domain = normalizeBlacklistDomain(query)
            rows =
                listOfNotNull(
                    domain?.let {
                        BlacklistSearchRow(
                            id = TYPED_ROW_ID,
                            name = it,
                            label = it,
                            title = getString(R.string.blacklist_search_block_typed, it),
                            status = statusOf(it, page),
                        )
                    },
                )
            message =
                when {
                    query.isEmpty() -> R.string.blacklist_search_domain_prompt
                    domain == null -> R.string.blacklist_search_domain_invalid
                    else -> null
                }
        } else if (query.length < MIN_QUERY_LENGTH) {
            rows = emptyList()
            message = R.string.blacklist_search_min_chars
        } else {
            val typed =
                BlacklistSearchRow(
                    id = TYPED_ROW_ID,
                    name = query,
                    label = prefix + query,
                    title = getString(R.string.blacklist_search_add_typed, prefix + query),
                    status = statusOf(query, page),
                )
            rows =
                listOfNotNull(typed.takeIf { shouldOfferTypedBlacklistName(query, suggestions) }) +
                suggestions.distinct().map { name ->
                    BlacklistSearchRow(
                        id = SUGGESTION_ROW_ID_PREFIX + name,
                        name = name,
                        label = prefix + name,
                        title = name,
                        status = statusOf(name, page),
                    )
                }
            message =
                when {
                    suggestStatus == SuggestStatus.Error -> R.string.blacklist_search_error
                    suggestStatus == SuggestStatus.Loaded && suggestions.isEmpty() -> R.string.blacklist_search_no_results
                    else -> null
                }
        }
        adapter?.submitList(rows)
        binding.progress.isInvisible = suggestStatus != SuggestStatus.Loading
        binding.message.isVisible = message != null
        message?.let(binding.message::setText)
        binding.retry.isVisible = message == R.string.blacklist_search_error
    }

    private enum class SuggestStatus { Idle, Loading, Loaded, Error }

    companion object {
        private const val ARG_TYPE = "type"
        private const val SUGGESTION_DEBOUNCE_MS = 300L
        private const val MIN_QUERY_LENGTH = 2
        private const val TYPED_ROW_ID = "typed"
        private const val SUGGESTION_ROW_ID_PREFIX = "suggestion:"

        fun newInstance(type: BlacklistPageType) =
            BlacklistSearchDialogFragment().apply {
                arguments = bundleOf(ARG_TYPE to type.name)
            }
    }
}
