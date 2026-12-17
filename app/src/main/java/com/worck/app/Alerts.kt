package com.worck.app

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class AlertKind(val title: String, val detail: String, val defaultTime: LocalTime?, val tab: Int) {
    EVENT("Upcoming events", "1 week, 2 days and 1 day before. Repeats in the evening until you confirm", LocalTime.of(10, 0), 4),
    MORNING("Morning plan", "On working days, what's planned for the day", LocalTime.of(9, 45), 0),
    BLOCK_REMINDER("Before a block", "At the time you pick on each block", null, 0),
    BLOCK_FINISHED("Block finished", "Asks if it's done or needs 30 more minutes", null, 0),
    NOTHING_LOGGED("Nothing logged", "On working days, only if the day is empty", LocalTime.of(17, 0), 0),
    OVERTIME("Daily limit crossed", "On working days, once you log past your hours", null, 0),
    DEADLINE("Client deadline", "2 days before, and on the day", LocalTime.of(10, 0), 2),
    WEEKLY("Weekly summary", "On your last working day", LocalTime.of(17, 30), 3);

    fun isOn(context: Context) = prefs(context).getBoolean("$name.on", true)
    fun setOn(context: Context, on: Boolean) = prefs(context).edit().putBoolean("$name.on", on).apply()
    fun time(context: Context): LocalTime =
        prefs(context).getString("$name.time", null)?.let(LocalTime::parse) ?: defaultTime ?: LocalTime.NOON
    fun setTime(context: Context, time: LocalTime) = prefs(context).edit().putString("$name.time", time.toString()).apply()

    companion object {
        fun prefs(context: Context) = context.getSharedPreferences("alerts", Context.MODE_PRIVATE)
    }
}

data class Alert(val id: String, val kind: AlertKind, val at: LocalDateTime, val title: String, val body: String, val jobID: String? = null, val stage: Int = 0)

/** Remembers which event alerts were answered, so they stop coming back. */
object EventAlerts {
    /** Days before the event. */
    val STAGES = listOf(7, 2, 1)

    private fun prefs(context: Context) = context.getSharedPreferences("events", Context.MODE_PRIVATE)

    fun id(jobID: String, stage: Int) = "event-$jobID-$stage"

    /** Answers are tied to the event's start, so moving the event asks again. */
    fun isConfirmed(context: Context, job: Job, stage: Int) = prefs(context).getString("confirmed-${job.id}-$stage", null) == job.start

    fun laterTime(context: Context, jobID: String, stage: Int): LocalDateTime? =
        prefs(context).getString("later-$jobID-$stage", null)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }

    fun confirm(context: Context, jobID: String, stage: Int) {
        val job = Store.book.value.job(jobID)
        if (job != null) prefs(context).edit().putString("confirmed-$jobID-$stage", job.start).apply()
        close(context, jobID, stage)
        Alerts.refresh(context)
    }

    fun remindLater(context: Context, jobID: String, stage: Int, now: LocalDateTime = LocalDateTime.now()) {
        prefs(context).edit().putString("later-$jobID-$stage", now.plusHours(3).truncatedTo(ChronoUnit.MINUTES).toString()).apply()
        close(context, jobID, stage)
        Alerts.refresh(context)
    }

    fun close(context: Context, jobID: String, stage: Int) = NotificationManagerCompat.from(context).cancel(id(jobID, stage), 1)
}

/**
 * One alarm is set, for whichever alert comes next. When it rings, the alert is
 * worked out from the work as it is at that moment, so it is never out of date.
 */
object Alerts {
    private const val CHANNEL = "worck"

