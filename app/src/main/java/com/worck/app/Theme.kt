package com.worck.app

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

object Theme {
    val red = Color(1f, 0.20f, 0.24f)
    /** Lighter red for text and values on glass. */
    val softRed = Color(1f, 0.50f, 0.52f)
    val midRed = Color(0.86f, 0.07f, 0.14f)
    val deepRed = Color(0.42f, 0.02f, 0.07f)
    val ink = Color(0.03f, 0.025f, 0.03f)
    val dim = Color.White.copy(alpha = 0.68f)
    val redGradient = Brush.verticalGradient(listOf(Color(0.95f, 0.16f, 0.21f), Color(0.70f, 0.03f, 0.10f)))
}

@Composable
fun WorckTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = Theme.softRed, onPrimary = Color.White, background = Theme.ink, surface = Color(0xFF1C1718),
        surfaceContainer = Color(0xFF2A2324), onSurface = Color.White, onBackground = Color.White, error = Theme.softRed
    )
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalContentColor provides Color.White, content = content)
    }
}

/** Type for titles and numbers. */
private val displayFont = FontFamily(Font(R.font.montserrat_semibold, FontWeight.SemiBold))

fun display(size: TextUnit) = TextStyle(
    fontSize = size, fontFamily = displayFont, fontWeight = FontWeight.SemiBold, color = Color.White, fontFeatureSettings = "tnum"
)

val bodyStyle = TextStyle(fontSize = 16.sp, color = Color.White)
val headStyle = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
val smallStyle = TextStyle(fontSize = 14.sp, color = Theme.dim)
val tinyStyle = TextStyle(fontSize = 12.sp, color = Theme.dim)

// ---------------------------------------------------------------- Patterns

enum class PatternKind { STRIPES, DOTS, GRID, CHEVRONS, WAVES, BARS }

data class PatternStyle(val name: String, val kind: PatternKind, val base: Color, val mark: Color) {
    companion object {
        /** One per client. */
        val clients = listOf(
            PatternStyle("Red stripes", PatternKind.STRIPES, Theme.red, Theme.deepRed),
            PatternStyle("White dots", PatternKind.DOTS, Color.White, Theme.midRed),
            PatternStyle("Crimson grid", PatternKind.GRID, Theme.deepRed, Color(1f, 0.45f, 0.47f)),
            PatternStyle("Black chevrons", PatternKind.CHEVRONS, Color(0xFF1A1A1A), Theme.red),
            PatternStyle("Rose waves", PatternKind.WAVES, Color(1f, 0.74f, 0.74f), Theme.midRed),
            PatternStyle("Mono bars", PatternKind.BARS, Color(0xFF242424), Color.White)
        )
        val none = PatternStyle("No client", PatternKind.STRIPES, Color(0xFF525252), Color(0xFF858585))
        val planned = PatternStyle("Planned", PatternKind.STRIPES, Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.50f))
        fun of(client: Client?) = client?.let { clients[Math.floorMod(it.pattern, clients.size)] } ?: none
    }
}

/** Every pattern looks the same after moving up by this many dp. */
const val PATTERN_REPEAT = 24f

