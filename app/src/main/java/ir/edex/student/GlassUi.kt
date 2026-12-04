package ir.edex.student

import androidx.compose.animation.animateColorAsState
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.*
import androidx.compose.material3.Switch
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Selectable app themes. The glass themes are dark, translucent and colour-tinted. */
enum class AppTheme(
    val key: String,
    val label: String,
    val dark: Boolean,
    val top: Color,
    val bottom: Color,
    val accent: Color,
    val surface: Color
) {
    BLUE("BLUE", "آبی", true, Color(0xFF050B1F), Color(0xFF0A2A5E), Color(0xFF4FC3F7), Color(0xFF10244A)),
    PURPLE("PURPLE", "بنفش", true, Color(0xFF12061F), Color(0xFF3A0F5E), Color(0xFFC77DFF), Color(0xFF2A1148)),
    GREEN("GREEN", "سبز", true, Color(0xFF03140F), Color(0xFF07503C), Color(0xFF2EE6A6), Color(0xFF0B3A2D)),
    GOLD("GOLD", "طلایی", true, Color(0xFF140C03), Color(0xFF4A2E0A), Color(0xFFFFB84D), Color(0xFF3A260C)),
    DARK("DARK", "تیره", true, Color(0xFF0B0D12), Color(0xFF161A22), Color(0xFF4C8DFF), Color(0xFF1B1F29)),
    OLED("OLED", "سیاه (OLED)", true, Color(0xFF000000), Color(0xFF000000), Color(0xFF00E5FF), Color(0xFF0A0A0A)),
    LIGHT("LIGHT", "روشن", false, Color(0xFFF4F6FA), Color(0xFFE3E8F1), Color(0xFF3B7BF6), Color(0xFFFFFFFF));

    val text: Color get() = if (dark) Color.White else Color(0xFF111827)
    val oled: Boolean get() = key == "OLED"

    companion object {
        fun fromKey(key: String?): AppTheme = entries.firstOrNull { it.key == key } ?: BLUE
    }
}

val LocalAppTheme = compositionLocalOf { AppTheme.BLUE }

fun AppTheme.colorScheme(): ColorScheme =
    if (dark) darkColorScheme(
        primary = accent,
        onPrimary = Color.Black,
        secondary = accent,
        background = bottom,
        surface = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surface,
        onSurface = Color.White,
        onBackground = Color.White,
        onSurfaceVariant = Color(0xCCFFFFFF),
        surfaceVariant = Color(0x33FFFFFF),
        outline = accent.copy(alpha = 0.6f),
        outlineVariant = Color(0x33FFFFFF),
        error = Color(0xFFFF8A80)
    ) else lightColorScheme(
        primary = accent,
        onPrimary = Color.White,
        secondary = accent,
        background = bottom,
        surface = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = surface,
        onSurface = Color(0xFF111827),
        onBackground = Color(0xFF111827),
        onSurfaceVariant = Color(0xFF4B5563),
        surfaceVariant = Color(0x22000000),
        outline = accent.copy(alpha = 0.6f),
        error = Color(0xFFD32F2F)
    )

/**
 * Glass surface: translucent gradient fill, soft accent-tinted edge light.
 * (A true backdrop blur needs Android 12+ RenderEffect; this look works on every supported version.)
 */
@Composable
fun Modifier.glass(shape: Shape = RoundedCornerShape(20.dp), selected: Boolean = false): Modifier {
    val t = LocalAppTheme.current
    val fillTop = if (t.oled) Color.White.copy(alpha = 0.10f) else if (t.dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.90f)
    val fillBottom = if (t.oled) Color.White.copy(alpha = 0.02f) else if (t.dark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.65f)
    val edgeTop = t.accent.copy(alpha = if (selected) 0.95f else 0.55f)
    val edgeBottom = (if (t.dark) Color.White else t.accent).copy(alpha = if (t.dark) 0.12f else 0.25f)
    return this
        .clip(shape)
        .background(Brush.verticalGradient(listOf(fillTop, fillBottom)))
        .background(Brush.linearGradient(listOf(Color.White.copy(alpha = if (t.dark) 0.07f else 0.22f), Color.Transparent), start = Offset.Zero, end = Offset(420f, 420f)))
        .then(if (selected) Modifier.background(t.accent.copy(alpha = if (t.oled) 0.34f else 0.20f)) else Modifier)
        .border(1.dp, Brush.verticalGradient(listOf(edgeTop, edgeBottom)), shape)
}

