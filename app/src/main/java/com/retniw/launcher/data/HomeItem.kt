package com.retniw.launcher.data

import androidx.compose.runtime.Immutable

/** Something placed on a home page: an app shortcut or a widget. */
sealed interface HomeItem {
    val id: String
}

@Immutable
data class AppItem(val key: String) : HomeItem {
    override val id: String get() = "a:$key"
}

/** A widget spans the full page width and [rows] cell rows. */
@Immutable
data class WidgetItem(val widgetId: Int, val rows: Int) : HomeItem {
    override val id: String get() = "w:$widgetId"
}

typealias Page = List<HomeItem>

/** One line per page, items separated by '|': "a:<component>" or "w:<id>:<rows>". */
fun encodePages(pages: List<Page>): String =
    pages.joinToString("\n") { page ->
        page.joinToString("|") { item ->
            when (item) {
                is AppItem -> "a:${item.key}"
                is WidgetItem -> "w:${item.widgetId}:${item.rows}"
            }
        }
    }

fun decodePages(raw: String): List<Page> =
    raw.split('\n').map { line ->
        line.split('|').filter { it.isNotBlank() }.mapNotNull { token ->
            when {
                token.startsWith("a:") -> AppItem(token.substring(2))
                token.startsWith("w:") -> {
                    val parts = token.split(':')
                    val id = parts.getOrNull(1)?.toIntOrNull()
                    val rows = parts.getOrNull(2)?.toIntOrNull() ?: 2
                    id?.let { WidgetItem(it, rows) }
                }
                else -> null
            }
        }
    }.ifEmpty { listOf(emptyList()) }

/** Rows a page uses: consecutive apps pack into rows of [columns]; each widget starts its own row(s). */
fun rowsUsed(items: List<HomeItem>, columns: Int): Int {
    var rows = 0
    var run = 0
    for (item in items) {
        when (item) {
            is AppItem -> run++
            is WidgetItem -> {
                rows += (run + columns - 1) / columns
                run = 0
                rows += item.rows
            }
        }
    }
    return rows + (run + columns - 1) / columns
}

/** A rendered row of a page. */
@Immutable
sealed interface PageRow {
    val key: String

    @Immutable
    data class Apps(val apps: List<AppEntry>, override val key: String) : PageRow

    @Immutable
    data class Widget(val item: WidgetItem) : PageRow {
        override val key: String get() = item.id
    }
}

fun layoutPage(items: List<HomeItem>, appsByKey: Map<String, AppEntry>, columns: Int): List<PageRow> {
    val rows = ArrayList<PageRow>()
    val run = ArrayList<AppEntry>()
    fun flush() {
        run.chunked(columns).forEach { chunk -> rows.add(PageRow.Apps(chunk, "r:" + chunk.first().key)) }
        run.clear()
    }
    for (item in items) {
        when (item) {
            is AppItem -> appsByKey[item.key]?.let { run.add(it) }
            is WidgetItem -> {
                flush()
                rows.add(PageRow.Widget(item))
            }
        }
    }
    flush()
    return rows
}