/** Fills the drawing area. [flow] is how far the pattern has drifted up, in dp. */
fun DrawScope.drawPattern(style: PatternStyle, flow: Float = 0f) {
    val u = density
    drawRect(style.base)
    clipRect {
        translate(top = -flow * u) {
            val w = size.width
            val h = size.height + PATTERN_REPEAT * u
            fun steps(from: Float, to: Float, by: Float) = generateSequence(from) { it + by }.takeWhile { it <= to }
            val path = Path()
            when (style.kind) {
                PatternKind.STRIPES -> {
                    for (x in steps(-h, w, 8 * u)) { path.moveTo(x, h); path.lineTo(x + h, 0f) }
                    drawPath(path, style.mark, style = Stroke(2.5f * u))
                }
                PatternKind.DOTS -> steps(3 * u, h + 3 * u, 6 * u).forEachIndexed { row, y ->
                    for (x in steps(if (row % 2 == 1) 6.5f * u else 3 * u, w + 3 * u, 7 * u)) drawCircle(style.mark, 1.6f * u, Offset(x, y))
                }
                PatternKind.GRID -> {
                    for (x in steps(4 * u, w, 8 * u)) { path.moveTo(x, 0f); path.lineTo(x, h) }
                    for (y in steps(4 * u, h, 8 * u)) { path.moveTo(0f, y); path.lineTo(w, y) }
                    drawPath(path, style.mark, style = Stroke(1.2f * u))
                }
                PatternKind.CHEVRONS -> {
                    for (y in steps(-2 * u, h + 8 * u, 8 * u)) {
                        path.moveTo(0f, y)
                        steps(5 * u, w + 5 * u, 5 * u).forEachIndexed { i, x -> path.lineTo(x, if (i % 2 == 0) y - 4 * u else y) }
                    }
                    drawPath(path, style.mark, style = Stroke(2.2f * u))
                }
                PatternKind.WAVES -> {
                    for (y in steps(3 * u, h + 4 * u, 8 * u)) {
                        path.moveTo(0f, y)
                        for (x in steps(u, w + u, u)) path.lineTo(x, y + sin(x / u / 16 * 2 * PI).toFloat() * 2.2f * u)
                    }
                    drawPath(path, style.mark, style = Stroke(2 * u))
                }
                PatternKind.BARS -> {
                    for (x in steps(3 * u, w, 7 * u)) { path.moveTo(x, 0f); path.lineTo(x, h) }
                    drawPath(path, style.mark, style = Stroke(2 * u))
                }
            }
        }
    }
}

@Composable
fun PatternFill(style: PatternStyle, modifier: Modifier = Modifier, flows: Boolean = false) {
    if (flows) {
        val clock = rememberClock()
        Canvas(modifier) { drawPattern(style, ((clock.value * 7) % PATTERN_REPEAT).toFloat()) }
    } else {
        Canvas(modifier) { drawPattern(style) }
    }
}

// ---------------------------------------------------------------- Glass

private val glassFill = Brush.linearGradient(listOf(Color(0xE6544A4C), Color(0xE62C2829)))
private val glassRim = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.12f), Theme.red.copy(alpha = 0.35f)))

/** Lighter than the black behind it, with a bright rim, so it always stands out. */
fun Modifier.glass(radius: Dp = 26.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    return clip(shape).background(glassFill, shape).border(1.dp, glassRim, shape)
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, padding: Dp = 20.dp, spacing: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().glass().padding(padding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
}

// ---------------------------------------------------------------- Shared controls

@Composable
fun RoundButton(icon: ImageVector, label: String, isRed: Boolean = false, size: Dp = 50.dp, tint: Color = Color.White, onClick: () -> Unit) {
    val look = if (isRed) Modifier.clip(CircleShape).background(Theme.redGradient).border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
    else Modifier.glass(size / 2)
    Box(Modifier.size(size).then(look).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(size * 0.46f))
    }
}

/** Text that gets smaller until it fits on one line. */
@Composable
fun OneLine(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    var scale by remember(text) { mutableFloatStateOf(1f) }
    var fits by remember(text) { mutableStateOf(false) }
    Text(
        text, modifier.drawWithContent { if (fits) drawContent() }, style = style.copy(fontSize = style.fontSize * scale),
        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (it.hasVisualOverflow && scale > 0.45f) scale *= 0.94f else fits = true }
    )
}

@Composable
fun ScreenTitle(title: String, subtitle: String, actions: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(subtitle, style = smallStyle)
            OneLine(title, display(27.sp), Modifier.semantics { heading() })
        }
        actions()
    }
}

@Composable
fun SectionTitle(text: String, detail: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = headStyle.copy(fontSize = 20.sp), modifier = Modifier.weight(1f).semantics { heading() })
        if (detail != null) Text(detail, style = smallStyle)
        action?.invoke()
    }
}

