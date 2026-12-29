package com.example.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

private val peruLocale = Locale.Builder().setLanguage("es").setRegion("PE").build()

fun formatPen(amount: Double): String {
    val nf = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }
    val sign = if (amount < -0.001) "-" else ""
    val absVal = kotlin.math.abs(amount)
    return "${sign}S/ ${nf.format(absVal)}"
}

fun formatPenCompact(amount: Double): String {
    val nf = NumberFormat.getNumberInstance(Locale.US).apply {
        val isWhole = kotlin.math.abs(amount - amount.toLong()) < 0.005
        minimumFractionDigits = if (isWhole) 0 else 2
        maximumFractionDigits = 2
    }
    val sign = if (amount < -0.001) "-" else ""
    return "${sign}S/ ${nf.format(kotlin.math.abs(amount))}"
}

fun formatDateTime(millis: Long): String {
    val sdf = SimpleDateFormat("dd MMM, HH:mm", peruLocale)
    return sdf.format(Date(millis))
}

fun formatTimeOnly(millis: Long): String {
    val sdf = SimpleDateFormat("HH:mm", peruLocale)
    return sdf.format(Date(millis))
}

fun formatDateOnly(millis: Long): String {
    val sdf = SimpleDateFormat("dd MMM yyyy", peruLocale)
    return sdf.format(Date(millis))
}

fun formatShortDay(millis: Long): String {
    val sdf = SimpleDateFormat("EEE", peruLocale)
    return sdf.format(Date(millis)).replace(".", "").replaceFirstChar { it.uppercase() }
}

fun startOfDayMillis(millis: Long = System.currentTimeMillis()): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = millis
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

fun endOfDayMillis(millis: Long = System.currentTimeMillis()): Long {
    return startOfDayMillis(millis) + 86_400_000L - 1L
}

fun newEntityId(prefix: String): String {
    val raw = UUID.randomUUID().toString().replace("-", "").take(16)
    return "${prefix}_$raw"
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun Double.round2(): Double = kotlin.math.round(this * 100.0) / 100.0

fun parseMoneyInput(input: String): Double? {
    val normalized = input.trim().replace(",", ".")
    if (normalized.isEmpty()) return null
    return normalized.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
}
