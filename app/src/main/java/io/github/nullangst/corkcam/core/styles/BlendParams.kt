package io.github.nullangst.corkcam.core.styles

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The parts of Darktable's blendop parameters CorkCam honors: the mask mode,
 * the blend mode and the opacity. The leading fields of the struct are
 * mask_mode, blend_cst, blend_mode, blend_parameter, opacity.
 */
class BlendParams(
    val maskMode: Int,
    val colorSpace: Int,
    val blendMode: Int,
    val opacity: Float,
) {
    /** Darktable mask mode bits: 1 enabled, 2 drawn mask, 4 parametric mask, 8 raster, 16 flexi mask (5.8). */
    val usesMask: Boolean get() = (maskMode and (MASK_DRAWN or MASK_CONDITIONAL or MASK_RASTER or MASK_FLEXI)) != 0

    val isNormalBlend: Boolean get() = blendMode == BLEND_NORMAL || blendMode == BLEND_NORMAL_BOUNDED

    companion object {
        private const val MASK_DRAWN = 2
        private const val MASK_CONDITIONAL = 4
        private const val MASK_RASTER = 8
        private const val MASK_FLEXI = 16
        private const val BLEND_NORMAL = 0x18
        private const val BLEND_NORMAL_BOUNDED = 0x17
        const val CST_LAB = 2
        const val CST_RGB_SCENE = 4

        fun parse(bytes: ByteArray): BlendParams {
            if (bytes.size < 20) return BlendParams(0, CST_RGB_SCENE, BLEND_NORMAL, 100f)
            val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val mask = b.int
            val cst = b.int
            val mode = b.int
            b.float // blend_parameter
            val opacity = b.float
            return BlendParams(mask, cst, mode, opacity)
        }

        /**
         * Default blendop v14 blobs, copied from Darktable-written styles: normal
         * blending, 100% opacity, no mask. One for RGB modules, one for Lab modules.
         */
        private const val DEFAULT_RGB_HEX = "000000000400000018000000000000000000c84200000000000000000000000000000000050000000000000000000000000000000000000001000000000000000000000000000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f0000000000000000000000000000000000000000000000000000000000000000789ad4c0789ad4c00000000000000000789ad4c0789ad4c00000000000000000000000000000000000000000000000000000000000000000ffffffff00000000"
        private const val DEFAULT_LAB_HEX = "000000000200000018000000000000000000c84200000000000000000000000000000000050000000000000000000000000000000000000001000000000000000000000000000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000803f0000803f00000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000000ffffffff00000000"
        const val BLEND_VERSION = 14

        /** A default blob for [colorSpace] with the opacity set. */
        fun defaultBlob(colorSpace: Int, opacity: Float): ByteArray {
            val bytes = hexToBytes(if (colorSpace == CST_LAB) DEFAULT_LAB_HEX else DEFAULT_RGB_HEX)
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).putFloat(16, opacity)
            return bytes
        }
    }
}
