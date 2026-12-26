package io.github.wykopmobilny.ui.widgets

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.TouchDelegate
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.github.wykopmobilny.ui.components.utils.readColorAttr
import io.github.wykopmobilny.R
import io.github.wykopmobilny.ui.base.android.R as BaseR

fun TextView.setBlacklistMarker(reason: String?) = applyNickMarkers(hasNote = nickMarkers?.note != null, blacklistReason = reason)

internal fun TextView.applyNoteCard(hasNote: Boolean) = applyNickMarkers(hasNote = hasNote, blacklistReason = nickMarkers?.reason)

private val TextView.nickMarkers
    get() = compoundDrawablesRelative[2] as? NickMarkersDrawable

@SuppressLint("ClickableViewAccessibility")
private fun TextView.applyNickMarkers(
    hasNote: Boolean,
    blacklistReason: String?,
) {
    val density = resources.displayMetrics.density
    val sizePx = (MARKER_DP * density).toInt()
    val gapPx = (MARKER_PADDING_DP * density).toInt()
    val note =
        if (hasNote) {
            ContextCompat.getDrawable(context, BaseR.drawable.ic_note)?.mutate()?.apply {
                setTint(ContextCompat.getColor(context, R.color.note_card))
            }
        } else {
            null
        }
    val marker =
        if (blacklistReason != null) {
            ContextCompat.getDrawable(context, R.drawable.ic_navi_blacklist_off)?.mutate()?.apply {
                setTintList(context.readColorAttr(R.attr.textColorGrey))
            }
        } else {
            null
        }
    val drawable =
        if (note != null || marker != null) {
            NickMarkersDrawable(note = note, marker = marker, reason = blacklistReason, size = sizePx, gap = gapPx)
        } else {
            null
        }
    setCompoundDrawablesRelative(null, null, drawable, null)
    compoundDrawablePadding = gapPx

    val host = parent as? View
    if (marker != null && blacklistReason != null) {
        val showReason = { Toast.makeText(context, blacklistReason, Toast.LENGTH_SHORT).show() }
        contentDescription = context.getString(R.string.blacklist_marker_description, text, blacklistReason)
        setOnTouchListener(MarkerTapListener(markerWidth = sizePx + gapPx, onTap = showReason))
        host?.touchDelegate =
            MarkerTouchDelegate(anchor = this, markerSize = sizePx, targetSize = (MARKER_TOUCH_DP * density).toInt(), onTap = showReason)
    } else {
        contentDescription = null
        setOnTouchListener(null)
        if ((host?.touchDelegate as? MarkerTouchDelegate)?.anchor === this) host?.touchDelegate = null
    }
}

private class NickMarkersDrawable(
    val note: Drawable?,
    val marker: Drawable?,
    val reason: String?,
    private val size: Int,
    private val gap: Int,
) : Drawable() {
    private val parts = listOfNotNull(note, marker)

    init {
        setBounds(0, 0, intrinsicWidth, intrinsicHeight)
    }

    override fun getIntrinsicWidth() = parts.size * size + (parts.size - 1) * gap

    override fun getIntrinsicHeight() = size

    override fun draw(canvas: Canvas) {
        var left = bounds.left
        parts.forEach { part ->
            part.setBounds(left, bounds.top, left + size, bounds.top + size)
            part.draw(canvas)
            left += size + gap
        }
    }

    override fun setAlpha(alpha: Int) = parts.forEach { it.alpha = alpha }

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

private class MarkerTapListener(
    private val markerWidth: Int,
    private val onTap: () -> Unit,
) : View.OnTouchListener {
    private var tracking = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(
        view: View,
        event: MotionEvent,
    ): Boolean {
        val inMarker = event.x >= view.width - view.paddingEnd - markerWidth
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> tracking = inMarker

            MotionEvent.ACTION_UP -> {
                if (tracking && inMarker) onTap()
                return tracking.also { tracking = false }
            }

            MotionEvent.ACTION_CANCEL -> return tracking.also { tracking = false }
        }
        return tracking
    }
}

private class MarkerTouchDelegate(
    val anchor: TextView,
    private val markerSize: Int,
    private val targetSize: Int,
    private val onTap: () -> Unit,
) : TouchDelegate(Rect(), anchor) {
    private var tracking = false

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val centerX = anchor.right - anchor.paddingEnd - markerSize / 2
        val centerY = (anchor.top + anchor.bottom) / 2
        val half = targetSize / 2
        val inTarget =
            anchor.isShown &&
                event.x >= centerX - half &&
                event.x <= centerX + half &&
                event.y >= centerY - half &&
                event.y <= centerY + half
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> tracking = inTarget

            MotionEvent.ACTION_UP -> {
                if (tracking && inTarget) onTap()
                return tracking.also { tracking = false }
            }

            MotionEvent.ACTION_CANCEL -> return tracking.also { tracking = false }
        }
        return tracking
    }
}

private const val MARKER_DP = 15
private const val MARKER_PADDING_DP = 4
private const val MARKER_TOUCH_DP = 48
