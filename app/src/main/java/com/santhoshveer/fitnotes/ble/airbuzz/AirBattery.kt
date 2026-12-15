// Adapted from davort/airbuzz and ThoreKoritzius/fitbit-air (see THIRD_PARTY_NOTICES.md).

package com.santhoshveer.fitnotes.ble.airbuzz

object AirBattery {
    const val PATH = "/device/info"

    data class Reading(val percent: Int, val onCharger: Boolean?, val millivolts: Int?)

    fun decode(body: ByteArray): Reading? {
        var i = 0
        fun varint(): Long? {
            var value = 0L
            var shift = 0
            while (i < body.size && shift < 64) {
                val b = body[i++].toInt() and 0xFF
                value = value or ((b and 0x7F).toLong() shl shift)
                if (b and 0x80 == 0) return value
                shift += 7
            }
            return null
        }
        var percent: Long? = null
        var charger: Long? = null
        var millivolts: Long? = null
        while (i < body.size) {
            val key = varint() ?: return null
            val field = key ushr 3
            when ((key and 7).toInt()) {
                0 -> {
                    val v = varint() ?: return null
                    when (field) {
                        10L -> charger = v
                        12L -> millivolts = v
                        13L -> percent = v
                    }
                }
                1 -> i += 8
                2 -> {
                    val n = varint() ?: return null
                    if (n < 0 || n > body.size - i) return null
                    i += n.toInt()
                }
                5 -> i += 4
                else -> return null
            }
            if (i > body.size) return null
        }
        val p = percent?.takeIf { it in 0..100 }?.toInt() ?: return null
        return Reading(p, charger?.let { it != 0L }, millivolts?.takeIf { it in 1..10_000 }?.toInt())
    }
}
