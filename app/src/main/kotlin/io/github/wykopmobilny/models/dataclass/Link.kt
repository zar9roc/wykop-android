package io.github.wykopmobilny.models.dataclass

import android.os.Parcel
import android.os.Parcelable
import io.github.wykopmobilny.kotlin.BlockReason
import io.github.wykopmobilny.kotlin.ContentVisibility
import io.github.wykopmobilny.utils.toPrettyDate
import kotlinx.datetime.Instant

class Link(
    val id: Long,
    val title: String,
    val description: String,
    val tags: String,
    val sourceUrl: String,
    val sourceLabel: String?,
    var voteCount: Int,
    var buryCount: Int,
    var comments: MutableList<LinkCommentV3Item>,
    val commentsCount: Int,
    val relatedCount: Int,
    val author: Author?,
    val fullDate: Instant,
    val fullImage: String?,
    val previewImage: String?,
    val plus18: Boolean,
    val canVote: Boolean,
    val isHot: Boolean,
    var userVote: String?,
    var userFavorite: Boolean,
    val app: String?,
    val violationUrl: String?,
    var gotSelected: Boolean,
    var visibility: ContentVisibility = ContentVisibility.Show,
    var blockReason: BlockReason? = null,
) : Parcelable {
    val url = "https://www.wykop.pl/link/$id"

    val isBlocked: Boolean
        get() = visibility != ContentVisibility.Show

    constructor(parcel: Parcel) : this(
        parcel.readLong(),
        parcel.readString()!!,
        parcel.readString()!!,
        parcel.readString()!!,
        parcel.readString()!!,
        parcel.readString(),
        parcel.readInt(),
        parcel.readInt(),
        mutableListOf<LinkCommentV3Item>().also { parcel.readInt() }, // comments not parceled
        parcel.readInt(),
        parcel.readInt(),
        parcel.readParcelable(Author::class.java.classLoader),
        parcel.readLong().let(Instant::fromEpochMilliseconds),
        parcel.readString(),
        parcel.readString(),
        parcel.readByte() != 0.toByte(),
        parcel.readByte() != 0.toByte(),
        parcel.readByte() != 0.toByte(),
        parcel.readString(),
        parcel.readByte() != 0.toByte(),
        parcel.readString(),
        parcel.readString(),
        parcel.readByte() != 0.toByte(),
        ContentVisibility.entries[parcel.readInt()],
    )

    override fun writeToParcel(
        parcel: Parcel,
        flags: Int,
    ) {
        parcel.writeLong(id)
        parcel.writeString(title)
        parcel.writeString(description)
        parcel.writeString(tags)
        parcel.writeString(sourceUrl)
        parcel.writeString(sourceLabel)
        parcel.writeInt(voteCount)
        parcel.writeInt(buryCount)
        parcel.writeInt(0) // comments not parceled
        parcel.writeInt(commentsCount)
        parcel.writeInt(relatedCount)
        parcel.writeParcelable(author, flags)
        parcel.writeLong(fullDate.toEpochMilliseconds())
        parcel.writeString(fullImage)
        parcel.writeString(previewImage)
        parcel.writeByte(if (plus18) 1 else 0)
        parcel.writeByte(if (canVote) 1 else 0)
        parcel.writeByte(if (isHot) 1 else 0)
        parcel.writeString(userVote)
        parcel.writeByte(if (userFavorite) 1 else 0)
        parcel.writeString(app)
        parcel.writeByte(if (gotSelected) 1 else 0)
        parcel.writeInt(visibility.ordinal)
    }

    override fun describeContents(): Int = 0

    override fun hashCode(): Int = this.id.hashCode()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Link) return false
        return id == other.id
    }

    val date: String
        get() = this.fullDate.toPrettyDate()

    companion object CREATOR : Parcelable.Creator<Link> {
        override fun createFromParcel(parcel: Parcel): Link = Link(parcel)

        override fun newArray(size: Int): Array<Link?> = arrayOfNulls(size)
    }
}
