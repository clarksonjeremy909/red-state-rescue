package com.redstaterescue.mtk

import com.redstaterescue.core.BootMode
import com.redstaterescue.core.DeviceInfo
import com.redstaterescue.core.Diagnosis
import com.redstaterescue.core.Finding
import com.redstaterescue.core.LockState
import com.redstaterescue.core.Platform
import com.redstaterescue.core.RescueLog
import com.redstaterescue.core.Severity
import com.redstaterescue.usb.UsbTransport

/**
 * High-level MediaTek flow: connect through the BROM/Preloader, identify the SoC
 * and its security configuration, and reason about the red-state cause.
 *
 * Milestone status (v0.1):
 *   DONE  handshake, chipset detection, security (SBC/SLA/DAA) read, mode detection
 *   NEXT  Download Agent upload (V5/V6) → GPT read → seccfg/boot/vbmeta read → repair
 * Reading partitions (and therefore the deep boot/vbmeta scan) needs the DA stage,
 * which is the next piece of work. Everything below the DA line is wired but gated.
 */
class MtkEngine(private val usb: UsbTransport, private val log: RescueLog) {

    private val proto = MtkProtocol(usb, log)

    fun connect(): DeviceInfo {
        log.i("MediaTek cihazına bağlanılıyor…")
        usb.open()

        if (!proto.handshake()) {
            throw IllegalStateException(
                "El sıkışma başarısız. Cihazı kapat, ses tuşlarına basılı tutup yeniden tak."
            )
        }

        val brom = runCatching { proto.isBrom() }.getOrDefault(false)
        val mode = if (brom) BootMode.BROM else BootMode.PRELOADER
        log.ok("Mod: ${if (brom) "BROM" else "Preloader"}")

        val hw = proto.getHwCode()
        val chip = MtkChips.name(hw.code)
        log.ok("Çipset: $chip  (hwcode=0x%04X)".format(hw.code))

        val tc = runCatching { proto.getTargetConfig() }.getOrNull()
        if (tc != null) {
            log.i("Güvenlik: SBC=${tc.secureBoot} SLA=${tc.sla} DAA=${tc.daa}")
            if (tc.sla || tc.daa) {
                log.w("Bu cihaz imzalı yetki (auth) istiyor — bağlantı DA aşamasında doğrulama gerektirebilir.")
            }
        }

        val sw = runCatching { proto.getHwSwVer() }.getOrNull()

        return DeviceInfo(
            platform = Platform.MEDIATEK,
            bootMode = mode,
            vendorId = usb.vendorId,
            productId = usb.productId,
            chipName = chip,
            hwCode = hw.code,
            hwVersion = hw.version,
            swVersion = sw?.swVer,
            secureBoot = tc?.secureBoot,
            slaEnabled = tc?.sla,
            daaEnabled = tc?.daa,
        )
    }

    /**
     * Produces a diagnosis from what is readable before the DA stage. Once DA read
     * is implemented, [seccfgBytes]/[bootBytes]/[vbmetaBytes] get filled and the
     * partition-level findings below activate.
     */
    fun diagnose(
        info: DeviceInfo,
        seccfgBytes: ByteArray? = null,
    ): Diagnosis {
        val findings = mutableListOf<Finding>()

        when (info.bootMode) {
            BootMode.BROM -> findings += Finding(
                "Cihaz BROM modunda",
                "Önyükleyici çalışmıyor, cihaz boot ROM'a düşmüş. Genelde bozuk/uyumsuz boot ya da preloader işareti olur.",
                Severity.PROBLEM,
            )
            BootMode.PRELOADER -> findings += Finding(
                "Cihaz Preloader modunda",
                "Preloader çalışıyor ama sistem açılmıyor. Çoğunlukla boot/vbmeta uyuşmazlığı.",
                Severity.PROBLEM,
            )
            else -> {}
        }

        if (info.needsAuth) {
            findings += Finding(
                "SLA/DAA güvenliği açık",
                "BROM imzalı auth istiyor. Onarım için bu cihazın imzalı Download Agent'ı gerekir.",
                Severity.BLOCKER,
            )
        }

        val lock = seccfgBytes?.let { Seccfg.parse(it) } ?: LockState.UNKNOWN
        if (lock == LockState.LOCKED) {
            findings += Finding(
                "Bootloader KİLİTLİ",
                "Kilitli bootloader yamalı/değiştirilmiş boot imajını reddeder → AVB doğrulaması patlar → red state.",
                Severity.PROBLEM,
            )
        }

        val cause = when {
            info.needsAuth ->
                "Çipset: ${info.chipName}. Cihaz ${info.bootMode} modunda ama SLA/DAA güvenliği açık. " +
                    "Onarım için imzalı Download Agent lazım (bir sonraki aşamada)."
            lock == LockState.LOCKED ->
                "Bootloader kilitliyken sisteme uymayan bir boot/vbmeta yazılmış görünüyor. " +
                    "Partition okuması (DA aşaması) ile kesinleştireceğiz."
            else ->
                "Çipset: ${info.chipName}, ${info.bootMode} modunda. Kök sebep için partition okuması (DA aşaması) gerekiyor."
        }

        return Diagnosis(
            lockState = lock,
            findings = findings,
            primaryCause = cause,
            dataSafeFixAvailable = !info.needsAuth,
        )
    }
}
