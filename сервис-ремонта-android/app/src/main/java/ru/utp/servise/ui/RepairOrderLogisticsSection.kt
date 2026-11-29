package ru.utp.servise.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.utp.servise.data.ApiClient
import ru.utp.servise.data.RepairOrder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val logisticsDateFormatter = DateTimeFormatter.ofPattern(
    "dd.MM.yyyy HH:mm",
    Locale.forLanguageTag("ru-RU"),
)

private fun formatLogisticsDate(value: String?): String = value?.let {
    runCatching { Instant.parse(it).atZone(ZoneId.systemDefault()).format(logisticsDateFormatter) }
        .getOrDefault(it.take(10))
} ?: "не указано"

@Composable
internal fun RepairOrderLogisticsSection(
    order: RepairOrder,
    role: String,
    token: String,
    currentUserId: String,
    runAction: RunAction,
    refresh: () -> Unit,
    isAdminAssistant: Boolean,
    permissions: List<String>,
) {
    val hasRepairAccess = when {
        role == "ADMIN" && !isAdminAssistant -> true
        role == "ADMIN" -> "repairs" in permissions
        role == "TECHNICIAN" -> permissions.isEmpty() || "repairs" in permissions
        else -> "repairs" in permissions
    }
    val canManage = hasRepairAccess &&
        (role == "ADMIN" || currentUserId == order.technicianId)
    val showVisit = order.preferredAt != null && order.status in listOf("ASSIGNED", "IN_PROGRESS")
    val showParts = order.status == "WAITING_FOR_PARTS" || (canManage && order.status == "IN_PROGRESS")
    val showPickup =
        (role == "CUSTOMER" && order.status == "READY_FOR_PICKUP") ||
            order.pickupRequestedAt != null || order.pickupConfirmedAt != null
    if (!showVisit && !showParts && !showPickup) return

    var partsName by remember(order.id, order.partsWaitDescription) {
        mutableStateOf(order.partsWaitDescription.orEmpty())
    }
    var partsEta by remember(order.id, order.partsExpectedAt) { mutableStateOf(order.partsExpectedAt) }
    var visitTime by remember(order.id, order.confirmedAppointmentAt, order.preferredAt) {
        mutableStateOf(order.confirmedAppointmentAt ?: order.preferredAt)
    }
    var pickupTime by remember(order.id, order.pickupConfirmedAt, order.pickupRequestedAt) {
        mutableStateOf(order.pickupConfirmedAt ?: order.pickupRequestedAt)
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = UtpPale),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Запчасти и время визита", fontWeight = FontWeight.SemiBold, color = UtpInk)

            if (showVisit) {
                Text("Желаемое время клиента: ${formatLogisticsDate(order.preferredAt)}", fontSize = 12.sp, color = UtpMuted)
                Text(
                    order.confirmedAppointmentAt?.let { "Подтверждено сервисом: ${formatLogisticsDate(it)}" }
                        ?: "Ожидает подтверждения сервиса",
                    fontSize = 12.sp,
                    color = UtpMuted,
                )
                if (canManage) {
                    ScheduleDateTimeField("Подтвердить или перенести визит", visitTime) { visitTime = it }
                    Button(
                        enabled = visitTime != null,
                        onClick = {
                            visitTime?.let { value ->
                                runAction({ ApiClient.saveRepairAppointment(token, order.id, "VISIT", value) }) { refresh() }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Сохранить время визита") }
                }
            }

            if (showParts) {
                Text(
                    if (order.status == "WAITING_FOR_PARTS") "Ожидается запчасть" else "Запчасть для ремонта",
                    fontWeight = FontWeight.Medium,
                    color = UtpInk,
                )
                if (order.status == "WAITING_FOR_PARTS") {
                    Text(order.partsWaitDescription ?: "Запчасть для ремонта", fontSize = 12.sp, color = UtpMuted)
                    order.partsExpectedAt?.let {
                        Text("Ориентир поступления: ${formatLogisticsDate(it)}", fontSize = 12.sp, color = UtpMuted)
                    }
                }
                if (canManage && order.status == "IN_PROGRESS") {
                    OutlinedTextField(
                        value = partsName,
                        onValueChange = { partsName = it.take(500) },
                        label = { Text("Какая запчасть заказана") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ScheduleDateTimeField("Примерный срок", partsEta) { partsEta = it }
                    Button(
                        enabled = partsName.trim().length >= 2,
                        onClick = {
                            runAction({ ApiClient.setRepairPartsWait(token, order.id, partsName, partsEta) }) { refresh() }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Ожидать запчасть") }
                }
                if (canManage && order.status == "WAITING_FOR_PARTS") {
                    Button(
                        onClick = {
                            runAction({ ApiClient.markRepairPartsReceived(token, order.id) }) { refresh() }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Запчасть поступила — продолжить ремонт") }
                }
            }

            if (showPickup) {
                Text("Получение готовой техники", fontWeight = FontWeight.Medium, color = UtpInk)
                order.pickupRequestedAt?.let {
                    Text("Клиент выбрал: ${formatLogisticsDate(it)}", fontSize = 12.sp, color = UtpMuted)
                }
                order.pickupConfirmedAt?.let {
                    Text("Сервис подтвердил: ${formatLogisticsDate(it)}", fontSize = 12.sp, color = UtpMuted)
                }
                if (order.pickupRequestedAt != null && order.pickupConfirmedAt == null) {
                    Text("Ожидает подтверждения сервиса", fontSize = 12.sp, color = UtpMuted)
                }
                if (role == "CUSTOMER" && order.status == "READY_FOR_PICKUP") {
                    ScheduleDateTimeField("Удобное время получения", pickupTime) { pickupTime = it }
                    Button(
                        enabled = pickupTime != null,
                        onClick = {
                            pickupTime?.let { value ->
                                runAction({ ApiClient.requestRepairPickupAppointment(token, order.id, value) }) { refresh() }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Запросить время получения") }
                }
                if (canManage && order.status == "READY_FOR_PICKUP" && order.pickupRequestedAt != null) {
                    ScheduleDateTimeField("Подтвердить или перенести получение", pickupTime) { pickupTime = it }
                    Button(
                        enabled = pickupTime != null,
                        onClick = {
                            pickupTime?.let { value ->
                                runAction({ ApiClient.saveRepairAppointment(token, order.id, "PICKUP", value) }) { refresh() }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Подтвердить время получения") }
                }
            }
        }
    }
}
