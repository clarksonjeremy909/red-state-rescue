package com.redstaterescue.usb

/** Known USB vendor/product ids for MediaTek and UNISOC devices in low-level modes. */
object UsbIds {
    // MediaTek
    const val VID_MTK = 0x0E8D
    const val PID_MTK_BROM = 0x0003
    const val PID_MTK_PRELOADER = 0x2000

    // UNISOC / Spreadtrum
    const val VID_SPRD = 0x1782
    const val PID_SPRD_DIAG = 0x4D00

    // Fastboot (bootloader unlock fallback on some devices)
    const val VID_GOOGLE = 0x18D1

    fun isMtk(vid: Int) = vid == VID_MTK
    fun isUnisoc(vid: Int) = vid == VID_SPRD

    fun describe(vid: Int, pid: Int): String = when {
        vid == VID_MTK && pid == PID_MTK_BROM -> "MediaTek BROM (0x0E8D:0x0003)"
        vid == VID_MTK && pid == PID_MTK_PRELOADER -> "MediaTek Preloader (0x0E8D:0x2000)"
        vid == VID_MTK -> "MediaTek (0x0E8D:0x%04X)".format(pid)
        vid == VID_SPRD -> "UNISOC/Spreadtrum (0x1782:0x%04X)".format(pid)
        vid == VID_GOOGLE -> "Fastboot (0x18D1:0x%04X)".format(pid)
        else -> "0x%04X:0x%04X".format(vid, pid)
    }
}
