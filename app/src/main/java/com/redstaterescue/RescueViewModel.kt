package com.redstaterescue

import android.app.Application
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.redstaterescue.core.Diagnosis
import com.redstaterescue.core.DeviceInfo
import com.redstaterescue.core.Platform
import com.redstaterescue.core.RescueLog
import com.redstaterescue.mtk.MtkEngine
import com.redstaterescue.unisoc.UnisocEngine
import com.redstaterescue.usb.UsbIds
import com.redstaterescue.usb.UsbTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Stage { IDLE, CONNECTING, CONNECTED, DIAGNOSED, WORKING, ERROR }

data class UiState(
    val stage: Stage = Stage.IDLE,
    val device: DeviceInfo? = null,
    val diagnosis: Diagnosis? = null,
    val error: String? = null,
)

class RescueViewModel(app: Application) : AndroidViewModel(app) {

    val log = RescueLog()

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    private val usbManager: UsbManager
        get() = getApplication<Application>().getSystemService(android.content.Context.USB_SERVICE) as UsbManager

    private var transport: UsbTransport? = null

    fun connect(device: UsbDevice) {
        _state.value = UiState(stage = Stage.CONNECTING)
        log.clear()
        log.i("Cihaz: ${UsbIds.describe(device.vendorId, device.productId)}")

        viewModelScope.launch {
            try {
                val info = withContext(Dispatchers.IO) {
                    val t = UsbTransport(usbManager, device)
                    transport = t
                    when {
                        UsbIds.isMtk(device.vendorId) -> MtkEngine(t, log).connect()
                        UsbIds.isUnisoc(device.vendorId) -> UnisocEngine(t, log).connect()
                        else -> MtkEngine(t, log).connect() // best effort
                    }
                }
                _state.value = UiState(stage = Stage.CONNECTED, device = info)
                log.ok("Bağlantı kuruldu.")
            } catch (e: Exception) {
                log.e("Hata: ${e.message}")
                _state.value = UiState(stage = Stage.ERROR, error = e.message)
            }
        }
    }

    fun diagnose() {
        val info = _state.value.device ?: return
        _state.value = _state.value.copy(stage = Stage.WORKING)
        log.i("Teşhis yapılıyor…")
        viewModelScope.launch {
            try {
                val diag = withContext(Dispatchers.IO) {
                    val t = transport ?: error("Bağlantı yok")
                    when (info.platform) {
                        Platform.MEDIATEK -> MtkEngine(t, log).diagnose(info)
                        Platform.UNISOC -> Diagnosis(
                            lockState = com.redstaterescue.core.LockState.UNKNOWN,
                            findings = emptyList(),
                            primaryCause = "UNISOC teşhisi FDL aşamasında partition okumasıyla tamamlanacak.",
                            dataSafeFixAvailable = false,
                        )
                        else -> Diagnosis.empty()
                    }
                }
                diag.findings.forEach { log.i("• ${it.title}: ${it.detail}") }
                log.ok("Teşhis: ${diag.primaryCause}")
                _state.value = _state.value.copy(stage = Stage.DIAGNOSED, diagnosis = diag)
            } catch (e: Exception) {
                log.e("Teşhis hatası: ${e.message}")
                _state.value = _state.value.copy(stage = Stage.ERROR, error = e.message)
            }
        }
    }

    fun unlockUnisoc() {
        val t = transport ?: return
        _state.value = _state.value.copy(stage = Stage.WORKING)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val res = UnisocEngine(t, log).unlockBootloader()
                if (res.success) log.ok(res.message) else log.w(res.message)
            }
            _state.value = _state.value.copy(stage = Stage.DIAGNOSED)
        }
    }

    override fun onCleared() {
        transport?.close()
        super.onCleared()
    }
}
