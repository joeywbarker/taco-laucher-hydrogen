package com.pockettaco.salsa

import org.junit.Assert.assertEquals
import org.junit.Test

class FocusWrapTest {

    @Test fun toolbarWrapsAtBothEnds() {
        assertEquals(5, wrapFocusIndex(0, 6, -1))
        assertEquals(0, wrapFocusIndex(5, 6, 1))
    }

    @Test fun middleOfRowMovesNormally() {
        assertEquals(3, wrapFocusIndex(2, 6, 1))
        assertEquals(1, wrapFocusIndex(2, 6, -1))
    }

    @Test fun singleButtonRowStaysPut() {
        assertEquals(0, wrapFocusIndex(0, 1, 1))
        assertEquals(0, wrapFocusIndex(0, 1, -1))
    }

    @Test fun emptyOrStaleIndexIsSafe() {
        assertEquals(-1, wrapFocusIndex(0, 0, 1))
        assertEquals(0, wrapFocusIndex(9, 6, 1))
        assertEquals(5, wrapFocusIndex(-3, 6, -1))
    }
}
