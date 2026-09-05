package app.nimbule.data

data class BatteryFlowerModel(
    val phonePercent: Int,
    val budsPercent: Int?,
    val charging: Boolean,
)

object BatteryFlower {
    const val PETALS = 12

    fun petalsFilled(percent: Int, petalCount: Int = PETALS): Int {
        val pct = percent.coerceIn(0, 100)
        if (pct <= 0) return 0
        return ((pct / 100f) * petalCount).toInt().coerceIn(1, petalCount)
    }

    fun phoneLabel(model: BatteryFlowerModel): String = "${model.phonePercent.coerceIn(0, 100)}%"

    fun budsLabel(model: BatteryFlowerModel): String? =
        model.budsPercent?.takeIf { it in 0..100 }?.let { "buds $it%" }

    fun statusLine(model: BatteryFlowerModel): String {
        val charge = if (model.charging) "charging" else "battery"
        return listOfNotNull(charge, budsLabel(model)).joinToString(" · ")
    }
}
