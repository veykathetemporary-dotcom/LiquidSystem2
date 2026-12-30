package com.liquidsystem.nowbar

import java.io.InputStream

/**
 * Finds class names inside compiled Android code (.dex or .vdex) by looking for type
 * descriptors such as `Lcom/vendor/NowBarView;`. Used to discover what this phone's
 * System UI calls its Now Bar parts, which differs between One UI builds.
 */
object ClassNameScanner {
    private const val CHUNK = 1 shl 20
    private const val OVERLAP = 512

    fun scan(input: InputStream, needle: String): Set<String> {
        val wanted = needle.toByteArray(Charsets.US_ASCII)
        val buffer = ByteArray(CHUNK + OVERLAP)
        val found = sortedSetOf<String>()
        var kept = 0
        while (true) {
            var filled = kept
            while (filled < buffer.size) {
                val read = input.read(buffer, filled, buffer.size - filled)
                if (read < 0) break
                filled += read
            }
            collect(buffer, filled, wanted, found)
            if (filled < buffer.size) return found
            System.arraycopy(buffer, filled - OVERLAP, buffer, 0, OVERLAP)
            kept = OVERLAP
        }
    }

    private fun collect(data: ByteArray, size: Int, wanted: ByteArray, into: MutableSet<String>) {
        var i = 0
        while (i <= size - wanted.size) {
            if (!matches(data, i, wanted)) {
                i++
                continue
            }
            var start = i
            while (start > 0 && isNameByte(data[start - 1])) start--
            var end = i + wanted.size
            while (end < size && isNameByte(data[end])) end++
            if (end < size && data[end] == ';'.code.toByte()) {
                // Skip anything before the leading 'L' (the string's length byte can look like a letter).
                var from = start
                while (from < i && !(data[from] == 'L'.code.toByte() && hasSlash(data, from + 1, end))) from++
                if (data[from] == 'L'.code.toByte() && from < i) {
                    into += String(data, from + 1, end - from - 1, Charsets.US_ASCII).replace('/', '.')
                }
            }
            i = end
        }
    }

    private fun matches(data: ByteArray, at: Int, wanted: ByteArray): Boolean {
        for (j in wanted.indices) if (data[at + j] != wanted[j]) return false
        return true
    }

    private fun hasSlash(data: ByteArray, from: Int, to: Int): Boolean {
        for (j in from until to) if (data[j] == '/'.code.toByte()) return true
        return false
    }

    private fun isNameByte(b: Byte): Boolean {
        val c = b.toInt().toChar()
        return c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '/' || c == '_' || c == '$'
    }
}
