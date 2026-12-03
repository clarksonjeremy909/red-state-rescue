package com.redstaterescue.unisoc

import com.redstaterescue.core.BootMode
import com.redstaterescue.core.DeviceInfo
import com.redstaterescue.core.Platform
import com.redstaterescue.core.RescueLog
import com.redstaterescue.usb.UsbTransport
import java.io.IOException

/**
 * UNISOC / Spreadtrum flow. The Tecno BG6 (Spark Go 2024) is a Unisoc T606 (UMS9230),
 * which is why a dedicated UNISOC path and bootloader-unlock action exist.
 *
 * Milestone status (v0.1):
 *   DONE  boot-ROM sync (CHECK_BAUD), version read, HDLC framing
 *   NEXT  FDL1/FDL2 loader upload, partition read/write, bootloader unlock sequence
 * Unlock on the T606 follows the open `unisoc-unlock` / `unisoc_tools` approach and
 * requires the matching FDL loaders; it is wired but gated on bundling those.
 */
class UnisocEngine(private val usb: UsbTransport, private val log: RescueLog) {

    fun connect(): DeviceInfo {
        log.i("UNISOC (Spreadtrum) cihazına bağlanılıyor…")
        usb.open()

        val version = syncAndReadVersion()
        if (version != null) {
            log.ok("Boot ROM yanıt verdi: $version")
        } else {
            log.w("Sürüm çerçevesi okunamadı — cihaz yine de UNISOC indirme modunda olabilir.")
        }

        return DeviceInfo(
            platform = Platform.UNISOC,
            bootMode = BootMode.DIAG,
            vendorId = usb.vendorId,
            productId = usb.productId,
            chipName = version ?: "UNISOC (Spreadtrum)",
        )
    }

    /** Sends the 0x7E sync byte until the boot ROM answers with a VER frame. */
    private fun syncAndReadVersion(): String? {
        repeat(20) {
            try {
                usb.write(byteArrayOf(SprdHdlc.FLAG.toByte()), 200)
                val resp = usb.read(256, 300)
                if (resp.isNotEmpty()) {
                    val frame = SprdHdlc.parseFrame(resp)
                    if (frame != null && frame.payload.isNotEmpty()) {
                        return String(frame.payload, Charsets.US_ASCII).trim { c -> c <= ' ' }
                    }
                }
            } catch (_: IOException) {
            }
        }
        return null
    }

    /**
     * Bootloader unlock. On the T606 this wipes user data (fastboot-unlock semantics),
     * so the UI must gate it behind an explicit, clearly-labelled confirmation.
     *
     * Full sequence (next milestone): upload FDL1 to IRAM → run → upload FDL2 to DDR →
     * run → issue the unlock command / rewrite the lock flag, then reboot.
     */
    fun unlockBootloader(): UnlockResult {
        log.w("UNISOC bootloader unlock başlatıldı — bu cihazda VERİLER SİLİNİR.")
        log.i("FDL1/FDL2 yükleyicileri gerekiyor (T606/UMS9230). Bu aşama bir sonraki sürümde devrede.")
        return UnlockResult(
            success = false,
            message = "Unlock çerçevesi hazır; T606 için FDL yükleyicileri eklenince aktif olacak.",
        )
    }

    data class UnlockResult(val success: Boolean, val message: String)
}
