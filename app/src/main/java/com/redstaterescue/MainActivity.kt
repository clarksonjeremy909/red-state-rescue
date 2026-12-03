package com.redstaterescue

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.redstaterescue.ui.RescueScreen
import com.redstaterescue.ui.RescueTheme
import com.redstaterescue.usb.UsbIds

class MainActivity : ComponentActivity() {

    private val vm: RescueViewModel by viewModels()
    private val usbManager by lazy { getSystemService(Context.USB_SERVICE) as UsbManager }

    private val permissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != ACTION_USB_PERMISSION) return
            val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
            val device = intent.getParcelableExtraCompat<UsbDevice>(UsbManager.EXTRA_DEVICE)
            if (granted && device != null) {
                vm.connect(device)
            } else {
                Toast.makeText(context, "USB izni verilmedi", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val flags = IntentFilter(ACTION_USB_PERMISSION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(permissionReceiver, flags, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(permissionReceiver, flags)
        }

        // If launched by USB_DEVICE_ATTACHED, grab the device immediately.
        (intent?.getParcelableExtraCompat<UsbDevice>(UsbManager.EXTRA_DEVICE))?.let { requestOrConnect(it) }

        setContent {
            var confirmUnlock by remember { mutableStateOf<(() -> Unit)?>(null) }

            RescueTheme {
                RescueScreen(
                    vm = vm,
                    onScan = { scanForDevice() },
                    onUnlockConfirm = { onConfirmed -> confirmUnlock = onConfirmed },
                )
            }

            confirmUnlock?.let { action ->
                AlertDialog(
                    onDismissRequest = { confirmUnlock = null },
                    title = { Text("Bootloader açılsın mı?") },
                    text = {
                        Text(
                            "Bu işlem cihazdaki TÜM VERİLERİ SİLER (UNISOC unlock). " +
                                "Devam etmek istediğine emin misin?"
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { confirmUnlock = null; action() }) {
                            Text("Evet, verileri silerek aç")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmUnlock = null }) { Text("Vazgeç") }
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getParcelableExtraCompat<UsbDevice>(UsbManager.EXTRA_DEVICE)?.let { requestOrConnect(it) }
    }

    private fun scanForDevice() {
        val device = usbManager.deviceList.values.firstOrNull { d ->
            UsbIds.isMtk(d.vendorId) || UsbIds.isUnisoc(d.vendorId) || d.vendorId == UsbIds.VID_GOOGLE
        }
        if (device == null) {
            Toast.makeText(this, "Desteklenen cihaz bulunamadı. OTG bağlantısını kontrol et.", Toast.LENGTH_LONG).show()
            return
        }
        requestOrConnect(device)
    }

    private fun requestOrConnect(device: UsbDevice) {
        if (usbManager.hasPermission(device)) {
            vm.connect(device)
        } else {
            val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                PendingIntent.FLAG_MUTABLE else 0
            val pi = PendingIntent.getBroadcast(
                this, 0, Intent(ACTION_USB_PERMISSION).setPackage(packageName), piFlags
            )
            usbManager.requestPermission(device, pi)
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(permissionReceiver) }
        super.onDestroy()
    }

    companion object {
        private const val ACTION_USB_PERMISSION = "com.redstaterescue.USB_PERMISSION"
    }
}

/** API-safe parcelable extra fetch. */
private inline fun <reified T> Intent.getParcelableExtraCompat(key: String): T? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        getParcelableExtra(key, T::class.java)
    else
        @Suppress("DEPRECATION") getParcelableExtra(key) as? T
