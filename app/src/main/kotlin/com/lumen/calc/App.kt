package com.lumen.calc

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.Path as AndroidPath
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.File
import android.app.Activity
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal val LocalDockSpace = compositionLocalOf { 0.dp }


enum class Lang { EN, ZH }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
private enum class Stage { LANGUAGE, TERMS, GUIDE, MAIN }
private enum class MainTab { CALC, PRESETS, NOTES, WORDS, FOCUS, TODOS, AI, SETTINGS }

internal fun tr(lang: Lang, en: String, zh: String): String = if (lang == Lang.EN) en else zh

private class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("lumen_prefs", Context.MODE_PRIVATE)

    var lang: Lang
        get() = runCatching { Lang.valueOf(sp.getString("lang", "EN") ?: "EN") }.getOrDefault(Lang.EN)
        set(value) = sp.edit().putString("lang", value.name).apply()

    var fontId: String
        get() = sp.getString("font", "system") ?: "system"
        set(value) = sp.edit().putString("font", value).apply()

    fun fontWeightFor(id: String): Int = sp.getInt("fontWeight_$id", 400)
    fun setFontWeight(id: String, weight: Int) {
        sp.edit().putInt("fontWeight_$id", weight).apply()
    }

    var themeMode: ThemeMode
        get() = runCatching { ThemeMode.valueOf(sp.getString("theme", "SYSTEM") ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM)
        set(value) = sp.edit().putString("theme", value.name).apply()

    var uiStyle: UiStyle
        get() = runCatching { UiStyle.valueOf(sp.getString("uiStyle", "ROUNDED") ?: "ROUNDED") }.getOrDefault(UiStyle.ROUNDED)
        set(value) = sp.edit().putString("uiStyle", value.name).apply()

    var keyOutlines: Boolean
        get() = if (sp.contains("keyOutlines")) sp.getBoolean("keyOutlines", false) else uiStyle == UiStyle.SHARP
        set(value) = sp.edit().putBoolean("keyOutlines", value).apply()

    var dockTimeoutSec: Int
        get() = sp.getInt("dockTimeoutSec", 2).coerceIn(0, 60)
        set(value) = sp.edit().putInt("dockTimeoutSec", value.coerceIn(0, 60)).apply()

    var piDigits: Int
        get() = sp.getInt("piDigits", 15)
        set(value) = sp.edit().putInt("piDigits", value).apply()

    var palette: AppPalette
        get() = runCatching { AppPalette.valueOf(sp.getString("palette", "EMERALD") ?: "EMERALD") }.getOrDefault(AppPalette.EMERALD)
        set(value) = sp.edit().putString("palette", value.name).apply()

    var textScale: Float
        get() = sp.getFloat("textScale", 1f)
        set(value) = sp.edit().putFloat("textScale", value).apply()

    var haptics: Boolean
        get() = sp.getBoolean("haptics", true)
        set(value) = sp.edit().putBoolean("haptics", value).apply()

    var reminderEnabled: Boolean
        get() = sp.getBoolean("reminderEnabled", false)
        set(value) = sp.edit().putBoolean("reminderEnabled", value).apply()

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(value) = sp.edit().putBoolean("onboarded", value).apply()

    fun exit(context: Context) {
        (context as? Activity)?.finish()
    }
}

