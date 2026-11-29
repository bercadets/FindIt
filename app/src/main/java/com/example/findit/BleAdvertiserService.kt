package com.example.findit

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.ParcelUuid
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.util.UUID
import kotlin.random.Random

/** Converts bytes to a text like "3FA9C2B1". */
fun ByteArray.toHexId(): String = joinToString("") { "%02X".format(it) }

class BleAdvertiserService : Service() {

    companion object {
        const val ACTION_START = "com.example.findit.action.START"
        const val ACTION_STOP = "com.example.findit.action.STOP"

        /** Our custom 128-bit Service UUID. The scanner filters on this. */
        val SERVICE_UUID: UUID = UUID.fromString("7b3f1c2e-5a4d-4e8b-9c6f-2d1a0b9e8f47")

        /** 0xFFFF is the "for testing" company ID, fine for a school project. */
        const val MANUFACTURER_ID = 0xFFFF

        private const val CHANNEL_ID = "findit_protect"
        private const val NOTIFICATION_ID = 1001
        private const val TAG = "FindIt"
        private const val PREFS = "findit_prefs"
        private const val KEY_ID = "findit_id"

        @Volatile
        var isRunning: Boolean = false
            private set

        /** MainActivity sets this to be told when the service starts or stops. */
        @Volatile
        var stateListener: ((Boolean) -> Unit)? = null

        /** Unique 8-character ID, created once per install and then remembered. */
        fun getOrCreateId(context: Context): String {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val existing = prefs.getString(KEY_ID, null)
            if (existing != null) return existing
            val newId = Random.nextBytes(4).toHexId()
            prefs.edit().putString(KEY_ID, newId).apply()
            return newId
        }

        private fun idToBytes(id: String): ByteArray =
            id.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }

    private var advertiser: BluetoothLeAdvertiser? = null

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            Log.d(TAG, "Advertising started")
            isRunning = true
            stateListener?.invoke(true)
        }

        override fun onStartFailure(errorCode: Int) {
            Log.e(TAG, "Advertising failed, code=$errorCode")
            toast("Could not start broadcasting (error $errorCode).")
            shutDown()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutDown()
            return START_NOT_STICKY
        }
        startAsForeground()
        startAdvertising()
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "FindIt Protect Mode", NotificationManager.IMPORTANCE_LOW)
                .apply { description = "Shown while this phone can be found by FindIt" }
        )

        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, BleAdvertiserService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("FindIt Protect Mode is ON")
            .setContentText("This phone can be found nearby. ID: ${getOrCreateId(this)}")
            .setContentIntent(openApp)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        )
    }

    @SuppressLint("MissingPermission")
    private fun startAdvertising() {
        if (!PermissionHelper.hasAll(this, PermissionHelper.requiredForProtect())) {
            toast("FindIt is missing permissions.")
            shutDown()
            return
        }
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !adapter.isEnabled) {
            toast("Bluetooth is off.")
            shutDown()
            return
        }
        val leAdvertiser = adapter.bluetoothLeAdvertiser
        if (leAdvertiser == null) {
            toast("This phone cannot broadcast Bluetooth LE.")
            shutDown()
            return
        }
        advertiser = leAdvertiser

        // BALANCED = ~250 ms between broadcasts: smooth meter, still low battery.
        // For even lower drain, switch to ADVERTISE_MODE_LOW_POWER (~1 s interval).
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(false)
            .setTimeout(0)
            .build()

        // Must fit in 31 bytes: UUID (18) + our ID (8) + flags (3) = 29
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addServiceUuid(ParcelUuid(SERVICE_UUID))
            .addManufacturerData(MANUFACTURER_ID, idToBytes(getOrCreateId(this)))
            .build()

        try {
            leAdvertiser.startAdvertising(settings, data, advertiseCallback)
        } catch (e: SecurityException) {
            Log.e(TAG, "No permission to advertise", e)
            shutDown()
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopAdvertising() {
        try {
            advertiser?.stopAdvertising(advertiseCallback)
        } catch (e: SecurityException) {
            Log.e(TAG, "No permission to stop advertising", e)
        }
        advertiser = null
    }

    private fun shutDown() {
        stopAdvertising()
        isRunning = false
        stateListener?.invoke(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun toast(message: String) =
        Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()

    override fun onDestroy() {
        stopAdvertising()
        isRunning = false
        super.onDestroy()
    }
}