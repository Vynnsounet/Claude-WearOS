package com.medipote.app.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.medipote.app.MainActivity
import com.medipote.app.R
import com.medipote.app.data.AppState
import com.medipote.app.domain.Schedule
import com.medipote.app.repository
import com.medipote.app.ui.components.hourMinute
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AlarmKind { DOSE, FOLLOW_UP, APPOINTMENT, WATER, STOCK, TEST, PRN_CHECK, SLEEP, SNOOZE, RENEWAL, RITUAL, RECAP, PRODUCT, SUPPORT, WIND_DOWN, RESUME, CHECKUP, WINDOW_END, VACCINE, DAY_END, PILL_LIMIT, MDPH }

/** One planned alarm. [ref] identifies what it is about (an appointment id, for instance). */
data class AlarmSpec(val kind: AlarmKind, val time: LocalDateTime, val ref: String = "") {
    val key: String get() = "$kind|$time|$ref"

    companion object {
        fun parse(key: String): AlarmSpec? = runCatching {
            val (kind, time, ref) = key.split('|', limit = 3)
            AlarmSpec(AlarmKind.valueOf(kind), LocalDateTime.parse(time), ref)
        }.getOrNull()
    }
}

/** Decides which alarms should exist; pure so it can be unit-tested. */
object ReminderPlanner {
    const val FOLLOW_UP_MINUTES = 30L
    private const val WINDOW_HOURS = 48L
    private val STOCK_CHECK: LocalTime = LocalTime.of(10, 0)

    /** How long before a window closes its reminder rings. */
    const val WINDOW_END_MINUTES = 30L

    /** When the end-of-window reminder of [o] rings; null for a fixed dose, or a window too short to be reminded in. */
    fun windowEndReminder(o: com.medipote.app.domain.DoseOccurrence): LocalDateTime? {
        val end = o.windowEnd ?: return null
        val at = end.minusMinutes(WINDOW_END_MINUTES)
        return at.takeIf { !it.isBefore(o.scheduled.plusMinutes(15)) }
    }

