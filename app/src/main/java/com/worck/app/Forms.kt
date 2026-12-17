package com.worck.app

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.saveable.rememberSaveable
import java.time.DayOfWeek
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

// ---------------------------------------------------------------- Building blocks

/** Page with a bar on top: back or cancel on the left, one action on the right. */
@Composable
fun PageFrame(title: String, left: String? = null, action: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val nav = LocalNav.current
    Column(Modifier.fillMaxSize().padding(top = statusBarHeight()).imePadding()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).heightIn(min = 50.dp)) {
            Box(Modifier.align(Alignment.CenterStart)) {
                if (left == null) RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", size = 46.dp) { nav.back() }
                else TextPill(left, true) { nav.back() }
            }
            Text(title, style = headStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 100.dp))
            Box(Modifier.align(Alignment.CenterEnd)) { action?.invoke() }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
                .padding(top = 8.dp, bottom = 28.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(18.dp), content = content
        )
    }
}

@Composable
fun TextPill(text: String, enabled: Boolean, isRed: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.alpha(if (enabled) 1f else 0.45f)
            .then(if (isRed) Modifier.clip(CircleShape).background(Theme.redGradient) else Modifier.glass(23.dp))
            .clickable(enabled, role = Role.Button, onClick = onClick).heightIn(min = 46.dp).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, style = headStyle.copy(fontSize = 15.sp)) }
}

@Composable
private fun Group(label: String? = null, footer: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (label != null) Text(label, style = smallStyle.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(start = 18.dp))
        Column(Modifier.fillMaxWidth().glass(), content = content)
        if (footer != null) Text(footer, style = tinyStyle, modifier = Modifier.padding(horizontal = 18.dp))
    }
}

@Composable
private fun FormRow(divider: Boolean = true, onClick: (() -> Unit)? = null, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 18.dp)
            .then(if (divider) Modifier.hairline() else Modifier).heightIn(min = 54.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), content = content
    )
}

@Composable
private fun Field(value: String, hint: String, lines: Int = 1, isSentence: Boolean = true, onChange: (String) -> Unit) {
    BasicTextField(
        value, onChange, Modifier.fillMaxWidth(), textStyle = bodyStyle, cursorBrush = SolidColor(Theme.softRed),
        singleLine = lines == 1, minLines = lines, maxLines = maxOf(lines, 5),
        keyboardOptions = KeyboardOptions(
            capitalization = if (isSentence) KeyboardCapitalization.Sentences else KeyboardCapitalization.None, autoCorrectEnabled = isSentence
        ),
        decorationBox = { field -> Box { if (value.isEmpty()) Text(hint, style = bodyStyle.copy(color = Theme.dim)); field() } }
    )
}

@Composable
private fun <T> ChoiceRow(label: String, value: T, options: List<T>, title: (T) -> String, divider: Boolean = true, onPick: (T) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    FormRow(divider, { isOpen = true }) {
        Text(label, style = bodyStyle)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(title(value), style = bodyStyle.copy(color = Theme.softRed, textAlign = TextAlign.End), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Icon(Icons.Rounded.UnfoldMore, null, tint = Theme.softRed, modifier = Modifier.size(20.dp))
            DropdownMenu(isOpen, { isOpen = false }) {
                options.forEach { option ->
                    DropdownMenuItem({ Text(title(option)) }, { isOpen = false; onPick(option) }, trailingIcon = { if (option == value) Icon(Icons.Rounded.Check, "Selected") })
                }
            }
        }
    }
}

@Composable
private fun DangerRow(text: String, onClick: () -> Unit) = Group { FormRow(false, onClick) { Text(text, style = bodyStyle.copy(color = Theme.softRed)) } }

private const val DIALOG_THEME = android.R.style.Theme_DeviceDefault_Dialog_Alert

private fun pickDate(context: Context, date: LocalDate, onPick: (LocalDate) -> Unit) =
    DatePickerDialog(context, DIALOG_THEME, { _, y, m, d -> onPick(LocalDate.of(y, m + 1, d)) }, date.year, date.monthValue - 1, date.dayOfMonth).show()

private fun pickTime(context: Context, time: LocalTime, onPick: (LocalTime) -> Unit) =
    TimePickerDialog(context, DIALOG_THEME, { _, h, m -> onPick(LocalTime.of(h, m)) }, time.hour, time.minute, DateFormat.is24HourFormat(context)).show()

