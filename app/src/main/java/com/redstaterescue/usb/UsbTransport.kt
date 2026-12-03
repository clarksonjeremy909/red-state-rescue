package com.redstaterescue.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import java.io.IOException

/**
 * Thin, non-root USB bulk transport over an OTG-attached device.
 *
 * This is the equivalent of mtkclient's usblib layer: it finds the bulk IN/OUT
 * endpoints of the device's CDC/vendor interface and moves raw bytes. Both the
 * MediaTek and UNISOC engines talk through this.
 */
class UsbTransport(
    private val manager: UsbManager,
    val device: UsbDevice,
) : AutoCloseable {

    private var connection: UsbDeviceConnection? = null
    private var iface: UsbInterface? = null
    private var epIn: UsbEndpoint? = null
    private var epOut: UsbEndpoint? = null

    val vendorId: Int get() = device.vendorId
    val productId: Int get() = device.productId
    val maxPacketOut: Int get() = epOut?.maxPacketSize ?: 64
    val maxPacketIn: Int get() = epIn?.maxPacketSize ?: 64

    /** Opens the device and claims the first interface exposing bulk IN+OUT endpoints. */
    @Throws(IOException::class)
    fun open() {
        val conn = manager.openDevice(device)
            ?: throw IOException("openDevice() başarısız — USB izni verilmemiş olabilir")

        var chosen: UsbInterface? = null
        var inEp: UsbEndpoint? = null
        var outEp: UsbEndpoint? = null

        for (i in 0 until device.interfaceCount) {
            val candidate = device.getInterface(i)
            var cIn: UsbEndpoint? = null
            var cOut: UsbEndpoint? = null
            for (e in 0 until candidate.endpointCount) {
                val ep = candidate.getEndpoint(e)
                if (ep.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
                if (ep.direction == UsbConstants.USB_DIR_IN) cIn = ep else cOut = ep
            }
            if (cIn != null && cOut != null) {
                chosen = candidate; inEp = cIn; outEp = cOut; break
            }
        }

        if (chosen == null || inEp == null || outEp == null) {
            conn.close()
            throw IOException("Cihazda bulk IN/OUT uç noktası bulunamadı")
        }

        if (!conn.claimInterface(chosen, true)) {
            conn.close()
            throw IOException("Arayüz talep edilemedi (claimInterface)")
        }

        connection = conn
        iface = chosen
        epIn = inEp
        epOut = outEp
    }

    /** Writes all bytes, chunked to the endpoint's max packet size. */
    @Throws(IOException::class)
    fun write(data: ByteArray, timeoutMs: Int = 1000) {
        val conn = connection ?: throw IOException("Bağlantı kapalı")
        val out = epOut ?: throw IOException("OUT uç noktası yok")
        var offset = 0
        while (offset < data.size) {
            val chunk = minOf(out.maxPacketSize, data.size - offset)
            val slice = if (offset == 0 && chunk == data.size) data
            else data.copyOfRange(offset, offset + chunk)
            val n = conn.bulkTransfer(out, slice, slice.size, timeoutMs)
            if (n < 0) throw IOException("USB yazma hatası (offset=$offset)")
            offset += n
        }
    }

    /** Reads up to [length] bytes. Returns the bytes actually received (may be fewer). */
    @Throws(IOException::class)
    fun read(length: Int, timeoutMs: Int = 1000): ByteArray {
        val conn = connection ?: throw IOException("Bağlantı kapalı")
        val input = epIn ?: throw IOException("IN uç noktası yok")
        val buf = ByteArray(length)
        val n = conn.bulkTransfer(input, buf, length, timeoutMs)
        if (n < 0) throw IOException("USB okuma hatası")
        return if (n == length) buf else buf.copyOf(n)
    }

    /** Reads exactly [length] bytes, looping until satisfied or timing out. */
    @Throws(IOException::class)
    fun readExact(length: Int, timeoutMs: Int = 2000): ByteArray {
        val out = ByteArray(length)
        var got = 0
        val deadline = System.currentTimeMillis() + timeoutMs
        while (got < length) {
            val part = read(length - got, maxOf(50, (deadline - System.currentTimeMillis()).toInt()))
            if (part.isEmpty()) {
                if (System.currentTimeMillis() >= deadline) {
                    throw IOException("USB okuma zaman aşımı ($got/$length bayt alındı)")
                }
                continue
            }
            System.arraycopy(part, 0, out, got, part.size)
            got += part.size
        }
        return out
    }

    /**
     * MediaTek BROM/Preloader enumerate as a CDC-ACM serial port. Like mtkclient's
     * run_handshake, we set the line coding and assert DTR/RTS before the bulk handshake.
     * Harmless on devices that ignore it (returns quietly on failure).
     */
    fun setupCdcAcm(baud: Int = 921600) {
        val conn = connection ?: return
        // SET_CONTROL_LINE_STATE (0x22): DTR|RTS
        conn.controlTransfer(0x21, 0x22, 0x03, 0, null, 0, 200)
        // SET_LINE_CODING (0x20): baud, 1 stop bit, no parity, 8 data bits
        val lc = byteArrayOf(
            (baud and 0xFF).toByte(),
            ((baud shr 8) and 0xFF).toByte(),
            ((baud shr 16) and 0xFF).toByte(),
            ((baud shr 24) and 0xFF).toByte(),
            0x00, // 1 stop bit
            0x00, // no parity
            0x08, // 8 data bits
        )
        conn.controlTransfer(0x21, 0x20, 0, 0, lc, lc.size, 200)
    }

    override fun close() {
        try {
            iface?.let { connection?.releaseInterface(it) }
        } catch (_: Exception) {
        }
        connection?.close()
        connection = null
    }
}
