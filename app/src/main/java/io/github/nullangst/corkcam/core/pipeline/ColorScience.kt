package io.github.nullangst.corkcam.core.pipeline

import kotlin.math.abs
import kotlin.math.hypot

/** 3x3 matrices are DoubleArray(9), row-major. */
object Mat3 {
    val IDENTITY = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)

    fun mul(a: DoubleArray, b: DoubleArray) = DoubleArray(9) { i ->
        val r = i / 3
        val c = i % 3
        a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c]
    }

    fun apply(m: DoubleArray, v: DoubleArray) = doubleArrayOf(
        m[0] * v[0] + m[1] * v[1] + m[2] * v[2],
        m[3] * v[0] + m[4] * v[1] + m[5] * v[2],
        m[6] * v[0] + m[7] * v[1] + m[8] * v[2],
    )

    fun diag(v: DoubleArray) = doubleArrayOf(v[0], 0.0, 0.0, 0.0, v[1], 0.0, 0.0, 0.0, v[2])

    fun inv(m: DoubleArray): DoubleArray {
        val a = m[0]; val b = m[1]; val c = m[2]
        val d = m[3]; val e = m[4]; val f = m[5]
        val g = m[6]; val h = m[7]; val i = m[8]
        val det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
        require(abs(det) > 1e-12) { "singular matrix" }
        return doubleArrayOf(
            (e * i - f * h) / det, (c * h - b * i) / det, (b * f - c * e) / det,
            (f * g - d * i) / det, (a * i - c * g) / det, (c * d - a * f) / det,
            (d * h - e * g) / det, (b * g - a * h) / det, (a * e - b * d) / det,
        )
    }

    fun lerp(a: DoubleArray, b: DoubleArray, t: Double) = DoubleArray(9) { a[it] + (b[it] - a[it]) * t }

    fun toFloat(m: DoubleArray) = FloatArray(9) { m[it].toFloat() }
}

/** The white balance and camera-to-working matrix for one develop. */
class ColorSolution(
    /** Multipliers for camera red, green, blue; the smallest is 1. */
    val wb: FloatArray,
    /** White-balanced camera RGB to linear Rec.2020 (D65). */
    val cameraToRec2020: FloatArray,
    val kelvin: Double,
    val tint: Double,
)

/**
 * DNG color: white balance from a white point, matrices interpolated by
 * temperature between the two calibration illuminants, output in linear Rec.2020.
 */
object ColorScience {

    val XYZ_TO_REC2020 = doubleArrayOf(
        1.7166512, -0.3556708, -0.2533663,
        -0.6666844, 1.6164812, 0.0157685,
        0.0176399, -0.0427706, 0.9421031,
    )
    val REC2020_TO_XYZ = doubleArrayOf(
        0.6369580, 0.1446169, 0.1688810,
        0.2627002, 0.6779981, 0.0593017,
        0.0000000, 0.0280727, 1.0609851,
    )
    val XYZ_TO_SRGB = doubleArrayOf(
        3.2404542, -1.5371385, -0.4985314,
        -0.9692660, 1.8760108, 0.0415560,
        0.0556434, -0.2040259, 1.0572252,
    )
    val XYZ_TO_P3 = doubleArrayOf(
        2.4934969, -0.9313836, -0.4027108,
        -0.8294890, 1.7626641, 0.0236247,
        0.0358458, -0.0761724, 0.9568845,
    )
    val D50 = doubleArrayOf(0.96422, 1.0, 0.82521)
    val D65 = doubleArrayOf(0.95047, 1.0, 1.08883)

    private val BRADFORD = doubleArrayOf(
        0.8951, 0.2664, -0.1614,
        -0.7502, 1.7135, 0.0367,
        0.0389, -0.0685, 1.0296,
    )

    private val SRGB_TO_REC2020 by lazy { Mat3.mul(XYZ_TO_REC2020, Mat3.inv(XYZ_TO_SRGB)) }

    /** Linear sRGB to linear Rec.2020. */
    fun srgbToRec2020(r: Float, g: Float, b: Float): FloatArray {
        val v = Mat3.apply(SRGB_TO_REC2020, doubleArrayOf(r.toDouble(), g.toDouble(), b.toDouble()))
        return floatArrayOf(v[0].toFloat(), v[1].toFloat(), v[2].toFloat())
    }

