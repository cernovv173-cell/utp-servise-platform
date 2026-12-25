package ru.utp.webuchet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.utp.webuchet.data.RegionalWebsiteCheckResult
import ru.utp.webuchet.data.RegionalWebsiteCheckState
import ru.utp.webuchet.data.RegionalWebsiteRegion
import ru.utp.webuchet.data.SamuraiSyncClient
import ru.utp.webuchet.data.SamuraiSyncTokenStore
import ru.utp.webuchet.data.WorkProject
import ru.utp.webuchet.data.WebsiteMonitorStateStore
import ru.utp.webuchet.data.formatWebsiteMonitorResult
import ru.utp.webuchet.data.normalizeWebsite
import ru.utp.webuchet.data.regionalWebsiteOrigin
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val MonitorInk get() = SamuraiThemeRuntime.palette.ink
private val MonitorMuted get() = SamuraiThemeRuntime.palette.muted
private val MonitorTeal get() = SamuraiThemeRuntime.palette.primary

@Composable
internal fun ProjectWebsiteMonitorCard(
    project: WorkProject,
    onToggle: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { WebsiteMonitorStateStore(context) }
    val tokenStore = remember(context) { SamuraiSyncTokenStore(context) }
    var result by remember(project.id) { mutableStateOf(store.read(project.id)) }
    var regionalConsent by remember(context) {
        mutableStateOf(tokenStore.hasRegionalWebsiteCheckConsent())
    }
    var selectedRegions by remember(project.id) {
        mutableStateOf(RegionalWebsiteRegion.entries.toSet())
    }
    var regionalResults by remember(project.id) {
        mutableStateOf<List<RegionalWebsiteCheckResult>>(emptyList())
    }
    var regionalError by remember(project.id) { mutableStateOf<String?>(null) }
    var regionalBusy by remember(project.id) { mutableStateOf(false) }
    var showRegionalConsent by remember(project.id) { mutableStateOf(false) }
    val canMonitor = normalizeWebsite(project.website)?.isNotBlank() == true
    val regionalOrigin = regionalWebsiteOrigin(project.website)

    LaunchedEffect(project.id, project.websiteMonitoringEnabled) {
        while (isActive) {
            result = store.read(project.id)
            delay(2_000L)
        }
    }

    fun performRegionalCheck() {
        val activeToken = tokenStore.readToken()
        if (activeToken.isNullOrBlank()) {
            regionalError = "Сначала подключите телефон одноразовым кодом в разделе «Копия и синхронизация»."
            return
        }
        val origin = regionalOrigin
        if (origin == null) {
            regionalError = "Для региональной проверки укажите обычный адрес сайта без нестандартного порта."
            return
        }
        val regions = selectedRegions
        if (regions.isEmpty()) {
            regionalError = "Выберите хотя бы один регион."
            return
        }
        regionalBusy = true
        regionalError = null
        regionalResults = emptyList()
        scope.launch {
            try {
                regionalResults = withContext(Dispatchers.IO) {
                    SamuraiSyncClient.checkWebsiteInRegions(activeToken, origin, regions)
                }
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                regionalError = failure.message ?: "Региональная проверка не выполнена. Попробуйте позже."
            } finally {
                regionalBusy = false
            }
        }
    }

    fun requestRegionalCheck() {
        regionalError = null
        if (tokenStore.readToken().isNullOrBlank()) {
            regionalError = "Сначала подключите телефон одноразовым кодом в разделе «Копия и синхронизация»."
            return
        }
        if (regionalOrigin == null) {
            regionalError = "Для региональной проверки укажите обычный адрес сайта без нестандартного порта."
            return
        }
        if (selectedRegions.isEmpty()) {
            regionalError = "Выберите хотя бы один регион."
            return
        }
        regionalConsent = tokenStore.hasRegionalWebsiteCheckConsent()
        if (regionalConsent) performRegionalCheck() else showRegionalConsent = true
    }

    Card(colors = CardDefaults.cardColors(containerColor = SamuraiThemeRuntime.palette.surface), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Доступность сайта и SSL", color = MonitorInk, fontWeight = FontWeight.SemiBold)
                }
                Switch(
                    checked = project.websiteMonitoringEnabled,
                    enabled = canMonitor && (project.status.isActive || project.websiteMonitoringEnabled),
                    onCheckedChange = onToggle,
                )
            }
            if (!canMonitor) {
                Text("Адрес сайта не указан", color = MonitorMuted, style = MaterialTheme.typography.bodySmall)
            } else if (!project.status.isActive && project.websiteMonitoringEnabled) {
                Text("Приостановлено", color = MonitorMuted, style = MaterialTheme.typography.bodySmall)
            } else if (result == null) {
                Text(if (project.websiteMonitoringEnabled) "Ожидается первая проверка…" else "Выключено", color = MonitorMuted, style = MaterialTheme.typography.bodySmall)
            } else {
                Text(
                    formatWebsiteMonitorResult(result!!),
                    color = if (result!!.reachable) MonitorTeal else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (project.websiteMonitoringEnabled && project.status.isActive) {
                OutlinedButton(onClick = onCheckNow, modifier = Modifier.fillMaxWidth()) { Text("Проверить сейчас — с телефона") }
            }

            Text("Региональная проверка · вручную", color = MonitorInk, fontWeight = FontWeight.SemiBold)
            Text(
                "Выберите точки проверки. Это VPS в дата-центрах, а не домашние или мобильные сети.",
                color = MonitorMuted,
                style = MaterialTheme.typography.bodySmall,
            )
            RegionalWebsiteRegion.entries.chunked(2).forEach { rowRegions ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowRegions.forEach { region ->
                        FilterChip(
                            selected = region in selectedRegions,
                            enabled = !regionalBusy,
                            onClick = {
                                selectedRegions = selectedRegions.toMutableSet().apply {
                                    if (region in this) remove(region) else add(region)
                                }
                            },
                            label = { Text(region.label) },
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = ::requestRegionalCheck,
                enabled = !regionalBusy && regionalOrigin != null && selectedRegions.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (regionalBusy) "Проверяем выбранные регионы…" else "Проверить в выбранных регионах")
            }
            Text(
                "Передаётся только origin сайта — без пути и параметров. Приложение не сохраняет историю проверок; инфраструктурные провайдеры могут вести свои технические журналы.",
                color = MonitorMuted,
                style = MaterialTheme.typography.bodySmall,
            )
            regionalError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            regionalResults.forEach { RegionalWebsiteResultRow(it) }
        }
    }

    if (showRegionalConsent) {
        AlertDialog(
            onDismissRequest = { showRegionalConsent = false },
            title = { Text("Разрешить региональную проверку?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Будет отправлен только адрес origin: ${regionalOrigin.orEmpty()}. Путь, параметры, имя проекта и данные клиента не передаются.")
                    Text("Origin и выбранные страны проходят через API и сетевой прокси к выбранным VPS. Их владельцы и хостинг-провайдеры могут видеть домен и сетевые метаданные.")
                    Text("Содержимое страницы не сохраняется приложением проверки. API и узлы не записывают историю результатов в базу или файлы. Но сетевой прокси, инфраструктура API, VPS и хостинг-провайдеры могут обрабатывать или хранить технические журналы по своим правилам. Результат остаётся в памяти этого экрана до его закрытия.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    tokenStore.grantRegionalWebsiteCheckConsent()
                    regionalConsent = true
                    showRegionalConsent = false
                    performRegionalCheck()
                }) { Text("Разрешить и проверить") }
            },
            dismissButton = {
                TextButton(onClick = { showRegionalConsent = false }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun RegionalWebsiteResultRow(result: RegionalWebsiteCheckResult) {
    val status = when (result.state) {
        RegionalWebsiteCheckState.NOT_CONFIGURED -> "точка не настроена"
        RegionalWebsiteCheckState.UNAVAILABLE -> "узел проверки недоступен"
        RegionalWebsiteCheckState.CHECKED -> if (result.reachable == true) "доступен" else "не отвечает"
    }
    val color = when {
        result.state != RegionalWebsiteCheckState.CHECKED -> MonitorMuted
        result.reachable == true -> MonitorTeal
        else -> MaterialTheme.colorScheme.error
    }
    Text("${result.region.label}: $status", color = color, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    if (result.state == RegionalWebsiteCheckState.CHECKED) {
        val details = buildList {
            result.httpStatus?.let { add("HTTP $it") }
            result.latencyMs?.let { add("$it мс") }
            if (result.tlsValid == true) {
                val expiry = result.tlsExpiresAt?.let {
                    SimpleDateFormat("d MMM yyyy", Locale.forLanguageTag("ru-RU")).format(Date(it))
                }
                add(if (expiry == null) "SSL действителен" else "SSL до $expiry")
            } else if (result.tlsValid == false || result.errorCode == "tls_error") {
                add("ошибка SSL")
            }
            if (result.errorCode == "dns_error") add("ошибка DNS")
            if (result.errorCode == "network_error") add("сетевая ошибка")
        }.joinToString(" · ")
        if (details.isNotBlank()) {
            Text(details, color = MonitorMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
