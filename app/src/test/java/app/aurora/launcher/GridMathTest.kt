package app.aurora.launcher

import app.aurora.launcher.core.Cell
import app.aurora.launcher.core.GridMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridMathTest {
    private val widget = Cell(1, 0, 0, 4, 2)

    @Test fun touchingCellsDoNotOverlap() = assertFalse(GridMath.overlaps(widget, Cell(2, 0, 2)))

    @Test fun findsFirstFreeCell() = assertEquals(0 to 2, GridMath.findFree(listOf(widget), 1, 1, 4, 6))

    @Test fun fullPageHasNoSpace() = assertNull(GridMath.findFree(listOf(widget), 1, 1, 4, 2))

    @Test fun itemDoesNotCollideWithItself() = assertTrue(GridMath.fits(listOf(widget), widget, 4, 6))

    @Test fun outOfBoundsDoesNotFit() = assertFalse(GridMath.fits(emptyList(), Cell(2, 3, 0, 2, 1), 4, 6))

    @Test fun resizeGrowsThenWraps() {
        assertEquals(3, GridMath.nextSpan(emptyList(), Cell(2, 0, 0, 2, 1), true, 4, 6).w)
        assertEquals(1, GridMath.nextSpan(emptyList(), Cell(2, 0, 0, 4, 1), true, 4, 6).w)
    }

    @Test fun centerDetection() {
        assertTrue(GridMath.isCenter(1.5f, 2.5f))
        assertFalse(GridMath.isCenter(1.05f, 2.5f))
    }
}
