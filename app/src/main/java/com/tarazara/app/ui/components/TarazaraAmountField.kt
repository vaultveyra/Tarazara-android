package com.tarazara.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.KeyboardType
import java.util.Locale

/**
 * Controlled amount input.
 *
 * Contract: [value] and [onValueChange] use an unformatted ASCII digit string.
 * The field localizes the visible digits, but never adds grouping separators
 * while editing, so cursor positions remain predictable.
 *
 * The caller owns currency/unit, persistence, validation and financial rules.
 */
@Composable
fun TarazaraAmountField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    currencyLabel: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    maxDigits: Int = 18
) {
    require(maxDigits > 0) { "maxDigits must be greater than zero" }

    val language = LocalConfiguration.current.locales[0]?.language
        ?: Locale.getDefault().language
    val persianDigits = language == "fa"

    OutlinedTextField(
        value = localizeAmountDigits(value, persianDigits),
        onValueChange = { entered ->
            onValueChange(normalizeAmountInput(entered, maxDigits))
        },
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(label) },
        suffix = {
            Text(
                text = currencyLabel,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        supportingText = supportingText?.let { message ->
            { Text(message) }
        },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

/**
 * Converts Persian, Arabic-Indic and ASCII digits into a canonical ASCII
 * digit string. Non-digit characters (including grouping separators) are
 * ignored. The function intentionally does not parse a monetary value.
 */
internal fun normalizeAmountInput(
    input: String,
    maxDigits: Int = 18
): String {
    require(maxDigits > 0) { "maxDigits must be greater than zero" }

    return buildString {
        for (character in input) {
            val digit = when (character) {
                in '0'..'9' -> character
                in '\u06F0'..'\u06F9' -> ('0'.code + character.code - '\u06F0'.code).toChar()
                in '\u0660'..'\u0669' -> ('0'.code + character.code - '\u0660'.code).toChar()
                else -> null
            }
            if (digit != null && length < maxDigits) append(digit)
            if (length == maxDigits) break
        }
    }
}

/** Localizes canonical ASCII digits for display without changing their count. */
internal fun localizeAmountDigits(value: String, usePersianDigits: Boolean): String {
    if (!usePersianDigits) return value
    return buildString(value.length) {
        value.forEach { character ->
            append(
                if (character in '0'..'9') {
                    ('\u06F0'.code + character.code - '0'.code).toChar()
                } else {
                    character
                }
            )
        }
    }
}

/** Parses a canonical non-negative whole-unit amount without overflow. */
internal fun parseWholeAmountOrNull(value: String): Long? {
    if (value.isEmpty() || value.any { it !in '0'..'9' }) return null
    return value.toLongOrNull()
}
