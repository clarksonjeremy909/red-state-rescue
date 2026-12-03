package com.redstaterescue.unisoc

/**
 * Spreadtrum/UNISOC boot ROM framing. Messages are HDLC-like:
 *
 *   0x7E | escape(type_u16_be | length_u16_be | payload | crc16_be) | 0x7E
 *
 * Byte stuffing: 0x7E -> 0x7D 0x5E, 0x7D -> 0x7D 0x5D.
 * The CRC is the Spreadtrum boot-ROM CRC16 used by spd_dump.
 */
object SprdHdlc {

    const val FLAG = 0x7E
    const val ESC = 0x7D

    // Common boot-ROM / FDL command types
    const val BSL_CMD_CONNECT = 0x00
    const val BSL_CMD_CHECK_BAUD = 0x7E      // the raw sync byte
    const val BSL_CMD_EXEC_DATA = 0x04
    const val BSL_REP_VER = 0x81
    const val BSL_REP_ACK = 0x80

    /** Spreadtrum boot-ROM CRC16 (big-endian, as spd_dump's crc16). */
    fun crc16(data: ByteArray, from: Int = 0, to: Int = data.size): Int {
        var crc = 0
        var i = from
        while (i < to) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 8)
            for (b in 0 until 8) {
                crc = if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1
                crc = crc and 0xFFFF
            }
            i++
        }
        return crc and 0xFFFF
    }

    fun buildFrame(type: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val body = ByteArray(4 + payload.size)
        body[0] = ((type shr 8) and 0xFF).toByte()
        body[1] = (type and 0xFF).toByte()
        body[2] = ((payload.size shr 8) and 0xFF).toByte()
        body[3] = (payload.size and 0xFF).toByte()
        System.arraycopy(payload, 0, body, 4, payload.size)
        val crc = crc16(body)
        val withCrc = body + byteArrayOf(((crc shr 8) and 0xFF).toByte(), (crc and 0xFF).toByte())

        val out = ArrayList<Byte>(withCrc.size + 4)
        out.add(FLAG.toByte())
        for (b in withCrc) {
            val v = b.toInt() and 0xFF
            when (v) {
                FLAG -> { out.add(ESC.toByte()); out.add(0x5E) }
                ESC -> { out.add(ESC.toByte()); out.add(0x5D) }
                else -> out.add(b)
            }
        }
        out.add(FLAG.toByte())
        return out.toByteArray()
    }

    data class Frame(val type: Int, val payload: ByteArray)

    /** Unescapes and parses one frame (without the leading/trailing 0x7E). */
    fun parseFrame(raw: ByteArray): Frame? {
        // strip flags
        var start = 0
        var end = raw.size
        while (start < end && (raw[start].toInt() and 0xFF) == FLAG) start++
        while (end > start && (raw[end - 1].toInt() and 0xFF) == FLAG) end--
        if (end - start < 6) return null

        val un = ArrayList<Byte>(end - start)
        var i = start
        while (i < end) {
            val v = raw[i].toInt() and 0xFF
            if (v == ESC && i + 1 < end) {
                val n = raw[i + 1].toInt() and 0xFF
                un.add(if (n == 0x5E) FLAG.toByte() else ESC.toByte())
                i += 2
            } else {
                un.add(raw[i]); i++
            }
        }
        val b = un.toByteArray()
        if (b.size < 6) return null
        val type = ((b[0].toInt() and 0xFF) shl 8) or (b[1].toInt() and 0xFF)
        val len = ((b[2].toInt() and 0xFF) shl 8) or (b[3].toInt() and 0xFF)
        val payload = if (len > 0 && 4 + len <= b.size) b.copyOfRange(4, 4 + len) else ByteArray(0)
        return Frame(type, payload)
    }
}