@Composable
fun LumenApp(initialTab: String? = null, initialScientific: Boolean = false, initialAutostartPomodoro: Boolean = false) {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    var lang by remember { mutableStateOf(prefs.lang) }
    var fontId by remember { mutableStateOf(prefs.fontId) }
    val userFontStore = remember { UserFontStore(context) }
    val userFonts = remember { mutableStateListOf<FontChoice>().apply { addAll(userFontStore.load()) } }
    val allFonts = FONT_CHOICES + userFonts
    var fontWeight by remember(fontId) { mutableStateOf(prefs.fontWeightFor(fontId)) }
    var themeMode by remember { mutableStateOf(prefs.themeMode) }
    var uiStyle by remember { mutableStateOf(prefs.uiStyle) }
    var keyOutlines by remember { mutableStateOf(prefs.keyOutlines) }
    var dockTimeoutSec by remember { mutableStateOf(prefs.dockTimeoutSec) }
    var piDigits by remember { mutableStateOf(prefs.piDigits) }
    var palette by remember { mutableStateOf(prefs.palette) }
    var textScale by remember { mutableStateOf(prefs.textScale) }
    var haptics by remember { mutableStateOf(prefs.haptics) }
    var reminder by remember { mutableStateOf(prefs.reminderEnabled) }
    var stage by remember { mutableStateOf(if (prefs.onboarded) Stage.MAIN else Stage.LANGUAGE) }

    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val fontChoice = allFonts.firstOrNull { it.id == fontId } ?: FONT_CHOICES.first()
    val weightOptions = fontChoice.weightOptions
    val currentWeight = fontChoice.effectiveWeight(fontWeight)
    val family = fontFamilyOf(fontChoice, currentWeight)
    val tokens = if (uiStyle == UiStyle.SHARP) SharpTokens else RoundedTokens
    val baseDensity = LocalDensity.current

    CompositionLocalProvider(
        LocalStyleTokens provides tokens,
        LocalUiStyle provides uiStyle,
        LocalKeyOutlines provides keyOutlines,
        LocalDensity provides Density(baseDensity.density, baseDensity.fontScale * textScale),
    ) {
        LumenTheme(
            darkTheme = dark,
            fontFamily = family,
            palette = palette,
            fontWeight = currentWeight,
            weighted = fontChoice.hasWeights,
            weightMin = weightOptions.first(),
            weightMax = weightOptions.last(),
        ) {
            val view = LocalView.current
            SideEffect {
                if (!view.isInEditMode) {
                    val window = (view.context as? Activity)?.window ?: return@SideEffect
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !dark
                    controller.isAppearanceLightNavigationBars = !dark
                }
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                AnimatedContent(
                    targetState = stage,
                    transitionSpec = {
                        (fadeIn(tween(300)) + slideInHorizontally(tween(340)) { it / 10 }) togetherWith
                            (fadeOut(tween(180)) + slideOutHorizontally(tween(240)) { -it / 10 })
                    },
                    label = "stage",
                ) { s ->
                    when (s) {
                        Stage.LANGUAGE -> LanguageScreen(initial = lang) { picked ->
                            lang = picked
                            prefs.lang = picked
                            stage = Stage.TERMS
                        }

                        Stage.TERMS -> TermsScreen(
                            lang = lang,
                            onAgree = { stage = Stage.GUIDE },
                            onExit = { prefs.exit(context) },
                        )

                        Stage.GUIDE -> GuideScreen(lang = lang) {
                            prefs.onboarded = true
                            stage = Stage.MAIN
                        }

                        Stage.MAIN -> MainScreen(
                            lang = lang,
                            currentFont = fontChoice,
                            fontChoices = allFonts,
                            onFontAdded = { choice ->
                                if (userFonts.none { it.id == choice.id }) userFonts.add(choice)
                            },
                            onFontRemoved = { choice ->
                                userFonts.removeAll { it.id == choice.id }
                                if (fontId == choice.id) {
                                    fontId = "system"
                                    prefs.fontId = "system"
                                }
                            },
                            themeMode = themeMode,
                            onLangChange = { lang = it; prefs.lang = it },
                            onFontChange = { fontId = it; prefs.fontId = it },
                            fontWeight = currentWeight,
                            onFontWeightChange = { fontWeight = it; prefs.setFontWeight(fontId, it) },
                            onThemeChange = { themeMode = it; prefs.themeMode = it },
                            onStyleChange = { uiStyle = it; prefs.uiStyle = it },
                            keyOutlines = keyOutlines,
                            onKeyOutlinesChange = { keyOutlines = it; prefs.keyOutlines = it },
                            dockTimeoutSec = dockTimeoutSec,
                            onDockTimeoutChange = { dockTimeoutSec = it; prefs.dockTimeoutSec = it },
                            palette = palette,
                            onPaletteChange = { palette = it; prefs.palette = it },
                            textScale = textScale,
                            onTextScaleChange = { textScale = it; prefs.textScale = it },
                            hapticsEnabled = haptics,
                            onHapticsChange = { haptics = it; prefs.haptics = it },
                            reminderEnabled = reminder,
                            onReminderChange = { reminder = it; prefs.reminderEnabled = it },
                            piDigits = piDigits,
                            onPiDigitsChange = { piDigits = it; prefs.piDigits = it },
                            onOpenGuide = { stage = Stage.TERMS },
                            initialTab = initialTab,
                            initialScientific = initialScientific,
                            initialAutostartPomodoro = initialAutostartPomodoro,
                        )
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ */
/*  Shared bits                                                        */
/* ------------------------------------------------------------------ */

@Composable
private fun Modifier.sharpOutline(shape: Shape): Modifier {
    val outlined = LocalKeyOutlines.current
    val cs = MaterialTheme.colorScheme
    return if (outlined) this.border(BorderStroke(1.dp, cs.outlineVariant), shape) else this
}

private class HistoryStore(context: Context) {
    private val sp = context.getSharedPreferences("lumen_history", Context.MODE_PRIVATE)

    fun load(): List<String> = runCatching {
        val arr = JSONArray(sp.getString("list", "[]") ?: "[]")
        (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())

    fun add(item: String): List<String> {
        val list = (listOf(item) + load()).take(60)
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        sp.edit().putString("list", arr.toString()).apply()
        return list
    }

    fun clear() {
        sp.edit().putString("list", "[]").apply()
    }

    fun saveAll(list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        sp.edit().putString("list", arr.toString()).apply()
    }

    fun remove(item: String): List<String> {
        val list = load().filter { it != item }
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        sp.edit().putString("list", arr.toString()).apply()
        return list
    }
}

@Composable
internal fun SmallChip(label: String, active: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.small)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (active) cs.secondaryContainer else cs.surfaceVariant.copy(alpha = 0.6f))
            .border(if (active) 1.dp else 0.dp, if (active) cs.secondary else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (active) cs.onSecondaryContainer else cs.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        letterSpacing = 1.4.sp,
        modifier = Modifier.padding(top = 10.dp, bottom = 8.dp),
    )
}

@Composable
private fun BigButton(text: String, primary: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.button)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(shape)
            .background(if (primary) cs.primary else cs.secondaryContainer)
            .sharpOutline(shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = if (primary) cs.onPrimary else cs.onSecondaryContainer)
    }
}

@Composable
internal fun SegmentedToggle(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.medium)
    Row(
        modifier = modifier
            .clip(shape)
            .background(cs.surfaceVariant.copy(alpha = 0.65f))
            .sharpOutline(shape)
            .padding(if (compact) 3.dp else 4.dp),
    ) {
        options.forEachIndexed { index, label ->
            val active = index == selected
            val itemShape = RoundedCornerShape(tokens.small)
            val base = Modifier
                .clip(itemShape)
                .background(if (active) cs.surface else Color.Transparent)
                .clickable { onSelect(index) }
            val itemModifier = if (compact) base.padding(horizontal = 14.dp, vertical = 6.dp)
            else base.weight(1f).padding(vertical = 8.dp)
            Box(
                modifier = itemModifier,
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) cs.onSurface else cs.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun KeyButton(
    label: String,
    modifier: Modifier = Modifier,
    background: Color,
    foreground: Color,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.button)
    val outlined = LocalKeyOutlines.current
    Box(
        modifier = modifier
            .height(56.dp)
            .clip(shape)
            .background(background)
            .then(if (outlined) Modifier.border(BorderStroke(1.dp, cs.outlineVariant), shape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.headlineSmall, color = foreground, maxLines = 1)
    }
}

/* ------------------------------------------------------------------ */
/*  Onboarding: language, terms, guide                                 */
/* ------------------------------------------------------------------ */

@Composable
private fun LanguageScreen(initial: Lang, onDone: (Lang) -> Unit) {
    var selected by remember { mutableStateOf(initial) }
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Spacer(Modifier.weight(1f))
        Text("LUMEN CALC", style = MaterialTheme.typography.labelLarge, color = cs.primary, letterSpacing = 3.sp)
        Spacer(Modifier.height(10.dp))
        Text(tr(selected, "Calculate,\nquietly.", "从容计算。"), style = MaterialTheme.typography.displayLarge, color = cs.onBackground)
        Spacer(Modifier.height(14.dp))
        Text(
            tr(selected, "A calm calculator with scientific tools, geometry presets and every typeface in your collection.", "一款安静的计算器：科学运算、几何预设，还有你收集的字体。"),
            style = MaterialTheme.typography.bodyLarge,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        LanguageCard("English", selected == Lang.EN) { selected = Lang.EN }
        Spacer(Modifier.height(10.dp))
        LanguageCard("中文", selected == Lang.ZH) { selected = Lang.ZH }
        Spacer(Modifier.height(16.dp))
        BigButton(tr(selected, "Continue", "继续"), onClick = { onDone(selected) })
        Spacer(Modifier.height(10.dp))
        Text(
            tr(selected, "No account · No ads · Offline", "无需账号 · 无广告 · 离线"),
            style = MaterialTheme.typography.labelMedium,
            color = cs.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

@Composable
private fun LanguageCard(label: String, active: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.card)
    val border = if (LocalUiStyle.current == UiStyle.SHARP) {
        BorderStroke(1.dp, if (active) cs.secondary else cs.outlineVariant)
    } else {
        BorderStroke(if (active) 1.5.dp else 0.dp, if (active) cs.secondary else Color.Transparent)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(shape)
            .background(if (active) cs.secondaryContainer else cs.surfaceVariant.copy(alpha = 0.5f))
            .border(border, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = if (active) cs.onSecondaryContainer else cs.onSurface)
    }
}

@Composable
private fun TermsScreen(lang: Lang, onAgree: () -> Unit, onExit: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Text(tr(lang, "STEP 1 OF 2", "第 1 / 2 步"), style = MaterialTheme.typography.labelLarge, color = cs.primary, letterSpacing = 2.sp)
        Spacer(Modifier.height(8.dp))
        Text(tr(lang, "Terms & privacy", "协议与隐私"), style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(14.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            AgreementItem("01", tr(lang, "On this device only", "仅在本机"), tr(lang, "Runs fully offline. No account, no ads, no network permission.", "完全离线运行，无账号、无广告、无网络权限。"))
            AgreementItem("02", tr(lang, "For reference", "仅供参考"), tr(lang, "Results and formulas are provided as-is. Verify important numbers yourself.", "计算结果与公式仅供参考，重要数据请自行核对。"))
            AgreementItem("03", tr(lang, "Local settings", "本地设置"), tr(lang, "Language, theme and typeface are stored only on this device.", "语言、主题与字体仅保存在本机。"))
            AgreementItem("04", tr(lang, "Open fonts", "开源字体"), tr(lang, "Typefaces follow their original licenses (OFL / CC0 / MIT).", "字体遵循各自开源许可（OFL / CC0 / MIT）。"))
        }
        Spacer(Modifier.height(10.dp))
        BigButton(tr(lang, "Agree & continue", "同意并继续"), onClick = onAgree)
        TextButton(onClick = onExit, modifier = Modifier.fillMaxWidth()) {
            Text(tr(lang, "Decline", "不同意"), color = cs.onSurfaceVariant)
        }
    }
}

@Composable
private fun AgreementItem(index: String, title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(index, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(36.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(3.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun GuideScreen(lang: Lang, onStart: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Text(tr(lang, "STEP 2 OF 2", "第 2 / 2 步"), style = MaterialTheme.typography.labelLarge, color = cs.primary, letterSpacing = 2.sp)
        Spacer(Modifier.height(8.dp))
        Text(tr(lang, "A quick tour", "快速上手"), style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(10.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            listOf(
                Triple("01", tr(lang, "Standard & scientific", "标准与科学"), tr(lang, "Flip the switch above the keypad. In scientific mode swipe the function strip for sin, cos, √, powers and more.", "在键盘上方切换模式；科学模式可左右滑动函数条，使用 sin、cos、√、乘方等。")),
                Triple("02", tr(lang, "Formula presets", "公式预设"), tr(lang, "Choose a shape — circle, cylinder, sphere, cone… — and type radius or height. The result updates as you type.", "选择图形（圆、圆柱体、球体、圆锥等），输入半径或高，结果随输入即时更新。")),
                Triple("03", tr(lang, "Make it yours", "个性化"), tr(lang, "Settings holds language, theme, two UI styles and the full typeface collection. A scratchpad lives in the dock too.", "设置里可以切换语言、主题、两种界面风格与全部字体；底部悬浮栏里还有草稿纸。")),
            ).forEachIndexed { idx, (num, title, desc) ->
                AnimatedVisibility(
                    visible = shown,
                    enter = fadeIn(tween(420, delayMillis = idx * 90)) + slideInVertically(tween(420, delayMillis = idx * 90)) { it / 6 },
                ) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        Text(num, style = MaterialTheme.typography.labelLarge, color = cs.primary, modifier = Modifier.width(36.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(3.dp))
                            Text(desc, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        BigButton(tr(lang, "Start calculating", "开始计算"), onClick = onStart)
    }
}

/* ------------------------------------------------------------------ */
/*  Main shell                                                         */
/* ------------------------------------------------------------------ */

@Composable
private fun MainScreen(
    lang: Lang,
    currentFont: FontChoice,
    fontChoices: List<FontChoice>,
    onFontAdded: (FontChoice) -> Unit,
    onFontRemoved: (FontChoice) -> Unit,
    themeMode: ThemeMode,
    onLangChange: (Lang) -> Unit,
    onFontChange: (String) -> Unit,
    fontWeight: Int,
    onFontWeightChange: (Int) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onStyleChange: (UiStyle) -> Unit,
    keyOutlines: Boolean,
    onKeyOutlinesChange: (Boolean) -> Unit,
    dockTimeoutSec: Int,
    onDockTimeoutChange: (Int) -> Unit,
    palette: AppPalette,
    onPaletteChange: (AppPalette) -> Unit,
    textScale: Float,
    onTextScaleChange: (Float) -> Unit,
    hapticsEnabled: Boolean,
    onHapticsChange: (Boolean) -> Unit,
    reminderEnabled: Boolean,
    onReminderChange: (Boolean) -> Unit,
    piDigits: Int,
    onPiDigitsChange: (Int) -> Unit,
    onOpenGuide: () -> Unit,
    initialTab: String?,
    initialScientific: Boolean,
    initialAutostartPomodoro: Boolean = false,
) {
    val context = LocalContext.current
    val aiEnabled = context.packageName.endsWith(".ai")
    var tab by remember {
        mutableStateOf(
            when (initialTab) {
                "notes" -> MainTab.NOTES
                "words" -> MainTab.WORDS
                "presets" -> MainTab.PRESETS
                "focus", "clock", "time" -> MainTab.FOCUS
                "todos" -> MainTab.TODOS
                "ai" -> if (aiEnabled) MainTab.AI else MainTab.CALC
                "settings" -> MainTab.SETTINGS
                else -> MainTab.CALC
            }
        )
    }
    val cs = MaterialTheme.colorScheme
    val timeHub = remember { TimeHubState(context) }
    LaunchedEffect(Unit) {
        if (initialAutostartPomodoro && !timeHub.pomoRunning) {
            timeHub.selectPomoMode(0)
            timeHub.togglePomodoro(lang)
        }
    }
    var pendingGraphExpr by remember { mutableStateOf<List<String>?>(null) }
    var pendingCalcExpr by remember { mutableStateOf<String?>(null) }
    var pendingAiInput by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(lang) {
        while (true) {
            timeHub.tick(lang)
            delay(16)
        }
    }
    LaunchedEffect(timeHub.beepTick) {
        if (timeHub.beepTick > 0) playBeep()
    }

    var dockVisible by remember { mutableStateOf(true) }
    var activityTick by remember { mutableIntStateOf(0) }
    val lastActivity = remember { mutableLongStateOf(0L) }

    LaunchedEffect(dockVisible, activityTick, dockTimeoutSec) {
        if (dockVisible && dockTimeoutSec > 0) {
            delay(dockTimeoutSec * 1000L)
            dockVisible = false
        }
    }

    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val navBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val dockInset by animateDpAsState(
        targetValue = if (dockVisible && !imeVisible) 86.dp else 0.dp,
        animationSpec = tween(if (imeVisible) 120 else 320),
        label = "dockInset",
    )
    val dockSpace = if (imeVisible) 0.dp else navBottom + 8.dp + dockInset

    val tabContent: @Composable () -> Unit = {
        CompositionLocalProvider(LocalDockSpace provides dockSpace) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 12 }) togetherWith fadeOut(tween(150))
            },
            label = "tab",
        ) { t ->
            when (t) {
                MainTab.CALC -> CalculatorScreen(lang, hapticsEnabled, initialScientific, pendingCalcExpr) { pendingCalcExpr = null }
                MainTab.PRESETS -> PresetsScreen(
                    lang, piDigits, onPiDigitsChange,
                    graphRequest = pendingGraphExpr,
                    onGraphConsumed = { pendingGraphExpr = null },
                )
                MainTab.NOTES -> NotesScreen(
                    lang = lang,
                    onSendToCalculator = { expr ->
                        pendingCalcExpr = expr
                        tab = MainTab.CALC
                        activityTick += 1
                    },
                    onSendToGraph = { expr ->
                        pendingGraphExpr = listOf(expr)
                        tab = MainTab.PRESETS
                        activityTick += 1
                    },
                    onSendToAi = if (aiEnabled) { { expr ->
                        pendingAiInput = expr
                        tab = MainTab.AI
                        activityTick += 1
                    } } else null,
                )
                MainTab.WORDS -> WordsScreen(lang)
                MainTab.FOCUS -> TimeScreen(lang, timeHub)
                MainTab.AI -> if (aiEnabled) AiChatScreen(
                    lang = lang,
                    onOpenGraph = { exprs ->
                        pendingGraphExpr = exprs
                        tab = MainTab.PRESETS
                        activityTick += 1
                    },
                    initialInput = pendingAiInput,
                    onInitialInputConsumed = { pendingAiInput = null },
                ) else CalculatorScreen(lang, hapticsEnabled, initialScientific, pendingCalcExpr) { pendingCalcExpr = null }
                MainTab.TODOS -> TodosScreen(
                    lang = lang,
                    onFocusTask = { title ->
                        timeHub.linkTask(title)
                        tab = MainTab.FOCUS
                        activityTick += 1
                    },
                )
                MainTab.SETTINGS -> SettingsScreen(
                    lang = lang,
                    currentFont = currentFont,
                    fontChoices = fontChoices,
                    onFontAdded = onFontAdded,
                    onFontRemoved = onFontRemoved,
                    themeMode = themeMode,
                    palette = palette,
                    onLangChange = onLangChange,
                    onFontChange = onFontChange,
                    fontWeight = fontWeight,
                    onFontWeightChange = onFontWeightChange,
                    onThemeChange = onThemeChange,
                    onStyleChange = onStyleChange,
                    keyOutlines = keyOutlines,
                    onKeyOutlinesChange = onKeyOutlinesChange,
                    dockTimeoutSec = dockTimeoutSec,
                    onDockTimeoutChange = onDockTimeoutChange,
                    onPaletteChange = onPaletteChange,
                    textScale = textScale,
                    onTextScaleChange = onTextScaleChange,
                    hapticsEnabled = hapticsEnabled,
                    onHapticsChange = onHapticsChange,
                    reminderEnabled = reminderEnabled,
                    onReminderChange = onReminderChange,
                    onOpenGuide = onOpenGuide,
                )
            }
        }
        }
    }

    Box(Modifier.fillMaxSize().background(cs.background)) {
        Box(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                            val now = System.nanoTime()
                            if (now - lastActivity.longValue > 250_000_000L) {
                                lastActivity.longValue = now
                                activityTick += 1
                            }
                        }
                    }
                }
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= 600.dp && tab != MainTab.NOTES
                if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxHeight()) { tabContent() }
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            CompositionLocalProvider(LocalDockSpace provides dockSpace) {
                                NotesScreen(
                                    lang = lang,
                                    onSendToCalculator = { expr ->
                                        pendingCalcExpr = expr
                                        tab = MainTab.CALC
                                        activityTick += 1
                                    },
                                    onSendToGraph = { expr ->
                                        pendingGraphExpr = listOf(expr)
                                        tab = MainTab.PRESETS
                                        activityTick += 1
                                    },
                                    onSendToAi = if (aiEnabled) { { expr ->
                                        pendingAiInput = expr
                                        tab = MainTab.AI
                                        activityTick += 1
                                    } } else null,
                                )
                            }
                        }
                    }
                } else {
                    tabContent()
                }
            }
        }

        if (!dockVisible) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(navBottom + 34.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        dockVisible = true
                        activityTick += 1
                    },
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    Modifier
                        .padding(bottom = navBottom + 10.dp)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(cs.onSurfaceVariant.copy(alpha = 0.5f))
                )
            }
        }

        AnimatedVisibility(
            visible = dockVisible && !imeVisible,
            enter = slideInVertically(animationSpec = tween(300)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(animationSpec = tween(220)) { it } + fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 10.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            FloatingDock(
                tab = tab,
                lang = lang,
                showAi = aiEnabled,
                modifier = Modifier.fillMaxWidth(),
                onSelect = {
                    tab = it
                    activityTick += 1
                },
            )
        }
    }
}

