package io.github.nullangst.corkcam.core.styles

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One field of a Darktable parameter struct, in declaration order. */
data class ParamField(
    val name: String,
    val type: Type,
    val label: String = name,
    val min: Float = 0f,
    val max: Float = 1f,
    val default: Float = 0f,
    /** Factor between the stored value and what Darktable's slider shows, e.g. 100 for percent. */
    val display: Float = 1f,
    /** Shown in the Advanced panel when true. */
    val editable: Boolean = false,
    val chars: Int = 0,
) {
    enum class Type { F32, I32, BOOL, CHARS }

    val size: Int get() = when (type) {
        Type.CHARS -> chars
        else -> 4
    }
}

/**
 * The layout of one Darktable module's `op_params` for one parameter version.
 * Darktable dumps the C struct little-endian with no padding between 4-byte fields.
 */
class StructLayout(val operation: String, val version: Int, val fields: List<ParamField>) {
    val size: Int = fields.sumOf { it.size }

    fun field(name: String): ParamField? = fields.firstOrNull { it.name == name }

    fun decode(bytes: ByteArray): ModuleParams {
        require(bytes.size == size) {
            "unexpected parameter size ${bytes.size} for $operation v$version (expected $size)"
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val values = LinkedHashMap<String, Any>()
        for (f in fields) {
            values[f.name] = when (f.type) {
                ParamField.Type.F32 -> buf.float
                ParamField.Type.I32 -> buf.int
                ParamField.Type.BOOL -> buf.int != 0
                ParamField.Type.CHARS -> {
                    val raw = ByteArray(f.chars)
                    buf.get(raw)
                    val end = raw.indexOf(0).let { if (it < 0) raw.size else it }
                    String(raw, 0, end, Charsets.UTF_8)
                }
            }
        }
        return ModuleParams(this, values)
    }

    fun encode(params: ModuleParams): ByteArray {
        val buf = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        for (f in fields) {
            val v = params.values[f.name]
            when (f.type) {
                ParamField.Type.F32 -> buf.putFloat((v as? Number)?.toFloat() ?: f.default)
                ParamField.Type.I32 -> buf.putInt((v as? Number)?.toInt() ?: f.default.toInt())
                ParamField.Type.BOOL -> buf.putInt(if (v as? Boolean ?: (f.default != 0f)) 1 else 0)
                ParamField.Type.CHARS -> {
                    val raw = ByteArray(f.chars)
                    val s = (v as? String ?: "").toByteArray(Charsets.UTF_8)
                    System.arraycopy(s, 0, raw, 0, minOf(s.size, f.chars - 1))
                    buf.put(raw)
                }
            }
        }
        return buf.array()
    }

    fun defaults(): ModuleParams {
        val values = LinkedHashMap<String, Any>()
        for (f in fields) {
            values[f.name] = when (f.type) {
                ParamField.Type.F32 -> f.default
                ParamField.Type.I32 -> f.default.toInt()
                ParamField.Type.BOOL -> f.default != 0f
                ParamField.Type.CHARS -> ""
            }
        }
        return ModuleParams(this, values)
    }
}

/** Decoded parameters of one module instance, by field name. */
class ModuleParams(val layout: StructLayout, val values: MutableMap<String, Any>) {
    val operation: String get() = layout.operation

    fun f(name: String): Float = (values[name] as? Number)?.toFloat()
        ?: (if (values[name] == true) 1f else 0f)

    fun i(name: String): Int = (values[name] as? Number)?.toInt() ?: 0
    fun b(name: String): Boolean = values[name] as? Boolean ?: (i(name) != 0)
    fun s(name: String): String = values[name] as? String ?: ""

    fun set(name: String, value: Any) {
        values[name] = value
    }

    fun copy(): ModuleParams = ModuleParams(layout, LinkedHashMap(values))
}

/** Small helpers for writing layout tables. */
internal fun f32(
    name: String,
    label: String = name,
    min: Float = 0f,
    max: Float = 1f,
    default: Float = 0f,
    display: Float = 1f,
    editable: Boolean = false,
) = ParamField(name, ParamField.Type.F32, label, min, max, default, display, editable)

internal fun i32(name: String, default: Int = 0) =
    ParamField(name, ParamField.Type.I32, default = default.toFloat())

internal fun bool(name: String, default: Boolean = false) =
    ParamField(name, ParamField.Type.BOOL, default = if (default) 1f else 0f)

internal fun chars(name: String, count: Int) =
    ParamField(name, ParamField.Type.CHARS, chars = count)
