package com.worck.app

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------------------------------------------------------- Wording

/** "Today", "Tomorrow", "In 6 days" or "3 days ago". */
private fun countdown(job: Job, today: LocalDate = LocalDate.now()): String = when (val days = ChronoUnit.DAYS.between(today, job.day)) {
    0L -> "Today"
    1L -> "Tomorrow"
    -1L -> "Yesterday"
    else -> if (days < 0) "${-days} days ago" else "In $days days"
}

/** "Tuesday, 22 December, 8:30 AM · Client" */
fun eventDetail(book: Book, job: Job) =
    listOfNotNull("${job.day.show("EEEE, d MMMM")}, ${job.startsAt.clock()}", book.clientOf(job)?.name).joinToString(" · ")

private fun timeLeft(start: LocalDateTime, now: LocalDateTime): String {
    val minutes = Duration.between(now, start).toMinutes().coerceAtLeast(0)
    val days = minutes / 1440
    val hours = minutes / 60 % 24
    return when {
        days > 0 -> "${days}d ${hours}h to go"
        hours > 0 -> "${hours}h ${minutes % 60}m to go"
        else -> "${minutes}m to go"
    }
}

// ---------------------------------------------------------------- Upcoming

/**
 * Everything scheduled from today on, grouped by month. Events are ordinary
 * planned work, so they also show on their day in Log and in the Google Sheet.
 */
