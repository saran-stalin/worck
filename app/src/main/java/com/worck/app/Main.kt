package com.worck.app

import android.Manifest
import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate

class WorckApp : Application() {
    override fun onCreate() {
        super.onCreate()
        WorkLimit.open(this)
        Store.open(this)
        Alerts.open(this)
        SheetSync.open(this)
    }
}

/** A page on top of the tabs. */
sealed interface Page {
    data class EditJob(val id: String) : Page
    data class NewJob(val day: LocalDate, val plan: Boolean = false, val correctionOf: String? = null, val isEvent: Boolean = false) : Page
    /** Opened from an event's notification. */
    data class ConfirmEvent(val id: String, val stage: Int) : Page
    data class ClientDetail(val id: String) : Page
    data class EditClient(val id: String? = null, val parentID: String = "") : Page
    data object Notifications : Page
    data object Sheet : Page
    /** Hidden: seven quick taps on the Clients tab. */
    data object Maker : Page
}

class Navigator {
    var tab by mutableIntStateOf(0)
    private var count = 0
    val pages = mutableStateListOf<Entry>()

    class Entry(val key: Int, val page: Page) {
        val shown = MutableTransitionState(false).apply { targetState = true }
    }

    private var clientTaps = 0
    private var lastTap = 0L

    /** Seven taps on Clients, each within a second of the last, open the hidden page. */
    fun tapTab(index: Int, now: Long = System.currentTimeMillis()) {
        tab = index
        clientTaps = if (index != 2) 0 else if (now - lastTap <= 1000) clientTaps + 1 else 1
        lastTap = now
        if (clientTaps == 7) { clientTaps = 0; open(Page.Maker) }
    }

    fun open(page: Page) { pages += Entry(count++, page) }
    fun back() { pages.lastOrNull { it.shown.targetState }?.let { it.shown.targetState = false } }
    fun forget(entry: Entry) { pages.remove(entry) }
}

val LocalNav = staticCompositionLocalOf { Navigator() }

/** A line shown when the app opens: greeting and quote are fresh every time. */
class Welcome(val greeting: String, val quote: String?)

class MainActivity : ComponentActivity() {
    private val nav = Navigator()
    private var welcome by mutableStateOf(Welcome("Vanakkam", null))
    private var still by mutableStateOf(false)
    private var launching by mutableStateOf(true)
    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        launching = savedInstanceState == null
        if (launching) readTab(intent)
        if (WorkLimit.isChosen) askForAlerts()

        setContent {
            WorckTheme {
                CompositionLocalProvider(LocalNav provides nav, LocalStill provides still) {
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        if (WorkLimit.isChosen) WorckScreen(welcome)
                        else WelcomeScreen { Alerts.refresh(this@MainActivity); askForAlerts() }
                        if (launching) LaunchAnimation { launching = false }
                    }
                }
            }
        }
    }

    private fun askForAlerts() {
        if (Build.VERSION.SDK_INT >= 33 && !Alerts.isAllowed(this)) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readTab(intent)
    }

    private fun readTab(intent: Intent) {
        if (intent.hasExtra("tab")) nav.tab = intent.getIntExtra("tab", 0)
        val event = intent.getStringExtra("event") ?: return
        val stage = intent.getIntExtra("stage", 1)
        if (Store.book.value.job(event) == null) return
        if (intent.getBooleanExtra("edits", false)) {
            EventAlerts.close(this, event, stage)
            nav.open(Page.EditJob(event))
        } else {
            nav.open(Page.ConfirmEvent(event, stage))
        }
    }

    override fun onStart() {
        super.onStart()
        still = wantsStillness(this)
        welcome = Welcome(Lines.greeting(this), Lines.quote(this))
        Alerts.showDue(this)
        SheetSync.syncSoon(this)
    }
}

/** Space the system bars and the floating tab bar take, for the scrolling tabs. */
@Composable
fun tabPadding(): PaddingValues {
    val bars = WindowInsets.systemBars.asPaddingValues()
    return PaddingValues(start = 18.dp, end = 18.dp, top = bars.calculateTopPadding(), bottom = bars.calculateBottomPadding() + 108.dp)
}

@Composable
fun WorckScreen(welcome: Welcome) {
    val nav = LocalNav.current
    val book by Store.book.collectAsState()

    Box(Modifier.fillMaxSize()) {
        AppBackground()
        when (nav.tab) {
            0 -> TodayScreen(book, welcome)
            1 -> LogScreen(book)
            2 -> ClientsScreen(book)
            4 -> UpcomingScreen(book)
            else -> ReportsScreen(book)
        }
        TabBar(nav.tab, Modifier.align(Alignment.BottomCenter)) { nav.tapTab(it) }

        BackHandler(nav.pages.any { it.shown.targetState }) { nav.back() }
        for (entry in nav.pages) key(entry.key) {
            AnimatedVisibility(
                entry.shown, enter = slideInVertically { it / 3 } + fadeIn(), exit = slideOutVertically { it / 3 } + fadeOut()
            ) {
                // Taps must not fall through to the page below.
                Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
                    AppBackground()
                    PageContent(entry.page, book)
                }
            }
            LaunchedEffect(entry.shown.isIdle, entry.shown.currentState) {
                if (entry.shown.isIdle && !entry.shown.currentState) nav.forget(entry)
            }
        }
    }
}

@Composable
fun PageContent(page: Page, book: Book) {
    when (page) {
        is Page.EditJob -> book.job(page.id)?.let { JobForm(book, existing = it) }
        is Page.NewJob -> JobForm(book, day = page.day, plan = page.plan, correctionOf = page.correctionOf?.let(book::job), isEvent = page.isEvent)
        is Page.ConfirmEvent -> book.job(page.id)?.let { ConfirmEventScreen(book, it, page.stage) }
        is Page.ClientDetail -> book.client(page.id)?.let { ClientScreen(book, it) }
        is Page.EditClient -> ClientForm(book, page.id?.let(book::client), page.parentID)
        Page.Notifications -> NotificationsScreen()
        Page.Sheet -> SheetScreen()
        Page.Maker -> MakerScreen()
    }
}

@Composable
private fun TabBar(selected: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    val tabs = remember {
        listOf(
            Triple(0, "Today", Icons.Rounded.Home), Triple(1, "Log", Icons.Rounded.EditNote), Triple(4, "Upcoming", Icons.Rounded.CalendarMonth),
            Triple(2, "Clients", Icons.Rounded.Group), Triple(3, "Reports", Icons.Rounded.BarChart)
        )
    }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Row(
        modifier.padding(start = 12.dp, end = 12.dp, bottom = bottom + 12.dp).fillMaxWidth().clip(CircleShape)
            .background(Color(0xF22A2021)).border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape).padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        tabs.forEach { (index, name, icon) ->
            val isSelected = index == selected
            val color = if (isSelected) Theme.softRed else Color.White
            Column(
                Modifier.weight(1f).clip(CircleShape)
                    .then(if (isSelected) Modifier.background(Color.Black.copy(alpha = 0.45f)) else Modifier)
                    .clickable(role = Role.Tab) { onSelect(index) }
                    .semantics { this.selected = isSelected }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(icon, null, tint = color, modifier = Modifier.size(26.dp))
                OneLine(name, tinyStyle.copy(color = color, fontWeight = FontWeight.Medium), Modifier.padding(horizontal = 4.dp))
            }
        }
    }
}

@Composable
fun statusBarHeight() = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
