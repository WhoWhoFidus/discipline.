package com.discipline.app

import android.os.Bundle
import android.os.Build
import android.speech.tts.TextToSpeech
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.discipline.app.vision.CameraPoseView
import com.discipline.app.vision.ExerciseFeedback
import android.content.Intent
import androidx.appcompat.app.AppCompatActivity
import com.airbnb.lottie.LottieAnimationView
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import android.animation.Animator
import android.os.Handler
import android.os.Looper

private val Bg = Color(0xFF0D0F12)
private val SurfaceDark = Color(0xFF181C21)
private val SurfaceLight = Color(0xFF222830)
private val Accent = Color(0xFFC7F36B)
private val Muted = Color(0xFF9AA3AD)
private val White = Color(0xFFF4F6F8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DisciplineTheme {
                val nav = rememberNavController()
                var selectedExercise by remember { mutableStateOf("Приседания") }
                NavHost(navController = nav, startDestination = "home") {
                    composable("home") { HomeScreen(nav) }
                    composable("exercises") { ExerciseScreen(nav) { selectedExercise = it; nav.navigate("setup") } }
                    composable("setup") { SetupScreen(nav, selectedExercise) }
                    composable("workout") { WorkoutScreen(nav, selectedExercise) }
                    composable("results/{reps}/{angle}/{good}/{bad}/{score}") { entry ->
                        val reps = entry.arguments?.getString("reps")?.toIntOrNull() ?: 0
                        val angle = entry.arguments?.getString("angle")?.toIntOrNull()
                        val good = entry.arguments?.getString("good")?.toIntOrNull() ?: 0
                        val bad = entry.arguments?.getString("bad")?.toIntOrNull() ?: 0
                        val score = entry.arguments?.getString("score")?.toIntOrNull() ?: 0
                        ResultsScreen(nav, selectedExercise, reps, angle, good, bad, score)
                    }
                    composable("profile") { ProfileScreen(nav) }
                    composable("subscription") { SubscriptionScreen(nav) }
                }
            }
        }
    }
}

class SplashActivity : AppCompatActivity() {

    private var isNavigated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // 1. Устанавливаем совместимый SplashScreen ДО super.onCreate()
        val splashScreen = installSplashScreen()

        // 2. Сразу удаляем системный экран, чтобы показать Lottie
        splashScreen.setOnExitAnimationListener { splashView ->
            splashView.remove()
        }

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val lottieView = findViewById<LottieAnimationView>(R.id.lottie_view)

        // 3. Слушаем окончание анимации
        lottieView.addAnimatorListener(object : Animator.AnimatorListener {
            override fun onAnimationStart(animation: Animator) {}
            override fun onAnimationCancel(animation: Animator) {}
            override fun onAnimationRepeat(animation: Animator) {}

            override fun onAnimationEnd(animation: Animator) {
                goToMain()
            }
        })

        // 4. Запускаем анимацию вручную (в XML лучше убрать autoPlay="true")
        lottieView.playAnimation()

        // 5. Страховка: если анимация не завершится, всё равно перейдём через 4 секунды
        Handler(Looper.getMainLooper()).postDelayed({
            goToMain()
        }, 4000)
    }

    private fun goToMain() {
        if (isNavigated) return
        isNavigated = true

        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}

@Composable
private fun DisciplineTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color(0xFF171B12),
            background = Bg,
            surface = SurfaceDark,
            onSurface = White,
            onBackground = White
        ),
        content = content
    )
}

