package io.github.nullangst.corkcam.core.camera

/** How the RAW stream gets the frame the lens profile asks for. */
enum class RawPath(val label: String) {
    /** The whole sensor; any field-of-view crop happens when developing. */
    STANDARD("standard"),
    /** The sensor reads out the center at full pixel density (API 34 cropped RAW). */
    CROPPED("cropped_raw"),
    /** Full-resolution RAW, cropped when developing. */
    MAX_RES("max_res"),
    /** Binned RAW cropped when developing: low resolution for tight crops. */
    BINNED_CROP("binned_crop"),
}

/**
 * Picks the RAW path for a crop ratio, in the order the spec gives: cropped
 * RAW, then full-resolution RAW, then a binned crop with a warning. A path
 * that failed on this phone is skipped from then on.
 */
object RawStreamSetup {

    fun choose(cameras: RearCameras, cropRatio: Double, unit: CameraUnit, failed: Set<RawPath>): RawPath {
        if (cropRatio < 1.05) return RawPath.STANDARD
        if (cameras.croppedRaw && RawPath.CROPPED !in failed) return RawPath.CROPPED
        if (unit.ultraHighRes && cameras.maxResRawSize != null && RawPath.MAX_RES !in failed) return RawPath.MAX_RES
        return RawPath.BINNED_CROP
    }

    /** True when a binned crop leaves under 6 MP, which the camera screen warns about. */
    fun isLowResolution(path: RawPath, cameras: RearCameras, cropRatio: Double): Boolean =
        path == RawPath.BINNED_CROP &&
            cameras.rawSize.width * cameras.rawSize.height / (cropRatio * cropRatio) < 6_000_000
}
