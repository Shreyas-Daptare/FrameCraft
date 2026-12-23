package com.framecraft.core.camera

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val area: Float get() = width * height

    fun clamped(): NormalizedRect {
        val l = left.coerceIn(0f, 1f)
        val t = top.coerceIn(0f, 1f)
        val r = right.coerceIn(l, 1f)
        val b = bottom.coerceIn(t, 1f)
        return NormalizedRect(l, t, r, b)
    }

    fun isValid(minArea: Float = 0.02f): Boolean =
        left in 0f..1f && top in 0f..1f && right in 0f..1f && bottom in 0f..1f &&
            right > left && bottom > top && area >= minArea

    companion object {
        /** Converts Gemini / Qwen-VL normalized 0..1000 [ymin, xmin, ymax, xmax] to NormalizedRect. */
        fun fromBox2d1000(box2d: List<Int>): NormalizedRect? {
            if (box2d.size != 4) return null
            val ymin = box2d[0] / 1000f
            val xmin = box2d[1] / 1000f
            val ymax = box2d[2] / 1000f
            val xmax = box2d[3] / 1000f
            if (xmin >= xmax || ymin >= ymax) return null
            return NormalizedRect(xmin, ymin, xmax, ymax).clamped()
        }
    }
}

data class CameraIntrinsics(
    val fx: Float,
    val fy: Float,
    val cx: Float,
    val cy: Float,
) {
    companion object {
        /** Fallback normalized intrinsics for an image of size (width, height) given vertical FOV degrees. */
        fun fromVerticalFov(width: Float, height: Float, vFovDeg: Float = 66f): CameraIntrinsics {
            val rad = (vFovDeg * PI / 180.0).toFloat()
            val fy = (height * 0.5f) / kotlin.math.tan(rad * 0.5f)
            return CameraIntrinsics(fx = fy, fy = fy, cx = width * 0.5f, cy = height * 0.5f)
        }

        /**
         * Exact pinhole intrinsics for a portrait or landscape CameraX Preview of size (width, height)
         * center-cropped from a physical camera sensor of (sensorWidthMm, sensorHeightMm)
         * at focal length [focalLengthMm].
         */
        fun fromSensor(
            width: Float,
            height: Float,
            focalLengthMm: Float,
            sensorWidthMm: Float,
            sensorHeightMm: Float,
        ): CameraIntrinsics {
            if (focalLengthMm <= 0f || sensorWidthMm <= 0f || sensorHeightMm <= 0f || width <= 0f || height <= 0f) {
                return fromVerticalFov(width, height)
            }
            val longMm = maxOf(sensorWidthMm, sensorHeightMm)
            val shortMm = minOf(sensorWidthMm, sensorHeightMm)
            val isLandscape = width > height
            val boxAspect = width / height
            val effectiveW: Float
            val effectiveH: Float
            if (isLandscape) {
                val sensorLandscapeAspect = longMm / shortMm
                effectiveW = if (boxAspect >= sensorLandscapeAspect) longMm else shortMm * boxAspect
                effectiveH = if (boxAspect >= sensorLandscapeAspect) longMm / boxAspect else shortMm
            } else {
                val sensorPortraitAspect = shortMm / longMm
                effectiveW = if (boxAspect <= sensorPortraitAspect) longMm * boxAspect else shortMm
                effectiveH = if (boxAspect <= sensorPortraitAspect) longMm else shortMm / boxAspect
            }
            val fx = width * focalLengthMm / effectiveW
            val fy = height * focalLengthMm / effectiveH
            return CameraIntrinsics(fx = fx, fy = fy, cx = width * 0.5f, cy = height * 0.5f)
        }
    }
}

data class Quaternion(val w: Float, val x: Float, val y: Float, val z: Float) {
    fun normalized(): Quaternion {
        val n = sqrt(w * w + x * x + y * y + z * z)
        return if (n > 1e-6f) Quaternion(w / n, x / n, y / n, z / n) else IDENTITY
    }

