package ru.utp.servise.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.utp.servise.data.CraftItem
import ru.utp.servise.data.ShopProduct

class ShopCatalogItemsTest {
    @Test
    fun `mixed catalog contains products and published handmade items together`() {
        val catalog = combineShopCatalog(
            products = listOf(
                ShopProduct("product-1", "Зарядное устройство", 100, "IN_STOCK"),
                ShopProduct("product-2", "Чехол", 200, "IN_STOCK"),
            ),
            crafts = listOf(
                craft(id = "craft-1", title = "Брелок ручной работы", isPublished = true),
                craft(id = "craft-hidden", title = "Скрытый товар", isPublished = false),
            ),
        )

        assertEquals(
            listOf("Брелок ручной работы", "Зарядное устройство", "Чехол"),
            catalog.map(ShopCatalogEntry::title),
        )
        assertEquals(
            listOf("Craft", "Product", "Product"),
            catalog.map { it::class.simpleName },
        )
    }

    @Test
    fun `legacy crafts destination resolves to the unified catalog`() {
        assertEquals(CustomerShopTab.CATALOG, resolveCustomerShopTab("CRAFTS"))
        assertEquals(CustomerShopTab.CATALOG, resolveCustomerShopTab("PRODUCTS"))
        assertEquals(CustomerShopTab.CART, resolveCustomerShopTab("CART"))
    }

    @Test
    fun `catalog filters by kind availability and description`() {
        val catalog = combineShopCatalog(
            products = listOf(
                ShopProduct("usb", "Зарядка", 200, "IN_STOCK", description = "USB-C адаптер"),
                ShopProduct("out", "Чехол", 300, "OUT_OF_STOCK"),
                ShopProduct("check", "Аккумулятор", 500, "ADMIN_CONFIRMATION_REQUIRED"),
            ),
            crafts = listOf(
                craft(id = "craft", title = "Брелок", isPublished = true, stockQuantity = 2),
            ),
        )

        assertEquals(
            listOf("Зарядка"),
            filterShopCatalog(catalog, ShopCatalogFilters(query = "usb-c")).map(ShopCatalogEntry::title),
        )
        assertEquals(
            listOf("Брелок"),
            filterShopCatalog(
                catalog,
                ShopCatalogFilters(kind = ShopCatalogKindFilter.HANDMADE),
            ).map(ShopCatalogEntry::title),
        )
        assertEquals(
            listOf("Чехол"),
            filterShopCatalog(
                catalog,
                ShopCatalogFilters(availability = ShopCatalogAvailabilityFilter.OUT_OF_STOCK),
            ).map(ShopCatalogEntry::title),
        )
        assertEquals(
            listOf("Аккумулятор"),
            filterShopCatalog(
                catalog,
                ShopCatalogFilters(availability = ShopCatalogAvailabilityFilter.CHECK_REQUIRED),
            ).map(ShopCatalogEntry::title),
        )
    }

    @Test
    fun `catalog sorts by price and keeps alphabetic tie order`() {
        val catalog = combineShopCatalog(
            products = listOf(
                ShopProduct("high", "Чехол", 300, "IN_STOCK"),
                ShopProduct("low", "Кабель", 100, "IN_STOCK"),
            ),
            crafts = listOf(craft(id = "craft", title = "Брелок", isPublished = true, priceRub = 100)),
        )

        assertEquals(
            listOf("Брелок", "Кабель", "Чехол"),
            filterShopCatalog(catalog, ShopCatalogFilters(sort = ShopCatalogSort.PRICE_ASC))
                .map(ShopCatalogEntry::title),
        )
        assertEquals(
            listOf("Чехол", "Брелок", "Кабель"),
            filterShopCatalog(catalog, ShopCatalogFilters(sort = ShopCatalogSort.PRICE_DESC))
                .map(ShopCatalogEntry::title),
        )
    }

    private fun craft(
        id: String,
        title: String,
        isPublished: Boolean,
        stockQuantity: Int = 1,
        priceRub: Int = 300,
    ) = CraftItem(
        id = id,
        title = title,
        description = "Описание",
        priceRub = priceRub,
        stockQuantity = stockQuantity,
        imageObjectId = null,
        isPublished = isPublished,
        customOrderAvailable = false,
    )
}
