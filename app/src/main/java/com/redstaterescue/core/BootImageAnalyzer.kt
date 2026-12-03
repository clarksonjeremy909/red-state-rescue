package com.redstaterescue.core

/**
 * Pure byte-level analysis of boot / init_boot / vbmeta images once they have been
 * read off the device. Detects the common root/patch signatures that put a
 * verified-boot device into red state, and basic AVB structure.
 */
object BootImageAnalyzer {

    data class BootScan(
        val isAndroidBootImage: Boolean,
        val patch: PatchKind,
        val matchedToken: String?,
    )

    enum class PatchKind { NONE, MAGISK, KERNELSU, APATCH, UNKNOWN_MODIFICATION }

    private val magiskTokens = listOf("MAGISKBOOT", "Magisk", ".magisk", "MAGISK")
    private val ksuTokens = listOf("KernelSU", "ksud", "kernelsu")
    private val apatchTokens = listOf("APatch", "apatch", "kpatch", "kpm ")

    fun scanBoot(image: ByteArray): BootScan {
        val isBoot = image.size >= 8 &&
            String(image, 0, 8, Charsets.US_ASCII) == "ANDROID!"

        findToken(image, magiskTokens)?.let { return BootScan(isBoot, PatchKind.MAGISK, it) }
        findToken(image, ksuTokens)?.let { return BootScan(isBoot, PatchKind.KERNELSU, it) }
        findToken(image, apatchTokens)?.let { return BootScan(isBoot, PatchKind.APATCH, it) }

        return BootScan(isBoot, PatchKind.NONE, null)
    }

    data class VbmetaScan(
        val valid: Boolean,
        val flags: Int,          // 0x1 = verification disabled, 0x2 = hashtree disabled
        val verificationDisabled: Boolean,
    )

    /** vbmeta begins with the "AVB0" magic; the flags live at offset 0x7B (123). */
    fun scanVbmeta(image: ByteArray): VbmetaScan {
        val ok = image.size >= 0x80 &&
            image[0] == 'A'.code.toByte() && image[1] == 'V'.code.toByte() &&
            image[2] == 'B'.code.toByte() && image[3] == '0'.code.toByte()
        if (!ok) return VbmetaScan(false, 0, false)
        val flags = image[0x7B].toInt() and 0xFF
        return VbmetaScan(true, flags, flags and 0x3 != 0)
    }

    private fun findToken(haystack: ByteArray, tokens: List<String>): String? {
        for (t in tokens) {
            if (indexOf(haystack, t.toByteArray(Charsets.US_ASCII)) >= 0) return t
        }
        return null
    }

    private fun indexOf(data: ByteArray, pat: ByteArray): Int {
        if (pat.isEmpty() || data.size < pat.size) return -1
        outer@ for (i in 0..data.size - pat.size) {
            for (j in pat.indices) if (data[i + j] != pat[j]) continue@outer
            return i
        }
        return -1
    }
}
