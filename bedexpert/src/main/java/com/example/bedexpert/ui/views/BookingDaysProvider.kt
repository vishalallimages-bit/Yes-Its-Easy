package com.example.bedexpert.ui.views

import java.util.*

class BookingDaysProvider(
    private val daysBefore: Int = 90,
    private val daysAfter: Int = 89 // total = daysBefore + daysAfter + 1 (today)
) {
    /** Returns a MutableList<Date> containing the calendar days centered on today. */
    fun getDaysList(centerDate: Date = Date()): MutableList<Date> {
        val daysList = mutableListOf<Date>()
        val cal = Calendar.getInstance()
        cal.time = centerDate
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        // Start daysBefore before today
        cal.add(Calendar.DAY_OF_MONTH, -daysBefore)
        repeat(daysBefore + daysAfter + 1) { // +1 for today
            daysList.add(cal.time)
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return daysList
    }

    fun getTodayIndex(daysList: List<Date>, today: Date = Date()): Int {
        val todayCal = Calendar.getInstance().apply {
            time = today
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return daysList.indexOfFirst {
            val dCal = Calendar.getInstance().apply {
                time = it
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            dCal.timeInMillis == todayCal.timeInMillis
        }
    }
}
