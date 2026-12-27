package app.aurora.launcher.core

/** Pure grid geometry, covered by unit tests. */
data class Cell(val id: Long, val x: Int, val y: Int, val w: Int = 1, val h: Int = 1)

object GridMath {
    fun overlaps(a: Cell, b: Cell) =
        a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h

    fun inBounds(c: Cell, cols: Int, rows: Int) =
        c.x >= 0 && c.y >= 0 && c.x + c.w <= cols && c.y + c.h <= rows

    fun fits(others: List<Cell>, c: Cell, cols: Int, rows: Int) =
        inBounds(c, cols, rows) && others.none { it.id != c.id && overlaps(it, c) }

    fun findFree(others: List<Cell>, w: Int, h: Int, cols: Int, rows: Int): Pair<Int, Int>? {
        for (y in 0..rows - h) for (x in 0..cols - w) {
            if (fits(others, Cell(-1, x, y, w, h), cols, rows)) return x to y
        }
        return null
    }

    /** The next width (or height) that fits, wrapping around to 1. */
    fun nextSpan(others: List<Cell>, c: Cell, horizontal: Boolean, cols: Int, rows: Int): Cell {
        val max = if (horizontal) cols else rows
        val span = if (horizontal) c.w else c.h
        for (step in 1 until max) {
            val next = (span - 1 + step) % max + 1
            val candidate = if (horizontal) c.copy(w = next) else c.copy(h = next)
            if (fits(others, candidate, cols, rows)) return candidate
        }
        return c
    }

    /** True when a point (in cell units) is near the middle of its cell: drop means "make a folder". */
    fun isCenter(cx: Float, cy: Float): Boolean {
        val fx = cx - kotlin.math.floor(cx)
        val fy = cy - kotlin.math.floor(cy)
        return fx in 0.25f..0.75f && fy in 0.2f..0.8f
    }
}
