package com.example.findit

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.findit.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity(), BleScannerManager.Listener {

    private lateinit var binding: ActivityMainBinding
    private lateinit var scanner: BleScannerManager

    private enum class Pending { PROTECT, FIND }
    private var pending: Pending? = null
    private var permissionDenied = false
    private var warningAction: (() -> Unit)? = null

    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                updateWarning()
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                if (state == BluetoothAdapter.STATE_OFF) {
                    stopFinding()
                    if (binding.switchProtect.isChecked) {
                        binding.switchProtect.isChecked = false
                        showProtectState(false)
                    }
                }
            }
        }
    }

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
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        scanner = BleScannerManager(this, this)
        val myId = BleAdvertiserService.getOrCreateId(this)
        binding.tvMyId.text = "Your FindIt ID: $myId"

        val copyAction = View.OnClickListener {
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("FindIt ID", myId)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(this, "ID copied to clipboard!", Toast.LENGTH_SHORT).show()
        }
        binding.layoutMyId.setOnClickListener(copyAction)
        binding.btnCopyId.setOnClickListener(copyAction)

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
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        registerReceiver(bluetoothStateReceiver, filter)
    }

    override fun onResume() {
        super.onResume()
        showProtectState(BleAdvertiserService.isRunning)
        updateWarning()
    }

    override fun onStop() {
        super.onStop()
        BleAdvertiserService.stateListener = null
        unregisterReceiver(bluetoothStateReceiver)
        stopFinding()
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
        if (running) {
            binding.tvProtectStatus.text = "Status: ON (Broadcasting)"
            binding.tvProtectStatus.setTextColor(ContextCompat.getColor(this, R.color.status_on_text))
            binding.tvProtectStatus.backgroundTintList =
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.status_on_bg))
        } else {
            binding.tvProtectStatus.text = "Status: OFF"
            binding.tvProtectStatus.setTextColor(ContextCompat.getColor(this, R.color.status_off_text))
            binding.tvProtectStatus.backgroundTintList =
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.status_off_bg))
        }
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
        val targetId = binding.etTargetId.text?.toString()?.trim()
        scanner.targetId = targetId
        if (scanner.start()) {
            binding.etTargetId.isEnabled = false
            binding.btnFind.text = "Stop Finding"
            binding.btnFind.setIconResource(R.drawable.ic_stop)
            showSearching()
        }
    }

    private fun stopFinding() {
        scanner.stop()
        binding.etTargetId.isEnabled = true
        binding.btnFind.text = "Start Finding"
        binding.btnFind.setIconResource(R.drawable.ic_search)
        binding.tvStatus.text = "READY"
        binding.tvStatus.setTextColor(ContextCompat.getColor(this, R.color.freezing_gray))
        binding.tvDistance.text = "Distance: -"
        binding.tvRssi.text = "Signal: -"
        binding.tvPeerId.text = "Found ID: -"
        binding.progressSignal.setProgressCompat(0, true)
    }

    private fun showSearching() {
        val gray = ContextCompat.getColor(this, R.color.freezing_gray)
        val target = scanner.targetId
        binding.tvStatus.text = if (!target.isNullOrEmpty()) "LOOKING FOR $target..." else "SEARCHING..."
        binding.tvStatus.setTextColor(gray)
        binding.tvDistance.text = "Distance: -"
        binding.tvRssi.text = "Signal: -"
        binding.progressSignal.setIndicatorColor(gray)
        binding.progressSignal.setProgressCompat(0, true)
    }

    // ---------- Scanner callbacks ----------

    override fun onReading(reading: BleScannerManager.Reading) {
        val rssi = reading.smoothedRssi
        // Same signal bands as before, with clearer words and a tip
        val (label, tip, colorRes) = when {
            rssi >= -55 -> Triple("RIGHT HERE", "Within arm's reach. Check bags and pockets.", R.color.hot_red)
            rssi >= -70 -> Triple("VERY CLOSE", "Look around you.", R.color.warm_orange)
            rssi >= -85 -> Triple("NEARBY", "In this area. Walk slowly.", R.color.cold_blue)
            else -> Triple("FAR AWAY", "Weak signal. Try another spot.", R.color.freezing_gray)
        }
        val color = ContextCompat.getColor(this, colorRes)

        // Map -100 dBm (far) .. -40 dBm (very close) onto 0..100
        val progress = (((rssi + 100) * 100) / 60).coerceIn(0, 100)

        binding.tvStatus.text = label
        binding.tvStatus.setTextColor(color)
        binding.tvDistance.text = "About ${"%.1f".format(reading.distanceMeters)} m away\n$tip"
        binding.tvRssi.text = "Signal: $rssi dBm (${reading.rawRssi} raw)"
        binding.tvPeerId.text = "Found ID: ${reading.peerId ?: "unknown"}"
        binding.progressSignal.setIndicatorColor(color)
        binding.progressSignal.setProgressCompat(progress, true)
    }

    override fun onSignalLost() {
        showSearching()
        binding.tvStatus.text = "SIGNAL LOST"
        binding.tvDistance.text = "Walk around slowly to find it again."
    }

    override fun onError(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        binding.btnFind.text = "Start Finding"
        binding.btnFind.setIconResource(R.drawable.ic_search)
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
                "Open Settings"
            ) { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }

            permissionDenied -> showWarning(
                "Permission denied. FindIt cannot work without Bluetooth and notification permissions.",
                "Open App Settings"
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
