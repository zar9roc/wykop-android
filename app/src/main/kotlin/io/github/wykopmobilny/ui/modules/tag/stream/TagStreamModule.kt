package io.github.wykopmobilny.ui.modules.tag.stream

import dagger.Module
import dagger.Provides
import io.github.wykopmobilny.api.entries.EntriesApi
import io.github.wykopmobilny.api.tag.TagApi
import io.github.wykopmobilny.base.Schedulers
import io.github.wykopmobilny.ui.fragments.entries.EntriesInteractor
import io.github.wykopmobilny.ui.fragments.links.LinksInteractor

@Module
class TagStreamModule {
    @Provides
    fun provideTagStreamPresenter(
        schedulers: Schedulers,
        tagApi: TagApi,
        entriesApi: EntriesApi,
        entriesInteractor: EntriesInteractor,
        linksInteractor: LinksInteractor,
    ) = TagStreamPresenter(schedulers, tagApi, entriesApi, entriesInteractor, linksInteractor)
}
