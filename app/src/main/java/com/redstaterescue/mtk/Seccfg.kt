package com.redstaterescue.mtk

import com.redstaterescue.core.LockState
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Parses the MediaTek `seccfg` partition to read the bootloader lock state.
 * Supports the V3 and V4 layouts used by mtkclient.
 *
 *  - V4: magic 0x4D4D4D4D, then ver, size, lock_state (1 = locked, 3 = unlocked).
 *  - V3: magic 0x4D4D4D4D, ver, size, enc_offset, enc_len (0x1 = locked).
 *
 * Reading seccfg off the device requires an active Download Agent session; this
 * class only decodes the bytes once they have been read.
 */
object Seccfg {
    private const val MAGIC = 0x4D4D4D4D
    private const val END_FLAG = 0x45454545

    fun parse(data: ByteArray): LockState {
        if (data.size < 0x20) return LockState.UNKNOWN
        val bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val magic = bb.int
        if (magic != MAGIC) return LockState.UNKNOWN
        val ver = bb.int
        @Suppress("UNUSED_VARIABLE") val size = bb.int
        return when (ver) {
            4 -> when (bb.int) {           // lock_state
                1 -> LockState.LOCKED
                3 -> LockState.UNLOCKED
                else -> LockState.UNKNOWN
            }
            3 -> {
                @Suppress("UNUSED_VARIABLE") val encOffset = bb.int
                when (bb.int) {            // enc_len: 0x1 locked, large value unlocked
                    1 -> LockState.LOCKED
                    else -> LockState.UNLOCKED
                }
            }
            else -> LockState.UNKNOWN
        }
    }
}
