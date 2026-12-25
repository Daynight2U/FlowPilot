package com.flowpilot.app

import com.flowpilot.app.engine.ColorMatcher
import com.flowpilot.app.engine.TemplateMatcher
import com.flowpilot.app.model.NormalizedRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionMatchersTest {

    @Test
    fun parseAndFormatHexColor() {
        val parsed = ColorMatcher.parseHexColor("#FF5722")
        assertNotNull(parsed)
        assertEquals("#FF5722", ColorMatcher.formatHexColor(parsed!!))
        assertNull(ColorMatcher.parseHexColor("invalid"))
    }

    @Test
    fun findColorRespectsToleranceAndRoi() {
        val w = 40
        val h = 40
        val bg = 0xFF101010.toInt()
        val target = 0xFFFF4040.toInt()
        val pixels = IntArray(w * h) { bg }

        for (y in 24..30) {
            for (x in 24..30) {
                pixels[y * w + x] = 0xFFFA4545.toInt()
            }
        }

        // Inside bottom-right ROI with tolerance 10 -> should match
        val hit = ColorMatcher.findColorInPixels(
            pixels = pixels,
            width = w,
            height = h,
            targetRgb = target,
            tolerance = 10,
            minMatchPixels = 4,
            roi = NormalizedRect(0.5f, 0.5f, 1f, 1f),
            stride = 1
        )
        assertNotNull(hit)
        assertTrue(hit!!.x in 24..30 && hit.y in 24..30)

        // Outside ROI -> should NOT match
        val missed = ColorMatcher.findColorInPixels(
            pixels = pixels,
            width = w,
            height = h,
            targetRgb = target,
            tolerance = 10,
            minMatchPixels = 4,
            roi = NormalizedRect(0f, 0f, 0.4f, 0.4f),
            stride = 1
        )
        assertNull(missed)
    }

    @Test
    fun findTemplateLocatesExactPatch() {
        val sw = 80
        val sh = 80
        val screen = IntArray(sw * sh) { 0xFF202020.toInt() }

        val tw = 12
        val th = 12
        val tpl = IntArray(tw * th) { idx ->
            val r = (idx * 17) % 256
            val g = (idx * 31) % 256
            val b = (idx * 47) % 256
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        val targetX = 43
        val targetY = 27
        for (y in 0 until th) {
            for (x in 0 until tw) {
                screen[(targetY + y) * sw + (targetX + x)] = tpl[y * tw + x]
            }
        }

        val hit = TemplateMatcher.findTemplateInPixels(
            screenPixels = screen,
            screenWidth = sw,
            screenHeight = sh,
            templatePixels = tpl,
            templateWidth = tw,
            templateHeight = th,
            threshold = 0.9f,
            roi = null
        )
        assertNotNull(hit)
        assertEquals(targetX + tw / 2, hit!!.x)
        assertEquals(targetY + th / 2, hit.y)
        assertTrue(hit.confidence >= 0.99f)
    }
}
