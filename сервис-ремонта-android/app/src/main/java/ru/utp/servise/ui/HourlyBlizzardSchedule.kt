package ru.utp.servise.ui

import java.time.LocalDateTime

internal const val BLIZZARD_WINDOW_MINUTES = 20

internal fun isBlizzardScheduledAt(time: LocalDateTime): Boolean =
    time.minute < BLIZZARD_WINDOW_MINUTES
