package com.worck.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime

/** Draws the real screens with sample data into build/screens, and taps through the main flows. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class ScreensTest {
    @get:Rule val rule = createComposeRule()
    private val nav = Navigator()
    private val today = LocalDate.now()
    private lateinit var reel: Job

    @Before fun sample() = Store.replace { sampleBook() }

    private fun sampleBook(extra: Int = 0): Book {
        val aurora = Client(name = "Aurora Foods", pattern = 0, deadline = today.plusDays(4).toString())
        val cocoa = Client(name = "Cocoa Bar", pattern = 1, parentID = aurora.id)
        val spice = Client(name = "Spice Box", pattern = 4, parentID = aurora.id)
        val mehta = Client(name = "Mehta Realty", pattern = 3, deadline = today.plusDays(9).toString())
        val lumi = Client(name = "Lumi Cafe", pattern = 2)
        val north = Client(name = "North Studio", pattern = 5)
        var book = Book(listOf(aurora, cocoa, spice, mehta, lumi, north))
        fun add(task: String, client: Client, type: Int, status: Status, day: Long, hour: Int, minutes: Int, vararg apps: AppUsed, notes: String = "", of: Job? = null): Job {
            val job = Job(start = today.plusDays(day).atTime(hour, 0).toString(), minutes = minutes, clientID = client.id, task = task, type = TYPES[type],
                status = status, originalID = of?.id.orEmpty(), apps = apps.toList(), notes = notes)
            book = book.copy(jobs = book.jobs + job)
            return job
        }
        reel = add("Founder reel cut", cocoa, 0, Status.DONE, -1, 9, 120, AppUsed.CLAUDE, AppUsed.AFTER_EFFECTS, AppUsed.PREMIERE)
        add("Founder reel cut", cocoa, 0, Status.DONE, 0, 9, 60, AppUsed.PREMIERE, notes = "Make the logo bigger", of = reel)
        add("Founder reel cut", cocoa, 0, Status.DONE, 0, 10, 60, AppUsed.PREMIERE, notes = "Change music, trim the intro", of = reel)
        add("Walkthrough colour grade", mehta, 5, Status.DONE, 0, 12, 90 + extra, AppUsed.PHOTOSHOP, AppUsed.BROWSER)
        add("Menu film", lumi, 4, Status.IN_PROGRESS, 0, 15, 75)
        add("Festival promo titles", spice, 2, Status.PLANNED, 0, 17, 105)
        listOf(cocoa, mehta, lumi, north, spice, aurora).forEachIndexed { i, c ->
            add("Reel batch", c, i % 6, Status.DONE, i - 6L, 10, listOf(180, 240, 150, 300, 210, 450)[i], AppUsed.entries[i], AppUsed.PREMIERE)
        }
        listOf(mehta, cocoa, north, lumi).forEachIndexed { i, c -> add("Planned edit", c, 1, Status.PLANNED, i + 1L, 11, listOf(180, 120, 240, 90)[i]) }
        return book
    }

    private fun show(content: @Composable () -> Unit = { WorckScreen(Welcome("Sooriyan vandhaachu", "Why did the clip cry? It got trimmed 😢")) }) = rule.setContent {
        WorckTheme { CompositionLocalProvider(LocalNav provides nav, LocalStill provides true) { Box(Modifier.fillMaxSize()) { content() } } }
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/screens/$name.png")
    }

    @Test fun tabs() {
        show()
        listOf("today", "log", "clients", "reports", "upcoming").forEachIndexed { i, name -> nav.tab = i; shot(name) }
    }

    @Test fun overtimeToday() { Store.replace { sampleBook(extra = 330) }; show(); shot("overtime") }

    @Test fun forms() {
        show()
        nav.open(Page.EditJob(reel.id)); shot("job")
        rule.onNodeWithText("Add correction").performScrollTo(); shot("job-end")
        rule.onNodeWithText("Add correction").performClick(); shot("correction")
    }

    @Test fun clientPages() {
        val book = Store.book.value
        val aurora = book.clients.first { it.name == "Aurora Foods" }
        show()
        nav.open(Page.ClientDetail(aurora.id)); shot("client")
        rule.onNodeWithContentDescription("Edit client").performClick(); shot("client-edit")
    }

    @Test fun settings() {
        show()
        nav.open(Page.Notifications); shot("alerts")
        rule.onNodeWithText("Client deadline").performScrollTo(); shot("alerts-end")
        nav.open(Page.Sheet); shot("sheet")
    }

    @Test fun workDayCanBeChanged() {
        val context = RuntimeEnvironment.getApplication()
        val day = LocalDate.of(2026, 12, 14) // a Monday
        try {
            assertEquals(8.0, WorkLimit.hours(day), 0.0)
            assertEquals(java.time.DayOfWeek.SATURDAY, WorkLimit.lastDay)
            WorkLimit.set(context, 10, WEEK.toSet() - java.time.DayOfWeek.SATURDAY - java.time.DayOfWeek.SUNDAY)
            WorkLimit.open(context)
            assertEquals(10.0, WorkLimit.hours(day), 0.0)
            assertTrue(WorkLimit.isDayOff(day.plusDays(5)))
            assertEquals(java.time.DayOfWeek.FRIDAY, WorkLimit.lastDay)
            // Due on Monday: two days before is a Saturday, so it only shows once.
            val due = Alerts.upcoming(context, Book(listOf(Client(id = "C", name = "Cocoa", deadline = "2026-12-21"))), day.atStartOfDay()).filter { it.kind == AlertKind.DEADLINE }
            assertEquals(listOf("2026-12-21T10:00"), due.map { it.at.toString() })
        } finally { WorkLimit.set(context, 8, WEEK.toSet() - java.time.DayOfWeek.SUNDAY) }
    }

    @Test fun sevenTapsOnClientsFindTheMaker() {
        val context = RuntimeEnvironment.getApplication()
        show()
        repeat(6) { nav.tapTab(2, 1000L + it * 200) }
        assertTrue(nav.pages.isEmpty())
        nav.tapTab(2, 5000) // too slow, so it counts from one again
        assertTrue(nav.pages.isEmpty())
        nav.tapTab(0, 5100)
        rule.waitForIdle()
        repeat(7) { rule.onNode(hasText("Clients") and isSelectable()).performClick() }
        rule.waitForIdle()
        assertEquals(Page.Maker, nav.pages.single().page)
        shot("maker")
        // A corner, far from the card.
        rule.onRoot().performTouchInput { click(Offset(12f, 300f)) }
        rule.waitForIdle()
        val opened = org.robolectric.Shadows.shadowOf(context).nextStartedActivity
        assertEquals("https://www.instagram.com/ssharan.27", opened.dataString)
    }

    @Test fun firstOpenAsksForTheWorkWeekOnce() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("work", 0).edit().clear().commit()
        WorkLimit.open(context)
        assertFalse(WorkLimit.isChosen)
        var done = 0
        show { WelcomeScreen { done++ } }
        shot("welcome")
        rule.onNodeWithContentDescription("More hours").performClick()
        rule.onNodeWithText("9 hours").assertExists()
        rule.onNodeWithContentDescription("Saturday").performClick()
        shot("welcome-changed")
        rule.onNodeWithText("Start").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(1, done)
        WorkLimit.open(context) // as after a restart
        assertTrue(WorkLimit.isChosen)
        assertEquals(9.0, WorkLimit.HOURS, 0.0)
        assertEquals(5, WorkLimit.days.size)
        WorkLimit.set(context, 8, WEEK.toSet() - java.time.DayOfWeek.SUNDAY)
    }

    /** The real app, from a cold start: the question first, then Today, and no question next time. */
    @Test fun realStart() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("work", 0).edit().clear().commit(); WorkLimit.open(context)
        androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java).use {
            assertFalse(WorkLimit.isChosen)
            it.onActivity { activity -> WorkLimit.set(activity, 8, WEEK.toSet() - java.time.DayOfWeek.SUNDAY) }
            it.recreate()
            assertTrue(WorkLimit.isChosen)
        }
    }

    @Test @Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun smallWelcome() { show { WelcomeScreen { } }; shot("small-welcome") }

    @Test fun darkHumourCanBeTurnedOff() {
        val context = RuntimeEnvironment.getApplication()
        Mood.setDark(context, false)
        try {
            assertEquals("", Mood.line(context, AlertLines.event))
            val light = (Lines.written + Lines.mixed()).filter { Mood.fits(it, context) }
            assertTrue(light.size > 500)
            println("LIGHT\n" + Lines.written.filter { Mood.fits(it, context) }.joinToString("\n"))
            println("DARK\n" + Lines.written.filter { !Mood.fits(it, context) }.joinToString("\n"))
            assertTrue("Why did the clip cry? It got trimmed 😢" in light)
            assertTrue("Grim Reaper came. I sent him v2 💀" !in light)
        } finally { Mood.setDark(context, true) }
    }

    @Test fun sheetScriptBelongsToThisPhone() {
        val context = RuntimeEnvironment.getApplication()
        val script = SheetSync.script(context)
        assertEquals(48, SheetSync.setupKey(context).length)
        assertTrue("const KEY = '${SheetSync.setupKey(context)}';" in script)
        assertTrue("__KEY__" !in script)
        assertTrue("@OnlyCurrentDoc" in script)
        assertEquals(script, SheetSync.script(context))
        java.io.File("build/script-for-test.js").writeText(script)
    }

    @Test fun alertIcon() {
        show { androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_alert), null, Modifier.fillMaxSize()) }
        shot("alert-icon")
    }

    @Test fun launch() { show { LaunchAnimation { } }; rule.onRoot().captureRoboImage("build/screens/launch.png") }

    @Test @Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun smallPhoneBigText() {
        show()
        shot("small-today")
        nav.open(Page.NewJob(today)); shot("small-form")
    }

    @Test fun loggingAJobOnAPastDay() {
        val day = today.minusDays(1)
        show()
        nav.open(Page.NewJob(day))
        rule.waitForIdle()
        rule.onNodeWithText("What are you working on?").performClick()
        rule.onNodeWithText("What are you working on?").performTextInput("Forgot to log")
        // Another day's work is over, so it has an end time and no End button.
        rule.onNodeWithText("Ended").assertExists()
        rule.onNodeWithContentDescription("Claude").performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()
        rule.waitForIdle()
        val job = Store.book.value.jobs.single { it.task == "Forgot to log" }
        assertEquals(day.atTime(10, 0), job.startsAt)
        assertEquals(60, job.minutes)
        assertEquals(listOf(AppUsed.CLAUDE), job.apps)
        assertTrue(job.isDone)
        assertTrue(nav.pages.isEmpty())
    }

    @Test fun startingAndEndingATask() {
        show()
        nav.open(Page.NewJob(today)); rule.waitForIdle()
        shot("log-new")
        rule.onNodeWithText("What are you working on?").performTextInput("Thumbnail")
        rule.onNodeWithText("Save").performClick(); rule.waitForIdle()
        val running = Store.book.value.jobs.single { it.task == "Thumbnail" }
        assertTrue(running.isRunning)
        assertEquals(0.0, running.hours, 0.0)
        // The sheet gets one minute.
        assertEquals(0.0167, Merge.row(Store.book.value, running).hours, 0.0001)

        // Pretend it started 50 minutes ago, then end it from its form.
        Store.replace { it.save(running.copy(start = LocalDateTime.now().minusMinutes(50).withSecond(0).withNano(0).toString())) }
        shot("running")
        nav.open(Page.EditJob(running.id)); rule.waitForIdle()
        shot("log-running")
        rule.onNodeWithContentDescription("End task now").performClick(); rule.waitForIdle()
        val ended = Store.book.value.job(running.id)!!
        assertTrue(ended.isDone)
        assertTrue("${ended.minutes}", ended.minutes in 50..51)
        assertTrue(nav.pages.isEmpty())
    }

    @Test fun endingFromTheCard() {
        Store.replace { Book(jobs = listOf(Job(start = LocalDateTime.now().minusMinutes(20).toString(), minutes = 1, task = "Reel", status = Status.IN_PROGRESS))) }
        show(); rule.waitForIdle()
        rule.onNodeWithContentDescription("End Reel now").performScrollTo().performClick(); rule.waitForIdle()
        val job = Store.book.value.jobs.single()
        assertTrue(job.isDone)
        assertEquals(20, job.minutes)
    }

    @Test fun addingAnEventAndConfirmingIt() {
        val context = RuntimeEnvironment.getApplication()
        show(); nav.tab = 4; rule.waitForIdle()
        rule.onNodeWithContentDescription("Add event").performClick(); rule.waitForIdle()
        rule.onNodeWithText("What is the event?").performTextInput("Shoot")
        shot("event-new")
        rule.onNodeWithText("Save").performClick(); rule.waitForIdle()
        val event = Store.book.value.jobs.single { it.task == "Shoot" }
        assertEquals(Status.PLANNED, event.status)
        assertEquals(today.plusDays(1).atTime(10, 0), event.startsAt)

        nav.open(Page.ConfirmEvent(event.id, 1)); shot("event-confirm")
        rule.onNodeWithContentDescription("Slide to confirm").performTouchInput { swipe(centerLeft + Offset(60f, 0f), centerRight, 600) }
        shot("event-confirmed")
        assertTrue(EventAlerts.isConfirmed(context, event, 1))
    }

    @Test fun eventAlertsRepeatUntilAnswered() {
        val context = RuntimeEnvironment.getApplication()
        val event = Job(id = "E", start = "2026-12-22T08:30", minutes = 480, task = "Shoot", type = "Shooting", status = Status.PLANNED)
        Store.replace { Book(jobs = listOf(event)) }
        fun times(from: String = "2026-12-14T00:00") = Alerts.upcoming(context, Store.book.value, LocalDateTime.parse(from))
            .filter { it.kind == AlertKind.EVENT }.sortedBy { it.at }.map { it.at.toString() to it.title }
        val week = listOf("2026-12-15T10:00" to "Shoot is in 1 week", "2026-12-15T18:00" to "Shoot is in 1 week")
        val two = listOf("2026-12-20T10:00" to "Shoot is in 2 days", "2026-12-20T18:00" to "Shoot is in 2 days")
        val one = listOf("2026-12-21T10:00" to "Shoot is tomorrow", "2026-12-21T18:00" to "Shoot is tomorrow")
        assertEquals(week + two + one, times())
        EventAlerts.confirm(context, "E", 2)
        assertEquals(week + one, times())
        EventAlerts.remindLater(context, "E", 1, LocalDateTime.parse("2026-12-21T10:05"))
        assertEquals("2026-12-21T13:05", times("2026-12-21T10:05").first().first)
        // Moving the event asks again.
        Store.replace { it.save(event.copy(start = "2026-12-23T08:30")) }
        assertEquals(2, times().count { it.second == "Shoot is in 2 days" })
    }

    @Test fun eventNotificationHasItsButtons() {
        val context = RuntimeEnvironment.getApplication()
        org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        Alerts.open(context)
        Store.replace { Book(jobs = listOf(Job(id = "N", start = "2026-12-22T08:30", task = "Shoot", status = Status.PLANNED))) }
        AlertKind.prefs(context).edit().putString("seenUntil", "2026-12-20T09:59").commit()
        Alerts.showDue(context, LocalDateTime.parse("2026-12-20T10:00"))
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        val shown = manager.activeNotifications.single { it.tag == "event-N-2" }.notification
        assertEquals(listOf("I'm ready", "In 3 hours", "Change"), shown.actions.map { it.title.toString() })
        AlertReceiver().onReceive(context, org.robolectric.Shadows.shadowOf(shown.actions[0].actionIntent).savedIntent)
        assertTrue(EventAlerts.isConfirmed(context, Store.book.value.job("N")!!, 2))
        assertTrue(manager.activeNotifications.none { it.tag == "event-N-2" })
    }

    @Test fun alertsComeInOrder() {
        val context = RuntimeEnvironment.getApplication()
        val monday = LocalDate.of(2026, 12, 14)
        val book = Book(
            listOf(Client(id = "C", name = "Cocoa Bar", deadline = "2026-12-22")),
            listOf(Job(id = "J", start = "2026-12-14T11:00", minutes = 60, clientID = "C", task = "Reel", status = Status.PLANNED, reminder = 15))
        )
        val alerts = Alerts.upcoming(context, book, monday.atStartOfDay()).sortedBy { it.at }
        fun at(text: String) = alerts.filter { it.at == LocalDateTime.parse(text) }.map { it.title }
        assertEquals(listOf("1 edit today, 1h"), at("2026-12-14T09:45"))
        assertEquals(listOf("Reel in 15m"), at("2026-12-14T10:45"))
        assertEquals(listOf("Reel: done?"), at("2026-12-14T12:00"))
        assertEquals(listOf("Nothing logged today"), at("2026-12-14T17:00"))
        assertEquals(listOf("Your week is ready"), at("2026-12-19T17:30"))
        // Two days before is a Sunday, so it moves to Monday.
        assertEquals(listOf("Cocoa Bar is due tomorrow"), at("2026-12-21T10:00"))
        assertTrue(alerts.none { it.at.toLocalDate() == LocalDate.of(2026, 12, 20) })
    }
}