// ---------------------------------------------------------------- Job

/** Work starts now, plans start at the next full hour, and other days at 10. */
fun defaultStart(day: LocalDate, plan: Boolean, now: LocalDateTime = LocalDateTime.now()): LocalDateTime = when {
    day != now.toLocalDate() -> day.atTime(10, 0)
    plan -> now.truncatedTo(ChronoUnit.HOURS).plusHours(1)
    else -> now.truncatedTo(ChronoUnit.MINUTES)
}

/**
 * Plans a block, or logs work as it happens: save to start a task, then press
 * End when it is finished. [isEvent] is for Upcoming, where everything is planned.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JobForm(
    book: Book, existing: Job? = null, day: LocalDate = LocalDate.now(), plan: Boolean = false, correctionOf: Job? = null, isEvent: Boolean = false
) {
    val nav = LocalNav.current
    val context = LocalContext.current
    // A correction of a correction belongs to the first job.
    val original = existing?.originalID?.let(book::job) ?: correctionOf?.let { book.job(it.originalID) ?: it }

    var isPlan by remember { mutableStateOf(existing?.let { it.status == Status.PLANNED } ?: plan) }
    var task by remember { mutableStateOf(existing?.task ?: "") }
    var clientID by remember { mutableStateOf(existing?.clientID ?: "") }
    var type by remember { mutableStateOf(existing?.type ?: TYPES[0]) }
    // Today's work is just starting. Another day's work is already over.
    var status by remember {
        mutableStateOf(if (existing != null) existing.status.takeIf { it != Status.PLANNED } ?: Status.DONE else if (day == LocalDate.now()) Status.IN_PROGRESS else Status.DONE)
    }
    var start by remember { mutableStateOf(existing?.startsAt ?: defaultStart(day, plan)) }
    var end by remember { mutableStateOf(existing?.endsAt ?: start.plusHours(1)) }
    // Only used for planning.
    var minutes by remember { mutableIntStateOf(existing?.minutes?.takeIf { it > 1 } ?: if (original == null) 60 else 30) }
    var reminder by remember { mutableIntStateOf(if (existing == null || existing.status != Status.PLANNED) 15 else existing.reminder) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var apps by remember { mutableStateOf((existing ?: original)?.apps.orEmpty().toSet()) }
    var asksDelete by remember { mutableStateOf(false) }

    val title = when {
        original != null -> "Correction ${existing?.let(book::correctionNumber) ?: (book.correctionsOf(original).size + 1)}"
        existing != null -> "Edit work"
        isEvent -> "New event"
        isPlan -> "Plan work"
        else -> "Log work"
    }
    val canSave = original != null || task.isNotBlank()
    // Not ended yet: no end time is known.
    val isOpen = status == Status.IN_PROGRESS

    /** Moving the start moves the end along with it. */
    fun moveStart(to: LocalDateTime) {
        end = end.plus(Duration.between(start, to))
        start = to
    }

    fun moveEnd(to: LocalDateTime) { end = maxOf(to, start.plusMinutes(1)) }

    fun choose(option: Status) {
        if (status == Status.IN_PROGRESS && option != Status.IN_PROGRESS) {
            // The current time when that makes sense. Otherwise a time to correct by hand.
            if (canEndNow(start)) moveEnd(LocalDateTime.now()) else if (minutesBetween(start, end) <= 1) end = start.plusHours(1)
        }
        status = option
    }

    fun save() {
        val length = when {
            isPlan -> minutes
            status != Status.IN_PROGRESS -> minutesBetween(start, end)
            existing?.status == Status.IN_PROGRESS -> existing.minutes
            else -> 1 // running, see Job.isRunning
        }
        val job = Job(
            id = existing?.id ?: newId(), start = start.truncatedTo(ChronoUnit.MINUTES).toString(), minutes = length,
            clientID = original?.clientID ?: clientID, task = original?.task ?: task.trim(), type = original?.type ?: type,
            status = if (isPlan) Status.PLANNED else status, originalID = original?.id.orEmpty(),
            apps = AppUsed.entries.filter { it in apps }, notes = notes.trim(), reminder = if (isPlan) reminder else -1
        )
        Store.edit { it.save(job) }
        nav.back()
    }

    fun endNow() {
        val finishesNow = canEndNow(start)
        choose(Status.DONE)
        if (finishesNow) save()
    }

    val endNote = when {
        isPlan -> null
        !isOpen -> "Total: ${durationText(minutesBetween(start, end))}"
        !canSave -> "Name the task, then Save to start it. Press End when you finish."
        !canEndNow(start) -> "This was not started in the last 12 hours, so End lets you set the finish time."
        existing == null -> "Save to start the task. Press End when you finish."
        else -> "End logs the current time and completes the task."
    }

    PageFrame(title, left = "Cancel", action = { TextPill("Save", canSave, isRed = true, onClick = ::save) }) {
        if (!isEvent) GlassSegment(listOf(false, true), isPlan, { if (it) "Schedule" else "Log work" }) { isPlan = it }

        if (original != null) Group {
            FormRow(false) {
                Column {
                    Text(original.task, style = headStyle)
                    Text(listOfNotNull(book.clientOf(original)?.let(book::displayName), original.type).joinToString(" · "), style = smallStyle)
                }
            }
            FormRow { Field(notes, "What did the client ask to change?", lines = 2) { notes = it } }
        } else Group {
            FormRow(false) { Field(task, if (isEvent) "What is the event?" else "What are you working on?") { task = it } }
            ChoiceRow("Client", clientID, listOf("") + book.sortedClients.map { it.id }, { id -> book.client(id)?.let(book::displayName) ?: "No client" }) { clientID = it }
            // Includes the job's old type, if it was saved before the list changed.
            ChoiceRow("Type", type, (TYPES + listOfNotNull(existing?.type)).filter { it.isNotEmpty() }.distinct(), { it }) { type = it }
        }

        Group(footer = endNote) {
            TimeRow(if (isPlan) "Starts" else "Started", start, divider = false, onChange = ::moveStart)
            if (isPlan) {
                Column(Modifier.padding(horizontal = 18.dp).hairline().padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Duration: ${durationText(minutes)}", style = bodyStyle)
                    // 1h to 8h in quarter hours. Corrections can be shorter.
                    val options = ((if (original == null) 60 else 15)..480 step 15).toList()
                    // Opens near the chosen time, which may be far along the row.
                    val step = with(LocalDensity.current) { 88.dp.roundToPx() }
                    val scroll = rememberScrollState(maxOf(options.indexOf(minutes) - 1, 0) * step)
                    Row(Modifier.horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (minutes !in options) Chip(durationText(minutes), true) {}
                        options.forEach { Chip(durationText(it), it == minutes) { minutes = it } }
                    }
                }
                ChoiceRow("Remind me", reminder, (listOf(-1, 0, 15, 30, 60, 180, 1440) + reminder).distinct(), {
                    when (it) { -1 -> "Never"; 0 -> "At the start"; 60 -> "1 hour before"; 180 -> "3 hours before"; 1440 -> "1 day before"; else -> "$it min before" }
                }) { reminder = it }
            } else if (isOpen) FormRow {
                Text("End", style = bodyStyle, modifier = Modifier.weight(1f))
                EndButton("End task now", canSave, ::endNow)
            } else TimeRow("Ended", end, onChange = ::moveEnd)
        }

        if (!isPlan) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Status", style = smallStyle.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(start = 18.dp))
            StatusButtons(status, ::choose)
        }

        Group("Apps used") { AppPicker(apps) { apps = it } }

        if (original == null) Group("Notes") { FormRow(false) { Field(notes, "Optional", lines = 2) { notes = it } } }

        if (existing != null && original == null) {
            val rounds = book.correctionsOf(existing)
            val footer = if (rounds.isEmpty()) null else "${plural(rounds.size, "round")}, ${hoursText(rounds.sumOf { it.hours })} extra"
            Group("Client corrections", footer) {
                rounds.forEachIndexed { index, round ->
                    FormRow(index > 0, { nav.open(Page.EditJob(round.id)) }) {
                        Text("${index + 1}", style = headStyle.copy(color = Theme.softRed))
                        Column(Modifier.weight(1f)) {
                            Text(round.notes.ifEmpty { "No details" }, style = bodyStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(round.day.show("d MMM"), style = tinyStyle)
                        }
                        Text(durationText(round.minutes), style = smallStyle)
                    }
                }
                FormRow(rounds.isNotEmpty(), { nav.open(Page.NewJob(LocalDate.now(), correctionOf = existing.id)) }) {
                    Icon(Icons.Rounded.Add, null, tint = Theme.softRed)
                    Text("Add correction", style = bodyStyle.copy(color = Theme.softRed))
                }
            }
        }
        if (existing != null) DangerRow("Delete entry") { asksDelete = true }
    }
    if (asksDelete && existing != null) Confirm("Delete this job?", "It is removed from this phone, and from your Google Sheet if you connected one.", "Delete", { asksDelete = false }) {
        nav.back()
        Store.edit { it.deleteJob(existing.id) }
    }
}

