package app.nimbule.data

/**
 * Aqua Line (LINE 2) from the official Maha Metro headway table.
 * Times are at a terminus (Vanaz or Ramwadi). Other stops add [shifted].
 */
object MetroAqua {
    const val LINE = "metro"

    /** First / last at Vanaz or Ramwadi. */
    val terminus: List<Int> = buildTerminus()

    /** Sambhaji Udyan towards Ramwadi — Maps 06:00 Vanaz trip arrives 06:13. */
    const val SAMBHAJI_FROM_VANAZ = 13

    /** District Court (Ma.Na.Pa) towards Ramwadi — same trip arrives 06:17. */
    const val DISTRICT_COURT_FROM_VANAZ = 17

    fun shifted(offsetMinutes: Int): List<Int> = terminus.map { it + offsetMinutes }

    private fun buildTerminus(): List<Int> {
        val out = linkedSetOf<Int>()
        fun add(start: Int, end: Int, step: Int) {
            var t = start
            while (t < end) {
                out += t
                t += step
            }
        }
        add(6 * 60, 8 * 60, 10)
        add(8 * 60, 11 * 60, 6)
        add(11 * 60, 16 * 60, 10)
        add(16 * 60, 20 * 60, 6)
        add(20 * 60, 23 * 60, 10)
        out += 23 * 60
        return out.toList()
    }
}
