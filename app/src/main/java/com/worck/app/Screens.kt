package com.worck.app

import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DecimalFormat
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** A scrolling tab that fetches from the sheet when pulled down. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabList(content: LazyListScope.() -> Unit) {
    val context = LocalContext.current
    val status by SheetSync.status.collectAsState()
    var pulled by remember { mutableStateOf(false) }
    if (pulled && !status.isSyncing) pulled = false
    PullToRefreshBox(pulled, { SheetSync.syncSoon(context); pulled = status.link != null && status.isSyncing }, Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = tabPadding(), verticalArrangement = Arrangement.spacedBy(18.dp), content = content)
    }
}

// ---------------------------------------------------------------- Today

@Composable
fun TodayScreen(book: Book, welcome: Welcome) {
    val nav = LocalNav.current
    val today = LocalDate.now()
    val jobs = book.onToday(today)
    val done = jobs.filter { it.isDone }.sumOf { it.hours }
    val total = jobs.sumOf { it.hours }

    TabList {
        item {
            ScreenTitle(welcome.greeting, today.show("EEEE, d MMMM")) {
                RoundButton(Icons.Rounded.Settings, "Settings") { nav.open(Page.Notifications) }
                RoundButton(Icons.Rounded.Add, "Log work", isRed = true) { nav.open(Page.NewJob(today)) }
            }
        }
        item {
            GlassCard(spacing = 12.dp) {
                Text("Logged today", style = smallStyle)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RollingHours(done, 42, Modifier.alignByBaseline())
                    Text("of ${hoursText(total)}", style = headStyle.copy(color = Theme.dim), modifier = Modifier.alignByBaseline())
                }
                Waveform(if (total > 0) (done / total).toFloat() else 0f)
            }
        }
        item { WeekCard(book, today) }
        welcome.quote?.let { quote -> item { QuoteCard(quote) } }
        item { SectionTitle("Today's work", if (jobs.isEmpty()) null else "${jobs.count { it.isDone }} of ${jobs.size} done") }
        if (jobs.isEmpty()) item { EmptyCard("Nothing for today", "Tap + to start a task or plan a block.") }
        items(jobs, key = { it.id }) { JobCard(book, it) }
    }
}

@Composable
fun RollingHours(hours: Double, size: Int, modifier: Modifier = Modifier) {
    val shown by rememberGrowth((hours * 60).toFloat())
    Text(durationText(Math.round(shown)), style = display(size.sp), maxLines = 1, modifier = modifier)
}

@Composable
private fun QuoteCard(text: String) {
    Box(Modifier.fillMaxWidth().glass(22.dp).padding(horizontal = 14.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
        OneLine(text, bodyStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium))
    }
}

/** Solid is finished, striped is still to do. A full bar is one working day, and going past it snaps the bar. */
@Composable
private fun WeekCard(book: Book, today: LocalDate) {
    val days = (0L..6L).map { today.weekStart().plusDays(it) }
    var splash by remember { mutableIntStateOf(0) }
    val anyBroken = days.any { day -> book.on(day).filter { it.isDone }.sumOf { it.hours } > WorkLimit.hours(day) + 0.01 }

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("This week", style = headStyle, modifier = Modifier.weight(1f))
            Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).background(Color.White))
            Text("Done", style = tinyStyle, modifier = Modifier.padding(end = 8.dp))
            PatternFill(PatternStyle.planned, Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)))
            Text("To do", style = tinyStyle)
        }
        Spacer(Modifier.height(if (anyBroken) 46.dp else 16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (day in days) DayBar(book, day, day == today, splash, Modifier.weight(1f)) { if (day == today) splash++ }
        }
    }
}