    fun open(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Worck", NotificationManager.IMPORTANCE_HIGH)
        channel.description = "Plans, reminders, deadlines and overtime"
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Call after anything changed. */
    fun refresh(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        AlertKind.prefs(context).edit().putString("seenUntil", now.toString()).apply()
        overtime(context, now)?.let { show(context, it) }
        val finished = Store.book.value.jobs.filter { it.isDone && it.day >= now.toLocalDate().minusDays(1) }
        val manager = NotificationManagerCompat.from(context)
        finished.forEach { job ->
            (listOf("start-${job.id}", "end-${job.id}") + EventAlerts.STAGES.map { EventAlerts.id(job.id, it) }).forEach { manager.cancel(it, 1) }
        }
        setAlarm(context, now)
    }

    /** Shows what came due since last time, then waits for the next one. */
    fun showDue(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        val seen = AlertKind.prefs(context).getString("seenUntil", null)?.let(LocalDateTime::parse) ?: now
        // After a long time switched off, only the last two hours still matter.
        val from = maxOf(seen, now.minusHours(2))
        upcoming(context, Store.book.value, from).filter { it.at <= now }.forEach { show(context, it) }
        AlertKind.prefs(context).edit().putString("seenUntil", now.toString()).apply()
        setAlarm(context, now)
    }

    private fun setAlarm(context: Context, now: LocalDateTime) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, AlertReceiver::class.java).setAction("due"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val next = upcoming(context, Store.book.value, now).minOfOrNull { it.at }
        if (next == null) {
            alarms.cancel(intent)
            return
        }
        val millis = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val exact = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        if (exact) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, intent)
    }

    // ------------------------------------------------------------ What to say, and when

    /** Every alert after [from], a week and a bit ahead for the daily ones. */
    fun upcoming(context: Context, book: Book, from: LocalDateTime): List<Alert> {
        fun isOn(kind: AlertKind) = kind.isOn(context)
        fun at(kind: AlertKind, day: LocalDate) = LocalDateTime.of(day, kind.time(context))
        val alerts = mutableListOf<Alert>()

        // Three per event. Each comes back once in the evening if nobody answered
        // it, or three hours later when that was asked for.
        if (isOn(AlertKind.EVENT)) for (job in book.planned.filter { it.startsAt > from }) {
            for (stage in EventAlerts.STAGES) {
                if (EventAlerts.isConfirmed(context, job, stage)) continue
                val first = at(AlertKind.EVENT, job.day.minusDays(stage.toLong()))
                val text = when (stage) { 7 -> "in 1 week"; 1 -> "tomorrow"; else -> "in $stage days" }
                for (time in listOfNotNull(first, first.plusHours(8), EventAlerts.laterTime(context, job.id, stage))) {
                    if (time < job.startsAt) alerts += Alert(EventAlerts.id(job.id, stage), AlertKind.EVENT, time,
                        "${book.fullTitle(job)} is $text", "${eventDetail(book, job)}. ${Mood.line(context, AlertLines.event)}", job.id, stage)
                }
            }
        }

        for (job in book.jobs.filter { it.isOpen }) {
            val client = book.clientOf(job)?.let { "${it.name}. " }.orEmpty()
            if (isOn(AlertKind.BLOCK_REMINDER) && job.status == Status.PLANNED && job.reminder >= 0) {
                val title = book.fullTitle(job) + when (job.reminder) { 0 -> " starts now"; 1440 -> " is tomorrow"; else -> " in ${durationText(job.reminder)}" }
                alerts += Alert("start-${job.id}", AlertKind.BLOCK_REMINDER, job.startsAt.minusMinutes(job.reminder.toLong()),
                    title, client + Mood.line(context, AlertLines.blockReminder), job.id)
            }
            if (isOn(AlertKind.BLOCK_FINISHED) && !job.isRunning) {
                alerts += Alert("end-${job.id}", AlertKind.BLOCK_FINISHED, job.endsAt,
                    "${book.fullTitle(job)}: done?", client + Mood.line(context, AlertLines.blockFinished), job.id)
            }
        }

        for (offset in 0L..8L) {
            val day = from.toLocalDate().plusDays(offset)
            if (WorkLimit.isDayOff(day)) continue
            val jobs = book.on(day)
            if (isOn(AlertKind.MORNING)) {
                val open = jobs.filter { it.isOpen }
                val first = open.firstOrNull()
                alerts += if (first == null) {
                    Alert("morning", AlertKind.MORNING, at(AlertKind.MORNING, day), "Nothing planned today", Mood.line(context, AlertLines.emptyMorning))
                } else {
                    Alert("morning", AlertKind.MORNING, at(AlertKind.MORNING, day),
                        "${plural(open.size, "edit")} today, ${hoursText(open.sumOf { it.hours })}",
                        "First: ${book.fullTitle(first)} at ${first.startsAt.clock()}. ${Mood.line(context, AlertLines.morning)}")
                }
            }
            if (isOn(AlertKind.NOTHING_LOGGED) && jobs.none { it.isDone }) {
                alerts += Alert("empty", AlertKind.NOTHING_LOGGED, at(AlertKind.NOTHING_LOGGED, day), "Nothing logged today", Mood.line(context, AlertLines.nothingLogged))
            }
            if (isOn(AlertKind.WEEKLY) && day.dayOfWeek == WorkLimit.lastDay) {
                alerts += Alert("week", AlertKind.WEEKLY, at(AlertKind.WEEKLY, day), "Your week is ready", Mood.line(context, AlertLines.weekly))
            }
        }

        if (isOn(AlertKind.DEADLINE)) {
            for (client in book.clients) {
                val due = client.due ?: continue
                // Days off stay quiet, so the early warning moves to the next working day.
                val early = generateSequence(due.minusDays(2)) { it.plusDays(1) }.first { it == due || !WorkLimit.isDayOff(it) }
                for (day in listOf(early, due).distinct()) {
                    val left = ChronoUnit.DAYS.between(day, due)
                    val text = when (left) { 0L -> "today"; 1L -> "tomorrow"; else -> "in $left days" }
                    alerts += Alert("due-${client.id}", AlertKind.DEADLINE, at(AlertKind.DEADLINE, day), "${client.name} is due $text", Mood.line(context, AlertLines.deadline))
                }
            }
        }
        return alerts.filter { it.at > from }
    }

    /** Once per day, as soon as finished work passes the limit. */
    private fun overtime(context: Context, now: LocalDateTime): Alert? {
        val today = now.toLocalDate()
        if (!AlertKind.OVERTIME.isOn(context) || WorkLimit.isDayOff(today)) return null
        val done = Store.book.value.on(today).filter { it.isDone }.sumOf { it.hours }
        if (done <= WorkLimit.HOURS + 0.01) return null
        val prefs = AlertKind.prefs(context)
        if (prefs.getString("overtimeSentOn", null) == today.toString()) return null
        prefs.edit().putString("overtimeSentOn", today.toString()).apply()
        return Alert("overtime", AlertKind.OVERTIME, now, "${hoursText(WorkLimit.HOURS)} crossed, ${hoursText(done)} logged", Mood.line(context, AlertLines.overtime))
    }

    // ------------------------------------------------------------ Showing

    fun isAllowed(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun show(context: Context, alert: Alert) {
        if (!isAllowed(context)) return
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        fun open(edits: Boolean = false) = Intent(context, MainActivity::class.java).putExtra("tab", alert.kind.tab)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).apply {
                if (alert.kind == AlertKind.EVENT) putExtra("event", alert.jobID).putExtra("stage", alert.stage).putExtra("edits", edits)
            }
        val request = if (alert.kind == AlertKind.EVENT) alert.id.hashCode() else alert.kind.tab
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_alert)
            .setColor(0xFFDB1224.toInt())
            .setContentTitle(alert.title)
            .setContentText(alert.body.trim())
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.body.trim()))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(context, request, open(), flags))
        if (alert.kind == AlertKind.BLOCK_FINISHED && alert.jobID != null) {
            for ((action, label) in listOf("done" to "Done", "more" to "+30 min")) {
                val intent = Intent(context, AlertReceiver::class.java).setAction(action).putExtra("job", alert.jobID)
                builder.addAction(0, label, PendingIntent.getBroadcast(context, (action + alert.jobID).hashCode(), intent, flags))
            }
        }
        if (alert.kind == AlertKind.EVENT && alert.jobID != null) {
            for ((action, label) in listOf("ready" to "I'm ready", "later" to "In 3 hours")) {
                val intent = Intent(context, AlertReceiver::class.java).setAction(action).putExtra("job", alert.jobID).putExtra("stage", alert.stage)
                builder.addAction(0, label, PendingIntent.getBroadcast(context, (action + alert.id).hashCode(), intent, flags))
            }
            builder.addAction(0, "Change", PendingIntent.getActivity(context, ("change" + alert.id).hashCode(), open(edits = true), flags))
        }
        try {
            NotificationManagerCompat.from(context).notify(alert.id, 1, builder.build())
        } catch (_: SecurityException) {
            // Permission was taken away between the check and here.
        }
    }

    fun answer(context: Context, action: String, jobID: String, now: LocalDateTime = LocalDateTime.now()) {
        NotificationManagerCompat.from(context).cancel("end-$jobID", 1)
        Store.edit { book ->
            val job = book.job(jobID) ?: return@edit book
            book.save(if (action == "done") job.copy(status = Status.DONE) else job.copy(minutes = extended(job, now)))
        }
    }

    /** "30 more minutes" counts from now, unless the answer came hours late. */
    fun extended(job: Job, now: LocalDateTime): Int {
        val end = if (now > job.endsAt && Duration.between(job.endsAt, now).toHours() < 3) now else job.endsAt
        val minutes = Duration.between(job.startsAt, end).toMinutes() + 30
        return ((minutes + 14) / 15 * 15).toInt()
    }
}

class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val job = intent.getStringExtra("job")
        when (intent.action) {
            "ready" -> if (job != null) EventAlerts.confirm(context, job, intent.getIntExtra("stage", 1))
            "later" -> if (job != null) EventAlerts.remindLater(context, job, intent.getIntExtra("stage", 1))
            "done", "more" -> if (job != null) Alerts.answer(context, intent.action!!, job)
            else -> Alerts.showDue(context) // the alarm, a restart, or a changed clock
        }
    }
}
