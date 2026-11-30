package ru.utp.servise.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.utp.servise.data.ShopOrder

class ShopCustomerOrderStatusTest {
    @Test
    fun `customer sees next action for pickup and courier orders`() {
        assertEquals("Проверяем наличие", customerShopOrderStatus(order()))
        assertEquals(
            "Уточняем условия доставки",
            customerShopOrderStatus(order(deliveryMethod = "COURIER")),
        )
        assertEquals(
            "Ожидает вашего согласия по доставке",
            customerShopOrderStatus(
                order(
                    deliveryMethod = "COURIER",
                    deliveryFeeRub = 350,
                    deliveryWindow = "Завтра после 16:00",
                ),
            ),
        )
        assertEquals(
            "Согласие получено · проверяем наличие",
            customerShopOrderStatus(
                order(deliveryMethod = "COURIER", deliveryOfferAcceptedAt = "2026-11-30T10:00:00Z"),
            ),
        )
    }

    @Test
    fun `confirmed completed and cancelled orders use clear customer labels`() {
        assertEquals("Готов к получению", customerShopOrderStatus(order(status = "CONFIRMED")))
        assertEquals(
            "Доставка подтверждена",
            customerShopOrderStatus(order(status = "CONFIRMED", deliveryMethod = "COURIER")),
        )
        assertEquals("Выдан", customerShopOrderStatus(order(status = "COMPLETED")))
        assertEquals(
            "Доставлен",
            customerShopOrderStatus(order(status = "COMPLETED", deliveryMethod = "COURIER")),
        )
        assertEquals("Отменён", customerShopOrderStatus(order(status = "CANCELLED")))
    }

    private fun order(
        status: String = "PENDING",
        deliveryMethod: String = "PICKUP",
        deliveryFeeRub: Int? = null,
        deliveryWindow: String? = null,
        deliveryOfferAcceptedAt: String? = null,
    ) = ShopOrder(
        id = "order-1",
        status = status,
        customerNote = null,
        totalRub = 100,
        createdAt = "2026-11-30T10:00:00Z",
        confirmedAt = null,
        completedAt = null,
        cancelledAt = null,
        items = emptyList(),
        deliveryMethod = deliveryMethod,
        deliveryFeeRub = deliveryFeeRub,
        deliveryWindow = deliveryWindow,
        deliveryOfferAcceptedAt = deliveryOfferAcceptedAt,
    )
}
