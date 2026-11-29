package ru.utp.servise.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.utp.servise.data.ApiClient
import ru.utp.servise.data.RepairCompletionChecklistItem
import ru.utp.servise.data.RepairDeliveryChecklist
import ru.utp.servise.data.RepairIntakeChecklist
import ru.utp.servise.data.RepairOrder
import ru.utp.servise.data.statusLabel

private data class ChecklistField<T>(
    val label: String,
    val yesLabel: String,
    val noLabel: String,
    val value: (T) -> Boolean?,
    val update: (T, Boolean?) -> T,
)

private val intakeChecklistFields = listOf(
    ChecklistField<RepairIntakeChecklist>("Устройство включается", "Да", "Нет", { it.devicePowersOn }, { checklist, value -> checklist.copy(devicePowersOn = value) }),
    ChecklistField("Повреждения экрана", "Есть", "Нет", { it.screenDamage }, { checklist, value -> checklist.copy(screenDamage = value) }),
    ChecklistField("Повреждения корпуса", "Есть", "Нет", { it.caseDamage }, { checklist, value -> checklist.copy(caseDamage = value) }),
    ChecklistField("Следы влаги или окисления", "Есть", "Нет", { it.moistureSigns }, { checklist, value -> checklist.copy(moistureSigns = value) }),
    ChecklistField("Зарядное устройство", "Передано", "Не передано", { it.chargerIncluded }, { checklist, value -> checklist.copy(chargerIncluded = value) }),
    ChecklistField("Кабель питания", "Передан", "Не передан", { it.powerCableIncluded }, { checklist, value -> checklist.copy(powerCableIncluded = value) }),
    ChecklistField("Сумка или чехол", "Переданы", "Не переданы", { it.carryingCaseIncluded }, { checklist, value -> checklist.copy(carryingCaseIncluded = value) }),
    ChecklistField("Другие аксессуары", "Переданы", "Не переданы", { it.otherAccessoriesIncluded }, { checklist, value -> checklist.copy(otherAccessoriesIncluded = value) }),
)

private val deliveryChecklistFields = listOf(
    ChecklistField<RepairDeliveryChecklist>("Устройство включается", "Да", "Нет", { it.devicePowersOn }, { checklist, value -> checklist.copy(devicePowersOn = value) }),
    ChecklistField("Основные функции проверены", "Да", "Нет", { it.basicFunctionsChecked }, { checklist, value -> checklist.copy(basicFunctionsChecked = value) }),
    ChecklistField("Комплектность сверена с актом приёма", "Да", "Нет", { it.accessoriesMatched }, { checklist, value -> checklist.copy(accessoriesMatched = value) }),
    ChecklistField("Внешнее состояние проверено", "Да", "Нет", { it.appearanceReviewed }, { checklist, value -> checklist.copy(appearanceReviewed = value) }),
    ChecklistField("Гарантийный талон выдан", "Да", "Нет", { it.warrantyCardIssued }, { checklist, value -> checklist.copy(warrantyCardIssued = value) }),
)

private fun Boolean?.checklistMark(): String = when (this) {
    true -> "[x] Да   [ ] Нет"
    false -> "[ ] Да   [x] Нет"
    null -> "[ ] Да   [ ] Нет — не отмечено"
}

