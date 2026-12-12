package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object IstDateTimeUtils {
    private val istTimeZone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")
    private val displayLocale = Locale("en", "IN")

    fun formatIstDateTime(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm:ss a 'IST'", displayLocale).apply {
            timeZone = istTimeZone
        }
        return sdf.format(Date(epochMillis))
    }

    fun formatIstDate(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", displayLocale).apply {
            timeZone = istTimeZone
        }
        return sdf.format(Date(epochMillis))
    }

    fun formatIstTime(epochMillis: Long): String {
        val sdf = SimpleDateFormat("hh:mm:ss a 'IST'", displayLocale).apply {
            timeZone = istTimeZone
        }
        return sdf.format(Date(epochMillis))
    }

    fun formatIstDateKey(epochMillis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = istTimeZone
        }
        return sdf.format(Date(epochMillis))
    }

    fun todayDateKey(): String = formatIstDateKey(System.currentTimeMillis())

    fun startOfIstDayDaysAgo(daysAgo: Int): Long {
        val cal = Calendar.getInstance(istTimeZone).apply {
            timeInMillis = System.currentTimeMillis()
            add(Calendar.DAY_OF_YEAR, -daysAgo)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
