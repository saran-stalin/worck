package com.worck.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.util.AtomicFile
import androidx.annotation.DrawableRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.math.roundToInt

// ---------------------------------------------------------------- Shared types

/** Work saved under an older type keeps its old name. */
val TYPES = listOf("Talking Head", "Reel", "Montage", "Motion Graphics", "Design", "Script Writing", "Discussion", "Shooting")

enum class Status(val label: String) {
    PLANNED("Planned"), IN_PROGRESS("In progress"), DONE("Done"), NEEDS_REVIEW("Needs review");

    companion object {
        fun from(label: String) = entries.firstOrNull { it.label.equals(label.trim(), ignoreCase = true) } ?: DONE
    }
}

/** Names are stored in the Google Sheet, so they must not change. */
enum class AppUsed(val label: String, @DrawableRes val icon: Int) {
    CLAUDE("Claude", R.drawable.app_claude),
    CHATGPT("ChatGPT", R.drawable.app_chatgpt),
    GEMINI("Gemini", R.drawable.app_gemini),
    AFTER_EFFECTS("After Effects", R.drawable.app_aftereffects),
    PREMIERE("Premiere Pro", R.drawable.app_premiere),
    PHOTOSHOP("Photoshop", R.drawable.app_photoshop),
    BROWSER("Browser", R.drawable.app_browser);

    companion object {
        fun parse(names: String): List<AppUsed> {
            val wanted = names.split(",").map { it.trim().lowercase() }
            return entries.filter { it.label.lowercase() in wanted }
        }
    }
}

/** Sunday first, like the week chart. */
val WEEK: List<DayOfWeek> = DayOfWeek.entries.sortedBy { it.value % 7 }

/** Hours a day and working days. Asked once when Worck is first opened, and kept in Settings. */
object WorkLimit {
    val CHOICES = 1..16
    var HOURS by mutableDoubleStateOf(8.0)
        private set
    var days by mutableStateOf(WEEK.toSet() - DayOfWeek.SUNDAY)
        private set
    /** False until the person has chosen. */
    var isChosen by mutableStateOf(false)
        private set
    private fun prefs(context: Context) = context.getSharedPreferences("work", Context.MODE_PRIVATE)

    fun open(context: Context) {
        val prefs = prefs(context)
        isChosen = prefs.contains("hours")
        HOURS = prefs.getInt("hours", 8).coerceIn(CHOICES).toDouble()
        val saved = prefs.getStringSet("days", null)?.mapNotNull { name -> WEEK.firstOrNull { it.name == name } }?.toSet()
        days = saved?.takeIf { it.isNotEmpty() } ?: (WEEK.toSet() - DayOfWeek.SUNDAY)
    }

    fun set(context: Context, hours: Int, days: Set<DayOfWeek>) {
        prefs(context).edit().putInt("hours", hours).putStringSet("days", days.map { it.name }.toSet()).apply()
        open(context)
    }

    fun isDayOff(day: LocalDate) = day.dayOfWeek !in days
    /** The latest working day before the next week starts. */
    val lastDay: DayOfWeek get() = WEEK.last { it in days }
    fun hours(day: LocalDate) = if (isDayOff(day)) 0.0 else HOURS
}

/** Upper case, the way the sheet script writes them. */
fun newId(): String = UUID.randomUUID().toString().uppercase()

fun durationText(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "${m}m"
        m == 0 -> "${h}h"
        else -> "${h}h ${m}m"
    }
}

fun hoursText(hours: Double) = durationText((hours * 60).roundToInt())

