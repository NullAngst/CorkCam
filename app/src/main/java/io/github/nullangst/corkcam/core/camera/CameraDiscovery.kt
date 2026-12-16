package io.github.nullangst.corkcam.core.camera

import android.graphics.ImageFormat
import android.graphics.Rect
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.util.Range
import android.util.Size
import io.github.nullangst.corkcam.core.Constants
import io.github.nullangst.corkcam.core.emulation.SensorLimits
import kotlin.math.sqrt

/** One physical rear camera behind the logical one. */
class CameraUnit(
    val id: String,
    val chars: CameraCharacteristics,
    val focalMm: Float,
    val equivalentFocalMm: Float,
    val aperture: Float,
    val activeArray: Rect,
    val ultraHighRes: Boolean,
    val isoRange: Range<Int>,
    val exposureRange: Range<Long>,
    /** True when the lens has optical stabilization. */
    val ois: Boolean = false,
) {
    val limits: SensorLimits
        get() = SensorLimits(isoRange.lower, isoRange.upper, exposureRange.lower / 1e9, minOf(exposureRange.upper / 1e9, 30.0))
}

/**
 * The rear logical camera and its physical cameras. CorkCam always opens the
 * logical camera and picks lenses with the zoom ratio; each DNG is written
 * with the characteristics of the physical camera that actually captured it.
 */
class RearCameras(
    val logicalId: String,
    val logicalChars: CameraCharacteristics,
    val units: List<CameraUnit>,
    val rawSize: Size,
    val maxResRawSize: Size?,
    val croppedRaw: Boolean,
    val zoomRange: Range<Float>,
    /** ImageFormat of the full-resolution RAW stream: RAW_SENSOR, or RAW10 when that's all the phone lists. */
    val maxResRawFormat: Int = ImageFormat.RAW_SENSOR,
) {
    /** The camera at zoom 1.0, the one the logical camera's field of view is measured against. */
    val main: CameraUnit get() = units.minByOrNull { kotlin.math.abs(it.equivalentFocalMm - 24f) } ?: units.first()

    fun unit(id: String?): CameraUnit = units.firstOrNull { it.id == id } ?: main

    /** Zoom ratio that frames [equivalentFocalMm], clamped to what the camera allows. */
    fun zoomFor(equivalentFocalMm: Double): Float =
        (equivalentFocalMm / main.equivalentFocalMm).toFloat().coerceIn(zoomRange.lower, zoomRange.upper)

    /** The physical camera the HAL should pick for a focal length: the narrowest that still covers it. */
    fun unitForFocal(equivalentFocalMm: Double): CameraUnit =
        units.filter { it.equivalentFocalMm <= equivalentFocalMm * 1.02 }.maxByOrNull { it.equivalentFocalMm }
            ?: units.minBy { it.equivalentFocalMm }
}

object CameraDiscovery {

    fun discover(manager: CameraManager): RearCameras {
        val rear = manager.cameraIdList.map { it to manager.getCameraCharacteristics(it) }
            .filter { it.second.get(CameraCharacteristics.LENS_FACING) == CameraMetadata.LENS_FACING_BACK }
            .filter { caps(it.second).contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_RAW) }
        require(rear.isNotEmpty()) { "no rear camera with RAW support" }
        val (logicalId, logical) = rear.firstOrNull {
            caps(it.second).contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA)
        } ?: rear.first()

        val physicalIds = logical.physicalCameraIds.ifEmpty { setOf(logicalId) }
        val units = physicalIds.mapNotNull { id ->
            runCatching { unit(id, manager.getCameraCharacteristics(id)) }.getOrNull()
        }.ifEmpty { listOf(unit(logicalId, logical)) }.sortedBy { it.equivalentFocalMm }

        val map = logical.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)!!
        val rawSize = map.getOutputSizes(ImageFormat.RAW_SENSOR).maxBy { it.width * it.height }
        val maxMap = logical.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION)
        // Some phones (Pixel 11 Pro XL) list full resolution only as RAW10 and without the
        // ultra-high-resolution capability; the experimental 50 MP path tries it anyway.
        val maxSensor = maxMap?.getOutputSizes(ImageFormat.RAW_SENSOR)?.maxByOrNull { it.width * it.height }
        val max10 = maxMap?.getOutputSizes(ImageFormat.RAW10)?.maxByOrNull { it.width * it.height }
        val maxFormat = if (maxSensor == null && max10 != null) ImageFormat.RAW10 else ImageFormat.RAW_SENSOR
        val maxRes = maxSensor ?: max10
        val useCases = logical.get(CameraCharacteristics.SCALER_AVAILABLE_STREAM_USE_CASES) ?: LongArray(0)
        val cropped = useCases.contains(CameraMetadata.SCALER_AVAILABLE_STREAM_USE_CASES_CROPPED_RAW.toLong())
        val zoom = logical.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) ?: Range(1f, 1f)
        return RearCameras(logicalId, logical, units, rawSize, maxRes?.takeIf { it.width > rawSize.width }, cropped, zoom, maxFormat)
    }

    private fun caps(c: CameraCharacteristics) =
        c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toList() ?: emptyList()

    private fun unit(id: String, c: CameraCharacteristics): CameraUnit {
        val focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: 4.0f
        val physical = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)!!
        val pixelArray = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)!!
        val active = c.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)!!
        val w = physical.width * active.width() / pixelArray.width
        val h = physical.height * active.height() / pixelArray.height
        val diag = sqrt(w * w + h * h)
        val eq = (focal * Constants.EQUIVALENT_DIAGONAL_MM / diag).toFloat()
        return CameraUnit(
            id = id,
            chars = c,
            focalMm = focal,
            equivalentFocalMm = eq,
            aperture = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.firstOrNull() ?: 1.8f,
            activeArray = active,
            ultraHighRes = caps(c).contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_ULTRA_HIGH_RESOLUTION_SENSOR),
            isoRange = c.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE) ?: Range(50, 3200),
            exposureRange = c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE) ?: Range(100_000L, 1_000_000_000L),
            ois = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
                ?.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON) == true,
        )
    }
}
