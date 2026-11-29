package ru.utp.servise.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import ru.utp.servise.data.CatalogItem
import ru.utp.servise.data.RepairEstimate
import ru.utp.servise.data.RepairEstimateDraftItem
import ru.utp.servise.data.RepairOrder
import java.time.Duration
import java.time.Instant

private data class DraftLine(val catalogItem: CatalogItem, var quantity: String = "1")

private fun estimateStatusLabel(status: String): String = when (status) {
    "PENDING" -> "Ожидает ответа клиента"
    "APPROVED" -> "Подтверждена"
    "DECLINED" -> "Отклонена"
    else -> "Заменена новой версией"
}

private fun estimateKindLabel(kind: String): String =
    if (kind == "ADDITIONAL") "Дополнительные работы" else "Первоначальная смета"

private fun estimateCallOutcomeLabel(outcome: String): String = when (outcome) {
    "APPROVED" -> "согласовано по телефону"
    "DECLINED" -> "клиент отказался"
    "NO_ANSWER" -> "клиент не ответил, ремонт на паузе"
    "CALLBACK_LATER" -> "нужен повторный звонок, ремонт на паузе"
    else -> outcome
}

private fun itemTypeLabel(type: String): String = when (type) {
    "SERVICE" -> "Работа"
    "SPARE_PART" -> "Запчасть"
    else -> "Товар"
}