fun LocalDate.show(pattern: String): String = format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
fun LocalDateTime.clock(): String = format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
fun LocalDate.weekStart(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
fun plural(count: Int, word: String) = "$count $word${if (count == 1) "" else "s"}"

// ---------------------------------------------------------------- Models

@Serializable
data class Client(
    val id: String = newId(),
    val name: String,
    val pattern: Int = 0,
    /** yyyy-MM-dd */
    val deadline: String? = null,
    /** Empty for a main client. */
    val parentID: String = "",
    /** File name in the logos folder. Stays on this phone. */
    val logo: String? = null
) {
    val isSub get() = parentID.isNotEmpty()
    val due: LocalDate? get() = deadline?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val initials get() = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase()
}

/** One block of work: planned, logged, or a round of client corrections on another job. */
@Serializable
data class Job(
    val id: String = newId(),
    /** Local date and time, such as 2026-12-15T21:00 */
    val start: String,
    val minutes: Int = 60,
    val clientID: String = "",
    val task: String,
    val type: String = TYPES[0],
    val status: Status = Status.DONE,
    val originalID: String = "",
    val apps: List<AppUsed> = emptyList(),
    val notes: String = "",
    /** Minutes before the start, or -1 for no reminder. */
    val reminder: Int = -1
) {
    val startsAt: LocalDateTime get() = LocalDateTime.parse(start)
    val endsAt: LocalDateTime get() = startsAt.plusMinutes(minutes.toLong())
    val day: LocalDate get() = startsAt.toLocalDate()
    /**
     * A task that was started and not ended yet. It is stored as one minute.
     */
    val isRunning get() = status == Status.IN_PROGRESS && minutes <= 1
    /** Running tasks count once they have ended. */
    val hours get() = if (isRunning) 0.0 else minutes / 60.0
    val isDone get() = status == Status.DONE
    val isOpen get() = status == Status.PLANNED || status == Status.IN_PROGRESS
    val isCorrection get() = originalID.isNotEmpty()

    fun ended(now: LocalDateTime = LocalDateTime.now()) = copy(minutes = minutesBetween(startsAt, now), status = Status.DONE)

    fun toggled(now: LocalDateTime = LocalDateTime.now()) = copy(
        status = if (!isDone) Status.DONE else if (startsAt > now) Status.PLANNED else Status.IN_PROGRESS
    )
}

/** Whole minutes, at least one. */
fun minutesBetween(start: LocalDateTime, end: LocalDateTime) = maxOf((Duration.between(start, end).seconds / 60.0).roundToInt(), 1)

/** Past 12 hours the End button was most likely forgotten, so the time has to be entered. */
fun canEndNow(start: LocalDateTime, now: LocalDateTime = LocalDateTime.now()) = start <= now && now <= start.plusHours(12)

/** What was last seen of a job or client, and whether the sheet still needs it. */
@Serializable
data class SyncRecord(
    val id: String,
    val kind: String,
    val content: String,
    val updated: Long,
    val pending: Boolean,
    val removed: Boolean = false
)

/** Everything the app knows. It is replaced as a whole, never edited in place. */
@Serializable
data class Book(
    val clients: List<Client> = emptyList(),
    val jobs: List<Job> = emptyList(),
    val records: List<SyncRecord> = emptyList()
) {
    private val clientsById by lazy { clients.associateBy { it.id } }
    private val jobsById by lazy { jobs.associateBy { it.id } }
    private val rounds by lazy {
        jobs.filter { it.isCorrection }.groupBy { it.originalID }
            .mapValues { (_, list) -> list.sortedWith(compareBy({ it.start }, { it.id })) }
    }

    fun client(id: String) = clientsById[id]
    fun job(id: String) = jobsById[id]
    fun clientOf(job: Job) = clientsById[job.clientID]
    fun mainOf(client: Client) = clientsById[client.parentID] ?: client
    fun subsOf(client: Client) = clients.filter { it.parentID == client.id }.sortedBy { it.name.lowercase() }
    val mainClients get() = clients.filter { it.parentID !in clientsById }.sortedBy { it.name.lowercase() }
    val sortedClients get() = mainClients.flatMap { listOf(it) + subsOf(it) }

    fun displayName(client: Client) = clientsById[client.parentID]?.let { "${it.name} · ${client.name}" } ?: client.name

    fun correctionsOf(job: Job) = rounds[job.id].orEmpty()
    fun correctionNumber(job: Job): Int? =
        jobsById[job.originalID]?.let { original -> correctionsOf(original).indexOfFirst { it.id == job.id } + 1 }?.takeIf { it > 0 }

    /** For notifications, where there is no badge beside the title. */
    fun fullTitle(job: Job) = correctionNumber(job)?.let { "${job.task}, correction $it" } ?: job.task

    fun on(day: LocalDate) = jobs.filter { it.day == day }.sortedBy { it.start }
    /** A task still running from an earlier day stays on Today until it is ended. */
    fun onToday(today: LocalDate) = jobs.filter { it.day == today || it.isRunning }.sortedBy { it.start }
    val planned get() = jobs.filter { it.status == Status.PLANNED }.sortedBy { it.start }

    // Changes

    fun save(job: Job): Book {
        // Corrections always carry their job's name, client and type.
        val others = jobs.filter { it.id != job.id }.map {
            if (it.originalID == job.id) it.copy(task = job.task, clientID = job.clientID, type = job.type) else it
        }
        return copy(jobs = others + job)
    }

    /** Corrections of a deleted job stay, because their hours were worked. */
    fun deleteJob(id: String) = copy(
        jobs = jobs.filter { it.id != id }.map { if (it.originalID == id) it.copy(originalID = "") else it }
    )

    fun save(client: Client) = copy(clients = clients.filter { it.id != client.id } + client)

    /** Logged work stays without a client, and sub-clients become main clients. */
    fun deleteClient(id: String) = copy(
        clients = clients.filter { it.id != id }.map { if (it.parentID == id) it.copy(parentID = "") else it },
        jobs = jobs.map { if (it.clientID == id) it.copy(clientID = "") else it }
    )
}

// ---------------------------------------------------------------- Storage

/** Holds the book in memory and keeps one JSON file in step with it. */
object Store {
    private val json = Json { ignoreUnknownKeys = true }
    private val writer = Executors.newSingleThreadExecutor()
    private val state = MutableStateFlow(Book())
    private lateinit var app: Context
    private lateinit var file: AtomicFile

    val book: StateFlow<Book> get() = state
    val logos get() = File(app.filesDir, "logos").apply { mkdirs() }

    fun open(context: Context) {
        app = context.applicationContext
        val path = File(app.filesDir, "worck.json")
        file = AtomicFile(path)
        if (!path.exists()) return
        runCatching { json.decodeFromString<Book>(file.readFully().decodeToString()) }
            .onSuccess { state.value = it }
            // Keep an unreadable file for rescue. Starting empty cannot delete
            // anything in the sheet, because the sync records are gone as well.
            .onFailure { path.copyTo(File(app.filesDir, "worck-unreadable.json"), overwrite = true) }
    }

    /** A change made by the person using the app. */
    fun edit(change: (Book) -> Book) {
        replace(change)
        Alerts.refresh(app)
        SheetSync.workChanged(app)
    }

    /** A change that should not itself start a sync. */
    @Synchronized
    fun replace(change: (Book) -> Book) {
        val next = change(state.value)
        if (next == state.value) return
        state.value = next
        writer.execute {
            // Only the newest version matters.
            if (next !== state.value) return@execute
            val bytes = json.encodeToString(next).encodeToByteArray()
            val stream = file.startWrite()
            runCatching { stream.write(bytes) }.onSuccess { file.finishWrite(stream) }.onFailure { file.failWrite(stream) }
        }
    }
}