@Composable
internal fun OrderPaperworkDialog(
    order: RepairOrder,
    role: String,
    currentUserId: String,
    token: String,
    runAction: RunAction,
    isAdminAssistant: Boolean = false,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val intake = order.intake
    val includeIntakeAct =
        !(order.visitScenarioVersion > 0 && order.repairLocation == "CUSTOMER_ADDRESS")
    val canEdit =
        (role == "ADMIN" && !isAdminAssistant && order.status == "REQUESTED") ||
            (role == "TECHNICIAN" &&
                order.technicianId == currentUserId &&
                order.status in listOf("ASSIGNED", "IN_PROGRESS"))
    var serial by remember(order.id) { mutableStateOf(intake?.serialNumber.orEmpty()) }
    var intakeChecklist by remember(order.id) {
        mutableStateOf(intake?.checklist ?: RepairIntakeChecklist())
    }
    var completionChecklist by remember(order.id) {
        mutableStateOf(order.items.map { item ->
            order.completionChecklist.firstOrNull { it.orderItemId == item.id }
                ?: RepairCompletionChecklistItem(item.id, null)
        })
    }
    var deliveryChecklist by remember(order.id) {
        mutableStateOf(order.deliveryChecklist ?: RepairDeliveryChecklist())
    }
    val isAssignedTechnician = role == "TECHNICIAN" && order.technicianId == currentUserId
    val canEditReport = ((role == "ADMIN" && !isAdminAssistant) || isAssignedTechnician) &&
        order.status in listOf("ASSIGNED", "IN_PROGRESS", "READY_FOR_PICKUP")
    val canEditDelivery = ((role == "ADMIN" && !isAdminAssistant) || isAssignedTechnician) &&
        order.status == "READY_FOR_PICKUP"
    val intakeComplete = listOf(
        intakeChecklist.devicePowersOn,
        intakeChecklist.screenDamage,
        intakeChecklist.caseDamage,
        intakeChecklist.moistureSigns,
        intakeChecklist.chargerIncluded,
        intakeChecklist.powerCableIncluded,
        intakeChecklist.carryingCaseIncluded,
        intakeChecklist.otherAccessoriesIncluded,
    ).all { it != null }
    val reportComplete = completionChecklist.isNotEmpty() && completionChecklist.all { it.completed != null }
    val deliveryComplete = listOf(
        deliveryChecklist.devicePowersOn,
        deliveryChecklist.basicFunctionsChecked,
        deliveryChecklist.accessoriesMatched,
        deliveryChecklist.appearanceReviewed,
        deliveryChecklist.warrantyCardIssued,
    ).all { it != null }
    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri != null) {
            runAction({
                val pdfSections = buildList {
                    if (includeIntakeAct) {
                        add(
                            OrderPaperworkPdfSection(
                                "Акт приёма устройства",
                                listOf(
                                    "Клиент: ${order.customerName}",
                                    "Устройство: ${order.deviceType}",
                                    "Дата приёма: ${order.createdAt.take(10)}",
                                    "Серийный номер: ${serial.ifBlank { "—" }}",
                                    "Заявленная неисправность: ${order.problem}",
                                ) + intakeChecklistFields.map { field ->
                                    "${field.label}: ${field.value(intakeChecklist).checklistMark()}"
                                } + listOf(
                                    "Подпись клиента: ____________________    Представитель сервиса: ____________________",
                                ),
                            ),
                        )
                    }
                    add(
                        OrderPaperworkPdfSection(
                            "Заказ-наряд",
                            listOf(
                                "Клиент: ${order.customerName}",
                                "Устройство: ${order.deviceType} · ${order.status.statusLabel()}",
                                "Дата заявки: ${order.createdAt.take(10)}",
                                "Неисправность: ${order.problem}",
                                "Адрес: ${order.address.ifBlank { "—" }}",
                            ) + order.items.map { item ->
                                "${item.name} · ${item.quantity} шт. × ${item.unitPriceRub} ₽ = " +
                                    "${item.quantity.toLong() * item.unitPriceRub} ₽"
                            } + "Подпись клиента: ____________________    Представитель сервиса: ____________________",
                        ),
                    )
                    add(
                        OrderPaperworkPdfSection(
                            "Отчёт о ремонте",
                            listOf("Клиент: ${order.customerName}", "Устройство: ${order.deviceType}") +
                                order.items.map { item ->
                                    val completed = completionChecklist
                                        .firstOrNull { it.orderItemId == item.id }?.completed
                                    "${item.name} × ${item.quantity}: ${completed.checklistMark()}"
                                } + "Подпись мастера: ____________________    Подпись клиента: ____________________",
                        ),
                    )
                    add(
                        OrderPaperworkPdfSection(
                            "Проверка перед выдачей",
                            deliveryChecklistFields.map { field ->
                                "${field.label}: ${field.value(deliveryChecklist).checklistMark()}"
                            } + "Подпись представителя сервиса: ____________________    Подпись клиента: ____________________",
                        ),
                    )
                    val warranty = order.warranty
                    if (warranty != null) {
                        add(
                            OrderPaperworkPdfSection(
                                "Гарантийный талон ${warranty.warrantyNumber}",
                                listOf(
                                    "Клиент: ${warranty.customerName}",
                                    "Устройство: ${warranty.deviceType}",
                                    "Выполненные работы: ${warranty.repairSummary}",
                                    "Срок гарантии: ${warranty.warrantyDays.warrantyDaysLabel()}",
                                    "Выдан: ${warranty.issuedAt.take(10)}",
                                    "Действует до: ${warranty.expiresAt.take(10)}",
                                    "Условия гарантии:",
                                    warranty.terms,
                                ),
                            ),
                        )
                    } else {
                        add(
                            OrderPaperworkPdfSection(
                                "Гарантийный талон",
                                listOf("Будет сформирован после закрытия и выдачи заказа."),
                            ),
                        )
                    }
                }
                saveOrderPaperworkPdf(context, uri, order.serviceNumber, pdfSections)
                true
            }) { Toast.makeText(context, "PDF сохранён.", Toast.LENGTH_SHORT).show() }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Документы · ${order.serviceNumber}") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                OutlinedButton(
                    onClick = { pdfLauncher.launch("Документы_${order.serviceNumber}.pdf") },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (includeIntakeAct) "Сохранить акт приёма, заказ-наряд и гарантийный талон в PDF"
                        else "Сохранить заказ-наряд и гарантийный талон в PDF",
                    )
                }
                if (order.warranty == null) {
                    Text(
                        "Гарантийный талон будет включён после закрытия заказа.",
                        fontSize = 12.sp,
                        color = UtpMuted,
                    )
                }
                if (includeIntakeAct) {
                    Text("Акт приёма-передачи", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = UtpBlue)
                    Text("Отметьте по каждой строке один вариант. Фотографии и свободные заметки не используются.", fontSize = 11.sp, color = UtpMuted)
                    intakeChecklistFields.forEach { field ->
                        RepairChecklistChoiceRow(
                            label = field.label,
                            value = field.value(intakeChecklist),
                            yesLabel = field.yesLabel,
                            noLabel = field.noLabel,
                            enabled = canEdit,
                            onChange = { value -> intakeChecklist = field.update(intakeChecklist, value) },
                        )
                    }
                    if (canEdit) {
                        OutlinedTextField(
                            serial,
                            { serial = it },
                            label = { Text("Серийный номер") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        )
                        Button(
                            onClick = {
                                runAction({
                                    ApiClient.saveOrderIntakeChecklist(
                                        token,
                                        order.id,
                                        serial,
                                        intakeChecklist,
                                    )
                                }) { onDismiss() }
                            },
                            enabled = intakeComplete,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Сохранить акт приёма") }
                    } else {
                        Text("Серийный номер: ${intake?.serialNumber ?: "—"}", color = UtpMuted)
                    }
                }

                Spacer(Modifier.height(4.dp))
                Text("Заказ-наряд", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = UtpBlue)
                Text("${order.deviceType} · ${order.status.statusLabel()}", color = UtpInk)
                Text("Описание: ${order.problem}", color = UtpMuted)
                order.items.forEach { item ->
                    Text(
                        "• ${item.name} × ${item.quantity} · ${item.quantity.toLong() * item.unitPriceRub} ₽",
                        color = UtpMuted,
                        fontSize = 12.sp,
                    )
                }
                Text("Клиент: ${order.customerName}", color = UtpMuted, fontSize = 12.sp)

                Text("Отчёт о ремонте", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = UtpBlue)
                if (order.items.isEmpty()) {
                    Text("Сначала добавьте работы или материалы в заявку.", color = UtpMuted, fontSize = 12.sp)
                } else {
                    order.items.forEachIndexed { index, item ->
                        val checklistItem = completionChecklist.getOrNull(index)
                        RepairChecklistChoiceRow(
                            label = "${item.name} · ${item.quantity} шт.",
                            value = checklistItem?.completed,
                            yesLabel = "Сделано",
                            noLabel = "Не сделано",
                            enabled = canEditReport,
                            onChange = { value ->
                                if (checklistItem != null) {
                                    completionChecklist = completionChecklist.toMutableList().also {
                                        it[index] = checklistItem.copy(completed = value)
                                    }
                                }
                            },
                        )
                    }
                    if (canEditReport) {
                        Button(
                            onClick = {
                                runAction({ ApiClient.saveRepairCompletionChecklist(token, order.id, completionChecklist) }) {
                                    Toast.makeText(context, "Отчёт о ремонте сохранён.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = reportComplete,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Сохранить отчёт о ремонте") }
                    }
                }

                if (order.status == "READY_FOR_PICKUP") {
                    Text("Проверка перед выдачей", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = UtpBlue)
                    deliveryChecklistFields.forEach { field ->
                        RepairChecklistChoiceRow(
                            label = field.label,
                            value = field.value(deliveryChecklist),
                            yesLabel = field.yesLabel,
                            noLabel = field.noLabel,
                            enabled = canEditDelivery,
                            onChange = { value -> deliveryChecklist = field.update(deliveryChecklist, value) },
                        )
                    }
                    if (canEditDelivery) {
                        Button(
                            onClick = {
                                runAction({ ApiClient.saveRepairDeliveryChecklist(token, order.id, deliveryChecklist) }) {
                                    Toast.makeText(context, "Чек-лист выдачи сохранён.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = deliveryComplete,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Сохранить чек-лист выдачи") }
                    }
                }

                order.warranty?.let { warranty ->
                    Text(
                        "Гарантийный талон · ${warranty.warrantyNumber}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = UtpBlue,
                    )
                    Text("Клиент: ${warranty.customerName} · ${warranty.deviceType}", color = UtpInk)
                    Text("Работы: ${warranty.repairSummary}", color = UtpMuted)
                    Text(
                        "Срок: ${warranty.warrantyDays.warrantyDaysLabel()} · до ${warranty.expiresAt.take(10)}",
                        color = UtpMuted,
                    )
                    Text("Выдан: ${warranty.issuedAt.take(10)}", color = UtpMuted)
                    Text("Условия: ${warranty.terms}", color = UtpMuted)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

private fun Int.warrantyDaysLabel(): String =
    if (this == 365 || this == 366) "1 год" else "$this дней"
