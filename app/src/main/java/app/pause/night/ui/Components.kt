package app.pause.night.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pause.night.Phrases
import app.pause.night.R
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The pause sign: Pause's mark. */
@Composable
fun PauseGlyph(color: Color = P.moon, height: Dp = 14.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(height * 0.25f)) {
        repeat(2) {
            Box(Modifier.width(height * 0.32f).height(height).clip(RoundedCornerShape(50)).background(color))
        }
    }
}

/**
 * The two bars of the pause sign, used as a clock. Each bar fills from the bottom.
 */
@Composable
fun PauseBars(left: Float, right: Float, height: Dp, rightColor: Color = P.moonSoft, barWidth: Dp = 76.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Bar(left, P.moon, height, barWidth)
        Bar(right, rightColor, height, barWidth)
    }
}

@Composable
private fun Bar(fill: Float, color: Color, height: Dp, width: Dp) {
    Box(
        Modifier.width(width).height(height).clip(RoundedCornerShape(18.dp)).background(P.raised2),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(fill.coerceIn(0f, 1f)).background(color))
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onBack).semantics { contentDescription = "Back" },
                contentAlignment = Alignment.CenterStart,
            ) { Icon(painterResource(R.drawable.ic_back), null, tint = P.dim, modifier = Modifier.size(22.dp)) }
        }
        Text(title, style = Type.bar)
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun BrandBar(title: String = "Pause", trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
        PauseGlyph()
        Spacer(Modifier.width(10.dp))
        Text(title, style = Type.bar.copy(color = P.text, fontWeight = Type.item.fontWeight))
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

enum class Style { Primary, Quiet, Outline }

@Composable
fun PButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: Style = Style.Primary,
    icon: Int? = null,
    height: Dp = if (style == Style.Primary) 58.dp else 52.dp,
    enabled: Boolean = true,
) {
    val (bg, fg) = when (style) {
        Style.Primary -> P.moon to P.moonInk
        Style.Quiet -> P.raised2 to P.text
        Style.Outline -> Color.Transparent to P.text
    }
    Row(
        modifier
            .height(height)
            .clip(RoundedCornerShape(15.dp))
            .background(if (enabled) bg else P.raised2)
            .then(if (style == Style.Outline) Modifier.border(1.5.dp, P.hair, RoundedCornerShape(15.dp)) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, tint = if (enabled) fg else P.faint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = Type.button.copy(color = if (enabled) fg else P.faint), maxLines = 1)
    }
}

/**
 * A button that only fires after being held for [holdMillis]. The fill shows progress.
 * Used where a reflex tap would undo the point of the app.
 */
@Composable
fun HoldButton(
    text: String,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Int = 1500,
    height: Dp = 52.dp,
    quiet: Boolean = false,
) {
    // Timed with the clock, not an animation: with "Remove animations" on, animations finish
    // instantly and a tap would count as a full hold.
    var progress by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(15.dp))
            .then(if (quiet) Modifier else Modifier.border(1.5.dp, P.hair, RoundedCornerShape(15.dp)))
            .drawBehind {
                drawRect(P.raised2, size = size.copy(width = size.width * progress))
            }
            .semantics {
                role = Role.Button
                onClick(label = text) { onComplete(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    val job = scope.launch {
                        val start = System.nanoTime()
                        while (true) {
                            val elapsed = (System.nanoTime() - start) / 1_000_000f
                            progress = (elapsed / holdMillis).coerceAtMost(1f)
                            if (elapsed >= holdMillis) break
                            delay(16)
                        }
                        onComplete()
                        progress = 0f
                    }
                    tryAwaitRelease()
                    if (job.isActive) {
                        job.cancel()
                        progress = 0f
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Type.button.copy(color = if (quiet) P.faint else P.text, fontSize = if (quiet) Type.small.fontSize else Type.button.fontSize))
    }
}

@Composable
fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair))

@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    titleStyle: TextStyle = Type.item,
) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .heightIn(min = 56.dp)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) { leading(); Spacer(Modifier.width(14.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = titleStyle)
                if (subtitle != null) Text(subtitle, style = Type.small, modifier = Modifier.padding(top = 2.dp))
            }
            if (trailing != null) { Spacer(Modifier.width(12.dp)); trailing() }
        }
        Divider()
    }
}

