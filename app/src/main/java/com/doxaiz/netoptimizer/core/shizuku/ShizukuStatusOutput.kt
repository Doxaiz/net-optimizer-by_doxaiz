package com.doxaiz.netoptimizer.core.shizuku

import java.io.Reader

/** Only a short system status is expected; oversized or non-progressing output is unknown. */
internal object ShizukuStatusOutput {
    private const val MAX_CHARS = 512

    fun read(reader: Reader): String? {
        val text = StringBuilder()
        val buffer = CharArray(128)
        while (true) {
            val remaining = MAX_CHARS + 1 - text.length
            val count = reader.read(buffer, 0, minOf(buffer.size, remaining))
            if (count < 0) return text.toString()
            if (count == 0) return null
            text.append(buffer, 0, count)
            if (text.length > MAX_CHARS) return null
        }
    }
}
