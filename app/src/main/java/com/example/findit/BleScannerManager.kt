package com.example.findit

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.ParcelUuid
import android.util.Log
import kotlin.math.pow
import kotlin.math.roundToInt

class BleScannerManager(
    private val context: Context,
    private val listener: Listener
) {

    interface Listener {
        fun onReading(reading: Reading)
        fun onSignalLost()
        fun onError(message: String)
    }

    data class Reading(
        val rawRssi: Int,
        val smoothedRssi: Int,
        val distanceMeters: Double,
        val peerId: String?
    )

    companion object {
        private const val TAG = "FindIt"

        /** How many recent readings to average. */
        const val SMOOTHING_WINDOW = 5

        /** Expected RSSI at exactly 1 meter. CALIBRATE THIS (see Step 5). */
        const val TX_POWER_AT_1M = -65

        /** Path-loss exponent: 2.0 = open space, 2.5-3.0 = indoors with walls. */
        const val PATH_LOSS_EXPONENT = 2.5

        /** No packets for this long = signal lost. */
        const val LOST_TIMEOUT_MS = 5000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val window = ArrayDeque<Int>()
    private var lastSeenMs = 0L
    private var scanner: BluetoothLeScanner? = null

    var isScanning: Boolean = false
        private set

    var targetId: String? = null

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val peerId = result.scanRecord
                ?.getManufacturerSpecificData(BleAdvertiserService.MANUFACTURER_ID)
                ?.toHexId()

            val currentTarget = targetId?.trim()
            if (!currentTarget.isNullOrEmpty()) {
                if (!peerId.equals(currentTarget, ignoreCase = true)) {
                    return
                }
            }

            lastSeenMs = SystemClock.elapsedRealtime()

            // Moving average over the last few readings
            window.addLast(result.rssi)
            if (window.size > SMOOTHING_WINDOW) window.removeFirst()
            val smoothed = window.average().roundToInt()

            // d = 10 ^ ((TxPower - RSSI) / (10 * n))
            val distance = 10.0.pow((TX_POWER_AT_1M - smoothed) / (10.0 * PATH_LOSS_EXPONENT))

            listener.onReading(Reading(result.rssi, smoothed, distance, peerId))
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "Scan failed, code=$errorCode")
            isScanning = false
            handler.removeCallbacks(lostChecker)
            listener.onError("Scan failed (error $errorCode). Try again in a few seconds.")
        }
    }

    /** Runs every second; reports "lost" if no packet arrived recently. */
    private val lostChecker = object : Runnable {
        override fun run() {
            if (!isScanning) return
            val silentFor = SystemClock.elapsedRealtime() - lastSeenMs
            if (window.isNotEmpty() && silentFor > LOST_TIMEOUT_MS) {
                window.clear()
                listener.onSignalLost()
            }
            handler.postDelayed(this, 1000)
        }
    }

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (isScanning) return true

        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !adapter.isEnabled) {
            listener.onError("Bluetooth is off.")
            return false
        }
        if (!PermissionHelper.hasAll(context, PermissionHelper.requiredForFind())) {
            listener.onError("FindIt is missing permissions.")
            return false
        }
        val leScanner = adapter.bluetoothLeScanner
        if (leScanner == null) {
            listener.onError("Bluetooth scanner is not available.")
            return false
        }

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(BleAdvertiserService.SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        window.clear()
        try {
            leScanner.startScan(listOf(filter), settings, scanCallback)
        } catch (e: SecurityException) {
            listener.onError("No permission to scan.")
            return false
        }

        scanner = leScanner
        isScanning = true
        lastSeenMs = SystemClock.elapsedRealtime()
        handler.postDelayed(lostChecker, 1000)
        return true
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        handler.removeCallbacks(lostChecker)
        if (isScanning) {
            try {
                scanner?.stopScan(scanCallback)
            } catch (e: SecurityException) {
                Log.e(TAG, "No permission to stop scan", e)
            }
        }
        isScanning = false
        scanner = null
        window.clear()
    }
}