/** Floating glass bubbles + soft glows behind everything; frozen (calm) while an exam is running or when disabled. */
@Composable
fun GlassBackground(modifier: Modifier = Modifier, calm: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val t = LocalAppTheme.current
    val phase = remember { Animatable(0f) }
    LaunchedEffect(calm) {
        if (!calm) {
            while (true) {
                phase.animateTo(phase.value + (2 * PI).toFloat(), tween(24_000, easing = LinearEasing))
            }
        }
    }
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(t.top, t.bottom)))
    ) {
        Box(
            Modifier.fillMaxSize().drawBehind {
                val w = size.width
                val h = size.height
                val ph = phase.value
                val frac = ph / (2 * PI).toFloat()
                val glowA = if (t.oled) 0.30f else if (t.dark) 0.36f else 0.20f
                fun glow(bx: Float, by: Float, r: Float, shift: Float, alpha: Float, color: Color) {
                    val c = Offset(w * (bx + 0.10f * sin(ph + shift)), h * (by + 0.06f * cos(ph + shift)))
                    val rad = w * r
                    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center = c, radius = rad), radius = rad, center = c)
                }
                glow(0.90f, 0.10f, 0.85f, 0f, glowA, t.accent)
                glow(0.05f, 0.85f, 0.80f, 2f, glowA * 0.7f, t.accent)
                glow(0.55f, 0.50f, 0.50f, 4f, glowA * 0.4f, if (t.dark) Color.White else t.accent)

                val tone = if (t.dark) Color.White else t.accent
                val bubbles = listOf(
                    floatArrayOf(0.12f, 0.90f, 34f, 1f, 0f, 0.9f),
                    floatArrayOf(0.30f, 0.40f, 18f, 2f, 1f, 0.8f),
                    floatArrayOf(0.55f, 0.70f, 52f, 1f, 2f, 0.7f),
                    floatArrayOf(0.78f, 0.30f, 26f, 2f, 3f, 0.9f),
                    floatArrayOf(0.90f, 0.85f, 40f, 1f, 4f, 0.7f),
                    floatArrayOf(0.42f, 0.15f, 22f, 1f, 5f, 0.8f),
                    floatArrayOf(0.68f, 0.55f, 14f, 2f, 6f, 0.9f),
                    floatArrayOf(0.20f, 0.60f, 44f, 1f, 7f, 0.6f)
                )
                bubbles.forEach { bb ->
                    var yy = (bb[1] - bb[3] * frac) % 1f
                    if (yy < 0f) yy += 1f
                    val edge = (minOf(yy, 1f - yy) / 0.12f).coerceIn(0f, 1f)
                    val a = bb[5] * edge
                    val r = bb[2].dp.toPx()
                    val c = Offset(w * (bb[0] + 0.04f * sin(ph * 2f + bb[4])), h * yy)
                    drawCircle(
                        Brush.radialGradient(
                            listOf(tone.copy(alpha = 0.04f * a), tone.copy(alpha = 0.18f * a)),
                            center = Offset(c.x - r * 0.3f, c.y - r * 0.3f), radius = r * 1.3f
                        ),
                        radius = r, center = c
                    )
                    drawCircle(tone.copy(alpha = 0.32f * a), radius = r, center = c, style = Stroke(1.5.dp.toPx()))
                    drawCircle(Color.White.copy(alpha = 0.38f * a), radius = r * 0.18f, center = Offset(c.x - r * 0.4f, c.y - r * 0.4f))
                }
            }
        )
        content()
    }
}

/* ---------- haptics ---------- */

/** Direct vibration (works regardless of the system "touch feedback" switch); gated by the in-app setting. */
class HapticController(private val context: Context, private val enabled: () -> Boolean) {
    @Suppress("DEPRECATION")
    private val vibrator: Vibrator? by lazy {
        try {
            if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            else context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } catch (e: Exception) { null }
    }
    fun tick() = pulse(20L, 150)
    fun strong() = pulse(50L, 255)
    private fun pulse(ms: Long, amplitude: Int) {
        if (!enabled()) return
        val v = vibrator ?: return
        try {
            if (!v.hasVibrator()) return
            val amp = if (v.hasAmplitudeControl()) amplitude else VibrationEffect.DEFAULT_AMPLITUDE
            v.vibrate(VibrationEffect.createOneShot(ms, amp))
        } catch (e: Exception) { }
    }
}

val LocalHaptics = compositionLocalOf<HapticController?> { null }
val LocalGap = compositionLocalOf { 14.dp }

