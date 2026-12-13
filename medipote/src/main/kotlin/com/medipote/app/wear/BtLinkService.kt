package com.medipote.app.wear

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.medipote.app.R
import com.medipote.sync.BtPhoneHandler
import com.medipote.sync.BtPhoneSide
import com.medipote.sync.BtProtocol
import com.medipote.sync.WatchAction
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The direct Bluetooth link with the watch (see [BtProtocol]), for watches that cannot be linked
 * through Google's data layer. Off by default; the person turns it on in Settings › Montre.
 * It only listens: the watch opens a short connection, now and then, to hand over what it did
 * and to fetch the current state. Nothing goes through the Internet.
 */
class BtLinkService : Service() {
    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var running = false
    @Volatile private var server: BluetoothServerSocket? = null
    private var worker: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!BtLink.enabled(this) || !BtLink.hasPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        runCatching { goForeground() }.onFailure {
            // Not allowed to start in the foreground right now: the app will try again when opened.
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            running = true
            worker = Thread({ loop() }, "medipote-bt-link").also { it.isDaemon = true; it.start() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        runCatching { server?.close() }
        scheduler.shutdownNow()
        super.onDestroy()
    }

    private fun goForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Lien avec la montre", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Garde le lien Bluetooth avec la montre ouvert. Aucun son, aucune vibration."
                setShowBadge(false)
            },
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("MédiPote est relié à ta montre")
            .setContentText("Lien Bluetooth direct, sans Internet. Se coupe dans Paramètres › Montre.")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification,
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0,
        )
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun loop() {
        while (running) {
            try {
                val adapter = getSystemService(BluetoothManager::class.java)?.adapter
                if (adapter == null || !adapter.isEnabled) {
                    Thread.sleep(RETRY_MS)
                    continue
                }
                val socket = adapter.listenUsingRfcommWithServiceRecord(BtProtocol.SERVICE_NAME, BtProtocol.SERVICE_UUID)
                server = socket
                BtLink.setStatus(this, "En attente de la montre")
                while (running) {
                    val client = socket.accept()
                    serve(client)
                }
            } catch (_: InterruptedException) {
                return
            } catch (e: IOException) {
                // Bluetooth turned off, or the socket was closed: start over a bit later.
                if (running) runCatching { Thread.sleep(RETRY_MS) }
            } catch (e: SecurityException) {
                BtLink.setStatus(this, "Autorisation Bluetooth manquante")
                stopSelf()
                return
            } finally {
                runCatching { server?.close() }
                server = null
            }
        }
    }

    private fun serve(client: BluetoothSocket) {
        // A silent watch must not keep the phone waiting.
        val cut = scheduler.schedule({ runCatching { client.close() } }, EXCHANGE_TIMEOUT_S, TimeUnit.SECONDS)
        try {
            val app = applicationContext
            var payload: WatchLink.Payload? = null
            val handler = object : BtPhoneHandler {
                override fun onHello(hello: Char) {
                    WatchLink.onHello(app, handlesReminders = hello == '1' || hello == '2', ringsExtras = hello == '2')
                }

                override fun onAction(action: WatchAction): Boolean = WatchLink.record(app, action)

                override fun snapshotJson(): String? {
                    payload = runCatching { WatchLink.payload(app) }.getOrNull()
                    return payload?.json
                }

                override fun petPng(): ByteArray? = payload?.png
            }
            val handled = BtPhoneSide.serve(client.inputStream, client.outputStream, handler)
            BtLink.setStatus(app, "Dernier échange avec la montre réussi", success = true)
            if (handled > 0) runCatching { com.medipote.app.widget.Widgets.requestUpdate(app) }
        } catch (_: IOException) {
            // The watch went away mid-way: it will try again, and what it sent twice is ignored.
        } finally {
            cut.cancel(false)
            runCatching { client.close() }
        }
    }

    private companion object {
        const val CHANNEL = "bt_link"
        const val NOTIFICATION_ID = 7301
        const val RETRY_MS = 20_000L
        const val EXCHANGE_TIMEOUT_S = 25L
    }
}

/** The switch for the direct Bluetooth link, and how it is going. */
object BtLink {
    private const val PREFS = "watch_bt"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_STATUS = "status"
    private const val KEY_LAST_OK = "last_ok"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun lastSuccess(context: Context): Long = prefs(context).getLong(KEY_LAST_OK, 0L)

    fun status(context: Context): String = prefs(context).getString(KEY_STATUS, "").orEmpty()

    internal fun setStatus(context: Context, status: String, success: Boolean = false) {
        prefs(context).edit {
            putString(KEY_STATUS, status)
            if (success) putLong(KEY_LAST_OK, System.currentTimeMillis())
        }
    }

    /** Bluetooth's "nearby devices" permission, asked at run time from Android 12; earlier versions grant it at install. */
    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit { putBoolean(KEY_ENABLED, on) }
        if (on) start(context) else stop(context)
    }

    /** Starts the listening service when the link is on (from the app being opened, or a restart of the phone). */
    fun start(context: Context) {
        val app = context.applicationContext
        if (!enabled(app) || !hasPermission(app)) return
        runCatching { ContextCompat.startForegroundService(app, Intent(app, BtLinkService::class.java)) }
    }

    fun stop(context: Context) {
        val app = context.applicationContext
        runCatching { app.stopService(Intent(app, BtLinkService::class.java)) }
    }
}
