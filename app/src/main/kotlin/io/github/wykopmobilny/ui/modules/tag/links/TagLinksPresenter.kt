package io.github.wykopmobilny.ui.modules.tag.links

import io.github.wykopmobilny.api.tag.TagApi
import io.github.wykopmobilny.base.BasePresenter
import io.github.wykopmobilny.base.Schedulers
import io.github.wykopmobilny.models.dataclass.Link
import io.github.wykopmobilny.ui.fragments.links.LinkActionListener
import io.github.wykopmobilny.ui.fragments.links.LinksInteractor
import io.github.wykopmobilny.utils.intoComposite
import io.reactivex.Single

class TagLinksPresenter(
    val schedulers: Schedulers,
    val tagApi: TagApi,
    val linksInteractor: LinksInteractor,
) : BasePresenter<TagLinksView>(),
    LinkActionListener {
    var page: String? = null
    private var pageNumber = 1
    var tag = ""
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
            .getTagLinks(tag, page, sort, year, month, multimedia)
            .subscribeOn(schedulers.backgroundThread())
            .observeOn(schedulers.mainThread())
            .subscribe(
                {
                    if (it.entries.isNotEmpty()) {
                        page = it.nextPage ?: (++pageNumber).toString()
                        view?.addItems(it.entries, shouldRefresh)
                    } else {
                        if (shouldRefresh) view?.addItems(emptyList(), true)
                        view?.disableLoading()
                    }
                },
                { if (shouldRefresh) view?.showErrorDialog(it) else view?.showLoadMoreError(it) },
            ).intoComposite(compositeObservable)
    }

    override fun dig(link: Link) {
        linksInteractor.dig(link).processLinkSingle(link)
    }

    override fun bury(
        link: Link,
        reason: Int,
    ) {
        linksInteractor.bury(link, reason).processLinkSingle(link)
    }

    override fun removeVote(link: Link) {
        linksInteractor.voteRemove(link).processLinkSingle(link)
    }

    fun Single<Link>.processLinkSingle(link: Link) {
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
