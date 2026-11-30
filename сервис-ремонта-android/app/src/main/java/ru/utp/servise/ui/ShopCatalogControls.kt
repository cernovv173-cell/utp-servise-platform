package ru.utp.servise.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class ShopFilterChoice(
    val key: String,
    val label: String,
)

@Composable
internal fun ShopCatalogControls(
    filters: ShopCatalogFilters,
    itemCount: Int,
    visibleCount: Int,
    cartCount: Int,
    cartSubtotalLabel: String,
    onFiltersChange: (ShopCatalogFilters) -> Unit,
    onOpenCart: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        OutlinedTextField(
            value = filters.query,
            onValueChange = { onFiltersChange(filters.copy(query = it)) },
            label = { Text("Поиск по названию или описанию") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        ShopFilterGroup(
            title = "Тип",
            options = listOf(
                ShopFilterChoice("ALL", "Всё"),
                ShopFilterChoice("PRODUCTS", "Товары"),
                ShopFilterChoice("HANDMADE", "Ручная работа"),
            ),
            selected = filters.kind.name,
            onSelect = { onFiltersChange(filters.copy(kind = ShopCatalogKindFilter.valueOf(it))) },
        )
        ShopFilterGroup(
            title = "Наличие",
            options = listOf(
                ShopFilterChoice("ALL", "Любое"),
                ShopFilterChoice("IN_STOCK", "В наличии"),
                ShopFilterChoice("OUT_OF_STOCK", "Нет"),
                ShopFilterChoice("CHECK_REQUIRED", "Уточнить"),
            ),
            selected = filters.availability.name,
            onSelect = {
                onFiltersChange(filters.copy(availability = ShopCatalogAvailabilityFilter.valueOf(it)))
            },
        )
        ShopFilterGroup(
            title = "Сортировка",
            options = listOf(
                ShopFilterChoice("NAME", "Название"),
                ShopFilterChoice("PRICE_ASC", "Дешевле"),
                ShopFilterChoice("PRICE_DESC", "Дороже"),
            ),
            selected = filters.sort.name,
            onSelect = { onFiltersChange(filters.copy(sort = ShopCatalogSort.valueOf(it))) },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = onOpenCart, modifier = Modifier.weight(1f)) {
                Text("Корзина · $cartCount · $cartSubtotalLabel", maxLines = 1, fontSize = 12.sp)
            }
        }
        Text(
            text = if (visibleCount == itemCount) "В каталоге $itemCount позиций" else "Показано $visibleCount из $itemCount",
            fontSize = 11.sp,
            color = UtpMuted,
        )
        if (filters != ShopCatalogFilters()) {
            TextButton(onClick = { onFiltersChange(ShopCatalogFilters()) }) {
                Text("Сбросить поиск и фильтры", color = UtpBlue, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ShopFilterGroup(
    title: String,
    options: List<ShopFilterChoice>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = UtpInk)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = selected == option.key,
                    onClick = { onSelect(option.key) },
                    label = { Text(option.label, maxLines = 1, fontSize = 11.sp) },
                )
            }
        }
    }
}