@Composable
private fun FloatingDock(tab: MainTab, lang: Lang, showAi: Boolean, modifier: Modifier = Modifier, onSelect: (MainTab) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val style = LocalUiStyle.current
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.dock)
    Surface(
        modifier = modifier,
        shape = shape,
        color = cs.surface,
        contentColor = cs.onSurface,
        shadowElevation = 10.dp,
        tonalElevation = 0.dp,
        border = if (style == UiStyle.SHARP) BorderStroke(1.dp, cs.outlineVariant) else null,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DockItem(tab == MainTab.CALC, R.drawable.ic_calc, tr(lang, "Calculate", "计算"), style == UiStyle.ROUNDED, Modifier.weight(1f)) { onSelect(MainTab.CALC) }
            DockItem(tab == MainTab.PRESETS, R.drawable.ic_presets, tr(lang, "Presets", "预设"), style == UiStyle.ROUNDED, Modifier.weight(1f)) { onSelect(MainTab.PRESETS) }
            DockItem(tab == MainTab.NOTES, R.drawable.ic_note, tr(lang, "Notes", "笔记"), style == UiStyle.ROUNDED, Modifier.weight(1f)) { onSelect(MainTab.NOTES) }
            DockItem(tab == MainTab.WORDS, R.drawable.ic_word, tr(lang, "Words", "单词"), style == UiStyle.ROUNDED, Modifier.weight(1f)) { onSelect(MainTab.WORDS) }
            DockItem(tab == MainTab.FOCUS, R.drawable.ic_timer, tr(lang, "Clock", "时钟"), style == UiStyle.ROUNDED, Modifier.weight(1f)) { onSelect(MainTab.FOCUS) }
            DockItem(tab == MainTab.TODOS, R.drawable.ic_tasks, tr(lang, "To-do", "待办"), style == UiStyle.ROUNDED, Modifier.weight(1f)) { onSelect(MainTab.TODOS) }
            if (showAi) {
                DockItem(tab == MainTab.AI, R.drawable.ic_ai, tr(lang, "AI", "AI"), style == UiStyle.ROUNDED, Modifier.weight(1f)) { onSelect(MainTab.AI) }
            }
            DockItem(tab == MainTab.SETTINGS, R.drawable.ic_settings, tr(lang, "Settings", "设置"), style == UiStyle.ROUNDED, Modifier.weight(1f)) { onSelect(MainTab.SETTINGS) }
        }
    }
}

@Composable
private fun DockItem(selected: Boolean, icon: Int, label: String, rounded: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val shape = if (rounded) CircleShape else RoundedCornerShape(tokens.dockButton)
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(if (selected) cs.primary else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = label,
            tint = if (selected) cs.onPrimary else cs.onSurfaceVariant,
            modifier = Modifier.size(21.dp),
        )
    }
}

/* ------------------------------------------------------------------ */
/*  Calculator                                                         */
/* ------------------------------------------------------------------ */

