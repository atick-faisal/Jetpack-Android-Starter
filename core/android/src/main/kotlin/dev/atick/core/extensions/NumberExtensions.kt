/*
 * Copyright 2024 Atick Faisal
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.atick.core.extensions

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency
import java.util.Locale

/**
 * The currency every amount is stored in. Amounts are never converted, so this must not depend on
 * the device locale.
 */
private const val CURRENCY_CODE = "USD"

/**
 * Formats a number to a string with specified decimal places and thousands separators.
 *
 * Handles special values (NaN, Infinity) and provides locale-aware formatting with
 * configurable precision. Currency amounts are always US dollars with 2 decimal places; the
 * default locale only decides the separators and where the symbol goes.
 *
 * ## Examples
 * ```kotlin
 * 123.4567.format()              // "123.46" (default 2 decimals)
 * 123.4f.format(1)               // "123.4"
 * 123.0.format()                 // "123" (trailing zeros removed)
 * 1234567.89.format()            // "1,234,567.89"
 * 1234.09.format(isCurrency = true)  // "$1,234.09"
 * Double.NaN.format()            // "NaN"
 * Float.POSITIVE_INFINITY.format()   // "∞"
 * ```
 *
 * @param nDecimal Number of decimal places (default: 2). Ignored when isCurrency is true.
 * @param isCurrency If true, formats as US dollars with 2 decimals.
 * @return Formatted string with thousands separators and appropriate decimal precision.
 */
fun <T> T.format(
    nDecimal: Int = 2,
    isCurrency: Boolean = false,
): String where T : Number, T : Comparable<T> {
    return when {
        this.toDouble().isNaN() -> "NaN"
        this.toDouble().isInfinite() -> if (this.toDouble() > 0) "∞" else "-∞"
        else -> {
            val locale = Locale.getDefault()
            val formatter = if (isCurrency) {
                NumberFormat.getCurrencyInstance(locale).apply {
                    currency = Currency.getInstance(CURRENCY_CODE)
                    // Setting the currency keeps the locale's decimals, which is zero for yen.
                    minimumFractionDigits = 2
                    maximumFractionDigits = 2
                }
            } else {
                NumberFormat.getNumberInstance(locale).apply {
                    maximumFractionDigits = nDecimal
                }
            }
            formatter.format(this)
        }
    }
}

/**
 * Converts a Unix timestamp (milliseconds) to a human-readable date-time string.
 *
 * Uses the default locale's long date and short time, and the system's current time zone.
 * The exact wording and punctuation come from the device's locale data.
 *
 * ## Usage Examples
 *
 * ```kotlin
 * // Display message timestamp
 * data class Message(val text: String, val timestamp: Long)
 *
 * @Composable
 * fun MessageItem(message: Message) {
 *     Column {
 *         Text(message.text)
 *         Text(
 *             text = message.timestamp.asFormattedDateTime(),
 *             style = MaterialTheme.typography.caption
 *         )
 *     }
 * }
 *
 * // Display last sync time
 * Text("Last synced: ${lastSyncTimestamp.asFormattedDateTime()}")
 *
 * // Display creation date
 * val createdAt = System.currentTimeMillis()
 * Text("Created: ${createdAt.asFormattedDateTime()}")
 * ```
 *
 * ## Examples
 * `1704067200000L.asFormattedDateTime()` in UTC:
 * - English (US) → "January 1, 2024 at 12:00 AM"
 * - German → "1. Januar 2024 um 00:00"
 *
 * @receiver Long Unix timestamp in milliseconds (epoch time).
 * @return Date and time formatted for the default locale.
 */
fun Long.asFormattedDateTime(): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.SHORT)
        .withLocale(Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(this))