@Composable
fun <T> GlassSegment(options: List<T>, selected: T, title: (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().glass(26.dp).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (option in options) {
            val isSelected = option == selected
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(CircleShape)
                    .then(if (isSelected) Modifier.background(Theme.redGradient) else Modifier)
                    .clickable(role = Role.Tab) { onSelect(option) },
                contentAlignment = Alignment.Center
            ) {
                Text(title(option), style = headStyle.copy(fontSize = 15.sp, color = if (isSelected) Color.White else Theme.dim))
            }
        }
    }
}

@Composable
fun Chip(text: String, isSelected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape)
            .then(if (isSelected) Modifier.background(Theme.redGradient) else Modifier.background(Color.White.copy(alpha = 0.14f)))
            .clickable(role = Role.RadioButton, onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, style = bodyStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium)) }
}

@Composable
fun Badge(text: String) {
    Text(
        text, style = tinyStyle.copy(color = Color.White, fontWeight = FontWeight.SemiBold), maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(Theme.midRed.copy(alpha = 0.45f))
            .border(1.dp, Theme.red.copy(alpha = 0.8f), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
fun RedSwitch(checked: Boolean, onChange: (Boolean) -> Unit) = Switch(
    checked, onChange, colors = SwitchDefaults.colors(
        checkedTrackColor = Theme.midRed, checkedThumbColor = Color.White,
        uncheckedTrackColor = Color.White.copy(alpha = 0.18f), uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent
    )
)

@Composable
fun EmptyCard(title: String, message: String) {
    GlassCard(padding = 26.dp, spacing = 8.dp) {
        Text(title, style = headStyle, modifier = Modifier.align(Alignment.CenterHorizontally))
        Text(message, style = smallStyle.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center), modifier = Modifier.fillMaxWidth())
    }
}

/** The client's logo, or a patterned tile with initials when there is none. */
@Composable
fun ClientAvatar(initials: String, style: PatternStyle, logo: File?, size: Dp) {
    val shape = RoundedCornerShape(size * 0.32f)
    val image = remember(logo) { logo?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() } }
    Box(Modifier.size(size).clip(shape).border(1.dp, Color.White.copy(alpha = 0.3f), shape), contentAlignment = Alignment.Center) {
        if (image != null) {
            Image(image, null, Modifier.fillMaxSize().background(Color.White), contentScale = ContentScale.Fit)
        } else {
            PatternFill(style, Modifier.fillMaxSize())
            Box(Modifier.size(size * 0.64f).clip(CircleShape).background(Theme.ink), contentAlignment = Alignment.Center) {
                Text(initials, style = TextStyle(fontSize = (size.value * 0.27f).sp, fontWeight = FontWeight.Bold, color = Color.White), maxLines = 1)
            }
        }
    }
}

@Composable
fun ClientAvatar(client: Client, size: Dp) =
    ClientAvatar(client.initials, PatternStyle.of(client), client.logo?.let { File(Store.logos, it) }, size)

/** Pattern bar that drifts, and grows in from the left. */
@Composable
fun FlowingBar(style: PatternStyle, share: Float, modifier: Modifier = Modifier) {
    val grown = rememberGrowth(share)
    val clock = rememberClock()
    Canvas(modifier.height(24.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f))) {
        val width = maxOf(size.width * grown.value, size.height)
        val bar = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, width, size.height, androidx.compose.ui.geometry.CornerRadius(size.height / 2)))
        }
        drawContext.canvas.save()
        drawContext.canvas.clipPath(bar)
        drawPattern(style, ((clock.value * 7) % PATTERN_REPEAT).toFloat())
        drawContext.canvas.restore()
        drawPath(bar, Color.White.copy(alpha = 0.3f), style = Stroke(density))
    }
}

fun Modifier.hairline(): Modifier = drawBehind {
    drawLine(Color.White.copy(alpha = 0.14f), Offset(0f, 0f), Offset(size.width, 0f), density)
}

fun Modifier.describe(text: String) = semantics(mergeDescendants = true) { contentDescription = text }
