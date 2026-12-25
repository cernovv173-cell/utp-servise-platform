package ru.utp.webuchet.data

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Generates a simple informational estimate; it is intentionally not a tax invoice or receipt. */
object EstimatePdfGenerator {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val LEFT = 48f
    private const val RIGHT = 547f

    fun write(destination: File, project: WorkProject, savedItems: List<EstimateItem>) {
        val items = savedItems.ifEmpty {
            listOf(EstimateItem("project-total", project.id, "Работы по проекту «${project.title}»", project.totalKopecks))
        }
        val document = PdfDocument()
        val regular = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(34, 45, 53)
            textSize = 12f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val small = Paint(regular).apply { textSize = 10f; color = android.graphics.Color.rgb(103, 116, 122) }
        val heading = Paint(regular).apply { textSize = 22f; typeface = Typeface.create("sans-serif", Typeface.BOLD) }
        val subheading = Paint(regular).apply { textSize = 14f; typeface = Typeface.create("sans-serif", Typeface.BOLD) }
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(78, 118, 111)
            strokeWidth = 1.5f
        }
        val amountPaint = Paint(regular).apply {
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        var pageNumber = 0
        var currentPage: PdfDocument.Page? = null
        var y = 0f

        fun newPage() {
            currentPage?.let(document::finishPage)
            pageNumber += 1
            currentPage = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            y = 58f
            val canvas = currentPage!!.canvas
            canvas.drawText("ЖИЗНЬ САМУРАЯ", LEFT, y, small)
            val documentTitle = when (project.estimateStage) {
                EstimateStage.DRAFT -> "Смета"
                EstimateStage.SENT -> "Предложение / смета"
                EstimateStage.APPROVED -> "Согласованная смета"
                EstimateStage.INVOICE_SENT -> "Счёт на оплату"
            }
            canvas.drawText(documentTitle, LEFT, y + 34f, heading)
            canvas.drawLine(LEFT, y + 48f, RIGHT, y + 48f, accent)
            y += 74f
        }

        fun ensureSpace(height: Float) {
            if (currentPage == null || y + height > PAGE_HEIGHT - 62f) newPage()
        }

        fun drawWrapped(text: String, paint: Paint, lineHeight: Float = paint.textSize + 6f) {
            val words = text.split(Regex("\\s+")).filter(String::isNotBlank)
            var line = ""
            for (word in words) {
                val candidate = if (line.isBlank()) word else "$line $word"
                if (paint.measureText(candidate) <= RIGHT - LEFT) {
                    line = candidate
                } else {
                    if (line.isNotBlank()) {
                        ensureSpace(lineHeight)
                        currentPage!!.canvas.drawText(line, LEFT, y, paint)
                        y += lineHeight
                    }
                    line = word
                }
            }
            if (line.isNotBlank()) {
                ensureSpace(lineHeight)
                currentPage!!.canvas.drawText(line, LEFT, y, paint)
                y += lineHeight
            }
        }

        fun drawSectionSpace(space: Float = 10f) {
            ensureSpace(space)
            y += space
        }

        try {
            newPage()
            drawWrapped("Дата: ${SimpleDateFormat("d MMMM yyyy", Locale("ru", "RU")).format(Date())}", small)
            drawSectionSpace(8f)
            drawWrapped("Клиент: ${project.clientName}", regular)
            if (project.phone.isNotBlank()) drawWrapped("Телефон: ${project.phone}", regular)
            if (project.website.isNotBlank()) drawWrapped("Сайт: ${project.website}", regular)
            drawSectionSpace(8f)
            drawWrapped("Проект: ${project.title}", subheading)
            drawSectionSpace(18f)
            ensureSpace(24f)
            currentPage!!.canvas.drawText("Работа / услуга", LEFT, y, subheading)
            currentPage!!.canvas.drawText("Стоимость", RIGHT, y, subheading.apply { textAlign = Paint.Align.RIGHT })
            subheading.textAlign = Paint.Align.LEFT
            y += 12f
            currentPage!!.canvas.drawLine(LEFT, y, RIGHT, y, accent)
            y += 22f

            items.forEachIndexed { index, item ->
                val amountText = formatMoney(item.amountKopecks)
                val titlePaint = regular
                val words = item.title.split(Regex("\\s+")).filter(String::isNotBlank)
                var line = ""
                val wrapped = mutableListOf<String>()
                words.forEach { word ->
                    val candidate = if (line.isBlank()) word else "$line $word"
                    if (titlePaint.measureText(candidate) <= 330f) line = candidate
                    else { if (line.isNotBlank()) wrapped += line; line = word }
                }
                if (line.isNotBlank()) wrapped += line
                val blockHeight = wrapped.size.coerceAtLeast(1) * 19f + 10f
                ensureSpace(blockHeight)
                val startY = y
                wrapped.forEachIndexed { lineIndex, text ->
                    currentPage!!.canvas.drawText(text, LEFT, startY + lineIndex * 17f + 12f, regular)
                }
                currentPage!!.canvas.drawText(amountText, RIGHT, startY + 12f, amountPaint)
                y += blockHeight
                currentPage!!.canvas.drawLine(LEFT, y, RIGHT, y, Paint(small).apply { strokeWidth = 0.5f })
                y += if (index == items.lastIndex) 16f else 9f
            }

            val total = items.sumOf(EstimateItem::amountKopecks)
            ensureSpace(34f)
            currentPage!!.canvas.drawText("ИТОГО", LEFT, y + 16f, subheading)
            currentPage!!.canvas.drawText(formatMoney(total), RIGHT, y + 16f, Paint(subheading).apply { textAlign = Paint.Align.RIGHT })
            y += 42f
            drawSectionSpace(8f)
            drawWrapped("Документ подготовлен приложением «Жизнь самурая» по данным проекта. Условия, сроки и порядок оплаты согласуются сторонами отдельно.", small, 14f)
            drawSectionSpace(6f)
            drawWrapped("Информационная смета / предложение. Не является кассовым чеком или налоговым документом.", small, 14f)
            document.finishPage(currentPage!!)
            currentPage = null
            FileOutputStream(destination).use(document::writeTo)
        } finally {
            currentPage?.let(document::finishPage)
            document.close()
        }
    }
}