/* ---------- press effects: spring scale + touch shine ---------- */

private class PressFx(val scale: State<Float>, val shine: State<Float>, val pos: State<Offset>)

@Composable
private fun rememberPressFx(source: MutableInteractionSource): PressFx {
    val pressed by source.collectIsPressedAsState()
    val pos = remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(source) {
        source.interactions.collect { if (it is PressInteraction.Press) pos.value = it.pressPosition }
    }
    val scale = animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "pressScale")
    val shine = animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 90 else 380), label = "pressShine")
    return remember(scale, shine, pos) { PressFx(scale, shine, pos) }
}

private fun Modifier.pressScale(fx: PressFx): Modifier =
    graphicsLayer { scaleX = fx.scale.value; scaleY = fx.scale.value }

private fun Modifier.pressShine(fx: PressFx): Modifier = drawWithContent {
    drawContent()
    val s = fx.shine.value
    if (s > 0.01f) {
        val r = size.maxDimension * 0.75f
        val c = fx.pos.value
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.32f * s), Color.Transparent), center = c, radius = r), radius = r, center = c)
    }
}

/** Light haptic tick for selections. */
@Composable
fun rememberTick(): () -> Unit {
    val h = LocalHaptics.current
    return remember(h) { { h?.tick() } }
}

@Composable
private fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    primary: Boolean,
    contentPadding: PaddingValues,
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val fx = rememberPressFx(source)
    val haptics = LocalHaptics.current
    Row(
        modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .pressScale(fx)
            .glass(RoundedCornerShape(16.dp), selected = primary)
            .pressShine(fx)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    haptics?.tick()
                    onClick()
                }
            )
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/*
 * These same-named functions intentionally shadow the Material 3 ones inside this package
 * (same-package declarations win over star imports), so every Button/Card in the app is glass.
 */
@Composable
internal fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    content: @Composable RowScope.() -> Unit
) = GlassButton(onClick, modifier, enabled, true, contentPadding, content)

@Composable
internal fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
    content: @Composable RowScope.() -> Unit
) = GlassButton(onClick, modifier, enabled, false, contentPadding, content)

@Composable
internal fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.glass(), content = content)
}

@Composable
fun GlassHero(size: Dp = 150.dp) {
    val t = LocalAppTheme.current
    Box(Modifier.size(size * 1.6f), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawCircle(Brush.radialGradient(listOf(t.accent.copy(alpha = 0.5f), Color.Transparent)))
            }
        )
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.size(size * 1.35f)
        )
    }
}

@Composable
fun ThemePicker(current: AppTheme, onPick: (AppTheme) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppTheme.entries.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { theme ->
                    val selected = theme == current
                    val shape = RoundedCornerShape(18.dp)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(96.dp)
                            .clip(shape)
                            .background(Brush.verticalGradient(listOf(theme.top, theme.bottom)))
                            .drawBehind {
                                val c = Offset(size.width * 0.85f, size.height * 0.2f)
                                drawCircle(
                                    Brush.radialGradient(listOf(theme.accent.copy(alpha = 0.55f), Color.Transparent), center = c, radius = size.width * 0.7f),
                                    radius = size.width * 0.7f, center = c
                                )
                            }
                            .border(if (selected) 2.dp else 1.dp, theme.accent.copy(alpha = if (selected) 1f else 0.4f), shape)
                            .clickable(role = Role.RadioButton) { onPick(theme) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("تم ${theme.label}", color = theme.text, style = MaterialTheme.typography.titleMedium)
                            if (selected) Text("✓ فعال", color = theme.accent, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/* Every Text in this package shows digits as Persian digits. */
@Composable
internal fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    style: TextStyle = LocalTextStyle.current
) {
    androidx.compose.material3.Text(
        text = text.toPersianDigits(),
        modifier = modifier,
        color = color,
        fontWeight = fontWeight,
        textAlign = textAlign,
        style = style
    )
}

/** Solid, colourful call-to-action button (used for the final submit / save actions). */
@Composable
fun PrimaryActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Color(0xFF16A34A),
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val source = remember { MutableInteractionSource() }
    val fx = rememberPressFx(source)
    val haptics = LocalHaptics.current
    Row(
        modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .pressScale(fx)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.2f), color)))
            .border(1.dp, Color.White.copy(alpha = 0.35f), shape)
            .pressShine(fx)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    haptics?.strong()
                    onClick()
                }
            )
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            ProvideTextStyle(LocalTextStyle.current.merge(TextStyle(fontWeight = FontWeight.Bold))) {
                content()
            }
        }
    }
}

