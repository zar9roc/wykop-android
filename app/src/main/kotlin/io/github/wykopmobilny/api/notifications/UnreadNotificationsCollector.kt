package io.github.wykopmobilny.api.notifications

import io.github.wykopmobilny.models.dataclass.Notification
import io.reactivex.Single

const val UNREAD_TOTAL_UNKNOWN = -1
private const val MAX_UNREAD_PAGES = 5

class NotificationsBatch(
    val items: List<Notification>,
    val nextPage: Int,
    val fullPageSize: Int,
    val finished: Boolean,
)

fun collectUnreadNotifications(
    fetch: (Int) -> Single<List<Notification>>,
    startPage: Int,
    fullPageSize: Int,
    unreadTotal: Int,
    unreadSeen: Int,
    pagesLeft: Int = MAX_UNREAD_PAGES,
    collected: List<Notification> = emptyList(),
): Single<NotificationsBatch> =
    fetch(startPage).flatMap { data ->
        val pageSize = if (startPage == 1) data.size else fullPageSize
        val unread = data.filter { it.new }
        val all = collected + unread
        val seen = unreadSeen + unread.size
        val finished = data.isEmpty() || data.size < pageSize || unreadTotal in 0..seen
        val fullyReadPage = unread.isEmpty() && (unreadTotal == UNREAD_TOTAL_UNKNOWN || seen > 0)
        if (finished || fullyReadPage || pagesLeft <= 1) {
            Single.just(NotificationsBatch(all, startPage + 1, pageSize, finished))
        } else {
            collectUnreadNotifications(fetch, startPage + 1, pageSize, unreadTotal, seen, pagesLeft - 1, all)
        }
    }

fun singleNotificationsPage(
    fetch: (Int) -> Single<List<Notification>>,
    page: Int,
    fullPageSize: Int,
): Single<NotificationsBatch> =
    fetch(page).map { data ->
        val pageSize = if (page == 1) data.size else fullPageSize
        NotificationsBatch(data, page + 1, pageSize, data.isEmpty() || data.size < pageSize)
    }
