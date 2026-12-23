package com.example.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

/** API 24-safe date/time formatting and attendance duration calculations. */
object DateUtils {
  private val isoDateFormat: SimpleDateFormat
    get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

  private val displayDateFormat: SimpleDateFormat
    get() = SimpleDateFormat("dd MMM yyyy", Locale.US)

  private val displayTimeFormat: SimpleDateFormat
    get() = SimpleDateFormat("hh:mm a", Locale.US)

  private val displayDateTimeFormat: SimpleDateFormat
    get() = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)

  private val monthLabelFormat: SimpleDateFormat
    get() = SimpleDateFormat("MMMM yyyy", Locale.US)

  private val shortMonthFormat: SimpleDateFormat
    get() = SimpleDateFormat("MMM", Locale.US)

  fun todayIso(): String = isoDateFormat.format(Date())

  fun formatIsoDate(millis: Long): String = isoDateFormat.format(Date(millis))

  fun formatDisplayDate(isoDate: String): String =
    parseIsoDate(isoDate)?.let { displayDateFormat.format(it) } ?: isoDate

  fun formatTime(millis: Long?): String =
    if (millis == null) "--:--" else displayTimeFormat.format(Date(millis))

  fun formatDateTime(millis: Long): String = displayDateTimeFormat.format(Date(millis))

  fun parseIsoDate(isoDate: String): Date? = runCatching {
    isoDateFormat.apply { isLenient = false }.parse(isoDate.trim())
  }.getOrNull()

  fun monthYearLabel(monthZeroBased: Int, year: Int): String {
    val cal = Calendar.getInstance().apply {
      set(Calendar.YEAR, year)
      set(Calendar.MONTH, monthZeroBased)
      set(Calendar.DAY_OF_MONTH, 1)
    }
    return monthLabelFormat.format(cal.time)
  }

  fun shortMonthName(monthZeroBased: Int): String {
    val cal = Calendar.getInstance().apply {
      set(Calendar.MONTH, monthZeroBased)
      set(Calendar.DAY_OF_MONTH, 1)
    }
    return shortMonthFormat.format(cal.time)
  }

  fun currentMonthYear(): Pair<Int, Int> {
    val cal = Calendar.getInstance()
    return cal.get(Calendar.MONTH) to cal.get(Calendar.YEAR)
  }

  fun daysInMonth(monthZeroBased: Int, year: Int): Int {
    val cal = Calendar.getInstance().apply {
      set(Calendar.YEAR, year)
      set(Calendar.MONTH, monthZeroBased)
      set(Calendar.DAY_OF_MONTH, 1)
    }
    return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
  }

  /** 0 = Sunday .. 6 = Saturday */
  fun firstDayOfWeekOffset(monthZeroBased: Int, year: Int): Int {
    val cal = Calendar.getInstance().apply {
      set(Calendar.YEAR, year)
      set(Calendar.MONTH, monthZeroBased)
      set(Calendar.DAY_OF_MONTH, 1)
    }
    return cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
  }

  fun isoDateFor(year: Int, monthZeroBased: Int, day: Int): String =
    "%04d-%02d-%02d".format(Locale.US, year, monthZeroBased + 1, day)

  fun minutesBetween(startMillis: Long, endMillis: Long): Int =
    max(0L, (endMillis - startMillis) / 60_000L).toInt()

  fun formatDuration(minutes: Int?): String {
    if (minutes == null) return "--"
    val hrs = minutes / 60
    val mins = minutes % 60
    return if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
  }

  fun isDateInPeriod(isoDate: String, period: ReportPeriod, referenceIso: String): Boolean {
    val target = parseIsoDate(isoDate) ?: return false
    val ref = parseIsoDate(referenceIso) ?: return false
    val refCal = Calendar.getInstance().apply { time = ref }
    val tgtCal = Calendar.getInstance().apply { time = target }
    return when (period) {
      ReportPeriod.DAILY -> isoDate == referenceIso
      ReportPeriod.WEEKLY -> {
        val diffMillis = ref.time - target.time
        diffMillis in 0L..(6L * 86_400_000L)
      }
      ReportPeriod.MONTHLY ->
        refCal.get(Calendar.YEAR) == tgtCal.get(Calendar.YEAR) &&
          refCal.get(Calendar.MONTH) == tgtCal.get(Calendar.MONTH)
    }
  }

  fun computeMonthSummary(
    year: Int,
    monthZeroBased: Int,
    joiningDateIso: String,
    records: List<AttendanceRecord>,
    todayIso: String = todayIso()
  ): MonthSummary {
    val maxDay = daysInMonth(monthZeroBased, year)
    val recordByDate = records.associateBy { it.attendanceDate }
    var present = 0
    var absent = 0
    var pending = 0
    for (day in 1..maxDay) {
      val dateIso = isoDateFor(year, monthZeroBased, day)
      if (dateIso > todayIso) continue
      if (dateIso < joiningDateIso) continue
      val rec = recordByDate[dateIso]
      when {
        rec != null && rec.isCheckedOut -> present++
        rec != null && rec.isCheckedIn -> {
          present++
          pending++
        }
        else -> absent++
      }
    }
    return MonthSummary(
      monthIndexZeroBased = monthZeroBased,
      year = year,
      presentDays = present,
      absentDays = absent,
      pendingDays = pending
    )
  }

  /** Computes the next sequential ID like KMS001, KMS002, MGR001, OWN001. */
  fun nextUserId(role: UserRole, existingIds: Collection<String>): String {
    val prefix = role.idPrefix
    val maxNum = existingIds
      .mapNotNull { id ->
        if (id.startsWith(prefix, ignoreCase = true)) {
          id.substring(prefix.length).toIntOrNull()
        } else {
          null
        }
      }
      .maxOrNull() ?: 0
    return "%s%03d".format(Locale.US, prefix, maxNum + 1)
  }
}