/** Date and time buttons. They drop below the label when large text leaves no room. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimeRow(label: String, time: LocalDateTime, divider: Boolean = true, onChange: (LocalDateTime) -> Unit) {
    val context = LocalContext.current
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp).then(if (divider) Modifier.hairline() else Modifier).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, style = bodyStyle, modifier = Modifier.align(Alignment.CenterVertically))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(time.toLocalDate().show("d MMM yyyy"), false) { pickDate(context, time.toLocalDate()) { onChange(it.atTime(time.toLocalTime())) } }
            Chip(time.clock(), false) { pickTime(context, time.toLocalTime()) { onChange(time.toLocalDate().atTime(it)) } }
        }
    }
}

@Composable
private fun StatusButtons(selected: Status, onSelect: (Status) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in listOf(Status.IN_PROGRESS, Status.DONE, Status.NEEDS_REVIEW)) {
            val isSelected = option == selected
            Box(
            Modifier.weight(1f).then(if (isSelected) Modifier.clip(shape).background(Theme.redGradient).border(1.dp, Color.White.copy(alpha = 0.3f), shape) else Modifier.glass(18.dp))
                .clickable(role = Role.RadioButton) { onSelect(option) }.semantics { this.selected = isSelected }
                .heightIn(min = 50.dp).padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) { OneLine(option.label, headStyle.copy(fontSize = 15.sp)) }
        }
    }
}

/** Icons only. Grey until picked. */
@Composable
private fun AppPicker(selected: Set<AppUsed>, onChange: (Set<AppUsed>) -> Unit) {
    val grey = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    Row(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        AppUsed.entries.forEach { app ->
            val isOn = app in selected
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Checkbox) { onChange(if (isOn) selected - app else selected + app) }.describe(app.label + if (isOn) ", selected" else ""),
                contentAlignment = Alignment.Center
            ) {
                Image(painterResource(app.icon), null, Modifier.size(38.dp).alpha(if (isOn) 1f else 0.4f), colorFilter = if (isOn) null else grey)
                if (isOn) Box(Modifier.align(Alignment.BottomEnd).size(16.dp).clip(CircleShape).background(Theme.midRed).border(1.dp, Color.Black, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(11.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Client

@Composable
fun ClientScreen(book: Book, client: Client) {
    val nav = LocalNav.current
    val subs = book.subsOf(client)
    val family = (subs + client).map { it.id }.toSet()
    val jobs = book.jobs.filter { it.clientID in family }.sortedByDescending { it.start }
    val isSub = book.client(client.parentID) != null

    PageFrame(client.name, action = { RoundButton(Icons.Rounded.Edit, "Edit client", size = 46.dp) { nav.open(Page.EditClient(client.id)) } }) {
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                ClientAvatar(client, 76.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(hoursText(jobs.filter { it.isDone }.sumOf { it.hours }), style = display(30.sp))
                    Text(if (subs.isEmpty()) "Logged in total" else "Logged in total, with sub-clients", style = smallStyle)
                    book.client(client.parentID)?.let { Text("Under ${it.name}", style = smallStyle.copy(color = Color.White)) }
                    client.due?.let { Text("Due ${it.show("d MMM yyyy")}", style = smallStyle.copy(color = Color.White)) }
                }
            }
        }
        if (!isSub) {
            SectionTitle("Sub-clients") { TextPill("+ Add", true) { nav.open(Page.EditClient(parentID = client.id)) } }
            if (subs.isNotEmpty()) Column(Modifier.fillMaxWidth().glass()) {
                subs.forEachIndexed { index, sub ->
                    ClientRow(sub, jobs.filter { it.isDone && it.clientID == sub.id }.sumOf { it.hours }, "total", isSub = false, divider = index > 0)
                }
            }
        }
        SectionTitle("Work", "${jobs.size}")
        if (jobs.isEmpty()) EmptyCard("No work yet", "Work you log for this client shows up here.")
        // The newest hundred keep this page quick. The sheet has everything.
        for (job in jobs.take(100)) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(job.day.show("EEE, d MMM"), style = tinyStyle)
            JobCard(book, job)
        }
        if (jobs.size > 100) Text("Showing the latest 100 of ${jobs.size}.", style = smallStyle)
    }
}

@Composable
fun ClientForm(book: Book, existing: Client?, parentID: String) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var pattern by remember { mutableIntStateOf(existing?.pattern ?: 0) }
    var parent by remember { mutableStateOf(existing?.parentID ?: parentID) }
    var due by remember { mutableStateOf(existing?.due) }
    var logo by remember { mutableStateOf(existing?.logo) }
    var problem by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val file = withContext(Dispatchers.IO) { runCatching { saveLogo(context, uri) }.getOrNull() }
            if (file != null) { logo = file; problem = null } else problem = "That image could not be loaded. Try a different one."
        }
    }
    // One level of nesting only, so a client that has sub-clients stays a main client.
    val hasSubs = existing != null && book.subsOf(existing).isNotEmpty()
    val title = if (existing != null) "Edit client" else if (parent.isEmpty()) "New client" else "New sub-client"

    PageFrame(title, left = "Cancel", action = {
        TextPill("Save", name.isNotBlank(), isRed = true) {
            val client = (existing ?: Client(name = "")).copy(name = name.trim(), pattern = pattern, parentID = parent, deadline = due?.toString(), logo = logo)
            Store.edit { it.save(client) }
            nav.back()
        }
    }) {
        Group(footer = problem ?: "Logos stay on this phone.") {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ClientAvatar(Client(name = name).initials, PatternStyle.clients[Math.floorMod(pattern, PatternStyle.clients.size)], logo?.let { File(Store.logos, it) }, 72.dp)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(if (logo == null) "Add logo" else "Change logo", false) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    if (logo != null) Chip("Remove logo", false) { logo = null }
                }
            }
        }
        Group { FormRow(false) { Field(name, "Client name") { name = it } } }
        if (!hasSubs) Group(footer = "Choose a main client to make this a sub-client. Its hours count towards the main client.") {
            ChoiceRow("Main client", parent, listOf("") + book.mainClients.filter { it.id != existing?.id }.map { it.id }, { book.client(it)?.name ?: "None" }, divider = false) { parent = it }
        }
        Group("Pattern") {
            Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PatternStyle.clients.forEachIndexed { index, style ->
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                            .border(2.dp, if (index == pattern) Color.White else Color.Transparent, RoundedCornerShape(16.dp))
                            .clickable(role = Role.RadioButton) { pattern = index }.describe(style.name).padding(5.dp)
                    ) { PatternFill(style, Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))) }
                }
            }
        }
        Group {
            FormRow(false) {
                Text("Has deadline", style = bodyStyle, modifier = Modifier.weight(1f))
                RedSwitch(due != null) { due = if (it) LocalDate.now().plusWeeks(1) else null }
            }
            due?.let { date ->
                FormRow {
                    Text("Deadline", style = bodyStyle, modifier = Modifier.weight(1f))
                    Chip(date.show("d MMM yyyy"), false) { pickDate(context, date) { due = it } }
                }
            }
        }
    }
}

