package ru.utp.webuchet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.charset.StandardCharsets

class ProjectAttachmentTypeTest {
    @Test
    fun detectsPdfEvenWhenItsHeaderIsNotAtByteZero() {
        assertEquals(ProjectAttachmentType.PDF, ProjectAttachmentType.detect("%PDF-1.7".toByteArray()))
        assertEquals(ProjectAttachmentType.PDF, ProjectAttachmentType.detect("\n%PDF-1.7".toByteArray()))
    }

    @Test
    fun detectsCommonImageSignatures() {
        assertEquals(ProjectAttachmentType.JPEG, ProjectAttachmentType.detect(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())))
        assertEquals(
            ProjectAttachmentType.PNG,
            ProjectAttachmentType.detect(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)),
        )
        assertEquals(ProjectAttachmentType.WEBP, ProjectAttachmentType.detect("RIFF0000WEBP".toByteArray(StandardCharsets.US_ASCII)))
    }

    @Test
    fun rejectsUnknownFileContent() {
        assertNull(ProjectAttachmentType.detect("not a pdf".toByteArray()))
    }
}
