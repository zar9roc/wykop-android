package io.github.wykopmobilny.ui.modules.tag.stream

import android.os.Bundle
import android.view.View
import io.github.wykopmobilny.base.BaseEntryLinkFragment
import io.github.wykopmobilny.models.dataclass.EntryLink
import io.github.wykopmobilny.ui.modules.tag.TagActivity
import io.github.wykopmobilny.ui.modules.tag.TagFilterableFragment
import javax.inject.Inject

class TagStreamFragment :
    BaseEntryLinkFragment(),
    TagStreamView,
    TagFilterableFragment {
    companion object {
        private const val EXTRA_TAG = "EXTRA_TAG"
        private const val EXTRA_TYPE = "EXTRA_TYPE"

        fun newInstance(
            tag: String,
            type: String,
        ): androidx.fragment.app.Fragment {
            val fragment = TagStreamFragment()
            val data = Bundle()
            data.putString(EXTRA_TAG, tag)
            data.putString(EXTRA_TYPE, type)
            fragment.arguments = data
            return fragment
        }
    }

    @Inject
    lateinit var presenter: TagStreamPresenter

    override var loadDataListener: (Boolean) -> Unit = { presenter.loadData(it) }

    private val streamType by lazy { requireArguments().getString(EXTRA_TYPE)!! }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        presenter.subscribe(this)
        presenter.tag = requireArguments().getString(EXTRA_TAG)!!
        presenter.type = streamType
        (activity as? TagActivity)?.let {
            presenter.sort = it.tagSort
            presenter.year = it.tagArchiveYear
            presenter.month = it.tagArchiveMonth
            presenter.multimedia = it.tagMultimedia
        }
        entriesAdapter.entryActionListener = presenter
        entriesAdapter.linkActionListener = presenter
        entriesAdapter.loadNewDataListener = { loadDataListener(false) }
        presenter.loadData(true)
    }

    override fun applyTagFilter(
        sort: String,
        year: Int?,
        month: Int?,
        multimedia: Boolean,
    ) {
        presenter.sort = sort
        presenter.year = year
        presenter.month = month
        presenter.multimedia = multimedia
        if (view != null) {
            binding.swipeRefresh.isRefreshing = true
        }
        presenter.loadData(true)
    }

    override fun addItems(
        items: List<EntryLink>,
        shouldRefresh: Boolean,
    ) {
        showSearchEmptyView = false
        super.addItems(items, shouldRefresh)
    }

    override fun disableLoading() {
        super.disableLoading()
        (activity as? TagActivity)?.bindEmptyState(binding.empty, streamType)
    }

    override fun onDestroyView() {
        presenter.unsubscribe()
        super.onDestroyView()
    }
}