    fun rec2020To(target: DoubleArray) = Mat3.mul(target, REC2020_TO_XYZ)

    fun bradford(srcWhite: DoubleArray, dstWhite: DoubleArray): DoubleArray {
        val s = Mat3.apply(BRADFORD, srcWhite)
        val d = Mat3.apply(BRADFORD, dstWhite)
        val scale = Mat3.diag(doubleArrayOf(d[0] / s[0], d[1] / s[1], d[2] / s[2]))
        return Mat3.mul(Mat3.inv(BRADFORD), Mat3.mul(scale, BRADFORD))
    }

    fun xyToXyz(x: Double, y: Double) = doubleArrayOf(x / y, 1.0, (1 - x - y) / y)

    fun xyzToXy(v: DoubleArray): DoubleArray {
        val s = v[0] + v[1] + v[2]
        return doubleArrayOf(v[0] / s, v[1] / s)
    }

    /** Planckian locus, Kim et al. cubic fit, 1667 K to 25000 K. */
    fun planckXy(kelvin: Double): DoubleArray {
        val t = kelvin.coerceIn(1667.0, 25000.0)
        val x = if (t <= 4000) {
            -0.2661239e9 / (t * t * t) - 0.2343589e6 / (t * t) + 0.8776956e3 / t + 0.179910
        } else {
            -3.0258469e9 / (t * t * t) + 2.1070379e6 / (t * t) + 0.2226347e3 / t + 0.240390
        }
        val y = when {
            t <= 2222 -> -1.1063814 * x * x * x - 1.34811020 * x * x + 2.18555832 * x - 0.20219683
            t <= 4000 -> -0.9549476 * x * x * x - 1.37418593 * x * x + 2.09137015 * x - 0.16748867
            else -> 3.0817580 * x * x * x - 5.87338670 * x * x + 3.75112997 * x - 0.37001483
        }
        return doubleArrayOf(x, y)
    }

    private fun xyToUv(xy: DoubleArray): DoubleArray {
        val d = -2 * xy[0] + 12 * xy[1] + 3
        return doubleArrayOf(4 * xy[0] / d, 6 * xy[1] / d)
    }

    private fun uvToXy(uv: DoubleArray): DoubleArray {
        val d = 2 * uv[0] - 8 * uv[1] + 4
        return doubleArrayOf(3 * uv[0] / d, 2 * uv[1] / d)
    }

    /** Tint is in the familiar editor units: +150 magenta to -150 green, about Duv -0.05..0.05. */
    fun tempTintToXy(kelvin: Double, tint: Double): DoubleArray {
        val uv = xyToUv(planckXy(kelvin))
        val uv2 = xyToUv(planckXy(kelvin + 10))
        val du = uv2[0] - uv[0]
        val dv = uv2[1] - uv[1]
        val len = hypot(du, dv)
        val duv = -tint / 3000.0
        // Perpendicular to the locus, positive toward green.
        val nu = -dv / len
        val nv = du / len
        return uvToXy(doubleArrayOf(uv[0] + nu * duv, uv[1] + nv * duv))
    }

    /** Inverse of [tempTintToXy] by searching the locus in mired. */
    fun xyToTempTint(xy: DoubleArray): DoubleArray {
        val uv = xyToUv(xy)
        var lo = 1e6 / 25000.0
        var hi = 1e6 / 1667.0
        fun dist(mired: Double): Double {
            val p = xyToUv(planckXy(1e6 / mired))
            return hypot(p[0] - uv[0], p[1] - uv[1])
        }
        repeat(60) {
            val m1 = lo + (hi - lo) / 3
            val m2 = hi - (hi - lo) / 3
            if (dist(m1) < dist(m2)) hi = m2 else lo = m1
        }
        val kelvin = 1e6 / ((lo + hi) / 2)
        val base = xyToUv(planckXy(kelvin))
        val next = xyToUv(planckXy(kelvin + 10))
        val du = next[0] - base[0]
        val dv = next[1] - base[1]
        val len = hypot(du, dv)
        val signed = ((uv[0] - base[0]) * (-dv / len) + (uv[1] - base[1]) * (du / len))
        return doubleArrayOf(kelvin, -signed * 3000.0)
    }

