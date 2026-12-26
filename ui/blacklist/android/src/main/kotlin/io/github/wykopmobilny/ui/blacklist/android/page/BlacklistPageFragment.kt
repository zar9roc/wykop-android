package io.github.wykopmobilny.ui.blacklist.android.page

import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.wykopmobilny.ui.blacklist.BlacklistDependencies
import io.github.wykopmobilny.ui.blacklist.GetBlacklistDetails
import io.github.wykopmobilny.ui.blacklist.android.R
import io.github.wykopmobilny.ui.blacklist.android.databinding.FragmentPageBinding
import io.github.wykopmobilny.utils.requireDependency
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal enum class BlacklistPageType { USERS, DOMAINS, TAGS }

internal class BlacklistPageFragment : Fragment(R.layout.fragment_page) {
    lateinit var getBlacklistDetails: GetBlacklistDetails

    private val pageType by lazy {
        BlacklistPageType.valueOf(requireArguments().getString(ARG_TYPE) ?: BlacklistPageType.USERS.name)
    }

    override fun onAttach(context: Context) {
        getBlacklistDetails = context.requireDependency<BlacklistDependencies>().blacklistDetails()
        super.onAttach(context)
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        val binding = FragmentPageBinding.bind(view)

        binding.list.layoutManager = LinearLayoutManager(view.context)
        binding.list.addItemDecoration(DividerItemDecoration(view.context, LinearLayoutManager.VERTICAL))
        val adapter = BlacklistPageAdapter()
        binding.list.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                getBlacklistDetails()
                    .map { ui ->
                        when (pageType) {
                            BlacklistPageType.USERS -> ui.users
                            BlacklistPageType.DOMAINS -> ui.domains
                            BlacklistPageType.TAGS -> ui.tags
                        }
                    }.collect { page ->
                        binding.swipeRefresh.isRefreshing = page.isLoading
                        binding.swipeRefresh.setOnRefreshListener { page.refreshAction() }
                        adapter.submitList(page.elements)
                        binding.emptyView.isVisible = !page.isLoading && page.elements.isEmpty()
                    }
            }
        }
    }

    companion object {
        private const val ARG_TYPE = "type"

        fun newInstance(type: BlacklistPageType) =
            BlacklistPageFragment().apply {
                arguments = bundleOf(ARG_TYPE to type.name)
            }
    }
}
