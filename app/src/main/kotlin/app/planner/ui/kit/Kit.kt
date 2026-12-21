package app.planner.ui.kit

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.planner.core.Tone
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.LocalReducedMotion
import app.planner.ui.theme.Type
import app.planner.ui.theme.c

/** Every touch target is at least this big (design doc: anti-goal "touch targets under 48 dp"). */
val MinTouch = 48.dp

/**
 * The only way screens make something tappable (guarded by tools/ui_lint.py).
 * It guarantees a 48 dp target, a TalkBack role, an optional spoken label,
 * and a small press-down scale that starts on touch-down (none when animations are off).
 */
fun Modifier.tap(
    label: String? = null,
    role: Role = Role.Button,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    val s by animateFloatAsState(
        if (pressed && !reduced) 0.97f else 1f,
        if (reduced) tween(0) else spring(dampingRatio = 1f, stiffness = Spring.StiffnessHigh), label = "press",
    )
    this
        .sizeIn(minWidth = MinTouch, minHeight = MinTouch)
        .scale(s)
        .clickable(src, ripple(), enabled = enabled, role = role, onClickLabel = null, onClick = onClick)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
}

@Composable
fun T(text: String, style: androidx.compose.ui.text.TextStyle = Type.body, color: Color = LocalGlass.current.text.c, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE, align: TextAlign? = null) =
    Text(text, modifier, color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align)

@Composable
fun Secondary(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) =
    T(text, Type.caption, LocalGlass.current.secondary.c, modifier, maxLines)

@Composable
fun LargeTitle(title: String, subtitle: String? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            if (subtitle != null) Secondary(subtitle)
            T(title, Type.largeTitle, modifier = Modifier.semantics { heading() })
        }
        trailing()
    }
}

/** A grouped, inset list section (iOS style). */
@Composable
fun Group(header: String? = null, footer: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val g = LocalGlass.current
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        if (header != null) T(
            header.uppercase(), Type.captionStrong, g.secondary.c,
            Modifier.padding(start = 16.dp, bottom = 6.dp).semantics { heading() },
        )
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(g.card.c), content = content)
        if (footer != null) Secondary(footer, Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp))
    }
}

@Composable
fun Divider() = HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = LocalGlass.current.line.c)

/** A list row. Tappable when [onClick] is set; [value] sits on the right in secondary colour. */
@Composable
fun Line(
    title: String,
    detail: String? = null,
    value: String? = null,
    leading: (@Composable () -> Unit)? = null,
    chevron: Boolean = true,
    titleColor: Color? = null,
    label: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val g = LocalGlass.current
    val m = Modifier.fillMaxWidth().let { if (onClick != null) it.tap(label, onClick = onClick) else it.heightIn(min = MinTouch) }
    Row(m.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) { leading(); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            T(title, Type.body, titleColor ?: g.text.c)
            if (!detail.isNullOrBlank()) Secondary(detail)
        }
        if (value != null) { Spacer(Modifier.width(8.dp)); T(value, Type.body, g.secondary.c) }
        if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
        if (onClick != null && chevron) { Spacer(Modifier.width(6.dp)); Chevron() }
    }
}

@Composable
fun Chevron() = T("›", Type.title, LocalGlass.current.hint.c, Modifier.semantics { contentDescription = "" })

/** A row with a switch. The whole row toggles, and TalkBack reads it as one switch. */
@Composable
fun ToggleLine(title: String, detail: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    val g = LocalGlass.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = MinTouch)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            T(title)
            if (detail != null) Secondary(detail)
        }
        Switch(
            checked, null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = g.ok.c, checkedThumbColor = Color.White,
                uncheckedTrackColor = g.fill.c, uncheckedBorderColor = Color.Transparent, uncheckedThumbColor = Color.White,
            ),
        )
    }
}

/**
 * Segmented control. TalkBack reads it as a group of radio buttons, each saying if it is selected.
 * Labels wrap at large font sizes instead of being cut.
 */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val g = LocalGlass.current
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(g.fill.c).padding(3.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for ((v, text) in options) {
            val on = v == selected
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(9.dp))
                    .background(if (on) g.segment.c else Color.Transparent)
                    .then(if (on && !g.dark) Modifier.border(0.5.dp, g.line.c, RoundedCornerShape(9.dp)) else Modifier)
                    .selectable(on, role = Role.RadioButton) { onSelect(v) }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                T(text, if (on) Type.captionStrong else Type.caption, g.text.c, align = TextAlign.Center)
            }
        }
    }
}