@Composable
fun Radio(selected: Boolean) {
    Box(
        Modifier.size(22.dp).clip(CircleShape)
            .border(1.75.dp, if (selected) P.moon else P.faint, CircleShape)
            .padding(5.dp)
            .clip(CircleShape)
            .background(if (selected) P.moon else Color.Transparent),
    )
}

@Composable
fun PSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = P.moonInk,
            checkedTrackColor = P.moon,
            checkedBorderColor = P.moon,
            uncheckedThumbColor = P.faint,
            uncheckedTrackColor = P.raised2,
            uncheckedBorderColor = P.faint,
        ),
    )
}

@Composable
fun AppTile(label: String, icon: ImageBitmap? = null) {
    if (icon != null) {
        Image(icon, null, Modifier.size(38.dp))
        return
    }
    Box(
        Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(P.raised2),
        contentAlignment = Alignment.Center,
    ) { Text(label.take(1).uppercase(), style = Type.item) }
}

@Composable
fun Overline(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), style = Type.label, modifier = modifier)

/** A note with the accent rule down its left edge, editable in place. */
@Composable
fun NoteField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, readOnly: Boolean = false) {
    Box(
        modifier
            .fillMaxWidth()
            .drawBehind { drawLine(P.moon, Offset(0f, 0f), Offset(0f, size.height), strokeWidth = 2.dp.toPx()) }
            .padding(start = 14.dp, top = 2.dp, bottom = 2.dp),
    ) {
        if (value.isEmpty()) Text(placeholder, style = Type.body.copy(color = P.faint))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            readOnly = readOnly,
            textStyle = Type.body,
            cursorBrush = SolidColor(P.moon),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** A plain text field on a raised background. */
@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Dp = 52.dp,
    keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    bg: Color = P.raised,
) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        if (value.isEmpty()) Text(placeholder, style = Type.body.copy(color = P.faint))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            textStyle = Type.body,
            singleLine = singleLine,
            cursorBrush = SolidColor(P.moon),
            keyboardOptions = keyboard,
            // Fill the box so a tap anywhere in a tall field focuses it, not just the first line.
            modifier = Modifier.fillMaxWidth().heightIn(min = (minHeight - 28.dp).coerceAtLeast(0.dp)),
        )
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(P.raised).padding(16.dp)) { content() }
}

@Composable
fun CenterNote(text: String, modifier: Modifier = Modifier) =
    Text(text, style = Type.small, textAlign = TextAlign.Center, modifier = modifier.fillMaxWidth())

/**
 * The prompt shown over an app. Go home is the large default. Continuing means typing back
 * [phrase], or a hold when [phrase] is null (a light prompt).
 */
@Composable
fun PromptSheet(
    appLabel: String,
    body: String,
    phrase: String?,
    onGoHome: () -> Unit,
    onContinue: (typed: String?) -> Unit,
    onWriteDown: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Color(0xB30A0B0D)).pointerInput(Unit) { detectTapGestures { } }) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .imePadding()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(P.ink)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 40.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(P.hair))
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PauseGlyph(height = 13.dp)
                Spacer(Modifier.width(8.dp))
                Text("Pause", style = Type.small)
            }
            Spacer(Modifier.height(12.dp))
            Text("What did you open $appLabel for?", style = Type.h2)
            Spacer(Modifier.height(8.dp))
            Text(body, style = Type.bodyDim)
            Spacer(Modifier.height(24.dp))
            PButton("Go home", onGoHome, Modifier.fillMaxWidth(), icon = R.drawable.ic_home)
            Spacer(Modifier.height(14.dp))
            if (phrase == null) {
                HoldButton("Hold to continue to $appLabel", { onContinue(null) }, Modifier.fillMaxWidth())
            } else {
                TypeBack(appLabel, phrase) { onContinue(it) }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onWriteDown).padding(12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_pen), null, tint = P.moon, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Write it down instead", style = Type.button.copy(color = P.moon, fontSize = Type.small.fontSize))
            }
        }
    }
}

/**
 * Type it back: retype the phrase to continue. Matching forgives case, punctuation, extra spaces
 * and one wrong letter for every 12 characters.
 */
