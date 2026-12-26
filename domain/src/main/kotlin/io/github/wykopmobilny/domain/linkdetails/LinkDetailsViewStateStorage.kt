package io.github.wykopmobilny.domain.linkdetails

import io.github.wykopmobilny.domain.linkdetails.di.LinkDetailsScope
import io.github.wykopmobilny.ui.base.Resource
import io.github.wykopmobilny.ui.base.components.OptionPickerUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@LinkDetailsScope
internal class LinkDetailsViewStateStorage
    @Inject
    constructor() {
        val state = MutableStateFlow(value = LinkDetailsViewState())

        fun update(updater: (LinkDetailsViewState) -> LinkDetailsViewState) {
            state.update(updater)
        }

        fun expandThread(parentId: Long) {
            state.update { it.copy(collapsedIds = it.collapsedIds - parentId) }
        }
    }

data class LinkDetailsViewState(
    val generalResource: Resource = Resource.idle(),
    val relatedResource: Resource = Resource.idle(),
    val spoilerDialog: CharSequence? = null,
    // Tresc (slug) usunietego komentarza pokazywana po tapnieciu w adnotacje.
    val deletedContentDialog: String? = null,
    val expandedComments: Set<Long> = emptySet(),
    val collapsedIds: Set<Long> = emptySet(),
    val loadingReplyThreads: Set<Long> = emptySet(),
    val optionsVisibleIds: Set<Long> = emptySet(),
    val picker: OptionPickerUi? = null,
    val snackbar: String? = null,
    val forciblyShownBlockedComments: Set<Long> = emptySet(),
    val allowedNsfwImages: Set<String> = emptySet(),
)