/** A minus / value / plus control. Each button says what it does, and the value is read as the state. */
@Composable
fun Stepper(value: Int, range: IntRange, label: String, step: Int = 1, format: (Int) -> String = { it.toString() }, onChange: (Int) -> Unit) {
    val g = LocalGlass.current
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).background(g.fill.c).semantics(mergeDescendants = false) { stateDescription = format(value) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.tap("Decrease $label", enabled = value - step >= range.first) { onChange(value - step) }, contentAlignment = Alignment.Center) {
            T("-", Type.title, if (value - step >= range.first) g.accentText.c else g.hint.c)
        }
        T(format(value), Type.bodyStrong, modifier = Modifier.widthIn(44.dp), align = TextAlign.Center)
        Box(Modifier.tap("Increase $label", enabled = value + step <= range.last) { onChange(value + step) }, contentAlignment = Alignment.Center) {
            T("+", Type.title, if (value + step <= range.last) g.accentText.c else g.hint.c)
        }
    }
}

private fun Modifier.widthIn(min: Dp) = this.sizeIn(minWidth = min)

enum class ButtonKind { FILLED, TINTED, PLAIN, DANGER }

@Composable
fun Button(text: String, modifier: Modifier = Modifier, kind: ButtonKind = ButtonKind.FILLED, label: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val g = LocalGlass.current
    val (bg, fg) = when (kind) {
        ButtonKind.FILLED -> g.accent.c to g.onAccent.c
        ButtonKind.TINTED -> g.fill.c to g.accentText.c
        ButtonKind.PLAIN -> Color.Transparent to g.accentText.c
        ButtonKind.DANGER -> g.fill.c to g.badText.c
    }
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(if (enabled) bg else g.fill.c)
            .tap(label, enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { T(text, Type.bodyStrong, if (enabled) fg else g.hint.c, align = TextAlign.Center) }
}

/** Colour for a status, always paired with words (never colour alone). */
@Composable
fun toneText(t: Tone): Color {
    val g = LocalGlass.current
    return when (t) {
        Tone.SAFE -> g.okText.c
        Tone.ON_THE_LINE -> g.warnText.c
        Tone.BELOW -> g.badText.c
        Tone.NO_CLASSES -> g.secondary.c
    }
}

@Composable
fun toneFill(t: Tone): Color {
    val g = LocalGlass.current
    return when (t) {
        Tone.SAFE -> g.ok.c
        Tone.ON_THE_LINE -> g.warn.c
        Tone.BELOW -> g.bad.c
        Tone.NO_CLASSES -> g.hint.c
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    val g = LocalGlass.current
    Box(modifier.clip(RoundedCornerShape(50)).background(g.fill.c).padding(horizontal = 10.dp, vertical = 4.dp)) {
        T(text, Type.captionStrong, color, maxLines = 2)
    }
}

/** Attendance ring. The number and words sit beside or inside it, so colour is never the only signal. */
@Composable
fun Ring(fraction: Float, color: Color, size: Dp, stroke: Dp = 8.dp, center: @Composable () -> Unit = {}) {
    val g = LocalGlass.current
    val reduced = LocalReducedMotion.current
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), if (reduced) tween(0) else spring(dampingRatio = 1f, stiffness = Spring.StiffnessLow), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = stroke.toPx()
            val st = Stroke(w, cap = StrokeCap.Round)
            val inset = w / 2
            val sz = androidx.compose.ui.geometry.Size(this.size.width - w, this.size.height - w)
            drawArc(g.fill.c, 0f, 360f, false, Offset(inset, inset), sz, style = st)
            drawArc(color, -90f, 360f * f, false, Offset(inset, inset), sz, style = st)
        }
        center()
    }
}

@Composable
fun Dot(color: Color, size: Dp = 10.dp) = Box(Modifier.size(size).background(color, CircleShape))