    fun conjugate(): Quaternion = Quaternion(w, -x, -y, -z)

    operator fun times(o: Quaternion): Quaternion = Quaternion(
        w = w * o.w - x * o.x - y * o.y - z * o.z,
        x = w * o.x + x * o.w + y * o.z - z * o.y,
        y = w * o.y - x * o.z + y * o.w + z * o.x,
        z = w * o.z + x * o.y - y * o.x + z * o.w,
    )

    /** Converts quaternion to row-major 3x3 rotation matrix. */
    fun toRotationMatrix(): FloatArray {
        val q = normalized()
        val xx = q.x * q.x; val yy = q.y * q.y; val zz = q.z * q.z
        val xy = q.x * q.y; val xz = q.x * q.z; val yz = q.y * q.z
        val wx = q.w * q.x; val wy = q.w * q.y; val wz = q.w * q.z
        return floatArrayOf(
            1f - 2f * (yy + zz), 2f * (xy - wz),       2f * (xz + wy),
            2f * (xy + wz),       1f - 2f * (xx + zz), 2f * (yz - wx),
            2f * (xz - wy),       2f * (yz + wx),       1f - 2f * (xx + yy),
        )
    }

    /** Angular difference in degrees between two orientations. */
    fun angleDegreesTo(other: Quaternion): Float {
        val d = abs(w * other.w + x * other.x + y * other.y + z * other.z).coerceIn(0f, 1f)
        return (2.0 * kotlin.math.acos(d.toDouble()) * 180.0 / PI).toFloat()
    }

    companion object {
        val IDENTITY = Quaternion(1f, 0f, 0f, 0f)

        /** Spherical linear interpolation (SLERP) for timestamped ring-buffer lookup. */
        fun slerp(a: Quaternion, b: Quaternion, t: Float): Quaternion {
            val u = t.coerceIn(0f, 1f)
            var dot = a.w * b.w + a.x * b.x + a.y * b.y + a.z * b.z
            val target = if (dot < 0f) {
                dot = -dot
                Quaternion(-b.w, -b.x, -b.y, -b.z)
            } else b
            if (dot > 0.9995f) {
                return Quaternion(
                    a.w + u * (target.w - a.w),
                    a.x + u * (target.x - a.x),
                    a.y + u * (target.y - a.y),
                    a.z + u * (target.z - a.z),
                ).normalized()
            }
            val theta0 = kotlin.math.acos(dot.toDouble())
            val theta = theta0 * u
            val sinTheta = sin(theta)
            val sinTheta0 = sin(theta0)
            val s0 = (cos(theta) - dot * sinTheta / sinTheta0).toFloat()
            val s1 = (sinTheta / sinTheta0).toFloat()
            return Quaternion(
                s0 * a.w + s1 * target.w,
                s0 * a.x + s1 * target.x,
                s0 * a.y + s1 * target.y,
                s0 * a.z + s1 * target.z,
            ).normalized()
        }

        /** Computes relative rotation from [from] orientation to [to] orientation. */
        fun relative(from: Quaternion, to: Quaternion): Quaternion =
            (to.conjugate() * from).normalized()

        /**
         * Estimates upright camera horizon roll error in degrees around the optical axis
         * for the given [displayRotationDegrees] (0, 90, 180, or 270; normalized modulo 360).
         * Uses world gravity UP (0, 0, +1) transformed into device coords (3rd row of R: [m[6], m[7], m[8]]).
         * Returns 0 deg when held upright & level (independent of compass yaw), negative when tilted CW,
         * positive when tilted CCW.
         */
        fun rollDegrees(q: Quaternion, displayRotationDegrees: Int = 0): Float {
            val m = q.toRotationMatrix()
            val norm = ((displayRotationDegrees % 360) + 360) % 360
            return when (norm) {
                90 -> (atan2(-m[7].toDouble(), m[6].toDouble()) * 180.0 / PI).toFloat()
                180 -> (atan2(-m[6].toDouble(), -m[7].toDouble()) * 180.0 / PI).toFloat()
                270 -> (atan2(m[7].toDouble(), -m[6].toDouble()) * 180.0 / PI).toFloat()
                else -> (atan2(m[6].toDouble(), m[7].toDouble()) * 180.0 / PI).toFloat()
            }
        }
    }
}

