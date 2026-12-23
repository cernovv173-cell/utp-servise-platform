package ru.utp.webuchet.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.Calendar
import java.util.UUID

class LocalDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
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
                reg_ru_password_enc TEXT NOT NULL DEFAULT ''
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
                notes TEXT NOT NULL DEFAULT ''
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
                p.status, p.workflow_status, p.created_at, p.deadline_at, p.next_action, p.next_action_at, p.notes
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
                )
            }
        }
        return result
    }

    fun getProject(projectId: String): WorkProject? = listProjects().firstOrNull { it.id == projectId }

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
    ) {
        writableDatabase.update(
            "projects",
            ContentValues().apply {
                if (deadlineAt == null) putNull("deadline_at") else put("deadline_at", deadlineAt)
                put("next_action", nextAction.trim())
                if (nextActionAt == null) putNull("next_action_at") else put("next_action_at", nextActionAt)
                put("notes", notes.trim())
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

    fun snapshot(): WorkspaceSnapshot {
        val db = readableDatabase
        val clients = mutableListOf<ClientRecord>()
        db.query(
            "clients",
            arrayOf("id", "name", "phone", "phone_key", "website", "created_at", "address", "reg_ru_login_enc", "reg_ru_password_enc"),
            null, null, null, null, "created_at",
        ).use { cursor ->
            while (cursor.moveToNext()) clients += ClientRecord(
                id = cursor.getString(0), name = cursor.getString(1), phone = cursor.getString(2),
                phoneKey = cursor.getString(3), website = cursor.getString(4), createdAt = cursor.getLong(5),
                address = cursor.getString(6), regRuLogin = credentialCipher.decrypt(cursor.getString(7)),
                regRuPassword = credentialCipher.decrypt(cursor.getString(8)),
            )
        }
        val projects = mutableListOf<ProjectRecord>()
        db.query(
            "projects",
            arrayOf("id", "client_id", "title", "total_kopecks", "status", "workflow_status", "created_at", "deadline_at", "next_action", "next_action_at", "notes"),
            null, null, null, null, "created_at",
        ).use { cursor ->
            while (cursor.moveToNext()) projects += ProjectRecord(
                id = cursor.getString(0), clientId = cursor.getString(1), title = cursor.getString(2),
                totalKopecks = cursor.getLong(3),
                status = if (cursor.getString(4) == "COMPLETED") WorkStatus.COMPLETED else parseWorkStatus(cursor.getString(5)),
                createdAt = cursor.getLong(6),
                deadlineAt = if (cursor.isNull(7)) null else cursor.getLong(7), nextAction = cursor.getString(8),
                nextActionAt = if (cursor.isNull(9)) null else cursor.getLong(9), notes = cursor.getString(10),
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
        return WorkspaceSnapshot(clients, projects, payments, expenses, tasks, links, attachments)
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
            db.delete("projects", null, null)
            db.delete("clients", null, null)
            snapshot.clients.forEach { client ->
                db.insertOrThrow("clients", null, ContentValues().apply {
                    put("id", client.id); put("name", client.name); put("phone", client.phone)
                    put("phone_key", client.phoneKey); put("website", client.website); put("created_at", client.createdAt)
                    put("address", client.address)
                    put("reg_ru_login_enc", credentialCipher.encrypt(client.regRuLogin))
                    put("reg_ru_password_enc", credentialCipher.encrypt(client.regRuPassword))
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
                    put("notes", project.notes)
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
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        private const val DATABASE_NAME = "web_uchet_local.db"
        private const val DATABASE_VERSION = 5
    }
}