@Composable
fun Space(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun IconTap(icon: ImageVector, label: String, tint: Color = LocalGlass.current.accentText.c, onClick: () -> Unit) {
    Box(Modifier.clip(CircleShape).tap(label, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

/** A round text button (used where an icon font would add size): "+", "‹", "›". */
@Composable
fun GlyphTap(glyph: String, label: String, filled: Boolean = false, onClick: () -> Unit) {
    val g = LocalGlass.current
    Box(
        Modifier.clip(CircleShape).background(if (filled) g.accent.c else g.fill.c).tap(label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { T(glyph, Type.title, if (filled) g.onAccent.c else g.accentText.c) }
}

val ScreenPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp)

/**
 * Tap plus press-and-hold. TalkBack offers the hold as a named action ([holdLabel]).
 * Lives here so every touch target keeps the 48 dp minimum and a role (tools/ui_lint.py).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.tapOrHold(label: String? = null, holdLabel: String, role: Role = Role.Button, onHold: () -> Unit, onClick: () -> Unit): Modifier =
    this.sizeIn(minWidth = MinTouch, minHeight = MinTouch)
        .then(Modifier.combinedClickable(role = role, onLongClickLabel = holdLabel, onLongClick = onHold, onClick = onClick))
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)

/** Small line icons drawn in code, so no icon font is needed. */
enum class Glyph { MENU, MORE, BACK, PLUS, TODAY, RING, CHECK }

@Composable
fun GlyphIcon(glyph: Glyph, color: Color, size: Dp = 24.dp, filled: Boolean = false) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val s = w / 24f
        val st = Stroke(1.9f * s, cap = StrokeCap.Round)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, Offset(x1 * s, y1 * s), Offset(x2 * s, y2 * s), 2f * s, StrokeCap.Round)
        when (glyph) {
            Glyph.MENU -> { line(4f, 7f, 20f, 7f); line(4f, 12f, 20f, 12f); line(4f, 17f, 20f, 17f) }
            Glyph.MORE -> for (y in listOf(5.5f, 12f, 18.5f)) drawCircle(color, 1.9f * s, Offset(12f * s, y * s))
            Glyph.BACK -> { line(15f, 5f, 8f, 12f); line(8f, 12f, 15f, 19f) }
            Glyph.PLUS -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            Glyph.TODAY -> {
                val r = androidx.compose.ui.geometry.CornerRadius(3f * s)
                if (filled) drawRoundRect(color, Offset(3.5f * s, 5f * s), androidx.compose.ui.geometry.Size(17f * s, 15f * s), r)
                else drawRoundRect(color, Offset(3.5f * s, 5f * s), androidx.compose.ui.geometry.Size(17f * s, 15f * s), r, style = st)
                line(8f, 3f, 8f, 7f); line(16f, 3f, 16f, 7f)
            }
            Glyph.RING -> {
                drawCircle(color.copy(alpha = if (filled) 1f else 0.35f), 8f * s, Offset(12f * s, 12f * s), style = Stroke(2.2f * s))
                if (!filled) drawArc(color, -90f, 250f, false, Offset(4f * s, 4f * s), androidx.compose.ui.geometry.Size(16f * s, 16f * s), style = Stroke(2.6f * s, cap = StrokeCap.Round))
            }
            Glyph.CHECK -> {
                val r = androidx.compose.ui.geometry.CornerRadius(4f * s)
                drawRoundRect(color, Offset(4f * s, 4f * s), androidx.compose.ui.geometry.Size(16f * s, 16f * s), r, style = if (filled) androidx.compose.ui.graphics.drawscope.Fill else st)
                val tick = if (filled) Color.White else color
                drawLine(tick, Offset(8f * s, 12f * s), Offset(11f * s, 15f * s), 2f * s, StrokeCap.Round)
                drawLine(tick, Offset(11f * s, 15f * s), Offset(16f * s, 9f * s), 2f * s, StrokeCap.Round)
            }
        }
    }
}

/** A round icon button with a spoken label. */
@Composable
fun GlyphButton(glyph: Glyph, label: String, filled: Boolean = false, onClick: () -> Unit) {
    val g = LocalGlass.current
    Box(
        Modifier.clip(CircleShape).background(if (filled) g.accent.c else Color.Transparent).tap(label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { GlyphIcon(glyph, if (filled) g.onAccent.c else g.text.c) }
}

/** The top bar of every screen: one button on the left, a centred title, an optional button on the right. */
@Composable
fun AppBar(title: String, left: Glyph, leftLabel: String, onLeft: () -> Unit, titleLabel: String? = null, onTitle: (() -> Unit)? = null, right: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphButton(left, leftLabel, onClick = onLeft)
        Box(
            Modifier.weight(1f).then(if (onTitle != null) Modifier.tap(titleLabel, onClick = onTitle) else Modifier.semantics { heading() }),
            contentAlignment = Alignment.Center,
        ) { T(title, Type.title, maxLines = 1, align = TextAlign.Center) }
        if (right != null) right() else Spacer(Modifier.width(MinTouch))
    }
}