/** Logos are shown small, so 384 px is plenty. PNG keeps transparency. */
private fun saveLogo(context: Context, uri: Uri): String {
    val bitmap = if (android.os.Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val scale = minOf(1f, 384f / maxOf(info.size.width, info.size.height))
            decoder.setTargetSize(maxOf((info.size.width * scale).roundToInt(), 1), maxOf((info.size.height * scale).roundToInt(), 1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val full = context.contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it) }!!
        val scale = minOf(1f, 384f / maxOf(full.width, full.height))
        Bitmap.createScaledBitmap(full, maxOf((full.width * scale).roundToInt(), 1), maxOf((full.height * scale).roundToInt(), 1), true)
    }
    val name = "${newId()}.png"
    File(Store.logos, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return name
}

// ---------------------------------------------------------------- Work day

/** Shown once, the first time Worck is opened. */
@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var hours by rememberSaveable { mutableIntStateOf(WorkLimit.HOURS.toInt()) }
    var days by remember { mutableStateOf(WorkLimit.days) }

    Box(Modifier.fillMaxSize()) {
        AppBackground()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
                .padding(top = statusBarHeight() + 40.dp, bottom = 28.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Vanakkam 🙏", style = display(34.sp))
                Text("Set your work week. Worck uses it for your daily limit, reminders and charts. You can change it later in Settings.", style = bodyStyle.copy(color = Theme.dim))
            }
            WorkDayPicker(hours, days) { newHours, newDays -> hours = newHours; days = newDays }
            Box(
                Modifier.fillMaxWidth().clip(CircleShape).background(Theme.redGradient)
                    .clickable(role = Role.Button) { WorkLimit.set(context, hours, days); onDone() }.heightIn(min = 56.dp),
                contentAlignment = Alignment.Center
            ) { Text("Start", style = headStyle) }
        }
    }
}