/**
 * Adaptive 1-Euro Filter (Casiez et al., https://casiez.net/1euro/)
 * Eliminates stationary jitter while keeping panning lag negligible.
 */
class OneEuroFilter(
    private val minCutoff: Float = 1.4f,
    private val beta: Float = 0.08f,
    private val dCutoff: Float = 1.0f,
) {
    private var lastValue: Float = 0f
    private var lastDerivative: Float = 0f
    private var lastTimestampNanos: Long = -1L

    fun reset() {
        lastTimestampNanos = -1L
        lastValue = 0f
        lastDerivative = 0f
    }

    fun filter(value: Float, timestampNanos: Long): Float {
        if (lastTimestampNanos < 0L || timestampNanos <= lastTimestampNanos) {
            lastTimestampNanos = timestampNanos
            lastValue = value
            lastDerivative = 0f
            return value
        }
        val dt = ((timestampNanos - lastTimestampNanos) / 1_000_000_000.0).toFloat().coerceIn(1e-4f, 0.2f)
        lastTimestampNanos = timestampNanos
        val rawDerivative = (value - lastValue) / dt
        val aD = smoothingFactor(dt, dCutoff)
        val edx = aD * rawDerivative + (1f - aD) * lastDerivative
        lastDerivative = edx
        val cutoff = minCutoff + beta * abs(edx)
        val a = smoothingFactor(dt, cutoff)
        val filtered = a * value + (1f - a) * lastValue
        lastValue = filtered
        return filtered
    }

    private fun smoothingFactor(dt: Float, cutoff: Float): Float {
        val r = (2.0 * PI * cutoff * dt).toFloat()
        return r / (r + 1f)
    }
}

/**
 * 4-channel bounding-box smoother wrapping [OneEuroFilter].
 */
class RectOneEuroFilter(
    minCutoff: Float = 1.5f,
    beta: Float = 0.1f,
) {
    private val leftFilter = OneEuroFilter(minCutoff, beta)
    private val topFilter = OneEuroFilter(minCutoff, beta)
    private val rightFilter = OneEuroFilter(minCutoff, beta)
    private val bottomFilter = OneEuroFilter(minCutoff, beta)

    fun reset() {
        leftFilter.reset(); topFilter.reset(); rightFilter.reset(); bottomFilter.reset()
    }

    fun filter(rect: NormalizedRect, timestampNanos: Long): NormalizedRect = NormalizedRect(
        left = leftFilter.filter(rect.left, timestampNanos),
        top = topFilter.filter(rect.top, timestampNanos),
        right = rightFilter.filter(rect.right, timestampNanos),
        bottom = bottomFilter.filter(rect.bottom, timestampNanos),
    )
}

/**
 * Pure-rotation homography projection engine: H = K_to * (B * R_rel * B^T) * K_from^-1.
 *
 * Coordinate convention:
 * - Android rotation vector maps device -> world (portrait upright: +X right, +Y up, +Z toward face).
 * - Image pinhole frame has +x screen-right, +y screen-down, +z forward into the scene.
 * - Rows of orthogonal basis B express (+x_img, +y_img, +z_img) in device coordinates.
 *   Because CameraX front-camera Preview is mirrored horizontally like a bathroom mirror,
 *   +x_img stays aligned with screen-right across all rotations (det(B) = -1, still orthogonal: B^-1 = B^T):
 *   -   0° (portrait):        rear (+X, -Y, -Z), front (+X, -Y, +Z)
 *   -  90° (landscape left):  rear (-Y, -X, -Z), front (-Y, -X, +Z)
 *   - 180° (upside down):     rear (-X, +Y, -Z), front (-X, +Y, +Z)
 *   - 270° (landscape right): rear (+Y, +X, -Z), front (+Y, +X, +Z)
 */
