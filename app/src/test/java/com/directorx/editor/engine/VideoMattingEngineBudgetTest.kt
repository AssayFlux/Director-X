package com.directorx.editor.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoMattingEngineBudgetTest {
    @Test
    fun acceptsCommonFrameOrientationsUpTo4kUhd() {
        assertTrue(VideoMattingEngine.isFrameWithinBudget(3840, 2160))
        assertTrue(VideoMattingEngine.isFrameWithinBudget(2160, 3840))
        assertTrue(VideoMattingEngine.isFrameWithinBudget(2880, 2880))
    }

    @Test
    fun rejectsOversizedAndInvalidDimensionsWithoutIntegerOverflow() {
        assertFalse(VideoMattingEngine.isFrameWithinBudget(7680, 4320))
        assertFalse(VideoMattingEngine.isFrameWithinBudget(Int.MAX_VALUE, Int.MAX_VALUE))
        assertFalse(VideoMattingEngine.isFrameWithinBudget(0, 1080))
        assertFalse(VideoMattingEngine.isFrameWithinBudget(1920, -1))
    }
}
