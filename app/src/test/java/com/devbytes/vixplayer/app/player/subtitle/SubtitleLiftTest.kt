package com.devbytes.vixplayer.app.player.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleLiftTest {

    private val padding = 0.08f // Media3's default bottom padding
    private val eps = 1e-4f

    @Test fun nothingMovesWhileTheControlsAreHidden() {
        val spots = listOf(CueSpot.Default(height = 0.13f))
        assertEquals(0f, liftShift(spots, lift = 0f, bottomPadding = padding), eps)
    }

    @Test fun defaultTextRisesJustAboveTheControls() {
        // Bottom at 0.92; the controls cover the lowest 30%, so it must end at 0.70.
        val spots = listOf(CueSpot.Default(height = 0.13f))
        assertEquals(0.22f, liftShift(spots, lift = 0.30f, bottomPadding = padding), eps)
    }

    @Test fun textAlreadyAboveTheControlsStays() {
        // The user's own position (40% up) already clears controls covering 30%.
        val spots = listOf(CueSpot.Default(height = 0.13f))
        assertEquals(0f, liftShift(spots, lift = 0.30f, bottomPadding = 0.40f), eps)
    }

    @Test fun styledLinesAnchoredAtTheBottomMoveByTheirBottomEdge() {
        // An SSA line Media3 placed at 0.95 by its bottom edge.
        val spots = listOf(CueSpot.Fraction(line = 0.95f, anchor = LineAnchor.END, height = 0.07f))
        assertEquals(0.25f, liftShift(spots, lift = 0.30f, bottomPadding = padding), eps)
    }

    @Test fun libassLayersMoveTogether() {
        // Fill and shadow images of one line: slightly different extents, one shift for both.
        val fill = CueSpot.Fraction(line = 0.86f, anchor = LineAnchor.START, height = 0.06f, clamped = false)
        val shadow = CueSpot.Fraction(line = 0.865f, anchor = LineAnchor.START, height = 0.065f, clamped = false)
        val shift = liftShift(listOf(fill, shadow), lift = 0.25f, bottomPadding = padding)
        // The shadow reaches lowest (0.93), so both rise until it ends at 0.75.
        assertEquals(0.18f, shift, eps)
        assertTrue(fill.inBottomBlock(padding))
        assertTrue(shadow.inBottomBlock(padding))
    }

    @Test fun signsAtTheTopStayPut() {
        val sign = CueSpot.Fraction(line = 0.05f, anchor = LineAnchor.START, height = 0.07f)
        val dialogue = CueSpot.Fraction(line = 0.95f, anchor = LineAnchor.END, height = 0.07f)
        assertFalse(sign.inBottomBlock(padding))
        assertTrue(dialogue.inBottomBlock(padding))
        // Only the dialogue decides the shift.
        assertEquals(0.25f, liftShift(listOf(sign, dialogue), lift = 0.30f, bottomPadding = padding), eps)
        assertEquals(0f, liftShift(listOf(sign), lift = 0.30f, bottomPadding = padding), eps)
    }

    @Test fun neverPushedPastTheTop() {
        // Controls covering almost everything can't send the block off the top of the picture.
        val spots = listOf(CueSpot.Fraction(line = 0.95f, anchor = LineAnchor.END, height = 0.30f))
        assertEquals(0.65f, liftShift(spots, lift = 0.99f, bottomPadding = padding), eps)
    }

    @Test fun lineNumbersCountFromTheBottomWhenNegative() {
        // The last line (-1) of 0.06-high lines ends at the bottom.
        val last = CueSpot.LineNumber(line = -1f, lineHeight = 0.06f, height = 0.06f)
        val extent = last.extent(padding)!!
        assertEquals(1f, extent.bottom, eps)
        assertEquals(0.20f, liftShift(listOf(last), lift = 0.20f, bottomPadding = padding), eps)
    }

    @Test fun textIsKeptInsideTheArea() {
        // Media3 pulls text placed past the bottom back inside; the lift starts from there.
        val past = CueSpot.Fraction(line = 1.05f, anchor = LineAnchor.START, height = 0.07f)
        assertEquals(1f, past.extent(padding)!!.bottom, eps)
        // A bitmap isn't pulled back.
        val bitmap = past.copy(clamped = false)
        assertEquals(1.12f, bitmap.extent(padding)!!.bottom, eps)
    }

    @Test fun verticalTextIsLeftAlone() {
        assertFalse(CueSpot.Fixed.inBottomBlock(padding))
        assertEquals(0f, liftShift(listOf(CueSpot.Fixed), lift = 0.5f, bottomPadding = padding), eps)
    }

    @Test fun coveredPartOfThePicture() {
        // Picture from 100 to 1100 px; controls (less the gap) start at 800 → lowest 30% covered.
        assertEquals(0.30f, coveredFraction(limitY = 800f, areaTop = 100f, areaHeight = 1000f), eps)
        // Controls below the picture (an upright phone with a wide video): nothing covered.
        assertEquals(0f, coveredFraction(limitY = 1500f, areaTop = 100f, areaHeight = 1000f), eps)
        // A picture larger than the screen (cropped) is covered from its own bottom.
        assertEquals(0.50f, coveredFraction(limitY = 800f, areaTop = -200f, areaHeight = 2000f), eps)
        assertEquals(0f, coveredFraction(limitY = 800f, areaTop = 0f, areaHeight = 0f), eps)
    }

    @Test fun aCroppedPictureStillKeepsTextOffTheScreenEdge() {
        // Crop: a 1400 px picture in a 1080 px tall screen, its top 160 px above the screen.
        // Default text ends 8% above the picture's bottom (1288 px down), below the screen.
        // A resting margin of 76 px puts the limit at 1004 px.
        val covered = coveredFraction(limitY = 1080f - 76f, areaTop = -160f, areaHeight = 1400f)
        val spots = listOf(CueSpot.Default(height = 0.06f))
        val shift = liftShift(spots, covered, bottomPadding = padding)
        // The text's bottom lands exactly on the limit.
        assertEquals(1004f, -160f + (1f - padding - shift) * 1400f, 0.5f)
    }

    @Test fun aFittedPictureWithRoomToSpareDoesntMove() {
        // 16:9 filling a 1080 px screen: default text already ends 86 px above the edge.
        val covered = coveredFraction(limitY = 1080f - 76f, areaTop = 0f, areaHeight = 1080f)
        assertEquals(0f, liftShift(listOf(CueSpot.Default(height = 0.06f)), covered, bottomPadding = padding), eps)
    }
}
