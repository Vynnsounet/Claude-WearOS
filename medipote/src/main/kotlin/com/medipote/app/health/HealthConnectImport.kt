package com.medipote.app.health

import android.content.Context
import androidx.core.content.edit
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.HealthConnectFeatures
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import com.medipote.app.domain.HcSleep
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.medipote.app.data.MeasureType
import com.medipote.app.domain.HcReading
import com.medipote.app.domain.HealthImport
import com.medipote.app.repository
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.reflect.KClass

/**
 * Reads, on request, what the watch's own health app shares with Health Connect (Android's health store, on the phone):
 * heart rate, oxygen, breathing and blood pressure. Read only, nothing leaves the phone, no Internet.
 */
object HealthConnectImport {
    private const val PREFS = "health_connect"
    private const val KEY_LAST = "last_import"
    private const val KEY_STATUS = "status"
    private const val KEY_STAGES = "sleep_stages_v1"
    private const val KEY_HEART = "heart_minute_v1"
    private const val MAX_DAYS = 7L
    private const val MAX_PER_KIND = 200
    private const val MAX_HEART_RECORDS = 30000

    private val KINDS: List<KClass<out Record>> = listOf(
        HeartRateRecord::class, OxygenSaturationRecord::class, RespiratoryRateRecord::class, BloodPressureRecord::class,
        SleepSessionRecord::class,
    )
    val PERMISSIONS: Set<String> = KINDS.map { HealthPermission.getReadPermission(it) }.toSet()

    /** Lets the app read in the background (a few times an hour), when this phone's Health Connect offers it. */
    const val BACKGROUND_PERMISSION = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
    private const val WORK = "health_connect_sync"
    private const val EVERY_MINUTES = 30L

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun lastStatus(context: Context): String = prefs(context).getString(KEY_STATUS, "").orEmpty()

    fun lastImport(context: Context): Long = prefs(context).getLong(KEY_LAST, 0L)

    /** Whether Health Connect exists on this phone (built in from Android 14, an app from the Play Store before). */
    fun available(context: Context): Boolean = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    fun requestContract() = PermissionController.createRequestPermissionResultContract()

    suspend fun backgroundAvailable(context: Context): Boolean = runCatching {
        HealthConnectClient.getOrCreate(context).features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }.getOrDefault(false)

    /** What is asked: the reads, and the background read when it exists on this phone. */
    suspend fun wanted(context: Context): Set<String> = if (backgroundAvailable(context)) PERMISSIONS + BACKGROUND_PERMISSION else PERMISSIONS

