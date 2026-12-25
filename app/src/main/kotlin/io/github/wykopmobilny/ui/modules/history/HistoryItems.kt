package io.github.wykopmobilny.ui.modules.history

import io.github.wykopmobilny.data.storage.api.HistoryEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal sealed class HistoryItem {
    data class Header(
        val label: String,
    ) : HistoryItem()

    data class Row(
        val entity: HistoryEntity,
        val time: String,
        val bubble: String,
    ) : HistoryItem()
}

internal data class HistoryLabels(
    val today: String,
    val yesterday: String,
    val thisWeek: String,
)

internal const val HISTORY_TYPE_ENTRY = "entry"
internal const val HISTORY_TYPE_LINK = "link"

internal fun buildHistoryItems(
    rows: List<HistoryEntity>,
    labels: HistoryLabels,
    now: Long = System.currentTimeMillis(),
): List<HistoryItem> {
    val locale = Locale("pl")
    val startOfToday =
        Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    val today = startOfToday.timeInMillis
    val yesterday = (startOfToday.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }.timeInMillis
    val daysFromMonday = (startOfToday.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + DAYS_IN_WEEK) % DAYS_IN_WEEK
    val weekStart = (startOfToday.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -daysFromMonday) }.timeInMillis

    val hourFormat = SimpleDateFormat("HH:mm", locale)
    val dayHourFormat = SimpleDateFormat("d MMM, HH:mm", locale)
    val dayFormat = SimpleDateFormat("d MMM yyyy", locale)
    val monthFormat = SimpleDateFormat("LLLL yyyy", locale)

    val items = ArrayList<HistoryItem>(rows.size + 8)
    var currentHeader: String? = null
    rows.forEach { row ->
        val date = Date(row.visitedAt)
        val header: String
        val time: String
        val bubble: String
        when {
            row.visitedAt >= today -> {
                header = labels.today
                time = hourFormat.format(date)
                bubble = labels.today.lowercase(locale)
            }

            row.visitedAt >= yesterday -> {
                header = labels.yesterday
                time = hourFormat.format(date)
                bubble = labels.yesterday.lowercase(locale)
            }

            else -> {
                header = if (row.visitedAt >= weekStart) labels.thisWeek else monthFormat.format(date)
                time = dayHourFormat.format(date)
                bubble = dayFormat.format(date)
            }
        }
        if (header != currentHeader) {
            currentHeader = header
            items += HistoryItem.Header(header)
        }
        items += HistoryItem.Row(entity = row, time = time, bubble = bubble)
    }
    return items
}

private const val DAYS_IN_WEEK = 7
