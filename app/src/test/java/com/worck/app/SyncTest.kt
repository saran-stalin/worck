package com.worck.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.URL
import java.time.LocalDateTime

/**
 * Two phones sharing one sheet. Needs a server running the sheet's script:
 * set WORCK_TEST_SHEET to its address and WORCK_TEST_KEY to its key.
 */
class SyncTest {
    private val url = System.getenv("WORCK_TEST_SHEET").orEmpty()
    private val key = System.getenv("WORCK_TEST_KEY").orEmpty()
    private var clock = System.currentTimeMillis()

    private inner class Phone(var book: Book = Book()) {
        fun edit(change: (Book) -> Book) { clock += 10; book = Merge.noteChanges(change(book), clock) }
        fun sync(): Phone {
            repeat(4) {
                clock += 10
                book = Merge.noteChanges(book, clock)
                val sent = Merge.outgoing(book, key)
                book = Merge.apply(book, SheetClientHttp.send(url, sent), sent, clock)
                if (book.records.none { it.pending }) return this
            }
            throw AssertionError("did not settle: ${book.records.filter { it.pending }}")
        }
        fun job(task: String) = book.jobs.singleOrNull { it.task == task }
    }

    @Test fun phonesAgree() {
        assumeTrue(url.isNotEmpty())
        val a = Phone(); val b = Phone()
        val main = Client(name = "Test Main", pattern = 3, deadline = "2026-12-24")
        val sub = Client(name = "Test Sub", parentID = main.id)
        val reel = Job(start = "2026-12-14T21:15", minutes = 75, clientID = sub.id, task = "=Reel", type = "Holy Drip", apps = listOf(AppUsed.CLAUDE, AppUsed.PREMIERE), notes = "line one\nline two")
        a.edit { it.save(main).save(sub).save(reel) }
        a.edit { it.save(Job(start = "2026-12-15T10:00", minutes = 30, clientID = sub.id, task = "=Reel", type = "Holy Drip", originalID = reel.id, notes = "second")) }
        a.edit { it.save(Job(start = "2026-12-15T09:00", minutes = 30, clientID = sub.id, task = "=Reel", type = "Holy Drip", originalID = reel.id, notes = "first")) }
        a.sync(); b.sync()

        val copy = b.book.job(reel.id)!!
        assertEquals(reel, copy)
        assertEquals("Test Main · Test Sub", b.book.displayName(b.book.clientOf(copy)!!))
        assertEquals(listOf("first", "second"), b.book.correctionsOf(copy).map { it.notes })
        assertEquals(1, b.book.correctionNumber(b.book.correctionsOf(copy)[0]))

        // Offline edits on both: the later one wins everywhere.
        a.edit { it.save(reel.copy(notes = "from a")) }
        b.edit { it.save(reel.copy(notes = "from b")) }
        b.sync(); a.sync(); b.sync()
        assertEquals("from b", a.book.job(reel.id)!!.notes)

        // Renaming a job reaches its corrections on the other phone.
        b.edit { it.save(it.job(reel.id)!!.copy(task = "Reel 2")) }
        b.sync(); a.sync()
        assertEquals(3, a.book.jobs.count { it.task == "Reel 2" })

        // Deleting a client keeps its work, on both phones.
        a.edit { it.deleteClient(sub.id) }
        a.sync(); b.sync()
        assertNull(b.book.client(sub.id))
        assertEquals("", b.book.job(reel.id)!!.clientID)

        // Deleting a job keeps its corrections. A later edit elsewhere brings it back.
        b.edit { it.deleteJob(reel.id) }
        b.sync(); a.sync()
        assertNull(a.book.job(reel.id))
        assertEquals(2, a.book.jobs.count { it.task == "Reel 2" })

        // Settled: nothing more to send, and a third, empty phone gets the same log.
        a.sync(); b.sync()
        val c = Phone().sync()
        assertEquals(a.book.jobs.toSet(), c.book.jobs.toSet())
        assertEquals(b.book.jobs.toSet(), c.book.jobs.toSet())
        assertEquals(a.book.clients.toSet(), c.book.clients.toSet())
    }

    /** A task started on one phone keeps running on the other, where it can be ended. */
    @Test fun runningTasksAndEventsTravel() {
        assumeTrue(url.isNotEmpty())
        val a = Phone(); val b = Phone()
        val task = Job(start = "2026-12-16T10:15", minutes = 1, task = "Running task", type = "Script Writing", status = Status.IN_PROGRESS)
        val event = Job(start = "2027-01-22T08:30", minutes = 480, task = "Far shoot", type = "Shooting", status = Status.PLANNED, reminder = 1440)
        a.edit { it.save(task).save(event) }
        a.sync(); b.sync()
        assertTrue(b.book.job(task.id)!!.isRunning)
        assertEquals(event, b.book.job(event.id))
        b.edit { it.save(it.job(task.id)!!.ended(LocalDateTime.parse("2026-12-16T11:00"))) }
        b.sync(); a.sync()
        assertEquals(45, a.book.job(task.id)!!.minutes)
        assertTrue(a.book.job(task.id)!!.isDone)
    }

    @Test fun lostDataIsNeverADeletion() {
        val job = Job(start = "2026-12-15T09:00", task = "Keep me")
        val full = Merge.noteChanges(Book().save(job), 1)
        assertTrue(full.records.single().pending)
        // A phone that lost everything has no records either, so it has nothing to delete.
        assertTrue(Merge.outgoing(Merge.noteChanges(Book(), 2), "k").deleted.isEmpty())
        assertEquals(1, Merge.outgoing(Merge.noteChanges(full.deleteJob(job.id), 2), "k").deleted.size)
    }

    @Test fun linkIsChecked() {
        val good = "https://script.google.com/macros/s/abc_-1/exec?key=0123456789abcdef_-"
        assertNotNull(SheetLink.parse(" $good\n"))
        assertEquals(good, SheetLink.parse(good)!!.text)
        for (bad in listOf("", "hello", good.replace("https", "http"), good.replace("google.com", "google.com.evil.com"), good.substringBefore("?"), "pbcopy < x")) assertNull(bad, SheetLink.parse(bad))
    }

    @Test fun googlesOwnLinkGetsThePhonesKey() {
        val key = "a".repeat(48)
        assertEquals(key, SheetLink.parse("https://script.google.com/macros/s/abc/exec", key)!!.key)
        assertEquals("0123456789abcdef", SheetLink.parse("https://script.google.com/macros/s/abc/exec?key=0123456789abcdef", key)!!.key)
        assertNull(SheetLink.parse("https://script.google.com/macros/s/abc/dev", key))
        assertNull(SheetLink.parse("https://docs.google.com/spreadsheets/d/abc/edit", key))
    }

    @Test fun thirtyMoreMinutes() {
        val job = Job(start = "2026-12-15T10:00", minutes = 60, task = "x")
        assertEquals(90, Alerts.extended(job, LocalDateTime.parse("2026-12-15T11:00")))
        assertEquals(105, Alerts.extended(job, LocalDateTime.parse("2026-12-15T11:10")))
        assertEquals(90, Alerts.extended(job, LocalDateTime.parse("2026-12-15T18:00")))
    }
}