    fun plan(state: AppState, now: LocalDateTime): List<AlarmSpec> {
        if (!state.onboarded || !state.settings.notificationsEnabled) return emptyList()
        val alarms = mutableListOf<AlarmSpec>()

        // Doses (pill included), grouped by time, plus a follow-up 30 min later.
        val times = Schedule.upcoming(state.treatments, now.minusMinutes(FOLLOW_UP_MINUTES), WINDOW_HOURS)
            .map { it.scheduled }.distinct()
        for (time in times) {
            if (time.isAfter(now)) alarms += AlarmSpec(AlarmKind.DOSE, time)
            val follow = time.plusMinutes(FOLLOW_UP_MINUTES)
            // Rings 30 minutes after the dose; [ref] keeps the dose time it is about. A time window has its own
            // reminder before it closes, so only fixed doses get this one.
            val fixed = Schedule.occurrencesOn(state.treatments, time.toLocalDate()).any { it.scheduled == time && !it.dose.isWindow }
            if (fixed && state.settings.followUpReminder && follow.isAfter(now)) alarms += AlarmSpec(AlarmKind.FOLLOW_UP, follow, time.toString())
        }

        // Time windows: one quiet reminder shortly before each closes, if the person asked for it and the dose isn't taken.
        val taken = state.doseLogs.mapTo(HashSet()) { it.key }
        for (d in -1..1) {
            Schedule.occurrencesOn(state.treatments, now.toLocalDate().plusDays(d.toLong()))
                .filter { it.dose.isWindow && it.dose.remindEnd && it.key !in taken }
                .forEach { o ->
                    val at = windowEndReminder(o) ?: return@forEach
                    if (at.isAfter(now)) alarms += AlarmSpec(AlarmKind.WINDOW_END, at, o.scheduled.toString())
                }
        }

        // The tasks of the disability file that have a date: a small word that morning, if they are not done.
        state.mdph?.tasks?.filter { !it.done && it.due != null }?.forEach { t ->
            val at = t.due!!.atTime(9, 0)
            if (at.isAfter(now) && at.isBefore(now.plusDays(3))) alarms += AlarmSpec(AlarmKind.MDPH, at, t.id)
        }

        // The pill: a word shortly before the time it can still be taken without losing protection, and one when that time has passed.
        for (d in -1..1) {
            Schedule.occurrencesOn(state.treatments, now.toLocalDate().plusDays(d.toLong()))
                .filter { it.treatment.pill != null && it.key !in taken }
                .forEach { o ->
                    val type = com.medipote.app.domain.PillMissed.typeOf(o.treatment)
                    val soon = com.medipote.app.domain.PillMissed.soonAt(o.scheduled, type)
                    val limit = com.medipote.app.domain.PillMissed.deadline(o.scheduled, type)
                    if (soon.isAfter(now) && soon.isAfter(o.scheduled.plusMinutes(FOLLOW_UP_MINUTES))) alarms += AlarmSpec(AlarmKind.PILL_LIMIT, soon, "soon|${o.scheduled}")
                    if (limit.isAfter(now)) alarms += AlarmSpec(AlarmKind.PILL_LIMIT, limit, "late|${o.scheduled}")
                }
        }

        // Reminders put off from their notification, while their doses aren't given.
        val given = state.doseLogs.mapTo(HashSet()) { it.key }
        for (s in state.snoozes) {
            if (!s.until.isAfter(now)) continue
            val pending = Schedule.occurrencesOn(state.treatments, s.doseTime.toLocalDate()).any { it.scheduled == s.doseTime && it.key !in given }
            if (pending) alarms += AlarmSpec(AlarmKind.SNOOZE, s.until, s.doseTime.toString())
        }

        // Appointments: every reminder still ahead.
        for (a in state.appointments) {
            for (minutes in a.reminderMinutes) {
                val t = a.dateTime.minusMinutes(minutes.toLong())
                if (t.isAfter(now)) alarms += AlarmSpec(AlarmKind.APPOINTMENT, t, "${a.id}:$minutes")
            }
        }

        // Water, over the next two days.
        val water = state.settings.water
        if (water.enabled) {
            for (d in 0..1) {
                val date = now.toLocalDate().plusDays(d.toLong())
                water.reminderMinutes.map { date.atTime(it / 60, it % 60) }
                    .filter { it.isAfter(now) }
                    .forEach { alarms += AlarmSpec(AlarmKind.WATER, it) }
            }
        }

        // "Did it help?" an hour after an as-needed intake, when the user asked for it.
        for (intake in state.prnIntakes) {
            if (!intake.askRelief || intake.relief != null) continue
            val t = intake.takenAt.plusMinutes(com.medipote.app.domain.Prn.RELIEF_CHECK_MINUTES)
            if (t.isAfter(now)) alarms += AlarmSpec(AlarmKind.PRN_CHECK, t, intake.id)
        }

        // "How did you sleep?" in the morning, while the night isn't logged.
        val sleep = state.settings.sleep
        if (sleep.reminder) {
            for (d in 0..1) {
                val date = now.toLocalDate().plusDays(d.toLong())
                val t = date.atTime(sleep.reminderMinute / 60, sleep.reminderMinute % 60)
                if (t.isAfter(now) && state.sleep.none { it.date == date }) alarms += AlarmSpec(AlarmKind.SLEEP, t)
            }
        }

        // A soft word in the evening to get ready for sleep.
        val dayEnd = state.settings.dayEnd.enabled
        if (sleep.windDown && !dayEnd) {
            for (d in 0..1) {
                val date = now.toLocalDate().plusDays(d.toLong())
                val t = date.atTime(sleep.windDownMinute / 60, sleep.windDownMinute % 60)
                if (t.isAfter(now)) alarms += AlarmSpec(AlarmKind.WIND_DOWN, t)
            }
        }

        // Period product: time to change it, then the longest time it should be worn.
        state.productSession?.let { s ->
            val change = com.medipote.app.domain.PeriodCare.changeAt(s)
            val max = com.medipote.app.domain.PeriodCare.maxAt(s)
            if (change.isAfter(now)) alarms += AlarmSpec(AlarmKind.PRODUCT, change, "remind")
            if (max.isAfter(now) && max.isAfter(change)) alarms += AlarmSpec(AlarmKind.PRODUCT, max, "max")
        }

        // "Ask me again in a while", when the user asked for it.
        state.supportFollowUp?.let { if (it.isAfter(now)) alarms += AlarmSpec(AlarmKind.SUPPORT, it) }

        // Morning and evening rituals, while not done that day.
        val rituals = state.settings.rituals
        for (d in 0..1) {
            val date = now.toLocalDate().plusDays(d.toLong())
            listOf(
                Triple(com.medipote.app.domain.RitualKind.MORNING, rituals.morningReminder, rituals.morningMinute),
                Triple(com.medipote.app.domain.RitualKind.EVENING, rituals.eveningReminder, rituals.eveningMinute),
            ).forEach { (kind, on, minute) ->
                val t = date.atTime(minute / 60, minute % 60)
                // The single end-of-day reminder replaces the evening ritual's own.
                if (on && !(dayEnd && kind == com.medipote.app.domain.RitualKind.EVENING) && t.isAfter(now) && com.medipote.app.domain.Rituals.key(date, kind) !in state.game.ritualsDone) {
                    alarms += AlarmSpec(AlarmKind.RITUAL, t, kind.name)
                }
            }
        }

        // One single reminder at the end of the day: « Noter ma journée ».
        if (dayEnd) {
            for (d in 0..1) com.medipote.app.domain.DayEnd.alarmAt(state, now.toLocalDate().plusDays(d.toLong()), now)?.let { alarms += AlarmSpec(AlarmKind.DAY_END, it) }
        }

        // The weekly recap, on Sunday at 19:00.
        if (rituals.weeklyRecap) {
            var sunday = now.toLocalDate().with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SUNDAY)).atTime(19, 0)
            if (!sunday.isAfter(now)) sunday = sunday.plusWeeks(1)
            alarms += AlarmSpec(AlarmKind.RECAP, sunday)
        }

        // Prescriptions to renew: at 10:00 on the reminder day.
        for (doc in state.documents) {
            val day = com.medipote.app.domain.Renewals.reminderDate(doc) ?: continue
            val t = day.atTime(STOCK_CHECK)
            if (t.isAfter(now)) alarms += AlarmSpec(AlarmKind.RENEWAL, t, doc.id)
        }

        // Regular check-ups: a soft reminder at 10:00 on the day each one is due.
        for (c in state.checkups) {
            if (!c.remind) continue
            val due = com.medipote.app.domain.Checkups.due(c) ?: continue
            val t = due.atTime(STOCK_CHECK)
            if (t.isAfter(now)) alarms += AlarmSpec(AlarmKind.CHECKUP, t, c.id)
        }

        // Vaccines of the season (flu, Covid-19): a soft word on 15 October if this season's is not done.
        com.medipote.app.domain.Vaccines.seasonReminders(state, now).forEach { (t, id) -> alarms += AlarmSpec(AlarmKind.VACCINE, t, id) }

        // Low stock: a daily reminder at 10:00 until a box is bought.
        if (state.treatments.any { it.isLowStock }) {
            val today = now.toLocalDate().atTime(STOCK_CHECK)
            alarms += AlarmSpec(AlarmKind.STOCK, if (today.isAfter(now)) today else today.plusDays(1))
        }
        return paused(state, quiet(state, alarms), now)
    }

    /**
     * A pause: the soft reminders (and the doses only if the person said so) stay quiet until the end of
     * the pause; a silent alarm at its end plans everything again. Appointments are never paused.
     */
    private fun paused(state: AppState, alarms: List<AlarmSpec>, now: LocalDateTime): List<AlarmSpec> {
        val p = state.settings.pause
        val until = p.until ?: return alarms
        if (!com.medipote.app.domain.Pause.active(p, now)) return alarms
        return alarms.filter { a -> !a.time.isBefore(until) || !com.medipote.app.domain.Pause.silences(p, a.kind) } +
            AlarmSpec(AlarmKind.RESUME, until)
    }

    /**
     * Quiet hours: gentle reminders don't ring at night. A water reminder is simply skipped; the others
     * wait for the end of the night. Doses, appointments, snoozes and timers are never touched.
     */
    private fun quiet(state: AppState, alarms: List<AlarmSpec>): List<AlarmSpec> {
        val q = state.settings.quiet
        if (!q.enabled) return alarms
        return alarms.mapNotNull { a ->
            when {
                !q.contains(a.time) -> a
                a.kind == AlarmKind.WATER || a.kind == AlarmKind.WIND_DOWN -> null
                a.kind in setOf(AlarmKind.STOCK, AlarmKind.RENEWAL, AlarmKind.CHECKUP, AlarmKind.VACCINE, AlarmKind.RITUAL, AlarmKind.RECAP, AlarmKind.SLEEP, AlarmKind.DAY_END, AlarmKind.MDPH) -> a.copy(time = q.endAfter(a.time))
                else -> a
            }
        }.distinctBy { it.key }
    }
}

