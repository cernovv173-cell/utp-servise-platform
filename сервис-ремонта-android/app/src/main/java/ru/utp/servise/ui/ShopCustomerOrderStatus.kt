package ru.utp.servise.ui

import ru.utp.servise.data.ShopOrder

internal fun customerShopOrderStatus(order: ShopOrder): String = when (order.status) {
    "CANCELLED" -> "Отменён"
    "COMPLETED" -> if (order.deliveryMethod == "COURIER") "Доставлен" else "Выдан"
    "CONFIRMED" -> if (order.deliveryMethod == "COURIER") "Доставка подтверждена" else "Готов к получению"
    else -> when {
        order.deliveryMethod != "COURIER" -> "Проверяем наличие"
        order.deliveryOfferAcceptedAt != null -> "Согласие получено · проверяем наличие"
        order.deliveryFeeRub != null && !order.deliveryWindow.isNullOrBlank() -> "Ожидает вашего согласия по доставке"
        else -> "Уточняем условия доставки"
    }
}
