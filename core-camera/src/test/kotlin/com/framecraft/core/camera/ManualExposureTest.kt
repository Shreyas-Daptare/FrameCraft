package com.framecraft.core.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualExposureTest {
    @Test
    fun formatShutter_handlesFractionsAndFullSeconds() {
        assertEquals("1/4000", ManualExposureMath.formatShutter(250_000L))
        assertEquals("1/60", ManualExposureMath.formatShutter(16_666_667L))
        assertEquals("1/2", ManualExposureMath.formatShutter(500_000_000L))
        assertEquals("1\"", ManualExposureMath.formatShutter(1_000_000_000L))
        assertEquals("1.5\"", ManualExposureMath.formatShutter(1_500_000_000L))
    }

    @Test
    fun formatEv_andFocus_displayHumanReadableLabels() {
        assertEquals("EV 0.0", ManualExposureMath.formatEv(0, 0.33f))
        assertEquals("EV +0.7", ManualExposureMath.formatEv(2, 0.33f))
        assertEquals("EV -1.0", ManualExposureMath.formatEv(-3, 0.333f))
        assertEquals("∞", ManualExposureMath.formatFocus(0f))
        assertEquals("0.50m", ManualExposureMath.formatFocus(2f))
        assertEquals("ISO 800", ManualExposureMath.formatIso(800))
        assertEquals("5500K", ManualExposureMath.formatKelvin(5500))
    }

    @Test
    fun availableStops_filterRangeAndFallbackWhenNarrow() {
        val shutter = ManualExposureMath.availableShutterStops(1_000_000L..100_000_000L)
        assertTrue(shutter.isNotEmpty())
        assertTrue(shutter.all { it in 1_000_000L..100_000_000L })

        val narrowShutter = ManualExposureMath.availableShutterStops(9_000_000L..11_000_000L)
        assertEquals(listOf(9_000_000L, 11_000_000L), narrowShutter)

        val iso = ManualExposureMath.availableIsoStops(100..1600)
        assertEquals(100, iso.first())
        assertEquals(1600, iso.last())
        assertTrue(ManualExposureMath.availableIsoStops(null).isEmpty())
    }

    @Test
    fun focusStops_gatesOnMinimumFocusDistance() {
        assertTrue(ManualExposureMath.focusStops(0f).isEmpty())
        val stops = ManualExposureMath.focusStops(10f, steps = 6)
        assertEquals(6, stops.size)
        assertEquals(0f, stops.first(), 0.001f)
        assertEquals(10f, stops.last(), 0.001f)
    }

    @Test
    fun kelvinToRggbGains_warmerBelow5500CoolerAbove() {
        val tungsten = ManualExposureMath.kelvinToRggbGains(3200)
        val daylight = ManualExposureMath.kelvinToRggbGains(5500)
        val shade = ManualExposureMath.kelvinToRggbGains(7500)

        assertTrue(tungsten[0] > tungsten[3])
        assertTrue(shade[3] > shade[0])
        assertEquals(1f, daylight[0], 0.02f)
        assertEquals(1f, daylight[3], 0.02f)
        listOf(tungsten, daylight, shade).forEach { g ->
            assertEquals(4, g.size)
            assertTrue(g.all { it in 0.5f..3.0f })
        }
    }

    @Test
    fun capabilitiesAndSettings_gatingFlags() {
        assertFalse(ManualCameraCapabilities().hasAnyManualControl)
        assertTrue(ManualCameraCapabilities(evRange = -6..6).hasAnyManualControl)
        assertTrue(ManualCameraCapabilities(hasManualSensor = true).hasAnyManualControl)

        assertTrue(ManualExposureSettings().isAllAuto)
        assertFalse(ManualExposureSettings(evIndex = 1).isAllAuto)
        assertFalse(ManualExposureSettings(evIndex = 1).hasManualOverride)
        assertTrue(ManualExposureSettings(iso = 400).hasManualOverride)
    }

    @Test
    fun resolveManualExposure_usesLiveAeReadoutForSingleAxisPriority() {
        val caps = ManualCameraCapabilities(
            hasManualSensor = true,
            exposureTimeRangeNs = 100_000L..1_000_000_000L,
            isoRange = 50..3200,
        )
        val liveAe = AutoExposureReadout(exposureTimeNs = 8_000_000L, iso = 160, apertureFNumber = 1.8f)

        // Shutter-priority: override shutter, preserve live AE ISO (NOT hardcoded 400)
        val ssPriority = ManualExposureMath.resolveManualExposure(
            settings = ManualExposureSettings(shutterNs = 2_000_000L),
            capabilities = caps,
            lastAeReadout = liveAe,
        )
        assertEquals(2_000_000L, ssPriority.first)
        assertEquals(160, ssPriority.second)

        // ISO-priority: override ISO, preserve live AE shutter (NOT hardcoded 1/60s)
        val isoPriority = ManualExposureMath.resolveManualExposure(
            settings = ManualExposureSettings(iso = 800),
            capabilities = caps,
            lastAeReadout = liveAe,
        )
        assertEquals(8_000_000L, isoPriority.first)
        assertEquals(800, isoPriority.second)

        // Null AE readout falls back cleanly and clamps to hardware ranges
        val fallback = ManualExposureMath.resolveManualExposure(
            settings = ManualExposureSettings(shutterNs = 50_000L),
            capabilities = caps,
            lastAeReadout = AutoExposureReadout(),
        )
        assertEquals(100_000L, fallback.first)
        assertEquals(400, fallback.second)
    }

    @Test
    fun formatAperture_displaysFNumber() {
        assertEquals("f/1.8", ManualExposureMath.formatAperture(1.75f))
        assertEquals("f/2.4", ManualExposureMath.formatAperture(2.4f))
        assertEquals("", ManualExposureMath.formatAperture(0f))
    }
}
