package ir.edex.student

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.geometry.Rect
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import ir.edex.student.exam.*
import ir.edex.student.security.EncryptedSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

private enum class Screen { HOME, SETTINGS, HELP, ABOUT, IMPORT, IDENTITY, READY, RUNNING, DONE, EXPIRED }

class MainActivity : ComponentActivity() {
    private val reader by lazy { ExamPackageReader() }
    private val sessionStore by lazy { EncryptedSessionStore(noBackupFilesDir) }
    private val uiPrefs by lazy { getSharedPreferences("edex_ui", MODE_PRIVATE) }
    @Volatile private var examActive = false

    private fun clearClipboard() {
        try {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).clearPrimaryClip()
        } catch (e: Exception) { }
    }

    override fun onResume() {
        super.onResume()
        if (examActive) clearClipboard()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            Box(Modifier.fillMaxSize()) {
                EdExStudentApp()
                var showSplash by rememberSaveable { mutableStateOf(true) }
                if (showSplash) {
                    CompositionLocalProvider(
                        LocalAppTheme provides AppTheme.fromKey(uiPrefs.getString("theme", AppTheme.BLUE.key)),
                        LocalLayoutDirection provides LayoutDirection.Rtl
                    ) { SplashOverlay { showSplash = false } }
                }
            }
        }
    }

    @Composable
    private fun EdExStudentApp() {
        val scope = rememberCoroutineScope()
        var screen by remember { mutableStateOf(Screen.HOME) }
        var selectedUri by remember { mutableStateOf<Uri?>(null) }
        var exam by remember { mutableStateOf<ExamSummary?>(null) }
        var session by remember { mutableStateOf<ExamSession?>(null) }
        var responseBytes by remember { mutableStateOf<ByteArray?>(null) }
        var password by remember { mutableStateOf("") }
        var nationalId by remember { mutableStateOf("") }
        var identity by remember { mutableStateOf<AllowedStudent?>(null) }
        var passMode by remember { mutableStateOf<String?>(null) }
        var checking by remember { mutableStateOf(false) }
        var banner by remember { mutableStateOf<String?>(null) }
        var lastLevel by remember { mutableIntStateOf(-1) }
        var status by remember { mutableStateOf("فایل آزمون معلم را انتخاب کنید.") }
        var busy by remember { mutableStateOf(false) }
        var showExit by remember { mutableStateOf(false) }
        var themeKey by remember { mutableStateOf(uiPrefs.getString("theme", AppTheme.BLUE.key)) }
        val theme = AppTheme.fromKey(themeKey)
        val view = LocalView.current
        var hapticsOn by remember { mutableStateOf(uiPrefs.getBoolean("haptics", true)) }
        var bubblesOn by remember { mutableStateOf(uiPrefs.getBoolean("bubbles", true)) }
        val haptics = remember { HapticController(this@MainActivity) { hapticsOn } }
        val cfg = LocalConfiguration.current
        val gap = (cfg.screenHeightDp * 0.02f).dp.coerceIn(6.dp, 18.dp)
        val pad = (cfg.screenWidthDp * 0.045f).dp.coerceIn(12.dp, 20.dp)
        SideEffect {
            val c = WindowCompat.getInsetsController(window, view)
            c.isAppearanceLightStatusBars = !theme.dark
            c.isAppearanceLightNavigationBars = !theme.dark
        }
        var showFinish by remember { mutableStateOf(false) }
        var responseSaved by remember { mutableStateOf(false) }
        var remainingMs by remember { mutableLongStateOf(0L) }
        val latestSession by rememberUpdatedState(session)

        val openPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                selectedUri = uri
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (e: Exception) { }
                exam = null
                identity = null
                session = null
                responseBytes = null
                screen = Screen.IMPORT
                passMode = null
                nationalId = ""
                password = ""
                status = "در حال بررسی فایل آزمون…"
                checking = true
                scope.launch {
                    try {
                        val head = withContext(Dispatchers.IO) {
                            contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                ?: error("خواندن فایل ممکن نیست.")
                        }
                        val mode = withContext(Dispatchers.Default) { ExamPackageReader.detectPassMode(head) }
                        passMode = mode
                        status = if (mode == "nationalId") "این آزمون با کد ملی باز می‌شود؛ کد ملی خود را وارد کنید."
                        else "این آزمون رمز دارد؛ رمز آزمون را وارد کنید."
                    } catch (e: Exception) {
                        passMode = null
                        status = e.message ?: "فایل آزمون معتبر نیست."
                    } finally { checking = false }
                }
            }
        }

        val responseCreator = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream")
        ) { uri ->
            val bytes = responseBytes
            if (uri != null && bytes != null) {
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                                ?: error("امکان نوشتن فایل پاسخ وجود ندارد.")
                        }
                        responseSaved = true
                        status = "فایل پاسخ ذخیره شد. آن را به معلم تحویل دهید."
                    } catch (e: Exception) {
                        status = e.message ?: "ذخیره فایل پاسخ ناموفق بود."
                    }
                }
            }
        }

        val baseToolbar = LocalTextToolbar.current
        val noPasteToolbar = remember(baseToolbar) { NoPasteTextToolbar(baseToolbar) }

        LaunchedEffect(screen) {
            examActive = screen == Screen.RUNNING
            if (screen != Screen.RUNNING) lastLevel = -1
            if (examActive) clearClipboard()
        }

        BackHandler(enabled = true) {
            when (screen) {
                Screen.IMPORT, Screen.SETTINGS, Screen.HELP, Screen.ABOUT -> screen = Screen.HOME
                else -> showExit = true
            }
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalAppTheme provides theme, LocalTextToolbar provides noPasteToolbar, LocalHaptics provides haptics, LocalGap provides gap) {
        MaterialTheme(
            colorScheme = theme.colorScheme()
        ) {
            ProvideTextStyle(LocalTextStyle.current.merge(TextStyle(textDirection = TextDirection.Rtl))) {
            val dialogBlur by animateDpAsState(if (showExit || showFinish) 18.dp else 0.dp, tween(250), label = "dlgBlur")
            Surface(Modifier.fillMaxSize().blur(dialogBlur), color = Color.Transparent, contentColor = theme.text) {
                GlassBackground(calm = screen == Screen.RUNNING || !bubblesOn) {
                Column(
                    Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(pad),
                    verticalArrangement = Arrangement.spacedBy(gap),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showExit = true }) {
                            Text("✕", style = MaterialTheme.typography.titleLarge)
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("آزمون یار", style = MaterialTheme.typography.headlineMedium)
                            Text("برنامه آزمون دانش‌آموز", style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(Modifier.size(48.dp))
                    }
                    HorizontalDivider()

                    AnimatedContent(
                        targetState = screen,
                        modifier = Modifier.fillMaxWidth(),
                        transitionSpec = {
                            val forward = targetState.ordinal >= initialState.ordinal
                            (slideInHorizontally(tween(340)) { if (forward) -it / 3 else it / 3 } + fadeIn(tween(340))) togetherWith
                                (slideOutHorizontally(tween(340)) { if (forward) it / 3 else -it / 3 } + fadeOut(tween(160)))
                        },
                        label = "screen"
                    ) { target ->
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(gap),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                    when (target) {
                        Screen.HOME -> {
                            Text("خوش آمدید", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                "آزمون خود را با تمرکز و آرامش آغاز کنید",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            GlassHero(size = (cfg.screenHeightDp * 0.17f).dp.coerceIn(90.dp, 150.dp))
                            Button(onClick = { screen = Screen.IMPORT }, modifier = Modifier.fillMaxWidth()) { Text("شروع آزمون") }
                            OutlinedButton(onClick = { screen = Screen.SETTINGS }, modifier = Modifier.fillMaxWidth()) { Text("تنظیمات") }
                            OutlinedButton(onClick = { screen = Screen.HELP }, modifier = Modifier.fillMaxWidth()) { Text("راهنما") }
                            OutlinedButton(onClick = { screen = Screen.ABOUT }, modifier = Modifier.fillMaxWidth()) { Text("درباره ما") }
                        }

                        Screen.SETTINGS -> {
                            Text("تنظیمات", style = MaterialTheme.typography.titleLarge)
                            Text("تم برنامه", style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
                            ThemePicker(current = theme, onPick = { picked ->
                                themeKey = picked.key
                                uiPrefs.edit().putString("theme", picked.key).apply()
                            })
                            SettingSwitch("بازخورد لرزشی", "لرزش ظریف هنگام لمس دکمه‌ها و انتخاب گزینه‌ها", hapticsOn) { on ->
                                hapticsOn = on
                                uiPrefs.edit().putBoolean("haptics", on).apply()
                                if (on) haptics.tick()
                            }
                            SettingSwitch("حباب‌های متحرک پس‌زمینه", "حرکت آرام حباب‌ها؛ هنگام آزمون همیشه ثابت می‌ماند", bubblesOn) { on ->
                                bubblesOn = on
                                uiPrefs.edit().putBoolean("bubbles", on).apply()
                            }
                            OutlinedButton(onClick = { screen = Screen.HOME }, modifier = Modifier.fillMaxWidth()) { Text("بازگشت") }
                        }

                        Screen.HELP -> {
                            GuideCard()
                            OutlinedButton(onClick = { screen = Screen.HOME }, modifier = Modifier.fillMaxWidth()) { Text("بازگشت") }
                        }

                        Screen.ABOUT -> {
                            FrostedCard(Modifier.fillMaxWidth()) {
                                Text(
                                    "ساخته شده توسط :",
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    "بهزاد مردان نژاد",
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                Text(
                                    "دبیر دبیرستانهای شهرستان ماکو",
                                    modifier = Modifier.fillMaxWidth(),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            OutlinedButton(onClick = { screen = Screen.HOME }, modifier = Modifier.fillMaxWidth()) { Text("بازگشت") }
                        }

                        Screen.IMPORT -> {
                            Button(
                                onClick = { openPicker.launch(arrayOf("application/json", "application/octet-stream", "*/*")) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("انتخاب فایل آزمون") }
                            if (checking || busy) LoadingSkeleton()
                            val nidMode = passMode == "nationalId"
                            val customMode = passMode == "custom"
                            OutlinedTextField(
                                value = nationalId,
                                onValueChange = { nationalId = it.toLatinDigits().filter(Char::isDigit).take(10) },
                                enabled = nidMode,
                                visualTransformation = PersianDigitsTransformation,
                                label = { Text("کد ملی") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                enabled = customMode,
                                label = { Text("رمز آزمون") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                enabled = selectedUri != null && !busy && ((passMode == "nationalId" && nationalId.length == 10) || (passMode == "custom" && password.isNotBlank())),
                                onClick = {
                                    busy = true
                                    scope.launch {
                                        try {
                                            val bytes = withContext(Dispatchers.IO) {
                                                contentResolver.openInputStream(selectedUri!!)?.use { it.readBytes() }
                                                    ?: error("خواندن فایل ممکن نیست.")
                                            }
                                            val opened = withContext(Dispatchers.Default) {
                                                reader.open(bytes, password, nationalId)
                                            }
                                            exam = opened
                                            screen = Screen.IDENTITY
                                            status = "بسته آزمون باز شد. هویت خود را بررسی کنید."
                                        } catch (e: Exception) {
                                            status = e.message ?: "بازکردن آزمون ناموفق بود."
                                        } finally { busy = false }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (busy) "در حال بررسی…" else "باز کردن آزمون") }
                            OutlinedButton(onClick = { screen = Screen.HOME }, modifier = Modifier.fillMaxWidth()) { Text("بازگشت به صفحه اصلی") }
                        }

                        Screen.IDENTITY -> {
                            val data = exam
                            if (data != null) {
                                InfoCard(data.title, "مدت: ${data.durationMinutes} دقیقه  •  تعداد سؤال: ${data.questionCount}")
                                OutlinedTextField(
                                    value = nationalId,
                                    onValueChange = { nationalId = it.toLatinDigits().filter(Char::isDigit).take(10) },
                                visualTransformation = PersianDigitsTransformation,
                                    label = { Text("کد ملی ۱۰ رقمی") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    enabled = nationalId.length == 10 && !busy,
                                    onClick = {
                                        identity = reader.matchStudent(data, nationalId)
                                        status = if (identity == null) "این کد ملی در فهرست مجاز آزمون نیست." else "هویت پیدا شد؛ نام را بررسی و تأیید کنید."
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("بررسی هویت") }
                                identity?.let { student ->
                                    Card(Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("نام ثبت‌شده: ${student.name}", style = MaterialTheme.typography.titleMedium)
                                            Text("در صورت تطابق نام، تأیید را بزنید.")
                                            Button(
                                                onClick = {
                                                    busy = true
                                                    scope.launch {
                                                        try {
                                                            val hash = student.hash
                                                            val alreadyExpired = withContext(Dispatchers.IO) {
                                                                sessionStore.isExpired(data.examId, hash)
                                                            }
                                                            val saved = if (alreadyExpired) null else withContext(Dispatchers.IO) {
                                                                sessionStore.load(data.examId, hash)
                                                            }
                                                            val now = System.currentTimeMillis()
                                                            val expiryAt = (saved?.endedAt ?: saved?.endsAt ?: now) + data.hoursAfterEnd * 3_600_000L
                                                            if (alreadyExpired) {
                                                                session = null
                                                                screen = Screen.EXPIRED
                                                                status = "مهلت این آزمون تمام شده و اجرای دوباره آن مجاز نیست."
                                                            } else if (saved != null && now > expiryAt) {
                                                                withContext(Dispatchers.IO) { sessionStore.expire(data.examId, hash) }
                                                                session = null
                                                                screen = Screen.EXPIRED
                                                                status = "مهلت آزمون تمام شده و داده‌های حساس نشست پاک‌سازی شدند."
                                                            } else if (saved != null && saved.finished) {
                                                                session = saved
                                                                responseBytes = ResponseExporter.build(saved)
                                                                screen = Screen.DONE
                                                                status = "نشست پایان‌یافته بازیابی شد؛ می‌توانی فایل پاسخ را ذخیره کنی."
                                                            } else if (saved != null && data.allowResume && !saved.finished && now < saved.endsAt) {
                                                                session = saved
                                                                screen = Screen.RUNNING
                                                                status = "نشست قبلی به‌صورت امن بازیابی شد."
                                                            } else if (saved != null && !saved.finished && now >= saved.endsAt) {
                                                                val ended = saved.copy(finished = true, endedAt = saved.endsAt)
                                                                withContext(Dispatchers.IO) { sessionStore.save(ended) }
                                                                session = ended
                                                                responseBytes = ResponseExporter.build(ended)
                                                                screen = Screen.DONE
                                                                status = "زمان آزمون در زمان بسته‌بودن برنامه تمام شده بود؛ پاسخ‌ها بازیابی شدند."
                                                            } else {
                                                                screen = Screen.READY
                                                                status = "هویت تأیید شد. برای شروع آماده‌ای."
                                                            }
                                                        } catch (e: Exception) {
                                                            status = e.message ?: "بازیابی نشست ناموفق بود."
                                                        } finally { busy = false }
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            ) { Text("تأیید هویت و ادامه") }
                                            OutlinedButton(
                                                onClick = { identity = null; nationalId = "" },
                                                modifier = Modifier.fillMaxWidth()
                                            ) { Text("این نام من نیست") }
                                        }
                                    }
                                }
                            }
                            OutlinedButton(onClick = { screen = Screen.IMPORT }, modifier = Modifier.fillMaxWidth()) {
                                Text("بازگشت")
                            }
                        }

                        Screen.READY -> {
                            val data = exam
                            val student = identity
                            if (data != null && student != null) {
                                InfoCard(data.title, "دانش‌آموز: ${student.name}\nمدت آزمون: ${data.durationMinutes} دقیقه\nتعداد سؤال: ${data.questionCount}")
                                if (data.instructions.isNotBlank()) {
                                    Card(Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(16.dp)) {
                                            Text("دستورالعمل آزمون", style = MaterialTheme.typography.titleMedium)
                                            Text(data.instructions)
                                        }
                                    }
                                }
                                Text("پس از شروع، زمان آزمون محاسبه می‌شود. پاسخ‌ها در حافظه رمزنگاری‌شده دستگاه ذخیره می‌شوند.")
                                Button(
                                    onClick = {
                                        val meta = data.rawPayload.optJSONObject("meta") ?: JSONObject()
                                        val prepared = QuestionRandomizer.prepare(data.rawPayload, meta.optBoolean("scrambleOptions", false))
                                        val initialAnswers = prepared.filter { it.source.type == "ordering" }
                                            .associate { it.source.id to it.source.items }
                                        val now = System.currentTimeMillis()
                                        val created = ExamSession(
                                            sessionId = "sess_${UUID.randomUUID()}",
                                            examId = data.examId,
                                            title = data.title,
                                            studentHash = student.hash,
                                            studentName = student.name,
                                            studentId = student.studentId,
                                            responsePassword = data.responsePassword,
                                            questions = prepared,
                                            answers = initialAnswers,
                                            currentIndex = 0,
                                            startedAt = now,
                                            endsAt = now + data.durationMinutes * 60_000L
                                        )
                                        session = created
                                        sessionStore.save(created)
                                        screen = Screen.RUNNING
                                        status = "آزمون شروع شد."
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("شروع آزمون") }
                            }
                        }

                        Screen.RUNNING -> {
                            val active = session
                            if (active != null) {
                                LaunchedEffect(active.sessionId, active.endsAt, screen) {
                                    while (screen == Screen.RUNNING) {
                                        val left = (active.endsAt - System.currentTimeMillis()).coerceAtLeast(0L)
                                        remainingMs = left
                                        if (left <= 0L) {
                                            val latest = latestSession ?: active
                                            val finished = latest.copy(finished = true, endedAt = latest.endsAt)
                                            session = finished
                                            withContext(Dispatchers.IO) { sessionStore.save(finished) }
                                            responseBytes = ResponseExporter.build(finished)
                                            screen = Screen.DONE
                                            status = "زمان آزمون به پایان رسید. فایل پاسخ آماده ذخیره است."
                                            break
                                        }
                                        delay(1000)
                                    }
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(active.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    val shownMs = if (remainingMs > 0L) remainingMs else (active.endsAt - System.currentTimeMillis()).coerceAtLeast(0L)
                                    TimerDonut(
                                        remainingMs = shownMs,
                                        totalMs = (active.endsAt - active.startedAt).coerceAtLeast(1L),
                                        label = formatTime(shownMs)
                                    )
                                }
                                val leftMs = if (remainingMs > 0L) remainingMs else (active.endsAt - System.currentTimeMillis()).coerceAtLeast(0L)
                                val level = when {
                                    leftMs in 1..60_000L -> 3
                                    leftMs in 1..600_000L -> 2
                                    leftMs in 1..1_800_000L -> 1
                                    else -> 0
                                }
                                LaunchedEffect(level) {
                                    val prev = lastLevel
                                    lastLevel = level
                                    if (prev in 0 until level) {
                                        banner = when (level) {
                                            1 -> "۳۰ دقیقه تا پایان آزمون مانده است"
                                            2 -> "۱۰ دقیقه تا پایان آزمون مانده است"
                                            else -> "کمتر از ۱ دقیقه مانده است"
                                        }
                                        haptics.strong()
                                        try { delay(4000) } finally { banner = null }
                                    }
                                }
                                banner?.let {
                                    Text(
                                        it,
                                        modifier = Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp), selected = true).padding(10.dp),
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                QuestionDots(
                                    total = active.questions.size,
                                    current = active.currentIndex,
                                    isAnswered = { active.isAnswered(it) },
                                    isStarred = { idx -> val sid = active.questions.getOrNull(idx)?.source?.id; sid != null && sid in active.starred },
                                    onJump = { i -> if (i != active.currentIndex) updateSession(active.copy(currentIndex = i), sessionStore) { session = it } }
                                )
                                Text("سؤال ${active.currentIndex + 1} از ${active.questions.size}  •  پاسخ‌داده‌شده: ${active.answeredCount()}")
                                AnimatedContent(
                                    targetState = active.currentIndex,
                                    modifier = Modifier.fillMaxWidth(),
                                    transitionSpec = {
                                        val forward = targetState > initialState
                                        (slideInHorizontally(tween(300)) { if (forward) -it else it } + fadeIn(tween(300))) togetherWith
                                            (slideOutHorizontally(tween(300)) { if (forward) it else -it } + fadeOut(tween(150)))
                                    },
                                    label = "question"
                                ) { idx ->
                                    val qq = active.questions.getOrNull(idx)
                                    if (qq != null) {
                                        QuestionCard(
                                            number = idx + 1,
                                            prepared = qq,
                                            answer = active.answers[qq.source.id],
                                            starred = qq.source.id in active.starred,
                                            onToggleStar = {
                                                val sid = qq.source.id
                                                val updated = active.copy(starred = if (sid in active.starred) active.starred - sid else active.starred + sid)
                                                session = updated
                                                sessionStore.save(updated)
                                            },
                                            onAnswer = { value ->
                                                val updated = active.copy(answers = active.answers + (qq.source.id to value))
                                                session = updated
                                                sessionStore.save(updated)
                                            }
                                        )
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        enabled = active.currentIndex > 0,
                                        onClick = { updateSession(active.copy(currentIndex = active.currentIndex - 1), sessionStore) { session = it } },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("قبلی") }
                                    Button(
                                        enabled = active.currentIndex < active.questions.lastIndex,
                                        onClick = { updateSession(active.copy(currentIndex = active.currentIndex + 1), sessionStore) { session = it } },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("بعدی") }
                                }
                                if (active.currentIndex == active.questions.lastIndex) {
                                    Spacer(Modifier.height(gap))
                                    PrimaryActionButton(
                                        onClick = { showFinish = true },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("پایان آزمون و ثبت پاسخ‌ها") }
                                } else {
                                    Spacer(Modifier.height(gap * 2))
                                    HorizontalDivider()
                                    TextButton(
                                        onClick = { showFinish = true },
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) { Text("پایان آزمون و ثبت پاسخ‌ها") }
                                }
                            }
                        }

                        Screen.EXPIRED -> {
                            InfoCard("مهلت آزمون پایان یافته است", "این آزمون دیگر قابل شروع یا ادامه نیست. داده‌های حساس محلی پاک‌سازی شده‌اند.")
                            OutlinedButton(
                                onClick = {
                                    screen = Screen.IMPORT
                                    exam = null
                                    identity = null
                                    session = null
                                    responseBytes = null
                                    password = ""
                                    nationalId = ""
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("بازگشت به انتخاب فایل") }
                        }

                        Screen.DONE -> {
                            val finished = session
                            if (finished != null) {
                                InfoCard("آزمون به پایان رسید", "دانش‌آموز: ${finished.studentName}\nتعداد سؤال: ${finished.questions.size}\nپاسخ‌داده‌شده: ${finished.answeredCount()}")
                                PrimaryActionButton(
                                    enabled = responseBytes != null,
                                    onClick = { responseCreator.launch(ResponseExporter.suggestedName(finished)) },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("ذخیره فایل پاسخ رمزنگاری‌شده") }
                                Text("فایل را به معلم تحویل دهید. بدون فایل پاسخ، معلم پاسخ‌ها را دریافت نمی‌کند.", Modifier.fillMaxWidth(), textAlign = TextAlign.Justify)
                                if (responseSaved) {
                                    CelebrationBurst(Modifier.fillMaxWidth().height((cfg.screenHeightDp * 0.36f).dp.coerceIn(220.dp, 360.dp)))
                                    OutlinedButton(
                                        onClick = {
                                            screen = Screen.HOME
                                            exam = null
                                            identity = null
                                            session = null
                                            responseBytes = null
                                            password = ""
                                            nationalId = ""
                                            responseSaved = false
                                            status = "فایل آزمون معلم را انتخاب کنید."
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text("بازگشت به صفحه اصلی") }
                                }
                            }
                        }
                    }
                    }
                    }

                    if (status.isNotBlank() && screen !in listOf(Screen.HOME, Screen.SETTINGS, Screen.HELP, Screen.ABOUT, Screen.RUNNING)) {
                        Text(status, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                }
            }
            }

            if (showExit) {
                GlassDialog(
                    title = "خروج از برنامه",
                    message = "آیا می‌خواهید از برنامه خارج شوید؟ پاسخ‌های آزمون در حال انجام به‌صورت رمزنگاری‌شده ذخیره می‌مانند.",
                    confirmText = "خروج",
                    dismissText = "ماندن",
                    onConfirm = { showExit = false; finish() },
                    onDismiss = { showExit = false }
                )
            }
            if (showFinish) {
                val a = session
                val starredIdx = if (a == null) emptyList() else a.questions.indices.filter { a.questions[it].source.id in a.starred }
                val unansweredIdx = if (a == null) emptyList() else a.questions.indices.filter { !a.isAnswered(it) }
                ReviewDialog(
                    total = a?.questions?.size ?: 0,
                    answered = a?.answeredCount() ?: 0,
                    starred = starredIdx,
                    unanswered = unansweredIdx,
                    onJump = { i ->
                        showFinish = false
                        if (a != null) updateSession(a.copy(currentIndex = i), sessionStore) { session = it }
                    },
                    onFinish = {
                        showFinish = false
                        if (a != null) {
                            val ended = a.copy(finished = true, endedAt = System.currentTimeMillis())
                            session = ended
                            sessionStore.save(ended)
                            responseBytes = ResponseExporter.build(ended)
                            responseSaved = false
                            screen = Screen.DONE
                            status = "آزمون پایان یافت. فایل پاسخ را ذخیره کنید."
                        }
                    },
                    onDismiss = { showFinish = false }
                )
            }
        }
        }

        LaunchedEffect(screen, session?.sessionId, session?.finished) {
            val current = session
            if (screen == Screen.DONE && current != null && current.finished) {
                val expiryAt = (current.endedAt ?: System.currentTimeMillis()) + ((exam?.hoursAfterEnd ?: 1) * 3_600_000L)
                val wait = expiryAt - System.currentTimeMillis()
                if (wait > 0) delay(wait)
                if (System.currentTimeMillis() >= expiryAt) {
                    withContext(Dispatchers.IO) { sessionStore.expire(current.examId, current.studentHash) }
                    status = "داده‌های حساس نشست پس از مهلت نگهداری پاک‌سازی شدند."
                    responseBytes = null
                    session = null
                }
            }
        }
    }

    private fun updateSession(
        updated: ExamSession,
        store: EncryptedSessionStore,
        apply: (ExamSession) -> Unit
    ) {
        apply(updated)
        store.save(updated)
    }
}

@Composable
private fun InfoCard(title: String, detail: String) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(detail, Modifier.fillMaxWidth(), textAlign = TextAlign.Justify)
        }
    }
}

@Composable
private fun QuestionCard(
    number: Int,
    prepared: PreparedQuestion,
    answer: Any?,
    starred: Boolean,
    onToggleStar: () -> Unit,
    onAnswer: (Any?) -> Unit
) {
    val q = prepared.source
    val tick = rememberTick()
    val gold = Color(0xFFFFC107)
    val gap = LocalGap.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(gap * 0.7f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("سؤال $number", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp))
                        .background(if (starred) gold.copy(alpha = 0.22f) else Color.Transparent)
                        .clickable(role = Role.Button) { tick(); onToggleStar() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (starred) "★" else "☆", color = gold, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(6.dp))
                    Text(if (starred) "ستاره‌دار" else "نیاز به مرور", style = MaterialTheme.typography.labelLarge)
                }
            }
            val safeText = (if (q.text.isNotBlank()) q.text else q.html)
                .replace(Regex("<[^>]*>"), " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .trim()
            Text(safeText.ifBlank { "متن سؤال در این نسخه قابل نمایش نیست." }, Modifier.fillMaxWidth(), textAlign = TextAlign.Justify)

            when (q.type) {
                "mcq", "tf" -> {
                    prepared.displayOptions.forEachIndexed { index, option ->
                        Row(
                            Modifier.fillMaxWidth()
                                .glass(RoundedCornerShape(14.dp), selected = answer == index)
                                .selectable(selected = answer == index, onClick = { tick(); onAnswer(index) }, role = Role.RadioButton)
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = answer == index, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(option, modifier = Modifier.weight(1f))
                        }
                    }
                }
                "multi" -> {
                    val selected = (answer as? List<*>)?.filterIsInstance<Int>()?.toSet() ?: emptySet()
                    q.options.forEachIndexed { index, option ->
                        Row(
                            Modifier.fillMaxWidth()
                                .glass(RoundedCornerShape(14.dp), selected = index in selected)
                                .toggleable(
                                    value = index in selected,
                                    onValueChange = { checked ->
                                        val next = if (checked) selected + index else selected - index
                                        tick()
                                        onAnswer(next.sorted())
                                    },
                                    role = Role.Checkbox
                                )
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = index in selected, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Text(option, modifier = Modifier.weight(1f))
                        }
                    }
                }
                "numeric", "fill" -> {
                    OutlinedTextField(
                        value = answer as? String ?: "",
                        onValueChange = { v -> val cur = answer as? String ?: ""; val t = guardTyped(cur, v); onAnswer(if (q.type == "numeric") t.toLatinDigits() else t) },
                        visualTransformation = PersianDigitsTransformation,
                        label = { Text(if (q.type == "numeric") "پاسخ عددی" else "پاسخ") },
                        keyboardOptions = KeyboardOptions(keyboardType = if (q.type == "numeric") KeyboardType.Decimal else KeyboardType.Text),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                "matching" -> {
                    val values = (answer as? List<*>)?.map { it as? String ?: "" }?.toMutableList()
                        ?: MutableList(q.lefts.size) { "" }
                    q.lefts.forEachIndexed { index, left ->
                        var expanded by remember(q.id, index) { mutableStateOf(false) }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(left)
                            Box {
                                OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                                    Text(values.getOrNull(index)?.ifBlank { "انتخاب گزینه" } ?: "انتخاب گزینه")
                                }
                                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                    q.rights.forEach { right ->
                                        DropdownMenuItem(
                                            text = { Text(right) },
                                            onClick = {
                                                val next = values.toMutableList()
                                                while (next.size < q.lefts.size) next.add("")
                                                next[index] = right
                                                onAnswer(next)
                                                expanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                "ordering" -> {
                    val current = (answer as? List<*>)?.mapNotNull { it as? String }?.toMutableList()
                        ?: q.items.toMutableList()
                    current.forEachIndexed { index, item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${index + 1}. $item", modifier = Modifier.weight(1f))
                            OutlinedButton(
                                enabled = index > 0,
                                onClick = {
                                    val next = current.toMutableList()
                                    val swap = next[index - 1]
                                    next[index - 1] = next[index]
                                    next[index] = swap
                                    onAnswer(next)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) { Text("↑") }
                            OutlinedButton(
                                enabled = index < current.lastIndex,
                                onClick = {
                                    val next = current.toMutableList()
                                    val swap = next[index + 1]
                                    next[index + 1] = next[index]
                                    next[index] = swap
                                    onAnswer(next)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) { Text("↓") }
                        }
                    }
                }
                else -> {
                    OutlinedTextField(
                        value = answer as? String ?: "",
                        onValueChange = { v -> onAnswer(guardTyped(answer as? String ?: "", v)) },
                        visualTransformation = PersianDigitsTransformation,
                        label = { Text("پاسخ تشریحی") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(total / 60, total % 60)
}


/** Hides the "paste" action from every text-selection toolbar. */
private class NoPasteTextToolbar(private val base: TextToolbar) : TextToolbar {
    override val status: TextToolbarStatus get() = base.status
    override fun hide() = base.hide()
    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) = base.showMenu(rect, onCopyRequested, null, onCutRequested, onSelectAllRequested)
}

/** Rejects a single edit that inserts a large block of text at once (keyboard clipboard chip, etc.). */
private const val MAX_INSERT_AT_ONCE = 12
private fun guardTyped(old: String, new: String): String =
    if (new.length - old.length > MAX_INSERT_AT_ONCE) old else new

@Composable
private fun GuideCard() {
    val sections = listOf(
        "ورود به آزمون" to "از صفحه اصلی «شروع آزمون» را بزنید و با «انتخاب فایل آزمون»، فایلی را که معلم در اختیارتان گذاشته انتخاب کنید. برنامه خودش تشخیص می‌دهد آزمون با کد ملی باز می‌شود یا با رمز؛ فقط کادر مربوط فعال می‌شود و همان را پر کنید. سپس «باز کردن آزمون» را بزنید. در مرحله بعد، کد ملی خود را برای تأیید هویت وارد کنید، نامی را که نمایش داده می‌شود بررسی کنید و اگر درست بود «تأیید هویت و ادامه» را بزنید.",
        "شروع آزمون" to "پیش از شروع، دستورالعمل معلم و مدت آزمون و تعداد سؤال‌ها را بخوانید. با زدن «شروع آزمون»، شمارش زمان آغاز می‌شود و متوقف نمی‌شود؛ حتی اگر برنامه را ببندید، زمان ادامه پیدا می‌کند.",
        "انجام آزمون" to "سؤال‌ها یکی‌یکی نمایش داده می‌شوند. با «قبلی» و «بعدی» بین آن‌ها جابه‌جا شوید و هر زمان خواستید پاسخ را تغییر دهید. هر پاسخ همان لحظه به‌صورت رمزنگاری‌شده روی گوشی ذخیره می‌شود؛ پس اگر برنامه بسته شد یا گوشی خاموش شد، با ورود دوباره و تأیید هویت می‌توانید ادامه دهید (در صورتی که معلم اجازه داده باشد). زمان باقی‌مانده را در بالای صفحه می‌بینید. با دکمه «نیاز به مرور» می‌توانید سؤال‌های سخت را ستاره‌دار کنید و پیش از پایان از فهرست مرور به آن‌ها برگردید.",
        "پایان آزمون" to "در آخرین سؤال دکمه «پایان آزمون و ثبت پاسخ‌ها» نمایش داده می‌شود. پس از تأیید، پاسخ‌ها ثبت می‌شوند و دیگر قابل تغییر نیستند. اگر زمان تمام شود، آزمون خودکار پایان می‌یابد و پاسخ‌های شما ثبت می‌شود. بعد از پایان، حتماً «ذخیره فایل پاسخ رمزنگاری‌شده» را بزنید و فایل را به معلم تحویل دهید؛ بدون این فایل، پاسخ‌ها به معلم نمی‌رسد.",
        "قوانین آزمون" to "هر آزمون فقط یک بار قابل انجام است و پس از پایان مهلت، اجرای دوباره آن ممکن نیست. گرفتن عکس از صفحه و ضبط آن مسدود است. الصاق (Paste) متن در برنامه غیرفعال است و پاسخ‌ها باید تایپ شوند. همچنین هنگام آزمون، کلیپ‌بورد گوشی پاک می‌شود. فایل پاسخ را تا زمان تحویل به معلم نگه دارید و آن را تغییر ندهید."
    )
    FrostedCard(Modifier.fillMaxWidth()) {
        Text("راهنما", style = MaterialTheme.typography.titleLarge)
        sections.forEach { (title, body) ->
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(body, Modifier.fillMaxWidth(), textAlign = TextAlign.Justify, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