object Notifications {
    // Version 2 channels: high importance (pop-up), sound and vibration. Android never lets an app
    // raise the importance of an existing channel, so the old ones are replaced, not updated.
    const val CHANNEL_DOSES = "doses_v2"
    const val CHANNEL_APPOINTMENTS = "appointments_v2"
    const val CHANNEL_WATER = "water_v2"
    const val CHANNEL_STOCK = "stock_v2"
    const val CHANNEL_SLEEP = "sleep_v2"
    const val CHANNEL_RITUALS = "rituals_v2"
    const val CHANNEL_PERIOD = "period_v2"
    const val CHANNEL_SUPPORT = "support_v1"
    const val PRODUCT_ID = 2010
    private val OLD_CHANNELS = listOf("dose_reminders", "appointments", "water", "stock", "sleep")
    val ALL_CHANNELS = listOf(CHANNEL_DOSES, CHANNEL_APPOINTMENTS, CHANNEL_WATER, CHANNEL_STOCK, CHANNEL_SLEEP, CHANNEL_RITUALS, CHANNEL_PERIOD, CHANNEL_SUPPORT)
    private const val SLEEP_ID = 2004
    private const val WIND_DOWN_ID = 2012
    private const val DAY_END_ID = 2013
    private const val PILL_LIMIT_ID = 2014
    private const val WATER_ID = 2001
    private const val STOCK_ID = 2002

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        OLD_CHANNELS.forEach(manager::deleteNotificationChannel)
        val sound = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
        val audio = android.media.AudioAttributes.Builder()
            .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        fun channel(id: String, name: String, desc: String, importance: Int = NotificationManager.IMPORTANCE_HIGH) =
            NotificationChannel(id, name, importance).apply {
                description = desc
                setSound(sound, audio)
                enableVibration(true)
                vibrationPattern = VIBRATION
                enableLights(true)
                lightColor = ACCENT
                setShowBadge(true)
            }
        listOf(
            channel(CHANNEL_DOSES, context.getString(R.string.channel_reminders), context.getString(R.string.channel_reminders_desc)),
            channel(CHANNEL_APPOINTMENTS, "Rendez-vous médicaux", "Rappels avant chaque rendez-vous"),
            channel(CHANNEL_WATER, "Hydratation", "Rappels pour boire de l'eau"),
            channel(CHANNEL_STOCK, "Stock de médicaments", "Médicaments à racheter"),
            channel(CHANNEL_SLEEP, "Sommeil", "Rappel du matin pour noter sa nuit"),
            channel(CHANNEL_RITUALS, "Rituels et récap", "Rituels du matin et du soir, récap de la semaine"),
            channel(CHANNEL_PERIOD, "Protections périodiques", "Quand changer sa serviette, son tampon, sa coupe…"),
            // Gentle: a soft sound, no pop-up over what one is doing.
            channel(CHANNEL_SUPPORT, "Soutien", "Un petit mot « comment ça va ? » quand tu l'as demandé", NotificationManager.IMPORTANCE_DEFAULT),
        ).forEach(manager::createNotificationChannel)
    }

    private val VIBRATION = longArrayOf(0, 350, 200, 350)
    private const val ACCENT = 0xFF2E9E83.toInt()

    /**
     * Channels whose notifications no longer pop up on screen (importance lowered by the user
     * or by the phone): their reminders arrive silently in the notification shade.
     */
    fun quietChannels(context: Context): List<String> {
        val manager = NotificationManagerCompat.from(context)
        // The support follow-up is meant to be gentle: its softer importance is not a problem.
        return ALL_CHANNELS.filter { it != CHANNEL_SUPPORT }.filter { id ->
            val importance = manager.getNotificationChannel(id)?.importance ?: return@filter false
            importance != NotificationManager.IMPORTANCE_NONE && importance < NotificationManager.IMPORTANCE_HIGH
        }
    }

    /** Opens the settings of one channel (to turn "pop-up" and sound back on). */
    fun channelSettingsIntent(context: Context, channel: String = CHANNEL_DOSES): Intent =
        Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, channel)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Permission granted (Android 13+) and notifications not turned off for the app or its reminder channel. */
    fun canPost(context: Context): Boolean {
        val permission = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val manager = NotificationManagerCompat.from(context)
        val channelOn = manager.getNotificationChannel(CHANNEL_DOSES)?.importance != NotificationManager.IMPORTANCE_NONE
        return permission && manager.areNotificationsEnabled() && channelOn
    }

    /** Opens the system screen where the user can turn the app's notifications back on. */
    fun settingsIntent(context: Context): Intent =
        Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun notificationId(time: LocalDateTime): Int = (time.atZone(ZoneId.systemDefault()).toEpochSecond() / 60).toInt()

    /** Extra telling the app which screen to open when the notification is tapped. */
    const val EXTRA_ROUTE = "route"

    private fun post(
        context: Context,
        channel: String,
        id: Int,
        title: String,
        text: String,
        route: String? = null,
        actions: List<NotificationCompat.Action> = emptyList(),
        onWatchToo: Boolean = false,
        /** A reminder only watches from 1.18 ring themselves (pill limit, end of day, MDPH): an older watch keeps getting the phone's copy. */
        extra: Boolean = false,
    ) {
        if (!canPost(context)) return
        // The watch app rings these reminders itself: keep the phone's copy off the watch.
        val phoneOnly = onWatchToo && (if (extra) com.medipote.app.wear.WatchLink.watchRingsExtras(context) else com.medipote.app.wear.WatchLink.watchHandlesReminders(context))
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (route != null) intent.putExtra(EXTRA_ROUTE, route)
        val open = PendingIntent.getActivity(
            context, if (route != null) id else 0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ACCENT)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(if (channel == CHANNEL_APPOINTMENTS) NotificationCompat.CATEGORY_EVENT else NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVibrate(VIBRATION)
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)
            // On the lock screen: a reminder without medication names, until the phone is unlocked.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, channel)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setColor(ACCENT)
                    .setContentTitle("MédiPote")
                    .setContentText("Tu as un rappel. Déverrouille pour le voir.")
                    .build(),
            )
            .setContentIntent(open)
            .setAutoCancel(true)
            .setLocalOnly(phoneOnly)
            .apply { actions.forEach(::addAction) }
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked in the meantime.
        }
    }

    /**
     * The reminder of the doses planned at [time]. [followUp]: asked again later. [closing]: the window of a dose is about
     * to close (the doses whose window closes at that time). [withoutWindows]: the follow-up, which leaves windows to their own reminder.
     */
    fun showDoses(context: Context, state: AppState, time: LocalDateTime, followUp: Boolean, closing: LocalDateTime? = null, withoutWindows: Boolean = false) {
        val taken = state.doseLogs.mapTo(HashSet()) { it.key }
        val doses = Schedule.occurrencesOn(state.treatments, time.toLocalDate())
            .filter { it.scheduled == time && it.key !in taken }
            .filter { closing == null || (it.dose.isWindow && ReminderPlanner.windowEndReminder(it) == closing) }
            .filter { !withoutWindows || !it.dose.isWindow }
        if (doses.isEmpty()) return
        val pet = state.game.petName
        val list = doses.joinToString(", ") { "${it.treatment.displayName} (${it.treatment.unit.format(it.quantity)})" }
        val until = doses.firstNotNullOfOrNull { it.windowEnd }?.format(hourMinute)
        val title = when {
            closing != null -> "Il te reste un peu de temps ⏳"
            followUp -> "$pet ne se sent pas très bien…"
            doses.all { it.dose.isWindow } -> "Tu peux prendre tes médicaments 💊"
            else -> "C'est l'heure des médicaments 💊"
        }
        val text = when {
            closing != null -> "Tu peux encore prendre : $list, jusqu'à $until."
            followUp -> "Tu n'as pas encore donné : $list. Mieux vaut tard que jamais !"
            until != null && doses.all { it.dose.isWindow } -> "$pet attend : $list. Tu as jusqu'à $until."
            else -> "$pet attend : $list"
        }
        val id = notificationId(time)
        post(
            context, CHANNEL_DOSES, id, title, text,
            actions = listOf(
                NotificationActions.action(context, "Pris ✓", NotificationActions.take(context, time, id)),
                NotificationActions.action(context, "+10 min", NotificationActions.snooze(context, time, id, 10)),
                NotificationActions.action(context, "+30 min", NotificationActions.snooze(context, time, id, 30)),
            ),
            onWatchToo = true,
        )
    }

    fun showAppointment(context: Context, state: AppState, ref: String) {
        val id = ref.substringBefore(':')
        val a = state.appointments.firstOrNull { it.id == id } ?: return
        val day = when (a.dateTime.toLocalDate()) {
            LocalDateTime.now().toLocalDate() -> "aujourd'hui"
            LocalDateTime.now().toLocalDate().plusDays(1) -> "demain"
            else -> a.dateTime.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE))
        }
        val details = listOf(a.doctor, a.location).filter { it.isNotBlank() }.joinToString(" · ")
        post(
            context, CHANNEL_APPOINTMENTS, id.hashCode(),
            "Rendez-vous : ${a.title}",
            "$day à ${a.dateTime.format(hourMinute)}" + if (details.isNotEmpty()) " · $details" else "",
        )
    }

    fun showWater(context: Context, state: AppState, now: LocalDateTime) {
        val water = state.settings.water
        val drunk = com.medipote.app.domain.Water.ml(state, now.toLocalDate())
        val goal = com.medipote.app.domain.Water.goalMl(water)
        if (!water.enabled || drunk >= goal) return
        post(
            context, CHANNEL_WATER, WATER_ID, "Un verre d'eau ? 💧",
            "${state.game.petName} a soif ! Tu en es à ${com.medipote.app.domain.Water.progress(drunk, goal)} aujourd'hui.",
            actions = listOf(NotificationActions.action(context, "J'ai bu un verre", NotificationActions.water(context, WATER_ID))),
            onWatchToo = true,
        )
    }

    fun showPrnCheck(context: Context, state: AppState, intakeId: String) {
        val intake = state.prnIntakes.firstOrNull { it.id == intakeId } ?: return
        if (intake.relief != null) return
        val name = state.treatments.firstOrNull { it.id == intake.treatmentId }?.name ?: return
        post(
            context, CHANNEL_DOSES, intakeId.hashCode(),
            "Est-ce que $name a fait effet ?",
            "Note son efficacité en un geste : tes statistiques t'aideront à savoir ce qui marche pour toi.",
            route = "prn_log/${intake.treatmentId}?intake=${intake.id}",
        )
    }

    fun showStock(context: Context, state: AppState) {
        val low = state.treatments.filter { it.isLowStock }
        if (low.isEmpty()) return
        val list = low.joinToString(", ") { t ->
            val left = t.daysLeft?.let { "$it j" } ?: t.stock?.let { t.unit.format(it) }
            if (left == null) t.displayName else "${t.displayName} ($left)"
        }
        post(context, CHANNEL_STOCK, STOCK_ID, "Pense à racheter tes médicaments", "Stock bas : $list.")
    }

    fun showRenewal(context: Context, state: AppState, id: String, now: LocalDateTime) {
        val doc = state.documents.firstOrNull { it.id == id } ?: return
        val until = doc.validUntil ?: return
        post(
            context, CHANNEL_APPOINTMENTS, "renewal:$id".hashCode(),
            "Ordonnance à renouveler 📄",
            "« ${doc.title} » n'est plus valable après le ${until.format(DateTimeFormatter.ofPattern("d MMMM", Locale.FRANCE))}. " +
                "Pense à prendre rendez-vous avec ton médecin.",
            route = "document/$id",
        )
    }

    fun showVaccine(context: Context, state: AppState, id: String, now: LocalDateTime) {
        if (!state.settings.vaccineReminders) return
        val card = com.medipote.app.domain.Vaccines.cards(state, now.toLocalDate()).firstOrNull { it.id == id && it.status == com.medipote.app.domain.VaccineStatus.DUE } ?: return
        post(
            context, CHANNEL_APPOINTMENTS, "vaccine:$id".hashCode(),
            "C'est la saison : ${card.name.lowercase()} 💉",
            "La campagne est ouverte. Parles-en à ton médecin, à ton pharmacien ou à ton infirmier·ère, et note-le dans l'appli quand c'est fait.",
            route = "treatments?card=soins:vaccines",
        )
    }

    fun showCheckup(context: Context, state: AppState, id: String) {
        val c = state.checkups.firstOrNull { it.id == id } ?: return
        post(
            context, CHANNEL_APPOINTMENTS, "checkup:$id".hashCode(),
            "C'est le moment : ${c.title.lowercase()} 🗓️",
            "Ton suivi régulier arrive à échéance. Pense à prendre rendez-vous, et note-le dans l'appli quand c'est fait.",
            route = "treatments?card=soins:agenda",
        )
    }

    fun showProduct(context: Context, state: AppState, ref: String, now: LocalDateTime) {
        val s = state.productSession ?: return
        val p = s.product
        val elapsed = com.medipote.app.domain.PeriodCare.elapsed(s, now)
        // Changed or removed in the meantime: nothing to say.
        if (elapsed.toMinutes() < s.remindMinutes - 1) return
        val worn = com.medipote.app.domain.Prn.formatDuration(elapsed)
        val (title, text) = if (ref == "max") {
            "⚠️ Plus de ${p.maxMinutes / 60} h : change ${p.yours}" to
                if (p.internal) "Au-delà de ${p.maxMinutes / 60} h, le risque de choc toxique augmente. En cas de fièvre, de malaise ou d'éruption, retire ta protection et appelle le 15."
                else "Depuis $worn : pense à la changer pour rester au sec et éviter les irritations."
        } else {
            "${p.emoji} Pense à changer ${p.yours}" to "Depuis $worn (mise en place à ${s.since.toLocalTime().withSecond(0).withNano(0)})."
        }
        post(
            context, CHANNEL_PERIOD, PRODUCT_ID, title, text, route = "suivi",
            actions = listOf(
                NotificationActions.action(context, "J'ai changé ✓", NotificationActions.product(context, NotificationActions.ACTION_PRODUCT_CHANGED)),
                NotificationActions.action(context, "J'ai retiré", NotificationActions.product(context, NotificationActions.ACTION_PRODUCT_REMOVED)),
            ),
            onWatchToo = true,
        )
    }

    /** The "how are you now?" the user asked for after a hard moment. */
    fun showSupportFollowUp(context: Context, state: AppState) {
        post(
            context, CHANNEL_SUPPORT, 2020, "Je pense à toi 🤗",
            "Comment ça va depuis tout à l'heure ? Un petit mot pour toi, si tu veux.",
            route = "support",
        )
    }

    fun showRitual(context: Context, state: AppState, kindName: String, now: LocalDateTime) {
        val kind = runCatching { com.medipote.app.domain.RitualKind.valueOf(kindName) }.getOrNull() ?: return
        if (com.medipote.app.domain.Rituals.done(state.game, now, kind)) return
        val pet = state.game.petName
        post(
            context, CHANNEL_RITUALS, 2005 + kind.ordinal,
            "${kind.emoji} ${kind.label}",
            if (kind == com.medipote.app.domain.RitualKind.MORNING) "30 secondes avec $pet : ta nuit, tes prises du matin, ton humeur."
            else "30 secondes avec $pet : tes prises du soir, ton journal, ton eau.",
            route = "ritual/${kind.name}",
        )
    }

    /** Title, text and route of the pill's own reminders, or null when the pill is not waiting any more. [ref] is « soon|… » or « late|… » plus the planned time. */
    fun pillLimitMessage(state: AppState, ref: String): Triple<String, String, String>? {
        val (which, at) = ref.split('|', limit = 2).let { it.firstOrNull().orEmpty() to it.getOrNull(1).orEmpty() }
        val scheduled = runCatching { LocalDateTime.parse(at) }.getOrNull() ?: return null
        val taken = state.doseLogs.mapTo(HashSet()) { it.key }
        val occ = Schedule.occurrencesOn(state.treatments, scheduled.toLocalDate())
            .firstOrNull { it.treatment.pill != null && it.scheduled == scheduled && it.key !in taken } ?: return null
        val type = com.medipote.app.domain.PillMissed.typeOf(occ.treatment)
        val limit = com.medipote.app.domain.PillMissed.deadline(scheduled, type)
        return if (which == "soon") {
            Triple(
                "Ta pilule : il reste un peu de temps ⏳",
                "Prends-la avant ${limit.format(hourMinute)} pour que ta protection reste intacte.",
                "treatments?card=soins:pill",
            )
        } else {
            Triple(
                "Pilule oubliée ? Voici quoi faire 💊",
                "Le délai est dépassé : prends-la maintenant, puis lis les bons réflexes (préservatif, et une solution si besoin).",
                "pill_missed",
            )
        }
    }

    /** The pill's own reminders: « still time » before the limit, « the time has passed: here is what to do » after it. Only while the pill is not taken. */
    fun showPillLimit(context: Context, state: AppState, ref: String) {
        val (title, text, route) = pillLimitMessage(state, ref) ?: return
        post(context, CHANNEL_DOSES, PILL_LIMIT_ID, title, text, route = route, onWatchToo = true, extra = true)
    }

    fun showMdph(context: Context, state: AppState, taskId: String) {
        val task = state.mdph?.tasks?.firstOrNull { it.id == taskId && !it.done } ?: return
        post(
            context, CHANNEL_APPOINTMENTS, "mdph:$taskId".hashCode(), "Dossier MDPH 🧾", task.text,
            route = "treatments?card=soins:mdph&section=mdph:tasks", onWatchToo = true, extra = true,
        )
    }

    fun showDayEnd(context: Context, state: AppState, now: LocalDateTime) {
        if (!state.settings.dayEnd.enabled || com.medipote.app.domain.DayEnd.noted(state, now.toLocalDate())) return
        post(
            context, CHANNEL_RITUALS, DAY_END_ID, "Ta journée 🌆",
            com.medipote.app.domain.DayEnd.reminderText(state, now.toLocalDate()),
            route = "note_day", onWatchToo = true, extra = true,
        )
    }

    fun showRecap(context: Context, state: AppState, now: LocalDateTime) {
        val week = com.medipote.app.domain.Recaps.pending(state, now) ?: return
        post(
            context, CHANNEL_RITUALS, 2007, "🎁 Ton récap de la semaine est prêt",
            "Tes prises, tes nuits, ton humeur… et un petit mot de ${state.game.petName}.",
            route = "recap/$week",
        )
    }

    fun showSleep(context: Context, state: AppState, now: LocalDateTime) {
        if (!state.settings.sleep.reminder || state.sleep.any { it.date == now.toLocalDate() }) return
        post(
            context, CHANNEL_SLEEP, SLEEP_ID, "Bien dormi ? 🌙",
            "Note ta nuit et tes réveils en quelques secondes : +${com.medipote.app.domain.Rules.SLEEP_BONUS} pts pour ${state.game.petName} et toi.",
            route = "sleep_log",
        )
    }

    fun showWindDown(context: Context, state: AppState) {
        if (!state.settings.sleep.windDown) return
        post(
            context, CHANNEL_SLEEP, WIND_DOWN_ID, "Doucement vers la nuit 🌙",
            "Baisse les lumières, éteins les écrans dans un moment. Une aide t'attend si le sommeil tarde.",
            route = "sleep_tips",
        )
    }

    /** A short confirmation after a notification button, without sound; it goes away by itself. */
    fun confirm(context: Context, id: Int, text: String) {
        if (!canPost(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL_DOSES)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ACCENT)
            .setContentTitle(text)
            .setSilent(true)
            .setLocalOnly(true)
            .setTimeoutAfter(5_000)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (_: SecurityException) {
        }
    }

    /** Posted from the settings so the user can check notifications reach them. */
    fun showTest(context: Context, state: AppState) {
        post(context, CHANNEL_DOSES, 2003, "Test de notification ✅", "${state.game.petName} te dit coucou ! Les rappels de MédiPote arrivent bien.")
    }

    fun cancel(context: Context, time: LocalDateTime) {
        NotificationManagerCompat.from(context).cancel(notificationId(time))
    }

    fun cancelWater(context: Context) = NotificationManagerCompat.from(context).cancel(WATER_ID)
    fun cancelSleep(context: Context) = NotificationManagerCompat.from(context).cancel(SLEEP_ID)
    fun cancelProduct(context: Context) = NotificationManagerCompat.from(context).cancel(PRODUCT_ID)
}