@Composable
private fun WorkDayPicker(hours: Int, days: Set<DayOfWeek>, onChange: (Int, Set<DayOfWeek>) -> Unit) {
    Group("Working hours a day", "Log more than this and the bar on Today breaks.") {
        FormRow(false) {
            RoundButton(Icons.Rounded.Remove, "Fewer hours", size = 46.dp) { if (hours > WorkLimit.CHOICES.first) onChange(hours - 1, days) }
            Text(plural(hours, "hour"), style = display(26.sp).copy(textAlign = TextAlign.Center), modifier = Modifier.weight(1f))
            RoundButton(Icons.Rounded.Add, "More hours", size = 46.dp) { if (hours < WorkLimit.CHOICES.last) onChange(hours + 1, days) }
        }
    }
    Group("Working days", "${plural(days.size, "day")} a week. Daily reminders stay quiet on the other days.") {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (day in WEEK) {
                val isOn = day in days
                val name = day.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
                Box(
                    Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                        .then(if (isOn) Modifier.background(Theme.redGradient) else Modifier.background(Color.White.copy(alpha = 0.08f)))
                        // At least one day stays on.
                        .toggleable(isOn, role = Role.Checkbox) { if (!isOn) onChange(hours, days + day) else if (days.size > 1) onChange(hours, days - day) }
                        .semantics { contentDescription = name },
                    contentAlignment = Alignment.Center
                ) { Text(name.take(1), style = headStyle.copy(color = if (isOn) Color.White else Theme.dim)) }
            }
        }
    }
}

