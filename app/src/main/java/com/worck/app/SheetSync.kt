package com.worck.app

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job as Task
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.SecureRandom
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

// ---------------------------------------------------------------- Rows, as the script sends them

@Serializable
data class SheetJob(
    val id: String, val date: String, val start: String, val hours: Double, val client: String = "",
    val clientID: String = "", val task: String, val type: String = "", val status: String = "",
    val correction: String = "", val originalID: String = "", val apps: String = "", val notes: String = "",
    val reminder: Int = -1, val updated: Long = 0
)

@Serializable
data class SheetClient(
    val id: String, val name: String, val main: String = "", val parentID: String = "",
    val deadline: String = "", val pattern: Int = 0, val updated: Long = 0
)

@Serializable
data class SheetDeleted(val id: String, val kind: String, val updated: Long)

@Serializable
data class SyncRequest(val key: String, val jobs: List<SheetJob>, val clients: List<SheetClient>, val deleted: List<SheetDeleted>)

@Serializable
data class SyncReply(
    val ok: Boolean, val error: String = "", val jobs: List<SheetJob> = emptyList(),
    val clients: List<SheetClient> = emptyList(), val deleted: List<SheetDeleted> = emptyList()
)

// ---------------------------------------------------------------- Merging, with no Android in it so it can be tested

/** For any job or client, the latest edit wins. */
object Merge {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val time = DateTimeFormatter.ofPattern("HH:mm")

    fun row(book: Book, client: Client) = SheetClient(
        client.id, client.name, book.client(client.parentID)?.name.orEmpty(), client.parentID, client.deadline.orEmpty(), client.pattern
    )

    fun row(book: Book, job: Job): SheetJob {
        val client = book.clientOf(job)
        return SheetJob(
            job.id, job.day.toString(), job.startsAt.format(time), (job.minutes / 60.0 * 10000).roundToInt() / 10000.0,
            client?.let(book::displayName).orEmpty(), client?.id.orEmpty(), job.task, job.type, job.status.label,
            book.correctionNumber(job)?.toString().orEmpty(), job.originalID,
            AppUsed.entries.filter { it in job.apps }.joinToString(", ") { it.label }, job.notes, job.reminder
        )
    }

    private fun contents(book: Book): Map<String, Pair<String, String>> =
        book.clients.associate { it.id to ("client" to json.encodeToString(row(book, it))) } +
            book.jobs.associate { it.id to ("job" to json.encodeToString(row(book, it))) }

    /** Compares all work with what was last seen and marks the differences. */
    fun noteChanges(book: Book, now: Long): Book {
        val known = book.records.associateByTo(LinkedHashMap()) { it.id }
        val present = contents(book)
        for ((id, value) in present) {
            val (kind, content) = value
            val record = known[id]
            if (record == null) known[id] = SyncRecord(id, kind, content, now, pending = true)
            else if (record.content != content || record.removed) {
                known[id] = record.copy(content = content, updated = maxOf(now, record.updated + 1), pending = true, removed = false)
            }
        }
        for (record in known.values.toList()) {
            if (!record.removed && record.id !in present) {
                known[record.id] = record.copy(removed = true, pending = true, updated = maxOf(now, record.updated + 1))
            }
        }
        return book.copy(records = known.values.toList())
    }

    fun outgoing(book: Book, key: String): SyncRequest {
        val pending = book.records.filter { it.pending }.associateBy { it.id }
        fun stamp(id: String) = pending[id]?.takeIf { !it.removed }?.updated
        return SyncRequest(
            key,
            book.jobs.mapNotNull { job -> stamp(job.id)?.let { row(book, job).copy(updated = it) } },
            book.clients.mapNotNull { client -> stamp(client.id)?.let { row(book, client).copy(updated = it) } },
            pending.values.filter { it.removed }.map { SheetDeleted(it.id, it.kind, it.updated) }
        )
    }

