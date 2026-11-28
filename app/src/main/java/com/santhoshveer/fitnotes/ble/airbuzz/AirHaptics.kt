// Adapted from davort/airbuzz and ThoreKoritzius/fitbit-air (see THIRD_PARTY_NOTICES.md).

package com.santhoshveer.fitnotes.ble.airbuzz

object AirHaptics {
    const val LOW = 2
    const val HIGH = 3

    val READ_REQUEST = byteArrayOf(0x0A, 0x01, 0x01)

    fun entry(strength: Int): ByteArray {
        require(strength == LOW || strength == HIGH) { "The Fitbit Air has two strengths: 2 or 3." }
        return byteArrayOf(0x0A, 0x04, 0x0A, 0x02, 0x08, strength.toByte())
    }

    fun other(strength: Int) = if (strength == LOW) HIGH else LOW

    fun tapBody(current: Int, target: Int): ByteArray =
        if (target == current) entry(other(current)) + entry(current) else entry(target)

    fun parseStrength(body: ByteArray): Int? =
        listOf(LOW, HIGH).firstOrNull { body.contentEquals(entry(it)) }
}