// ---------------------------------------------------------------- Notifications

@Composable
fun NotificationsScreen() {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    fun changed() { revision++; Alerts.refresh(context) }

    PageFrame("Settings") {
        WorkDayPicker(WorkLimit.HOURS.toInt(), WorkLimit.days) { hours, days -> WorkLimit.set(context, hours, days); changed() }
        Group("Fun") {
            FormRow(false) {
                Column(Modifier.weight(1f)) {
                    Text("Dark humour", style = bodyStyle)
                    Text("Jokes about death in quotes and alerts", style = tinyStyle)
                }
                RedSwitch(remember(revision) { Mood.isDark(context) }) { Mood.setDark(context, it); changed() }
            }
        }
        Text("Alerts", style = smallStyle.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(start = 18.dp))
        if (!Alerts.isAllowed(context)) Group {
            FormRow(false) { Text("Notifications are turned off for Worck in Android settings.", style = bodyStyle) }
            FormRow(true, {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }) { Text("Open settings", style = bodyStyle.copy(color = Theme.softRed)) }
        }
        for (kind in AlertKind.entries) {
            val isOn = remember(revision) { kind.isOn(context) }
            val time = remember(revision) { kind.time(context) }
            Group {
                FormRow(false) {
                    Column(Modifier.weight(1f)) {
                        Text(kind.title, style = bodyStyle)
                        Text(kind.detail, style = tinyStyle)
                    }
                    RedSwitch(isOn) { kind.setOn(context, it); changed() }
                }
                if (kind.defaultTime != null && isOn) FormRow {
                    Text("Time", style = bodyStyle, modifier = Modifier.weight(1f))
                    Chip(LocalDate.now().atTime(time).clock(), false) { pickTime(context, time) { kind.setTime(context, it); changed() } }
                }
            }
        }
Text("Worck ${BuildConfig.VERSION_NAME}. Made by @ssharan.27.\nNo account, no ads, no tracking. Your work stays on this phone unless you connect your own Google Sheet.",
            style = tinyStyle, modifier = Modifier.padding(horizontal = 18.dp))
    }
}