@Composable
private fun DayBar(book: Book, day: LocalDate, isToday: Boolean, splash: Int, modifier: Modifier, onTap: () -> Unit) {
    val jobs = book.on(day)
    val done = jobs.filter { it.isDone }.sumOf { it.hours }
    val total = jobs.sumOf { it.hours }
    val overtime = done - WorkLimit.hours(day)
    val isBroken = done > 0 && overtime > 0.01
    val height = 112.dp
    val level = (done / WorkLimit.HOURS).coerceAtMost(1.0).toFloat()
    val fill: Brush = if (isToday) Theme.redGradient else SolidColor(Color.White)
    val spoken = "${day.show("EEEE")}, ${hoursText(done)} done of ${hoursText(total)}" + if (isBroken) ", over your limit by ${hoursText(overtime)}" else ""

    Column(
        modifier.describe(spoken).clickable(remember { MutableInteractionSource() }, null, onClick = onTap),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.07f)), contentAlignment = Alignment.BottomCenter) {
                if (total > done && !isBroken) {
                    PatternFill(PatternStyle.planned, Modifier.fillMaxWidth().height(height * (total / WorkLimit.HOURS).coerceAtMost(1.0).toFloat()))
                }
                if (done > 0 && !isBroken) {
                    if (isToday) Water(level, splash, Modifier.fillMaxSize())
                    else Box(Modifier.fillMaxWidth().height(height * level).background(fill))
                }
            }
            if (isBroken) {
                BrokenBar(fill, isToday, Modifier.fillMaxWidth().height((height * level).coerceAtLeast(34.dp)))
                Text(
                    "+${DecimalFormat("0.##").format(overtime)}h", maxLines = 1, softWrap = false,
                    style = tinyStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Theme.softRed),
                    modifier = Modifier.align(Alignment.TopCenter).wrapContentWidth(unbounded = true).offset(y = (-36).dp)
                )
            }
        }
        Text(day.show("EEEEE"), style = tinyStyle.copy(color = if (isToday) Color.White else Theme.dim, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal))
    }
}

// ---------------------------------------------------------------- Job card

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun JobCard(book: Book, job: Job, minHeight: Int = 0) {
    val nav = LocalNav.current
    var showsMenu by remember { mutableStateOf(false) }
    var asksDelete by remember { mutableStateOf(false) }
    val client = book.clientOf(job)
    val rounds = book.correctionsOf(job).size
    val badges = listOfNotNull(
        book.correctionNumber(job)?.let { "Correction $it" },
        if (rounds > 0) plural(rounds, "correction") else null,
        if (job.status == Status.NEEDS_REVIEW || job.status == Status.IN_PROGRESS) job.status.label else null
    )

    Box {
        Row(
            Modifier.fillMaxWidth().heightIn(min = minHeight.dp).height(IntrinsicSize.Min).glass(24.dp)
                .combinedClickable(onLongClick = { showsMenu = true }) { nav.open(Page.EditJob(job.id)) }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Work in progress has a pattern that keeps moving.
            PatternFill(PatternStyle.of(client), Modifier.width(18.dp).fillMaxHeight().clip(RoundedCornerShape(9.dp)), flows = job.status == Status.IN_PROGRESS)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (job.isRunning) Text(runningText(job, rememberMinute()), style = tinyStyle.copy(color = Theme.softRed))
                else Text("${job.startsAt.clock()} – ${job.endsAt.clock()}", style = tinyStyle)
                Text(job.task, style = headStyle.copy(
                    color = if (job.isDone) Theme.dim else Color.White,
                    textDecoration = if (job.isDone) TextDecoration.LineThrough else null
                ))
                Text(listOfNotNull(client?.name, job.type, if (job.isRunning) null else durationText(job.minutes)).joinToString(" · "), style = smallStyle)
                if (job.isCorrection && job.notes.isNotEmpty()) Text(job.notes, style = smallStyle.copy(color = Color.White), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (badges.isNotEmpty() || job.apps.isNotEmpty()) {
                    FlowRow(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        badges.forEach { Badge(it) }
                        if (job.apps.isNotEmpty()) Row(Modifier.padding(top = 2.dp).describe("Apps used: " + job.apps.joinToString { it.label }), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            job.apps.forEach { Image(painterResource(it.icon), null, Modifier.size(20.dp)) }
                        }
                    }
                }
            }
            if (job.isRunning) EndButton("End ${job.task} now") {
                val now = LocalDateTime.now()
                if (canEndNow(job.startsAt, now)) Store.edit { it.save(job.ended(now)) } else nav.open(Page.EditJob(job.id))
            }
            else TickButton(job.isDone, if (job.isDone) "Mark not done" else "Mark done") { Store.edit { it.save(job.toggled()) } }
        }
        DropdownMenu(showsMenu, { showsMenu = false }) {
            DropdownMenuItem({ Text("Edit") }, { showsMenu = false; nav.open(Page.EditJob(job.id)) })
            DropdownMenuItem({ Text("Add correction") }, {
                showsMenu = false
                nav.open(Page.NewJob(LocalDate.now(), correctionOf = if (job.isCorrection) job.originalID else job.id))
            })
            DropdownMenuItem({ Text("Delete", color = Theme.softRed) }, { showsMenu = false; asksDelete = true })
        }
    }
    if (asksDelete) Confirm("Delete this job?", "It is removed from this phone, and from your Google Sheet if you connected one.", "Delete", { asksDelete = false }) { Store.edit { it.deleteJob(job.id) } }
}

