package com.novapad.android.communication.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * CRC-16/CCITT-FALSE checksum used for input packet integrity.
 * Polynomial: 0x1021, Init: 0xFFFF
 */
object Crc16 {

    private const val POLYNOMIAL = 0x1021
    private const val INIT_VALUE = 0xFFFF

    /**
     * Compute CRC-16 over [data] from [offset] for [length] bytes.
     */
    fun compute(data: ByteArray, offset: Int = 0, length: Int = data.size): UShort {
        var crc = INIT_VALUE
        for (i in offset until (offset + length)) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 8)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) {
                    (crc shl 1) xor POLYNOMIAL
                } else {
                    crc shl 1
                }
                crc = crc and 0xFFFF
            }
        }
        return crc.toUShort()
    }

    /**
     * Verify that the CRC-16 at [checksumOffset] in [data] matches bytes 0..<checksumOffset.
     */
    fun verify(data: ByteArray, checksumOffset: Int): Boolean {
        val expected = compute(data, 0, checksumOffset)
        val buffer = ByteBuffer.wrap(data, checksumOffset, 2).order(ByteOrder.LITTLE_ENDIAN)
        val stored = buffer.short.toUShort()
        return expected == stored
    }
}
