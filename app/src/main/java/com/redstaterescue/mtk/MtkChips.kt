package com.redstaterescue.mtk

/**
 * Maps MediaTek hardware codes (returned by GET_HW_CODE) to a friendly SoC name.
 * Not exhaustive — unknown codes fall back to their hex value. Extend as devices
 * are tested; the Tecno KL7 (Spark 30 Pro) is Helio G99 / MT6789.
 */
object MtkChips {
    private val names: Map<Int, String> = mapOf(
        0x6580 to "MT6580",
        0x0321 to "MT6735",
        0x0335 to "MT6735M",
        0x0699 to "MT6739 (Helio A-series)",
        0x0766 to "MT6761 (Helio A22)",
        0x0767 to "MT6765 (Helio P35/G35)",
        0x0788 to "MT6771 (Helio P60/P70)",
        0x0813 to "MT6785 (Helio G90)",
        0x0959 to "MT6768 (Helio G80/G85)",
        0x0996 to "MT6779 (Helio P90)",
        0x1066 to "MT6833 (Dimensity 700)",
        0x1172 to "MT6789 (Helio G99)",
        0x1229 to "MT6781 (Helio G96)",
        0x8163 to "MT8163",
        0x8168 to "MT8168",
    )

    fun name(hwCode: Int): String = names[hwCode] ?: "Bilinmeyen MTK (0x%04X)".format(hwCode)
}
