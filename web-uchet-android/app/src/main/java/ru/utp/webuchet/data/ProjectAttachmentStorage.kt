package ru.utp.webuchet.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Copies only supported PDF/image files into app-private storage; document-provider URIs never linger. */
class ProjectAttachmentStorage(private val context: Context) {
    private val root = File(context.filesDir, "attachments")

    fun import(projectId: String, uri: Uri): ProjectAttachment {
        require(UUID_PATTERN.matches(projectId)) { "Не удалось определить проект для файла." }
        val projectDirectory = File(root, projectId)
        check(projectDirectory.mkdirs() || projectDirectory.isDirectory) { "Не удалось подготовить папку файлов проекта." }
        val canonicalRoot = root.canonicalFile
        val canonicalDirectory = projectDirectory.canonicalFile
        require(canonicalDirectory.parentFile == canonicalRoot) { "Недопустимая папка проекта." }

        val temporary = File.createTempFile("pending-", ".tmp", canonicalDirectory)
        try {
            val header = ByteArray(HEADER_BYTES)
            var headerSize = 0
            var totalSize = 0L
            val source = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Не удалось открыть выбранный файл.")
            source.use { input ->
                FileOutputStream(temporary).buffered().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count == 0) continue
                        totalSize += count
                        require(totalSize <= MAX_ATTACHMENT_BYTES) { "PDF или фото должно быть не больше 25 МБ." }
                        val headerCount = minOf(count, header.size - headerSize)
                        if (headerCount > 0) {
                            buffer.copyInto(header, destinationOffset = headerSize, startIndex = 0, endIndex = headerCount)
                            headerSize += headerCount
                        }
                        output.write(buffer, 0, count)
                    }
                    output.flush()
                }
            }
            require(totalSize > 0L) { "Выбранный файл пуст." }
            val type = ProjectAttachmentType.detect(header.copyOf(headerSize))
                ?: throw IllegalArgumentException("Поддерживаются PDF и изображения JPG, PNG, GIF, WEBP, BMP, HEIC или AVIF.")
            val id = UUID.randomUUID().toString()
            val destination = File(canonicalDirectory, "$id.${type.extension}")
            check(temporary.renameTo(destination)) { "Не удалось сохранить файл проекта." }
            return ProjectAttachment(
                id = id,
                projectId = projectId,
                displayName = queryDisplayName(uri).ifBlank { "Файл проекта.${type.extension}" },
                relativePath = "attachments/$projectId/${destination.name}",
                mimeType = type.mimeType,
                sizeBytes = totalSize,
                createdAt = System.currentTimeMillis(),
            )
        } finally {
            temporary.delete()
        }
    }

    fun importGeneratedPdf(projectId: String, source: File, displayName: String): ProjectAttachment {
        require(UUID_PATTERN.matches(projectId)) { "Не удалось определить проект для файла." }
        require(source.isFile && source.length() in 1..MAX_ATTACHMENT_BYTES) { "Сгенерированный PDF пуст или слишком велик." }
        val header = ByteArray(5)
        source.inputStream().use { input ->
            require(input.read(header) == header.size && ProjectAttachmentType.detect(header) == ProjectAttachmentType.PDF) {
                "Сгенерированный файл не прошёл проверку формата PDF."
            }
        }
        val projectDirectory = File(root, projectId)
        check(projectDirectory.mkdirs() || projectDirectory.isDirectory) { "Не удалось подготовить папку файлов проекта." }
        val canonicalRoot = root.canonicalFile
        val canonicalDirectory = projectDirectory.canonicalFile
        require(canonicalDirectory.parentFile == canonicalRoot) { "Недопустимая папка проекта." }
        val id = UUID.randomUUID().toString()
        val destination = File(canonicalDirectory, "$id.pdf")
        source.copyTo(destination, overwrite = false)
        return ProjectAttachment(
            id = id,
            projectId = projectId,
            displayName = displayName.filterNot { it.isISOControl() }.take(120).ifBlank { "Смета.pdf" },
            relativePath = "attachments/$projectId/${destination.name}",
            mimeType = "application/pdf",
            sizeBytes = destination.length(),
            createdAt = System.currentTimeMillis(),
        )
    }

    fun resolve(relativePath: String): File? {
        if (!relativePath.startsWith("attachments/")) return null
        val file = File(context.filesDir, relativePath).canonicalFile
        val canonicalRoot = root.canonicalFile
        if (!file.path.startsWith(canonicalRoot.path + File.separator) || !file.isFile) return null
        return file
    }

    fun delete(relativePath: String) {
        resolve(relativePath)?.delete()
    }

    private fun queryDisplayName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else ""
        }.orEmpty()
    }.getOrDefault("").substringAfterLast('/').substringAfterLast('\\')
        .filterNot { it.isISOControl() }
        .take(120)

    companion object {
        const val MAX_ATTACHMENT_BYTES = 25L * 1024 * 1024
        private const val HEADER_BYTES = 1024
        private val UUID_PATTERN = Regex("[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}")
    }
}
