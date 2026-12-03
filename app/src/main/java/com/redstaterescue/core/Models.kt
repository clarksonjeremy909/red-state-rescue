package com.redstaterescue.core

enum class Platform { MEDIATEK, UNISOC, FASTBOOT, UNKNOWN }

enum class BootMode { BROM, PRELOADER, FASTBOOT, DIAG, UNKNOWN }

/** Bootloader lock state as read from seccfg (MTK) or the SPRD equivalent. */
enum class LockState { LOCKED, UNLOCKED, UNKNOWN }

data class DeviceInfo(
    val platform: Platform,
    val bootMode: BootMode,
    val vendorId: Int,
    val productId: Int,
    val chipName: String? = null,
    val hwCode: Int? = null,
    val hwVersion: Int? = null,
    val swVersion: Int? = null,
    // MediaTek target config security bits
    val secureBoot: Boolean? = null,  // SBC
    val slaEnabled: Boolean? = null,   // Serial Link Authorization
    val daaEnabled: Boolean? = null,   // Download Agent Authorization
    val meid: String? = null,
    val socId: String? = null,
) {
    /** True when the BROM will refuse us without signed authorisation. */
    val needsAuth: Boolean get() = (slaEnabled == true) || (daaEnabled == true)
}

/** A single reason the device is in red state, with a human-readable explanation. */
data class Finding(
    val title: String,
    val detail: String,
    val severity: Severity,
)

enum class Severity { INFO, PROBLEM, BLOCKER }

/** The full diagnosis shown on the home screen. */
data class Diagnosis(
    val lockState: LockState,
    val findings: List<Finding>,
    val primaryCause: String,
    val dataSafeFixAvailable: Boolean,
) {
    companion object {
        fun empty() = Diagnosis(LockState.UNKNOWN, emptyList(), "Henüz teşhis yapılmadı.", false)
    }
}
