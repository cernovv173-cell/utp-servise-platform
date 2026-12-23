package ru.utp.webuchet.data

/** File formats the app can safely keep with a project and hand to Android's viewer. */
enum class ProjectAttachmentType(val mimeType: String, val extension: String) {
    PDF("application/pdf", "pdf"),
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    GIF("image/gif", "gif"),
    WEBP("image/webp", "webp"),
    BMP("image/bmp", "bmp"),
    HEIC("image/heic", "heic"),
    AVIF("image/avif", "avif");

    companion object {
        fun detect(header: ByteArray): ProjectAttachmentType? = when {
            header.containsAscii("%PDF-", 1024) -> PDF
            header.startsWithBytes(0xFF, 0xD8, 0xFF) -> JPEG
            header.startsWithBytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> PNG
            header.startsWithAscii("GIF87a") || header.startsWithAscii("GIF89a") -> GIF
            header.startsWithAscii("BM") -> BMP
            header.startsWithAscii("RIFF") && header.asciiAt(8, 4) == "WEBP" -> WEBP
            header.asciiAt(4, 4) == "ftyp" -> when (header.asciiAt(8, 4)) {
                "heic", "heix", "hevc", "hevx", "mif1", "msf1" -> HEIC
                "avif", "avis" -> AVIF
                else -> null
            }
            else -> null
        }
    }
}

private fun ByteArray.startsWithBytes(vararg values: Int): Boolean =
    size >= values.size && values.indices.all { this[it] == values[it].toByte() }

private fun ByteArray.startsWithAscii(value: String): Boolean =
    size >= value.length && String(this, 0, value.length, Charsets.US_ASCII) == value

private fun ByteArray.asciiAt(offset: Int, length: Int): String? =
    if (offset < 0 || size < offset + length) null else String(this, offset, length, Charsets.US_ASCII)

private fun ByteArray.containsAscii(value: String, scanLimit: Int): Boolean {
    if (value.isEmpty()) return true
    val lastStart = (size - value.length).coerceAtMost(scanLimit - value.length)
    if (lastStart < 0) return false
    for (start in 0..lastStart) {
        if (String(this, start, value.length, Charsets.US_ASCII) == value) return true
    }
    return false
}
