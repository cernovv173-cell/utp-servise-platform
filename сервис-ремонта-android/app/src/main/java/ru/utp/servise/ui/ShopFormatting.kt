package ru.utp.servise.ui

import java.text.NumberFormat
import java.util.Locale

internal fun formatShopCurrency(amount: Int): String =
    "${NumberFormat.getIntegerInstance(Locale.forLanguageTag("ru-RU")).format(amount)} ₽"