@Composable
fun UpcomingScreen(book: Book) {
    val nav = LocalNav.current
    val today = LocalDate.now()
    val (upcoming, missed) = book.planned.partition { it.day >= today }
    val next = upcoming.firstOrNull { it.startsAt > LocalDateTime.now() }

    TabList {
        item {
            ScreenTitle("Upcoming", "${plural(upcoming.size, "event")} scheduled") {
                RoundButton(Icons.Rounded.Add, "Add event", isRed = true) { nav.open(Page.NewJob(today.plusDays(1), plan = true, isEvent = true)) }
            }
        }
        if (next != null) item {
            RedCard({ nav.open(Page.EditJob(next.id)) }) {
                Text("Next event", style = smallStyle.copy(color = Color.White))
                OneLine(countdown(next), display(40.sp))
                Text(book.fullTitle(next), style = headStyle)
                Text("${next.day.show("EEEE, d MMMM")}, ${next.startsAt.clock()}", style = smallStyle.copy(color = Color.White))
            }
        }
        if (upcoming.isEmpty()) item { EmptyCard("Nothing scheduled", "Tap + to add a shoot, a meeting or any work that is coming up.") }
        for ((month, events) in upcoming.groupBy { it.day.withDayOfMonth(1) }) {
            item { SectionTitle(month.show("MMMM yyyy"), "${events.size}") }
            items(events, key = { it.id }) { EventRow(book, it) }
        }
        if (missed.isNotEmpty()) {
            item { SectionTitle("Date has passed", "${missed.size}") }
            items(missed.reversed(), key = { it.id }) { EventRow(book, it) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EventRow(book: Book, job: Job) {
    val nav = LocalNav.current
    var showsMenu by remember { mutableStateOf(false) }
    var asksDelete by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().glass(24.dp).combinedClickable(onLongClick = { showsMenu = true }) { nav.open(Page.EditJob(job.id)) }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                Modifier.widthIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(job.day.show("EEE"), style = tinyStyle)
                Text("${job.day.dayOfMonth}", style = display(26.sp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(book.fullTitle(job), style = headStyle)
                Text(listOfNotNull(book.clientOf(job)?.name, job.type.ifEmpty { null }).joinToString(" · "), style = smallStyle)
                Text("${job.startsAt.clock()} · ${durationText(job.minutes)}", style = tinyStyle)
            }
            Text(countdown(job), style = tinyStyle.copy(color = Theme.softRed, fontWeight = headStyle.fontWeight))
        }
        DropdownMenu(showsMenu, { showsMenu = false }) {
            DropdownMenuItem({ Text("Edit") }, { showsMenu = false; nav.open(Page.EditJob(job.id)) })
            DropdownMenuItem({ Text("Mark done") }, { showsMenu = false; Store.edit { it.save(job.copy(status = Status.DONE)) } })
            DropdownMenuItem({ Text("Delete", color = Theme.softRed) }, { showsMenu = false; asksDelete = true })
        }
    }
    if (asksDelete) Confirm("Delete this event?", "It is removed from the sheet and your other phone too.", "Delete", { asksDelete = false }) { Store.edit { it.deleteJob(job.id) } }
}

// ---------------------------------------------------------------- Answering an event alert

/** Opened by tapping an event's notification. Android has no sliders inside notifications, so it lives here. */
@Composable
fun ConfirmEventScreen(book: Book, job: Job, stage: Int) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val now = rememberMinute()

    PageFrame("Event") {
        RedCard {
            OneLine(timeLeft(job.startsAt, now), display(36.sp))
            Text(book.fullTitle(job), style = headStyle)
            Text(eventDetail(book, job), style = smallStyle.copy(color = Color.White))
        }
        SlideToConfirm {
            EventAlerts.confirm(context, job.id, stage)
            scope.launch { delay(900); nav.back() }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            TextPill("In 3 hours", true) { EventAlerts.remindLater(context, job.id, stage); nav.back() }
            TextPill("Change event", true) { EventAlerts.close(context, job.id, stage); nav.open(Page.EditJob(job.id)) }
        }
        Text("Confirm to stop this reminder from coming back tonight.", style = tinyStyle, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

/** The track fills with moving water as the knob is dragged. */
@Composable
fun SlideToConfirm(onConfirm: () -> Unit) {
    var isConfirmed by remember { mutableStateOf(false) }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val clock = rememberClock()
    val knob = 54.dp
    val inset = 4.dp

    fun confirm() {
        if (isConfirmed) return
        isConfirmed = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onConfirm()
    }

    BoxWithConstraints(
        Modifier.fillMaxWidth().height(knob + inset * 2).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = if (isConfirmed) "Confirmed" else "Slide to confirm"
            onClick { confirm(); true }
        },
        contentAlignment = Alignment.CenterStart
    ) {
        val travel = with(LocalDensity.current) { (maxWidth - knob - inset * 2).toPx() }.coerceAtLeast(1f)
        Canvas(Modifier.fillMaxSize()) {
            val edge = offset.value + (knob + inset).toPx()
            val water = Path().apply {
                moveTo(0f, 0f)
                var y = 0f
                while (y <= size.height) {
                    lineTo(edge + (sin(y / density / 9 + clock.value * 4) * 4 * density).toFloat(), y)
                    y += 2 * density
                }
                lineTo(0f, size.height)
                close()
            }
            drawPath(water, Brush.horizontalGradient(listOf(Color(0.70f, 0.03f, 0.10f), Color(0.95f, 0.16f, 0.21f)), 0f, edge))
        }
        Text(
            if (isConfirmed) "Confirmed" else "Slide to confirm", style = headStyle,
            modifier = Modifier.align(Alignment.Center).alpha(if (isConfirmed) 1f else (1 - offset.value / travel * 1.6f).coerceIn(0f, 1f))
        )
        Box(
            Modifier.padding(start = inset).offset { IntOffset(offset.value.roundToInt(), 0) }.size(knob).clip(CircleShape).background(Color.White)
                .draggable(
                    rememberDraggableState { delta -> scope.launch { offset.snapTo((offset.value + delta).coerceIn(0f, travel)) } },
                    Orientation.Horizontal, enabled = !isConfirmed,
                    onDragStopped = {
                        val isFar = offset.value > travel * 0.8f
                        if (isFar) confirm()
                        offset.animateTo(if (isFar) travel else 0f)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(if (isConfirmed) Icons.Rounded.Check else Icons.Rounded.KeyboardDoubleArrowRight, null, tint = Theme.midRed)
        }
    }
}