private fun keyColors(label: String, cs: ColorScheme): Pair<Color, Color> = when (label) {
    "C" -> cs.errorContainer to cs.onErrorContainer
    "÷", "×", "−", "+" -> cs.secondaryContainer to cs.onSecondaryContainer
    "=" -> cs.primary to cs.onPrimary
    else -> cs.surfaceVariant to cs.onSurface
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalculatorScreen(
    lang: Lang,
    hapticsEnabled: Boolean,
    initialScientific: Boolean = false,
    externalExpression: String? = null,
    onExternalExpressionConsumed: () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val historyStore = remember { HistoryStore(context) }
    var history by remember { mutableStateOf(historyStore.load()) }
    var pendingClearHistory by remember { mutableStateOf(false) }
    var pendingRemoveHistory by remember { mutableStateOf<String?>(null) }
    var undoHistoryList by remember { mutableStateOf<List<String>?>(null) }
    var undoHistoryMsg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(undoHistoryMsg) {
        if (undoHistoryMsg != null) {
            delay(10_000)
            undoHistoryMsg = null
            undoHistoryList = null
        }
    }
    var showHistory by remember { mutableStateOf(false) }
    var expression by rememberSaveable { mutableStateOf("") }
    var degrees by rememberSaveable { mutableStateOf(true) }
    var scientific by rememberSaveable { mutableStateOf(initialScientific) }
    var justEvaluated by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf(false) }
    var memory by rememberSaveable { mutableStateOf("") }
    var scanMessage by remember { mutableStateOf<String?>(null) }
    var captureUri by remember { mutableStateOf<Uri?>(null) }
    LaunchedEffect(externalExpression) {
        if (!externalExpression.isNullOrBlank()) {
            expression = externalExpression
            error = false
            justEvaluated = false
            onExternalExpressionConsumed()
        }
    }

    val preview = remember(expression, degrees) {
        if (expression.isBlank()) "" else runCatching { CalcEngine.evaluate(expression, degrees) }.getOrNull()?.let { CalcEngine.format(it) }.orEmpty()
    }
    val alt = remember(expression, degrees) {
        if (expression.isBlank()) emptyList()
        else runCatching { CalcEngine.evaluate(expression, degrees) }.getOrNull()?.let { altResults(it) } ?: emptyList()
    }
    fun runScan(uri: Uri) {
        scanMessage = tr(lang, "Reading the photo…", "正在识别图片…")
        Ocr.recognizeUri(
            context, uri,
            onText = { text ->
                val expr = Ocr.extractExpression(text)
                if (expr != null) {
                    expression = expr
                    error = false
                    justEvaluated = false
                    scanMessage = tr(lang, "Recognized: $expr", "已识别：$expr")
                } else {
                    scanMessage = tr(lang, "No math expression found. Try a clearer, close-up photo.", "没识别到算式，换一张更清晰、更近的照片试试。")
                }
            },
            onError = { msg ->
                scanMessage = tr(lang, "OCR failed: $msg", "识别失败：$msg")
            },
        )
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runScan(uri)
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = captureUri
        if (ok && uri != null) runScan(uri)
    }

    fun appendToken(token: String) {
        if (justEvaluated) {
            val continues = token in listOf("+", "−", "-", "×", "÷", "*", "/", "^", "^2", "%", "!", ")")
            if (!continues) expression = ""
            justEvaluated = false
        }
        if (error) {
            error = false
            expression = ""
        }
        expression += token
    }

    fun press(token: String) {
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        when (token) {
            "C" -> {
                expression = ""
                error = false
                justEvaluated = false
            }
            "⌫" -> {
                expression = expression.dropLast(1)
                error = false
                justEvaluated = false
            }
            "=" -> {
                if (expression.isBlank()) return
                val v = runCatching { CalcEngine.evaluate(expression, degrees) }.getOrNull()
                if (v != null && !v.isNaN() && !v.isInfinite()) {
                    val f = CalcEngine.format(v)
                    history = historyStore.add("$expression = $f")
                    expression = f
                    error = false
                    justEvaluated = true
                } else {
                    error = true
                }
            }
            else -> appendToken(token)
        }
    }

    fun currentValue(): Double? = runCatching { CalcEngine.evaluate(if (error) "" else expression, degrees) }.getOrNull()
        ?.takeIf { !it.isNaN() && !it.isInfinite() }

    fun memoryAdd(sign: Int) {
        val v = currentValue() ?: return
        val cur = memory.toDoubleOrNull() ?: 0.0
        memory = CalcEngine.format(cur + sign * v)
    }

    val shown = when {
        error -> "Error"
        expression.isBlank() -> "0"
        preview.isNotBlank() -> preview
        else -> " "
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp)
            .padding(bottom = LocalDockSpace.current)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SegmentedToggle(
                options = listOf(tr(lang, "Standard", "标准"), tr(lang, "Scientific", "科学")),
                selected = if (scientific) 1 else 0,
                onSelect = { scientific = it == 1 },
                compact = true,
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showHistory = true }) {
                Text(tr(lang, "History", "历史"))
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.BottomEnd,
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (scientific) {
                        Text(
                            text = if (degrees) "DEG" else "RAD",
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(tokens.small))
                                .clickable { degrees = !degrees }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = expression,
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(6.dp))
                val size = when {
                    shown.length > 14 -> 30.sp
                    shown.length > 9 -> 38.sp
                    else -> 52.sp
                }
                Text(
                    text = shown,
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = size, lineHeight = size),
                    color = if (error) cs.error else cs.onSurface,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (alt.isNotEmpty() && !error) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = alt.joinToString("  ·  "),
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (memory.isNotBlank()) {
                Text("M $memory", style = MaterialTheme.typography.labelSmall, color = cs.primary)
            }
            SmallChip("MC") { memory = "" }
            SmallChip("MR") { if (memory.isNotBlank()) appendToken(memory) }
            SmallChip("M+") { memoryAdd(1) }
            SmallChip("M−") { memoryAdd(-1) }
            SmallChip(tr(lang, "Copy", "复制")) {
                clipboard.setText(AnnotatedString(shown.trim().ifBlank { "0" }))
            }
            SmallChip(tr(lang, "Paste", "粘贴")) {
                val text = clipboard.getText()?.text?.trim().orEmpty()
                if (text.isNotBlank()) {
                    expression = text.take(200)
                    error = false
                    justEvaluated = false
                }
            }
            SmallChip(tr(lang, "Camera", "拍照")) {
                runCatching {
                    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
                    val file = File(dir, "scan_capture.jpg").apply { createNewFile() }
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    captureUri = uri
                    cameraLauncher.launch(uri)
                }.onFailure {
                    scanMessage = tr(lang, "Camera is not available", "无法打开相机")
                }
            }
            SmallChip(tr(lang, "Gallery", "相册")) {
                runCatching { galleryLauncher.launch("image/*") }.onFailure {
                    scanMessage = tr(lang, "Cannot open the gallery", "无法打开相册")
                }
            }
        }
        scanMessage?.let { msg ->
            Text(
                msg,
                style = MaterialTheme.typography.bodySmall,
                color = cs.primary,
                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
            )
        }

        if (scientific) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "sin(" to "sin", "cos(" to "cos", "tan(" to "tan",
                    "ln(" to "ln", "log(" to "log", "sqrt(" to "√",
                    "^2" to "x²", "!" to "x!", "π" to "π", "e" to "e",
                ).forEach { (token, label) ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(tokens.small))
                            .background(cs.surfaceVariant.copy(alpha = 0.65f))
                            .then(if (LocalKeyOutlines.current) Modifier.border(BorderStroke(1.dp, cs.outlineVariant), RoundedCornerShape(tokens.small)) else Modifier)
                            .clickable { press(token) }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(label, style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                listOf("C", "%", "(", ")"),
                listOf("7", "8", "9", "÷"),
                listOf("4", "5", "6", "×"),
                listOf("1", "2", "3", "−"),
                listOf("0", ".", "⌫", "+"),
            ).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { label ->
                        val (bg, fg) = keyColors(label, cs)
                        KeyButton(label, Modifier.weight(1f), bg, fg) { press(label) }
                    }
                }
            }
            KeyButton("=", Modifier.fillMaxWidth(), cs.primary, cs.onPrimary) { press("=") }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (showHistory) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHistory = false },
            sheetState = sheetState,
            containerColor = cs.surface,
            shape = RoundedCornerShape(topStart = tokens.sheet, topEnd = tokens.sheet, bottomStart = 0.dp, bottomEnd = 0.dp),
            dragHandle = { BottomSheetDefaults.DragHandle() },
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(lang, "History", "历史记录"), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { if (history.isNotEmpty()) pendingClearHistory = true }) {
                        Text(tr(lang, "Clear", "清空"))
                    }
                }
                if (undoHistoryList != null && undoHistoryMsg != null) {
                    UndoToast(
                        message = undoHistoryMsg!!,
                        lang = lang,
                        onUndo = {
                            undoHistoryList?.let { historyStore.saveAll(it); history = it }
                            undoHistoryList = null
                            undoHistoryMsg = null
                        },
                        onDismiss = { undoHistoryList = null; undoHistoryMsg = null },
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                if (history.isEmpty()) {
                    Text(
                        tr(lang, "No calculations yet.", "还没有计算记录。"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 460.dp).navigationBarsPadding(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        items(history) { item ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    item,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            expression = item.substringBefore(" = ")
                                            error = false
                                            justEvaluated = false
                                            showHistory = false
                                        }
                                        .padding(vertical = 6.dp),
                                )
                                TextButton(onClick = { pendingRemoveHistory = item }) {
                                    Text("×", color = cs.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingClearHistory) {
        DeleteConfirmDialog(
            lang = lang,
            title = tr(lang, "Clear calculation history?", "清空计算历史？"),
            message = tr(lang, "All saved calculations will be removed. You can undo within 10 seconds.", "将删除所有已保存的计算记录，10 秒内可撤回。"),
            onConfirm = {
                undoHistoryList = history
                historyStore.clear()
                history = emptyList()
                undoHistoryMsg = tr(lang, "History cleared", "已清空历史记录")
                pendingClearHistory = false
            },
            onDismiss = { pendingClearHistory = false },
        )
    }
    pendingRemoveHistory?.let { item ->
        DeleteConfirmDialog(
            lang = lang,
            title = tr(lang, "Delete this record?", "删除这条记录？"),
            message = tr(lang, "“$item” will be removed. You can undo within 10 seconds.", "“$item” 将被删除，10 秒内可撤回。"),
            onConfirm = {
                undoHistoryList = history
                history = historyStore.remove(item)
                undoHistoryMsg = tr(lang, "Record deleted", "已删除记录")
                pendingRemoveHistory = null
            },
            onDismiss = { pendingRemoveHistory = null },
        )
    }
}

/* ------------------------------------------------------------------ */
/*  Presets                                                            */
/* ------------------------------------------------------------------ */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PresetsScreen(
    lang: Lang,
    piDigits: Int,
    onPiDigitsChange: (Int) -> Unit,
    graphRequest: List<String>? = null,
    onGraphConsumed: () -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    var mode by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<Preset?>(null) }
    var graphExpr by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(graphRequest) {
        if (!graphRequest.isNullOrEmpty()) {
            graphExpr = graphRequest
            mode = 3
            onGraphConsumed()
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(bottom = if (mode == 0) 0.dp else LocalDockSpace.current)
    ) {
        Spacer(Modifier.height(16.dp))
        Text(tr(lang, "Presets", "公式预设"), style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            tr(lang, "Pick a shape, enter the numbers, get the result.", "选择图形，输入数值，直接得出结果。"),
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                tr(lang, "Formulas", "公式"),
                tr(lang, "Units", "单位"),
                tr(lang, "Text", "文本"),
                tr(lang, "Graph", "图像"),
                tr(lang, "Dev", "程序"),
            ).forEachIndexed { index, label ->
                SmallChip(label, active = mode == index) { mode = index }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (mode == 0) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = LocalDockSpace.current + 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    PresetCategory.PLANE to tr(lang, "2D shapes", "平面图形"),
                    PresetCategory.SOLID to tr(lang, "3D solids", "立体图形"),
                    PresetCategory.MORE to tr(lang, "Tools", "实用计算"),
                ).forEach { (cat, title) ->
                    item(key = "head_${cat.name}") { SectionLabel(title) }
                    items(PRESETS.filter { it.category == cat }, key = { it.id }) { p ->
                        PresetRow(p, lang) { selected = p }
                    }
                }
            }
        } else {
            when (mode) {
                1 -> UnitsPane(lang, Modifier.weight(1f))
                2 -> TextCalcPane(lang, Modifier.weight(1f))
                3 -> GraphPane(lang, Modifier.weight(1f), graphExpr)
                else -> DevPane(lang, Modifier.weight(1f))
            }
        }
    }
    selected?.let { preset ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { selected = null },
            sheetState = sheetState,
            containerColor = cs.surface,
            shape = RoundedCornerShape(topStart = tokens.sheet, topEnd = tokens.sheet, bottomStart = 0.dp, bottomEnd = 0.dp),
            dragHandle = { BottomSheetDefaults.DragHandle() },
        ) {
            PresetSheet(preset, lang, piDigits, onPiDigitsChange)
        }
    }
}

@Composable
private fun UnitsPane(lang: Lang, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    var catIndex by remember { mutableIntStateOf(0) }
    val cat = UNIT_CATEGORIES[catIndex]
    var fromIndex by remember { mutableIntStateOf(0) }
    var toIndex by remember { mutableIntStateOf(1) }
    var input by remember { mutableStateOf("1") }
    LaunchedEffect(catIndex) {
        fromIndex = 0
        toIndex = if (cat.units.size > 1) 1 else 0
    }
    val value = input.toDoubleOrNull()
    val result = if (value != null) runCatching { convertUnit(cat, fromIndex, toIndex, value) }.getOrNull() else null
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            UNIT_CATEGORIES.forEachIndexed { i, c ->
                SmallChip(tr(lang, c.en, c.zh), active = i == catIndex) { catIndex = i }
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = input,
            onValueChange = { v -> input = v.filter { it.isDigit() || it == '.' || it == '-' } },
            label = { Text(tr(lang, "Value", "数值")) },
            singleLine = true,
            shape = RoundedCornerShape(tokens.field),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Text(tr(lang, "From", "从"), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            cat.units.forEachIndexed { i, u ->
                SmallChip(tr(lang, u.en, u.zh), active = i == fromIndex) { fromIndex = i }
            }
        }
        Text(tr(lang, "To", "到"), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            cat.units.forEachIndexed { i, u ->
                SmallChip(tr(lang, u.en, u.zh), active = i == toIndex) { toIndex = i }
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(tokens.large))
                .background(cs.primaryContainer)
                .padding(20.dp),
        ) {
            Text(tr(lang, "Result", "结果"), style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer.copy(alpha = 0.75f))
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (result != null) "${CalcEngine.format(result)} ${cat.units[toIndex].en}" else "—",
                style = MaterialTheme.typography.displaySmall,
                color = cs.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${if (value != null) CalcEngine.format(value) else "—"} ${cat.units[fromIndex].en} → ${cat.units[toIndex].en}",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onPrimaryContainer.copy(alpha = 0.75f),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            tr(lang, "Offline unit conversion: length, area, volume, mass, temperature.", "离线单位换算：长度、面积、体积、质量、温度。"),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
    }
}

@Composable
private fun TextCalcPane(lang: Lang, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    var text by remember { mutableStateOf("a = 5\n20% off 80\ntoday + 30 days") }
    val lines = text.lines()
    val results = remember(text) { TextCalc.evaluateLines(text) }
    Column(modifier.fillMaxSize()) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(tr(lang, "Notepad calc", "记事本计算")) },
            minLines = 4,
            shape = RoundedCornerShape(tokens.field),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
            lines.forEachIndexed { i, line ->
                val r = results.getOrNull(i).orEmpty()
                if (line.isNotBlank() || r.isNotBlank()) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(line, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Text(
                            if (r.isNotBlank()) "= $r" else "",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (r == "?") cs.error else cs.primary,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            tr(lang, "Examples: a = 5 · 20% off 80 · 15% of 60 · today + 30 days · days until 2026-12-31", "示例：a = 5 · 20% off 80 · 15% of 60 · today + 30 days · days until 2026-12-31"),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
    }
}

private data class GraphSeries(val expr: String, val colorIndex: Int)

@Composable
private fun GraphPane(lang: Lang, modifier: Modifier = Modifier, request: List<String>? = null) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val series = remember { mutableStateListOf(GraphSeries("x^2", 0)) }
    LaunchedEffect(request) {
        if (!request.isNullOrEmpty()) {
            series.clear()
            request.forEachIndexed { i, e -> series.add(GraphSeries(e.trim(), i)) }
        }
    }
    var scale by remember { mutableFloatStateOf(44f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var readout by remember { mutableStateOf("") }
    var paletteForIndex by remember { mutableStateOf<Int?>(null) }
    var pendingDeleteIndex by remember { mutableStateOf<Int?>(null) }
    var undoSeries by remember { mutableStateOf<Pair<Int, GraphSeries>?>(null) }
    var undoSeriesMsg by remember { mutableStateOf<String?>(null) }
    var paramA by remember { mutableFloatStateOf(1f) }
    var paramB by remember { mutableFloatStateOf(1f) }
    var analysisText by remember { mutableStateOf("") }
    var analysisPoints by remember { mutableStateOf<List<Pair<Double, Double>>>(emptyList()) }
    LaunchedEffect(undoSeriesMsg) {
        if (undoSeriesMsg != null) {
            delay(10_000)
            undoSeriesMsg = null
            undoSeries = null
        }
    }
    val colors = listOf(
        cs.primary, cs.secondary, cs.tertiary, cs.error,
        Color(0xFF6A1B9A), Color(0xFF00838F), Color(0xFF8D6E63), Color(0xFF2E7D32),
    )
    Box(modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        series.forEachIndexed { index, item ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    Box(
                        Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(colors[item.colorIndex % colors.size])
                            .clickable { paletteForIndex = index }
                    )
                    DropdownMenu(
                        expanded = paletteForIndex == index,
                        onDismissRequest = { paletteForIndex = null },
                        shape = RoundedCornerShape(tokens.large),
                        containerColor = cs.surface,
                        tonalElevation = 0.dp,
                        shadowElevation = 6.dp,
                    ) {
                        Text(
                            tr(lang, "Choose curve color", "选择曲线颜色"),
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                        colors.chunked(4).forEachIndexed { r, rowColors ->
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowColors.forEachIndexed { c, color ->
                                    val colorIdx = r * 4 + c
                                    val selected = colorIdx == item.colorIndex % colors.size
                                    Box(
                                        Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) cs.onSurface else cs.outlineVariant,
                                                shape = CircleShape,
                                            )
                                            .clickable {
                                                series[index] = item.copy(colorIndex = colorIdx)
                                                paletteForIndex = null
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = item.expr,
                    onValueChange = { series[index] = item.copy(expr = it) },
                    label = { Text(tr(lang, "y = f(x)", "y = f(x)")) },
                    singleLine = true,
                    shape = RoundedCornerShape(tokens.field),
                    modifier = Modifier.weight(1f),
                )
                if (series.size > 1) {
                    TextButton(onClick = { pendingDeleteIndex = index }) {
                        Text("×", style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        val usesParams = remember(series.toList()) {
            series.any { Regex("(?<![A-Za-z0-9_])[ab](?![A-Za-z0-9_])").containsMatchIn(it.expr) }
        }
        if (usesParams) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("a = %.2f".format(paramA), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.width(64.dp))
                Slider(value = paramA, onValueChange = { paramA = it }, valueRange = -5f..5f, modifier = Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("b = %.2f".format(paramB), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.width(64.dp))
                Slider(value = paramB, onValueChange = { paramB = it }, valueRange = -5f..5f, modifier = Modifier.weight(1f))
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmallChip(tr(lang, "＋ Function", "＋ 加函数")) {
                if (series.size < 6) series.add(GraphSeries("sin(x)", series.size))
            }
            SmallChip(tr(lang, "Reset", "复位")) { scale = 44f; offset = Offset.Zero; readout = ""; analysisText = ""; analysisPoints = emptyList() }
            SmallChip(tr(lang, "Zoom +", "放大")) { scale = (scale * 1.25f).coerceAtMost(400f) }
            SmallChip(tr(lang, "Zoom −", "缩小")) { scale = (scale / 1.25f).coerceAtLeast(4f) }
            SmallChip(tr(lang, "Analyze", "分析")) {
                val lines = mutableListOf<String>()
                val points = mutableListOf<Pair<Double, Double>>()
                val a = paramA.toDouble()
                val b = paramB.toDouble()
                series.forEachIndexed { i, item ->
                    val ex = findExtrema(item.expr, a, b, -8.0, 8.0)
                    if (ex.isNotEmpty()) {
                        lines.add((if (i == 0) tr(lang, "Extrema: ", "极值：") else "") + ex.take(3).joinToString(" ") { "(%.2f, %.2f)".format(it.first, it.second) })
                        points.addAll(ex.take(6))
                    }
                }
                if (series.size >= 2) {
                    val xs = findIntersections(series[0].expr, series[1].expr, a, b, -8.0, 8.0)
                    if (xs.isNotEmpty()) {
                        lines.add(tr(lang, "Intersections: ", "交点：") + xs.take(5).joinToString(" ") { "%.2f".format(it) })
                        xs.take(5).forEach { x -> evalFunctionParams(series[0].expr, x, a, b)?.let { y -> points.add(x to y) } }
                    }
                }
                numericIntegral(series[0].expr, -2.0, 2.0, a, b)?.let { lines.add("∫ y1 dx [-2,2] = ${CalcEngine.format(it)}") }
                numericDerivative(series[0].expr, 0.0, a, b)?.let { lines.add("y1'(0) = ${CalcEngine.format(it)}") }
                analysisText = lines.joinToString(" · ")
                analysisPoints = points.distinctBy { "%.3f,%.3f".format(it.first, it.second) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(tokens.large))
                .background(cs.surface)
                .border(1.dp, cs.outlineVariant, RoundedCornerShape(tokens.large))
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(series.size, paramA, paramB) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            val old = scale
                            val new = (old * zoom).coerceIn(4f, 400f)
                            offset = centroid - (centroid - offset) * (new / old) + pan
                            scale = new
                        }
                    }
                    .pointerInput(series.toList(), paramA, paramB) {
                        detectTapGestures { pos ->
                            val originX = size.width / 2f + offset.x
                            val originY = size.height / 2f + offset.y
                            val wx = (pos.x - originX) / scale
                            val ys = series.mapIndexedNotNull { i, item ->
                                val sub = substituteParams(item.expr, paramA.toDouble(), paramB.toDouble())
                                evalFunction(sub, wx.toDouble())?.let { y ->
                                    val d = numericDerivative(item.expr, wx.toDouble(), paramA.toDouble(), paramB.toDouble())
                                    "y${i + 1} = ${CalcEngine.format(y)}" + (d?.let { " (y' = ${CalcEngine.format(it)})" } ?: "")
                                }
                            }
                            readout = "x = ${CalcEngine.format(wx.toDouble())}" + if (ys.isEmpty()) "" else " · " + ys.joinToString(" · ")
                        }
                    }
            ) {
                val originX = size.width / 2f + offset.x
                val originY = size.height / 2f + offset.y
                val gridColor = cs.outlineVariant.copy(alpha = 0.5f)
                val axisColor = cs.onSurfaceVariant.copy(alpha = 0.7f)
                var gx = ((originX % scale) + scale) % scale
                while (gx < size.width) {
                    drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), 1f)
                    gx += scale
                }
                var gy = ((originY % scale) + scale) % scale
                while (gy < size.height) {
                    drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), 1f)
                    gy += scale
                }
                drawLine(axisColor, Offset(0f, originY), Offset(size.width, originY), 2f)
                drawLine(axisColor, Offset(originX, 0f), Offset(originX, size.height), 2f)
                series.forEach { item ->
                    val color = colors[item.colorIndex % colors.size]
                    val segments = curveSegments(
                        substituteParams(item.expr, paramA.toDouble(), paramB.toDouble()),
                        ((0f - originX) / scale).toDouble(),
                        ((size.width - originX) / scale).toDouble(),
                        (1f / scale).toDouble(),
                    )
                    segments.forEach { seg ->
                        if (seg.size == 1) {
                            drawCircle(
                                color = color,
                                radius = 1.5.dp.toPx(),
                                center = Offset((originX + seg[0].first * scale).toFloat(), (originY - seg[0].second * scale).toFloat()),
                            )
                        } else if (seg.size > 1) {
                            val path = Path()
                            seg.forEachIndexed { i, p ->
                                val px = (originX + p.first * scale).toFloat()
                                val py = (originY - p.second * scale).toFloat()
                                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(
                                path,
                                color = color,
                                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                    }
                }
                analysisPoints.forEach { (x, y) ->
                    val px = (originX + x * scale).toFloat()
                    val py = (originY - y * scale).toFloat()
                    if (px > -40f && px < size.width + 40f && py > -40f && py < size.height + 40f) {
                        drawCircle(cs.error, 4.dp.toPx(), Offset(px, py), style = Stroke(width = 1.6.dp.toPx()))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (readout.isNotBlank()) readout else tr(lang, "Pinch to zoom, drag to pan, tap to read values. Tap a color dot to choose a curve color.", "双指缩放、拖动平移、点图读数；点颜色圆点可选择曲线颜色。"),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            maxLines = 2,
        )
        if (analysisText.isNotBlank()) {
            Text(
                analysisText,
                style = MaterialTheme.typography.bodySmall,
                color = cs.primary,
                maxLines = 3,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
        if (undoSeries != null && undoSeriesMsg != null) {
            UndoToast(
                message = undoSeriesMsg!!,
                lang = lang,
                onUndo = {
                    undoSeries?.let { (idx, item) -> series.add(idx.coerceIn(0, series.size), item) }
                    undoSeries = null
                    undoSeriesMsg = null
                },
                onDismiss = { undoSeries = null; undoSeriesMsg = null },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            )
        }
    }

    pendingDeleteIndex?.let { idx ->
        val item = series.getOrNull(idx)
        if (item != null) {
            DeleteConfirmDialog(
                lang = lang,
                title = tr(lang, "Delete this function?", "删除这个函数？"),
                message = tr(lang, "“y = ${item.expr}” will be removed from the graph. You can undo within 10 seconds.", "“y = ${item.expr}” 将从函数图像中删除，10 秒内可撤回。"),
                onConfirm = {
                    if (idx in series.indices) {
                        val removed = series[idx]
                        undoSeries = idx to removed
                        series.removeAt(idx)
                        undoSeriesMsg = tr(lang, "Function removed", "已删除函数")
                    }
                    pendingDeleteIndex = null
                },
                onDismiss = { pendingDeleteIndex = null },
            )
        } else {
            pendingDeleteIndex = null
        }
    }
}

@Composable
private fun DevPane(lang: Lang, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    var dec by remember { mutableStateOf("255") }
    val v = parseNumberAuto(dec)
    var a by remember { mutableStateOf("12") }
    var b by remember { mutableStateOf("10") }
    var op by remember { mutableIntStateOf(0) }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        OutlinedTextField(
            value = dec,
            onValueChange = { dec = it },
            label = { Text(tr(lang, "Number (dec / 0xFF / 0b1010 / 0o17)", "数值（十进制 / 0xFF / 0b1010 / 0o17）")) },
            singleLine = true,
            shape = RoundedCornerShape(tokens.field),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        if (v != null) {
            listOf(
                "DEC" to formatBase(v, 10),
                "HEX" to "0x" + formatBase(v, 16),
                "OCT" to "0o" + formatBase(v, 8),
                "BIN" to "0b" + formatBase(v, 2),
            ).forEach { (label, valueText) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.width(48.dp))
                    Text(valueText, style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                }
            }
        } else {
            Text(tr(lang, "Invalid number", "无效数值"), style = MaterialTheme.typography.bodyMedium, color = cs.error)
        }
        Spacer(Modifier.height(14.dp))
        Text(tr(lang, "Bitwise", "位运算"), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("AND", "OR", "XOR", "SHL", "SHR").forEachIndexed { i, label ->
                SmallChip(label, active = op == i) { op = i }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(a, { a = it }, label = { Text("A") }, singleLine = true, shape = RoundedCornerShape(tokens.field), modifier = Modifier.weight(1f))
            OutlinedTextField(b, { b = it }, label = { Text("B") }, singleLine = true, shape = RoundedCornerShape(tokens.field), modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        val av = parseNumberAuto(a)
        val bv = parseNumberAuto(b)
        val result = if (av != null && bv != null) {
            when (op) {
                0 -> av and bv
                1 -> av or bv
                2 -> av xor bv
                3 -> if (bv in 0..63) av shl bv.toInt() else null
                else -> if (bv in 0..63) av shr bv.toInt() else null
            }
        } else null
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(tokens.large))
                .background(cs.primaryContainer)
                .padding(16.dp),
        ) {
            Text(tr(lang, "Result", "结果"), style = MaterialTheme.typography.labelMedium, color = cs.onPrimaryContainer.copy(alpha = 0.75f))
            Spacer(Modifier.height(4.dp))
            Text(
                if (result != null) "${formatBase(result, 10)}  ·  0x${formatBase(result, 16)}  ·  ${formatBase(result, 2)}" else "—",
                style = MaterialTheme.typography.titleLarge,
                color = cs.onPrimaryContainer,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(tr(lang, "Data size conversion lives in the Units tab.", "数据大小换算在「单位」里。"), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun PresetRow(preset: Preset, lang: Lang, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.card)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cs.surfaceVariant.copy(alpha = 0.55f))
            .sharpOutline(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(tr(lang, preset.titleEn, preset.titleZh), style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(preset.formula, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Text("›", style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun PresetSheet(preset: Preset, lang: Lang, piDigits: Int, onPiDigitsChange: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    var values by remember(preset.id) { mutableStateOf(mapOf<String, String>()) }
    val numbers = preset.fields.map { values[it.key]?.toDoubleOrNull() }
    val allFilled = numbers.all { it != null }
    val piNum = piValue(piDigits)
    val usesPi = preset.formula.contains('π')
    val result = if (allFilled) runCatching { preset.compute(numbers.map { it!! }, piNum) }.getOrNull() else null

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Text(tr(lang, preset.titleEn, preset.titleZh), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text(preset.formula, style = MaterialTheme.typography.titleLarge, color = cs.primary)
        if (usesPi) {
            Spacer(Modifier.height(10.dp))
            Text(tr(lang, "π precision", "π 精度"), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PI_PRECISION_OPTIONS.forEach { digits ->
                    val active = digits == piDigits
                    val chipShape = RoundedCornerShape(tokens.small)
                    Box(
                        modifier = Modifier
                            .clip(chipShape)
                            .background(if (active) cs.secondaryContainer else cs.surfaceVariant.copy(alpha = 0.6f))
                            .border(if (active) 1.dp else 0.dp, if (active) cs.secondary else Color.Transparent, chipShape)
                            .clickable { onPiDigitsChange(digits) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            piChipLabel(digits, tr(lang, "π full", "π 全精度")),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) cs.onSecondaryContainer else cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        preset.fields.forEach { field ->
            OutlinedTextField(
                value = values[field.key].orEmpty(),
                onValueChange = { input ->
                    values = values + (field.key to input.filter { it.isDigit() || it == '.' || it == '-' })
                },
                label = { Text(tr(lang, field.en, field.zh)) },
                singleLine = true,
                shape = RoundedCornerShape(tokens.field),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(tokens.large))
                .background(cs.primaryContainer)
                .padding(20.dp),
        ) {
            Text(tr(lang, "Result", "结果"), style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer.copy(alpha = 0.75f))
            Spacer(Modifier.height(4.dp))
            Text(
                text = result?.let { CalcEngine.format(it) + " " + preset.unit } ?: "—",
                style = MaterialTheme.typography.displaySmall,
                color = cs.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (usesPi) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "π = $piNum",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onPrimaryContainer.copy(alpha = 0.75f),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = { values = emptyMap() }, modifier = Modifier.align(Alignment.Start)) {
            Text(tr(lang, "Clear inputs", "清空输入"), color = cs.onSurfaceVariant)
        }
    }
}

/* ------------------------------------------------------------------ */
/*  Scratchpad / handwriting notes                                     */
/* ------------------------------------------------------------------ */

private fun bboxOf(strokes: List<InkStroke>, selection: Set<Int>): Rect? {
    val pts = strokes.filterIndexed { index, _ -> index in selection }.flatMap { it.points }
    if (pts.isEmpty()) return null
    return Rect(pts.minOf { it.x }, pts.minOf { it.y }, pts.maxOf { it.x }, pts.maxOf { it.y })
}

private fun neatenStroke(stroke: InkStroke): InkStroke {
    val pts = stroke.points
    if (pts.size < 4) return stroke
    val start = pts.first()
    val end = pts.last()
    val direct = (end - start).getDistance()
    var pathLen = 0f
    for (i in 1 until pts.size) pathLen += (pts[i] - pts[i - 1]).getDistance()
    if (pathLen <= 0f) return stroke
    if (direct > 40f && direct / pathLen > 0.93f) return stroke.copy(points = listOf(start, end))
    if (direct < pathLen * 0.25f) {
        val cx = (pts.sumOf { it.x.toDouble() } / pts.size).toFloat()
        val cy = (pts.sumOf { it.y.toDouble() } / pts.size).toFloat()
        val radii = pts.map { (it - Offset(cx, cy)).getDistance() }
        val avg = radii.average().toFloat()
        val maxDev = radii.maxOf { kotlin.math.abs(it - avg) }
        if (avg > 20f && maxDev / avg < 0.22f) {
            val circle = (0 until 48).map { i ->
                val a = Math.PI * 2 * i / 48
                Offset(cx + avg * kotlin.math.cos(a).toFloat(), cy + avg * kotlin.math.sin(a).toFloat())
            }
            return stroke.copy(points = circle + circle.first())
        }
    }
    return stroke
}

private data class ScratchSnap(val pages: List<List<InkStroke>>, val pageIndex: Int, val notes: List<StickyNote>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotesScreen(
    lang: Lang,
    onSendToCalculator: (String) -> Unit = {},
    onSendToGraph: (String) -> Unit = {},
    onSendToAi: ((String) -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val style = LocalUiStyle.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val store = remember { ScratchStore(context) }
    val loaded = remember { store.load() }
    val pages = remember {
        mutableStateListOf<List<InkStroke>>().apply { addAll(loaded.first.ifEmpty { listOf(emptyList()) }) }
    }
    val notes = remember { mutableStateListOf<StickyNote>().apply { addAll(store.loadNotes()) } }
    var pageIndex by remember { mutableIntStateOf(loaded.second.coerceIn(0, pages.lastIndex)) }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var colorIndex by remember { mutableIntStateOf(0) }
    var tool by remember { mutableIntStateOf(0) }
    var neaten by remember { mutableStateOf(false) }
    var infinite by remember { mutableStateOf(false) }
    var penWidthDp by remember { mutableFloatStateOf(5f) }
    var paperStyle by remember { mutableIntStateOf(0) }
    var paperTone by remember { mutableIntStateOf(0) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var selection by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selDrag by remember { mutableStateOf<Rect?>(null) }
    val scenes = remember { mutableStateListOf<Pair<Float, Offset>>() }
    var showSticky by remember { mutableStateOf(false) }
    var stickyText by remember { mutableStateOf("") }
    var ocrText by remember { mutableStateOf<String?>(null) }
    val palette = listOf(cs.onSurface, cs.primary, cs.secondary, cs.error, cs.tertiary)
    val undoStack = remember { mutableStateListOf<ScratchSnap>() }
    val redoStack = remember { mutableStateListOf<ScratchSnap>() }
    var pendingAction by remember { mutableStateOf<String?>(null) }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var toastAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            delay(10_000)
            toastMsg = null
            toastAction = null
        }
    }

    fun save() {
        store.save(pages, pageIndex)
    }

    fun snap(): ScratchSnap = ScratchSnap(pages.map { it.toList() }, pageIndex, notes.toList())

    fun applySnap(snap: ScratchSnap) {
        pages.clear()
        pages.addAll(snap.pages.ifEmpty { listOf(emptyList()) })
        pageIndex = snap.pageIndex.coerceIn(0, pages.lastIndex)
        notes.clear()
        notes.addAll(snap.notes)
        selection = emptySet()
        current = emptyList()
        selDrag = null
        scale = 1f
        offset = Offset.Zero
        store.save(pages, pageIndex)
        store.saveNotes(notes)
    }

    fun pushUndo(before: ScratchSnap) {
        undoStack.add(before)
        if (undoStack.size > 60) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun undoStep() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.add(snap())
        applySnap(prev)
    }

    fun redoStep() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.add(snap())
        applySnap(next)
    }

    fun switchPage(index: Int) {
        pageIndex = index.coerceIn(0, pages.lastIndex)
        scale = 1f
        offset = Offset.Zero
        current = emptyList()
        selection = emptySet()
        store.save(pages, pageIndex)
    }

    fun renderBitmap(): Bitmap? {
        val w = canvasSize.width
        val h = canvasSize.height
        if (w <= 0 || h <= 0) return null
        return runCatching {
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = AndroidCanvas(bitmap)
            canvas.drawColor((if (paperTone == 0) cs.surface else cs.surfaceVariant).toArgb())
            val paint = Paint().apply {
                isAntiAlias = true
                this.style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            pages[pageIndex].forEach { s ->
                paint.color = s.color.toArgb()
                paint.strokeWidth = s.width
                if (s.points.size == 1) {
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(s.points[0].x, s.points[0].y, s.width / 2f, paint)
                    paint.style = Paint.Style.STROKE
                } else {
                    val path = AndroidPath()
                    path.moveTo(s.points[0].x, s.points[0].y)
                    for (i in 1 until s.points.size) {
                        path.lineTo(s.points[i].x, s.points[i].y)
                    }
                    canvas.drawPath(path, paint)
                }
            }
            bitmap
        }.getOrNull()
    }

    fun shareFile(file: File, mime: String, title: String) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, title))
        }
    }

    fun exportPage() {
        val bitmap = renderBitmap() ?: return
        runCatching {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(dir, "scratchpad.png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            shareFile(file, "image/png", tr(lang, "Export scratchpad", "导出草稿纸"))
        }
    }

    fun exportPdf() {
        val bitmap = renderBitmap() ?: return
        runCatching {
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, 1).create()
            val page = doc.startPage(pageInfo)
            page.canvas.drawBitmap(bitmap, 0f, 0f, null)
            doc.finishPage(page)
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(dir, "scratchpad.pdf")
            file.outputStream().use { doc.writeTo(it) }
            doc.close()
            shareFile(file, "application/pdf", tr(lang, "Export PDF", "导出 PDF"))
        }
    }

    fun deleteSelection() {
        if (selection.isEmpty()) return
        val before = snap()
        pages[pageIndex] = pages[pageIndex].filterIndexed { index, _ -> index !in selection }
        selection = emptySet()
        pushUndo(before)
        save()
        toastMsg = tr(lang, "Selection deleted", "已删除所选笔画")
        toastAction = { undoStep() }
    }

    fun copySelection() {
        if (selection.isEmpty()) return
        val before = snap()
        val delta = Offset(24.dp.value / scale, 24.dp.value / scale)
        val copies = pages[pageIndex].filterIndexed { index, _ -> index in selection }
            .map { it.copy(points = it.points.map { p -> p + delta }) }
        pages[pageIndex] = pages[pageIndex] + copies
        selection = emptySet()
        pushUndo(before)
        save()
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .padding(bottom = LocalDockSpace.current)
    ) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr(lang, "Scratchpad", "草稿纸"), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            HistoryIconButton(
                enabled = undoStack.isNotEmpty(),
                icon = R.drawable.ic_undo,
                contentDescription = tr(lang, "Undo", "撤销"),
            ) { undoStep() }
            Spacer(Modifier.width(4.dp))
            HistoryIconButton(
                enabled = redoStack.isNotEmpty(),
                icon = R.drawable.ic_redo,
                contentDescription = tr(lang, "Redo", "重做"),
            ) { redoStep() }
            Spacer(Modifier.width(4.dp))
            TextButton(onClick = {
                if (pages[pageIndex].isNotEmpty()) pendingAction = "clear"
            }) {
                Text(tr(lang, "Clear", "清空"))
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            palette.forEachIndexed { index, color ->
                val swatchShape = if (style == UiStyle.ROUNDED) CircleShape else RoundedCornerShape(tokens.small)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(swatchShape)
                        .background(color)
                        .border(
                            width = if (index == colorIndex && tool == 0) 2.dp else 1.dp,
                            color = if (index == colorIndex && tool == 0) cs.onSurface else cs.outlineVariant,
                            shape = swatchShape,
                        )
                        .clickable {
                            colorIndex = index
                            tool = 0
                        }
                )
            }
            SmallChip(tr(lang, "Eraser", "橡皮"), active = tool == 1) { tool = if (tool == 1) 0 else 1 }
            SmallChip(tr(lang, "Select", "框选"), active = tool == 2) { tool = if (tool == 2) 0 else 2 }
            SmallChip(tr(lang, "Size ${penWidthDp.toInt()}", "笔粗 ${penWidthDp.toInt()}")) {
                penWidthDp = when (penWidthDp.toInt()) { 3 -> 5f; 5 -> 8f; else -> 3f }
            }
            SmallChip(tr(lang, "Neat", "图形自动摆正"), active = neaten) { neaten = !neaten }
            SmallChip(tr(lang, "Sticky", "便利贴")) { showSticky = true }
        }
        if (selection.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SmallChip(tr(lang, "Move by drag", "拖动移动"), active = tool == 2) { tool = 2 }
                SmallChip(tr(lang, "Copy", "复制")) { copySelection() }
                SmallChip(tr(lang, "Delete", "删除")) { pendingAction = "deleteSelection" }
                SmallChip(tr(lang, "Clear", "取消")) { selection = emptySet() }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmallChip(tr(lang, "∞", "∞"), active = infinite) { infinite = !infinite }
            if (!infinite) {
                SmallChip("‹") { if (pageIndex > 0) switchPage(pageIndex - 1) }
                Text("${pageIndex + 1} / ${pages.size}", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                SmallChip("›") { if (pageIndex < pages.lastIndex) switchPage(pageIndex + 1) }
                SmallChip("+") {
                    val before = snap()
                    pages.add(emptyList())
                    switchPage(pages.lastIndex)
                    pushUndo(before)
                }
                SmallChip("−") {
                    if (pages.size > 1) pendingAction = "deletePage"
                }
            }
            SmallChip(
                when (paperStyle) {
                    0 -> tr(lang, "Dots", "点阵")
                    1 -> tr(lang, "Grid", "方格")
                    else -> tr(lang, "Blank", "空白")
                }
            ) { paperStyle = (paperStyle + 1) % 3 }
            SmallChip(tr(lang, "Paper", "纸张")) { paperTone = 1 - paperTone }
            SmallChip(tr(lang, "View+", "存视图")) {
                scenes.add(scale to offset)
            }
            scenes.forEachIndexed { i, scene ->
                SmallChip("${i + 1}") {
                    scale = scene.first
                    offset = scene.second
                }
            }
            SmallChip(tr(lang, "OCR", "识字")) {
                val bmp = renderBitmap()
                if (bmp != null) {
                    Ocr.recognizeBitmap(
                        bmp,
                        onText = { text -> ocrText = text },
                        onError = { msg -> ocrText = tr(lang, "OCR failed: $msg", "识别失败：$msg") },
                    )
                }
            }
            SmallChip(tr(lang, "PDF", "PDF")) { exportPdf() }
            SmallChip(tr(lang, "Export", "导出")) { exportPage() }
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(tokens.large))
                .background(if (paperTone == 0) cs.surface else cs.surfaceVariant.copy(alpha = 0.75f))
                .border(1.dp, cs.outlineVariant, RoundedCornerShape(tokens.large))
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(colorIndex, palette[colorIndex], tool, pageIndex) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (tool == 1) {
                                val threshold = 16.dp.toPx() / scale
                                val before = snap()
                                var erased = false
                                fun eraseAt(pos: Offset) {
                                    val world = (pos - offset) / scale
                                    val cur = pages[pageIndex]
                                    val kept = cur.filterNot { stroke -> stroke.points.any { (it - world).getDistance() < threshold } }
                                    if (kept.size != cur.size) {
                                        pages[pageIndex] = kept
                                        selection = emptySet()
                                        erased = true
                                    }
                                }
                                eraseAt(down.position)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break
                                    pressed.forEach { ch ->
                                        eraseAt(ch.position)
                                        ch.consume()
                                    }
                                }
                                if (erased) {
                                    pushUndo(before)
                                    store.save(pages, pageIndex)
                                }
                            } else if (tool == 2) {
                                val world0 = (down.position - offset) / scale
                                val box = bboxOf(pages[pageIndex], selection)
                                if (selection.isNotEmpty() && box != null && box.contains(world0)) {
                                    val before = snap()
                                    var moved = false
                                    var last = world0
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.isEmpty()) {
                                            if (moved) {
                                                pushUndo(before)
                                                store.save(pages, pageIndex)
                                            }
                                            break
                                        }
                                        val ch = pressed[0]
                                        val nowWorld = (ch.position - offset) / scale
                                        val delta = nowWorld - last
                                        last = nowWorld
                                        if (delta != Offset.Zero) {
                                            moved = true
                                            pages[pageIndex] = pages[pageIndex].mapIndexed { idx, st ->
                                                if (idx in selection) st.copy(points = st.points.map { it + delta }) else st
                                            }
                                            ch.consume()
                                        }
                                    }
                                } else {
                                    var endPos = down.position
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.isEmpty()) break
                                        endPos = pressed[0].position
                                        val a = (down.position - offset) / scale
                                        val b = (endPos - offset) / scale
                                        val r = Rect(
                                            kotlin.math.min(a.x, b.x), kotlin.math.min(a.y, b.y),
                                            kotlin.math.max(a.x, b.x), kotlin.math.max(a.y, b.y),
                                        )
                                        selection = pages[pageIndex].mapIndexedNotNull { idx, s ->
                                            if (s.points.all { r.contains(it) }) idx else null
                                        }.toSet()
                                        selDrag = Rect(
                                            kotlin.math.min(down.position.x, endPos.x), kotlin.math.min(down.position.y, endPos.y),
                                            kotlin.math.max(down.position.x, endPos.x), kotlin.math.max(down.position.y, endPos.y),
                                        )
                                        pressed[0].consume()
                                    }
                                    selDrag = null
                                }
                            } else {
                                var drawing = true
                                var lastCentroid: Offset? = null
                                var lastDistance = 0f
                                val penWorld = penWidthDp.dp.toPx() / scale
                                current = listOf((down.position - offset) / scale)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) {
                                        if (drawing && current.isNotEmpty()) {
                                            val before = snap()
                                            val stroke = InkStroke(current, palette[colorIndex], penWorld)
                                            val finalStroke = if (neaten) neatenStroke(stroke) else stroke
                                            pages[pageIndex] = pages[pageIndex] + finalStroke
                                            pushUndo(before)
                                            store.save(pages, pageIndex)
                                        }
                                        current = emptyList()
                                        break
                                    }
                                    if (pressed.size >= 2) {
                                        if (drawing) {
                                            drawing = false
                                            current = emptyList()
                                        }
                                        val p0 = pressed[0].position
                                        val p1 = pressed[1].position
                                        val centroid = (p0 + p1) / 2f
                                        val distance = (p0 - p1).getDistance()
                                        val prev = lastCentroid
                                        val prevDistance = lastDistance
                                        if (prev != null && prevDistance > 0f && distance > 0f) {
                                            val prevWorld = (prev - offset) / scale
                                            val newScale = (scale * (distance / prevDistance)).coerceIn(0.35f, 8f)
                                            offset = centroid - prevWorld * newScale
                                            scale = newScale
                                        }
                                        lastCentroid = centroid
                                        lastDistance = distance
                                        pressed.forEach { it.consume() }
                                    } else if (drawing) {
                                        val change = pressed[0]
                                        current = current + (change.position - offset) / scale
                                        change.consume()
                                    }
                                }
                            }
                        }
                    }
            ) {
                val gridColor = cs.outlineVariant.copy(alpha = 0.5f)
                if (paperStyle == 0) {
                    val spacing = 24.dp.toPx() * scale
                    if (spacing > 3f) {
                        val dotRadius = 1.2.dp.toPx()
                        var gx = ((offset.x % spacing) + spacing) % spacing
                        while (gx < size.width) {
                            var gy = ((offset.y % spacing) + spacing) % spacing
                            while (gy < size.height) {
                                drawCircle(gridColor, radius = dotRadius, center = Offset(gx, gy))
                                gy += spacing
                            }
                            gx += spacing
                        }
                    }
                } else if (paperStyle == 1) {
                    val spacing = 24.dp.toPx() * scale
                    if (spacing > 6f) {
                        val lineWidth = 1.dp.toPx()
                        var gx = ((offset.x % spacing) + spacing) % spacing
                        while (gx < size.width) {
                            drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), lineWidth)
                            gx += spacing
                        }
                        var gy = ((offset.y % spacing) + spacing) % spacing
                        while (gy < size.height) {
                            drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), lineWidth)
                            gy += spacing
                        }
                    }
                }
                val penWorld = penWidthDp.dp.toPx() / scale
                fun drawInk(stroke: InkStroke) {
                    if (stroke.points.size == 1) {
                        drawCircle(stroke.color, radius = stroke.width / 2f, center = stroke.points[0])
                    } else {
                        val path = Path()
                        path.moveTo(stroke.points[0].x, stroke.points[0].y)
                        for (i in 1 until stroke.points.size) {
                            path.lineTo(stroke.points[i].x, stroke.points[i].y)
                        }
                        drawPath(
                            path = path,
                            color = stroke.color,
                            style = Stroke(width = stroke.width, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                }
                withTransform({
                    translate(offset.x, offset.y)
                    scale(scale, scale, pivot = Offset.Zero)
                }) {
                    pages[pageIndex].forEach { drawInk(it) }
                    if (current.isNotEmpty()) drawInk(InkStroke(current, palette[colorIndex], penWorld))
                    val pad = 8.dp.toPx()
                    notes.forEach { note ->
                        val textPaint = Paint().apply {
                            isAntiAlias = true
                            color = cs.onSecondaryContainer.toArgb()
                            textSize = 15.sp.toPx()
                        }
                        val lines = note.text.lines().ifEmpty { listOf("") }
                        val lineHeight = textPaint.fontSpacing
                        val maxW = lines.maxOfOrNull { textPaint.measureText(it) } ?: 0f
                        val w = maxW + pad * 2
                        val h = lineHeight * lines.size + pad * 2
                        drawRoundRect(
                            color = cs.secondaryContainer,
                            topLeft = Offset(note.x, note.y),
                            size = Size(w, h),
                            cornerRadius = CornerRadius(pad),
                        )
                        val fm = textPaint.fontMetrics
                        drawIntoCanvas { canvas ->
                            lines.forEachIndexed { index, line ->
                                canvas.nativeCanvas.drawText(
                                    line,
                                    note.x + pad,
                                    note.y + pad - fm.ascent + index * lineHeight,
                                    textPaint,
                                )
                            }
                        }
                    }
                }
                val selectedBox = bboxOf(pages[pageIndex], selection)
                if (selectedBox != null) {
                    drawRect(
                        color = cs.primary,
                        topLeft = Offset(selectedBox.left * scale + offset.x, selectedBox.top * scale + offset.y),
                        size = Size(selectedBox.width * scale, selectedBox.height * scale),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
                selDrag?.let { r ->
                    drawRect(
                        color = cs.primary,
                        topLeft = r.topLeft,
                        size = r.size,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(tokens.small))
                    .background(cs.surfaceVariant.copy(alpha = 0.9f))
                    .clickable {
                        scale = 1f
                        offset = Offset.Zero
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("${(scale * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            tr(lang, "One finger draws · two fingers pinch to zoom and pan · saved automatically. Select = box-select, then drag to move.", "单指书写；双指捏合缩放、拖动平移；自动保存。框选后可拖动移动。"),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
    }
        if (toastMsg != null && toastAction != null) {
            UndoToast(
                message = toastMsg!!,
                lang = lang,
                onUndo = { toastAction?.invoke(); toastMsg = null; toastAction = null },
                onDismiss = { toastMsg = null; toastAction = null },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
            )
        }
    }

    pendingAction?.let { action ->
        val title = when (action) {
            "clear" -> tr(lang, "Clear this page?", "清空本页？")
            "deletePage" -> tr(lang, "Delete this page?", "删除这一页？")
            else -> tr(lang, "Delete selected strokes?", "删除所选笔画？")
        }
        val message = when (action) {
            "clear" -> tr(lang, "All strokes on this page will be removed. You can undo within 10 seconds.", "本页所有笔迹将被清除，10 秒内可撤回。")
            "deletePage" -> tr(lang, "This page and its strokes will be removed. You can undo within 10 seconds.", "这一页及其笔迹将被删除，10 秒内可撤回。")
            else -> tr(lang, "The selected strokes will be removed. You can undo within 10 seconds.", "选中的笔画将被删除，10 秒内可撤回。")
        }
        DeleteConfirmDialog(
            lang = lang,
            title = title,
            message = message,
            onConfirm = {
                when (action) {
                    "clear" -> {
                        val before = snap()
                        pages[pageIndex] = emptyList()
                        selection = emptySet()
                        pushUndo(before)
                        save()
                        toastMsg = tr(lang, "Page cleared", "已清空本页")
                        toastAction = { undoStep() }
                    }
                    "deletePage" -> {
                        val before = snap()
                        pages.removeAt(pageIndex)
                        switchPage(pageIndex.coerceAtMost(pages.lastIndex))
                        pushUndo(before)
                        toastMsg = tr(lang, "Page deleted", "已删除该页")
                        toastAction = { undoStep() }
                    }
                    else -> deleteSelection()
                }
                pendingAction = null
            },
            onDismiss = { pendingAction = null },
        )
    }

    if (showSticky) {
        AlertDialog(
            onDismissRequest = { showSticky = false },
            title = { Text(tr(lang, "Sticky note", "便利贴")) },
            text = {
                Column {
                    OutlinedTextField(
                        value = stickyText,
                        onValueChange = { stickyText = it },
                        label = { Text(tr(lang, "Text", "文字")) },
                        minLines = 2,
                        shape = RoundedCornerShape(tokens.field),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr(lang, "Placed at the center of the current view.", "会放在当前视图中央。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = stickyText.trim()
                    if (t.isNotEmpty()) {
                        val w = canvasSize.width.toFloat()
                        val h = canvasSize.height.toFloat()
                        val cx = ((w / 2f) - offset.x) / scale
                        val cy = ((h / 2f) - offset.y) / scale
                        val before = snap()
                        notes.add(StickyNote(cx - 90f, cy - 24f, t))
                        pushUndo(before)
                        store.saveNotes(notes)
                        stickyText = ""
                    }
                    showSticky = false
                }) { Text(tr(lang, "Add", "添加")) }
            },
            dismissButton = {
                TextButton(onClick = { showSticky = false }) { Text(tr(lang, "Cancel", "取消")) }
            },
        )
    }

    ocrText?.let { text ->
        val recognizedExpr = remember(text) {
            runCatching { Ocr.extractExpression(text) }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: text.lineSequence().map { it.trim() }.firstOrNull { it.isNotBlank() }.orEmpty()
        }
        AlertDialog(
            onDismissRequest = { ocrText = null },
            containerColor = cs.surface,
            shape = RoundedCornerShape(tokens.large),
            title = {
                Text(
                    tr(lang, "Recognized text", "识别结果"),
                    color = cs.onSurface,
                    style = MaterialTheme.typography.headlineSmall,
                )
            },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        if (text.isBlank()) tr(lang, "Nothing recognized", "没有识别到文字") else text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                    )
                    if (recognizedExpr.isNotBlank()) {
                        val exprShape = RoundedCornerShape(tokens.card)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(exprShape)
                                .background(cs.surfaceVariant.copy(alpha = 0.45f))
                                .border(1.dp, cs.outlineVariant.copy(alpha = 0.6f), exprShape)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                tr(lang, "Extracted expression", "提取算式"),
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                recognizedExpr,
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.primary,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SmallChip(tr(lang, "Calculate", "计算")) {
                                    onSendToCalculator(recognizedExpr)
                                    ocrText = null
                                }
                                SmallChip(tr(lang, "Graph", "图像")) {
                                    onSendToGraph(recognizedExpr)
                                    ocrText = null
                                }
                                onSendToAi?.let { send ->
                                    SmallChip(tr(lang, "Ask AI", "问 AI")) {
                                        send(recognizedExpr)
                                        ocrText = null
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(text))
                    ocrText = null
                }) {
                    Text(tr(lang, "Copy", "复制"), color = cs.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { ocrText = null }) {
                    Text(tr(lang, "Close", "关闭"))
                }
            },
        )
    }
}

/* ------------------------------------------------------------------ */
/*  Settings & font picker                                             */
/* ------------------------------------------------------------------ */

@Composable
private fun BackupActionCard(title: String, subtitle: String, button: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val shape = RoundedCornerShape(tokens.card)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cs.surfaceVariant.copy(alpha = 0.45f))
            .border(1.dp, cs.outlineVariant.copy(alpha = 0.6f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.width(10.dp))
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(tokens.button),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) { Text(button) }
    }
}

@Composable
private fun SettingsScreen(
    lang: Lang,
    currentFont: FontChoice,
    fontChoices: List<FontChoice>,
    onFontAdded: (FontChoice) -> Unit,
    onFontRemoved: (FontChoice) -> Unit,
    themeMode: ThemeMode,
    palette: AppPalette,
    onLangChange: (Lang) -> Unit,
    onFontChange: (String) -> Unit,
    fontWeight: Int,
    onFontWeightChange: (Int) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onStyleChange: (UiStyle) -> Unit,
    keyOutlines: Boolean,
    onKeyOutlinesChange: (Boolean) -> Unit,
    dockTimeoutSec: Int,
    onDockTimeoutChange: (Int) -> Unit,
    onPaletteChange: (AppPalette) -> Unit,
    textScale: Float,
    onTextScaleChange: (Float) -> Unit,
    hapticsEnabled: Boolean,
    onHapticsChange: (Boolean) -> Unit,
    reminderEnabled: Boolean,
    onReminderChange: (Boolean) -> Unit,
    onOpenGuide: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val style = LocalUiStyle.current
    val context = LocalContext.current
    var showFonts by remember { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(Backup.exportBackup(context).toByteArray()) }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (text.isNotBlank()) Backup.importBackup(context, text)
            }
            (context as? Activity)?.recreate()
        }
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            onReminderChange(true)
            scheduleReminder(context, true)
        } else {
            onReminderChange(false)
            scheduleReminder(context, false)
        }
    }
    fun setReminder(enabled: Boolean) {
        if (enabled) {
            val needsPermission = Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            if (needsPermission) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onReminderChange(true)
                scheduleReminder(context, true)
            }
        } else {
            onReminderChange(false)
            scheduleReminder(context, false)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Text(tr(lang, "Settings", "设置"), style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(6.dp))

        SectionLabel(tr(lang, "Appearance", "外观"))
        SegmentedToggle(
            options = listOf(tr(lang, "System", "系统"), tr(lang, "Light", "浅色"), tr(lang, "Dark", "深色")),
            selected = when (themeMode) { ThemeMode.SYSTEM -> 0; ThemeMode.LIGHT -> 1; ThemeMode.DARK -> 2 },
            onSelect = { onThemeChange(when (it) { 0 -> ThemeMode.SYSTEM; 1 -> ThemeMode.LIGHT; else -> ThemeMode.DARK }) },
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(8.dp))
        SectionLabel(tr(lang, "Auto-hide dock", "底栏自动收起"))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (dockTimeoutSec == 0) tr(lang, "Always visible", "常驻不收起")
                else tr(lang, "Hide after $dockTimeoutSec s", "无操作 ${dockTimeoutSec} 秒后收起"),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                if (dockTimeoutSec == 0) tr(lang, "Off", "关") else "${dockTimeoutSec}s",
                style = MaterialTheme.typography.labelLarge,
                color = cs.primary,
            )
        }
        Slider(
            value = dockTimeoutSec.toFloat(),
            onValueChange = { v -> onDockTimeoutChange(v.roundToInt().coerceIn(0, 30)) },
            valueRange = 0f..30f,
            steps = 29,
            colors = SliderDefaults.colors(
                thumbColor = cs.primary,
                activeTrackColor = cs.primary,
                inactiveTrackColor = cs.surfaceVariant,
                activeTickColor = cs.onPrimary,
                inactiveTickColor = cs.onSurfaceVariant,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth()) {
            Text(tr(lang, "Always", "常驻"), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(tr(lang, "30 s", "30 秒"), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        }

        SectionLabel(tr(lang, "Color", "配色"))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                AppPalette.EMERALD to tr(lang, "Emerald", "墨绿"),
                AppPalette.OCEAN to tr(lang, "Ocean", "海洋"),
                AppPalette.ROSE to tr(lang, "Rose", "玫瑰"),
                AppPalette.AMBER to tr(lang, "Amber", "琥珀"),
                AppPalette.DYNAMIC to tr(lang, "Auto", "壁纸"),
            ).forEach { (p, label) ->
                SmallChip(label, active = palette == p) { onPaletteChange(p) }
            }
        }

        SectionLabel(tr(lang, "Style", "界面风格"))
        SegmentedToggle(
            options = listOf(tr(lang, "Rounded", "圆润"), tr(lang, "Sharp", "方正")),
            selected = if (style == UiStyle.ROUNDED) 0 else 1,
            onSelect = { onStyleChange(if (it == 0) UiStyle.ROUNDED else UiStyle.SHARP) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        SectionLabel(tr(lang, "Key outlines", "按键描边"))
        SegmentedToggle(
            options = listOf(tr(lang, "Outlined", "带描边"), tr(lang, "Plain", "无描边")),
            selected = if (keyOutlines) 0 else 1,
            onSelect = { onKeyOutlinesChange(it == 0) },
            modifier = Modifier.fillMaxWidth(),
        )

        SectionLabel(tr(lang, "Text size", "字号"))
        SegmentedToggle(
            options = listOf(tr(lang, "Normal", "标准"), tr(lang, "Large", "大"), tr(lang, "XL", "特大")),
            selected = when { textScale < 1.06f -> 0; textScale < 1.2f -> 1; else -> 2 },
            onSelect = { onTextScaleChange(when (it) { 0 -> 1f; 1 -> 1.12f; else -> 1.25f }) },
            modifier = Modifier.fillMaxWidth(),
        )

        SectionLabel(tr(lang, "Language", "语言"))
        SegmentedToggle(
            options = listOf("English", "中文"),
            selected = if (lang == Lang.EN) 0 else 1,
            onSelect = { onLangChange(if (it == 0) Lang.EN else Lang.ZH) },
            modifier = Modifier.fillMaxWidth(),
        )

        SectionLabel(tr(lang, "Typeface", "字体"))
        val cardShape = RoundedCornerShape(tokens.card)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(cs.surfaceVariant.copy(alpha = 0.55f))
                .sharpOutline(cardShape)
                .clickable { showFonts = true }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr(lang, "Current typeface", "当前字体"), style = MaterialTheme.typography.bodySmall, color = onSurfaceVariantColor(cs))
                Spacer(Modifier.height(2.dp))
                Text(currentFont.name, style = MaterialTheme.typography.titleMedium, fontFamily = fontFamilyOf(currentFont, fontWeight))
            }
            Text(tr(lang, "Change", "更换"), style = MaterialTheme.typography.labelLarge, color = cs.primary)
        }
        if (currentFont.hasWeights) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr(lang, "Weight", "粗细"), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text("$fontWeight", style = MaterialTheme.typography.labelLarge, color = cs.primary)
            }
            val options = currentFont.weightOptions
            val idx = options.indexOf(currentFont.effectiveWeight(fontWeight)).coerceAtLeast(0)
            Slider(
                value = idx.toFloat(),
                onValueChange = { v ->
                    val i = v.roundToInt().coerceIn(0, options.size - 1)
                    onFontWeightChange(options[i])
                },
                valueRange = 0f..(options.size - 1).toFloat(),
                steps = (options.size - 2).coerceAtLeast(0),
                colors = SliderDefaults.colors(
                    thumbColor = cs.primary,
                    activeTrackColor = cs.primary,
                    inactiveTrackColor = cs.surfaceVariant,
                    activeTickColor = cs.onPrimary,
                    inactiveTickColor = cs.onSurfaceVariant,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth()) {
                Text(tr(lang, "Thin", "细"), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(tr(lang, "Bold", "粗"), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }

        SectionLabel(tr(lang, "Feedback", "反馈"))
        SegmentedToggle(
            options = listOf(tr(lang, "Haptics on", "震动开"), tr(lang, "Haptics off", "震动关")),
            selected = if (hapticsEnabled) 0 else 1,
            onSelect = { onHapticsChange(it == 0) },
            modifier = Modifier.fillMaxWidth(),
        )

        SectionLabel(tr(lang, "Reminder", "复习提醒"))
        SegmentedToggle(
            options = listOf(tr(lang, "Off", "关"), tr(lang, "On", "开")),
            selected = if (reminderEnabled) 1 else 0,
            onSelect = { setReminder(it == 1) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            tr(lang, "Daily reminder at 20:00 (needs notification permission).", "每天 20:00 提醒复习（需要通知权限）。"),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )

        SectionLabel(tr(lang, "Backup", "备份"))
        BackupActionCard(
            title = tr(lang, "Export backup", "导出备份"),
            subtitle = tr(lang, "Save settings, words, scratchpad, history and timers to a JSON file.", "把设置、词库、草稿纸、计算历史、计时数据导出为 JSON 文件。"),
            button = tr(lang, "Export", "导出"),
        ) { runCatching { exportLauncher.launch("lumen-calc-backup.json") } }
        Spacer(Modifier.height(8.dp))
        BackupActionCard(
            title = tr(lang, "Import backup", "导入备份"),
            subtitle = tr(lang, "Restore from a previously exported JSON backup.", "从之前导出的 JSON 备份恢复数据。"),
            button = tr(lang, "Import", "导入"),
        ) { runCatching { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) } }
        Spacer(Modifier.height(4.dp))
        Text(
            tr(lang, "Includes settings, words, scratchpad, history, timers and to-dos.", "包含设置、词库、草稿纸、计算历史、计时与待办。"),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )

        SectionLabel(tr(lang, "About", "关于"))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .clickable(onClick = onOpenGuide)
                .padding(horizontal = 4.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tr(lang, "User agreement & guide", "用户协议与使用引导"), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("›", style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .clickable { showLicenses = true }
                .padding(horizontal = 4.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tr(lang, "Open-source licenses", "开源许可"), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("›", style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant)
        }
        Spacer(Modifier.height(6.dp))
        Text(if (context.packageName.endsWith(".ai")) "Lumen Calc AI · 10.6.2" else "Lumen Calc · 2.3.080", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(LocalDockSpace.current + 24.dp))
    }

    if (showFonts) {
        FontPickerSheet(
            lang = lang,
            current = currentFont,
            weight = fontWeight,
            fonts = fontChoices,
            onSelect = { onFontChange(it); showFonts = false },
            onFontAdded = onFontAdded,
            onFontRemoved = onFontRemoved,
            onDismiss = { showFonts = false },
        )
    }

    if (showLicenses) {
        val licenseText = """
            Lumen Calc 2.3.080 / AI 10.6.2
            Built with Jetpack Compose and Kotlin (Apache License 2.0).

            Bundled typefaces (used under their original open-source licenses):
            • Abel — SIL Open Font License 1.1
            • Kelly Slab — SIL Open Font License 1.1
            • Stalinist One — SIL Open Font License 1.1
            • Nova Mono — SIL Open Font License 1.1
            • Rationale — SIL Open Font License 1.1
            • Kode Mono — SIL Open Font License 1.1
            • Poiret One — SIL Open Font License 1.1
            • Wire One — SIL Open Font License 1.1
            • Turret Road — SIL Open Font License 1.1
            • Josefin Sans — SIL Open Font License 1.1
            • Jost — SIL Open Font License 1.1
            • League Spartan — SIL Open Font License 1.1
            • Dosis — SIL Open Font License 1.1
            • Italiana — SIL Open Font License 1.1
            • Z Labs Pixel 12px — SIL Open Font License 1.1
            • Z Labs RoundPix 16px — SIL Open Font License 1.1
            • Z Labs RoundPix 12px — SIL Open Font License 1.1
            • Terrarum Sans Bitmap — MIT / OFL 1.1
            • Mno16 — CC0 1.0
            • Micro 5 — SIL Open Font License 1.1
            • F1.8, F5.6, FA-1 — © Sora Sagano (dotcolon.net)
            • Hooskai Chamfered Square — Fonttier / 胡斯凯 (hooskai.top)
            • Source Code Pro — SIL Open Font License 1.1 (Adobe)

            The word scheduler is inspired by Anki-style spaced repetition (SM-2).
        """.trimIndent()
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            confirmButton = {
                TextButton(onClick = { showLicenses = false }) { Text(tr(lang, "Close", "关闭")) }
            },
            title = { Text(tr(lang, "Font licenses", "字体许可")) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(licenseText, style = MaterialTheme.typography.bodySmall)
                }
            },
        )
    }
}

@Composable
private fun onSurfaceVariantColor(cs: ColorScheme): Color = cs.onSurfaceVariant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FontPickerSheet(
    lang: Lang,
    current: FontChoice,
    weight: Int,
    fonts: List<FontChoice>,
    onSelect: (String) -> Unit,
    onFontAdded: (FontChoice) -> Unit,
    onFontRemoved: (FontChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tokens = LocalStyleTokens.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember(context) { UserFontStore(context) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var importing by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<FontChoice?>(null) }
    var undoChoice by remember { mutableStateOf<FontChoice?>(null) }
    var undoTrash by remember { mutableStateOf<File?>(null) }
    var undoMsg by remember { mutableStateOf<String?>(null) }

    fun importFont(uri: Uri) {
        scope.launch {
            importing = true
            importError = null
            val result = withContext(Dispatchers.IO) { runCatching { store.import(uri) } }
            importing = false
            result.onSuccess { choice ->
                onFontAdded(choice)
                onSelect(choice.id)
            }.onFailure { e ->
                importError = tr(
                    lang,
                    "Import failed: ${e.message ?: "not a valid TTF/OTF font"}",
                    "导入失败：${e.message ?: "不是有效的 TTF/OTF 字体文件"}",
                )
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importFont(uri)
    }

    LaunchedEffect(undoMsg, undoTrash) {
        if (undoMsg != null) {
            delay(10_000)
            store.discard(undoTrash)
            undoMsg = null
            undoTrash = null
            undoChoice = null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surface,
        shape = RoundedCornerShape(topStart = tokens.sheet, topEnd = tokens.sheet, bottomStart = 0.dp, bottomEnd = 0.dp),
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr(lang, "Typeface", "字体"), style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        tr(lang, "Every font is here. Fonts with weights get a weight slider in Settings.", "这里有你下载的全部字体；带粗细的字体可在设置里拖动滑条。"),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                SmallChip(
                    if (importing) tr(lang, "Importing…", "导入中…") else tr(lang, "Import font", "导入字体"),
                    active = false,
                ) {
                    if (!importing) {
                        importError = null
                        runCatching { picker.launch(arrayOf("*/*")) }
                            .onFailure { importError = tr(lang, "Cannot open the file picker", "无法打开文件选择器") }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                tr(lang, "Supports .ttf / .otf files up to 40 MB. Imported fonts are stored inside the app and can be deleted here.", "支持 .ttf / .otf 文件，最大 40 MB；导入的字体保存在应用内部，可在这里删除。"),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
            )
            if (importError != null) {
                Spacer(Modifier.height(4.dp))
                Text(importError!!, style = MaterialTheme.typography.bodySmall, color = cs.error)
            }
        }
        if (undoMsg != null && undoChoice != null) {
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                UndoToast(
                    message = undoMsg!!,
                    lang = lang,
                    onUndo = {
                        val c = undoChoice
                        val t = undoTrash
                        if (c != null && t != null) {
                            store.restore(c, t)
                            onFontAdded(c)
                        }
                        undoMsg = null
                        undoTrash = null
                        undoChoice = null
                    },
                    onDismiss = {
                        store.discard(undoTrash)
                        undoMsg = null
                        undoTrash = null
                        undoChoice = null
                    },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
        ) {
            items(fonts, key = { it.id }) { choice ->
                val fam = fontFamilyOf(choice, choice.effectiveWeight(weight))
                val active = choice.id == current.id
                val isUserFont = choice.filePath != null
                val itemShape = RoundedCornerShape(tokens.card)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(itemShape)
                        .background(if (active) cs.secondaryContainer.copy(alpha = 0.55f) else Color.Transparent)
                        .sharpOutline(itemShape)
                        .clickable { onSelect(choice.id) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(choice.name, style = MaterialTheme.typography.titleMedium, fontFamily = fam)
                        Text(
                            if (choice.supportsChinese) "Aa 0123456789 中文" else "Aa 0123456789",
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = fam,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val tags = buildList {
                            if (isUserFont) add(tr(lang, "Imported", "用户导入"))
                            if (choice.hasWeights) add(tr(lang, "Weights ${choice.weightOptions.first()}–${choice.weightOptions.last()}", "粗细 ${choice.weightOptions.first()}–${choice.weightOptions.last()}"))
                            if (choice.pixel) add(tr(lang, "Pixel", "像素"))
                            if (choice.supportsChinese) add(tr(lang, "Chinese", "中文"))
                        }.joinToString(" · ")
                        if (tags.isNotEmpty()) {
                            Text(tags, style = MaterialTheme.typography.labelSmall, color = cs.primary)
                        }
                    }
                    if (active) Text("✓", style = MaterialTheme.typography.titleLarge, color = cs.primary)
                    if (isUserFont) {
                        TextButton(onClick = { pendingDelete = choice }) {
                            Text("×", style = MaterialTheme.typography.titleLarge, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { choice ->
        DeleteConfirmDialog(
            lang = lang,
            title = tr(lang, "Delete this font?", "删除这个字体？"),
            message = tr(lang, "“${choice.name}” will be removed from imported fonts. You can undo within 10 seconds.", "“${choice.name}” 将从导入字体中删除，10 秒内可撤回。"),
            onConfirm = {
                store.discard(undoTrash)
                val trash = store.remove(choice)
                onFontRemoved(choice)
                pendingDelete = null
                if (trash != null) {
                    undoChoice = choice
                    undoTrash = trash
                    undoMsg = tr(lang, "Font deleted", "已删除字体")
                } else {
                    importError = tr(lang, "Font file could not be removed", "字体文件删除失败")
                }
            },
            onDismiss = { pendingDelete = null },
        )
    }
}