/** The current time, refreshed every few seconds so a running task counts up. */
@Composable
fun rememberMinute(): LocalDateTime {
    val now by produceState(LocalDateTime.now()) { while (true) { delay(5_000); value = LocalDateTime.now() } }
    return now
}

private fun runningText(job: Job, now: LocalDateTime): String {
    val start = (if (job.day == now.toLocalDate()) "" else job.day.show("d MMM") + ", ") + job.startsAt.clock()
    return if (now < job.startsAt) "Starts $start" else "Since $start · ${durationText(Duration.between(job.startsAt, now).toMinutes().toInt())}"
}

@Composable
fun EndButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier.alpha(if (enabled) 1f else 0.45f).clip(CircleShape).background(Theme.redGradient).border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
            .clickable(enabled, role = Role.Button) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onClick() }
            .describe(label).heightIn(min = 46.dp).padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) { Text("End", style = headStyle.copy(fontSize = 15.sp)) }
}

@Composable
fun Confirm(title: String, message: String, action: String, onClose: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onClose, title = { Text(title) }, text = { Text(message) },
    confirmButton = { TextButton({ onClose(); onConfirm() }) { Text(action) } },
    dismissButton = { TextButton(onClose) { Text("Cancel", color = Color.White) } }
)

// ---------------------------------------------------------------- Log

/** One day at a time: what was logged, and what is planned. */
@Composable
fun LogScreen(book: Book) {
    val nav = LocalNav.current
    val today = LocalDate.now()
    var dayNumber by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    val day = LocalDate.ofEpochDay(dayNumber)
    val jobs = book.on(day)

    TabList {
        item {
            ScreenTitle("Log", day.show("MMMM yyyy")) {
                RoundButton(Icons.Rounded.Add, "Log work", isRed = true) { nav.open(Page.NewJob(day, plan = day > today)) }
            }
        }
        item {
            GlassCard(padding = 12.dp, spacing = 10.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArrowButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous week") { dayNumber -= 7 }
                    Box(Modifier.weight(1f).clip(CircleShape).clickable { dayNumber = today.toEpochDay() }.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                        Text("Today", style = headStyle.copy(fontSize = 15.sp))
                    }
                    ArrowButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next week") { dayNumber += 7 }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (offset in 0L..6L) {
                        val date = day.weekStart().plusDays(offset)
                        DayCell(date, date == day, date == today, book.on(date).size) { dayNumber = date.toEpochDay() }
                    }
                }
            }
        }
        item { SectionTitle(day.show("EEEE, d MMM"), if (jobs.isEmpty()) null else hoursText(jobs.sumOf { it.hours })) }
        if (jobs.isEmpty()) item { EmptyCard("Nothing logged", "Tap + to log or plan work for this day.") }
        // Longer blocks are taller, so the day reads at a glance.
        items(jobs, key = { it.id }) { JobCard(book, it, minHeight = minOf((it.minutes * 0.9).toInt(), 220)) }
    }
}

@Composable
private fun ArrowButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, label) }

