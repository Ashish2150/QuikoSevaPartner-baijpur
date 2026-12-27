package com.quikoseva.quikosevapartner.ui.components

import java.text.NumberFormat
import java.util.Locale

object Money {
    private val indian: NumberFormat = NumberFormat.getIntegerInstance(Locale.Builder().setLanguage("en").setRegion("IN").build())

    fun format(amount: Long): String = "₹" + indian.format(amount)
}
