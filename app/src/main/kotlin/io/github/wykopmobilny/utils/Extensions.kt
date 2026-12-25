package io.github.wykopmobilny.utils

import android.app.Activity
import android.content.ContentResolver
import android.content.ContextWrapper
import android.net.Uri
import android.provider.OpenableColumns
import android.text.SpannableStringBuilder
import android.view.View
import android.widget.ImageView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import com.bumptech.glide.Glide
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.signature.ObjectKey
import io.github.wykopmobilny.kotlin.withImageParams as sharedWithImageParams
import io.github.wykopmobilny.utils.api.parseDate
import io.github.wykopmobilny.utils.recyclerview.ViewHolderDependentItemDecorator
import kotlinx.datetime.Instant
import org.ocpsoft.prettytime.PrettyTime
import java.time.Duration
import java.time.format.DateTimeParseException
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

fun SpannableStringBuilder.appendNewSpan(
    text: CharSequence,
    what: Any,
    flags: Int,
): SpannableStringBuilder {
    val start = length
    append(text)
    setSpan(what, start, length, flags)
    return this
}

fun View.getActivityContext(): Activity? {
    var context = context
    while (context is ContextWrapper) {
        if (context is Activity) {
            return context
        }
        context = context.baseContext
    }
    return null
}

fun RecyclerView.prepare() {
    setItemViewCacheSize(20)
    layoutManager = LinearLayoutManager(context)
    (itemAnimator as SimpleItemAnimator).supportsChangeAnimations = false
    addItemDecoration(ViewHolderDependentItemDecorator(context))
}

fun RecyclerView.prepareNoDivider() {
    setItemViewCacheSize(20)
    layoutManager = LinearLayoutManager(context)
}

/**
 * Dodaje parametry renderowania do URL obrazka.
 * Format: [adres bez rozszerzenia],[parametry][rozszerzenie]
 *
 * Przykłady:
 * - "https://example.com/image.jpg".withImageParams("w220h142") -> "https://example.com/image,w220h142.jpg"
 * - "https://example.com/image.jpg".withImageParams("w400") -> "https://example.com/image,w400.jpg"
 * - "https://example.com/image.jpg".withImageParams("q80") -> "https://example.com/image,q80.jpg"
 * - "https://example.com/image.jpg".withImageParams(null) -> "https://example.com/image.jpg"
 *
 * @param params Parametry renderowania (np. "w220h142", "w400", "q80") lub null dla oryginalnego URL
 * @return URL z dodanymi parametrami lub oryginalny URL jeśli params jest null lub brak rozszerzenia
 */
fun String.withImageParams(params: String?): String = sharedWithImageParams(params)

/**
 * Transformuje URL obrazka na format z miniaturą dla widoków głównych.
 * Format: [adres bez rozszerzenia],w220h142[rozszerzenie]
 *
 * Przykład:
 * "https://example.com/image.jpg" -> "https://example.com/image,w220h142.jpg"
 *
 * @deprecated Użyj withImageParams("w220h142") dla większej elastyczności
 */
fun String.toThumbnailUrl(): String = withImageParams("w220h142")

/**
 * Ładuje obrazek do ImageView z opcjonalnymi parametrami renderowania.
 *
 * @param url URL obrazka do załadowania
 * @param renderParams Opcjonalne parametry renderowania obrazka (np. "w220h142", "w400", "q80").
 *                     Jeśli null, ładuje obraz w najwyższej jakości.
 * @param signature Opcjonalna sygnatura dla cache invalidation
 *
 * Przykłady użycia:
 * - imageView.loadImage(url) // Pełny rozmiar
 * - imageView.loadImage(url, renderParams = "w220h142") // Miniatura dla strony głównej
 * - imageView.loadImage(url, renderParams = "w400") // Obrazek dla mikroblogu
 * - imageView.loadImage(url, renderParams = "q80") // Awatar użytkownika
 */
fun ImageView.loadImage(
    url: String,
    renderParams: String? = null,
    signature: Int? = null,
    @androidx.annotation.DrawableRes placeholder: Int? = null,
) {
    // Pusty URL: pokaż placeholder (np. brak awatara), inaczej zostaw widok bez zmian.
    if (url.isBlank()) {
        placeholder?.let { setImageResource(it) }
        return
    }

    val finalUrl = url.withImageParams(renderParams)

    var request = Glide.with(context).load(finalUrl)
    if (placeholder != null) {
        request = request.placeholder(placeholder).error(placeholder)
    }
    if (signature != null) {
        request = request.apply(RequestOptions().signature(ObjectKey(signature)))
    }
    request.into(this)
}

fun ImageView.loadSvgIcon(
    url: String,
    @androidx.annotation.ColorInt tint: Int? = null,
) {
    if (url.isBlank()) return
    val paint =
        tint?.let {
            android.graphics.Paint().apply {
                colorFilter = android.graphics.PorterDuffColorFilter(it, android.graphics.PorterDuff.Mode.SRC_IN)
            }
        }
    setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, paint)
    Glide
        .with(context)
        .`as`(android.graphics.drawable.PictureDrawable::class.java)
        .load(url)
        .into(this)
}

/**
 * Ładuje obrazek w formie miniatury (w220h142) dla widoków głównych
 * (Strona Główna, Wykopalisko, Hity).
 *
 * @deprecated Użyj loadImage(url, renderParams = "w220h142") dla większej elastyczności
 */
fun ImageView.loadImageThumbnail(
    url: String,
    signature: Int? = null,
) {
    loadImage(url, renderParams = "w220h142", signature = signature)
}

fun String.toPrettyDate(): String = PrettyTime(Locale("pl")).format(parseDate(this))

fun Instant.toPrettyDate(): String = PrettyTime(Locale("pl")).format(Date(toEpochMilliseconds()))

fun Uri.queryFileName(contentResolver: ContentResolver): String {
    var result: String? = null
    if (scheme == "content") {
        result =
            contentResolver.query(this, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME))
                } else {
                    null
                }
            }
    }
    if (result == null) {
        result = path
        val cut = result!!.lastIndexOf('/')
        if (cut != -1) {
            result = result.substring(cut + 1)
        }
    }
    return result
}

/**
 * Parse YouTube timestamp from string to milliseconds value.
 *
 * Original value comes from 't' parameter from youtube url and is given in seconds. YouTube player needs this
 * value in milliseconds.
 *
 * Parameter 't' can be in following formats:
 * '3' we can assume that this values is in seconds
 * '3m', '5m30s', '1h30m30s' needs conversion using ISO 8601.
 *
 * @return time in milliseconds, null if value cannot be converted.
 *
 */
internal fun String.youtubeTimestampToMsOrNull(): Long? {
    val timestamp = this.toLongOrNull()
    if (timestamp != null) {
        return timestamp.seconds.inWholeMilliseconds
    }

    return try {
        Duration.parse("PT$this").toMillis()
    } catch (e: DateTimeParseException) {
        null
    }
}