@Composable
internal fun RepairEstimateSection(
    order: RepairOrder,
    role: String,
    token: String,
    catalogItems: List<CatalogItem>,
    currentUserId: String,
    runAction: RunAction,
    isAdminAssistant: Boolean = false,
) {
    val latest = order.estimates.lastOrNull()
    val context = LocalContext.current
    val isAssignedTechnician =
        role == "TECHNICIAN" && order.technicianId == currentUserId
    val isFullAdmin = role == "ADMIN" && !isAdminAssistant
    val canCompose = isAssignedTechnician &&
        order.status in listOf("ASSIGNED", "IN_PROGRESS") &&
        latest?.status != "PENDING"
    val canReviewByPhone = (isAssignedTechnician || isFullAdmin) &&
        latest?.status == "PENDING" &&
        order.status in listOf("ASSIGNED", "IN_PROGRESS")
    val customerCanRespond = role == "CUSTOMER" && latest?.status == "PENDING"
    val isVisible = canCompose || role == "CUSTOMER" || order.estimates.isNotEmpty()
    var showComposer by remember(order.id) { mutableStateOf(false) }
    var responseNote by remember(order.id) { mutableStateOf("") }
    var phoneConsentConfirmed by remember(order.id, latest?.id) { mutableStateOf(false) }
    val adminCallReminderDue = latest?.let { estimate ->
        runCatching {
            Duration.between(Instant.parse(estimate.submittedAt), Instant.now()).toMinutes() >= 60
        }.getOrDefault(false)
    } == true

    if (!isVisible) return

    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f)),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("СМЕТА И ПРОВЕРКА", fontSize = 10.sp, color = UtpBlue, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
            Text("Стоимость ремонта", fontSize = 15.sp, color = UtpInk, fontWeight = FontWeight.SemiBold)
            Text(
                "Назначенный мастер звонит клиенту, согласует смету и фиксирует его ответ. Дополнительные фактические работы мастер оформляет отдельным актом.",
                fontSize = 11.sp,
                color = UtpMuted,
                lineHeight = 16.sp,
            )

            if (order.estimates.isEmpty()) {
                Text("Смета пока не отправлена.", fontSize = 12.sp, color = UtpMuted)
            } else {
                order.estimates.asReversed().forEach { estimate ->
                    EstimateHistoryCard(estimate)
                }
            }

            if (latest?.status == "PENDING") {
                Text(
                    "Пока клиент не ответит, ремонт остаётся на паузе. Через час администратору придёт напоминание связаться с клиентом.",
                    fontSize = 12.sp,
                    color = UtpMuted,
                )
                if (customerCanRespond) {
                    Text("Проверьте состав и стоимость работ, затем выберите ответ.", fontSize = 12.sp, color = UtpInk)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                runAction({
                                    ApiClient.reviewRepairEstimate(
                                        token, order.id, latest.id, "APPROVED", null, "CUSTOMER_PORTAL",
                                    )
                                }) {}
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Согласен") }
                        OutlinedButton(
                            onClick = {
                                runAction({
                                    ApiClient.reviewRepairEstimate(
                                        token, order.id, latest.id, "DECLINED", null, "CUSTOMER_PORTAL",
                                    )
                                }) {}
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Отказаться") }
                    }
                }
                if (canReviewByPhone && (isAssignedTechnician || adminCallReminderDue)) {
                    if (isFullAdmin && adminCallReminderDue) {
                        val phone = order.contactPhone ?: order.customerPhoneNumber
                        if (!phone.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null)))
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Позвонить клиенту · $phone") }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = phoneConsentConfirmed,
                            onCheckedChange = { phoneConsentConfirmed = it },
                        )
                        Text(
                            "Я связался с клиентом и точно зафиксировал его ответ",
                            modifier = Modifier.weight(1f),
                            fontSize = 11.sp,
                            color = UtpInk,
                        )
                    }
                    OutlinedTextField(
                        value = responseNote,
                        onValueChange = { responseNote = it.take(500) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Комментарий к решению (необязательно)") },
                        minLines = 2,
                        maxLines = 4,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = phoneConsentConfirmed,
                            onClick = {
                                runAction(
                                    {
                                        ApiClient.reviewRepairEstimate(
                                            token, order.id, latest.id, "APPROVED", responseNote.ifBlank { null },
                                        )
                                    },
                                ) {
                                    responseNote = ""
                                    phoneConsentConfirmed = false
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Подтвердить смету") }
                        OutlinedButton(
                            enabled = phoneConsentConfirmed,
                            onClick = {
                                runAction(
                                    {
                                        ApiClient.reviewRepairEstimate(
                                            token, order.id, latest.id, "DECLINED", responseNote.ifBlank { null },
                                        )
                                    },
                                ) {
                                    responseNote = ""
                                    phoneConsentConfirmed = false
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Клиент отказался") }
                    }
                    if (isFullAdmin && adminCallReminderDue) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    runAction({
                                        ApiClient.reviewRepairEstimate(
                                            token, order.id, latest.id, "NO_ANSWER", responseNote.ifBlank { null },
                                        )
                                    }) { responseNote = "" }
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("Не ответил · пауза") }
                            OutlinedButton(
                                onClick = {
                                    runAction({
                                        ApiClient.reviewRepairEstimate(
                                            token, order.id, latest.id, "CALLBACK_LATER", responseNote.ifBlank { null },
                                        )
                                    }) { responseNote = "" }
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("Перезвонить позже") }
                        }
                    }
                } else if (isFullAdmin && !adminCallReminderDue) {
                    Text("Если клиент не ответит в течение часа, здесь появятся действия для звонка.", fontSize = 11.sp, color = UtpMuted)
                }
            }

            if (canCompose) {
                Button(
                    onClick = { showComposer = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (order.status == "IN_PROGRESS") "Подготовить дополнительную смету"
                        else "Подготовить первоначальную смету",
                    )
                }
            }
        }
    }

    if (showComposer) {
        RepairEstimateComposerDialog(
            catalogItems = catalogItems.filter { item ->
                item.active && (item.type == "PRODUCT" || order.deviceType in item.deviceTypes)
            },
            onDismiss = { showComposer = false },
            onSubmit = { diagnosis, lines ->
                runAction(
                    { ApiClient.submitRepairEstimate(token, order.id, diagnosis, lines) },
                ) { showComposer = false }
            },
        )
    }
}