@Composable
private fun RowScope.DayCell(day: LocalDate, isSelected: Boolean, isToday: Boolean, count: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val look = when {
        isSelected -> Modifier.background(Theme.redGradient, shape)
        isToday -> Modifier.border(1.dp, Theme.red.copy(alpha = 0.8f), shape)
        else -> Modifier
    }
    Column(
        Modifier.weight(1f).clip(shape).then(look).clickable(onClick = onClick).describe("${day.show("EEEE d MMMM")}, ${plural(count, "job")}").padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(day.show("EEEEE"), style = tinyStyle.copy(color = if (isSelected) Color.White else Theme.dim))
        Text("${day.dayOfMonth}", style = headStyle)
        Box(Modifier.size(6.dp).clip(CircleShape).background(if (count == 0) Color.Transparent else if (isSelected) Color.White else Theme.red))
    }
}

// ---------------------------------------------------------------- Clients

private fun monthHours(book: Book, today: LocalDate, includes: (Job) -> Boolean) =
    book.jobs.filter { it.isDone && it.day.month == today.month && it.day.year == today.year && includes(it) }.sumOf { it.hours }

@Composable
fun ClientsScreen(book: Book) {
    val nav = LocalNav.current
    val today = LocalDate.now()
    val mains = book.mainClients
    TabList {
        item {
            ScreenTitle("Clients", "${mains.size} main, ${book.clients.size - mains.size} sub") {
                RoundButton(Icons.Rounded.Add, "Add client", isRed = true) { nav.open(Page.EditClient()) }
            }
        }
        if (mains.isEmpty()) item { EmptyCard("No clients yet", "Add a client, then log or plan work for them.") }
        items(mains, key = { it.id }) { main ->
            val subs = book.subsOf(main)
            val family = (subs + main).map { it.id }.toSet()
            Column(Modifier.fillMaxWidth().glass().animateContentSize()) {
                ClientRow(main, monthHours(book, today) { it.clientID in family }, "this month", isSub = false, divider = false)
                subs.forEach { sub -> ClientRow(sub, monthHours(book, today) { it.clientID == sub.id }, "this month", isSub = true, divider = true) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClientRow(client: Client, hours: Double, caption: String, isSub: Boolean, divider: Boolean) {
    val nav = LocalNav.current
    var showsMenu by remember { mutableStateOf(false) }
    var asksDelete by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().combinedClickable(onLongClick = { showsMenu = true }) { nav.open(Page.ClientDetail(client.id)) }
                .padding(start = if (isSub) 50.dp else 16.dp, end = 12.dp).then(if (divider) Modifier.hairline() else Modifier).padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ClientAvatar(client, if (isSub) 40.dp else 52.dp)
            Column(Modifier.weight(1f)) {
                Text(client.name, style = if (isSub) bodyStyle else headStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                client.due?.let { Text("Due ${it.show("d MMM")}", style = smallStyle.copy(color = Theme.softRed)) }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(hoursText(hours), style = headStyle)
                Text(caption, style = tinyStyle)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Theme.dim, modifier = Modifier.size(22.dp))
        }
        DropdownMenu(showsMenu, { showsMenu = false }) {
            DropdownMenuItem({ Text("Delete", color = Theme.softRed) }, { showsMenu = false; asksDelete = true })
        }
    }
    if (asksDelete) Confirm("Delete ${client.name}?", "Logged work is kept without a client. Sub-clients become main clients.", "Delete", { asksDelete = false }) {
        Store.edit { it.deleteClient(client.id) }
    }
}

// ---------------------------------------------------------------- Reports

@Composable
fun ReportsScreen(book: Book) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val status by SheetSync.status.collectAsState()
    var isWeek by rememberSaveable { mutableStateOf(true) }
    val today = LocalDate.now()
    val from = if (isWeek) today.weekStart() else today.withDayOfMonth(1)
    val to = if (isWeek) from.plusDays(7) else from.plusMonths(1)
    val jobs = book.jobs.filter { it.isDone && it.day >= from && it.day < to }.sortedBy { it.start }

    // Sub-client work counts towards its main client.
    val perClient = jobs.groupBy { job -> book.clientOf(job)?.let(book::mainOf) }.toList().sortedByDescending { (_, list) -> list.sumOf { it.hours } }
    // Time is logged per job, not per app, so a job counts in full for each app used.
    val perApp = AppUsed.entries.map { app -> app to jobs.filter { app in it.apps }.sumOf { it.hours } }.filter { it.second > 0 }.sortedByDescending { it.second }

    TabList {
        item {
            ScreenTitle("Reports", if (isWeek) "This week" else "This month") {
                val isFine = status.problem == null
                RoundButton(if (isFine) Icons.Rounded.TableChart else Icons.Rounded.Warning, "Google Sheet", tint = if (isFine) Color.White else Theme.softRed) { nav.open(Page.Sheet) }
                RoundButton(Icons.Rounded.Share, "Share as CSV") {
                    val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_SUBJECT, "Worck report").putExtra(Intent.EXTRA_TEXT, csv(book, jobs))
                    context.startActivity(Intent.createChooser(send, "Share report"))
                }
            }
        }
        item { GlassSegment(listOf(true, false), isWeek, { if (it) "Week" else "Month" }) { isWeek = it } }
        item {
            RedCard {
                val rounds = jobs.count { it.isCorrection }
                Text("Total logged", style = smallStyle.copy(color = Color.White))
                RollingHours(jobs.sumOf { it.hours }, 46)
                Text("${plural(jobs.size - rounds, "job")} for ${plural(perClient.count { it.first != null }, "client")}" + if (rounds > 0) ", ${plural(rounds, "correction")}" else "", style = smallStyle.copy(color = Color.White))
            }
        }
        item { SectionTitle("Hours per client") }
        item {
            if (perClient.isEmpty()) EmptyCard("No finished work yet", "Mark work as done and it shows up here.")
            else GlassCard(spacing = 18.dp) {
                val peak = perClient.first().second.sumOf { it.hours }
                for ((client, list) in perClient) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val hours = list.sumOf { it.hours }
                    Row {
                        Text(client?.name ?: "No client", style = bodyStyle.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
                        Text(hoursText(hours), style = headStyle.copy(fontSize = 15.sp))
                    }
                    FlowingBar(PatternStyle.of(client), (hours / peak).toFloat(), Modifier.fillMaxWidth())
                    val rounds = list.filter { it.isCorrection }
                    if (rounds.isNotEmpty()) Text("${plural(rounds.size, "correction")}, ${hoursText(rounds.sumOf { it.hours })} of this", style = tinyStyle.copy(color = Theme.softRed))
                }
            }
        }
        item { SectionTitle("Hours per app") }
        item {
            if (perApp.isEmpty()) EmptyCard("No apps picked yet", "Choose the apps you used when you log work.")
            else GlassCard(spacing = 14.dp) {
                for ((app, hours) in perApp) Row(Modifier.describe("${app.label}, ${hoursText(hours)}"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Image(painterResource(app.icon), null, Modifier.size(34.dp))
                    FlowingBar(PatternStyle.clients[0], (hours / perApp.first().second).toFloat(), Modifier.weight(1f))
                    Text(hoursText(hours), style = headStyle.copy(fontSize = 15.sp, textAlign = TextAlign.End), modifier = Modifier.widthIn(min = 62.dp))
                }
                Text("A job's full time counts for every app used in it.", style = tinyStyle)
            }
        }
    }
}

/** Red glass with stripes that fade in from the right, clear of the text. */
@Composable
fun RedCard(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape).background(Theme.redGradient).border(1.dp, Color.White.copy(alpha = 0.3f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        PatternFill(
            PatternStyle("", PatternKind.STRIPES, Color.Transparent, Color.Black.copy(alpha = 0.38f)), flows = true,
            modifier = Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.horizontalGradient(0.5f to Color.Transparent, 1f to Color.Black), blendMode = BlendMode.DstIn)
            }
        )
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
    }
}

private fun csv(book: Book, jobs: List<Job>): String {
    val rows = jobs.map { job ->
        listOf(
            job.day.toString(), book.clientOf(job)?.let(book::displayName).orEmpty(), job.task, job.type, DecimalFormat("0.##").format(job.hours),
            job.status.label, book.correctionNumber(job)?.toString().orEmpty(), job.apps.joinToString { it.label }, job.notes
        ).joinToString(",") { "\"" + it.replace("\"", "\"\"") + "\"" }
    }
    return (listOf("Date,Client,Task,Type,Hours,Status,Correction,Apps,Notes") + rows).joinToString("\n")
}
