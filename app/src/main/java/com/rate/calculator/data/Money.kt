package com.rate.calculator.data

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.roundToLong

/**
 * All sums are done in paise (Long) so 2.75 × 147 is exactly 404.25,
 * with no floating-point drift across a month of entries.
 */
object Money {
    fun toPaise(rupees: Double): Long = (rupees * 100).roundToLong()

    private val formatter = DecimalFormat("#,##0.##", DecimalFormatSymbols(Locale.US))

    /** 1078750 -> "₹10,787.5" ; 994500 -> "₹9,945" */
    fun format(paise: Long): String = "₹" + formatPlain(paise)

    /** Same as [format] without the ₹ sign, for table cells. */
    fun formatPlain(paise: Long): String = formatter.format(paise / 100.0)

    /** Rate shown without the ₹ sign, e.g. 2.75 -> "2.75", 2.0 -> "2" */
    fun formatRate(rate: Double): String = formatter.format(rate)
}
