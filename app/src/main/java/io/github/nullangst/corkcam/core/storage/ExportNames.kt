package io.github.nullangst.corkcam.core.storage

import io.github.nullangst.corkcam.core.Constants
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * File names for a frame's exports in PNG-Export and JPG-Export, without the
 * extension. Named from the frame so two shots in the same second never
 * share an export.
 */
object ExportNames {

    /** CorkCam_20261215_223321_616 for IMG_20261215_223321_616. */
    fun base(frameName: String): String =
        Constants.EXPORT_FILE_PREFIX + frameName.removePrefix(Constants.RAW_FILE_PREFIX)

    /**
     * The name builds before 0.2.0 used: capture time to the second. Kept so
     * deleting a frame can find exports made by those builds.
     */
    fun legacyBase(captureTimestamp: Long): String =
        Constants.EXPORT_FILE_PREFIX + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(captureTimestamp))
}