/** Donut timer: accent while > 50% left, orange after half, red in the last minute. */
@Composable
fun TimerDonut(remainingMs: Long, totalMs: Long, label: String, modifier: Modifier = Modifier) {
    val t = LocalAppTheme.current
    val frac = if (totalMs > 0) (remainingMs.toFloat() / totalMs).coerceIn(0f, 1f) else 0f
    val target = when {
        remainingMs <= 60_000L -> Color(0xFFFF4D4D)
        frac <= 0.5f -> Color(0xFFFFA726)
        else -> t.accent
    }
    val color by animateColorAsState(target, tween(600), label = "timerColor")
    val track = (if (t.dark) Color.White else Color.Black).copy(alpha = 0.14f)
    val urgent = remainingMs in 1..60_000L
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 1f,
        targetValue = if (urgent) 1.07f else 1f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "pulseScale"
    )
    Box(modifier.size(96.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 9.dp.toPx()
            val stroke = Stroke(width = w, cap = StrokeCap.Round)
            val topLeft = Offset(w / 2, w / 2)
            val arcSize = Size(size.width - w, size.height - w)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = stroke)
            if (frac > 0f) drawArc(color, -90f, 360f * frac, false, topLeft, arcSize, style = stroke)
            // milestone markers: 30 and 10 minutes before the end
            listOf(30L, 10L).forEach { m ->
                val ms = m * 60_000L
                if (totalMs > ms * 12 / 10) {
                    val f = ms.toFloat() / totalMs
                    val ang = (-90.0 + 360.0 * f) * PI / 180.0
                    val r = (size.width - w) / 2
                    val c = Offset(size.width / 2 + (r * cos(ang)).toFloat(), size.height / 2 + (r * sin(ang)).toFloat())
                    drawCircle(t.text.copy(alpha = 0.85f), 3.dp.toPx(), c)
                }
            }
        }
        Text(label, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
}

/** Frosted glass card: blurred colour glows behind the content (real blur on Android 12+). */
@Composable
fun FrostedCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalAppTheme.current
    val shape = RoundedCornerShape(28.dp)
    Box(modifier.glass(shape)) {
        Box(
            Modifier.matchParentSize().blur(28.dp).drawBehind {
                val c1 = Offset(size.width * 0.15f, size.height * 0.2f)
                drawCircle(
                    Brush.radialGradient(listOf(t.accent.copy(alpha = 0.55f), Color.Transparent), center = c1, radius = size.width * 0.6f),
                    radius = size.width * 0.6f, center = c1
                )
                val c2 = Offset(size.width * 0.9f, size.height * 0.9f)
                drawCircle(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = if (t.dark) 0.25f else 0.5f), Color.Transparent), center = c2, radius = size.width * 0.6f),
                    radius = size.width * 0.6f, center = c2
                )
            }
        )
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

/** Confirmation dialog with glass buttons. */
@Composable
fun GlassDialog(
    title: String,
    message: String,
    confirmText: String,
    dismissText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val t = LocalAppTheme.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)) {
        CompositionLocalProvider(
            LocalContentColor provides t.text,
            LocalLayoutDirection provides LayoutDirection.Rtl
        ) {
            val shape = RoundedCornerShape(24.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(t.surface.copy(alpha = 0.92f), shape)
                    .glass(shape)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(message, Modifier.fillMaxWidth(), textAlign = TextAlign.Justify, style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(dismissText) }
                    Button(onClick = onConfirm, modifier = Modifier.weight(1f)) { Text(confirmText) }
                }
            }
        }
    }
}


/** Shimmering placeholder shown while a file is being checked / opened. */
@Composable
fun LoadingSkeleton(modifier: Modifier = Modifier) {
    val t = LocalAppTheme.current
    val x by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)),
        label = "shimmerX"
    )
    val tint = if (t.dark) Color.White else Color.Black
    val base = tint.copy(alpha = 0.10f)
    val hi = tint.copy(alpha = 0.28f)
    Column(modifier.fillMaxWidth().glass().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(0.55f, 1f, 0.8f).forEach { frac ->
            Box(
                Modifier.fillMaxWidth(frac).height(14.dp).clip(RoundedCornerShape(7.dp)).drawBehind {
                    val w = size.width
                    drawRect(Brush.horizontalGradient(listOf(base, hi, base), startX = w * (x - 0.5f), endX = w * (x + 0.5f)))
                }
            )
        }
    }
}

