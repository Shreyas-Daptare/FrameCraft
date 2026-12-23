package com.framecraft.core.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomographyAndZoomTest {

    @Test
    fun normalizedRect_convertsBox2d1000Correctly() {
        // [ymin, xmin, ymax, xmax] from Gemini/Qwen-VL
        val rect = NormalizedRect.fromBox2d1000(listOf(100, 250, 700, 800))
        assertNotNull(rect)
        assertEquals(0.25f, rect!!.left, 1e-4f)
        assertEquals(0.10f, rect.top, 1e-4f)
        assertEquals(0.80f, rect.right, 1e-4f)
        assertEquals(0.70f, rect.bottom, 1e-4f)
    }

    @Test
    fun normalizedRect_rejectsInvertedOrMalformedBox() {
        assertNull(NormalizedRect.fromBox2d1000(listOf(700, 200, 100, 800)))
        assertNull(NormalizedRect.fromBox2d1000(listOf(100, 800, 700, 200)))
        assertNull(NormalizedRect.fromBox2d1000(listOf(100, 200, 700)))
    }

    @Test
    fun homography_identityRotationPreservesRect() {
        val intrinsics = CameraIntrinsics.fromVerticalFov(1000f, 1333f)
        val h = HomographyEngine.computeHomography(intrinsics, Quaternion.IDENTITY, Quaternion.IDENTITY, 1f)
        val src = NormalizedRect(0.2f, 0.3f, 0.6f, 0.7f)
        val out = HomographyEngine.projectNormalizedRect(src, 1000f, 1333f, h)
        assertNotNull(out)
        assertEquals(src.left, out!!.left, 1e-3f)
        assertEquals(src.top, out.top, 1e-3f)
        assertEquals(src.right, out.right, 1e-3f)
        assertEquals(src.bottom, out.bottom, 1e-3f)
    }

    private fun qAxisAngle(ax: Float, ay: Float, az: Float, deg: Float): Quaternion {
        val r = Math.toRadians(deg.toDouble()) * 0.5
        val s = kotlin.math.sin(r).toFloat()
        return Quaternion(kotlin.math.cos(r).toFloat(), ax * s, ay * s, az * s).normalized()
    }

    @Test
    fun homography_rearCameraAllAxesMoveOppositeCameraMotion() {
        val intrinsics = CameraIntrinsics.fromVerticalFov(1000f, 1333f, 66f)
        val base = qAxisAngle(1f, 0f, 0f, 90f) // portrait upright facing North
        val src = NormalizedRect(0.4f, 0.4f, 0.6f, 0.6f)

        // Pan RIGHT (-10 deg around +Y_dev): world subject must shift LEFT (centerX < 0.5)
        val hRight = HomographyEngine.computeHomography(intrinsics, base, base * qAxisAngle(0f, 1f, 0f, -10f))
        val pRight = HomographyEngine.projectNormalizedRect(src, 1000f, 1333f, hRight)!!
        assertTrue("Pan right should move box LEFT, got centerX=${pRight.centerX}", pRight.centerX < 0.40f)

        // Pan LEFT (+10 deg around +Y_dev): world subject must shift RIGHT (centerX > 0.5)
        val hLeft = HomographyEngine.computeHomography(intrinsics, base, base * qAxisAngle(0f, 1f, 0f, 10f))
        val pLeft = HomographyEngine.projectNormalizedRect(src, 1000f, 1333f, hLeft)!!
        assertTrue("Pan left should move box RIGHT, got centerX=${pLeft.centerX}", pLeft.centerX > 0.60f)

        // Tilt UP (+10 deg around +X_dev): world subject must shift DOWN (centerY > 0.5)
        val hUp = HomographyEngine.computeHomography(intrinsics, base, base * qAxisAngle(1f, 0f, 0f, 10f))
        val pUp = HomographyEngine.projectNormalizedRect(src, 1000f, 1333f, hUp)!!
        assertTrue("Tilt up should move box DOWN, got centerY=${pUp.centerY}", pUp.centerY > 0.58f)

        // Tilt DOWN (-10 deg around +X_dev): world subject must shift UP (centerY < 0.5)
        val hDown = HomographyEngine.computeHomography(intrinsics, base, base * qAxisAngle(1f, 0f, 0f, -10f))
        val pDown = HomographyEngine.projectNormalizedRect(src, 1000f, 1333f, hDown)!!
        assertTrue("Tilt down should move box UP, got centerY=${pDown.centerY}", pDown.centerY < 0.42f)

        // Roll CW (-15 deg around +Z_dev): a point to the RIGHT shifts UP (centerY < 0.5)
        val rightBox = NormalizedRect(0.65f, 0.45f, 0.75f, 0.55f)
        val hRollCw = HomographyEngine.computeHomography(intrinsics, base, base * qAxisAngle(0f, 0f, 1f, -15f))
        val pRollCw = HomographyEngine.projectNormalizedRect(rightBox, 1000f, 1333f, hRollCw)!!
        assertTrue("Roll CW should lift right-side box UP, got centerY=${pRollCw.centerY}", pRollCw.centerY < 0.48f)
    }

    @Test
    fun homography_zoomScalesBoxProportionally() {
        val intrinsics = CameraIntrinsics.fromVerticalFov(1000f, 1333f, 66f)
        val src = NormalizedRect(0.4f, 0.4f, 0.6f, 0.6f)
        val hZoom3x = HomographyEngine.computeHomography(
            intrinsics = intrinsics,
            fromOrientation = Quaternion.IDENTITY,
            toOrientation = Quaternion.IDENTITY,
            fromZoom = 1f,
            toZoom = 3f,
        )
        val zoomed = HomographyEngine.projectNormalizedRect(src, 1000f, 1333f, hZoom3x)!!
        assertEquals(0.5f, zoomed.centerX, 1e-3f)
        assertEquals(0.5f, zoomed.centerY, 1e-3f)
        assertEquals(0.6f, zoomed.width, 1e-3f)
        assertEquals(0.6f, zoomed.height, 1e-3f)
    }

    @Test
    fun homography_frontCameraMirroredAllAxesMatchScreenDirection() {
        val intrinsics = CameraIntrinsics.fromVerticalFov(1000f, 1333f, 66f)
        val base = qAxisAngle(1f, 0f, 0f, 90f)
        val src = NormalizedRect(0.4f, 0.4f, 0.6f, 0.6f)
        // Front camera looks along +Z_dev (toward face).
        // Rotating +10 deg around +Y_dev turns front camera RIGHT (+Z -> +X): mirrored face shifts LEFT.
        val hRight = HomographyEngine.computeHomography(
            intrinsics, base, base * qAxisAngle(0f, 1f, 0f, 10f), isFrontCamera = true, displayRotationDegrees = 0,
        )
        val pRight = HomographyEngine.projectNormalizedRect(src, 1000f, 1333f, hRight)!!
        assertTrue("Front pan right should move box LEFT, got centerX=${pRight.centerX}", pRight.centerX < 0.40f)

        // Rotating -10 deg around +Y_dev turns front camera LEFT (+Z -> -X): mirrored face shifts RIGHT.
        val hLeft = HomographyEngine.computeHomography(
            intrinsics, base, base * qAxisAngle(0f, 1f, 0f, -10f), isFrontCamera = true, displayRotationDegrees = 0,
        )
        val pLeft = HomographyEngine.projectNormalizedRect(src, 1000f, 1333f, hLeft)!!
        assertTrue("Front pan left should move box RIGHT, got centerX=${pLeft.centerX}", pLeft.centerX > 0.60f)

        // Tilting front camera UP (-10 deg around +X_dev, +Z -> +Y): face shifts DOWN.
        val hUp = HomographyEngine.computeHomography(
            intrinsics, base, base * qAxisAngle(1f, 0f, 0f, -10f), isFrontCamera = true, displayRotationDegrees = 0,
        )
        val pUp = HomographyEngine.projectNormalizedRect(src, 1000f, 1333f, hUp)!!
        assertTrue("Front tilt up should move box DOWN, got centerY=${pUp.centerY}", pUp.centerY > 0.58f)

        // Roll CW (-15 deg around +Z_dev): right-side box lifts UP on mirrored screen.
        val rightBox = NormalizedRect(0.65f, 0.45f, 0.75f, 0.55f)
        val hRollCw = HomographyEngine.computeHomography(
            intrinsics, base, base * qAxisAngle(0f, 0f, 1f, -15f), isFrontCamera = true, displayRotationDegrees = 0,
        )
        val pRollCw = HomographyEngine.projectNormalizedRect(rightBox, 1000f, 1333f, hRollCw)!!
        assertTrue("Front roll CW should lift right-side box UP, got centerY=${pRollCw.centerY}", pRollCw.centerY < 0.48f)
    }

    @Test
    fun homography_landscape90RearAndFrontMatchPhysicalDirections() {
        val intrinsics = CameraIntrinsics.fromSensor(1333.333f, 1000f, 4.7f, 6.4f, 4.8f)
        val base0 = qAxisAngle(1f, 0f, 0f, 90f)
        val base90 = base0 * qAxisAngle(0f, 0f, 1f, 90f) // landscape left: +X up, -Y right
        val src = NormalizedRect(0.4f, 0.4f, 0.6f, 0.6f)
        val rightBox = NormalizedRect(0.65f, 0.45f, 0.75f, 0.55f)

        // Rear 90: pan right (-Z -> -Y = -10 deg around +X_dev) => box LEFT
        val rearRight = HomographyEngine.projectNormalizedRect(
            src, 1333.333f, 1000f,
            HomographyEngine.computeHomography(intrinsics, base90, base90 * qAxisAngle(1f, 0f, 0f, -10f), isFrontCamera = false, displayRotationDegrees = 90),
        )!!
        assertTrue("Rear 90 pan right should move box LEFT, got ${rearRight.centerX}", rearRight.centerX < 0.40f)

        // Rear 90: tilt up (-Z -> +X = -10 deg around +Y_dev) => box DOWN
        val rearUp = HomographyEngine.projectNormalizedRect(
            src, 1333.333f, 1000f,
            HomographyEngine.computeHomography(intrinsics, base90, base90 * qAxisAngle(0f, 1f, 0f, -10f), isFrontCamera = false, displayRotationDegrees = 90),
        )!!
        assertTrue("Rear 90 tilt up should move box DOWN, got ${rearUp.centerY}", rearUp.centerY > 0.58f)

        // Rear 90: roll CW (-15 deg around +Z_dev) => right-side box UP
        val rearRoll = HomographyEngine.projectNormalizedRect(
            rightBox, 1333.333f, 1000f,
            HomographyEngine.computeHomography(intrinsics, base90, base90 * qAxisAngle(0f, 0f, 1f, -15f), isFrontCamera = false, displayRotationDegrees = 90),
        )!!
        assertTrue("Rear 90 roll CW should lift right-side box UP, got ${rearRoll.centerY}", rearRoll.centerY < 0.48f)

        // Front 90: pan right (+Z -> -Y = +10 deg around +X_dev) => box LEFT
        val frontRight = HomographyEngine.projectNormalizedRect(
            src, 1333.333f, 1000f,
            HomographyEngine.computeHomography(intrinsics, base90, base90 * qAxisAngle(1f, 0f, 0f, 10f), isFrontCamera = true, displayRotationDegrees = 90),
        )!!
        assertTrue("Front 90 pan right should move box LEFT, got ${frontRight.centerX}", frontRight.centerX < 0.40f)

        // Front 90: tilt up (+Z -> +X = +10 deg around +Y_dev) => box DOWN
        val frontUp = HomographyEngine.projectNormalizedRect(
            src, 1333.333f, 1000f,
            HomographyEngine.computeHomography(intrinsics, base90, base90 * qAxisAngle(0f, 1f, 0f, 10f), isFrontCamera = true, displayRotationDegrees = 90),
        )!!
        assertTrue("Front 90 tilt up should move box DOWN, got ${frontUp.centerY}", frontUp.centerY > 0.58f)

        // Front 90: roll CW (-15 deg around +Z_dev) => right-side box UP
        val frontRoll = HomographyEngine.projectNormalizedRect(
            rightBox, 1333.333f, 1000f,
            HomographyEngine.computeHomography(intrinsics, base90, base90 * qAxisAngle(0f, 0f, 1f, -15f), isFrontCamera = true, displayRotationDegrees = 90),
        )!!
        assertTrue("Front 90 roll CW should lift right-side box UP, got ${frontRoll.centerY}", frontRoll.centerY < 0.48f)
    }

    @Test
    fun homography_landscape270RearAndFrontMatchPhysicalDirections() {
        val intrinsics = CameraIntrinsics.fromSensor(1333.333f, 1000f, 4.7f, 6.4f, 4.8f)
        val base0 = qAxisAngle(1f, 0f, 0f, 90f)
        val base270 = base0 * qAxisAngle(0f, 0f, 1f, -90f) // landscape right: -X up, +Y right
        val src = NormalizedRect(0.4f, 0.4f, 0.6f, 0.6f)
        val rightBox = NormalizedRect(0.65f, 0.45f, 0.75f, 0.55f)

        // Rear 270: pan right (-Z -> +Y = +10 deg around +X_dev) => box LEFT
        val rearRight = HomographyEngine.projectNormalizedRect(
            src, 1333.333f, 1000f,
            HomographyEngine.computeHomography(intrinsics, base270, base270 * qAxisAngle(1f, 0f, 0f, 10f), isFrontCamera = false, displayRotationDegrees = 270),
        )!!
        assertTrue("Rear 270 pan right should move box LEFT, got ${rearRight.centerX}", rearRight.centerX < 0.40f)

        // Rear 270: tilt up (-Z -> -X = +10 deg around +Y_dev) => box DOWN
        val rearUp = HomographyEngine.projectNormalizedRect(
            src, 1333.333f, 1000f,
            HomographyEngine.computeHomography(intrinsics, base270, base270 * qAxisAngle(0f, 1f, 0f, 10f), isFrontCamera = false, displayRotationDegrees = 270),
        )!!
        assertTrue("Rear 270 tilt up should move box DOWN, got ${rearUp.centerY}", rearUp.centerY > 0.58f)

        // Rear 270: roll CW (-15 deg around +Z_dev) => right-side box UP
        val rearRoll = HomographyEngine.projectNormalizedRect(
            rightBox, 1333.333f, 1000f,
            HomographyEngine.computeHomography(intrinsics, base270, base270 * qAxisAngle(0f, 0f, 1f, -15f), isFrontCamera = false, displayRotationDegrees = 270),
        )!!
        assertTrue("Rear 270 roll CW should lift right-side box UP, got ${rearRoll.centerY}", rearRoll.centerY < 0.48f)

        // Front 270: pan right (+Z -> +Y = -10 deg around +X_dev) => box LEFT
        val frontRight = HomographyEngine.projectNormalizedRect(
            src, 1333.333f, 1000f,
            HomographyEngine.computeHomography(intrinsics, base270, base270 * qAxisAngle(1f, 0f, 0f, -10f), isFrontCamera = true, displayRotationDegrees = 270),
        )!!
        assertTrue("Front 270 pan right should move box LEFT, got ${frontRight.centerX}", frontRight.centerX < 0.40f)

        // Front 270: tilt up (+Z -> -X = -10 deg around +Y_dev) => box DOWN
        val frontUp = HomographyEngine.projectNormalizedRect(
            src, 1333.333f, 1000f,
            HomographyEngine.computeHomography(intrinsics, base270, base270 * qAxisAngle(0f, 1f, 0f, -10f), isFrontCamera = true, displayRotationDegrees = 270),
        )!!
        assertTrue("Front 270 tilt up should move box DOWN, got ${frontUp.centerY}", frontUp.centerY > 0.58f)

        // Front 270: roll CW (-15 deg around +Z_dev) => right-side box UP
        val frontRoll = HomographyEngine.projectNormalizedRect(
            rightBox, 1333.333f, 1000f,
            HomographyEngine.computeHomography(intrinsics, base270, base270 * qAxisAngle(0f, 0f, 1f, -15f), isFrontCamera = true, displayRotationDegrees = 270),
        )!!
        assertTrue("Front 270 roll CW should lift right-side box UP, got ${frontRoll.centerY}", frontRoll.centerY < 0.48f)
    }

    @Test
    fun homography_roundTripWorksInLandscapeForRearAndFront() {
        val intrinsics = CameraIntrinsics.fromSensor(1333.333f, 1000f, 4.7f, 6.4f, 4.8f)
        val base0 = qAxisAngle(1f, 0f, 0f, 90f)
        for (rot in listOf(0, 90, 180, 270)) {
            for (front in listOf(false, true)) {
                val a = base0 * qAxisAngle(0f, 0f, 1f, rot.toFloat())
                val b = a * qAxisAngle(0f, 1f, 0f, -11f) * qAxisAngle(1f, 0f, 0f, 7f)
                val hAB = HomographyEngine.computeHomography(intrinsics, a, b, 1f, 2f, isFrontCamera = front, displayRotationDegrees = rot)
                val hBA = HomographyEngine.computeHomography(intrinsics, b, a, 2f, 1f, isFrontCamera = front, displayRotationDegrees = rot)
                val px = 420f; val py = 310f
                val z1 = hAB[6] * px + hAB[7] * py + hAB[8]
                val mx = (hAB[0] * px + hAB[1] * py + hAB[2]) / z1
                val my = (hAB[3] * px + hAB[4] * py + hAB[5]) / z1
                val z2 = hBA[6] * mx + hBA[7] * my + hBA[8]
                val bx = (hBA[0] * mx + hBA[1] * my + hBA[2]) / z2
                val by = (hBA[3] * mx + hBA[4] * my + hBA[5]) / z2
                assertEquals("rot=$rot front=$front x", px, bx, 0.5f)
                assertEquals("rot=$rot front=$front y", py, by, 0.5f)
            }
        }
    }

    @Test
    fun cameraIntrinsics_fromSensorHandlesPortraitAndLandscape() {
        val f = 4.7f
        val sw = 6.4f
        val sh = 4.8f
        val port3x4 = CameraIntrinsics.fromSensor(1000f, 1333.333f, f, sw, sh)
        assertEquals(port3x4.fx, port3x4.fy, 0.2f)
        assertEquals(1000f * f / 4.8f, port3x4.fx, 0.2f)

        val land4x3 = CameraIntrinsics.fromSensor(1333.333f, 1000f, f, sw, sh)
        assertEquals(land4x3.fx, land4x3.fy, 0.2f)
        assertEquals(1333.333f * f / 6.4f, land4x3.fx, 0.2f)
        assertEquals(port3x4.fy, land4x3.fx, 0.2f)

        val land16x9 = CameraIntrinsics.fromSensor(1777.778f, 1000f, f, sw, sh)
        assertEquals(land16x9.fx, land16x9.fy, 0.2f)
        assertEquals(1777.778f * f / 6.4f, land16x9.fx, 0.2f)

        val land5x4 = CameraIntrinsics.fromSensor(1250f, 1000f, f, sw, sh)
        assertEquals(land5x4.fx, land5x4.fy, 0.2f)
        assertEquals(1250f * f / 6.0f, land5x4.fx, 0.2f)
    }

    @Test
    fun homography_roundTripRestoresOriginalRect() {
        val intrinsics = CameraIntrinsics.fromSensor(1000f, 1333f, 4.7f, 6.4f, 4.8f)
        val a = qAxisAngle(1f, 0f, 0f, 90f)
        val b = a * qAxisAngle(0f, 1f, 0f, -12f) * qAxisAngle(1f, 0f, 0f, 8f)
        val hAB = HomographyEngine.computeHomography(intrinsics, a, b, fromZoom = 1f, toZoom = 2f)
        val hBA = HomographyEngine.computeHomography(intrinsics, b, a, fromZoom = 2f, toZoom = 1f)
        // Project a single pixel point forward then back (exact projective inverse, no AABB inflation)
        val px = 310f; val py = 450f
        val z1 = hAB[6] * px + hAB[7] * py + hAB[8]
        val mx = (hAB[0] * px + hAB[1] * py + hAB[2]) / z1
        val my = (hAB[3] * px + hAB[4] * py + hAB[5]) / z1
        val z2 = hBA[6] * mx + hBA[7] * my + hBA[8]
        val bx = (hBA[0] * mx + hBA[1] * my + hBA[2]) / z2
        val by = (hBA[3] * mx + hBA[4] * my + hBA[5]) / z2
        assertEquals(px, bx, 0.5f)
        assertEquals(py, by, 0.5f)
    }

    @Test
    fun rollDegrees_ignoresYawAndMatchesHorizonTiltAllRotations() {
        val base0 = qAxisAngle(1f, 0f, 0f, 90f)
        val rotations = listOf(0, 90, 180, 270)
        for (deg in rotations) {
            val upright = base0 * qAxisAngle(0f, 0f, 1f, deg.toFloat())
            assertEquals("level rot=$deg", 0f, Quaternion.rollDegrees(upright, deg), 0.1f)
            val yawed = qAxisAngle(0f, 0f, 1f, 42f) * upright
            assertEquals("yawed rot=$deg", 0f, Quaternion.rollDegrees(yawed, deg), 0.1f)
            val tiltedCw = upright * qAxisAngle(0f, 0f, 1f, -15f)
            assertEquals("cw rot=$deg", -15f, Quaternion.rollDegrees(tiltedCw, deg), 0.2f)
            val tiltedCcw = upright * qAxisAngle(0f, 0f, 1f, 15f)
            assertEquals("ccw rot=$deg", 15f, Quaternion.rollDegrees(tiltedCcw, deg), 0.2f)
        }
        // Modulo 360 normalization
        val upright90 = base0 * qAxisAngle(0f, 0f, 1f, 90f)
        val upright270 = base0 * qAxisAngle(0f, 0f, 1f, -90f)
        assertEquals(0f, Quaternion.rollDegrees(upright90, 450), 0.1f)
        assertEquals(0f, Quaternion.rollDegrees(upright270, -90), 0.1f)
        assertEquals(0f, Quaternion.rollDegrees(base0, 360), 0.1f)

        val avdBaseline = Quaternion(0.50f, 0.53f, -0.50f, -0.47f)
        assertTrue("AVD upright baseline should be near 0 deg, got ${Quaternion.rollDegrees(avdBaseline)}", kotlin.math.abs(Quaternion.rollDegrees(avdBaseline)) < 3f)
    }

    @Test
    fun oneEuroFilter_dampensHighFrequencyJitter() {
        val filter = OneEuroFilter(minCutoff = 1.0f, beta = 0.05f)
        val base = 0.5f
        var maxDeviation = 0f
        var ts = 0L
        for (i in 0 until 20) {
            ts += 16_666_667L
            val noisy = base + if (i % 2 == 0) 0.04f else -0.04f
            val filtered = filter.filter(noisy, ts)
            if (i >= 5) {
                val dev = kotlin.math.abs(filtered - base)
                if (dev > maxDeviation) maxDeviation = dev
            }
        }
        assertTrue("Expected jitter to be heavily dampened, got $maxDeviation", maxDeviation < 0.025f)
    }

    @Test
    fun lensZoomManager_singleLens108MpDeviceShowsLosslessCropStops() {
        // Infinix GT 20 Pro profile: no 0.5x ultrawide
        val stops = LensZoomManager.buildBaseStops(minZoom = 1.0f, maxZoom = 5.0f, isFrontCamera = false)
        assertEquals(listOf(1.0f, 2.0f, 3.0f, 5.0f), stops)
    }

    @Test
    fun lensZoomManager_tripleLensFlagshipShowsUltrawideAndTele() {
        val stops = LensZoomManager.buildBaseStops(minZoom = 0.5f, maxZoom = 8.0f, isFrontCamera = false)
        assertEquals(listOf(0.5f, 1.0f, 2.0f, 4.0f, 8.0f), stops)
    }

    @Test
    fun lensZoomManager_frontCameraCollapsesTo1x() {
        val stops = LensZoomManager.buildBaseStops(minZoom = 0.5f, maxZoom = 8.0f, isFrontCamera = true)
        assertEquals(listOf(1.0f), stops)
    }

    @Test
    fun lensZoomManager_morphsNearestPillOnAutoZoom() {
        val pills = LensZoomManager.buildPills(
            minZoom = 0.5f,
            maxZoom = 8.0f,
            currentZoom = 0.5f,
            isFrontCamera = false,
            lockedTargetZoom = 5.0f,
        )
        val morphed = pills.firstOrNull { it.isActive }
        assertNotNull(morphed)
        assertTrue(morphed!!.isMorphed)
        assertEquals("5.0x", morphed.label)
        assertFalse(pills.first().isActive)
    }

    @Test
    fun trackingStateMachine_directionalCueShowsTargetZoomNotDelta() {
        val centered = NormalizedRect(0.35f, 0.35f, 0.65f, 0.65f)
        assertEquals(
            "Zoom in to 3x",
            TrackingStateMachine.computeDirectionalCue(centered, targetZoom = 3.0f, currentZoom = 1.0f),
        )
        assertEquals(
            "Zoom in to 1.6x",
            TrackingStateMachine.computeDirectionalCue(centered, targetZoom = 1.6f, currentZoom = 1.0f),
        )
        assertEquals(
            "Zoom out to 1x",
            TrackingStateMachine.computeDirectionalCue(centered, targetZoom = 1.0f, currentZoom = 2.5f),
        )
        // Clamps impossible targetZoom to device maxZoom
        assertEquals(
            "Zoom in to 5x",
            TrackingStateMachine.computeDirectionalCue(centered, targetZoom = 8.0f, currentZoom = 2.0f, minZoom = 1.0f, maxZoom = 5.0f),
        )
        assertEquals(
            "Locked on. Shoot.",
            TrackingStateMachine.computeDirectionalCue(centered, targetZoom = 3.0f, currentZoom = 2.85f),
        )
    }

    @Test
    fun trackingStateMachine_isAlignedRespectsZoomToleranceAndDeviceBounds() {
        val centered = NormalizedRect(0.35f, 0.35f, 0.65f, 0.65f)
        val offCenter = NormalizedRect(0.10f, 0.35f, 0.30f, 0.65f)

        assertTrue(TrackingStateMachine.isCenterAligned(centered))
        assertFalse(TrackingStateMachine.isCenterAligned(offCenter))

        // Centered but zoom far from target -> NOT yet aligned!
        assertFalse(TrackingStateMachine.isAligned(centered, currentZoom = 1.0f, targetZoom = 2.5f, minZoom = 1.0f, maxZoom = 5.0f))
        // Within ~12% relative zoom error (2.25 vs 2.5 = 10%) -> aligned!
        assertTrue(TrackingStateMachine.isAligned(centered, currentZoom = 2.25f, targetZoom = 2.5f, minZoom = 1.0f, maxZoom = 5.0f))
        // Outside ~12% relative zoom error (2.10 vs 2.5 = 16%) -> not aligned!
        assertFalse(TrackingStateMachine.isAligned(centered, currentZoom = 2.10f, targetZoom = 2.5f, minZoom = 1.0f, maxZoom = 5.0f))
        // Target exceeds device maxZoom (8x clamped to 5x), current is at maxZoom -> aligned!
        assertTrue(TrackingStateMachine.isAligned(centered, currentZoom = 5.0f, targetZoom = 8.0f, minZoom = 1.0f, maxZoom = 5.0f))
    }
}
