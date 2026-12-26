package ru.utp.webuchet.data

import android.content.ContentValues
import android.content.Context
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteOpenHelper
import java.io.File
import java.util.Calendar
import java.util.UUID

class LocalDatabase internal constructor(context: Context, config: EncryptedDatabaseConfig) :
    SQLiteOpenHelper(
        context.applicationContext,
        config.databaseName,
        config.passphrase,
        null,
        DATABASE_VERSION,
        0,
        null,
        null,
        false,
    ) {
    constructor(context: Context) : this(context.applicationContext, DatabaseEncryption.prepare(context.applicationContext))

    init {
        config.legacyBackupToDelete?.let { backup ->
            writableDatabase
            backup.delete()
            listOf("-wal", "-shm", "-journal").forEach { File(backup.path + it).delete() }
        }
    }

    private val credentialCipher = ClientCredentialCipher()

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE clients (
                id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                phone TEXT NOT NULL,
                phone_key TEXT NOT NULL UNIQUE,
                website TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                address TEXT NOT NULL DEFAULT '',
                reg_ru_login_enc TEXT NOT NULL DEFAULT '',
                reg_ru_password_enc TEXT NOT NULL DEFAULT '',
                pipeline_stage TEXT NOT NULL DEFAULT 'NEW'
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE projects (
                id TEXT PRIMARY KEY NOT NULL,
                client_id TEXT NOT NULL REFERENCES clients(id) ON DELETE CASCADE,
                title TEXT NOT NULL,
                total_kopecks INTEGER NOT NULL CHECK(total_kopecks > 0),
                status TEXT NOT NULL CHECK(status IN ('IN_PROGRESS', 'COMPLETED')),
                workflow_status TEXT NOT NULL DEFAULT 'ACCEPTED',
                created_at INTEGER NOT NULL,
                deadline_at INTEGER,
                next_action TEXT NOT NULL DEFAULT '',
                next_action_at INTEGER,
                notes TEXT NOT NULL DEFAULT '',
                planned_minutes INTEGER NOT NULL DEFAULT 0 CHECK(planned_minutes >= 0),
                estimate_stage TEXT NOT NULL DEFAULT 'DRAFT',
                website_monitor_enabled INTEGER NOT NULL DEFAULT 0 CHECK(website_monitor_enabled IN (0, 1))
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE payments (
                id TEXT PRIMARY KEY NOT NULL,
                project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
                amount_kopecks INTEGER NOT NULL CHECK(amount_kopecks > 0),
                kind TEXT NOT NULL CHECK(kind IN ('ADVANCE', 'PARTIAL', 'FINAL')),
                paid_at INTEGER NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                receipt_path TEXT NOT NULL DEFAULT '',
                receipt_name TEXT NOT NULL DEFAULT ''
            )""".trimIndent()
        )
        createProjectExtrasTables(db)
        createProjectAttachmentsTable(db)
        createWorkflowToolsTables(db)
        createSamuraiSyncStateTable(db)
        createClientContactsTable(db)
        createPersonalRemindersTable(db)
        db.execSQL("CREATE INDEX idx_projects_created ON projects(created_at DESC)")
        db.execSQL("CREATE INDEX idx_payments_project ON payments(project_id, paid_at DESC)")
        db.execSQL("CREATE INDEX idx_project_expenses_project ON project_expenses(project_id, spent_at DESC)")
        db.execSQL("CREATE INDEX idx_project_tasks_project ON project_tasks(project_id, completed, created_at DESC)")
        db.execSQL("CREATE INDEX idx_project_links_project ON project_links(project_id, created_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE projects ADD COLUMN deadline_at INTEGER")
            db.execSQL("ALTER TABLE projects ADD COLUMN next_action TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE projects ADD COLUMN next_action_at INTEGER")
            db.execSQL("ALTER TABLE projects ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
            createProjectExtrasTables(db)
            db.execSQL("CREATE INDEX idx_project_expenses_project ON project_expenses(project_id, spent_at DESC)")
            db.execSQL("CREATE INDEX idx_project_tasks_project ON project_tasks(project_id, completed, created_at DESC)")
            db.execSQL("CREATE INDEX idx_project_links_project ON project_links(project_id, created_at DESC)")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE clients ADD COLUMN address TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE projects ADD COLUMN workflow_status TEXT NOT NULL DEFAULT 'ACCEPTED'")
            db.execSQL("ALTER TABLE clients ADD COLUMN reg_ru_login_enc TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE clients ADD COLUMN reg_ru_password_enc TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 5) createProjectAttachmentsTable(db)
        if (oldVersion < 6) createWorkflowToolsTables(db)
        if (oldVersion < 7) {
            db.execSQL("ALTER TABLE projects ADD COLUMN planned_minutes INTEGER NOT NULL DEFAULT 0 CHECK(planned_minutes >= 0)")
            db.execSQL("ALTER TABLE projects ADD COLUMN estimate_stage TEXT NOT NULL DEFAULT 'DRAFT'")
            db.execSQL("ALTER TABLE projects ADD COLUMN website_monitor_enabled INTEGER NOT NULL DEFAULT 0 CHECK(website_monitor_enabled IN (0, 1))")
        }
        if (oldVersion < 8) createSamuraiSyncStateTable(db)
        if (oldVersion < 9) db.execSQL("ALTER TABLE clients ADD COLUMN pipeline_stage TEXT NOT NULL DEFAULT 'NEW'")
        if (oldVersion < 10) createClientContactsTable(db)
        if (oldVersion < 11) createPersonalRemindersTable(db)
        if (oldVersion in 11 until 12) {
            db.execSQL("ALTER TABLE personal_reminders ADD COLUMN repeat_anchor_at INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE personal_reminders SET repeat_anchor_at = due_at WHERE repeat_anchor_at = 0")
        }
    }

    private fun createPersonalRemindersTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE personal_reminders (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL CHECK(length(title) BETWEEN 1 AND 180),
                due_at INTEGER NOT NULL,
                repeat_anchor_at INTEGER NOT NULL,
                repeat_rule TEXT NOT NULL CHECK(repeat_rule IN ('NONE', 'DAILY', 'WEEKLY', 'MONTHLY')),
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX idx_personal_reminders_due ON personal_reminders(due_at)")
    }

    private fun createClientContactsTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE client_contacts (
                id TEXT PRIMARY KEY NOT NULL,
                client_id TEXT NOT NULL REFERENCES clients(id) ON DELETE CASCADE,
                name TEXT NOT NULL,
                phone TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX idx_client_contacts_client ON client_contacts(client_id, created_at DESC)")
    }

    private fun createSamuraiSyncStateTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE samurai_sync_state (
                entity_type TEXT NOT NULL CHECK(entity_type IN ('client', 'project')),
                entity_id TEXT NOT NULL,
                revision INTEGER NOT NULL CHECK(revision >= 0),
                PRIMARY KEY(entity_type, entity_id)
            )""".trimIndent()
        )
    }

    private fun createWorkflowToolsTables(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE client_interactions (
                id TEXT PRIMARY KEY NOT NULL,
                client_id TEXT NOT NULL REFERENCES clients(id) ON DELETE CASCADE,
                summary TEXT NOT NULL,
                happened_at INTEGER NOT NULL,
                next_action TEXT NOT NULL DEFAULT '',
                reminder_at INTEGER
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX idx_client_interactions_client ON client_interactions(client_id, happened_at DESC)")
        db.execSQL(
            """CREATE TABLE service_renewals (
                id TEXT PRIMARY KEY NOT NULL,
                client_id TEXT NOT NULL REFERENCES clients(id) ON DELETE CASCADE,
                service_name TEXT NOT NULL,
                due_at INTEGER NOT NULL,
                price_kopecks INTEGER NOT NULL CHECK(price_kopecks > 0),
                interval_months INTEGER NOT NULL DEFAULT 0 CHECK(interval_months >= 0),
                notes TEXT NOT NULL DEFAULT ''
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX idx_service_renewals_client ON service_renewals(client_id, due_at)")
        db.execSQL(
            """CREATE TABLE project_time_entries (
                id TEXT PRIMARY KEY NOT NULL,
                project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
                started_at INTEGER NOT NULL,
                ended_at INTEGER,
                note TEXT NOT NULL DEFAULT ''
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX idx_project_time_entries_project ON project_time_entries(project_id, started_at DESC)")
        db.execSQL(
            """CREATE TABLE project_estimate_items (
                id TEXT PRIMARY KEY NOT NULL,
                project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
                title TEXT NOT NULL,
                amount_kopecks INTEGER NOT NULL CHECK(amount_kopecks > 0)
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX idx_project_estimate_items_project ON project_estimate_items(project_id)")
    }

    private fun createProjectAttachmentsTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE project_attachments (
                id TEXT PRIMARY KEY NOT NULL,
                project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
                display_name TEXT NOT NULL,
                relative_path TEXT NOT NULL,
                mime_type TEXT NOT NULL,
                size_bytes INTEGER NOT NULL CHECK(size_bytes > 0),
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX idx_project_attachments_project ON project_attachments(project_id, created_at DESC)")
    }

    private fun createProjectExtrasTables(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE project_expenses (
                id TEXT PRIMARY KEY NOT NULL,
                project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
                title TEXT NOT NULL,
                amount_kopecks INTEGER NOT NULL CHECK(amount_kopecks > 0),
                spent_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE project_tasks (
                id TEXT PRIMARY KEY NOT NULL,
                project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
                title TEXT NOT NULL,
                completed INTEGER NOT NULL DEFAULT 0 CHECK(completed IN (0, 1)),
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE project_links (
                id TEXT PRIMARY KEY NOT NULL,
                project_id TEXT NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
                title TEXT NOT NULL,
                url TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
    }

    fun listProjects(): List<WorkProject> {
        val result = mutableListOf<WorkProject>()
        readableDatabase.rawQuery(
            """SELECT p.id, c.id, c.name, c.phone, c.website, c.address, p.title, p.total_kopecks,
                COALESCE((SELECT SUM(pay.amount_kopecks) FROM payments pay WHERE pay.project_id = p.id), 0),
                COALESCE((SELECT SUM(exp.amount_kopecks) FROM project_expenses exp WHERE exp.project_id = p.id), 0),
                p.status, p.workflow_status, p.created_at, p.deadline_at, p.next_action, p.next_action_at, p.notes,
                p.planned_minutes, p.estimate_stage, p.website_monitor_enabled, c.pipeline_stage
            FROM projects p
            JOIN clients c ON c.id = p.client_id
            ORDER BY p.created_at DESC""".trimIndent(),
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += WorkProject(
                    id = cursor.getString(0),
                    clientId = cursor.getString(1),
                    clientName = cursor.getString(2),
                    phone = cursor.getString(3),
                    website = cursor.getString(4),
                    clientAddress = cursor.getString(5),
                    title = cursor.getString(6),
                    totalKopecks = cursor.getLong(7),
                    paidKopecks = cursor.getLong(8),
                    expensesKopecks = cursor.getLong(9),
                    status = if (cursor.getString(10) == "COMPLETED") WorkStatus.COMPLETED else parseWorkStatus(cursor.getString(11)),
                    createdAt = cursor.getLong(12),
                    deadlineAt = if (cursor.isNull(13)) null else cursor.getLong(13),
                    nextAction = cursor.getString(14),
                    nextActionAt = if (cursor.isNull(15)) null else cursor.getLong(15),
                    notes = cursor.getString(16),
                    plannedMinutes = cursor.getInt(17),
                    estimateStage = EstimateStage.valueOf(cursor.getString(18)),
                    websiteMonitoringEnabled = cursor.getInt(19) != 0,
                    clientPipelineStage = parseClientPipelineStage(cursor.getString(20)),
                )
            }
        }
        return result
    }

    fun getProject(projectId: String): WorkProject? = listProjects().firstOrNull { it.id == projectId }

    fun listClients(): List<ClientRecord> = readableDatabase.query(
        "clients",
        arrayOf("id", "name", "phone", "phone_key", "website", "created_at", "address", "pipeline_stage"),
        null, null, null, null, "name COLLATE NOCASE, created_at",
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(
                ClientRecord(
                    id = cursor.getString(0),
                    name = cursor.getString(1),
                    phone = cursor.getString(2),
                    phoneKey = cursor.getString(3),
                    website = cursor.getString(4),
                    createdAt = cursor.getLong(5),
                    address = cursor.getString(6),
                    pipelineStage = parseClientPipelineStage(cursor.getString(7)),
                ),
            )
        }
    }

    fun listClientContacts(clientId: String? = null): List<ClientContact> = readableDatabase.query(
        "client_contacts",
        arrayOf("id", "client_id", "name", "phone", "created_at"),
        clientId?.let { "client_id = ?" },
        clientId?.let { arrayOf(it) },
        null,
        null,
        "created_at, rowid",
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(
                ClientContact(
                    id = cursor.getString(0),
                    clientId = cursor.getString(1),
                    name = cursor.getString(2),
                    phone = cursor.getString(3),
                    createdAt = cursor.getLong(4),
                ),
            )
        }
    }

    fun addClientContact(clientId: String, name: String, phone: String): String {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        val validationError = clientContactValidationError(cleanName, cleanPhone)
        require(validationError == null) { validationError ?: "Проверьте данные контакта." }
        require(clientId.isNotBlank()) { "Не удалось определить карточку клиента." }
        val id = UUID.randomUUID().toString()
        writableDatabase.insertOrThrow(
            "client_contacts",
            null,
            ContentValues().apply {
                put("id", id)
                put("client_id", clientId)
                put("name", cleanName)
                put("phone", cleanPhone)
                put("created_at", System.currentTimeMillis())
            },
        )
        return id
    }

    fun listPayments(projectId: String): List<ProjectPayment> {
        val result = mutableListOf<ProjectPayment>()
        readableDatabase.query(
            "payments",
            arrayOf("id", "project_id", "amount_kopecks", "kind", "paid_at", "note", "receipt_path", "receipt_name"),
            "project_id = ?",
            arrayOf(projectId),
            null,
            null,
            "paid_at DESC, rowid DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += ProjectPayment(
                    id = cursor.getString(0),
                    projectId = cursor.getString(1),
                    amountKopecks = cursor.getLong(2),
                    kind = PaymentKind.valueOf(cursor.getString(3)),
                    paidAt = cursor.getLong(4),
                    note = cursor.getString(5),
                    receiptPath = cursor.getString(6),
                    receiptName = cursor.getString(7),
                )
            }
        }
        return result
    }

    fun createClient(name: String, phone: String, website: String, address: String): String {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        val phoneKey = normalizePhoneKey(cleanPhone)
        val cleanWebsite = normalizeWebsite(website)
            ?: throw IllegalArgumentException("Укажите корректный адрес сайта или оставьте поле пустым.")
        require(cleanName.isNotBlank() && cleanName.length <= 120) { "Укажите имя клиента длиной до 120 символов." }
        require(phoneKey.length >= 5) { "Укажите корректный номер телефона." }
        require(address.trim().length <= 300) { "Адрес должен быть не длиннее 300 символов." }
        val id = UUID.randomUUID().toString()
        writableDatabase.insertOrThrow(
            "clients",
            null,
            ContentValues().apply {
                put("id", id)
                put("name", cleanName)
                put("phone", cleanPhone)
                put("phone_key", phoneKey)
                put("website", cleanWebsite)
                put("created_at", System.currentTimeMillis())
                put("address", address.trim())
                put("pipeline_stage", ClientPipelineStage.NEW.name)
            },
        )
        return id
    }

    fun createProject(
        clientName: String,
        phone: String,
        website: String,
        address: String,
        regRuLogin: String,
        regRuPassword: String,
        title: String,
        totalKopecks: Long,
        initialTasks: List<String> = emptyList(),
    ): String {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        val clientId: String
        val projectId = UUID.randomUUID().toString()
        db.beginTransaction()
        try {
            val phoneKey = normalizePhoneKey(phone)
            val existing = db.query("clients", arrayOf("id"), "phone_key = ?", arrayOf(phoneKey), null, null, null)
            clientId = existing.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getString(0)
                    val update = ContentValues().apply {
                        put("name", clientName.trim())
                        put("phone", phone.trim())
                        if (website.isNotBlank()) put("website", website.trim())
                        if (address.isNotBlank()) put("address", address.trim())
                        if (regRuLogin.isNotBlank()) put("reg_ru_login_enc", credentialCipher.encrypt(regRuLogin.trim()))
                        if (regRuPassword.isNotBlank()) put("reg_ru_password_enc", credentialCipher.encrypt(regRuPassword))
                    }
                    db.update("clients", update, "id = ?", arrayOf(id))
                    id
                } else {
                    val newId = UUID.randomUUID().toString()
                    val values = ContentValues().apply {
                        put("id", newId)
                        put("name", clientName.trim())
                        put("phone", phone.trim())
                        put("phone_key", phoneKey)
                        put("website", website.trim())
                        put("created_at", now)
                        put("address", address.trim())
                        put("reg_ru_login_enc", credentialCipher.encrypt(regRuLogin.trim()))
                        put("reg_ru_password_enc", credentialCipher.encrypt(regRuPassword))
                    }
                    db.insertOrThrow("clients", null, values)
                    newId
                }
            }
            val project = ContentValues().apply {
                put("id", projectId)
                put("client_id", clientId)
                put("title", title.trim())
                put("total_kopecks", totalKopecks)
                put("status", "IN_PROGRESS")
                put("workflow_status", WorkStatus.ACCEPTED.name)
                put("created_at", now)
            }
            db.insertOrThrow("projects", null, project)
            initialTasks.map(String::trim).filter(String::isNotBlank).distinct().forEach { taskTitle ->
                db.insertOrThrow("project_tasks", null, ContentValues().apply {
                    put("id", UUID.randomUUID().toString())
                    put("project_id", projectId)
                    put("title", taskTitle.take(160))
                    put("completed", 0)
                    put("created_at", now)
                })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return projectId
    }

    fun createProjectForClient(
        clientId: String,
        title: String,
        totalKopecks: Long,
        initialTasks: List<String> = emptyList(),
    ): String {
        require(clientId.isNotBlank() && title.isNotBlank() && title.trim().length <= 160 && totalKopecks > 0L)
        val db = writableDatabase
        val projectId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val clientExists = db.query("clients", arrayOf("id"), "id = ?", arrayOf(clientId), null, null, null)
                .use { it.moveToFirst() }
            check(clientExists) { "Выбранный клиент больше не найден на телефоне." }
            db.insertOrThrow("projects", null, ContentValues().apply {
                put("id", projectId)
                put("client_id", clientId)
                put("title", title.trim())
                put("total_kopecks", totalKopecks)
                put("status", "IN_PROGRESS")
                put("workflow_status", WorkStatus.ACCEPTED.name)
                put("created_at", now)
            })
            initialTasks.map(String::trim).filter(String::isNotBlank).distinct().forEach { taskTitle ->
                db.insertOrThrow("project_tasks", null, ContentValues().apply {
                    put("id", UUID.randomUUID().toString())
                    put("project_id", projectId)
                    put("title", taskTitle.take(160))
                    put("completed", 0)
                    put("created_at", now)
                })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return projectId
    }

    fun setClientPipelineStage(clientId: String, stage: ClientPipelineStage) {
        writableDatabase.update(
            "clients",
            ContentValues().apply { put("pipeline_stage", stage.name) },
            "id = ?",
            arrayOf(clientId),
        )
    }

    fun setProjectStatus(projectId: String, status: WorkStatus) {
        writableDatabase.update(
            "projects",
            ContentValues().apply {
                put("status", if (status == WorkStatus.COMPLETED) "COMPLETED" else "IN_PROGRESS")
                put("workflow_status", status.name)
            },
            "id = ?",
            arrayOf(projectId),
        )
    }

    fun getClientCredentials(clientId: String): ClientCredentials? = readableDatabase.query(
        "clients",
        arrayOf("reg_ru_login_enc", "reg_ru_password_enc"),
        "id = ?",
        arrayOf(clientId),
        null,
        null,
        null,
    ).use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        ClientCredentials(
            regRuLogin = credentialCipher.decrypt(cursor.getString(0)),
            regRuPassword = credentialCipher.decrypt(cursor.getString(1)),
        )
    }

    fun saveClientCredentials(clientId: String, regRuLogin: String, regRuPassword: String) {
        writableDatabase.update(
            "clients",
            ContentValues().apply {
                put("reg_ru_login_enc", credentialCipher.encrypt(regRuLogin.trim()))
                put("reg_ru_password_enc", credentialCipher.encrypt(regRuPassword))
            },
            "id = ?",
            arrayOf(clientId),
        )
    }

    fun updateProjectPlan(
        projectId: String,
        deadlineAt: Long?,
        nextAction: String,
        nextActionAt: Long?,
        notes: String,
        plannedMinutes: Int? = null,
    ) {
        writableDatabase.update(
            "projects",
            ContentValues().apply {
                if (deadlineAt == null) putNull("deadline_at") else put("deadline_at", deadlineAt)
                put("next_action", nextAction.trim())
                if (nextActionAt == null) putNull("next_action_at") else put("next_action_at", nextActionAt)
                put("notes", notes.trim())
                plannedMinutes?.let { put("planned_minutes", it.coerceIn(0, MAX_PLANNED_MINUTES)) }
            },
            "id = ?",
            arrayOf(projectId),
        )
    }

    fun listProjectExpenses(projectId: String): List<ProjectExpense> {
        val result = mutableListOf<ProjectExpense>()
        readableDatabase.query(
            "project_expenses",
            arrayOf("id", "project_id", "title", "amount_kopecks", "spent_at"),
            "project_id = ?",
            arrayOf(projectId),
            null,
            null,
            "spent_at DESC, rowid DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) result += ProjectExpense(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3), cursor.getLong(4),
            )
        }
        return result
    }

    fun addProjectExpense(projectId: String, title: String, amountKopecks: Long, spentAt: Long = System.currentTimeMillis()): String {
        val id = UUID.randomUUID().toString()
        writableDatabase.insertOrThrow(
            "project_expenses",
            null,
            ContentValues().apply {
                put("id", id); put("project_id", projectId); put("title", title.trim())
                put("amount_kopecks", amountKopecks); put("spent_at", spentAt)
            },
        )
        return id
    }

    fun deleteProjectExpense(expenseId: String) {
        writableDatabase.delete("project_expenses", "id = ?", arrayOf(expenseId))
    }

    fun listProjectTasks(projectId: String): List<ProjectTask> {
        val result = mutableListOf<ProjectTask>()
        readableDatabase.query(
            "project_tasks",
            arrayOf("id", "project_id", "title", "completed", "created_at"),
            "project_id = ?",
            arrayOf(projectId),
            null,
            null,
            "completed ASC, created_at DESC, rowid DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) result += ProjectTask(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getInt(3) != 0, cursor.getLong(4),
            )
        }
        return result
    }

    fun setEstimateStage(projectId: String, stage: EstimateStage) {
        writableDatabase.update(
            "projects",
            ContentValues().apply { put("estimate_stage", stage.name) },
            "id = ?",
            arrayOf(projectId),
        )
    }

    fun setWebsiteMonitoringEnabled(projectId: String, enabled: Boolean) {
        writableDatabase.update(
            "projects",
            ContentValues().apply { put("website_monitor_enabled", if (enabled) 1 else 0) },
            "id = ?",
            arrayOf(projectId),
        )
    }

    fun addProjectTask(projectId: String, title: String): String {
        val id = UUID.randomUUID().toString()
        writableDatabase.insertOrThrow(
            "project_tasks",
            null,
            ContentValues().apply {
                put("id", id); put("project_id", projectId); put("title", title.trim())
                put("completed", 0); put("created_at", System.currentTimeMillis())
            },
        )
        return id
    }

    fun setProjectTaskCompleted(taskId: String, completed: Boolean) {
        writableDatabase.update(
            "project_tasks",
            ContentValues().apply { put("completed", if (completed) 1 else 0) },
            "id = ?",
            arrayOf(taskId),
        )
    }

    fun deleteProjectTask(taskId: String) {
        writableDatabase.delete("project_tasks", "id = ?", arrayOf(taskId))
    }

    fun listProjectLinks(projectId: String): List<ProjectLink> {
        val result = mutableListOf<ProjectLink>()
        readableDatabase.query(
            "project_links",
            arrayOf("id", "project_id", "title", "url", "created_at"),
            "project_id = ?",
            arrayOf(projectId),
            null,
            null,
            "created_at DESC, rowid DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) result += ProjectLink(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3), cursor.getLong(4),
            )
        }
        return result
    }

    fun addProjectLink(projectId: String, title: String, url: String): String {
        val id = UUID.randomUUID().toString()
        writableDatabase.insertOrThrow(
            "project_links",
            null,
            ContentValues().apply {
                put("id", id); put("project_id", projectId); put("title", title.trim())
                put("url", url.trim()); put("created_at", System.currentTimeMillis())
            },
        )
        return id
    }

    fun deleteProjectLink(linkId: String) {
        writableDatabase.delete("project_links", "id = ?", arrayOf(linkId))
    }

    fun listProjectAttachments(projectId: String): List<ProjectAttachment> {
        val result = mutableListOf<ProjectAttachment>()
        readableDatabase.query(
            "project_attachments",
            arrayOf("id", "project_id", "display_name", "relative_path", "mime_type", "size_bytes", "created_at"),
            "project_id = ?",
            arrayOf(projectId),
            null,
            null,
            "created_at DESC, rowid DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) result += ProjectAttachment(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), cursor.getLong(5), cursor.getLong(6),
            )
        }
        return result
    }

    fun addProjectAttachment(attachment: ProjectAttachment) {
        writableDatabase.insertOrThrow(
            "project_attachments",
            null,
            ContentValues().apply {
                put("id", attachment.id)
                put("project_id", attachment.projectId)
                put("display_name", attachment.displayName)
                put("relative_path", attachment.relativePath)
                put("mime_type", attachment.mimeType)
                put("size_bytes", attachment.sizeBytes)
                put("created_at", attachment.createdAt)
            },
        )
    }

    fun deleteProjectAttachment(attachmentId: String): String? {
        val path = readableDatabase.query(
            "project_attachments", arrayOf("relative_path"), "id = ?", arrayOf(attachmentId), null, null, null,
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        writableDatabase.delete("project_attachments", "id = ?", arrayOf(attachmentId))
        return path
    }

    fun listClientInteractions(clientId: String): List<ClientInteraction> {
        val result = mutableListOf<ClientInteraction>()
        readableDatabase.query(
            "client_interactions",
            arrayOf("id", "client_id", "summary", "happened_at", "next_action", "reminder_at"),
            "client_id = ?",
            arrayOf(clientId),
            null,
            null,
            "happened_at DESC, rowid DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) result += ClientInteraction(
                id = cursor.getString(0), clientId = cursor.getString(1), summary = cursor.getString(2),
                happenedAt = cursor.getLong(3), nextAction = cursor.getString(4),
                reminderAt = if (cursor.isNull(5)) null else cursor.getLong(5),
            )
        }
        return result
    }

    fun addClientInteraction(clientId: String, summary: String, nextAction: String, reminderAt: Long?): String {
        val id = UUID.randomUUID().toString()
        writableDatabase.insertOrThrow(
            "client_interactions",
            null,
            ContentValues().apply {
                put("id", id); put("client_id", clientId); put("summary", summary.trim())
                put("happened_at", System.currentTimeMillis()); put("next_action", nextAction.trim())
                if (reminderAt == null) putNull("reminder_at") else put("reminder_at", reminderAt)
            },
        )
        return id
    }

    fun deleteClientInteraction(interactionId: String) {
        writableDatabase.delete("client_interactions", "id = ?", arrayOf(interactionId))
    }

    fun listServiceRenewals(clientId: String): List<ServiceRenewal> {
        val result = mutableListOf<ServiceRenewal>()
        readableDatabase.query(
            "service_renewals",
            arrayOf("id", "client_id", "service_name", "due_at", "price_kopecks", "interval_months", "notes"),
            "client_id = ?",
            arrayOf(clientId),
            null,
            null,
            "due_at ASC, rowid DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) result += ServiceRenewal(
                id = cursor.getString(0), clientId = cursor.getString(1), serviceName = cursor.getString(2),
                dueAt = cursor.getLong(3), priceKopecks = cursor.getLong(4), intervalMonths = cursor.getInt(5),
                notes = cursor.getString(6),
            )
        }
        return result
    }

    fun addPersonalReminder(title: String, dueAt: Long, repeatRule: ReminderRepeatRule): PersonalReminder {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty() && cleanTitle.length <= 180) { "Название напоминания должно содержать от 1 до 180 символов." }
        require(dueAt > System.currentTimeMillis()) { "Выберите время в будущем." }
        val reminder = PersonalReminder(UUID.randomUUID().toString(), cleanTitle, dueAt, repeatRule, dueAt)
        writableDatabase.insertOrThrow("personal_reminders", null, ContentValues().apply {
            put("id", reminder.id); put("title", reminder.title); put("due_at", reminder.dueAt)
            put("repeat_anchor_at", reminder.repeatAnchorAt)
            put("repeat_rule", reminder.repeatRule.name); put("created_at", System.currentTimeMillis())
        })
        return reminder
    }

    fun listPersonalReminders(limit: Int = 500): List<PersonalReminder> {
        require(limit in 1..1_000)
        val result = mutableListOf<PersonalReminder>()
        readableDatabase.query(
            "personal_reminders", arrayOf("id", "title", "due_at", "repeat_rule", "repeat_anchor_at"),
            null, null, null, null, "due_at ASC, created_at ASC", limit.toString(),
        ).use { cursor ->
            while (cursor.moveToNext()) result += PersonalReminder(
                id = cursor.getString(0), title = cursor.getString(1), dueAt = cursor.getLong(2),
                repeatRule = ReminderRepeatRule.valueOf(cursor.getString(3)),
                repeatAnchorAt = cursor.getLong(4),
            )
        }
        return result
    }

    fun updatePersonalReminderDueAt(reminderId: String, dueAt: Long): Boolean =
        writableDatabase.update("personal_reminders", ContentValues().apply { put("due_at", dueAt) }, "id = ?", arrayOf(reminderId)) > 0

    fun finishPersonalReminder(reminderId: String, now: Long = System.currentTimeMillis()): PersonalReminder? {
        val db = writableDatabase
        val reminder = db.query(
            "personal_reminders", arrayOf("id", "title", "due_at", "repeat_rule", "repeat_anchor_at"),
            "id = ?", arrayOf(reminderId), null, null, null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else PersonalReminder(
                id = cursor.getString(0), title = cursor.getString(1), dueAt = cursor.getLong(2),
                repeatRule = ReminderRepeatRule.valueOf(cursor.getString(3)),
                repeatAnchorAt = cursor.getLong(4),
            )
        } ?: return null
        val nextAt = nextPersonalReminderOccurrence(
            reminder.repeatAnchorAt,
            reminder.repeatRule,
            maxOf(now, reminder.dueAt),
        )
        if (nextAt == null) {
            db.delete("personal_reminders", "id = ?", arrayOf(reminderId))
            return null
        }
        return reminder.copy(dueAt = nextAt).takeIf { updatePersonalReminderDueAt(reminderId, nextAt) }
    }

    fun deletePersonalReminder(reminderId: String) {
        writableDatabase.delete("personal_reminders", "id = ?", arrayOf(reminderId))
    }

    fun listOverviewReminders(
        now: Long = System.currentTimeMillis(),
        limit: Int = 12,
        offset: Int = 0,
    ): List<OverviewReminder> {
        require(limit in 1..100) { "Количество напоминаний вне допустимого диапазона." }
        require(offset >= 0) { "Смещение напоминаний не может быть отрицательным." }
        val horizonAt = now + 30L * 24 * 60 * 60 * 1000
        val result = mutableListOf<OverviewReminder>()
        readableDatabase.rawQuery(
            """SELECT id, project_id, client_name, project_title, kind, title, due_at
            FROM (
                SELECT 'action:' || p.id AS id, p.id AS project_id, c.name AS client_name,
                    p.title AS project_title, 'PROJECT_ACTION' AS kind,
                    CASE WHEN TRIM(p.next_action) = '' THEN 'Действие по проекту' ELSE p.next_action END AS title,
                    p.next_action_at AS due_at
                FROM projects p JOIN clients c ON c.id = p.client_id
                WHERE p.status != 'COMPLETED' AND p.next_action_at IS NOT NULL
                UNION ALL
                SELECT 'deadline:' || p.id, p.id, c.name, p.title, 'PROJECT_DEADLINE', p.title, p.deadline_at
                FROM projects p JOIN clients c ON c.id = p.client_id
                WHERE p.status != 'COMPLETED' AND p.deadline_at IS NOT NULL
                UNION ALL
                SELECT 'interaction:' || i.id, p.id, c.name, p.title, 'CLIENT_FOLLOW_UP', i.next_action, i.reminder_at
                FROM client_interactions i
                JOIN clients c ON c.id = i.client_id
                JOIN projects p ON p.id = (
                    SELECT candidate.id FROM projects candidate
                    WHERE candidate.client_id = i.client_id
                    ORDER BY CASE WHEN candidate.status = 'COMPLETED' THEN 1 ELSE 0 END,
                        candidate.created_at DESC, candidate.id ASC
                    LIMIT 1
                )
                WHERE i.reminder_at IS NOT NULL AND TRIM(i.next_action) != ''
                UNION ALL
                SELECT 'renewal:' || r.id, p.id, c.name, p.title, 'SERVICE_RENEWAL', r.service_name, r.due_at
                FROM service_renewals r
                JOIN clients c ON c.id = r.client_id
                JOIN projects p ON p.id = (
                    SELECT candidate.id FROM projects candidate
                    WHERE candidate.client_id = r.client_id
                    ORDER BY CASE WHEN candidate.status = 'COMPLETED' THEN 1 ELSE 0 END,
                        candidate.created_at DESC, candidate.id ASC
                    LIMIT 1
                )
            )
            WHERE due_at <= ?
            ORDER BY due_at ASC, id ASC
            LIMIT ? OFFSET ?""".trimIndent(),
            arrayOf(horizonAt.toString(), limit.toString(), offset.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) result += OverviewReminder(
                id = cursor.getString(0),
                projectId = cursor.getString(1),
                clientName = cursor.getString(2),
                projectTitle = cursor.getString(3),
                kind = OverviewReminderKind.valueOf(cursor.getString(4)),
                title = cursor.getString(5),
                dueAt = cursor.getLong(6),
            )
        }
        return result
    }

    fun addServiceRenewal(renewal: ServiceRenewal): String {
        val id = UUID.randomUUID().toString()
        writableDatabase.insertOrThrow(
            "service_renewals",
            null,
            ContentValues().apply {
                put("id", id); put("client_id", renewal.clientId); put("service_name", renewal.serviceName.trim())
                put("due_at", renewal.dueAt); put("price_kopecks", renewal.priceKopecks)
                put("interval_months", renewal.intervalMonths); put("notes", renewal.notes.trim())
            },
        )
        return id
    }

    fun deleteServiceRenewal(renewalId: String) {
        writableDatabase.delete("service_renewals", "id = ?", arrayOf(renewalId))
    }

    fun markServiceRenewalComplete(renewalId: String): ServiceRenewal? {
        val db = writableDatabase
        val renewal = db.query(
            "service_renewals",
            arrayOf("id", "client_id", "service_name", "due_at", "price_kopecks", "interval_months", "notes"),
            "id = ?", arrayOf(renewalId), null, null, null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else ServiceRenewal(
                id = cursor.getString(0), clientId = cursor.getString(1), serviceName = cursor.getString(2),
                dueAt = cursor.getLong(3), priceKopecks = cursor.getLong(4), intervalMonths = cursor.getInt(5),
                notes = cursor.getString(6),
            )
        } ?: return null
        if (renewal.intervalMonths <= 0) return null
        val now = System.currentTimeMillis()
        val nextDue = Calendar.getInstance().apply {
            timeInMillis = maxOf(renewal.dueAt, now)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, renewal.intervalMonths)
        }.timeInMillis
        val updated = db.update("service_renewals", ContentValues().apply { put("due_at", nextDue) }, "id = ?", arrayOf(renewalId))
        return renewal.copy(dueAt = nextDue).takeIf { updated > 0 }
    }

    fun listProjectTimeEntries(projectId: String): List<ProjectTimeEntry> {
        val result = mutableListOf<ProjectTimeEntry>()
        readableDatabase.query(
            "project_time_entries", arrayOf("id", "project_id", "started_at", "ended_at", "note"),
            "project_id = ?", arrayOf(projectId), null, null, "started_at DESC, rowid DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) result += ProjectTimeEntry(
                id = cursor.getString(0), projectId = cursor.getString(1), startedAt = cursor.getLong(2),
                endedAt = if (cursor.isNull(3)) null else cursor.getLong(3), note = cursor.getString(4),
            )
        }
        return result
    }

    fun activeProjectTimeEntry(): ProjectTimeEntry? = readableDatabase.query(
        "project_time_entries", arrayOf("id", "project_id", "started_at", "ended_at", "note"),
        "ended_at IS NULL", null, null, null, "started_at DESC", "1",
    ).use { cursor ->
        if (!cursor.moveToFirst()) null else ProjectTimeEntry(
            id = cursor.getString(0), projectId = cursor.getString(1), startedAt = cursor.getLong(2),
            endedAt = null, note = cursor.getString(4),
        )
    }

    fun startProjectTimer(projectId: String): String {
        val db = writableDatabase
        db.beginTransaction()
        val id = UUID.randomUUID().toString()
        try {
            val active = db.query("project_time_entries", arrayOf("project_id"), "ended_at IS NULL", null, null, null, null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
            check(active == null) {
                if (active == projectId) "Таймер для этого проекта уже запущен." else "Сначала остановите таймер в другом проекте."
            }
            db.insertOrThrow("project_time_entries", null, ContentValues().apply {
                put("id", id); put("project_id", projectId); put("started_at", System.currentTimeMillis()); put("note", "")
            })
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return id
    }

    fun stopProjectTimer(entryId: String): Boolean = writableDatabase.update(
        "project_time_entries",
        ContentValues().apply { put("ended_at", System.currentTimeMillis()) },
        "id = ? AND ended_at IS NULL",
        arrayOf(entryId),
    ) > 0

    fun totalProjectTimeMillis(projectId: String, now: Long = System.currentTimeMillis()): Long =
        listProjectTimeEntries(projectId).sumOf { it.durationMillis(now) }

    fun listEstimateItems(projectId: String): List<EstimateItem> {
        val result = mutableListOf<EstimateItem>()
        readableDatabase.query(
            "project_estimate_items", arrayOf("id", "project_id", "title", "amount_kopecks"),
            "project_id = ?", arrayOf(projectId), null, null, "rowid ASC",
        ).use { cursor ->
            while (cursor.moveToNext()) result += EstimateItem(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3),
            )
        }
        return result
    }

    fun addEstimateItem(projectId: String, title: String, amountKopecks: Long): String {
        val id = UUID.randomUUID().toString()
        writableDatabase.insertOrThrow("project_estimate_items", null, ContentValues().apply {
            put("id", id); put("project_id", projectId); put("title", title.trim()); put("amount_kopecks", amountKopecks)
        })
        return id
    }

    fun deleteEstimateItem(itemId: String) {
        writableDatabase.delete("project_estimate_items", "id = ?", arrayOf(itemId))
    }

    fun listMonthlyCashEvents(monthStartAt: Long): List<MonthlyCashEvent> {
        val start = Calendar.getInstance().apply {
            timeInMillis = monthStartAt
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMillis = start.timeInMillis
        start.add(Calendar.MONTH, 1)
        val endMillis = start.timeInMillis
        val args = arrayOf(startMillis.toString(), endMillis.toString())
        val db = readableDatabase
        val result = mutableListOf<MonthlyCashEvent>()

        db.rawQuery(
            """SELECT pay.id, c.name, p.title, pay.amount_kopecks, pay.paid_at
                FROM payments pay
                JOIN projects p ON p.id = pay.project_id
                JOIN clients c ON c.id = p.client_id
                WHERE pay.paid_at >= ? AND pay.paid_at < ?
                ORDER BY pay.paid_at, pay.id""".trimIndent(),
            args,
        ).use { cursor ->
            while (cursor.moveToNext()) result += MonthlyCashEvent(
                id = "payment:${cursor.getString(0)}",
                kind = MonthlyCashEventKind.PAYMENT,
                title = "Оплата · ${cursor.getString(1)}",
                detail = cursor.getString(2),
                amountKopecks = cursor.getLong(3),
                occurredAt = cursor.getLong(4),
            )
        }

        db.rawQuery(
            """SELECT e.id, c.name, p.title, e.title, e.amount_kopecks, e.spent_at
                FROM project_expenses e
                JOIN projects p ON p.id = e.project_id
                JOIN clients c ON c.id = p.client_id
                WHERE e.spent_at >= ? AND e.spent_at < ?
                ORDER BY e.spent_at, e.id""".trimIndent(),
            args,
        ).use { cursor ->
            while (cursor.moveToNext()) result += MonthlyCashEvent(
                id = "expense:${cursor.getString(0)}",
                kind = MonthlyCashEventKind.EXPENSE,
                title = "Расход · ${cursor.getString(3)}",
                detail = "${cursor.getString(1)} · ${cursor.getString(2)}",
                amountKopecks = cursor.getLong(4),
                occurredAt = cursor.getLong(5),
            )
        }

        db.rawQuery(
            """SELECT p.id, c.name, p.title,
                    p.total_kopecks - COALESCE(SUM(pay.amount_kopecks), 0) AS balance_kopecks,
                    p.deadline_at
                FROM projects p
                JOIN clients c ON c.id = p.client_id
                LEFT JOIN payments pay ON pay.project_id = p.id
                WHERE p.deadline_at >= ? AND p.deadline_at < ?
                GROUP BY p.id
                HAVING balance_kopecks > 0
                ORDER BY p.deadline_at, p.id""".trimIndent(),
            args,
        ).use { cursor ->
            while (cursor.moveToNext()) result += MonthlyCashEvent(
                id = "project-balance:${cursor.getString(0)}",
                kind = MonthlyCashEventKind.PROJECT_BALANCE,
                title = "Остаток по проекту · ${cursor.getString(2)}",
                detail = "${cursor.getString(1)} · срок проекта",
                amountKopecks = cursor.getLong(3),
                occurredAt = cursor.getLong(4),
            )
        }

        db.rawQuery(
            """SELECT r.id, r.service_name, c.name, r.price_kopecks, r.due_at, r.interval_months
                FROM service_renewals r
                JOIN clients c ON c.id = r.client_id
                WHERE r.due_at < ?
                ORDER BY r.due_at, r.id""".trimIndent(),
            arrayOf(endMillis.toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val dueAt = recurringDateInRange(
                    firstDueAt = cursor.getLong(4),
                    intervalMonths = cursor.getInt(5),
                    startAt = startMillis,
                    endAt = endMillis,
                ) ?: continue
                result += MonthlyCashEvent(
                    id = "renewal:${cursor.getString(0)}:$dueAt",
                    kind = MonthlyCashEventKind.SERVICE_RENEWAL,
                    title = cursor.getString(1),
                    detail = "${cursor.getString(2)} · ожидаемое продление",
                    amountKopecks = cursor.getLong(3),
                    occurredAt = dueAt,
                )
            }
        }

        return result.sortedWith(compareBy<MonthlyCashEvent> { it.occurredAt }.thenBy { it.kind.ordinal }.thenBy { it.id })
    }

    fun currentMonthCashSummary(): MonthlyCashSummary {
        val start = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMillis = start.timeInMillis
        start.add(Calendar.MONTH, 1)
        val endMillis = start.timeInMillis
        val db = readableDatabase
        val received = db.rawQuery(
            "SELECT COALESCE(SUM(amount_kopecks), 0) FROM payments WHERE paid_at >= ? AND paid_at < ?",
            arrayOf(startMillis.toString(), endMillis.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }
        val expenses = db.rawQuery(
            "SELECT COALESCE(SUM(amount_kopecks), 0) FROM project_expenses WHERE spent_at >= ? AND spent_at < ?",
            arrayOf(startMillis.toString(), endMillis.toString()),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }
        return MonthlyCashSummary(received, expenses)
    }

    fun addPayment(
        projectId: String,
        amountKopecks: Long,
        kind: PaymentKind,
        paidAt: Long,
        note: String,
        receiptPath: String,
        receiptName: String,
    ): String {
        val id = UUID.randomUUID().toString()
        writableDatabase.insertOrThrow(
            "payments",
            null,
            ContentValues().apply {
                put("id", id)
                put("project_id", projectId)
                put("amount_kopecks", amountKopecks)
                put("kind", kind.name)
                put("paid_at", paidAt)
                put("note", note.trim())
                put("receipt_path", receiptPath)
                put("receipt_name", receiptName)
            },
        )
        return id
    }

    fun deletePayment(paymentId: String): String? {
        val receiptPath = readableDatabase.query(
            "payments",
            arrayOf("receipt_path"),
            "id = ?",
            arrayOf(paymentId),
            null,
            null,
            null,
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        writableDatabase.delete("payments", "id = ?", arrayOf(paymentId))
        return receiptPath?.takeIf(String::isNotBlank)
    }

    internal fun samuraiSyncSnapshot(): SamuraiSyncSnapshot = samuraiSyncSnapshot(readableDatabase)

    private fun samuraiSyncSnapshot(db: SQLiteDatabase): SamuraiSyncSnapshot {
        val clients = mutableListOf<SamuraiSyncClientRecord>()
        db.rawQuery(
            """SELECT c.id, c.name, c.phone, c.website, c.address, c.created_at,
                COALESCE((SELECT s.revision FROM samurai_sync_state s WHERE s.entity_type = 'client' AND s.entity_id = c.id), 0)
            FROM clients c ORDER BY c.created_at""".trimIndent(),
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) clients += SamuraiSyncClientRecord(
                id = cursor.getString(0),
                name = cursor.getString(1),
                phone = cursor.getString(2),
                website = cursor.getString(3),
                address = cursor.getString(4),
                createdAt = cursor.getLong(5),
                revision = cursor.getInt(6),
            )
        }
        val projects = mutableListOf<SamuraiSyncProject>()
        db.rawQuery(
            """SELECT p.id, p.client_id, p.title, p.total_kopecks, p.status, p.workflow_status,
                p.created_at, p.deadline_at, p.next_action, p.next_action_at, p.notes, p.planned_minutes,
                p.estimate_stage, p.website_monitor_enabled,
                COALESCE((SELECT s.revision FROM samurai_sync_state s WHERE s.entity_type = 'project' AND s.entity_id = p.id), 0)
            FROM projects p ORDER BY p.created_at""".trimIndent(),
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) projects += SamuraiSyncProject(
                id = cursor.getString(0),
                clientId = cursor.getString(1),
                title = cursor.getString(2),
                totalKopecks = cursor.getLong(3),
                status = if (cursor.getString(4) == "COMPLETED") WorkStatus.COMPLETED else parseWorkStatus(cursor.getString(5)),
                createdAt = cursor.getLong(6),
                deadlineAt = if (cursor.isNull(7)) null else cursor.getLong(7),
                nextAction = cursor.getString(8),
                nextActionAt = if (cursor.isNull(9)) null else cursor.getLong(9),
                notes = cursor.getString(10),
                plannedMinutes = cursor.getInt(11),
                estimateStage = EstimateStage.valueOf(cursor.getString(12)),
                websiteMonitoringEnabled = cursor.getInt(13) != 0,
                revision = cursor.getInt(14),
            )
        }
        return SamuraiSyncSnapshot(clients, projects)
    }

    internal fun applySamuraiSyncSnapshot(snapshot: SamuraiSyncSnapshot): SamuraiSyncMergeResult =
        applySamuraiSyncSnapshot(expectedLocalSnapshot = null, snapshot = snapshot)

    internal fun applySamuraiSyncSnapshotIfUnchanged(
        expectedLocalSnapshot: SamuraiSyncSnapshot,
        snapshot: SamuraiSyncSnapshot,
    ): SamuraiSyncMergeResult = applySamuraiSyncSnapshot(expectedLocalSnapshot, snapshot)

    private fun applySamuraiSyncSnapshot(
        expectedLocalSnapshot: SamuraiSyncSnapshot?,
        snapshot: SamuraiSyncSnapshot,
    ): SamuraiSyncMergeResult {
        val db = writableDatabase
        var clientsApplied = 0
        var projectsApplied = 0
        var clientsSkipped = 0
        var projectsSkipped = 0
        db.beginTransaction()
        try {
            if (expectedLocalSnapshot != null && samuraiSyncSnapshot(db) != expectedLocalSnapshot) {
                throw SamuraiSyncLocalChangedException()
            }
            snapshot.clients.forEach { client ->
                val phoneKey = normalizePhoneKey(client.phone)
                if (phoneKey.length < 5) {
                    clientsSkipped++
                    return@forEach
                }
                val phoneOwnerId = db.rawQuery(
                    "SELECT id FROM clients WHERE phone_key = ? LIMIT 1",
                    arrayOf(phoneKey),
                ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                if (phoneOwnerId != null && phoneOwnerId != client.id) {
                    clientsSkipped++
                    return@forEach
                }
                val existing = db.query("clients", arrayOf("id"), "id = ?", arrayOf(client.id), null, null, null).use { cursor ->
                    cursor.moveToFirst()
                }
                val values = ContentValues().apply {
                    put("name", client.name)
                    put("phone", client.phone)
                    put("phone_key", phoneKey)
                    put("website", client.website)
                    put("address", client.address)
                    put("created_at", client.createdAt)
                }
                if (existing) {
                    db.update("clients", values, "id = ?", arrayOf(client.id))
                } else {
                    values.put("id", client.id)
                    db.insertOrThrow("clients", null, values)
                }
                saveSamuraiSyncRevision(db, "client", client.id, client.revision)
                clientsApplied++
            }

            snapshot.projects.forEach { project ->
                val clientExists = db.query("clients", arrayOf("id"), "id = ?", arrayOf(project.clientId), null, null, null).use { cursor ->
                    cursor.moveToFirst()
                }
                if (!clientExists) {
                    projectsSkipped++
                    return@forEach
                }
                val existingClientId = db.query("projects", arrayOf("client_id"), "id = ?", arrayOf(project.id), null, null, null).use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
                if (existingClientId != null && existingClientId != project.clientId) {
                    projectsSkipped++
                    return@forEach
                }
                val values = ContentValues().apply {
                    put("client_id", project.clientId)
                    put("title", project.title)
                    put("total_kopecks", project.totalKopecks)
                    put("status", if (project.status == WorkStatus.COMPLETED) "COMPLETED" else "IN_PROGRESS")
                    put("workflow_status", project.status.name)
                    put("created_at", project.createdAt)
                    if (project.deadlineAt == null) putNull("deadline_at") else put("deadline_at", project.deadlineAt)
                    put("next_action", project.nextAction)
                    if (project.nextActionAt == null) putNull("next_action_at") else put("next_action_at", project.nextActionAt)
                    put("notes", project.notes)
                    put("planned_minutes", project.plannedMinutes)
                    put("estimate_stage", project.estimateStage.name)
                    put("website_monitor_enabled", if (project.websiteMonitoringEnabled) 1 else 0)
                }
                if (existingClientId != null) {
                    db.update("projects", values, "id = ?", arrayOf(project.id))
                } else {
                    values.put("id", project.id)
                    db.insertOrThrow("projects", null, values)
                }
                saveSamuraiSyncRevision(db, "project", project.id, project.revision)
                projectsApplied++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return SamuraiSyncMergeResult(clientsApplied, projectsApplied, clientsSkipped, projectsSkipped)
    }

    internal fun resolveSamuraiSyncConflicts(
        expectedLocalSnapshot: SamuraiSyncSnapshot,
        remoteSnapshot: SamuraiSyncSnapshot,
        conflicts: List<SamuraiSyncConflict>,
        resolutions: Map<String, SamuraiSyncResolution>,
    ) {
        require(conflicts.all { it.key in resolutions })
        val db = writableDatabase
        val remoteClients = remoteSnapshot.clients.associateBy(SamuraiSyncClientRecord::id)
        val remoteProjects = remoteSnapshot.projects.associateBy(SamuraiSyncProject::id)
        db.beginTransaction()
        try {
            if (samuraiSyncSnapshot(db) != expectedLocalSnapshot) {
                throw SamuraiSyncLocalChangedException()
            }
            conflicts.forEach { conflict ->
                when (conflict.entityType) {
                    SamuraiSyncEntityType.CLIENT -> {
                        val remote = remoteClients[conflict.id] ?: return@forEach
                        if (resolutions[conflict.key] == SamuraiSyncResolution.KEEP_PHONE) {
                            saveSamuraiSyncRevision(db, "client", conflict.id, remote.revision)
                        } else {
                            val phoneKey = normalizePhoneKey(remote.phone)
                            val otherPhoneOwner = db.rawQuery(
                                "SELECT id FROM clients WHERE phone_key = ? AND id != ? LIMIT 1",
                                arrayOf(phoneKey, conflict.id),
                            ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                            check(otherPhoneOwner == null) {
                                "Нельзя применить версию сайта: этот номер уже связан с другим клиентом на телефоне."
                            }
                            val values = ContentValues().apply {
                                put("name", remote.name)
                                put("phone", remote.phone)
                                put("phone_key", phoneKey)
                                put("website", remote.website)
                                put("address", remote.address)
                                put("created_at", remote.createdAt)
                            }
                            val exists = db.query("clients", arrayOf("id"), "id = ?", arrayOf(conflict.id), null, null, null)
                                .use { it.moveToFirst() }
                            if (exists) db.update("clients", values, "id = ?", arrayOf(conflict.id))
                            else {
                                values.put("id", conflict.id)
                                db.insertOrThrow("clients", null, values)
                            }
                            saveSamuraiSyncRevision(db, "client", conflict.id, remote.revision)
                        }
                    }
                    SamuraiSyncEntityType.PROJECT -> {
                        val remote = remoteProjects[conflict.id] ?: return@forEach
                        if (resolutions[conflict.key] == SamuraiSyncResolution.KEEP_PHONE) {
                            saveSamuraiSyncRevision(db, "project", conflict.id, remote.revision)
                        } else {
                            val clientExists = db.query(
                                "clients", arrayOf("id"), "id = ?", arrayOf(remote.clientId), null, null, null,
                            ).use { it.moveToFirst() }
                            check(clientExists) { "Сначала загрузите клиента этого проекта с сайта." }
                            val values = ContentValues().apply {
                                put("client_id", remote.clientId)
                                put("title", remote.title)
                                put("total_kopecks", remote.totalKopecks)
                                put("status", if (remote.status == WorkStatus.COMPLETED) "COMPLETED" else "IN_PROGRESS")
                                put("workflow_status", remote.status.name)
                                put("created_at", remote.createdAt)
                                if (remote.deadlineAt == null) putNull("deadline_at") else put("deadline_at", remote.deadlineAt)
                                put("next_action", remote.nextAction)
                                if (remote.nextActionAt == null) putNull("next_action_at") else put("next_action_at", remote.nextActionAt)
                                put("notes", remote.notes)
                                put("planned_minutes", remote.plannedMinutes)
                                put("estimate_stage", remote.estimateStage.name)
                                put("website_monitor_enabled", if (remote.websiteMonitoringEnabled) 1 else 0)
                            }
                            val exists = db.query("projects", arrayOf("id"), "id = ?", arrayOf(conflict.id), null, null, null)
                                .use { it.moveToFirst() }
                            if (exists) db.update("projects", values, "id = ?", arrayOf(conflict.id))
                            else {
                                values.put("id", conflict.id)
                                db.insertOrThrow("projects", null, values)
                            }
                            saveSamuraiSyncRevision(db, "project", conflict.id, remote.revision)
                        }
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun saveSamuraiSyncRevision(db: SQLiteDatabase, entityType: String, entityId: String, revision: Int) {
        db.insertWithOnConflict(
            "samurai_sync_state",
            null,
            ContentValues().apply {
                put("entity_type", entityType)
                put("entity_id", entityId)
                put("revision", revision.coerceAtLeast(0))
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun snapshot(): WorkspaceSnapshot {
        val db = readableDatabase
        val clients = mutableListOf<ClientRecord>()
        db.query(
            "clients",
            arrayOf("id", "name", "phone", "phone_key", "website", "created_at", "address", "reg_ru_login_enc", "reg_ru_password_enc", "pipeline_stage"),
            null, null, null, null, "created_at",
        ).use { cursor ->
            while (cursor.moveToNext()) clients += ClientRecord(
                id = cursor.getString(0), name = cursor.getString(1), phone = cursor.getString(2),
                phoneKey = cursor.getString(3), website = cursor.getString(4), createdAt = cursor.getLong(5),
                address = cursor.getString(6), regRuLogin = credentialCipher.decrypt(cursor.getString(7)),
                regRuPassword = credentialCipher.decrypt(cursor.getString(8)),
                pipelineStage = parseClientPipelineStage(cursor.getString(9)),
            )
        }
        val clientContacts = listClientContacts()
        val projects = mutableListOf<ProjectRecord>()
        db.query(
            "projects",
            arrayOf("id", "client_id", "title", "total_kopecks", "status", "workflow_status", "created_at", "deadline_at", "next_action", "next_action_at", "notes", "planned_minutes", "estimate_stage", "website_monitor_enabled"),
            null, null, null, null, "created_at",
        ).use { cursor ->
            while (cursor.moveToNext()) projects += ProjectRecord(
                id = cursor.getString(0), clientId = cursor.getString(1), title = cursor.getString(2),
                totalKopecks = cursor.getLong(3),
                status = if (cursor.getString(4) == "COMPLETED") WorkStatus.COMPLETED else parseWorkStatus(cursor.getString(5)),
                createdAt = cursor.getLong(6),
                deadlineAt = if (cursor.isNull(7)) null else cursor.getLong(7), nextAction = cursor.getString(8),
                nextActionAt = if (cursor.isNull(9)) null else cursor.getLong(9), notes = cursor.getString(10),
                plannedMinutes = cursor.getInt(11), estimateStage = EstimateStage.valueOf(cursor.getString(12)),
                websiteMonitoringEnabled = cursor.getInt(13) != 0,
            )
        }
        val payments = mutableListOf<PaymentRecord>()
        db.query("payments", arrayOf("id", "project_id", "amount_kopecks", "kind", "paid_at", "note", "receipt_path", "receipt_name"), null, null, null, null, "paid_at").use { cursor ->
            while (cursor.moveToNext()) payments += PaymentRecord(
                cursor.getString(0), cursor.getString(1), cursor.getLong(2), PaymentKind.valueOf(cursor.getString(3)), cursor.getLong(4), cursor.getString(5), cursor.getString(6), cursor.getString(7)
            )
        }
        val expenses = mutableListOf<ProjectExpense>()
        db.query("project_expenses", arrayOf("id", "project_id", "title", "amount_kopecks", "spent_at"), null, null, null, null, "spent_at").use { cursor ->
            while (cursor.moveToNext()) expenses += ProjectExpense(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3), cursor.getLong(4),
            )
        }
        val tasks = mutableListOf<ProjectTask>()
        db.query("project_tasks", arrayOf("id", "project_id", "title", "completed", "created_at"), null, null, null, null, "created_at").use { cursor ->
            while (cursor.moveToNext()) tasks += ProjectTask(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getInt(3) != 0, cursor.getLong(4),
            )
        }
        val links = mutableListOf<ProjectLink>()
        db.query("project_links", arrayOf("id", "project_id", "title", "url", "created_at"), null, null, null, null, "created_at").use { cursor ->
            while (cursor.moveToNext()) links += ProjectLink(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3), cursor.getLong(4),
            )
        }
        val attachments = mutableListOf<ProjectAttachment>()
        db.query("project_attachments", arrayOf("id", "project_id", "display_name", "relative_path", "mime_type", "size_bytes", "created_at"), null, null, null, null, "created_at").use { cursor ->
            while (cursor.moveToNext()) attachments += ProjectAttachment(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3),
                cursor.getString(4), cursor.getLong(5), cursor.getLong(6),
            )
        }
        val interactions = mutableListOf<ClientInteraction>()
        db.query("client_interactions", arrayOf("id", "client_id", "summary", "happened_at", "next_action", "reminder_at"), null, null, null, null, "happened_at").use { cursor ->
            while (cursor.moveToNext()) interactions += ClientInteraction(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3), cursor.getString(4),
                if (cursor.isNull(5)) null else cursor.getLong(5),
            )
        }
        val renewals = mutableListOf<ServiceRenewal>()
        db.query("service_renewals", arrayOf("id", "client_id", "service_name", "due_at", "price_kopecks", "interval_months", "notes"), null, null, null, null, "due_at").use { cursor ->
            while (cursor.moveToNext()) renewals += ServiceRenewal(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3), cursor.getLong(4),
                cursor.getInt(5), cursor.getString(6),
            )
        }
        val timeEntries = mutableListOf<ProjectTimeEntry>()
        db.query("project_time_entries", arrayOf("id", "project_id", "started_at", "ended_at", "note"), null, null, null, null, "started_at").use { cursor ->
            while (cursor.moveToNext()) timeEntries += ProjectTimeEntry(
                cursor.getString(0), cursor.getString(1), cursor.getLong(2),
                if (cursor.isNull(3)) null else cursor.getLong(3), cursor.getString(4),
            )
        }
        val estimateItems = mutableListOf<EstimateItem>()
        db.query("project_estimate_items", arrayOf("id", "project_id", "title", "amount_kopecks"), null, null, null, null, "rowid").use { cursor ->
            while (cursor.moveToNext()) estimateItems += EstimateItem(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3),
            )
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
            personalReminders = listPersonalReminders(),
        )
    }

    fun replaceAll(snapshot: WorkspaceSnapshot, payments: List<PaymentRecord>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("payments", null, null)
            db.delete("project_expenses", null, null)
            db.delete("project_tasks", null, null)
            db.delete("project_links", null, null)
            db.delete("project_attachments", null, null)
            db.delete("client_interactions", null, null)
            db.delete("service_renewals", null, null)
            db.delete("project_time_entries", null, null)
            db.delete("project_estimate_items", null, null)
            db.delete("client_contacts", null, null)
            db.delete("personal_reminders", null, null)
            db.delete("projects", null, null)
            db.delete("clients", null, null)
            snapshot.clients.forEach { client ->
                db.insertOrThrow("clients", null, ContentValues().apply {
                    put("id", client.id); put("name", client.name); put("phone", client.phone)
                    put("phone_key", client.phoneKey); put("website", client.website); put("created_at", client.createdAt)
                    put("address", client.address)
                    put("reg_ru_login_enc", credentialCipher.encrypt(client.regRuLogin))
                    put("reg_ru_password_enc", credentialCipher.encrypt(client.regRuPassword))
                    put("pipeline_stage", client.pipelineStage.name)
                })
            }
            snapshot.clientContacts.forEach { contact ->
                db.insertOrThrow("client_contacts", null, ContentValues().apply {
                    put("id", contact.id); put("client_id", contact.clientId); put("name", contact.name)
                    put("phone", contact.phone); put("created_at", contact.createdAt)
                })
            }
            snapshot.personalReminders.forEach { reminder ->
                db.insertOrThrow("personal_reminders", null, ContentValues().apply {
                    put("id", reminder.id); put("title", reminder.title); put("due_at", reminder.dueAt)
                    put("repeat_anchor_at", reminder.repeatAnchorAt)
                    put("repeat_rule", reminder.repeatRule.name); put("created_at", System.currentTimeMillis())
                })
            }
            snapshot.projects.forEach { project ->
                db.insertOrThrow("projects", null, ContentValues().apply {
                    put("id", project.id); put("client_id", project.clientId); put("title", project.title)
                    put("total_kopecks", project.totalKopecks)
                    put("status", if (project.status == WorkStatus.COMPLETED) "COMPLETED" else "IN_PROGRESS")
                    put("workflow_status", project.status.name); put("created_at", project.createdAt)
                    if (project.deadlineAt == null) putNull("deadline_at") else put("deadline_at", project.deadlineAt)
                    put("next_action", project.nextAction); if (project.nextActionAt == null) putNull("next_action_at") else put("next_action_at", project.nextActionAt)
                    put("notes", project.notes); put("planned_minutes", project.plannedMinutes)
                    put("estimate_stage", project.estimateStage.name)
                    put("website_monitor_enabled", if (project.websiteMonitoringEnabled) 1 else 0)
                })
            }
            payments.forEach { payment ->
                db.insertOrThrow("payments", null, ContentValues().apply {
                    put("id", payment.id); put("project_id", payment.projectId); put("amount_kopecks", payment.amountKopecks)
                    put("kind", payment.kind.name); put("paid_at", payment.paidAt); put("note", payment.note)
                    put("receipt_path", payment.receiptPath); put("receipt_name", payment.receiptName)
                })
            }
            snapshot.expenses.forEach { expense ->
                db.insertOrThrow("project_expenses", null, ContentValues().apply {
                    put("id", expense.id); put("project_id", expense.projectId); put("title", expense.title)
                    put("amount_kopecks", expense.amountKopecks); put("spent_at", expense.spentAt)
                })
            }
            snapshot.tasks.forEach { task ->
                db.insertOrThrow("project_tasks", null, ContentValues().apply {
                    put("id", task.id); put("project_id", task.projectId); put("title", task.title)
                    put("completed", if (task.completed) 1 else 0); put("created_at", task.createdAt)
                })
            }
            snapshot.links.forEach { link ->
                db.insertOrThrow("project_links", null, ContentValues().apply {
                    put("id", link.id); put("project_id", link.projectId); put("title", link.title)
                    put("url", link.url); put("created_at", link.createdAt)
                })
            }
            snapshot.attachments.forEach { attachment ->
                db.insertOrThrow("project_attachments", null, ContentValues().apply {
                    put("id", attachment.id); put("project_id", attachment.projectId); put("display_name", attachment.displayName)
                    put("relative_path", attachment.relativePath); put("mime_type", attachment.mimeType)
                    put("size_bytes", attachment.sizeBytes); put("created_at", attachment.createdAt)
                })
            }
            snapshot.interactions.forEach { interaction ->
                db.insertOrThrow("client_interactions", null, ContentValues().apply {
                    put("id", interaction.id); put("client_id", interaction.clientId); put("summary", interaction.summary)
                    put("happened_at", interaction.happenedAt); put("next_action", interaction.nextAction)
                    if (interaction.reminderAt == null) putNull("reminder_at") else put("reminder_at", interaction.reminderAt)
                })
            }
            snapshot.renewals.forEach { renewal ->
                db.insertOrThrow("service_renewals", null, ContentValues().apply {
                    put("id", renewal.id); put("client_id", renewal.clientId); put("service_name", renewal.serviceName)
                    put("due_at", renewal.dueAt); put("price_kopecks", renewal.priceKopecks)
                    put("interval_months", renewal.intervalMonths); put("notes", renewal.notes)
                })
            }
            snapshot.timeEntries.forEach { entry ->
                db.insertOrThrow("project_time_entries", null, ContentValues().apply {
                    put("id", entry.id); put("project_id", entry.projectId); put("started_at", entry.startedAt)
                    if (entry.endedAt == null) putNull("ended_at") else put("ended_at", entry.endedAt)
                    put("note", entry.note)
                })
            }
            snapshot.estimateItems.forEach { item ->
                db.insertOrThrow("project_estimate_items", null, ContentValues().apply {
                    put("id", item.id); put("project_id", item.projectId); put("title", item.title)
                    put("amount_kopecks", item.amountKopecks)
                })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        private const val DATABASE_NAME = "web_uchet_local.db"
        private const val DATABASE_VERSION = 12
        private const val MAX_PLANNED_MINUTES = 24 * 60 * 365
    }
}