/** Question navigator: numbered dots (answered = filled, starred = ★ badge), tap to jump. */
@Composable
fun QuestionDots(
    total: Int,
    current: Int,
    isAnswered: (Int) -> Boolean,
    isStarred: (Int) -> Boolean,
    onJump: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val t = LocalAppTheme.current
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val gold = Color(0xFFFFC107)
    LaunchedEffect(current) {
        val item = with(density) { 44.dp.toPx() }
        scroll.animateScrollTo((current * item - item * 2).toInt().coerceAtLeast(0))
    }
    val tint = if (t.dark) Color.White else Color.Black
    Row(
        modifier.fillMaxWidth().horizontalScroll(scroll).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(total) { i ->
            val cur = i == current
            val ans = isAnswered(i)
            val size by animateDpAsState(if (cur) 34.dp else 30.dp, spring(), label = "dot")
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(size)
                        .clip(CircleShape)
                        .background(
                            when {
                                cur -> t.accent
                                ans -> t.accent.copy(alpha = 0.35f)
                                else -> tint.copy(alpha = 0.10f)
                            }
                        )
                        .border(1.dp, if (cur) t.text.copy(alpha = 0.9f) else t.accent.copy(alpha = if (ans) 0.7f else 0.3f), CircleShape)
                        .clickable(role = Role.Button) { onJump(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "${i + 1}",
                        color = if (cur) (if (t.dark) Color.Black else Color.White) else t.text,
                        fontWeight = if (cur) FontWeight.Bold else null,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                if (isStarred(i)) {
                    Text("★", color = gold, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.TopEnd))
                }
            }
        }
    }
}

@Composable
fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val t = LocalAppTheme.current
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(16.dp)).clickable(role = Role.Switch) { onChange(!checked) }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = t.text.copy(alpha = 0.7f))
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun ReviewChips(items: List<Int>, color: Color, onJump: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { i ->
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier.clip(shape).background(color.copy(alpha = 0.22f)).border(1.dp, color.copy(alpha = 0.7f), shape)
                    .clickable(role = Role.Button) { onJump(i) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) { Text("${i + 1}", fontWeight = FontWeight.Bold) }
        }
    }
}

/** Finish confirmation with a review of starred / unanswered questions (tap a number to go back to it). */
@Composable
fun ReviewDialog(
    total: Int,
    answered: Int,
    starred: List<Int>,
    unanswered: List<Int>,
    onJump: (Int) -> Unit,
    onFinish: () -> Unit,
    onDismiss: () -> Unit
) {
    val t = LocalAppTheme.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)) {
        CompositionLocalProvider(
            LocalContentColor provides t.text,
            LocalLayoutDirection provides LayoutDirection.Rtl
        ) {
            val shape = RoundedCornerShape(24.dp)
            Column(
                Modifier.fillMaxWidth().background(t.surface.copy(alpha = 0.92f), shape).glass(shape).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("پایان آزمون", style = MaterialTheme.typography.titleLarge)
                Text(
                    "به $answered سؤال از $total سؤال پاسخ داده‌اید. پس از ثبت، امکان تغییر پاسخ‌ها وجود ندارد.",
                    Modifier.fillMaxWidth(), textAlign = TextAlign.Justify, style = MaterialTheme.typography.bodyMedium
                )
                if (starred.isNotEmpty()) {
                    Text("سؤال‌های ستاره‌دار (برای مرور):", fontWeight = FontWeight.Bold)
                    ReviewChips(starred, Color(0xFFFFC107), onJump)
                }
                if (unanswered.isNotEmpty()) {
                    Text("سؤال‌های بدون پاسخ:", fontWeight = FontWeight.Bold)
                    ReviewChips(unanswered, MaterialTheme.colorScheme.error, onJump)
                }
                if (starred.isNotEmpty() || unanswered.isNotEmpty()) {
                    Text("برای رفتن به هر سؤال، روی شماره‌اش بزنید.", style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("بازگشت به آزمون") }
                    Button(onClick = onFinish, modifier = Modifier.weight(1f)) { Text("بله، پایان و ثبت") }
                }
            }
        }
    }
}