    fun apply(book: Book, reply: SyncReply, sent: SyncRequest, now: Long): Book {
        val known = book.records.associateByTo(LinkedHashMap()) { it.id }

        // Sent and not edited again since: the sheet has it, or has something newer.
        val delivered = sent.jobs.map { it.id to it.updated } + sent.clients.map { it.id to it.updated } + sent.deleted.map { it.id to it.updated }
        for ((id, updated) in delivered) known[id]?.let { if (it.updated == updated) known[id] = it.copy(pending = false) }

        fun isNewer(id: String, updated: Long) = known[id]?.let { updated > it.updated } ?: true

        val clients = book.clients.associateByTo(LinkedHashMap()) { it.id }
        val newClients = reply.clients.filter { isNewer(it.id, it.updated) }
        for (row in newClients) {
            val old = clients[row.id] ?: Client(id = row.id, name = row.name)
            clients[row.id] = old.copy(name = row.name, pattern = row.pattern, deadline = day(row.deadline)?.toString())
        }
        for (row in newClients) {
            // One level of nesting only.
            val parent = clients[row.parentID]?.takeIf { it.id != row.id && clients[it.parentID] == null }
            clients[row.id] = clients.getValue(row.id).copy(parentID = parent?.id.orEmpty())
        }

        val jobs = book.jobs.associateByTo(LinkedHashMap()) { it.id }
        val newJobs = reply.jobs.filter { isNewer(it.id, it.updated) }.mapNotNull { row ->
            val start = day(row.date)?.let { day -> runCatching { LocalDateTime.of(day, LocalTime.parse(row.start)) }.getOrNull() }
            start?.let { row to it }
        }
        for ((row, start) in newJobs) {
            jobs[row.id] = Job(
                row.id, start.toString(), maxOf((row.hours * 60).roundToInt(), 1), row.clientID.takeIf { it in clients }.orEmpty(),
                row.task, row.type, Status.from(row.status), "", AppUsed.parse(row.apps), row.notes, row.reminder
            )
        }
        for ((row, _) in newJobs) {
            if (row.originalID != row.id && row.originalID in jobs) jobs[row.id] = jobs.getValue(row.id).copy(originalID = row.originalID)
        }

        var next = book.copy(clients = clients.values.toList(), jobs = jobs.values.toList())
        for (row in reply.deleted) {
            val record = known[row.id] ?: continue
            if (record.removed || row.updated < record.updated) continue
            next = if (record.kind == "client") next.deleteClient(row.id) else next.deleteJob(row.id)
            known[row.id] = record.copy(removed = true, pending = false, updated = row.updated)
        }

        // What just came in counts as seen, worded the way this phone would word it.
        val stamps = newClients.associate { it.id to it.updated } + newJobs.associate { (row, _) -> row.id to row.updated }
        val content = contents(next)
        for ((id, updated) in stamps) content[id]?.let { (kind, text) -> known[id] = SyncRecord(id, kind, text, updated, pending = false) }

        // Missing from the sheet without having been deleted in an app: this phone's copy goes back up.
        val inSheet = (reply.clients.map { it.id } + reply.jobs.map { it.id } + reply.deleted.map { it.id }).toSet()
        for (record in known.values.toList()) {
            if (!record.removed && !record.pending && record.id !in inSheet) {
                known[record.id] = record.copy(pending = true, updated = maxOf(now, record.updated + 1))
            }
        }
        return noteChanges(next.copy(records = known.values.toList()), now)
    }

    private fun day(text: String) = runCatching { LocalDate.parse(text) }.getOrNull()
}

// ---------------------------------------------------------------- Connection

/** The script's address and secret key. Saved and copied as one link: .../exec?key=... */
data class SheetLink(val url: String, val key: String) {
    val text get() = "$url?key=$key"

    companion object {
        /** Google's own link has no key, so [ownKey] from the script made on this phone is used. */
        fun parse(text: String, ownKey: String = ""): SheetLink? {
            val uri = runCatching { URI(text.trim()) }.getOrNull() ?: return null
            val key = uri.rawQuery?.split("&")?.firstOrNull { it.startsWith("key=") }?.removePrefix("key=") ?: ownKey
            if (key.length < 16 || uri.scheme != "https" || uri.host != "script.google.com" || uri.path?.endsWith("/exec") != true) return null
            return SheetLink("https://script.google.com${uri.path}", key)
        }
    }
}

class SheetProblem(message: String) : Exception(message)

object SheetClientHttp {
    /** Google answers a POST with a redirect to the page that holds the reply. */
    fun send(url: String, request: SyncRequest): SyncReply {
        val post = open(url)
        post.requestMethod = "POST"
        post.doOutput = true
        post.setRequestProperty("Content-Type", "application/json")
        post.outputStream.use { it.write(Merge.json.encodeToString(request).encodeToByteArray()) }

        var answer = post
        var hops = 0
        while (answer.responseCode in 301..308 && hops++ < 5) {
            val next = URL(URL(url), answer.getHeaderField("Location"))
            answer.disconnect()
            answer = open(next.toString())
        }
        val stream = if (answer.responseCode < 400) answer.inputStream else answer.errorStream
        val text = stream?.use { it.readBytes().decodeToString() }.orEmpty()
        val reply = runCatching { Merge.json.decodeFromString<SyncReply>(text) }.getOrNull()
            ?: throw SheetProblem("The sheet did not answer properly. Check that the script is deployed as a web app with access set to Anyone.")
        if (!reply.ok) {
            throw SheetProblem(
                if (reply.error == "wrong key") "The script in your sheet has a different key. Copy the script again, replace the old one, and deploy a new version."
                else "The sheet reported a problem: ${reply.error}"
            )
        }
        return reply
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        connectTimeout = 20_000
        readTimeout = 60_000
    }
}

