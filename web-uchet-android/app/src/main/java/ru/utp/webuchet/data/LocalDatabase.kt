package ru.utp.webuchet.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

class LocalDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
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
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE projects (
                id TEXT PRIMARY KEY NOT NULL,
                client_id TEXT NOT NULL REFERENCES clients(id) ON DELETE CASCADE,
                title TEXT NOT NULL,
                total_kopecks INTEGER NOT NULL CHECK(total_kopecks > 0),
                status TEXT NOT NULL CHECK(status IN ('IN_PROGRESS', 'COMPLETED')),
                created_at INTEGER NOT NULL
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
        db.execSQL("CREATE INDEX idx_projects_created ON projects(created_at DESC)")
        db.execSQL("CREATE INDEX idx_payments_project ON payments(project_id, paid_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future schema changes belong here as explicit, versioned migrations.
    }

    fun listProjects(): List<WorkProject> {
        val result = mutableListOf<WorkProject>()
        readableDatabase.rawQuery(
            """SELECT p.id, c.id, c.name, c.phone, c.website, p.title, p.total_kopecks,
                COALESCE(SUM(pay.amount_kopecks), 0), p.status, p.created_at
            FROM projects p
            JOIN clients c ON c.id = p.client_id
            LEFT JOIN payments pay ON pay.project_id = p.id
            GROUP BY p.id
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
                    title = cursor.getString(5),
                    totalKopecks = cursor.getLong(6),
                    paidKopecks = cursor.getLong(7),
                    status = WorkStatus.valueOf(cursor.getString(8)),
                    createdAt = cursor.getLong(9),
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
        title: String,
        totalKopecks: Long,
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
                put("status", WorkStatus.IN_PROGRESS.name)
                put("created_at", now)
            }
            db.insertOrThrow("projects", null, project)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return projectId
    }

    fun setProjectStatus(projectId: String, status: WorkStatus) {
        writableDatabase.update(
            "projects",
            ContentValues().apply { put("status", status.name) },
            "id = ?",
            arrayOf(projectId),
        )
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
        db.query("clients", arrayOf("id", "name", "phone", "phone_key", "website", "created_at"), null, null, null, null, "created_at").use { cursor ->
            while (cursor.moveToNext()) clients += ClientRecord(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3), cursor.getString(4), cursor.getLong(5)
            )
        }
        val projects = mutableListOf<ProjectRecord>()
        db.query("projects", arrayOf("id", "client_id", "title", "total_kopecks", "status", "created_at"), null, null, null, null, "created_at").use { cursor ->
            while (cursor.moveToNext()) projects += ProjectRecord(
                cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3), WorkStatus.valueOf(cursor.getString(4)), cursor.getLong(5)
            )
        }
        val payments = mutableListOf<PaymentRecord>()
        db.query("payments", arrayOf("id", "project_id", "amount_kopecks", "kind", "paid_at", "note", "receipt_path", "receipt_name"), null, null, null, null, "paid_at").use { cursor ->
            while (cursor.moveToNext()) payments += PaymentRecord(
                cursor.getString(0), cursor.getString(1), cursor.getLong(2), PaymentKind.valueOf(cursor.getString(3)), cursor.getLong(4), cursor.getString(5), cursor.getString(6), cursor.getString(7)
            )
        }
        return WorkspaceSnapshot(clients, projects, payments)
    }

    fun replaceAll(snapshot: WorkspaceSnapshot, payments: List<PaymentRecord>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("payments", null, null)
            db.delete("projects", null, null)
            db.delete("clients", null, null)
            snapshot.clients.forEach { client ->
                db.insertOrThrow("clients", null, ContentValues().apply {
                    put("id", client.id); put("name", client.name); put("phone", client.phone)
                    put("phone_key", client.phoneKey); put("website", client.website); put("created_at", client.createdAt)
                })
            }
            snapshot.projects.forEach { project ->
                db.insertOrThrow("projects", null, ContentValues().apply {
                    put("id", project.id); put("client_id", project.clientId); put("title", project.title)
                    put("total_kopecks", project.totalKopecks); put("status", project.status.name); put("created_at", project.createdAt)
                })
            }
            payments.forEach { payment ->
                db.insertOrThrow("payments", null, ContentValues().apply {
                    put("id", payment.id); put("project_id", payment.projectId); put("amount_kopecks", payment.amountKopecks)
                    put("kind", payment.kind.name); put("paid_at", payment.paidAt); put("note", payment.note)
                    put("receipt_path", payment.receiptPath); put("receipt_name", payment.receiptName)
                })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    companion object {
        private const val DATABASE_NAME = "web_uchet_local.db"
        private const val DATABASE_VERSION = 1
    }
}
