package ru.utp.servise.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.utp.servise.data.ShopProduct

private fun productAvailability(availability: String): String = when (availability) {
    "IN_STOCK" -> "Есть в наличии"
    "OUT_OF_STOCK" -> "Нет в наличии"
    else -> "Наличие уточнит администратор"
}

@Composable
internal fun ShopTabButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    if (selected) {
        Button(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(12.dp)) {
            Text(label, fontSize = 11.sp, maxLines = 1)
        }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(12.dp)) {
            Text(label, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
internal fun CustomerShopProductCard(
    product: ShopProduct,
    token: String,
    quantity: Int,
    onAdd: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (product.imageObjectIds.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    product.imageObjectIds.take(3).forEachIndexed { index, objectId ->
                        RemoteProjectImage(
                            objectId = objectId,
                            token = token,
                            modifier = Modifier.size(64.dp),
                            contentDescription = "Фото ${index + 1}: ${product.name}",
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("📦", fontSize = 28.sp, modifier = Modifier.padding(end = 12.dp))
                Column(Modifier.weight(1f)) {
                    Text(product.name, fontWeight = FontWeight.SemiBold, color = UtpInk)
                    Text(
                        formatShopCurrency(product.unitPriceRub),
                        fontSize = 13.sp,
                        color = UtpMuted,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                    Text(
                        text = productAvailability(product.availability),
                        fontSize = 11.sp,
                        color = when (product.availability) {
                            "OUT_OF_STOCK" -> androidx.compose.material3.MaterialTheme.colorScheme.error
                            "IN_STOCK" -> UtpBlue
                            else -> UtpMuted
                        },
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
                if (product.availability == "OUT_OF_STOCK") {
                    Text("Нет в наличии", fontSize = 11.sp, color = UtpMuted)
                } else {
                    Button(onClick = onAdd, shape = RoundedCornerShape(12.dp)) {
                        Text(if (quantity > 0) "В корзине: $quantity" else "В корзину")
                    }
                }
            }
            product.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, fontSize = 12.sp, lineHeight = 18.sp, color = UtpMuted)
            }
            TextButton(onClick = onOpenDetails, modifier = Modifier.align(Alignment.Start)) {
                Text("Подробнее о товаре")
            }
        }
    }
}