@Composable
fun TypeBack(appLabel: String, phrase: String, onContinue: (String) -> Unit) {
    var typed by remember(phrase) { mutableStateOf("") }
    val ok = Phrases.matches(typed, phrase)
    Text("To continue, type this:", style = Type.small)
    Spacer(Modifier.height(6.dp))
    Text("“$phrase”", style = Type.item.copy(color = P.text), modifier = Modifier.semantics { contentDescription = "Phrase: $phrase" })
    Spacer(Modifier.height(10.dp))
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(P.raised)
            .border(1.5.dp, if (ok) P.moon else P.hair, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
        if (typed.isEmpty()) Text("Type it here", style = Type.body.copy(color = P.faint))
        BasicTextField(
            value = typed,
            onValueChange = { typed = it },
            textStyle = Type.body,
            cursorBrush = SolidColor(P.moon),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Type the phrase" },
        )
    }
    Spacer(Modifier.height(10.dp))
    PButton("Continue to $appLabel", { onContinue(typed) }, Modifier.fillMaxWidth(), Style.Outline, height = 50.dp, enabled = ok)
}

/** "Out tonight?" over a watched app inside the evening window. Small, and never blocks the app. */
@Composable
fun AskSheet(onStart: () -> Unit, onNotTonight: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 56.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(P.raised)
            .border(1.dp, P.hair, RoundedCornerShape(22.dp))
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PauseGlyph(height = 13.dp)
            Spacer(Modifier.width(8.dp))
            Text("Pause", style = Type.small)
        }
        Spacer(Modifier.height(8.dp))
        Text("Out tonight?", style = Type.h2)
        Spacer(Modifier.height(4.dp))
        Text("Start a night with your last focus and apps.", style = Type.small)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PButton("Not tonight", onNotTonight, Modifier.weight(1f), Style.Quiet, height = 48.dp)
            PButton("Start night", onStart, Modifier.weight(1f), height = 48.dp)
        }
    }
}

/**
 * Strict mode: your focus, full screen, when you unlock the phone during a night. Got it only
 * works after [holdMillis], so it gets read rather than swiped past.
 */
@Composable
fun UnlockCard(focus: String, note: String, holdMillis: Long, onDone: () -> Unit, onReset: () -> Unit) {
    var ready by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { delay(holdMillis); ready = true }
    Column(
        Modifier
            .fillMaxSize()
            .background(P.ink)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = 28.dp, end = 28.dp, top = 72.dp, bottom = 48.dp),
    ) {
        Spacer(Modifier.weight(1f))
        PauseGlyph(height = 22.dp)
        Spacer(Modifier.height(18.dp))
        Text("TONIGHT", style = Type.label.copy(color = P.moon))
        Spacer(Modifier.height(10.dp))
        Text(focus, style = Type.h1.copy(fontSize = Type.h1.fontSize * 1.35f, lineHeight = Type.h1.lineHeight * 1.35f))
        if (note.isNotBlank()) {
            Spacer(Modifier.height(16.dp))
            Text(note, style = Type.body.copy(fontSize = Type.body.fontSize * 1.2f, lineHeight = Type.body.lineHeight * 1.2f, color = P.text.copy(alpha = 0.85f)))
        }
        Spacer(Modifier.weight(1.4f))
        PButton("Got it", onDone, Modifier.fillMaxWidth(), enabled = ready)
        Spacer(Modifier.height(10.dp))
        PButton("I need a reset", onReset, Modifier.fillMaxWidth(), Style.Quiet)
    }
}

/** Your focus over the top of the home screen during a night. Never takes a tap. */
@Composable
fun HomeBanner(focus: String, note: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(P.ink)
            .border(1.dp, P.moonSoft, RoundedCornerShape(22.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PauseGlyph(height = 22.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("TONIGHT", style = Type.label.copy(color = P.moon))
            Spacer(Modifier.height(2.dp))
            Text(focus, style = Type.h2, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (note.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(note, style = Type.small.copy(color = P.text.copy(alpha = 0.8f)), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
    }
}

/** A chip that toggles, for tags and days. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(19.dp))
            .background(if (selected) P.moon else P.raised)
            .border(1.dp, if (selected) P.moon else P.hair, RoundedCornerShape(19.dp))
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Type.small.copy(color = if (selected) P.moonInk else P.text))
    }
}
