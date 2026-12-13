package com.medipote.wear

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.medipote.sync.BtProtocol
import com.medipote.sync.BtWatchSide
import com.medipote.sync.BtWatchSink
import com.medipote.sync.WatchSync
import java.io.IOException
import java.time.LocalTime
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The direct Bluetooth link with the phone (see [BtProtocol]): for a watch that cannot be linked
 * through Google's data layer. The watch opens a short connection to the phone app now and then,
 * hands over what was done on the wrist, and receives the current state. No Internet.
 */
object BtLink {
    private const val PREFS = "bt"
    private const val KEY_LAST_ADDRESS = "address"
    private const val KEY_LAST_OK = "last_ok"
    private const val EVERY_MS = 30 * 60_000L
    private const val CONNECT_TIMEOUT_S = 20L
    private const val MAX_DEVICES = 5

    private val io = Executors.newSingleThreadExecutor()
    private val watchdog = ScheduledThreadPoolExecutor(1).apply { removeOnCancelPolicy = true }
    private val queued = AtomicBoolean(false)
    private val _status = MutableStateFlow("")

    /** A short sentence about how the link is going, for the screen shown while the watch is not linked. */
    val status: StateFlow<String> = _status.asStateFlow()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Syncs in the background; does nothing when one is already running. */
    fun syncAsync(context: Context, then: (() -> Unit)? = null) {
        val app = context.applicationContext
        // Several requests in a row (a few taps, a restart) become a single exchange.
        if (queued.getAndSet(true)) {
            then?.invoke()
            return
        }
        io.execute {
            queued.set(false)
            try {
                runCatching { sync(app) }
            } finally {
                then?.invoke()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun sync(app: Context): Boolean {
        run {
            val adapter = app.getSystemService(BluetoothManager::class.java)?.adapter
            when {
                adapter == null -> return fail("Pas de Bluetooth sur cette montre")
                !adapter.isEnabled -> return fail("Bluetooth éteint sur la montre")
                !hasPermission(app) -> return fail("Autorise « Appareils à proximité » pour MédiPote")
            }
            val store = app.store
            val bonded = adapter!!.bondedDevices.orEmpty()
            if (bonded.isEmpty()) return fail("Aucun téléphone associé en Bluetooth")
            val last = prefs(app).getString(KEY_LAST_ADDRESS, null)
            val candidates = bonded.sortedBy { device ->
                when {
                    device.address == last -> 0
                    device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.PHONE -> 1
                    else -> 2
                }
            }.take(MAX_DEVICES)
            _status.value = "Recherche du téléphone…"
            val sink = object : BtWatchSink {
                override fun onSnapshot(json: String) { WatchSync.decodeSnapshot(json)?.let(store::onSnapshot) }
                override fun onPet(png: ByteArray) = store.onPet(png)
                override fun onConfirmed(actionId: String) = store.confirm(actionId)
            }
            for (device in candidates) {
                if (exchange(device, WearLink.helloChar(app), store, sink)) {
                    prefs(app).edit { putString(KEY_LAST_ADDRESS, device.address).putLong(KEY_LAST_OK, System.currentTimeMillis()) }
                    Reminders.schedule(app)
                    _status.value = "Relié au téléphone à ${LocalTime.now().withSecond(0).withNano(0)}"
                    return true
                }
            }
            return fail("Téléphone introuvable. Active « Lien Bluetooth direct » dans MédiPote › Paramètres › Montre")
        }
    }

    private fun fail(message: String): Boolean {
        _status.value = message
        return false
    }

    @SuppressLint("MissingPermission")
    private fun exchange(device: BluetoothDevice, hello: Char, store: WearStore, sink: BtWatchSink): Boolean {
        val socket = try {
            device.createRfcommSocketToServiceRecord(BtProtocol.SERVICE_UUID)
        } catch (_: IOException) {
            return false
        }
        val cut = watchdog.schedule({ runCatching { socket.close() } }, CONNECT_TIMEOUT_S, TimeUnit.SECONDS)
        return try {
            socket.connect()
            BtWatchSide.request(socket.outputStream, hello, store.state.value.pending)
            BtWatchSide.readResponse(socket.inputStream, sink)
        } catch (_: IOException) {
            false
        } finally {
            cut.cancel(false)
            runCatching { socket.close() }
        }
    }

    /** The next periodic sync, about every half hour. Inexact: the system may group it with others. */
    fun scheduleNext(context: Context) {
        val app = context.applicationContext
        runCatching {
            val alarms = app.getSystemService(AlarmManager::class.java)
            val intent = PendingIntent.getBroadcast(
                app, 3001, Intent(app, BtSyncReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + EVERY_MS, intent)
        }
    }
}

/** The periodic wake-up: one exchange with the phone, then the next one is planned. */
class BtSyncReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        BtLink.scheduleNext(context)
        BtLink.syncAsync(context) { pending.finish() }
    }
}
