package io.github.jn0v.traceglass.core.overlay

import io.github.jn0v.traceglass.core.cv.DetectedMarker
import io.github.jn0v.traceglass.core.cv.MarkerResult
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class OverlayTransformMissingCornersTest {

    private val frameW = 1080f
    private val frameH = 1920f

    private val centres = listOf(
        Pair(100f, 100f), Pair(900f, 100f), Pair(900f, 1700f), Pair(100f, 1700f)
    )

    /** Marker [id] at its centre, a 50 by 50 square with its four corners, or none. */
    private fun marker(id: Int, withCorners: Boolean): DetectedMarker {
        val (cx, cy) = centres[id]
        val h = 25f
        val corners = if (withCorners) listOf(
            Pair(cx - h, cy - h), Pair(cx + h, cy - h),
            Pair(cx + h, cy + h), Pair(cx - h, cy + h)
        ) else emptyList()
        return DetectedMarker(id, cx, cy, corners, 1f)
    }

    private fun result(vararg markers: DetectedMarker) =
        MarkerResult(markers.toList(), 5L, 1080, 1920)

    // Scenario: four markers without corners follow their centres.
    // Given a new calculator on a 1080 by 1920 frame,
    // When markers 0 to 3 are seen at (100, 100), (900, 100), (900, 1700), (100, 1700), each without corners,
    // Then no error is thrown, the transform has no paper corners, and its offset is (-40, -60).
    // Clauses:
    //  - new calculator: a fresh OverlayTransformCalculator, one compute call.
    //  - all four without corners: each marker built with an empty corner list.
    //  - no error: assertDoesNotThrow around the one compute (fails today on the missing corner).
    //  - no paper corners: assertNull on paperCornersFrame.
    //  - offset (-40, -60): the mean of the centres (500, 900) minus the frame centre (540, 960).
    // Cheapest wrong change: catching the error and returning the identity transform;
    // the offset assertions then fail (0, 0).
    @Test
    fun fourMarkersWithoutCornersFollowTheirCentres() {
        val calc = OverlayTransformCalculator()
        val markers = (0..3).map { marker(it, withCorners = false) }.toTypedArray()

        val t = assertDoesNotThrow<OverlayTransform> {
            calc.compute(result(*markers), frameW, frameH)
        }

        assertNull(t.paperCornersFrame)
        assertEquals(-40f, t.offsetX, 0.5f)
        assertEquals(-60f, t.offsetY, 0.5f)
    }

    // Scenario: one marker without corners does not set the reference.
    // Given a new calculator on a 1080 by 1920 frame,
    // When markers 0, 1 and 2 are seen at the same places with their four corners, and marker 3 without corners,
    // Then no error is thrown, the transform has no paper corners, and its offset is (-40, -60).
    // Clauses:
    //  - three with corners, one without: markers 0 to 2 built with corners, marker 3 with none.
    //  - no error: assertDoesNotThrow around the one compute (fails today on marker 3's missing corner).
    //  - no paper corners: assertNull on paperCornersFrame (a reference built from three corners would set them).
    //  - offset (-40, -60): the four centres still lead the fallback, mean (500, 900).
    // Cheapest wrong change: building the fallback from the three cornered markers only;
    // their mean (633.3, 633.3) gives another offset and fails.
    @Test
    fun oneMarkerWithoutCornersDoesNotSetTheReference() {
        val calc = OverlayTransformCalculator()
        val markers = arrayOf(
            marker(0, withCorners = true),
            marker(1, withCorners = true),
            marker(2, withCorners = true),
            marker(3, withCorners = false)
        )

        val t = assertDoesNotThrow<OverlayTransform> {
            calc.compute(result(*markers), frameW, frameH)
        }

        assertNull(t.paperCornersFrame)
        assertEquals(-40f, t.offsetX, 0.5f)
        assertEquals(-60f, t.offsetY, 0.5f)
    }

    // Scenario: four markers with their corners still set the paper (kept as today).
    // Given a new calculator on a 1080 by 1920 frame,
    // When markers 0 to 3 are seen at the same places, each a 50 by 50 square with its four corners,
    // Then the paper corners are (75, 75), (925, 75), (925, 1725) and (75, 1725).
    // Clauses:
    //  - each with its corners: all four markers built with their square.
    //  - paper corners set: assertNotNull, then each of the four outer corners checked by value and order.
    // Cheapest wrong change: always falling back to the affine path; paperCornersFrame is then null and fails.
    @Test
    fun fourMarkersWithTheirCornersStillSetThePaper() {
        val calc = OverlayTransformCalculator()
        val markers = (0..3).map { marker(it, withCorners = true) }.toTypedArray()

        val t = calc.compute(result(*markers), frameW, frameH)

        val paper = assertNotNull(t.paperCornersFrame).let { t.paperCornersFrame!! }
        val expected = listOf(
            Pair(75f, 75f), Pair(925f, 75f), Pair(925f, 1725f), Pair(75f, 1725f)
        )
        assertEquals(4, paper.size)
        for (i in 0..3) {
            assertEquals(expected[i].first, paper[i].first, 0.5f, "corner $i x")
            assertEquals(expected[i].second, paper[i].second, 0.5f, "corner $i y")
        }
    }
}