    /**
     * Plans (or cancels) the automatic reading, about every half hour. It needs the person to have imported once,
     * and the background permission; without it, the import still happens at each opening of the app.
     */
    suspend fun schedule(context: Context) {
        val app = context.applicationContext
        val work = WorkManager.getInstance(app)
        val on = lastImport(app) > 0L && available(app) && BACKGROUND_PERMISSION in granted(app)
        if (on) {
            work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<HealthSyncWorker>(EVERY_MINUTES, TimeUnit.MINUTES).build())
        } else {
            work.cancelUniqueWork(WORK)
        }
    }

    suspend fun granted(context: Context): Set<String> =
        runCatching { HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions() }.getOrDefault(emptySet())

    /** Reads what is new since the last import (7 days at most) and records it; returns a sentence for the person. */
    suspend fun import(context: Context): String {
        val app = context.applicationContext
        val message = runCatching { run(app) }.getOrElse { "Impossible de lire Health Connect pour l'instant." }
        prefs(app).edit { putString(KEY_STATUS, message) }
        return message
    }

    private suspend fun run(app: Context): String {
        if (!available(app)) return "Health Connect n'est pas disponible sur ce téléphone."
        val client = HealthConnectClient.getOrCreate(app)
        val granted = client.permissionController.getGrantedPermissions()
        val allowed = KINDS.filter { HealthPermission.getReadPermission(it) in granted }
        if (allowed.isEmpty()) return "MédiPote n'a pas encore l'autorisation de lire Health Connect."
        val now = Instant.now()
        // Once per change of what is read (hourly heart rate, sleep phases): read the whole week again.
        val migrated = prefs(app).getBoolean(KEY_STAGES, false) && prefs(app).getBoolean(KEY_HEART, false)
        val last = if (migrated) prefs(app).getLong(KEY_LAST, 0L) else 0L
        val since = maxOf(now.minus(Duration.ofDays(MAX_DAYS)), if (last > 0) Instant.ofEpochMilli(last).minus(Duration.ofHours(6)) else Instant.EPOCH)
        val zone = ZoneId.systemDefault()
        val readings = ArrayList<HcReading>()
        val sessions = ArrayList<HcSleep>()
        for (kind in allowed) {
            if (kind == SleepSessionRecord::class) sessions += readSleep(client, since, now) else readings += read(client, kind, since, now, zone)
        }
        val repo = app.repository
        var added = 0
        var nights = 0
        repo.update { state ->
            val (withMeasures, n) = HealthImport.merge(state, readings, zone)
            val (withNights, k) = HealthImport.mergeSleep(withMeasures, sessions, zone)
            added = n
            nights = k
            HealthImport.compactHeartRate(withNights, repo.now())
        }
        repo.flush()
        prefs(app).edit { putLong(KEY_LAST, now.toEpochMilli()).putBoolean(KEY_STAGES, true).putBoolean(KEY_HEART, true) }
        val parts = listOfNotNull(
            if (added > 0) "$added mesure${if (added > 1) "s" else ""}" else null,
            if (nights > 0) "$nights nuit${if (nights > 1) "s" else ""} de sommeil" else null,
        )
        val main = when {
            parts.isNotEmpty() -> parts.joinToString(" et ") + " importée${if (added + nights > 1) "s" else ""} depuis Health Connect."
            readings.isEmpty() && sessions.isEmpty() -> "Rien de nouveau dans Health Connect. Vérifie que l'appli de ta montre y partage ses mesures."
            else -> "Tout était déjà importé."
        }
        // Say why the sleep is missing, rather than staying silent.
        val sleepNote = when {
            SleepSessionRecord::class !in allowed ->
                " Le sommeil n'est pas autorisé : dans Health Connect › Autorisations des applis › MédiPote, active « Sommeil »."
            nights > 0 -> ""
            sessions.isEmpty() -> " Aucune nuit de sommeil trouvée dans Health Connect sur les 7 derniers jours."
            else -> " ${sessions.size} session${if (sessions.size > 1) "s" else ""} de sommeil trouvée${if (sessions.size > 1) "s" else ""}, " +
                "mais déjà notée${if (sessions.size > 1) "s" else ""} dans MédiPote ou trop courte${if (sessions.size > 1) "s" else ""} (moins de 3 h)."
        }
        // Whether the watch gave the phases (light, deep, REM) at all.
        val phases = repo.state.value.sleep.count { it.staged }
        val phaseNote = when {
            SleepSessionRecord::class !in allowed || sessions.isEmpty() -> ""
            phases > 0 -> " Phases du sommeil (léger, profond, paradoxal) disponibles pour $phases nuit${if (phases > 1) "s" else ""}."
            else -> " La montre n'a pas partagé les phases du sommeil (léger, profond, paradoxal) : seules les heures de coucher et de réveil sont reprises."
        }
        return main + sleepNote + phaseNote
    }

    private suspend fun readSleep(client: HealthConnectClient, since: Instant, until: Instant): List<HcSleep> {
        val sessions = ArrayList<SleepSessionRecord>()
        var token: String? = null
        do {
            val response = client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.between(since, until), pageSize = 200, pageToken = token))
            sessions += response.records
            token = response.pageToken
        } while (token != null && sessions.size < 200)
        return sessions.map { r ->
            val asleep = setOf(
                SleepSessionRecord.STAGE_TYPE_SLEEPING, SleepSessionRecord.STAGE_TYPE_LIGHT, SleepSessionRecord.STAGE_TYPE_DEEP, SleepSessionRecord.STAGE_TYPE_REM,
            )
            HcSleep(
                id = "hc-sleep-${r.metadata.id}", start = r.startTime, end = r.endTime,
                firstAsleep = r.stages.filter { it.stage in asleep }.minOfOrNull { it.startTime },
                stages = r.stages.mapNotNull { st ->
                    when (st.stage) {
                        SleepSessionRecord.STAGE_TYPE_LIGHT -> com.medipote.app.data.SleepStageType.LIGHT
                        SleepSessionRecord.STAGE_TYPE_DEEP -> com.medipote.app.data.SleepStageType.DEEP
                        SleepSessionRecord.STAGE_TYPE_REM -> com.medipote.app.data.SleepStageType.REM
                        else -> null
                    }?.let { com.medipote.app.domain.HcStage(it, st.startTime, st.endTime) }
                },
                awake = r.stages.filter { it.stage == SleepSessionRecord.STAGE_TYPE_AWAKE || it.stage == SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED }.map { it.startTime to it.endTime },
            )
        }
    }

    private suspend fun read(client: HealthConnectClient, kind: KClass<out Record>, since: Instant, until: Instant, zone: ZoneId): List<HcReading> {
        val records = ArrayList<Record>()
        var token: String? = null
        do {
            val response = client.readRecords(
                ReadRecordsRequest(kind, TimeRangeFilter.between(since, until), pageSize = 500, pageToken = token),
            )
            records += response.records
            token = response.pageToken
        } while (token != null && records.size < if (kind == HeartRateRecord::class) MAX_HEART_RECORDS else MAX_PER_KIND * 10)
        return when (kind) {
            HeartRateRecord::class -> HealthImport.heartRateReadings(
                records.filterIsInstance<HeartRateRecord>().flatMap { r -> r.samples.map { it.time to it.beatsPerMinute } },
            )
            OxygenSaturationRecord::class -> records.filterIsInstance<OxygenSaturationRecord>().takeLast(MAX_PER_KIND).map {
                HcReading(MeasureType.OXYGEN, "hc-spo2-${it.metadata.id}", it.time, it.percentage.value)
            }
            RespiratoryRateRecord::class -> records.filterIsInstance<RespiratoryRateRecord>().takeLast(MAX_PER_KIND).map {
                HcReading(MeasureType.RESPIRATION, "hc-resp-${it.metadata.id}", it.time, it.rate)
            }
            else -> records.filterIsInstance<BloodPressureRecord>().takeLast(MAX_PER_KIND).map {
                HcReading(MeasureType.BLOOD_PRESSURE, "hc-bp-${it.metadata.id}", it.time, it.systolic.inMillimetersOfMercury, it.diastolic.inMillimetersOfMercury)
            }
        }
    }
}

/** The automatic reading of Health Connect, about every half hour: only when the background permission is there. */
class HealthSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        // Without the background permission, a read would only fail: leave the last message as it was.
        if (HealthConnectImport.BACKGROUND_PERMISSION !in HealthConnectImport.granted(app)) return Result.success()
        HealthConnectImport.import(app)
        return Result.success()
    }
}
