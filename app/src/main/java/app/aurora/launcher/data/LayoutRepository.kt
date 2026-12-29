package app.aurora.launcher.data

import app.aurora.launcher.core.Cell
import app.aurora.launcher.core.GridMath
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private fun Item.cell() = Cell(id, x, y, spanX, spanY)

/** All home screen mutations. The mutex keeps quick gestures from interleaving. */
class LayoutRepository(private val dao: LauncherDao) {
    private val mutex = Mutex()
    val items = dao.observeItems()

    suspend fun seed(cols: Int, dockKeys: List<String>) = mutex.withLock {
        if (dao.items().isNotEmpty()) return@withLock
        dao.insert(Item(type = ItemType.CLOCK, page = 0, x = 0, y = 0, spanX = cols, spanY = 2))
        dockKeys.take(cols).forEachIndexed { i, key ->
            dao.insert(Item(type = ItemType.APP, page = DOCK_PAGE, x = i, y = 0, appKey = key))
        }
    }

    /** Puts an item into the first free place, starting at [fromPage]. */
    private suspend fun place(item: Item, cols: Int, rows: Int, fromPage: Int) {
        val all = dao.items().filter { it.id != item.id }
        val w = item.spanX.coerceAtMost(cols)
        val h = item.spanY.coerceAtMost(rows)
        var page = fromPage.coerceAtLeast(0)
        while (true) {
            val free = GridMath.findFree(all.filter { it.page == page }.map { it.cell() }, w, h, cols, rows)
            if (free != null) {
                dao.insert(item.copy(page = page, x = free.first, y = free.second, spanX = w, spanY = h, folderId = 0))
                return
            }
            page++
        }
    }

    suspend fun addApp(key: String, cols: Int, rows: Int, page: Int) = mutex.withLock {
        place(Item(type = ItemType.APP, page = 0, x = 0, y = 0, appKey = key), cols, rows, page)
    }

    /** Adds every app that is not yet on a page, in the dock or in a folder. Nothing is moved. */
    suspend fun addAll(keys: List<String>, cols: Int, rows: Int) = mutex.withLock {
        val present = dao.items().mapTo(HashSet()) { it.appKey }
        keys.filter { it !in present }.forEach {
            place(Item(type = ItemType.APP, page = 0, x = 0, y = 0, appKey = it), cols, rows, 0)
        }
    }

    suspend fun addWidget(widgetId: Int, w: Int, h: Int, cols: Int, rows: Int, page: Int) = mutex.withLock {
        place(Item(type = ItemType.WIDGET, page = 0, x = 0, y = 0, spanX = w, spanY = h, widgetId = widgetId), cols, rows, page)
    }

    suspend fun moveToPage(item: Item, cols: Int, rows: Int, page: Int) = mutex.withLock {
        place(item, cols, rows, page)
    }

    suspend fun resize(item: Item, horizontal: Boolean, cols: Int, rows: Int) = mutex.withLock {
        val others = dao.items().filter { it.page == item.page && it.id != item.id }.map { it.cell() }
        val next = GridMath.nextSpan(others, item.cell(), horizontal, cols, rows)
        dao.update(item.copy(spanX = next.w, spanY = next.h))
    }

    suspend fun shiftInFolder(child: Item, delta: Int) = mutex.withLock {
        val children = dao.items().filter { it.folderId == child.folderId }
            .sortedWith(compareBy({ it.x }, { it.id }))
            .toMutableList()
        val from = children.indexOfFirst { it.id == child.id }
        if (from < 0) return@withLock
        val to = (from + delta).coerceIn(0, children.lastIndex)
        children.add(to, children.removeAt(from))
        children.forEachIndexed { index, item -> dao.update(item.copy(x = index)) }
    }