object SheetSync {
    data class State(
        val link: SheetLink? = null, val isSyncing: Boolean = false, val problem: String? = null,
        val lastSync: Long = 0, val waiting: Int = 0
    )

    private val state = MutableStateFlow(State())
    val status: StateFlow<State> get() = state
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val turn = Mutex()
    private var delayed: Task? = null

    // Private to the app, and left out of backups.
    private fun prefs(context: Context) = context.getSharedPreferences("sheet", Context.MODE_PRIVATE)

    fun open(context: Context) {
        val saved = prefs(context)
        state.value = State(saved.getString("link", null)?.let(SheetLink::parse), lastSync = saved.getLong("last", 0))
        if (state.value.link != null) keepFresh(context)
    }

    private fun setup(context: Context) = context.getSharedPreferences("setup", Context.MODE_PRIVATE)

    /** Made once on this phone. Kept after disconnecting, so the same script can be used again. */
    fun setupKey(context: Context): String = setup(context).getString("key", null) ?: ByteArray(24).let { bytes ->
        SecureRandom().nextBytes(bytes)
        bytes.joinToString("") { "%02x".format(it) }.also { setup(context).edit().putString("key", it).apply() }
    }

    fun script(context: Context): String =
        context.resources.openRawResource(R.raw.sheet_script).use { it.readBytes().decodeToString() }.replace("__KEY__", setupKey(context))

    fun connect(context: Context, link: SheetLink) {
        setup(context).edit().putString("key", link.key).apply()
        prefs(context).edit().putString("link", link.text).apply()
        state.value = State(link)
        keepFresh(context)
        syncSoon(context)
    }

    fun disconnect(context: Context) {
        delayed?.cancel()
        prefs(context).edit().clear().apply()
        state.value = State()
        WorkManager.getInstance(context).cancelUniqueWork("sheet")
    }

    /** Waits a moment, so a burst of edits goes out together. */
    fun workChanged(context: Context) {
        if (state.value.link == null) return
        delayed?.cancel()
        delayed = scope.launch {
            delay(1500)
            sync(context)
        }
    }

    fun syncSoon(context: Context) { scope.launch { sync(context) } }

    /** True when everything is in step with the sheet. */
    suspend fun sync(context: Context): Boolean = withContext(Dispatchers.IO) {
        turn.withLock {
            val link = state.value.link ?: return@withLock true
            state.update { it.copy(isSyncing = true) }
            try {
                repeat(4) {
                    Store.replace { Merge.noteChanges(it, System.currentTimeMillis()) }
                    countWaiting()
                    val sent = Merge.outgoing(Store.book.value, link.key)
                    val reply = SheetClientHttp.send(link.url, sent)
                    if (state.value.link != link) return@withLock true
                    Store.replace {
                        val now = System.currentTimeMillis()
                        Merge.apply(Merge.noteChanges(it, now), reply, sent, now)
                    }
                    countWaiting()
                    val now = System.currentTimeMillis()
                    prefs(context).edit().putLong("last", now).apply()
                    state.update { it.copy(problem = null, lastSync = now) }
                    if (state.value.waiting == 0) return@withLock true
                }
                false
            } catch (problem: SheetProblem) {
                state.update { it.copy(problem = problem.message) }
                false
            } catch (problem: IOException) {
                state.update { it.copy(problem = "No connection right now. Your changes are saved and will be sent later.") }
                sendWhenOnline(context)
                false
            } finally {
                state.update { it.copy(isSyncing = false) }
                Alerts.refresh(context)
            }
        }
    }

    private fun countWaiting() = state.update { it.copy(waiting = Store.book.value.records.count { record -> record.pending }) }

    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Fetches about every 15 minutes, the shortest Android allows in the background. */
    private fun keepFresh(context: Context) {
        val work = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).setConstraints(online).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("sheet", ExistingPeriodicWorkPolicy.KEEP, work)
    }

    private fun sendWhenOnline(context: Context) {
        val work = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(online).setInitialDelay(30, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork("sheet-retry", ExistingWorkPolicy.KEEP, work)
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Alerts.showDue(applicationContext)
        SheetSync.sync(applicationContext)
        return Result.success()
    }
}
