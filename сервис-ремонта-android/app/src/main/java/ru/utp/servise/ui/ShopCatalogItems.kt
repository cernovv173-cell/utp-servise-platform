package ru.utp.servise.ui

import ru.utp.servise.data.CraftItem
import ru.utp.servise.data.ShopProduct

internal enum class CustomerShopTab {
    CATALOG,
    CART,
}

internal fun resolveCustomerShopTab(initialTab: String): CustomerShopTab =
    if (initialTab == "CART") CustomerShopTab.CART else CustomerShopTab.CATALOG

internal sealed interface ShopCatalogEntry {
    val title: String

    data class Product(val item: ShopProduct) : ShopCatalogEntry {
        override val title: String = item.name
    }

    data class Craft(val item: CraftItem) : ShopCatalogEntry {
        override val title: String = item.title
    }
}

internal enum class ShopCatalogKindFilter {
    ALL,
    PRODUCTS,
    HANDMADE,
}

internal enum class ShopCatalogAvailabilityFilter {
    ALL,
    IN_STOCK,
    OUT_OF_STOCK,
    CHECK_REQUIRED,
}

internal enum class ShopCatalogSort {
    NAME,
    PRICE_ASC,
    PRICE_DESC,
}

internal data class ShopCatalogFilters(
    val query: String = "",
    val kind: ShopCatalogKindFilter = ShopCatalogKindFilter.ALL,
    val availability: ShopCatalogAvailabilityFilter = ShopCatalogAvailabilityFilter.ALL,
    val sort: ShopCatalogSort = ShopCatalogSort.NAME,
)

internal fun combineShopCatalog(
    products: List<ShopProduct>,
    crafts: List<CraftItem>,
): List<ShopCatalogEntry> = buildList {
    products.forEach { add(ShopCatalogEntry.Product(it)) }
    crafts.filter(CraftItem::isPublished).forEach { add(ShopCatalogEntry.Craft(it)) }
}.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })

internal fun filterShopCatalog(
    items: List<ShopCatalogEntry>,
    filters: ShopCatalogFilters,
): List<ShopCatalogEntry> {
    val query = filters.query.trim()
    return items
        .filter { item ->
            when (filters.kind) {
                ShopCatalogKindFilter.ALL -> true
                ShopCatalogKindFilter.PRODUCTS -> item is ShopCatalogEntry.Product
                ShopCatalogKindFilter.HANDMADE -> item is ShopCatalogEntry.Craft
            }
        }
        .filter { item ->
            when (filters.availability) {
                ShopCatalogAvailabilityFilter.ALL -> true
                ShopCatalogAvailabilityFilter.IN_STOCK -> when (item) {
                    is ShopCatalogEntry.Product -> item.item.availability == "IN_STOCK"
                    is ShopCatalogEntry.Craft -> item.item.stockQuantity > 0
                }
                ShopCatalogAvailabilityFilter.OUT_OF_STOCK -> when (item) {
                    is ShopCatalogEntry.Product -> item.item.availability == "OUT_OF_STOCK"
                    is ShopCatalogEntry.Craft -> item.item.stockQuantity <= 0
                }
                ShopCatalogAvailabilityFilter.CHECK_REQUIRED ->
                    item is ShopCatalogEntry.Product && item.item.availability == "ADMIN_CONFIRMATION_REQUIRED"
            }
        }
        .filter { item ->
            query.isBlank() || item.title.contains(query, ignoreCase = true) || when (item) {
                is ShopCatalogEntry.Product -> item.item.description.orEmpty().contains(query, ignoreCase = true)
                is ShopCatalogEntry.Craft -> item.item.description.contains(query, ignoreCase = true)
            }
        }
        .sortedWith { left, right ->
            val priceOrder = when (filters.sort) {
                ShopCatalogSort.NAME -> 0
                ShopCatalogSort.PRICE_ASC -> catalogPrice(left).compareTo(catalogPrice(right))
                ShopCatalogSort.PRICE_DESC -> catalogPrice(right).compareTo(catalogPrice(left))
            }
            if (priceOrder != 0) priceOrder else String.CASE_INSENSITIVE_ORDER.compare(left.title, right.title)
        }
}

private fun catalogPrice(item: ShopCatalogEntry): Int = when (item) {
    is ShopCatalogEntry.Product -> item.item.unitPriceRub
    is ShopCatalogEntry.Craft -> item.item.priceRub
}