    /** EXIF light source codes to kelvin. */
    fun illuminantKelvin(code: Int): Double = when (code) {
        17, 3 -> 2856.0
        24 -> 3200.0
        15 -> 3450.0
        14 -> 4150.0
        18 -> 4874.0
        13, 23 -> 5000.0
        1, 4, 9 -> 5500.0
        20 -> 5500.0
        12 -> 6430.0
        21 -> 6504.0
        10 -> 6500.0
        19 -> 6774.0
        11 -> 7500.0
        22 -> 7504.0
        else -> 5000.0
    }

    /** Weight of matrix 2 for a given white temperature, interpolated in 1/T. */
    private fun weight2(dng: DngImage, kelvin: Double): Double {
        if (dng.colorMatrix2 == null) return 0.0
        val t1 = illuminantKelvin(dng.illuminant1)
        val t2 = illuminantKelvin(dng.illuminant2)
        if (abs(t1 - t2) < 1) return 0.0
        val w = (1 / kelvin - 1 / t1) / (1 / t2 - 1 / t1)
        return w.coerceIn(0.0, 1.0)
    }

    private fun xyzToCamera(dng: DngImage, kelvin: Double): DoubleArray {
        val w = weight2(dng, kelvin)
        val cm1 = dng.colorMatrix1 ?: error("DNG has no ColorMatrix1")
        val cm = if (dng.colorMatrix2 != null) Mat3.lerp(cm1, dng.colorMatrix2, w) else cm1
        val cc1 = dng.cameraCalibration1 ?: Mat3.IDENTITY
        val cc = if (dng.cameraCalibration2 != null) Mat3.lerp(cc1, dng.cameraCalibration2, w) else cc1
        return Mat3.mul(cc, cm)
    }

    /** The scene white implied by the camera's as-shot neutral, by fixed-point iteration. */
    fun asShotXy(dng: DngImage): DoubleArray {
        val neutral = dng.asShotNeutral ?: return xyzToXy(D50)
        var xy = xyzToXy(D50)
        repeat(20) {
            val kelvin = xyToTempTint(xy)[0]
            val camToXyz = Mat3.inv(xyzToCamera(dng, kelvin))
            xy = xyzToXy(Mat3.apply(camToXyz, neutral))
        }
        return xy
    }

    /** White balance and matrix for a white point given in xy. */
    fun solve(dng: DngImage, whiteXy: DoubleArray): ColorSolution {
        val tt = xyToTempTint(whiteXy)
        val kelvin = tt[0]
        val xyzToCam = xyzToCamera(dng, kelvin)
        val white = xyToXyz(whiteXy[0], whiteXy[1])
        val neutral = Mat3.apply(xyzToCam, white)
        val inv = DoubleArray(3) { 1.0 / neutral[it] }
        val s = inv.min()
        val wb = DoubleArray(3) { inv[it] / s }

        // Balanced camera RGB = s * cam / neutral. Undo s, then go to XYZ.
        val camToRec2020 = if (dng.forwardMatrix1 != null) {
            val w = weight2(dng, kelvin)
            val fm = if (dng.forwardMatrix2 != null) Mat3.lerp(dng.forwardMatrix1, dng.forwardMatrix2, w) else dng.forwardMatrix1
            val toXyzD50 = Mat3.mul(fm, Mat3.diag(doubleArrayOf(1 / s, 1 / s, 1 / s)))
            Mat3.mul(XYZ_TO_REC2020, Mat3.mul(bradford(D50, D65), toXyzD50))
        } else {
            val camToXyz = Mat3.mul(Mat3.inv(xyzToCam), Mat3.diag(DoubleArray(3) { neutral[it] / s }))
            Mat3.mul(XYZ_TO_REC2020, Mat3.mul(bradford(white, D65), camToXyz))
        }
        return ColorSolution(FloatArray(3) { wb[it].toFloat() }, Mat3.toFloat(camToRec2020), kelvin, tt[1])
    }
}
