package io.github.wykopmobilny.ui.modules.input.link.edit

import io.github.wykopmobilny.api.PhotoSource
import io.github.wykopmobilny.api.links.LinksApi
import io.github.wykopmobilny.base.Schedulers
import io.github.wykopmobilny.ui.modules.input.BaseInputView
import io.github.wykopmobilny.ui.modules.input.InputPresenter
import io.github.wykopmobilny.utils.intoComposite

class LinkCommentEditPresenter(
    val schedulers: Schedulers,
    val linksApi: LinksApi,
) : InputPresenter<BaseInputView>() {
    var linkCommentId: Long = -1
    var linkId: Long = -1

    override fun send(
        photos: List<PhotoSource>,
        containsAdultContent: Boolean,
        embedUrl: String?,
    ) {
        view?.showProgressBar = true
        linksApi
            .commentEdit(
                body = view?.textBody!!,
                linkId = linkId,
                commentId = linkCommentId,
                photos = photos,
                plus18 = containsAdultContent,
                embedUrl = embedUrl,
            )
            .subscribeOn(schedulers.backgroundThread())
            .observeOn(schedulers.mainThread())
            .subscribe(
                { view?.exitActivity() },
                {
                    view?.showProgressBar = false
                    view?.showErrorDialog(it)
                },
            ).intoComposite(compositeObservable)
    }
}
