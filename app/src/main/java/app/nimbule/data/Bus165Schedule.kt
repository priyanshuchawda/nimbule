package app.nimbule.data

/**
 * Printed PMPML 165 departures from Vadgaon Sheri toward Ma.Na.Pa Bhavan.
 * Saved once from the published timetable (matched Moovit's 10:40–11:45 block).
 */
object Bus165Schedule {
    const val LINE_NUMBER = "165"
    const val AGENCY = "PMPML"
    const val FROM_STOP = "Vadgaon Sheri"
    const val TO_STOP = "Ma.Na.Pa Bhavan"

    /** Minutes from midnight, earliest first. */
    val departures: List<Int> = listOf(
        hm(6, 10), hm(6, 25), hm(6, 45),
        hm(7, 0), hm(7, 30), hm(7, 40), hm(7, 50),
        hm(8, 0), hm(8, 25),
        hm(9, 5), hm(9, 25), hm(9, 35), hm(9, 45),
        hm(10, 0), hm(10, 15), hm(10, 25), hm(10, 40), hm(10, 50),
        hm(11, 5), hm(11, 25), hm(11, 45),
        hm(12, 5), hm(12, 15), hm(12, 30), hm(12, 40),
        hm(13, 0), hm(13, 10), hm(13, 25),
        hm(14, 0), hm(14, 10), hm(14, 30), hm(14, 50),
        hm(15, 0), hm(15, 10), hm(15, 20), hm(15, 40), hm(15, 55),
        hm(16, 25), hm(16, 40), hm(16, 50),
        hm(17, 0), hm(17, 10), hm(17, 20), hm(17, 30), hm(17, 40), hm(17, 55),
        hm(18, 25), hm(18, 40), hm(18, 50),
        hm(19, 0), hm(19, 10), hm(19, 20), hm(19, 30), hm(19, 40), hm(19, 55),
        hm(20, 30), hm(20, 50),
        hm(21, 10), hm(21, 30), hm(21, 50),
        hm(22, 10), hm(22, 25), hm(22, 55),
        hm(23, 10), hm(23, 25),
    )

    data class Glance(
        val nextMinutes: Int,
        val thenMinutes: Int?,
        val doneToday: Boolean,
    ) {
        val nextLabel: String get() = formatHm(nextMinutes)
        val thenLabel: String? get() = thenMinutes?.let { formatHm(it) }
    }

    fun minutesNow(epochMs: Long = System.currentTimeMillis()): Int {
        val cal = NimbuleTime.calendar(epochMs)
        return cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
    }

    fun upcoming(nowMinutes: Int, count: Int = 2): List<Int> =
        departures.filter { it >= nowMinutes }.take(count)

    fun glance(nowMinutes: Int = minutesNow()): Glance {
        val next = upcoming(nowMinutes, 2)
        return if (next.isEmpty()) {
            Glance(nextMinutes = departures.first(), thenMinutes = departures.getOrNull(1), doneToday = true)
        } else {
            Glance(nextMinutes = next[0], thenMinutes = next.getOrNull(1), doneToday = false)
        }
    }

    fun formatHm(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return "$h:${m.toString().padStart(2, '0')}"
    }

    private fun hm(hour: Int, minute: Int): Int = hour * 60 + minute
}
