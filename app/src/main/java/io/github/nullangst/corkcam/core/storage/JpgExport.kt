package io.github.nullangst.corkcam.core.storage

import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * JPG export with Android's encoder. A Display P3 bitmap gets its ICC profile
 * embedded by the encoder. EXIF and XMP are added afterwards with ExifInterface.
 * Android's encoder picks its own chroma subsampling; it can't be forced to 4:4:4.
 */
object JpgExport {

    fun write(bitmap: Bitmap, quality: Int, out: OutputStream) {
        check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(1, 100), out)) { "JPEG encode failed" }
        out.flush()
    }

    fun addMetadata(fd: ParcelFileDescriptor, m: ExportMetadata) {
        val exif = ExifInterface(fd.fileDescriptor)
        val date = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date(m.timestamp))
        exif.setAttribute(ExifInterface.TAG_MAKE, m.make)
        exif.setAttribute(ExifInterface.TAG_MODEL, m.model)
        exif.setAttribute(ExifInterface.TAG_SOFTWARE, m.software)
        exif.setAttribute(ExifInterface.TAG_DATETIME, date)
        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, date)
        exif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, m.exposureSeconds.toString())
        exif.setAttribute(ExifInterface.TAG_F_NUMBER, m.fNumber.toString())
        exif.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, m.iso.toString())
        exif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, "${(m.focalLengthMm * 1000).toLong()}/1000")
        exif.setAttribute(ExifInterface.TAG_XMP, XmpBuilder.build(m))
        exif.saveAttributes()
    }
}
