package org.financecontrol.app.storage

import java.io.ByteArrayOutputStream
import java.io.InputStream

internal fun InputStream.readUpTo(limit: Int): ByteArray {
    val result = ByteArrayOutputStream(minOf(limit, 8192))
    val buffer = ByteArray(minOf(limit, 8192))
    var remaining = limit
    try {
        while (remaining > 0) {
            val size = read(buffer, 0, minOf(remaining, buffer.size))
            if (size < 0) break
            if (size == 0) {
                val byte = read()
                if (byte < 0) break
                result.write(byte)
                remaining--
            } else {
                result.write(buffer, 0, size)
                remaining -= size
            }
        }
        return result.toByteArray()
    } finally {
        buffer.fill(0)
    }
}
