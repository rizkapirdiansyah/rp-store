package com.example.core

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

object CurrencyFormatter {
    fun formatIdr(amount: Long): String {
        val formatter = NumberFormat.getIntegerInstance(Locale.US)
        val formattedNumber = formatter.format(abs(amount)).replace(',', '.')
        return if (amount < 0) "-Rp $formattedNumber" else "Rp $formattedNumber"
    }
}