// ---------------------------------------------------------------- Google Sheet

@Composable
fun SheetScreen() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val status by SheetSync.status.collectAsState()
    var typed by remember { mutableStateOf("") }
    var asksDisconnect by remember { mutableStateOf(false) }
    val link = SheetLink.parse(typed, SheetSync.setupKey(context))
    var copied by remember { mutableStateOf<String?>(null) }

    PageFrame("Google Sheet") {
        if (status.link == null) {
            Text("Optional. Worck works fully without it. Connect your own Google Sheet to keep a copy of your log that you can open anywhere.",
                style = smallStyle, modifier = Modifier.padding(horizontal = 18.dp))
            Group("1. Put the script in your sheet", "The script has a private key inside. Send it only to yourself. The guide shows where to paste it.") {
                FormRow(false, {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Worck sheet script").putExtra(Intent.EXTRA_TEXT, SheetSync.script(context))
                    context.startActivity(Intent.createChooser(send, "Send to yourself"))
                }) { Text("Send script to my computer", style = bodyStyle.copy(color = Theme.softRed)) }
                FormRow(true, { clipboard.setText(AnnotatedString(SheetSync.script(context))); copied = "script" }) {
                    Text(if (copied == "script") "Copied" else "Copy script", style = bodyStyle.copy(color = Theme.softRed))
                }
            }
            Group("2. Paste the web app link", if (typed.isEmpty() || link != null) "Google shows this link after you deploy the script."
            else "That is not a web app link. It starts with https://script.google.com and ends with /exec.") {
                FormRow(false) { Field(typed, "https://script.google.com/…/exec", lines = 2, isSentence = false) { typed = it } }
                FormRow(true, { typed = clipboard.getText()?.text.orEmpty().trim() }) { Text("Paste", style = bodyStyle.copy(color = Theme.softRed)) }
            }
            Box(Modifier.align(Alignment.CenterHorizontally)) { TextPill("Connect", link != null, isRed = true) { link?.let { SheetSync.connect(context, it) } } }
        } else {
            Group(footer = status.problem) {
                ValueRow("Status", if (status.isSyncing) "Syncing" else if (status.problem != null) "Needs attention" else "Connected", false)
                if (status.lastSync > 0) ValueRow("Last sync", android.text.format.DateUtils.getRelativeTimeSpanString(status.lastSync, System.currentTimeMillis(), 60_000).toString())
                ValueRow("Waiting to send", "${status.waiting}")
            }
            Group(footer = "Updates arrive when you open Worck, when you pull down, and about every 15 minutes. Delete jobs in Worck, not in the sheet.") {
                FormRow(false, { SheetSync.syncSoon(context) }) { Text("Sync now", style = bodyStyle.copy(color = Theme.softRed)) }
                FormRow(true, { status.link?.let { clipboard.setText(AnnotatedString(it.text)); copied = "link" } }) {
                    Column {
                        Text(if (copied == "link") "Copied" else "Copy private link", style = bodyStyle.copy(color = Theme.softRed))
                        Text("Connects a new phone to this sheet. Treat it like a password", style = tinyStyle)
                    }
                }
                FormRow(true, { asksDisconnect = true }) { Text("Disconnect", style = bodyStyle.copy(color = Theme.softRed)) }
            }
        }
    }
    if (asksDisconnect) Confirm("Disconnect the sheet?", "Your work stays on this phone and in the sheet, but they stop updating each other.", "Disconnect", { asksDisconnect = false }) {
        SheetSync.disconnect(context)
    }
}

@Composable
private fun ValueRow(label: String, value: String, divider: Boolean = true) = FormRow(divider) {
    Text(label, style = bodyStyle, modifier = Modifier.weight(1f))
    Text(value, style = bodyStyle.copy(color = Theme.dim))
}