object HomographyEngine {
    /**
     * Builds row-major 3x3 homography mapping pixels from ([fromOrientation], [fromZoom])
     * into ([toOrientation], [toZoom]) for the active [displayRotationDegrees] (0/90/180/270).
     */
    fun computeHomography(
        intrinsics: CameraIntrinsics,
        fromOrientation: Quaternion,
        toOrientation: Quaternion,
        fromZoom: Float = 1f,
        toZoom: Float = fromZoom,
        isFrontCamera: Boolean = false,
        displayRotationDegrees: Int = 0,
    ): FloatArray {
        val zFrom = fromZoom.coerceAtLeast(0.5f)
        val zTo = toZoom.coerceAtLeast(0.5f)
        val fxFrom = intrinsics.fx * zFrom
        val fyFrom = intrinsics.fy * zFrom
        val fxTo = intrinsics.fx * zTo
        val fyTo = intrinsics.fy * zTo
        val cx = intrinsics.cx
        val cy = intrinsics.cy

        val rDev = Quaternion.relative(fromOrientation, toOrientation).toRotationMatrix()
        val fZ = if (isFrontCamera) 1f else -1f
        val norm = ((displayRotationDegrees % 360) + 360) % 360
        // Orthogonal basis B: rows are (screenRight, screenDown, cameraForward) in device coords.
        val b = when (norm) {
            90 -> floatArrayOf(
                0f, -1f, 0f,
                -1f, 0f, 0f,
                0f, 0f, fZ,
            )
            180 -> floatArrayOf(
                -1f, 0f, 0f,
                0f, 1f, 0f,
                0f, 0f, fZ,
            )
            270 -> floatArrayOf(
                0f, 1f, 0f,
                1f, 0f, 0f,
                0f, 0f, fZ,
            )
            else -> floatArrayOf(
                1f, 0f, 0f,
                0f, -1f, 0f,
                0f, 0f, fZ,
            )
        }
        val bT = floatArrayOf(
            b[0], b[3], b[6],
            b[1], b[4], b[7],
            b[2], b[5], b[8],
        )
        // R_img = B * R_dev * B^T (since B is orthogonal, B^-1 = B^T even for mirror reflection)
        val rImg = matMul3(matMul3(b, rDev), bT)

        val kTo = floatArrayOf(fxTo, 0f, cx, 0f, fyTo, cy, 0f, 0f, 1f)
        val kFromInv = floatArrayOf(1f / fxFrom, 0f, -cx / fxFrom, 0f, 1f / fyFrom, -cy / fyFrom, 0f, 0f, 1f)
        return matMul3(matMul3(kTo, rImg), kFromInv)
    }

    /** Projects a normalized [rect] via rotational homography; returns null if behind camera. */
    fun projectNormalizedRect(
        rect: NormalizedRect,
        width: Float,
        height: Float,
        homography: FloatArray,
    ): NormalizedRect? {
        val corners = arrayOf(
            rect.left * width to rect.top * height,
            rect.right * width to rect.top * height,
            rect.right * width to rect.bottom * height,
            rect.left * width to rect.bottom * height,
        )
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for ((x, y) in corners) {
            val z = homography[6] * x + homography[7] * y + homography[8]
            if (z <= 0.1f) return null
            val px = (homography[0] * x + homography[1] * y + homography[2]) / z
            val py = (homography[3] * x + homography[4] * y + homography[5]) / z
            if (px < minX) minX = px
            if (py < minY) minY = py
            if (px > maxX) maxX = px
            if (py > maxY) maxY = py
        }
        return NormalizedRect(
            left = minX / width,
            top = minY / height,
            right = maxX / width,
            bottom = maxY / height,
        )
    }

    private fun matMul3(a: FloatArray, b: FloatArray): FloatArray = FloatArray(9) { idx ->
        val row = idx / 3
        val col = idx % 3
        a[row * 3] * b[col] + a[row * 3 + 1] * b[3 + col] + a[row * 3 + 2] * b[6 + col]
    }
}
