package com.tarazara.app.finance

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal fun parseTreasuryStatementDateStartMillis(
    value: String,
    timeZone: TimeZone = TimeZone.getDefault()
): Long? {
    val normalized = value.trim()
    if (!normalized.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return null
    val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply {
        isLenient = false
        this.timeZone = timeZone
    }
    val position = ParsePosition(0)
    val parsed = formatter.parse(normalized, position) ?: return null
    if (position.index != normalized.length) return null
    return Calendar.getInstance(timeZone).apply {
        time = parsed
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

internal fun nextTreasuryStatementDayStartMillis(
    dayStartMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault()
): Long = Calendar.getInstance(timeZone).apply {
    timeInMillis = dayStartMillis
    add(Calendar.DAY_OF_MONTH, 1)
}.timeInMillis
