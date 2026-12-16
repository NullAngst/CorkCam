package io.github.nullangst.corkcam.core.camera

import android.graphics.Rect
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.MeteringRectangle

enum class FlashSetting(val label: String) { OFF("Off"), ON("On"), AUTO("Auto") }

/** Where the meter and focus look, in normalized preview coordinates, or center-weighted. */
data class MeterPoint(val x: Float, val y: Float)

/** Everything the preview request needs, set by the camera screen. */
data class PreviewSettings(
    val zoomRatio: Float = 1f,
    /** Manual sensor exposure; null leaves the camera's AE running for metering. */
    val manualExposureNs: Long? = null,
    val manualIso: Int? = null,
    val exposureCompSteps: Int = 0,
    val centerWeighted: Boolean = true,
    val meterPoint: MeterPoint? = null,
    /** Manual focus in diopters; null is continuous autofocus. */
    val focusDiopters: Float? = null,
    val focusPoint: MeterPoint? = null,
    val ois: Boolean = true,
    val flash: FlashSetting = FlashSetting.OFF,
)

/** Applies [PreviewSettings] to a request builder. */
object ManualControls {

    fun apply(b: CaptureRequest.Builder, s: PreviewSettings, activeArray: Rect) {
        b.set(CaptureRequest.CONTROL_ZOOM_RATIO, s.zoomRatio)
        b.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
        if (s.manualExposureNs != null && s.manualIso != null) {
            b.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
            b.set(CaptureRequest.SENSOR_EXPOSURE_TIME, s.manualExposureNs)
            b.set(CaptureRequest.SENSOR_SENSITIVITY, s.manualIso)
            b.set(CaptureRequest.SENSOR_FRAME_DURATION, s.manualExposureNs.coerceAtLeast(33_333_333L))
        } else {
            b.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON)
            b.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, s.exposureCompSteps)
        }
        val region = meterRegion(s, activeArray)
        b.set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(region))
        if (s.focusDiopters != null) {
            b.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
            b.set(CaptureRequest.LENS_FOCUS_DISTANCE, s.focusDiopters)
        } else {
            b.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            s.focusPoint?.let { b.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(pointRegion(it, activeArray, 0.1f))) }
        }
        b.set(
            CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
            if (s.ois) CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON else CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_OFF,
        )
        b.set(CaptureRequest.STATISTICS_LENS_SHADING_MAP_MODE, CameraMetadata.STATISTICS_LENS_SHADING_MAP_MODE_ON)
    }

    /** The settings for the still: exposure fixed, focus held, shading map on. */
    fun applyStill(b: CaptureRequest.Builder, s: PreviewSettings, exposureNs: Long, iso: Int, activeArray: Rect) {
        apply(b, s.copy(manualExposureNs = exposureNs, manualIso = iso), activeArray)
        b.set(CaptureRequest.SENSOR_FRAME_DURATION, exposureNs)
        if (s.focusDiopters == null) b.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_AUTO)
    }

    private fun meterRegion(s: PreviewSettings, a: Rect): MeteringRectangle {
        s.meterPoint?.takeIf { !s.centerWeighted }?.let { return pointRegion(it, a, 0.15f) }
        // Center-weighted: the middle 60% of the frame.
        val w = (a.width() * 0.6f).toInt()
        val h = (a.height() * 0.6f).toInt()
        return MeteringRectangle(a.left + (a.width() - w) / 2, a.top + (a.height() - h) / 2, w, h, MeteringRectangle.METERING_WEIGHT_MAX)
    }

    private fun pointRegion(p: MeterPoint, a: Rect, size: Float): MeteringRectangle {
        val w = (a.width() * size).toInt()
        val h = (a.height() * size).toInt()
        val cx = a.left + (p.x * a.width()).toInt()
        val cy = a.top + (p.y * a.height()).toInt()
        val x = (cx - w / 2).coerceIn(a.left, a.right - w)
        val y = (cy - h / 2).coerceIn(a.top, a.bottom - h)
        return MeteringRectangle(x, y, w, h, MeteringRectangle.METERING_WEIGHT_MAX)
    }
}
