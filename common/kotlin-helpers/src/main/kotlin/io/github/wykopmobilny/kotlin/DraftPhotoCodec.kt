package io.github.wykopmobilny.kotlin

data class DraftPhoto(
    val isLocal: Boolean,
    val value: String,
)

object DraftPhotoCodec {
    private const val LOCAL_PREFIX = "local:"
    private const val REMOTE_PREFIX = "remote:"

    fun encode(photos: List<DraftPhoto>): ArrayList<String> =
        photos.mapTo(ArrayList()) { photo ->
            (if (photo.isLocal) LOCAL_PREFIX else REMOTE_PREFIX) + photo.value
        }

    fun decode(
        encoded: List<String>?,
        maxPhotos: Int,
    ): List<DraftPhoto> =
        encoded
            .orEmpty()
            .mapNotNull { entry ->
                when {
                    entry.startsWith(LOCAL_PREFIX) -> DraftPhoto(isLocal = true, value = entry.removePrefix(LOCAL_PREFIX))
                    entry.startsWith(REMOTE_PREFIX) -> DraftPhoto(isLocal = false, value = entry.removePrefix(REMOTE_PREFIX))
                    else -> null
                }
            }.filter { it.value.isNotBlank() }
            .take(maxPhotos.coerceAtLeast(1))
}
