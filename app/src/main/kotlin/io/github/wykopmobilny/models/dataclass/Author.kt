package io.github.wykopmobilny.models.dataclass

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Parcel
import android.os.Parcelable
import android.widget.TextView
import io.github.wykopmobilny.utils.getActivityContext
import io.github.wykopmobilny.utils.openBrowser
import kotlinx.parcelize.Parcelize

class Author(
    val nick: String,
    val avatarUrl: String,
    val group: Int,
    val sex: String,
    var badge: AndroidPatronBadge? = null,
    // Czy zalogowany user ma notatke o tym autorze (zolta kartka przy nicku).
    // var, bo po edycji/usunieciu notatki z menu aktualizujemy ten obiekt autora
    // (a nie tylko widok) - inaczej po recyklingu wiersza znacznik "zmartwychwstaje".
    // API v3 NIE czysci pola `note` po usunieciu notatki, wiec nie mozemy polegac
    // wylacznie na backendzie - lokalne nadpisanie jest swiadomym obejsciem tego buga.
    var hasNote: Boolean = false,
) : Parcelable {
    var blacklistReason: String? = null

    constructor(parcel: Parcel) : this(
        parcel.readString()!!,
        parcel.readString()!!,
        parcel.readInt(),
        parcel.readString()!!,
        parcel.readParcelable(AndroidPatronBadge::class.java.classLoader),
        parcel.readByte() != 0.toByte(),
    )

    override fun writeToParcel(
        parcel: Parcel,
        flags: Int,
    ) {
        parcel.writeString(nick)
        parcel.writeString(avatarUrl)
        parcel.writeInt(group)
        parcel.writeString(sex)
        parcel.writeParcelable(badge, flags)
        parcel.writeByte(if (hasNote) 1 else 0)
    }

    override fun describeContents(): Int = 0

    companion object CREATOR : Parcelable.Creator<Author> {
        override fun createFromParcel(parcel: Parcel): Author = Author(parcel)

        override fun newArray(size: Int): Array<Author?> = arrayOfNulls(size)
    }
}

fun AndroidPatronBadge.drawBadge(view: TextView) {
    val shape =
        GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor(hexColor), Color.parseColor(hexColor)),
        )
    view.setOnClickListener {
        view.getActivityContext()?.openBrowser("https://patronite.pl/wykop-mobilny")
    }
    shape.cornerRadius = 30f
    view.text = text
    view.background = shape
}

@Parcelize
data class AndroidPatronBadge(
    val hexColor: String,
    val text: String,
) : Parcelable
