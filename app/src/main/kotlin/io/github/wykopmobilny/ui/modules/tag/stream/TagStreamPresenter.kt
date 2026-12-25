package io.github.wykopmobilny.ui.modules.tag.stream

import io.github.wykopmobilny.api.entries.EntriesApi
import io.github.wykopmobilny.api.tag.TagApi
import io.github.wykopmobilny.base.BasePresenter
import io.github.wykopmobilny.base.Schedulers
import io.github.wykopmobilny.models.dataclass.Entry
import io.github.wykopmobilny.models.dataclass.Link
import io.github.wykopmobilny.ui.fragments.entries.EntriesInteractor
import io.github.wykopmobilny.ui.fragments.entries.EntryActionListener
import io.github.wykopmobilny.ui.fragments.links.LinkActionListener
import io.github.wykopmobilny.ui.fragments.links.LinksInteractor
import io.github.wykopmobilny.utils.intoComposite
import io.reactivex.Single

class TagStreamPresenter(
    val schedulers: Schedulers,
    val tagApi: TagApi,
    val entriesApi: EntriesApi,
    val entriesInteractor: EntriesInteractor,
    val linksInteractor: LinksInteractor,
) : BasePresenter<TagStreamView>(),
    EntryActionListener,
    LinkActionListener {
    var page: String? = null
    private var pageNumber = 1
    var tag = ""
    var type = ""
    var sort: String? = null
    var year: Int? = null
    var month: Int? = null
    var multimedia = false

    fun loadData(shouldRefresh: Boolean) {
        if (shouldRefresh) {
            page = null
            pageNumber = 1
        }
        tagApi
            .getTagStream(tag, type, page, sort, year, month, multimedia)
            .subscribeOn(schedulers.backgroundThread())
            .observeOn(schedulers.mainThread())
            .subscribe(
                {
                    if (it.items.isNotEmpty()) {
                        page = it.nextPage ?: (++pageNumber).toString()
                        view?.addItems(it.items, shouldRefresh)
                    } else {
                        if (shouldRefresh) view?.addItems(emptyList(), true)
                        view?.disableLoading()
                    }
                },
                { if (shouldRefresh) view?.showErrorDialog(it) else view?.showLoadMoreError(it) },
            ).intoComposite(compositeObservable)
    }

    override fun voteEntry(entry: Entry) = entriesInteractor.voteEntry(entry).processEntrySingle(entry)

    override fun unvoteEntry(entry: Entry) = entriesInteractor.unvoteEntry(entry).processEntrySingle(entry)

    override fun markFavorite(entry: Entry) = entriesInteractor.markFavorite(entry).processEntrySingle(entry)

    override fun deleteEntry(entry: Entry) = entriesInteractor.deleteEntry(entry).processEntrySingle(entry)

    override fun observeDiscussion(entry: Entry) = entriesInteractor.observeDiscussion(entry).processEntrySingle(entry)

    override fun voteSurvey(
        entry: Entry,
        index: Int,
    ) = entriesInteractor.voteSurvey(entry, index).processEntrySingle(entry)

    override fun getVoters(entry: Entry) {
        view?.openVotersMenu()
        entriesApi
            .getEntryVoters(entry.id)
            .subscribeOn(schedulers.backgroundThread())
            .observeOn(schedulers.mainThread())
            .subscribe(
                { view?.showVoters(it) },
                { view?.showErrorDialog(it) },
            ).intoComposite(compositeObservable)
    }

    override fun dig(link: Link) = linksInteractor.dig(link).processLinkSingle(link)

    override fun bury(
        link: Link,
        reason: Int,
    ) = linksInteractor.bury(link, reason).processLinkSingle(link)

    override fun removeVote(link: Link) = linksInteractor.voteRemove(link).processLinkSingle(link)

    private fun Single<Entry>.processEntrySingle(entry: Entry) {
        this
            .subscribeOn(schedulers.backgroundThread())
            .observeOn(schedulers.mainThread())
            .subscribe(
                { view?.updateEntry(it) },
                {
                    view?.showErrorDialog(it)
                    view?.updateEntry(entry)
                },
            ).intoComposite(compositeObservable)
    }

    private fun Single<Link>.processLinkSingle(link: Link) {
        this
            .subscribeOn(schedulers.backgroundThread())
            .observeOn(schedulers.mainThread())
            .subscribe(
                { view?.updateLink(it) },
                {
                    view?.showErrorDialog(it)
                    view?.updateLink(link)
                },
            ).intoComposite(compositeObservable)
    }
}
