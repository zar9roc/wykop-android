package io.github.wykopmobilny.api.tag

import io.github.wykopmobilny.api.responses.ObserveStateResponse
import io.github.wykopmobilny.api.responses.ObservedTagResponse
import io.github.wykopmobilny.api.responses.TagMetaResponse
import io.github.wykopmobilny.models.dataclass.TagEntries
import io.github.wykopmobilny.models.dataclass.TagLinks
import io.github.wykopmobilny.models.dataclass.TagStream
import io.reactivex.Single

interface TagApi {
    fun getTagEntries(
        tag: String,
        page: String?,
        sort: String?,
        year: Int?,
        month: Int?,
        multimedia: Boolean,
    ): Single<TagEntries>

    fun getTagLinks(
        tag: String,
        page: String?,
        sort: String?,
        year: Int?,
        month: Int?,
        multimedia: Boolean,
    ): Single<TagLinks>

    fun getTagStream(
        tag: String,
        type: String,
        page: String?,
        sort: String?,
        year: Int?,
        month: Int?,
        multimedia: Boolean,
    ): Single<TagStream>

    fun getTagDetails(tag: String): Single<TagMetaResponse>

    fun observe(tag: String): Single<ObserveStateResponse>

    fun unobserve(tag: String): Single<ObserveStateResponse>

    fun block(tag: String): Single<ObserveStateResponse>

    fun unblock(tag: String): Single<ObserveStateResponse>

    fun getObservedTags(): Single<List<ObservedTagResponse>>
}