    suspend fun drop(id: Long, page: Int, x: Int, y: Int, merge: Boolean, cols: Int, rows: Int) = mutex.withLock {
        val all = dao.items()
        val item = all.firstOrNull { it.id == id } ?: return@withLock
        val dock = page == DOCK_PAGE
        if (dock && (item.spanX > 1 || item.spanY > 1 || item.type == ItemType.WIDGET || item.type == ItemType.CLOCK)) return@withLock
        val height = if (dock) 1 else rows
        val target = item.copy(page = page, x = x.coerceIn(0, cols - item.spanX), y = y.coerceIn(0, height - item.spanY), folderId = 0)
        val hits = all.filter { it.id != id && it.page == page && GridMath.overlaps(it.cell(), target.cell()) }
        val hit = hits.singleOrNull()
        when {
            hits.isEmpty() -> dao.update(target)
            merge && item.type == ItemType.APP && hit?.type == ItemType.FOLDER ->
                dao.update(item.copy(page = FOLDER_PAGE, folderId = hit.id, x = all.count { it.folderId == hit.id }))
            merge && item.type == ItemType.APP && hit?.type == ItemType.APP -> {
                val folder = dao.insert(Item(type = ItemType.FOLDER, page = hit.page, x = hit.x, y = hit.y, title = "Папка"))
                dao.update(hit.copy(page = FOLDER_PAGE, folderId = folder, x = 0))
                dao.update(item.copy(page = FOLDER_PAGE, folderId = folder, x = 1))
            }
            // Swap equal-sized items that live on a grid.
            hit != null && hit.spanX == item.spanX && hit.spanY == item.spanY && item.page != FOLDER_PAGE -> {
                dao.update(hit.copy(page = item.page, x = item.x, y = item.y))
                dao.update(item.copy(page = hit.page, x = hit.x, y = hit.y))
            }
            else -> Unit
        }
    }

    suspend fun remove(item: Item) = mutex.withLock {
        dao.items().filter { item.type == ItemType.FOLDER && it.folderId == item.id }.forEach { dao.delete(it) }
        dao.delete(item)
        if (item.folderId != 0L) dissolveIfSmall(item.folderId)
    }

    suspend fun removeFromFolder(child: Item, cols: Int, rows: Int, page: Int) = mutex.withLock {
        place(child, cols, rows, page)
        dissolveIfSmall(child.folderId)
    }

    private suspend fun dissolveIfSmall(folderId: Long) {
        val all = dao.items()
        val folder = all.firstOrNull { it.id == folderId } ?: return
        val children = all.filter { it.folderId == folderId }
        if (children.size > 1) return
        children.firstOrNull()?.let { dao.update(it.copy(page = folder.page, x = folder.x, y = folder.y, folderId = 0)) }
        dao.delete(folder)
    }

    suspend fun rename(folder: Item, title: String) = mutex.withLock { dao.update(folder.copy(title = title)) }

    suspend fun removePackage(packageName: String) = mutex.withLock {
        dao.items().filter { it.appKey.startsWith("$packageName/") }.forEach {
            dao.delete(it)
            if (it.folderId != 0L) dissolveIfSmall(it.folderId)
        }
    }

    /** Re-places everything that no longer fits after a grid change. */
    suspend fun reflow(cols: Int, rows: Int) = mutex.withLock {
        val lost = mutableListOf<Item>()
        val kept = mutableListOf<Item>()
        dao.items().filter { it.page != FOLDER_PAGE }.sortedWith(compareBy({ it.page }, { it.y }, { it.x })).forEach { original ->
            val item = if (original.type == ItemType.CLOCK) original.copy(spanX = original.spanX.coerceAtMost(cols)) else original
            val height = if (item.page == DOCK_PAGE) 1 else rows
            val fits = GridMath.fits(kept.filter { it.page == item.page }.map { it.cell() }, item.cell(), cols, height)
            if (fits) {
                kept += item
                if (item != original) dao.update(item)
            } else lost += item
        }
        // Delete first so that not-yet-placed items do not block free cells.
        lost.forEach { dao.delete(it) }
        lost.forEach { place(it, cols, rows, it.page) }
    }
}
