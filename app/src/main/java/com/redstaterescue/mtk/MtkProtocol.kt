package com.redstaterescue.mtk

import com.redstaterescue.core.RescueLog
import com.redstaterescue.usb.UsbTransport
import java.io.IOException

/**
 * MediaTek BROM / Preloader command layer, ported from the byte-level protocol
 * used by mtkclient (bkerler, GPLv3). Big-endian on the wire. Every command is
 * echoed back by the BROM, so [echo] writes a value and verifies the echo.
 */
class MtkProtocol(private val usb: UsbTransport, private val log: RescueLog) {

    object Cmd {
        const val GET_HW_SW_VER = 0xFC
        const val GET_HW_CODE = 0xFD
        const val GET_BL_VER = 0xFE
        const val GET_VERSION = 0xFF
        const val GET_TARGET_CONFIG = 0xD8
        const val GET_ME_ID = 0xE1
        const val GET_SOC_ID = 0xE7
    }

    val handshakeBytes = byteArrayOf(0xA0.toByte(), 0x0A, 0x50, 0x05)

    /** Performs the BROM/Preloader handshake: each sent byte must echo as its bitwise inverse. */
    fun handshake(attempts: Int = 40): Boolean {
        usb.setupCdcAcm()
        repeat(attempts) { attempt ->
            var matched = 0
            try {
                for (b in handshakeBytes) {
                    usb.write(byteArrayOf(b), 300)
                    val echo = usb.read(1, 300)
                    if (echo.size == 1 && echo[0] == (b.toInt().inv() and 0xFF).toByte()) {
                        matched++
                    } else {
                        matched = 0
                        break
                    }
                }
                if (matched == handshakeBytes.size) {
                    log.ok("El sıkışma başarılı (deneme ${attempt + 1})")
                    return true
                }
            } catch (e: IOException) {
                // keep retrying; the powered-off device enumerates for a brief window
            }
            // flush any stale bytes
            try { usb.read(64, 50) } catch (_: IOException) {}
        }
        return false
    }

    /** Writes each byte and verifies the device echoes it back verbatim. */
    private fun echo(bytes: ByteArray): Boolean {
        usb.write(bytes, 500)
        val back = usb.readExact(bytes.size, 1000)
        return back.contentEquals(bytes)
    }

    private fun echoByte(v: Int): Boolean = echo(byteArrayOf((v and 0xFF).toByte()))

    private fun rword(): Int {
        val b = usb.readExact(2, 1000)
        return ((b[0].toInt() and 0xFF) shl 8) or (b[1].toInt() and 0xFF)
    }

    private fun rdword(): Long {
        val b = usb.readExact(4, 1000)
        var v = 0L
        for (x in 0 until 4) v = (v shl 8) or (b[x].toLong() and 0xFF)
        return v
    }

    /** Sends a simple command byte and reads [respLen] raw response bytes. */
    private fun sendCmd(cmd: Int, respLen: Int): ByteArray {
        if (!echoByte(cmd)) throw IOException("Komut 0x%02X yankılanmadı".format(cmd))
        return if (respLen > 0) usb.readExact(respLen, 1500) else ByteArray(0)
    }

    data class HwCode(val code: Int, val version: Int)

    fun getHwCode(): HwCode {
        val r = sendCmd(Cmd.GET_HW_CODE, 4)
        val code = ((r[0].toInt() and 0xFF) shl 8) or (r[1].toInt() and 0xFF)
        val ver = ((r[2].toInt() and 0xFF) shl 8) or (r[3].toInt() and 0xFF)
        return HwCode(code, ver)
    }

    /** True if the device reports being in BROM (vs Preloader) mode. */
    fun isBrom(): Boolean {
        usb.write(byteArrayOf(Cmd.GET_BL_VER.toByte()), 500)
        val res = usb.read(1, 800)
        // In BROM the device echoes the command byte; the preloader returns a version > 2.
        return res.size == 1 && (res[0].toInt() and 0xFF) == Cmd.GET_BL_VER
    }

    data class TargetConfig(
        val raw: Long,
        val secureBoot: Boolean,
        val sla: Boolean,
        val daa: Boolean,
        val rootCert: Boolean,
    )

    fun getTargetConfig(): TargetConfig {
        if (!echoByte(Cmd.GET_TARGET_CONFIG)) throw IOException("GET_TARGET_CONFIG desteklenmiyor")
        val b = usb.readExact(6, 1500)
        var tc = 0L
        for (x in 0 until 4) tc = (tc shl 8) or (b[x].toLong() and 0xFF)
        val status = ((b[4].toInt() and 0xFF) shl 8) or (b[5].toInt() and 0xFF)
        if (status > 0xFF) throw IOException("GET_TARGET_CONFIG hata durumu: 0x%04X".format(status))
        return TargetConfig(
            raw = tc,
            secureBoot = tc and 0x1L != 0L,
            sla = tc and 0x2L != 0L,
            daa = tc and 0x4L != 0L,
            rootCert = tc and 0x20L != 0L,
        )
    }

    data class HwSwVer(val hwSubCode: Int, val hwVer: Int, val swVer: Int)

    fun getHwSwVer(): HwSwVer {
        val r = sendCmd(Cmd.GET_HW_SW_VER, 8)
        fun u16(i: Int) = ((r[i].toInt() and 0xFF) shl 8) or (r[i + 1].toInt() and 0xFF)
        return HwSwVer(u16(0), u16(2), u16(4))
    }
}
