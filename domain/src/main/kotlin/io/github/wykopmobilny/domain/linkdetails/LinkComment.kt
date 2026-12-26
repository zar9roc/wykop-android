package io.github.wykopmobilny.domain.linkdetails

import io.github.wykopmobilny.data.cache.api.Embed
import io.github.wykopmobilny.data.cache.api.EmbedType
import io.github.wykopmobilny.data.cache.api.UserVote
import io.github.wykopmobilny.domain.profile.UserInfo
import io.github.wykopmobilny.ui.components.widgets.EmbedMediaUi
import kotlinx.datetime.Instant
import java.net.URL

internal data class LinkComment(
    val id: Long,
    val app: String?,
    val body: String,
    val postedAt: Instant,
    val author: UserInfo,
    val plusCount: Int,
    val minusCount: Int,
    val userAction: UserVote?,
    val embed: Embed?,
    val externalEmbedUrl: String?,
    val userFavorite: Boolean,
    // np. "moderator" - komentarz usuniety, API zwraca pusta tresc
    val deletedReason: String?,
    // Przy usunietym komentarzu API dalej zwraca slug - skrocona tresc oryginalu.
    // Tapniecie w adnotacje "Komentarz usuniety" pokazuje ja w dialogu (jak w mikroblogu).
    val slug: String?,
    // Uprawnienia zalogowanego z API v3 (null = API nie podalo).
    val editable: Boolean?,
    val deletable: Boolean?,
    val repliesCount: Int,
) {
    /** Tresc usunietego komentarza do podgladu/kopiowania; null gdy komentarz nie jest usuniety albo brak sluga. */
    val deletedContent: String?
        get() = slug?.takeIf { deletedReason != null && body.isBlank() && it.isNotBlank() }

    val totalCount = plusCount - minusCount
}

internal fun LinkComment.wykopUrl(linkId: Long) = "https://www.wykop.pl/link/$linkId/#comment-$id"

internal fun Embed.toUi(
    useLowQualityImage: Boolean,
    overlay: EmbedMediaUi.Overlay?,
    clickAction: () -> Unit,
    widthToHeightRatio: Float,
) = EmbedMediaUi(
    content =
        when (type) {
            EmbedType.Video -> {
                EmbedMediaUi.Content.PlayableMedia(
                    previewImage = preview,
                    domain = URL(id).userFriendlyDomain(includeTopLevel = false),
                )
            }

            // GIF to obrazek ze znacznikiem w rogu (isAnimated + rozmiar) - jak w komentarzach
            // wpisow. Jako PlayableMedia trafial do WykopEmbedView jako "video" i znacznika nie bylo.
            // Klikniecie i tak idzie przez MediaHandler (AnimatedImage -> ShowGif).
            EmbedType.AnimatedImage,
            EmbedType.StaticImage,
            EmbedType.Unknown,
            -> {
                // Na liscie zawsze wariant preview (w400) - pelna rozdzielczosc (id)
                // laduje dopiero pelnoekranowy podglad po kliknieciu.
                EmbedMediaUi.Content.StaticImage(
                    url = preview,
                )
            }
        },
    size = size.takeIf { useLowQualityImage || type == EmbedType.AnimatedImage },
    overlay = overlay,
    widthToHeightRatio = widthToHeightRatio,
    clickAction = clickAction,
    // id = docelowy URL medium; WykopEmbedView wybiera po nim ikone dostawcy.
    url = id,
    isAnimated = type == EmbedType.AnimatedImage,
)

internal fun URL.userFriendlyDomain(includeTopLevel: Boolean = true): String {
    val parts = host.split(".")
    return if (includeTopLevel) {
        parts.takeLast(2).joinToString(separator = ".")
    } else {
        if (host.endsWith("youtu.be")) {
            "Youtube"
        } else {
            parts.dropLast(1).lastOrNull() ?: host
        }
    }
}