@Composable
private fun EstimateHistoryCard(estimate: RepairEstimate) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(androidx.compose.material3.MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${estimateKindLabel(estimate.kind)} · №${estimate.version}",
                modifier = Modifier.weight(1f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = UtpInk,
            )
            Text(estimateStatusLabel(estimate.status), fontSize = 10.sp, color = UtpBlue)
        }
        Text(estimate.diagnosis, fontSize = 11.sp, lineHeight = 16.sp, color = UtpMuted)
        estimate.itemsSnapshot.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.name, fontSize = 11.sp, color = UtpInk)
                    Text(
                        "${itemTypeLabel(item.type)} · ${item.quantity} × ${item.unitPriceRub} ₽",
                        fontSize = 10.sp,
                        color = UtpMuted,
                    )
                }
                Text("${item.quantity.toLong() * item.unitPriceRub} ₽", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = UtpInk)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(estimate.createdByName.orEmpty(), modifier = Modifier.weight(1f), fontSize = 10.sp, color = UtpMuted)
            Text("Итого: ${estimate.totalRub} ₽", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = UtpBlue)
        }
        estimate.customerResponseNote?.let {
            Text("Комментарий к решению: $it", fontSize = 10.sp, color = UtpMuted)
        }
        estimate.callHistory.forEach { entry ->
            Text(
                "${entry.actorName}: ${estimateCallOutcomeLabel(entry.outcome)} · ${entry.createdAt.take(16).replace('T', ' ')}",
                fontSize = 10.sp,
                color = UtpMuted,
            )
            entry.note?.takeIf(String::isNotBlank)?.let {
                Text("Комментарий: $it", fontSize = 10.sp, color = UtpMuted)
            }
        }
    }
}

@Composable
private fun RepairEstimateComposerDialog(
    catalogItems: List<CatalogItem>,
    onDismiss: () -> Unit,
    onSubmit: (String, List<RepairEstimateDraftItem>) -> Unit,
) {
    var diagnosis by remember { mutableStateOf("") }
    val lines = remember { mutableStateListOf<DraftLine>() }
    var showCatalog by remember { mutableStateOf(false) }
    var validation by remember { mutableStateOf<String?>(null) }
    val selectableItems = catalogItems.filter { item ->
        item.type == "SERVICE" || item.stockQuantity == null || item.stockQuantity > 0
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Подготовить смету для клиента") },
        text = {
            ScrollableDialogContent {
                OutlinedTextField(
                    value = diagnosis,
                    onValueChange = { diagnosis = it.take(2000) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Результат диагностики") },
                    minLines = 3,
                    maxLines = 5,
                )
                Text("Работы и запчасти", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    itemsIndexed(lines) { index, line ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .padding(9.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text("${itemTypeLabel(line.catalogItem.type)} · ${line.catalogItem.name}", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${line.catalogItem.unitPriceRub} ₽ · остаток ${line.catalogItem.stockQuantity?.toString() ?: "не учитывается"}", modifier = Modifier.weight(1f), fontSize = 10.sp, color = UtpMuted)
                                OutlinedTextField(
                                    value = line.quantity,
                                    onValueChange = { value -> lines[index] = line.copy(quantity = value.filter(Char::isDigit).take(2)) },
                                    modifier = Modifier.weight(0.45f),
                                    label = { Text("Кол-во") },
                                    singleLine = true,
                                )
                                TextButton(onClick = { lines.removeAt(index) }) { Text("Убрать") }
                            }
                        }
                    }
                }
                OutlinedButton(
                    onClick = { showCatalog = true },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = selectableItems.any { candidate -> lines.none { it.catalogItem.id == candidate.id } },
                ) { Text("Добавить позицию из каталога") }
                DropdownMenu(expanded = showCatalog, onDismissRequest = { showCatalog = false }) {
                    selectableItems.filter { candidate -> lines.none { it.catalogItem.id == candidate.id } }.forEach { item ->
                        DropdownMenuItem(
                            text = { Text("${itemTypeLabel(item.type)} · ${item.name} · ${item.unitPriceRub} ₽", fontSize = 12.sp) },
                            onClick = {
                                lines.add(DraftLine(item))
                                showCatalog = false
                                validation = null
                            },
                        )
                    }
                }
                validation?.let { Text(it, color = androidx.compose.material3.MaterialTheme.colorScheme.error, fontSize = 11.sp) }
                Text("Цена берётся из каталога. Запчасти спишутся со склада после того, как мастер запишет телефонное согласие клиента.", fontSize = 10.sp, lineHeight = 15.sp, color = UtpMuted)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (diagnosis.trim().length < 3 || lines.isEmpty() || lines.any { it.quantity.toIntOrNull() !in 1..99 }) {
                        validation = "Заполните диагностику, добавьте позицию и укажите количество от 1 до 99."
                    } else {
                        onSubmit(
                            diagnosis.trim(),
                            lines.map { RepairEstimateDraftItem(it.catalogItem.id, it.quantity.toInt()) },
                        )
                    }
                },
            ) { Text("Сохранить смету для звонка") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
