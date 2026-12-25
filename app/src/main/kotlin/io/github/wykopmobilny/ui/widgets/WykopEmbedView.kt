package io.github.wykopmobilny.ui.widgets

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.AttributeSet
import android.util.Patterns
import android.widget.FrameLayout
import androidx.core.view.isVisible
import io.github.wykopmobilny.R
import io.github.wykopmobilny.WykopApp
import io.github.wykopmobilny.databinding.WykopembedviewBinding
import io.github.wykopmobilny.models.dataclass.Embed
import io.github.wykopmobilny.ui.modules.NewNavigator
import io.github.wykopmobilny.utils.getActivityContext
import io.github.wykopmobilny.utils.layoutInflater
import io.github.wykopmobilny.utils.openBrowser
import java.lang.ref.WeakReference
import java.net.URI

class WykopEmbedView(
    context: Context,
    attrs: AttributeSet,
) : FrameLayout(context, attrs) {
    companion object {
        const val NSFW_IMAGE_PLACEHOLDER = "https://www.wykop.pl/cdn/c2526412/nsfw.jpg"
        const val PLUS18_IMAGE_PLACEHOLDER = "https://www.wykop.pl/cdn/c2526412/18plus.jpg"
    }

    private val binding = WykopembedviewBinding.inflate(layoutInflater, this)

    // Ustawienie czytane per bind (jak flagi w WykopImageView) - widget nie ma DI,
    // sięga po interop z aplikacji.
    private val autoplayGifs: Boolean
        get() = (context.applicationContext as WykopApp).settingsPreferencesApi.get().autoplayGifs

    init {
        this.isVisible = false
        binding.image.onResizedListener = { mEmbed.get()?.isResize = it }
        binding.image.showResizeView = { post { binding.imageExpand.isVisible = it } }
        // Zaslona 18+/nsfw odslania sie po pierwszym dotknieciu; potem klikniecie
        // otwiera medium. Gdy ustawiono onEmbedClickOverride (ekran v3 komentarzy),
        // otwieranie deleguje do akcji z domeny zamiast wewnetrznego handleUrl.
        binding.image.openImageListener = {
            if (!revealIfHidden()) {
                val override = onEmbedClickOverride
                if (override != null) override() else handleUrl()
            }
        }
    }

    var resized = false
    private var hiddenPreview: String? = null
    lateinit var mEmbed: WeakReference<Embed>
    var navigator: NewNavigator? = null
    var onEmbedClickOverride: (() -> Unit)? = null
    var enableYoutubePlayer: Boolean = false
    var enableEmbedPlayer: Boolean = false

    var forceDisableMinimizedMode: Boolean
        get() = binding.image.forceDisableMinimizedMode
        set(value) {
            binding.image.forceDisableMinimizedMode = value
        }

    fun setEmbed(
        embed: Embed?,
        enableYoutubePlayer: Boolean,
        enableEmbedPlayer: Boolean,
        showAdultContent: Boolean,
        hideNsfw: Boolean,
        navigator: NewNavigator?,
        isNsfw: Boolean,
        attachments: List<Embed> = emptyList(),
    ) {
        hiddenPreview = null
        binding.image.isVisible = true
        resized = false
        this.enableYoutubePlayer = enableYoutubePlayer
        this.enableEmbedPlayer = enableEmbedPlayer
        this.navigator = navigator
        val photos = attachments.filter { it.type == "image" }
        // Galeria tylko gdy zalacznikow jest kilka - pojedyncze zdjecie zostaje na
        // dotychczasowej sciezce (przycinanie/rozwijanie, autoplay GIF).
        val showGallery = attachments.size > 1 && photos.isNotEmpty()
        binding.photoGrid.isVisible = showGallery
        binding.gallerySeparator.isVisible = false
        binding.singleMedia.isVisible = true
        if (showGallery) {
            bindGallery(photos, isNsfw && hideNsfw, showAdultContent, isNsfw)
            val video = attachments.firstOrNull { it.type != "image" }
            if (video == null) {
                binding.singleMedia.isVisible = false
                binding.image.resetImage()
                isVisible = true
                return
            }
            setEmbed(video, enableYoutubePlayer, enableEmbedPlayer, showAdultContent, hideNsfw, navigator, isNsfw)
            binding.photoGrid.isVisible = true
            binding.gallerySeparator.isVisible = true
            isVisible = true
            return
        }
        if (embed == null || !Patterns.WEB_URL.matcher(embed.url.replace("\\", "")).matches()) {
            isVisible = false
        } else {
            embed.apply {
                binding.image.resetImage()
                mEmbed = WeakReference(embed)
                binding.image.isResized = embed.isResize
                binding.imageExpand.isVisible = false
                isVisible = true
                val hideForNsfw = isNsfw && hideNsfw
                val hideForAdult = plus18 && !showAdultContent
                if (!embed.isRevealed && (hideForNsfw || hideForAdult)) {
                    // Dwa osobne placeholdery: #nsfw -> "nsfw", a tresc 18+ bez #nsfw -> "18+".
                    binding.image.loadImageFromUrl(if (isNsfw) NSFW_IMAGE_PLACEHOLDER else PLUS18_IMAGE_PLACEHOLDER)
                    hiddenPreview = preview
                } else if (isAnimated && autoplayGifs) {
                    // Autoodtwarzanie: zamiast statycznej miniatury ładujemy sam GIF
                    // (ta sama transformacja URL co przy kliknięciu - "APIV2 WTF").
                    binding.image.loadGifFromUrl(url.replace(".jpg", ".gif"))
                } else if (preview.isBlank()) {
                    binding.image.isResized = true
                    binding.image.showPlaceholder()
                } else {
                    binding.image.loadImageFromUrl(preview)
                }
                setEmbedIcon(embed)
            }
        }
    }

    private fun bindGallery(
        photos: List<Embed>,
        hideForNsfw: Boolean,
        showAdultContent: Boolean,
        isNsfw: Boolean,
    ) {
        val hideForAdult = photos.first().plus18 && !showAdultContent
        val hidden = !photos.first().isRevealed && (hideForNsfw || hideForAdult)
        val placeholder = if (isNsfw) NSFW_IMAGE_PLACEHOLDER else PLUS18_IMAGE_PLACEHOLDER
        binding.photoGrid.setPhotos(photos, hidden, placeholder)
        binding.photoGrid.onRevealClick = {
            photos.forEach { it.isRevealed = true }
            binding.photoGrid.setPhotos(photos, hidden = false, placeholderUrl = placeholder)
        }
        binding.photoGrid.onPhotoClick = { index ->
            // APIV2 WTF - jak w handleUrl: GIF-y z CDN maja w url rozszerzenie .jpg.
            val urls = photos.map { if (it.isAnimated) it.url.replace(".jpg", ".gif") else it.url }
            navigator?.openPhotoViewActivity(urls, index, photos.map { it.label })
        }
    }

    private fun setEmbedIcon(embed: Embed) {
        binding.imageIconGifSize.isVisible = false
        binding.imageIcon.isVisible = true
        binding.imageIcon.backgroundTintList = null
        val url = URI(embed.url.replace("\\", ""))
        val domain =
            url.host
                .replace("www.", "")
                .substringBeforeLast(".")
                .substringAfterLast(".")
        when (domain) {
            "youtube",
            "youtu",
            -> {
                binding.imageIcon.setBackgroundResource(R.mipmap.ic_youtube)
            }

            "gfycat" -> {
                binding.imageIcon.setBackgroundResource(R.mipmap.ic_gfycat)
            }

            "vimeo" -> {
                binding.imageIcon.setBackgroundResource(R.mipmap.ic_vimeo)
            }

            "streamable" -> {
                binding.imageIcon.setBackgroundResource(R.mipmap.ic_streamable)
            }

            "coub" -> {
                binding.imageIcon.setBackgroundResource(R.mipmap.ic_coub)
            }

            "twitch" -> {
                binding.imageIcon.setBackgroundResource(R.mipmap.ic_twitch)
            }

            // "x" = x.com po rebrandingu Twittera (etykieta domeny po obcięciu TLD).
            "twitter",
            "x",
            -> {
                binding.imageIcon.setBackgroundResource(R.mipmap.ic_twitter)
            }

            "instagram" -> {
                binding.imageIcon.setBackgroundResource(R.mipmap.ic_instagram)
            }

            // "fb" = fb.watch / fb.com (oficjalne skróty Facebooka).
            "facebook",
            "fb",
            -> {
                binding.imageIcon.setBackgroundResource(R.mipmap.ic_facebook)
            }

            "tiktok" -> {
                binding.imageIcon.setBackgroundResource(R.drawable.ic_tiktok)
                binding.imageIcon.backgroundTintList = ColorStateList.valueOf(Color.WHITE)
            }

            "soundcloud" -> {
                binding.imageIcon.setBackgroundResource(R.mipmap.ic_soundcloud)
            }

            "hearthis" -> {
                binding.imageIcon.setBackgroundResource(R.mipmap.ic_hearthis)
            }

            "mixcould" -> {
                binding.imageIcon.setBackgroundResource(R.mipmap.ic_mixcloud)
            }

            else -> {
                if (embed.isAnimated) {
                    binding.imageIconGifSize.isVisible = true
                    binding.imageIcon.isVisible = false
                    // embed.size to juz czytelny rozmiar pliku (np. "390 KB");
                    // gdy brak - sam znacznik "GIF".
                    binding.imageIconGifSize.text = embed.size.ifBlank { "GIF" }
                } else {
                    binding.imageIcon.isVisible = false
                }
            }
        }
    }

    // Odslania zaslonieta (18+/nsfw) miniature; zwraca true gdy cos odslonil.
    private fun revealIfHidden(): Boolean {
        if (hiddenPreview != null) {
            if (hiddenPreview.isNullOrBlank()) {
                binding.image.showPlaceholder()
            } else {
                binding.image.loadImageFromUrl(hiddenPreview.toString())
            }
            hiddenPreview = null
            mEmbed.get()?.isRevealed = true
            return true
        }
        return false
    }

    fun handleUrl() {
        if (revealIfHidden()) return
        val navigator = navigator ?: return
        val image = mEmbed.get()!!
        when (image.type) {
            "image" -> {
                // APIV2 WTF
                val url = if (image.isAnimated) image.url.replace(".jpg", ".gif") else image.url
                navigator.openPhotoViewActivity(url, image.label)
            }

            "video" -> {
                val url = URI(image.url.replace("\\", ""))
                val domain =
                    url.host
                        .replace("www.", "")
                        .substringBeforeLast(".")
                        .substringAfterLast(".")
                when (domain) {
                    "youtube", "youtu" -> {
                        if (enableYoutubePlayer) {
                            navigator.openYoutubeActivity(image.url)
                        } else {
                            getActivityContext()?.openBrowser(image.url)
                        }
                    }

                    "gfycat", "streamable", "coub" -> {
                        if (enableEmbedPlayer) {
                            navigator.openEmbedActivity(image.url)
                        } else {
                            getActivityContext()?.openBrowser(image.url)
                        }
                    }

                    else -> {
                        navigator.openBrowser(image.url)
                    }
                }
            }

            // Nieznany typ nie moze byc cichym no-opem - przegladarka zawsze zadziala.
            else -> {
                navigator.openBrowser(image.url)
            }
        }
    }
}
