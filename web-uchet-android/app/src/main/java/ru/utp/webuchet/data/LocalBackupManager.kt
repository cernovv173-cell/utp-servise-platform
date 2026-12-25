package ru.utp.webuchet.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.SequenceInputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class LocalBackupManager(private val context: Context) {
    private val receiptDirectory = File(context.filesDir, "receipts")
    private val attachmentDirectory = File(context.filesDir, "attachments")
    private val backupDirectory = File(context.filesDir, "backups")
    private val latestBackup = File(backupDirectory, "latest.zip")

    fun createEncryptedTemporaryFile(database: LocalDatabase, passphrase: String): File {
        val archive = File.createTempFile("webuchet-backup-", ".zip", context.cacheDir)
        val encrypted = File.createTempFile("webuchet-backup-", ".wubak", context.cacheDir)
        var completed = false
        try {
            FileOutputStream(archive).use { output ->
                writeArchive(output, database.snapshot())
            }
            FileInputStream(archive).use { input ->
                FileOutputStream(encrypted).use { output ->
                    BackupEncryption.encrypt(input, output, passphrase)
                }
            }
            verifyEncryptedFile(encrypted, passphrase)
            completed = true
            return encrypted
        } finally {
            archive.delete()
            if (!completed) encrypted.delete()
        }
    }

    /** Removes the legacy plaintext automatic backup only after the encrypted server copy is acknowledged. */
    fun deleteLegacyLocalBackup() {
        File(backupDirectory, "latest.tmp").delete()
        latestBackup.delete()
        if (backupDirectory.isDirectory && backupDirectory.list()?.isEmpty() == true) {
            backupDirectory.delete()
        }
    }

    fun exportEncryptedTo(uri: Uri, database: LocalDatabase, passphrase: String) {
        val encrypted = createEncryptedTemporaryFile(database, passphrase)
        try {
            val output = context.contentResolver.openOutputStream(uri, "w")
                ?: throw IllegalStateException("Не удалось открыть файл для резервной копии.")
            output.use { destination -> FileInputStream(encrypted).use { it.copyTo(destination) } }
            val savedCopy = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Не удалось повторно прочитать сохранённую копию для проверки.")
            savedCopy.use { verifyEncryptedStream(it, passphrase) }
            BackupHealthStore(context).recordVerified()
        } finally {
            encrypted.delete()
        }
    }

    private fun verifyEncryptedFile(encrypted: File, passphrase: String) {
        FileInputStream(encrypted).use { verifyEncryptedStream(it, passphrase) }
    }

    private fun verifyEncryptedStream(encrypted: InputStream, passphrase: String) {
        val archive = File.createTempFile("webuchet-verify-", ".zip", context.cacheDir)
        try {
            FileOutputStream(archive).use { output -> BackupEncryption.decrypt(encrypted, output, passphrase) }
            FileInputStream(archive).use(::readArchive)
        } finally {
            archive.delete()
        }
    }

    fun restoreFrom(uri: Uri, database: LocalDatabase, passphrase: String? = null) {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Не удалось прочитать выбранный архив.")
        restoreInput(input, database, passphrase)
    }

    fun restoreEncryptedFile(file: File, database: LocalDatabase, passphrase: String) {
        require(file.isFile && file.length() in 1..BackupEncryption.MAX_ENCRYPTED_BYTES) {
            "Загруженная резервная копия отсутствует или имеет недопустимый размер."
        }
        FileInputStream(file).use { restoreInput(it, database, passphrase) }
    }

    private fun restoreInput(input: InputStream, database: LocalDatabase, passphrase: String?) {
        val prefix = ByteArray(4)
        var prefixLength = 0
        while (prefixLength < prefix.size) {
            val count = input.read(prefix, prefixLength, prefix.size - prefixLength)
            if (count < 0) break
            if (count == 0) continue
            prefixLength += count
        }
        val combinedInput = SequenceInputStream(ByteArrayInputStream(prefix.copyOf(prefixLength)), input)
        if (isZipHeader(prefix, prefixLength)) {
            restoreArchive(combinedInput, database)
            return
        }
        if (!BackupEncryption.hasEncryptedHeader(prefix.copyOf(prefixLength))) {
            combinedInput.close()
            throw IllegalArgumentException("Выберите резервную копию приложения «Жизнь самурая» в формате ZIP или .wubak.")
        }
        val backupPassphrase = passphrase?.takeIf(String::isNotEmpty)
            ?: run {
                combinedInput.close()
                throw IllegalArgumentException("Введите парольную фразу от зашифрованной копии.")
            }
        val archive = File.createTempFile("webuchet-restore-", ".zip", context.cacheDir)
        try {
            FileOutputStream(archive).use { destination ->
                combinedInput.use { source ->
                    BackupEncryption.decrypt(source, destination, backupPassphrase)
                }
            }
            FileInputStream(archive).use { restoreArchive(it, database) }
        } finally {
            archive.delete()
        }
    }

    private fun restoreArchive(input: InputStream, database: LocalDatabase) {
        val (snapshot, receiptBytes, attachmentBytes) = input.use(::readArchive)
        val previousSnapshot = database.snapshot()
        val oldReceiptPaths = previousSnapshot.payments.mapNotNull { it.receiptPath.takeIf(String::isNotBlank) }
        val oldAttachmentPaths = previousSnapshot.attachments.map(ProjectAttachment::relativePath)
        receiptDirectory.mkdirs()
        attachmentDirectory.mkdirs()
        val createdFiles = mutableListOf<File>()
        var databaseReplaced = false
        try {
            val payments = snapshot.payments.map { payment ->
                val bytes = receiptBytes[payment.id]
                if (bytes == null) {
                    if (payment.receiptPath.isNotBlank()) {
                        throw IllegalArgumentException("В архиве отсутствует PDF-чек для одной из оплат.")
                    }
                    payment.copy(receiptPath = "", receiptName = "")
                } else {
                    if (!bytes.isPdf()) throw IllegalArgumentException("Один из файлов в архиве не является PDF.")
                    val fileName = "restored-${UUID.randomUUID()}.pdf"
                    val file = File(receiptDirectory, fileName)
                    file.writeBytes(bytes)
                    createdFiles += file
                    payment.copy(receiptPath = "receipts/$fileName")
                }
            }
            val restoredAttachments = snapshot.attachments.map { attachment ->
                val bytes = attachmentBytes[attachment.id]
                    ?: throw IllegalArgumentException("В архиве отсутствует файл «${attachment.displayName}».")
                val type = ProjectAttachmentType.detect(bytes.copyOf(minOf(bytes.size, 1024)))
                if (type == null || type.mimeType != attachment.mimeType) {
                    throw IllegalArgumentException("Файл «${attachment.displayName}» повреждён или имеет неподдерживаемый формат.")
                }
                val projectDirectory = File(attachmentDirectory, attachment.projectId)
                check(projectDirectory.mkdirs() || projectDirectory.isDirectory) { "Не удалось восстановить папку проекта." }
                val canonicalProjectDirectory = projectDirectory.canonicalFile
                require(canonicalProjectDirectory.parentFile == attachmentDirectory.canonicalFile) { "Недопустимый путь файла в архиве." }
                val file = File(canonicalProjectDirectory, "restored-${UUID.randomUUID()}.${type.extension}")
                file.writeBytes(bytes)
                createdFiles += file
                attachment.copy(
                    relativePath = "attachments/${attachment.projectId}/${file.name}",
                    sizeBytes = bytes.size.toLong(),
                )
            }
            database.replaceAll(snapshot.copy(attachments = restoredAttachments), payments)
            databaseReplaced = true
            oldReceiptPaths.forEach { path -> runCatching { deleteReceipt(path) } }
            oldAttachmentPaths.forEach { path -> runCatching { deleteAttachment(path) } }
        } catch (failure: Exception) {
            if (databaseReplaced) {
                runCatching { database.replaceAll(previousSnapshot, previousSnapshot.payments) }
            }
            createdFiles.forEach(File::delete)
            throw failure
        }
    }

    private fun writeArchive(output: java.io.OutputStream, snapshot: WorkspaceSnapshot) {
        ZipOutputStream(output.buffered()).use { zip ->
            val json = snapshot.toJson(
                receiptEntry = { payment ->
                    if (payment.receiptPath.isBlank()) return@toJson null
                    val file = resolveReceipt(payment.receiptPath)
                        ?: throw IllegalStateException("Не найден PDF-чек оплаты «${payment.receiptName}».")
                    val entryName = "receipts/${payment.id}.pdf"
                    zip.putNextEntry(ZipEntry(entryName))
                    FileInputStream(file).use { it.copyTo(zip) }
                    zip.closeEntry()
                    entryName
                },
                attachmentEntry = { attachment ->
                    val file = resolveAttachment(attachment.relativePath)
                        ?: throw IllegalStateException("Не найден файл проекта «${attachment.displayName}».")
                    val type = ProjectAttachmentType.entries.firstOrNull { it.mimeType == attachment.mimeType }
                        ?: throw IllegalStateException("Неизвестный тип файла проекта «${attachment.displayName}».")
                    val entryName = "attachments/${attachment.id}.${type.extension}"
                    zip.putNextEntry(ZipEntry(entryName))
                    FileInputStream(file).use { it.copyTo(zip) }
                    zip.closeEntry()
                    entryName
                },
            )
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(json.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.finish()
        }
    }

    private fun readArchive(input: InputStream): Triple<WorkspaceSnapshot, Map<String, ByteArray>, Map<String, ByteArray>> {
        var manifest: ByteArray? = null
        val receipts = mutableMapOf<String, ByteArray>()
        val attachments = mutableMapOf<String, ByteArray>()
        var totalUncompressed = 0L
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val bytes = zip.readBounded(MAX_ENTRY_BYTES)
                totalUncompressed += bytes.size
                if (totalUncompressed > MAX_ARCHIVE_BYTES) {
                    throw IllegalArgumentException("Резервная копия слишком велика.")
                }
                when {
                    entry.name == "backup.json" -> {
                        if (manifest != null) throw IllegalArgumentException("В архиве несколько описаний данных.")
                        manifest = bytes
                    }
                    RECEIPT_ENTRY.matches(entry.name) -> {
                        val paymentId = entry.name.removePrefix("receipts/").removeSuffix(".pdf")
                        if (receipts.put(paymentId, bytes) != null) {
                            throw IllegalArgumentException("В архиве повторяется файл чека.")
                        }
                    }
                    ATTACHMENT_ENTRY.matches(entry.name) -> {
                        val attachmentId = entry.name.substringAfter("attachments/").substringBefore('.')
                        if (attachments.put(attachmentId, bytes) != null) {
                            throw IllegalArgumentException("В архиве повторяется файл проекта.")
                        }
                    }
                    else -> throw IllegalArgumentException("Архив содержит неизвестный файл.")
                }
            }
        }
        val json = manifest ?: throw IllegalArgumentException("Не найдена резервная копия приложения «Жизнь самурая».")
        val snapshot = parseSnapshot(String(json, Charsets.UTF_8), receipts.keys, attachments)
        return Triple(snapshot, receipts, attachments)
    }

    private fun isZipHeader(bytes: ByteArray, length: Int): Boolean =
        length >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() &&
            bytes[2] == 3.toByte() && bytes[3] == 4.toByte()

    private fun resolveReceipt(relativePath: String): File? {
        if (!relativePath.startsWith("receipts/")) return null
        val file = File(context.filesDir, relativePath)
        val canonicalRoot = receiptDirectory.canonicalFile
        val canonicalFile = file.canonicalFile
        if (canonicalFile.parentFile != canonicalRoot || !canonicalFile.isFile) return null
        return canonicalFile
    }

    private fun deleteReceipt(relativePath: String) {
        resolveReceipt(relativePath)?.delete()
    }

    private fun resolveAttachment(relativePath: String): File? {
        if (!relativePath.startsWith("attachments/")) return null
        val file = File(context.filesDir, relativePath).canonicalFile
        val canonicalRoot = attachmentDirectory.canonicalFile
        return file.takeIf { it.path.startsWith(canonicalRoot.path + File.separator) && it.isFile }
    }

    private fun deleteAttachment(relativePath: String) {
        resolveAttachment(relativePath)?.delete()
    }

    private fun WorkspaceSnapshot.toJson(
        receiptEntry: (PaymentRecord) -> String?,
        attachmentEntry: (ProjectAttachment) -> String?,
    ): String {
        val clientsJson = JSONArray().apply {
            clients.forEach { client ->
                put(JSONObject().apply {
                    put("id", client.id); put("name", client.name); put("phone", client.phone)
                    put("phoneKey", client.phoneKey); put("website", client.website); put("createdAt", client.createdAt)
                    put("address", client.address); put("regRuLogin", client.regRuLogin); put("regRuPassword", client.regRuPassword)
                    put("pipelineStage", client.pipelineStage.name)
                })
            }
        }
        val clientContactsJson = JSONArray().apply {
            clientContacts.forEach { contact ->
                put(JSONObject().apply {
                    put("id", contact.id); put("clientId", contact.clientId); put("name", contact.name)
                    put("phone", contact.phone); put("createdAt", contact.createdAt)
                })
            }
        }
        val projectsJson = JSONArray().apply {
            projects.forEach { project ->
                put(JSONObject().apply {
                    put("id", project.id); put("clientId", project.clientId); put("title", project.title)
                    put("totalKopecks", project.totalKopecks); put("status", project.status.name); put("createdAt", project.createdAt)
                    put("deadlineAt", project.deadlineAt ?: JSONObject.NULL); put("nextAction", project.nextAction)
                    put("nextActionAt", project.nextActionAt ?: JSONObject.NULL); put("notes", project.notes)
                    put("plannedMinutes", project.plannedMinutes); put("estimateStage", project.estimateStage.name)
                    put("websiteMonitoringEnabled", project.websiteMonitoringEnabled)
                })
            }
        }
        val paymentsJson = JSONArray().apply {
            payments.forEach { payment ->
                val entry = receiptEntry(payment)
                put(JSONObject().apply {
                    put("id", payment.id); put("projectId", payment.projectId); put("amountKopecks", payment.amountKopecks)
                    put("kind", payment.kind.name); put("paidAt", payment.paidAt); put("note", payment.note)
                    put("receiptName", payment.receiptName); put("receiptEntry", entry ?: JSONObject.NULL)
                })
            }
        }
        val expensesJson = JSONArray().apply {
            expenses.forEach { expense ->
                put(JSONObject().apply {
                    put("id", expense.id); put("projectId", expense.projectId); put("title", expense.title)
                    put("amountKopecks", expense.amountKopecks); put("spentAt", expense.spentAt)
                })
            }
        }
        val tasksJson = JSONArray().apply {
            tasks.forEach { task ->
                put(JSONObject().apply {
                    put("id", task.id); put("projectId", task.projectId); put("title", task.title)
                    put("completed", task.completed); put("createdAt", task.createdAt)
                })
            }
        }
        val linksJson = JSONArray().apply {
            links.forEach { link ->
                put(JSONObject().apply {
                    put("id", link.id); put("projectId", link.projectId); put("title", link.title)
                    put("url", link.url); put("createdAt", link.createdAt)
                })
            }
        }
        val attachmentsJson = JSONArray().apply {
            attachments.forEach { attachment ->
                val entry = attachmentEntry(attachment)
                put(JSONObject().apply {
                    put("id", attachment.id); put("projectId", attachment.projectId)
                    put("displayName", attachment.displayName); put("mimeType", attachment.mimeType)
                    put("sizeBytes", attachment.sizeBytes); put("createdAt", attachment.createdAt)
                    put("entry", entry ?: JSONObject.NULL)
                })
            }
        }
        val interactionsJson = JSONArray().apply {
            interactions.forEach { interaction -> put(JSONObject().apply {
                put("id", interaction.id); put("clientId", interaction.clientId); put("summary", interaction.summary)
                put("happenedAt", interaction.happenedAt); put("nextAction", interaction.nextAction)
                put("reminderAt", interaction.reminderAt ?: JSONObject.NULL)
            }) }
        }
        val renewalsJson = JSONArray().apply {
            renewals.forEach { renewal -> put(JSONObject().apply {
                put("id", renewal.id); put("clientId", renewal.clientId); put("serviceName", renewal.serviceName)
                put("dueAt", renewal.dueAt); put("priceKopecks", renewal.priceKopecks)
                put("intervalMonths", renewal.intervalMonths); put("notes", renewal.notes)
            }) }
        }
        val timeEntriesJson = JSONArray().apply {
            timeEntries.forEach { entry -> put(JSONObject().apply {
                put("id", entry.id); put("projectId", entry.projectId); put("startedAt", entry.startedAt)
                put("endedAt", entry.endedAt ?: JSONObject.NULL); put("note", entry.note)
            }) }
        }
        val estimateItemsJson = JSONArray().apply {
            estimateItems.forEach { item -> put(JSONObject().apply {
                put("id", item.id); put("projectId", item.projectId); put("title", item.title)
                put("amountKopecks", item.amountKopecks)
            }) }
        }
        val personalRemindersJson = JSONArray().apply {
            personalReminders.forEach { reminder -> put(JSONObject().apply {
                put("id", reminder.id); put("title", reminder.title); put("dueAt", reminder.dueAt)
                put("repeatAnchorAt", reminder.repeatAnchorAt)
                put("repeatRule", reminder.repeatRule.name)
            }) }
        }
        return JSONObject().apply {
            put("format", FORMAT_NAME)
            put("version", FORMAT_VERSION)
            put("createdAt", System.currentTimeMillis())
            put("clients", clientsJson)
            put("clientContacts", clientContactsJson)
            put("projects", projectsJson)
            put("payments", paymentsJson)
            put("expenses", expensesJson)
            put("tasks", tasksJson)
            put("links", linksJson)
            put("attachments", attachmentsJson)
            put("interactions", interactionsJson)
            put("renewals", renewalsJson)
            put("timeEntries", timeEntriesJson)
            put("estimateItems", estimateItemsJson)
            put("personalReminders", personalRemindersJson)
        }.toString()
    }

    private fun parseSnapshot(
        jsonText: String,
        receiptPaymentIds: Set<String>,
        attachmentFiles: Map<String, ByteArray>,
    ): WorkspaceSnapshot {
        val root = JSONObject(jsonText)
        val version = root.optInt("version")
        require(root.optString("format") == FORMAT_NAME && version in 1..FORMAT_VERSION) {
            "Этот архив создан другой версией приложения «Жизнь самурая» или повреждён."
        }
        val clients = root.getJSONArray("clients").toObjectList { item ->
            ClientRecord(
                id = item.getString("id"), name = item.getString("name"), phone = item.getString("phone"),
                phoneKey = item.getString("phoneKey"), website = item.getString("website"), createdAt = item.getLong("createdAt"),
                address = item.optString("address"), regRuLogin = item.optString("regRuLogin"),
                regRuPassword = item.optString("regRuPassword"),
                pipelineStage = runCatching { ClientPipelineStage.valueOf(item.optString("pipelineStage", ClientPipelineStage.NEW.name)) }
                    .getOrElse { throw IllegalArgumentException("В архиве найден некорректный этап клиента.") },
            )
        }
        val clientContacts = (root.optJSONArray("clientContacts") ?: JSONArray()).toObjectList { item ->
            ClientContact(
                id = item.getString("id"), clientId = item.getString("clientId"),
                name = item.getString("name"), phone = item.getString("phone"), createdAt = item.getLong("createdAt"),
            )
        }
        val projects = root.getJSONArray("projects").toObjectList { item ->
            ProjectRecord(
                id = item.getString("id"), clientId = item.getString("clientId"), title = item.getString("title"),
                totalKopecks = item.getLong("totalKopecks"), status = parseWorkStatus(item.getString("status")),
                createdAt = item.getLong("createdAt"), deadlineAt = item.nullableLong("deadlineAt"),
                nextAction = item.optString("nextAction"), nextActionAt = item.nullableLong("nextActionAt"),
                notes = item.optString("notes"), plannedMinutes = item.optInt("plannedMinutes", 0),
                estimateStage = runCatching { EstimateStage.valueOf(item.optString("estimateStage", EstimateStage.DRAFT.name)) }
                    .getOrElse { throw IllegalArgumentException("В архиве найден некорректный этап сметы.") },
                websiteMonitoringEnabled = item.optBoolean("websiteMonitoringEnabled", false),
            )
        }
        val payments = root.getJSONArray("payments").toObjectList { item ->
            val rawReceiptEntry = item.opt("receiptEntry")
            val receiptEntry = if (rawReceiptEntry == null || rawReceiptEntry == JSONObject.NULL) null else rawReceiptEntry.toString()
            if (receiptEntry != null && !RECEIPT_ENTRY.matches(receiptEntry)) {
                throw IllegalArgumentException("В архиве указан недопустимый путь к файлу.")
            }
            val receiptId = receiptEntry?.removePrefix("receipts/")?.removeSuffix(".pdf")
            if (receiptId != null && (receiptId != item.getString("id") || receiptId !in receiptPaymentIds)) {
                throw IllegalArgumentException("В архиве отсутствует PDF-чек для одной из оплат.")
            }
            PaymentRecord(
                id = item.getString("id"), projectId = item.getString("projectId"), amountKopecks = item.getLong("amountKopecks"),
                kind = PaymentKind.valueOf(item.getString("kind")), paidAt = item.getLong("paidAt"), note = item.getString("note"),
                receiptPath = if (receiptId != null) "receipts/$receiptId.pdf" else "", receiptName = item.optString("receiptName"),
            )
        }
        val expenses = (root.optJSONArray("expenses") ?: JSONArray()).toObjectList { item ->
            ProjectExpense(
                id = item.getString("id"), projectId = item.getString("projectId"), title = item.getString("title"),
                amountKopecks = item.getLong("amountKopecks"), spentAt = item.getLong("spentAt"),
            )
        }
        val tasks = (root.optJSONArray("tasks") ?: JSONArray()).toObjectList { item ->
            ProjectTask(
                id = item.getString("id"), projectId = item.getString("projectId"), title = item.getString("title"),
                completed = item.getBoolean("completed"), createdAt = item.getLong("createdAt"),
            )
        }
        val links = (root.optJSONArray("links") ?: JSONArray()).toObjectList { item ->
            ProjectLink(
                id = item.getString("id"), projectId = item.getString("projectId"), title = item.getString("title"),
                url = item.getString("url"), createdAt = item.getLong("createdAt"),
            )
        }
        val attachments = (root.optJSONArray("attachments") ?: JSONArray()).toObjectList { item ->
            val id = item.getString("id")
            val entry = item.optString("entry")
            if (!ATTACHMENT_ENTRY.matches(entry) || entry.substringAfter("attachments/").substringBefore('.') != id) {
                throw IllegalArgumentException("В архиве указан недопустимый путь к файлу проекта.")
            }
            val bytes = attachmentFiles[id]
                ?: throw IllegalArgumentException("В архиве отсутствует файл проекта.")
            val type = ProjectAttachmentType.detect(bytes.copyOf(minOf(bytes.size, 1024)))
                ?: throw IllegalArgumentException("Один из файлов проекта повреждён или не поддерживается.")
            if (entry != "attachments/$id.${type.extension}" || item.getString("mimeType") != type.mimeType ||
                item.getLong("sizeBytes") != bytes.size.toLong()) {
                throw IllegalArgumentException("Сведения о файле проекта в архиве не совпадают с самим файлом.")
            }
            val projectId = item.getString("projectId")
            ProjectAttachment(
                id = id, projectId = projectId, displayName = item.getString("displayName"),
                relativePath = "attachments/$projectId/$id.${type.extension}", mimeType = type.mimeType,
                sizeBytes = bytes.size.toLong(), createdAt = item.getLong("createdAt"),
            )
        }
        val interactions = (root.optJSONArray("interactions") ?: JSONArray()).toObjectList { item ->
            ClientInteraction(
                id = item.getString("id"), clientId = item.getString("clientId"), summary = item.getString("summary"),
                happenedAt = item.getLong("happenedAt"), nextAction = item.optString("nextAction"),
                reminderAt = item.nullableLong("reminderAt"),
            )
        }
        val renewals = (root.optJSONArray("renewals") ?: JSONArray()).toObjectList { item ->
            ServiceRenewal(
                id = item.getString("id"), clientId = item.getString("clientId"), serviceName = item.getString("serviceName"),
                dueAt = item.getLong("dueAt"), priceKopecks = item.getLong("priceKopecks"),
                intervalMonths = item.optInt("intervalMonths"), notes = item.optString("notes"),
            )
        }
        val timeEntries = (root.optJSONArray("timeEntries") ?: JSONArray()).toObjectList { item ->
            ProjectTimeEntry(
                id = item.getString("id"), projectId = item.getString("projectId"), startedAt = item.getLong("startedAt"),
                endedAt = item.nullableLong("endedAt"), note = item.optString("note"),
            )
        }
        val estimateItems = (root.optJSONArray("estimateItems") ?: JSONArray()).toObjectList { item ->
            EstimateItem(
                id = item.getString("id"), projectId = item.getString("projectId"), title = item.getString("title"),
                amountKopecks = item.getLong("amountKopecks"),
            )
        }
        val personalReminders = (root.optJSONArray("personalReminders") ?: JSONArray()).toObjectList { item ->
            PersonalReminder(
                id = item.getString("id"), title = item.getString("title"), dueAt = item.getLong("dueAt"),
                repeatRule = runCatching { ReminderRepeatRule.valueOf(item.getString("repeatRule")) }
                    .getOrElse { throw IllegalArgumentException("В архиве найден некорректный режим повтора напоминания.") },
                repeatAnchorAt = item.optLong("repeatAnchorAt", item.getLong("dueAt")),
            )
        }
        require(attachments.map(ProjectAttachment::id).toSet() == attachmentFiles.keys) {
            "В архиве есть файл проекта без записи в описании."
        }
        require(clients.map { it.id }.toSet().size == clients.size) { "В архиве повторяются клиенты." }
        require(clientContacts.map { it.id }.toSet().size == clientContacts.size) { "В архиве повторяются дополнительные контакты." }
        require(projects.map { it.id }.toSet().size == projects.size) { "В архиве повторяются проекты." }
        require(payments.map { it.id }.toSet().size == payments.size) { "В архиве повторяются оплаты." }
        require(expenses.map { it.id }.toSet().size == expenses.size) { "В архиве повторяются расходы." }
        require(tasks.map { it.id }.toSet().size == tasks.size) { "В архиве повторяются задачи." }
        require(links.map { it.id }.toSet().size == links.size) { "В архиве повторяются ссылки." }
        require(attachments.map { it.id }.toSet().size == attachments.size) { "В архиве повторяются файлы проекта." }
        require(interactions.map { it.id }.toSet().size == interactions.size) { "В архиве повторяются записи общения." }
        require(renewals.map { it.id }.toSet().size == renewals.size) { "В архиве повторяются продления услуг." }
        require(timeEntries.map { it.id }.toSet().size == timeEntries.size) { "В архиве повторяются записи времени." }
        require(estimateItems.map { it.id }.toSet().size == estimateItems.size) { "В архиве повторяются позиции сметы." }
        require(personalReminders.map { it.id }.toSet().size == personalReminders.size) { "В архиве повторяются напоминания." }
        val clientIds = clients.map(ClientRecord::id).toSet()
        val projectIds = projects.map(ProjectRecord::id).toSet()
        val phoneKeys = clients.map(ClientRecord::phoneKey)
        require(phoneKeys.toSet().size == phoneKeys.size) { "В архиве повторяются номера клиентов." }
        require(clients.all { it.name.isNotBlank() && it.phoneKey.isNotBlank() }) { "В архиве найдены некорректные данные клиента." }
        require(clientContacts.all {
            it.clientId in clientIds && clientContactValidationError(it.name, it.phone) == null
        }) { "В архиве найдены некорректные дополнительные контакты." }
        require(projects.all {
            it.clientId in clientIds && it.title.isNotBlank() && it.totalKopecks > 0 &&
                it.plannedMinutes in 0..(24 * 60 * 365)
        }) {
            "В архиве найдены некорректные данные проекта."
        }
        require(payments.all { it.projectId in projectIds && it.amountKopecks > 0 }) {
            "В архиве найдены некорректные данные оплаты."
        }
        require(expenses.all { it.projectId in projectIds && it.title.isNotBlank() && it.amountKopecks > 0 }) {
            "В архиве найдены некорректные данные расходов."
        }
        require(tasks.all { it.projectId in projectIds && it.title.isNotBlank() }) {
            "В архиве найдены некорректные данные задач."
        }
        require(links.all { it.projectId in projectIds && it.title.isNotBlank() && normalizeWebsite(it.url) == it.url }) {
            "В архиве найдены некорректные ссылки."
        }
        require(attachments.all { it.projectId in projectIds && it.displayName.isNotBlank() && it.sizeBytes > 0L }) {
            "В архиве найдены некорректные файлы проекта."
        }
        require(interactions.all { it.clientId in clientIds && it.summary.isNotBlank() && (it.reminderAt == null || it.nextAction.isNotBlank()) }) {
            "В архиве найдены некорректные записи общения."
        }
        require(renewals.all { it.clientId in clientIds && it.serviceName.isNotBlank() && it.priceKopecks > 0L && it.intervalMonths >= 0 }) {
            "В архиве найдены некорректные продления услуг."
        }
        require(timeEntries.all { it.projectId in projectIds && (it.endedAt == null || it.endedAt >= it.startedAt) }) {
            "В архиве найдены некорректные записи времени."
        }
        require(timeEntries.count { it.endedAt == null } <= 1) { "В архиве найдено несколько одновременно запущенных таймеров." }
        require(estimateItems.all { it.projectId in projectIds && it.title.isNotBlank() && it.amountKopecks > 0L }) {
            "В архиве найдены некорректные позиции сметы."
        }
        require(personalReminders.all { it.title.isNotBlank() && it.title.length <= 180 }) {
            "В архиве найдены некорректные личные напоминания."
        }
        return WorkspaceSnapshot(
            clients = clients,
            projects = projects,
            payments = payments,
            expenses = expenses,
            tasks = tasks,
            links = links,
            attachments = attachments,
            interactions = interactions,
            renewals = renewals,
            timeEntries = timeEntries,
            estimateItems = estimateItems,
            clientContacts = clientContacts,
            personalReminders = personalReminders,
        )
    }

    private fun JSONObject.nullableLong(key: String): Long? {
        val value = opt(key)
        if (value == null || value == JSONObject.NULL) return null
        return (value as? Number)?.toLong() ?: value.toString().toLongOrNull()
            ?: throw IllegalArgumentException("В архиве найдена некорректная дата.")
    }

    private fun <T> JSONArray.toObjectList(transform: (JSONObject) -> T): List<T> {
        require(length() <= MAX_RECORDS) { "В архиве слишком много записей." }
        return (0 until length()).map { index -> transform(getJSONObject(index)) }
    }

    private fun InputStream.readBounded(maxBytes: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var count = 0
        while (true) {
            val read = read(buffer)
            if (read < 0) break
            count += read
            if (count > maxBytes) throw IllegalArgumentException("Файл внутри резервной копии слишком велик.")
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun ByteArray.isPdf(): Boolean = size >= 5 &&
        this[0] == '%'.code.toByte() && this[1] == 'P'.code.toByte() &&
        this[2] == 'D'.code.toByte() && this[3] == 'F'.code.toByte() && this[4] == '-'.code.toByte()

    companion object {
        private const val FORMAT_NAME = "webuchet-backup"
        private const val FORMAT_VERSION = 9
        private const val MAX_ENTRY_BYTES = 25 * 1024 * 1024
        private const val MAX_ARCHIVE_BYTES = 100L * 1024 * 1024
        private const val MAX_RECORDS = 100_000
        private val RECEIPT_ENTRY = Regex("receipts/[a-fA-F0-9-]{36}\\.pdf")
        private val ATTACHMENT_ENTRY = Regex("attachments/[a-fA-F0-9-]{36}\\.(pdf|jpg|png|gif|webp|bmp|heic|avif)")
    }
}
