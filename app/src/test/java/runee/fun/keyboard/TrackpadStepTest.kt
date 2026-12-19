package runee.`fun`.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import runee.`fun`.keyboard.ime.takeTrackpadStep

class TrackpadStepTest {

    private val step = 10f

    @Test
    fun slowDragAccumulatesWithoutMoving() {
        assertEquals(0, takeTrackpadStep(3f, step).steps)
        assertEquals(0, takeTrackpadStep(9f, step).steps)
    }

    @Test
    fun crossingOneStepMovesOneCharacter() {
        val result = takeTrackpadStep(12f, step)
        assertEquals(1, result.steps)
        assertEquals(2f, result.remainder, 0.001f)
    }

    @Test
    fun fastDragMovesAtMostOneCharacterPerEvent() {
        val result = takeTrackpadStep(100f, step)
        assertEquals(1, result.steps)
        assertTrue("sisa dibatasi setengah langkah", result.remainder <= step / 2f)
    }

    @Test
    fun fastDragLeftMovesAtMostOneCharacterPerEvent() {
        val result = takeTrackpadStep(-100f, step)
        assertEquals(-1, result.steps)
        assertTrue("sisa dibatasi setengah langkah", result.remainder >= -step / 2f)
    }

    @Test
    fun cursorDoesNotCatchUpAfterFingerStops() {
        var accum = 100f
        var moved = 0
        val first = takeTrackpadStep(accum, step)
        moved += first.steps
        accum = first.remainder
        // Jari berhenti: tidak ada delta baru, kursor tidak boleh terus bergerak.
        repeat(20) {
            val next = takeTrackpadStep(accum, step)
            moved += next.steps
            accum = next.remainder
        }
        assertEquals(1, moved)
    }

    @Test
    fun zeroStepSizeNeverMoves() {
        assertEquals(0, takeTrackpadStep(50f, 0f).steps)
    }
}