/** Turns the plan into AlarmManager alarms, replacing the previous set. */
object ReminderScheduler {
    private const val PREFS = "alarms"
    private const val KEY_SET = "keys"
    const val EXTRA_KEY = "key"
    private const val FALLBACK_WINDOW_MS = 10 * 60_000L

    fun reschedule(context: Context, state: AppState, now: LocalDateTime = LocalDateTime.now()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getStringSet(KEY_SET, emptySet())!!.forEach { key ->
            pendingIntent(context, key, create = false)?.let {
                alarms.cancel(it)
                it.cancel()
            }
        }
        val plan = ReminderPlanner.plan(state, now)
        for (spec in plan) set(alarms, spec.time, pendingIntent(context, spec.key, create = true)!!)
        prefs.edit { putStringSet(KEY_SET, plan.mapTo(HashSet()) { it.key }) }
    }

    /** Fires a test notification in one minute, through the same alarm path as real reminders. */
    fun scheduleTest(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        val spec = AlarmSpec(AlarmKind.TEST, now.plusMinutes(1).withSecond(0).withNano(0))
        set(context.getSystemService(AlarmManager::class.java), spec.time, pendingIntent(context, spec.key, create = true)!!)
    }

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun set(alarms: AlarmManager, time: LocalDateTime, intent: PendingIntent) {
        val millis = time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
        } else {
            // Never use set()/setAndAllowWhileIdle() here: their default window is 75 % of the
            // time left, so a reminder planned 10 h ahead could arrive 7 h late.
            alarms.setWindow(AlarmManager.RTC_WAKEUP, millis, FALLBACK_WINDOW_MS, intent)
        }
    }

    /** Each alarm gets its own data URI, so pending intents never collide. */
    private fun pendingIntent(context: Context, key: String, create: Boolean): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction("com.medipote.app.REMINDER")
            .setData(("medipote://alarm/" + Uri.encode(key)).toUri())
            .putExtra(EXTRA_KEY, key)
        val flags = PendingIntent.FLAG_IMMUTABLE or
            if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, 0, intent, flags)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val spec = intent.getStringExtra(ReminderScheduler.EXTRA_KEY)?.let(AlarmSpec::parse) ?: return
        if (spec.kind == AlarmKind.TEST) {
            Notifications.showTest(context, context.repository.state.value)
            return
        }
        val repo = context.repository
        val state = repo.state.value
        if (state.settings.notificationsEnabled) {
            when (spec.kind) {
                AlarmKind.DOSE -> Notifications.showDoses(context, state, spec.time, followUp = false)
                AlarmKind.FOLLOW_UP -> Notifications.showDoses(
                    context, state, runCatching { LocalDateTime.parse(spec.ref) }.getOrDefault(spec.time), followUp = true, withoutWindows = true,
                )
                AlarmKind.WINDOW_END -> Notifications.showDoses(
                    context, state, runCatching { LocalDateTime.parse(spec.ref) }.getOrDefault(spec.time), followUp = false, closing = spec.time,
                )
                AlarmKind.APPOINTMENT -> Notifications.showAppointment(context, state, spec.ref)
                AlarmKind.WATER -> Notifications.showWater(context, state, repo.now())
                AlarmKind.STOCK -> Notifications.showStock(context, state)
                AlarmKind.TEST, AlarmKind.RESUME -> Unit
                AlarmKind.PRN_CHECK -> Notifications.showPrnCheck(context, state, spec.ref)
                AlarmKind.SLEEP -> Notifications.showSleep(context, state, repo.now())
                AlarmKind.WIND_DOWN -> Notifications.showWindDown(context, state)
                AlarmKind.RENEWAL -> Notifications.showRenewal(context, state, spec.ref, repo.now())
                AlarmKind.CHECKUP -> Notifications.showCheckup(context, state, spec.ref)
                AlarmKind.VACCINE -> Notifications.showVaccine(context, state, spec.ref, repo.now())
                AlarmKind.RITUAL -> Notifications.showRitual(context, state, spec.ref, repo.now())
                AlarmKind.RECAP -> Notifications.showRecap(context, state, repo.now())
                AlarmKind.DAY_END -> Notifications.showDayEnd(context, state, repo.now())
                AlarmKind.PILL_LIMIT -> Notifications.showPillLimit(context, state, spec.ref)
                AlarmKind.MDPH -> Notifications.showMdph(context, state, spec.ref)
                AlarmKind.PRODUCT -> Notifications.showProduct(context, state, spec.ref, repo.now())
                AlarmKind.SUPPORT -> {
                    Notifications.showSupportFollowUp(context, state)
                    repo.update { com.medipote.app.domain.Support.clearFollowUp(it) }
                }
                AlarmKind.SNOOZE -> {
                    val time = LocalDateTime.parse(spec.ref)
                    repo.update { s -> s.copy(snoozes = s.snoozes.filterNot { it.doseTime == time && !it.until.isAfter(spec.time) }) }
                    Notifications.showDoses(context, repo.state.value, time, followUp = true)
                }
            }
        }
        ReminderScheduler.reschedule(context, state, repo.now())
        // Dose states changed with the time: refresh the home-screen widgets, and the watch.
        com.medipote.app.widget.Widgets.requestUpdate(context)
        com.medipote.app.wear.WatchLink.publish(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    private val expected = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
        "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED", // API 31+
    )

    override fun onReceive(context: Context, intent: Intent) {
        // Exported for system broadcasts only: ignore anything else.
        if (intent.action !in expected) return
        val repo = context.repository
        ReminderScheduler.reschedule(context, repo.state.value, repo.now())
        // The direct Bluetooth link with the watch, when it is on, listens again after a restart or an update.
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) com.medipote.app.wear.BtLink.start(context)
    }
}
