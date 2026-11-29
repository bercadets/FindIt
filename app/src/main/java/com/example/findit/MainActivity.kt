package com.example.findit

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.findit.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity(), BleScannerManager.Listener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var scanner: BleScannerManager

    private enum class Pending { PROTECT, FIND }
    private var pending: Pending? = null
    private var permissionDenied = false
    private var warningAction: (() -> Unit)? = null

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val allGranted = results.values.all { it }
            val action = pending
            pending = null
            if (allGranted) {
                permissionDenied = false
                when (action) {
                    Pending.PROTECT -> startProtect()
                    Pending.FIND -> startFinding()
                    null -> Unit
                }
            } else {
                permissionDenied = true
                binding.switchProtect.isChecked = false
            }
            updateWarning()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        scanner = BleScannerManager(this, this)
        binding.tvMyId.text = "Your FindIt ID: ${BleAdvertiserService.getOrCreateId(this)}"

        binding.switchProtect.setOnClickListener {
            if (binding.switchProtect.isChecked) tryStartProtect() else stopProtect()
        }
        binding.btnFind.setOnClickListener {
            if (scanner.isScanning) stopFinding() else tryStartFinding()
        }
        binding.btnWarningAction.setOnClickListener { warningAction?.invoke() }
    }

    override fun onStart() {
        super.onStart()
        BleAdvertiserService.stateListener = { running ->
            runOnUiThread { showProtectState(running) }
        }
    }

    override fun onResume() {
        super.onResume()
        showProtectState(BleAdvertiserService.isRunning)
        updateWarning()
    }

    override fun onStop() {
        super.onStop()
        BleAdvertiserService.stateListener = null
        stopFinding() // scanning only while the app is on screen
    }

    // ---------- Protect Mode ----------

    private fun tryStartProtect() {
        if (!PermissionHelper.isBluetoothEnabled(this)) {
            binding.switchProtect.isChecked = false
            updateWarning()
            return
        }
        val missing = PermissionHelper.missing(this, PermissionHelper.requiredForProtect())
        if (missing.isEmpty()) {
            startProtect()
        } else {
            pending = Pending.PROTECT
            permissionLauncher.launch(missing)
        }
    }

    private fun startProtect() {
        val intent = Intent(this, BleAdvertiserService::class.java)
            .apply { action = BleAdvertiserService.ACTION_START }
        ContextCompat.startForegroundService(this, intent)
        showProtectState(true)
    }

    private fun stopProtect() {
        val intent = Intent(this, BleAdvertiserService::class.java)
            .apply { action = BleAdvertiserService.ACTION_STOP }
        startService(intent)
        showProtectState(false)
    }

    private fun showProtectState(running: Boolean) {
        binding.switchProtect.isChecked = running
        binding.tvProtectStatus.text =
            if (running) "Status: ON (broadcasting, even with screen off)" else "Status: OFF"
    }

    // ---------- Find Mode ----------

    private fun tryStartFinding() {
        if (!PermissionHelper.isBluetoothEnabled(this)) {
            updateWarning()
            return
        }
        val missing = PermissionHelper.missing(this, PermissionHelper.requiredForFind())
        if (missing.isEmpty()) {
            startFinding()
        } else {
            pending = Pending.FIND
            permissionLauncher.launch(missing)
        }
    }

    private fun startFinding() {
        if (scanner.start()) {
            binding.btnFind.text = "Stop Finding"
            showSearching()
        }
    }

    private fun stopFinding() {
        scanner.stop()
        binding.btnFind.text = "Start Finding"
        binding.tvStatus.text = "READY"
        binding.tvStatus.setTextColor(ContextCompat.getColor(this, R.color.freezing_gray))
        binding.tvDistance.text = "Distance: -"
        binding.tvRssi.text = "Signal: -"
        binding.tvPeerId.text = "Found ID: -"
        binding.progressSignal.setProgressCompat(0, true)
    }

    private fun showSearching() {
        val gray = ContextCompat.getColor(this, R.color.freezing_gray)
        binding.tvStatus.text = "SEARCHING..."
        binding.tvStatus.setTextColor(gray)
        binding.tvDistance.text = "Distance: -"
        binding.tvRssi.text = "Signal: -"
        binding.progressSignal.setIndicatorColor(gray)
        binding.progressSignal.setProgressCompat(0, true)
    }

    // ---------- Scanner callbacks ----------

    override fun onReading(reading: BleScannerManager.Reading) {
        val rssi = reading.smoothedRssi
        val (label, colorRes) = when {
            rssi >= -55 -> "HOT" to R.color.hot_red
            rssi >= -70 -> "WARM" to R.color.warm_orange
            rssi >= -85 -> "COLD" to R.color.cold_blue
            else -> "FREEZING" to R.color.freezing_gray
        }
        val color = ContextCompat.getColor(this, colorRes)

        // Map -100 dBm (far) .. -40 dBm (very close) onto 0..100
        val progress = (((rssi + 100) * 100) / 60).coerceIn(0, 100)

        binding.tvStatus.text = label
        binding.tvStatus.setTextColor(color)
        binding.tvDistance.text = "Distance: about ${"%.1f".format(reading.distanceMeters)} m"
        binding.tvRssi.text = "Signal: $rssi dBm (raw ${reading.rawRssi})"
        binding.tvPeerId.text = "Found ID: ${reading.peerId ?: "unknown"}"
        binding.progressSignal.setIndicatorColor(color)
        binding.progressSignal.setProgressCompat(progress, true)
    }

    override fun onSignalLost() {
        showSearching()
        binding.tvStatus.text = "FREEZING"
        binding.tvDistance.text = "Signal lost. Walk around slowly."
    }

    override fun onError(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        binding.btnFind.text = "Start Finding"
        updateWarning()
    }

    // ---------- Warnings ----------

    private fun updateWarning() {
        val stillMissing = PermissionHelper.missing(
            this,
            (PermissionHelper.requiredForProtect() + PermissionHelper.requiredForFind()).distinct().toTypedArray()
        )
        if (stillMissing.isEmpty()) permissionDenied = false

        when {
            !PermissionHelper.isBluetoothEnabled(this) -> showWarning(
                "Bluetooth is turned off. FindIt needs it to work.",
                "Open Bluetooth settings"
            ) { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }

            permissionDenied -> showWarning(
                "Permission denied. FindIt cannot work without Bluetooth and notification permissions.",
                "Open app settings"
            ) {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.fromParts("package", packageName, null))
                )
            }

            else -> binding.cardWarning.visibility = View.GONE
        }
    }

    private fun showWarning(text: String, buttonText: String, action: () -> Unit) {
        binding.tvWarning.text = text
        binding.btnWarningAction.text = buttonText
        warningAction = action
        binding.cardWarning.visibility = View.VISIBLE
    }
}