/** Opening animation: logo springs in over the theme background, then fades away. */
@Composable
fun SplashOverlay(onDone: () -> Unit) {
    val t = LocalAppTheme.current
    val logo = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        logo.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessLow))
        delay(450)
        fade.animateTo(0f, tween(380))
        onDone()
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            .background(Brush.verticalGradient(listOf(t.top, t.bottom)))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(240.dp).graphicsLayer {
                    val s = 0.5f + 0.5f * logo.value
                    scaleX = s; scaleY = s
                    alpha = logo.value.coerceIn(0f, 1f)
                },
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.fillMaxSize().drawBehind {
                    drawCircle(Brush.radialGradient(listOf(t.accent.copy(alpha = 0.55f), Color.Transparent)))
                })
                Image(painter = painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(200.dp))
            }
            Text(
                "آزمون یار",
                color = t.text,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.graphicsLayer { alpha = logo.value.coerceIn(0f, 1f) }
            )
        }
    }
}

private fun rnd(i: Int, k: Int): Float = (((i * 7919 + k * 104729 + 13) % 997) / 997f)

/** Big celebration: expanding rings, two particle waves, falling confetti and a bouncing check mark. */
@Composable
fun CelebrationBurst(modifier: Modifier = Modifier) {
    val t = LocalAppTheme.current
    val haptics = LocalHaptics.current
    val p = remember { Animatable(0f) }
    val p2 = remember { Animatable(0f) }
    val check = remember { Animatable(0f) }
    val glow by rememberInfiniteTransition(label = "celebGlow").animateFloat(
        initialValue = 0.9f, targetValue = 1.25f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "celebGlowScale"
    )
    LaunchedEffect(Unit) {
        haptics?.strong()
        check.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = Spring.StiffnessMedium))
    }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(2800, easing = LinearOutSlowInEasing)) }
    LaunchedEffect(Unit) { delay(550); p2.animateTo(1f, tween(2400, easing = LinearOutSlowInEasing)) }
    val green = Color(0xFF16A34A)
    val colors = listOf(t.accent, Color(0xFFFFD54F), Color.White, Color(0xFF69F0AE), Color(0xFFFF6B9D), Color(0xFF40C4FF))
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height * 0.45f)
            val maxR = minOf(size.width, size.height) * 0.62f
            for (k in 0 until 3) {
                val pr = (p.value * 1.5f - k * 0.22f).coerceIn(0f, 1f)
                if (pr > 0f && pr < 1f) {
                    drawCircle(colors[k].copy(alpha = 0.55f * (1f - pr)), radius = maxR * 1.4f * pr, center = c, style = Stroke(3.dp.toPx()))
                }
            }
            for (wave in 0..1) {
                val pw = if (wave == 0) p.value else p2.value
                val a = (1f - pw).coerceIn(0f, 1f)
                val n = 40
                for (i in 0 until n) {
                    val ang = i * (2 * PI / n) + wave * 0.08
                    val d = maxR * (0.5f + 0.7f * rnd(i, wave)) * pw
                    val pt = Offset(c.x + (d * cos(ang)).toFloat() * 1.5f, c.y + (d * sin(ang)).toFloat())
                    drawCircle(colors[(i + wave) % colors.size].copy(alpha = a), radius = (3f + 4f * rnd(i, 5)).dp.toPx() * (1f - 0.5f * pw), center = pt)
                }
            }
            for (i in 0 until 44) {
                val x = size.width * rnd(i, 1)
                val speed = 0.6f + 0.5f * rnd(i, 2)
                val y = -20.dp.toPx() + (size.height + 40.dp.toPx()) * (p.value * speed)
                val sway = sin(p.value * 8f + i) * 12.dp.toPx()
                val a = if (p.value > 0.8f) ((1f - p.value) / 0.2f).coerceIn(0f, 1f) else 1f
                val pivot = Offset(x + sway, y)
                rotate(p.value * 720f * (if (i % 2 == 0) 1f else -1f) + i * 20f, pivot) {
                    drawRect(colors[i % colors.size].copy(alpha = a), topLeft = Offset(pivot.x - 4.dp.toPx(), pivot.y - 6.dp.toPx()), size = Size(8.dp.toPx(), 12.dp.toPx()))
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(104.dp).graphicsLayer { scaleX = glow * check.value; scaleY = glow * check.value; alpha = 0.30f }.background(green, CircleShape))
                Box(
                    Modifier.size(88.dp).graphicsLayer { scaleX = check.value; scaleY = check.value }.background(green, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("✓", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.displaySmall)
                }
            }
            Text(
                "فایل پاسخ با موفقیت ذخیره شد",
                color = t.text,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.graphicsLayer { alpha = check.value.coerceIn(0f, 1f) }
            )
        }
    }
}
