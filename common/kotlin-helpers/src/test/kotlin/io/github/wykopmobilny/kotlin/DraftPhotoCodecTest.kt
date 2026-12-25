package io.github.wykopmobilny.kotlin

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DraftPhotoCodecTest {
    @Test
    fun `round trip keeps order and kind of photos`() {
        val photos =
            listOf(
                DraftPhoto(isLocal = true, value = "content://media/external/images/media/42"),
                DraftPhoto(isLocal = false, value = "https://wykop.pl/cdn/obrazek.jpg"),
                DraftPhoto(isLocal = true, value = "content://pkg.fileprovider/pictures/owmcamera_1.jpg"),
            )

        assertEquals(photos, DraftPhotoCodec.decode(DraftPhotoCodec.encode(photos), maxPhotos = 4))
    }

    @Test
    fun `value containing prefix text is kept intact`() {
        val photos = listOf(DraftPhoto(isLocal = false, value = "https://example.com/local:remote:x.png"))

        assertEquals(photos, DraftPhotoCodec.decode(DraftPhotoCodec.encode(photos), maxPhotos = 1))
    }

    @Test
    fun `missing state decodes to no photos`() {
        assertEquals(emptyList<DraftPhoto>(), DraftPhotoCodec.decode(null, maxPhotos = 4))
    }

    @Test
    fun `unknown and blank entries are dropped`() {
        val decoded = DraftPhotoCodec.decode(listOf("garbage", "local:", "remote:  ", "remote:https://a/b.jpg"), maxPhotos = 4)

        assertEquals(listOf(DraftPhoto(isLocal = false, value = "https://a/b.jpg")), decoded)
    }

    @Test
    fun `photos above the limit are dropped`() {
        val encoded = DraftPhotoCodec.encode((1..6).map { DraftPhoto(isLocal = true, value = "content://a/$it") })

        assertEquals(4, DraftPhotoCodec.decode(encoded, maxPhotos = 4).size)
        assertEquals(listOf(DraftPhoto(isLocal = true, value = "content://a/1")), DraftPhotoCodec.decode(encoded, maxPhotos = 1))
    }
}