@Composable
private fun AppFrame(
    title: String,
    nav: NavHostController,
    showBack: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Scaffold(
        containerColor = Bg,
        topBar = {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showBack) {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Назад", tint = White)
                    }
                }
                Text(title, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = White)
                Spacer(Modifier.weight(1f))
                if (!showBack) {
                    IconButton(onClick = { nav.navigate("profile") }) {
                        Icon(Icons.Default.Person, contentDescription = "Профиль", tint = Muted)
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark, contentColor = White) {
                NavigationBarItem(
                    selected = false,
                    onClick = { nav.navigate("home") { launchSingleTop = true } },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Главная") },
                    label = { Text("Главная") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = { nav.navigate("exercises") { launchSingleTop = true } },
                    icon = { Icon(Icons.Default.FitnessCenter, contentDescription = "Тренировка") },
                    label = { Text("Тренировка") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = { nav.navigate("profile") { launchSingleTop = true } },
                    icon = { Icon(Icons.Default.Person, contentDescription = "Профиль") },
                    label = { Text("Профиль") }
                )
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
            content = content
        )
    }
}

@Composable
private fun HomeScreen(nav: NavHostController) {
    AppFrame("DISCIPLINE", nav) {
        Spacer(Modifier.height(8.dp))
        Text("Тренируйся правильно.", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = White)
        Text("Твой AI-тренер всегда рядом", color = Muted, fontSize = 15.sp)
        Spacer(Modifier.height(24.dp))
        Card(
            colors = CardDefaults.cardColors(containerColor = SurfaceLight),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(20.dp)) {
                Text("ТВОЯ ЦЕЛЬ", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Сильнее с каждой тренировкой", color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Следи за техникой, а не только за количеством повторений.", color = Muted)
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = { nav.navigate("exercises") },
                    colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Начать тренировку", fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(24.dp))
        SectionTitle("Быстрый старт")
        Spacer(Modifier.height(12.dp))
        ExerciseTile("Приседания", "Ноги и ягодицы", "Начальный уровень") { nav.navigate("exercises") }
        ExerciseTile("Отжимания", "Грудь, плечи и руки", "Начальный уровень") { nav.navigate("exercises") }
        ExerciseTile("Выпады", "Баланс и ноги", "Начальный уровень") { nav.navigate("exercises") }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = { nav.navigate("subscription") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) { Text("Условия подписки · 300 ₽/мес", color = Accent) }
    }
}

@Composable
private fun ExerciseScreen(nav: NavHostController, onSelect: (String) -> Unit) {
    AppFrame("Выбор упражнения", nav, showBack = true) {
        Text("Выбери упражнение для тренировки", color = Muted)
        Spacer(Modifier.height(18.dp))
        ExerciseTile("Приседания", "Контроль глубины и положения коленей", "3 подхода · базовое") { onSelect("Приседания") }
        ExerciseTile("Отжимания", "Контроль положения корпуса и амплитуды", "3 подхода · базовое") { onSelect("Отжимания") }
        ExerciseTile("Выпады", "Контроль баланса и положения ног", "3 подхода · базовое") { onSelect("Выпады") }
        Spacer(Modifier.height(12.dp))
        Text("AI-анализ будет доступен после настройки положения камеры.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun SetupScreen(nav: NavHostController, exercise: String) {
    AppFrame("Подготовка", nav, showBack = true) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(8.dp))
            Text(exercise, color = Accent, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            Card(colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Accent, modifier = Modifier.size(52.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Настройка камеры", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (exercise.contains("отжим", ignoreCase = true))
                            "Поставь телефон сбоку от себя. В кадре должны быть видны плечо, локоть, запястье и верхняя часть корпуса. Ноги могут частично перекрываться телом."
                        else
                            "Поставь телефон на устойчивую поверхность. В кадре должно полностью помещаться тело — от головы до стоп.",
                        color = Muted, textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .background(Bg, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.AccessibilityNew, contentDescription = null, tint = Muted, modifier = Modifier.size(72.dp))
                            Text("Область позиционирования", color = Muted, fontSize = 12.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            if (exercise.contains("отжим", ignoreCase = true)) {
                InfoRow("1", "Поставь смартфон сбоку от себя")
                InfoRow("2", "Покажи камере хотя бы одну руку целиком")
                InfoRow("3", "Обеспечь хорошее освещение")
            } else {
                InfoRow("1", "Поставь смартфон напротив себя")
                InfoRow("2", "Обеспечь хорошее освещение")
                InfoRow("3", "Не обрезай руки и ноги кадром")
            }
            Spacer(Modifier.height(12.dp))
        }

        Button(
            onClick = { nav.navigate("workout") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Продолжить", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun WorkoutScreen(nav: NavHostController, exercise: String) {
    var feedback by remember { mutableStateOf(ExerciseFeedback(0, null, "Ожидаем обнаружения тела", false)) }
    var running by remember { mutableStateOf(true) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember { TextToSpeech(context) { status -> if (status == TextToSpeech.SUCCESS) ttsReady = true } }
    var voiceEnabled by remember { mutableStateOf(true) }
    DisposableEffect(tts) { onDispose { tts.stop(); tts.shutdown() } }
    LaunchedEffect(feedback.repCompleted, feedback.message, running, voiceEnabled, ttsReady) {
        if (running && voiceEnabled && ttsReady) {
            tts.language = Locale("ru", "RU")
            if (feedback.repCompleted) tts.speak(feedback.issue ?: "Повтор засчитан", TextToSpeech.QUEUE_FLUSH, null, "rep_feedback")
        }
    }
    AppFrame("Тренировка", nav, showBack = true) {
        Text(exercise, color = Accent, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("MediaPipe · анализ позы на устройстве", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        Box {
            CameraPoseView(
                exercise = exercise,
                isActive = running,
                onFeedback = { feedback = it },
                modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f)
            )
            if (!running) {
                Surface(
                    color = Color(0xCC101418),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) { Text("Тренировка на паузе", color = White, modifier = Modifier.padding(12.dp)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Повторы", feedback.repetitions.toString(), Modifier.weight(1f))
            StatCard("Оценка техники", if (feedback.repetitions > 0) "${feedback.techniqueScore}/100" else "—", Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Правильные", feedback.goodRepetitions.toString(), Modifier.weight(1f))
            StatCard("С ошибками", feedback.badRepetitions.toString(), Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Голосовые подсказки", color = Muted, modifier = Modifier.weight(1f))
            Switch(checked = voiceEnabled, onCheckedChange = { voiceEnabled = it })
        }
        Spacer(Modifier.height(8.dp))
        Card(colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(14.dp)) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (feedback.personDetected) Icons.Default.CheckCircle else Icons.Default.PersonSearch,
                    contentDescription = null,
                    tint = if (feedback.personDetected) Accent else Muted
                )
                Spacer(Modifier.width(10.dp))
                Text(feedback.message, color = White, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { running = !running }, modifier = Modifier.weight(1f)) {
                Text(if (running) "Пауза" else "Продолжить")
            }
            Button(
                onClick = {
                    val prefs = context.getSharedPreferences("discipline_history", android.content.Context.MODE_PRIVATE)
                    val sessions = prefs.getInt("sessions", 0) + 1
                    prefs.edit().putInt("sessions", sessions)
                        .putInt("total_reps", prefs.getInt("total_reps", 0) + feedback.repetitions)
                        .putInt("last_score", feedback.techniqueScore).putString("last_exercise", exercise).apply()
                    nav.navigate("results/${feedback.repetitions}/${feedback.jointAngle ?: -1}/${feedback.goodRepetitions}/${feedback.badRepetitions}/${feedback.techniqueScore}")
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black)
            ) { Text("Завершить") }
        }
        Text("Подсчёт основан на углах суставов и является прототипом: точность зависит от ракурса, освещения и видимости конечностей.", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
    }
}

@Composable
private fun ResultsScreen(nav: NavHostController, exercise: String, repetitions: Int, lastAngle: Int?, good: Int, bad: Int, score: Int) {
    AppFrame("Результаты", nav, showBack = true) {
        Spacer(Modifier.height(12.dp))
        Text("Тренировка завершена!", fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text(exercise, color = Accent)
        Spacer(Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard("Повторения", repetitions.toString(), Modifier.weight(1f))
            StatCard("Оценка техники", if (repetitions > 0) "$score/100" else "—", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Card(colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(18.dp)) {
                Text("Анализ AI", color = Accent, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Правильные повторения: $good", color = White)
                Text("Повторения с замечаниями: $bad", color = White)
                Spacer(Modifier.height(8.dp))
                Text(when { repetitions == 0 -> "Попробуй расположить камеру так, чтобы были видны суставы."; score >= 85 -> "Отличная работа! Сохраняй контролируемую амплитуду."; score >= 70 -> "Хорошее начало. Обрати внимание на амплитуду движений."; else -> "Есть над чем поработать: выполняй движения медленнее и следи за полной амплитудой." }, color = Muted)
                Spacer(Modifier.height(8.dp))
                Text("Оценка рассчитывается по амплитуде движения на основе углов суставов. Это ориентировочная подсказка, а не медицинское заключение.", color = Muted, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = { nav.navigate("home") { popUpTo("home") { inclusive = true } } },
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Color.Black)
        ) { Text("На главную") }
    }
}

@Composable
private fun ProfileScreen(nav: NavHostController) {
    AppFrame("Профиль", nav, showBack = true) {
        Spacer(Modifier.height(10.dp))
        Box(Modifier.size(76.dp).background(SurfaceLight, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Person, contentDescription = null, tint = Accent, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text("Спортсмен Discipline", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Личный кабинет", color = Muted)
        Spacer(Modifier.height(24.dp))
        val history = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("discipline_history", android.content.Context.MODE_PRIVATE)
        InfoRow("${history.getInt("sessions", 0)}", "Завершённых тренировок")
        InfoRow("${history.getInt("total_reps", 0)}", "Всего повторений")
        InfoRow("${history.getInt("last_score", 0)}", "Оценка последней тренировки")
        InfoRow("✓", "Настройки приложения")
        Spacer(Modifier.height(20.dp))
        Button(onClick = { nav.navigate("subscription") }, modifier = Modifier.fillMaxWidth()) {
            Text("Управление подпиской")
        }
    }
}

@Composable
private fun SubscriptionScreen(nav: NavHostController) {
    AppFrame("Подписка", nav, showBack = true) {
        Spacer(Modifier.height(12.dp))
        Text("Больше возможностей", fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text("Открой полный потенциал AI-тренера", color = Muted)
        Spacer(Modifier.height(20.dp))
        Card(colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text("DISCIPLINE PRO", color = Accent, fontWeight = FontWeight.Bold)
                Text("300 ₽", fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text("в месяц", color = Muted)
                Spacer(Modifier.height(16.dp))
                listOf("Все доступные упражнения", "Голосовая коррекция техники", "Подсчёт правильных повторений", "История и анализ тренировок").forEach {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(it, color = White)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("В концепции предусмотрен бесплатный пробный период. Реальная оплата через Google Play Billing будет подключена отдельным этапом.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        Button(onClick = { nav.popBackStack() }, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            Text("Понятно")
        }
    }
}

@Composable
private fun ExerciseTile(title: String, description: String, tag: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(SurfaceLight, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.FitnessCenter, contentDescription = null, tint = Accent)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(description, color = Muted, fontSize = 12.sp)
                Text(tag, color = Accent, fontSize = 11.sp)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Muted)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = White)
}

@Composable
private fun InfoRow(number: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).background(SurfaceLight, CircleShape), contentAlignment = Alignment.Center) {
            Text(number, color = Accent, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Text(text, color = White)
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = SurfaceLight), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(label, color = Muted, fontSize = 12.sp)
            Text(value, color = White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        }
    }
}
