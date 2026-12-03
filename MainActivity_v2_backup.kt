package com.snakeultimate.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.random.Random

private val BG = Color(0xFF080B18)
private val PANEL = Color(0xFF141B30)
private val NEON = Color(0xFF00F5D4)
private val PURPLE = Color(0xFF9B5DE5)
private val RED = Color(0xFFFF3864)
private val GREEN = Color(0xFF39FF88)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        window.statusBarColor = android.graphics.Color.rgb(8, 11, 24)
        window.navigationBarColor = android.graphics.Color.rgb(8, 11, 24)
        setContent { SnakeApp(getSharedPreferences("snake", MODE_PRIVATE)) }
    }
}

private enum class Screen { MENU, MODES, SETTINGS, GAME }
private enum class Mode(val title: String, val description: String) {
    CLASSIC("Классический", "Обычная змейка. Не врезайся в стены."),
    ENDLESS("Бесконечный", "Проходи сквозь края поля."),
    TIMED("На время", "Набери максимум очков за 60 секунд."),
    SURVIVAL("Выживание", "Избегай препятствий, которые появляются на поле."),
    MAZE("Лабиринт", "Собирай еду среди стен лабиринта."),
    CHALLENGE("Испытания", "Набери 100 очков за 90 секунд.")
}
private enum class Direction { UP, DOWN, LEFT, RIGHT }
private data class Cell(val x: Int, val y: Int)

@Composable
private fun SnakeApp(prefs: android.content.SharedPreferences) {
    var screen by remember { mutableStateOf(Screen.MENU) }
    var mode by remember { mutableStateOf(Mode.CLASSIC) }
    var control by remember { mutableStateOf(prefs.getString("control", "buttons") ?: "buttons") }
    var speed by remember { mutableFloatStateOf(prefs.getFloat("speed", 1f)) }
    var best by remember { mutableIntStateOf(prefs.getInt("best", 0)) }

    val snake = remember { mutableStateListOf(Cell(9, 12), Cell(8, 12), Cell(7, 12)) }
    val obstacles = remember { mutableStateListOf<Cell>() }
    var food by remember { mutableStateOf(Cell(14, 12)) }
    var direction by remember { mutableStateOf(Direction.RIGHT) }
    var score by remember { mutableIntStateOf(0) }
    var seconds by remember { mutableIntStateOf(60) }
    var running by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var won by remember { mutableStateOf(false) }

    val cols = 20
    val rows = 24

    fun makeFood(body: List<Cell>, walls: List<Cell>): Cell {
        repeat(500) {
            val c = Cell(Random.nextInt(cols), Random.nextInt(rows))
            if (c !in body && c !in walls) return c
        }
        return Cell(1, 1)
    }

    fun changeDirection(newDirection: Direction) {
        val opposite = when (direction) {
            Direction.UP -> Direction.DOWN
            Direction.DOWN -> Direction.UP
            Direction.LEFT -> Direction.RIGHT
            Direction.RIGHT -> Direction.LEFT
        }
        if (newDirection != opposite) direction = newDirection
    }

    fun startGame(selected: Mode = mode) {
        mode = selected
        snake.clear()
        snake.addAll(listOf(Cell(9, 12), Cell(8, 12), Cell(7, 12)))
        direction = Direction.RIGHT
        score = 0
        seconds = if (selected == Mode.CHALLENGE) 90 else 60
        paused = false
        gameOver = false
        won = false
        obstacles.clear()

        when (selected) {
            Mode.SURVIVAL -> {
                repeat(12) {
                    val c = Cell(Random.nextInt(cols), Random.nextInt(rows))
                    if (c !in snake) obstacles.add(c)
                }
            }
            Mode.MAZE -> {
                for (x in 3..16 step 4) {
                    for (y in 2..20) {
                        if (y % 5 != 0 && !(x == 7 && y in 10..13)) {
                            obstacles.add(Cell(x, y))
                        }
                    }
                }
            }
            else -> {}
        }
        food = makeFood(snake, obstacles)
        running = true
        screen = Screen.GAME
    }

    fun finishGame(victory: Boolean = false) {
        running = false
        paused = false
        gameOver = true
        won = victory
        if (score > best) {
            best = score
            prefs.edit().putInt("best", best).apply()
        }
    }

    // Движение змейки
    LaunchedEffect(screen, running, paused, speed, mode) {
        while (screen == Screen.GAME && running && !paused && !gameOver) {
            val delayMs = (230 - speed * 170).toLong().coerceAtLeast(60L)
            delay(delayMs)

            var nx = snake.first().x
            var ny = snake.first().y

            when (direction) {
                Direction.UP -> ny--
                Direction.DOWN -> ny++
                Direction.LEFT -> nx--
                Direction.RIGHT -> nx++
            }

            if (mode == Mode.ENDLESS) {
                nx = (nx + cols) % cols
                ny = (ny + rows) % rows
            }

            val next = Cell(nx, ny)
            val hitWall = nx !in 0 until cols || ny !in 0 until rows
            val hitBody = next in snake.dropLast(1)
            val hitObstacle = next in obstacles

            if ((hitWall && mode != Mode.ENDLESS) || hitBody || hitObstacle) {
                finishGame()
                break
            }

            snake.add(0, next)

            if (next == food) {
                score++
                food = makeFood(snake, obstacles)

                if (mode == Mode.SURVIVAL && score % 3 == 0) {
                    repeat(2) {
                        val c = Cell(Random.nextInt(cols), Random.nextInt(rows))
                        if (c !in snake && c != food) obstacles.add(c)
                    }
                }

                if (mode == Mode.CHALLENGE && score >= 100) {
                    finishGame(true)
                    break
                }
            } else {
                snake.removeAt(snake.lastIndex)
            }
        }
    }

    // Таймер для режимов с ограничением времени
    LaunchedEffect(screen, running, paused, mode) {
        if (mode == Mode.TIMED || mode == Mode.CHALLENGE) {
            while (screen == Screen.GAME && running && !paused && !gameOver && seconds > 0) {
                delay(1000)
                seconds--
                if (seconds <= 0) {
                    finishGame(mode == Mode.CHALLENGE && score >= 100)
                    break
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = BG,
            surface = PANEL,
            primary = NEON,
            secondary = PURPLE
        )
    ) {
        Box(
            Modifier.fillMaxSize().background(BG)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            when (screen) {
                Screen.MENU -> {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("SNAKE", fontSize = 43.sp, fontWeight = FontWeight.Black, color = NEON)
                        Text("ULTIMATE", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = PURPLE)
                        Spacer(Modifier.height(24.dp))
                        Text("ТВОЙ РЕКОРД", color = Color.LightGray, fontSize = 14.sp)
                        Text("$best", color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(30.dp))
                        MainButton("ИГРАТЬ", NEON) { startGame(Mode.CLASSIC) }
                        MainButton("ВЫБРАТЬ РЕЖИМ", PURPLE) { screen = Screen.MODES }
                        MainButton("НАСТРОЙКИ", Color(0xFF3478F6)) { screen = Screen.SETTINGS }
                    }
                }

                Screen.MODES -> {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("ВЫБОР РЕЖИМА", color = NEON, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        Mode.entries.forEach { item ->
                            Card(
                                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                colors = CardDefaults.cardColors(containerColor = PANEL)
                            ) {
                                Column(Modifier.padding(13.dp)) {
                                    Text(item.title, color = NEON, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                    Text(item.description, color = Color.LightGray, fontSize = 13.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Button(
                                        onClick = { startGame(item) },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(containerColor = PURPLE)
                                    ) { Text("Играть") }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        MainButton("НАЗАД", Color.DarkGray) { screen = Screen.MENU }
                    }
                }

                Screen.SETTINGS -> {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("НАСТРОЙКИ", color = NEON, fontSize = 29.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(28.dp))
                        Text("УПРАВЛЕНИЕ", color = Color.White, fontSize = 18.sp)
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    control = "buttons"
                                    prefs.edit().putString("control", control).apply()
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (control == "buttons") NEON else PANEL,
                                    contentColor = if (control == "buttons") BG else Color.White
                                )
                            ) { Text("Стрелки") }
                            Button(
                                onClick = {
                                    control = "swipe"
                                    prefs.edit().putString("control", control).apply()
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (control == "swipe") NEON else PANEL,
                                    contentColor = if (control == "swipe") BG else Color.White
                                )
                            ) { Text("Свайпы") }
                        }
                        Spacer(Modifier.height(28.dp))
                        Text("СКОРОСТЬ", color = Color.White, fontSize = 18.sp)
                        Text(
                            when {
                                speed < 0.25f -> "Очень медленно"
                                speed < 0.5f -> "Медленно"
                                speed < 0.75f -> "Средне"
                                speed < 0.9f -> "Быстро"
                                else -> "Очень быстро"
                            },
                            color = NEON,
                            fontSize = 17.sp
                        )
                        Slider(
                            value = speed,
                            onValueChange = {
                                speed = it
                                prefs.edit().putFloat("speed", it).apply()
                            },
                            valueRange = 0f..1f,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Медленно", color = Color.LightGray, fontSize = 12.sp)
                            Text("Быстро", color = Color.LightGray, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(32.dp))
                        MainButton("СОХРАНИТЬ И НАЗАД", NEON) { screen = Screen.MENU }
                    }
                }

                Screen.GAME -> {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = {
                                running = false
                                screen = Screen.MENU
                            }) { Text("← Меню", color = NEON) }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(mode.title, color = Color.White, fontWeight = FontWeight.Bold)
                                Text("Очки: $score", color = NEON, fontSize = 18.sp)
                            }
                            TextButton(onClick = { paused = !paused }) {
                                Text(if (paused) "▶" else "Ⅱ", color = NEON, fontSize = 22.sp)
                            }
                        }

                        if (mode == Mode.TIMED || mode == Mode.CHALLENGE) {
                            Text("Время: $seconds сек.", color = if (seconds <= 10) RED else Color.White)
                        } else if (mode == Mode.CHALLENGE) {
                            Text("Цель: 100 очков", color = PURPLE)
                        }

                        Spacer(Modifier.height(8.dp))

                        Canvas(
                            Modifier.fillMaxWidth().aspectRatio(20f / 24f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0D1424))
                                .then(
                                    if (control == "swipe" && !gameOver && !paused) {
                                        Modifier.pointerInput(Unit) {
                                            var dx = 0f
                                            var dy = 0f
                                            detectDragGestures(
                                                onDragEnd = {
                                                    if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                                                        if (dx > 0) changeDirection(Direction.RIGHT)
                                                        else changeDirection(Direction.LEFT)
                                                    } else {
                                                        if (dy > 0) changeDirection(Direction.DOWN)
                                                        else changeDirection(Direction.UP)
                                                    }
                                                    dx = 0f
                                                    dy = 0f
                                                }
                                            ) { change, drag ->
                                                dx += drag.x
                                                dy += drag.y
                                                change.consume()
                                            }
                                        }
                                    } else Modifier
                                )
                        ) {
                            val cw = size.width / cols
                            val ch = size.height / rows

                            // Сетка
                            for (x in 0..cols) {
                                drawLine(Color(0xFF18263A), Offset(x * cw, 0f), Offset(x * cw, size.height), 1f)
                            }
                            for (y in 0..rows) {
                                drawLine(Color(0xFF18263A), Offset(0f, y * ch), Offset(size.width, y * ch), 1f)
                            }

                            // Неоновые границы
                            drawRoundRect(
                                color = NEON,
                                topLeft = Offset(2f, 2f),
                                size = Size(size.width - 4f, size.height - 4f),
                                cornerRadius = CornerRadius(8f),
                                style = Stroke(width = 5f)
                            )

                            obstacles.forEach {
                                drawRoundRect(
                                    Color(0xFFFF3864),
                                    Offset(it.x * cw + 2f, it.y * ch + 2f),
                                    Size(cw - 4f, ch - 4f),
                                    CornerRadius(5f)
                                )
                            }

                            drawCircle(
                                color = RED,
                                radius = cw * 0.38f,
                                center = Offset((food.x + 0.5f) * cw, (food.y + 0.5f) * ch)
                            )

                            snake.forEachIndexed { index, cell ->
                                drawRoundRect(
                                    color = if (index == 0) Color.White else GREEN,
                                    topLeft = Offset(cell.x * cw + 1.5f, cell.y * ch + 1.5f),
                                    size = Size(cw - 3f, ch - 3f),
                                    cornerRadius = CornerRadius(5f)
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        if (paused || gameOver) {
                            Text(
                                if (gameOver) {
                                    if (won) "ПОБЕДА!" else "ИГРА ОКОНЧЕНА"
                                } else "ПАУЗА",
                                color = if (won) NEON else RED,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (gameOver) {
                                Text("Твой результат: $score", color = Color.White)
                                MainButton("ЕЩЁ РАЗ", NEON) { startGame(mode) }
                                MainButton("В МЕНЮ", PURPLE) {
                                    screen = Screen.MENU
                                    running = false
                                }
                            } else {
                                MainButton("ПРОДОЛЖИТЬ", NEON) { paused = false }
                            }
                        } else if (control == "buttons") {
                            Spacer(Modifier.height(3.dp))
                            DirectionPad(
                                onUp = { changeDirection(Direction.UP) },
                                onDown = { changeDirection(Direction.DOWN) },
                                onLeft = { changeDirection(Direction.LEFT) },
                                onRight = { changeDirection(Direction.RIGHT) }
                            )
                        } else {
                            Text("Смахивай пальцем по полю, чтобы управлять", color = Color.LightGray, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainButton(text: String, color: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(53.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = BG)
    ) {
        Text(text, fontWeight = FontWeight.Black, fontSize = 16.sp)
    }
}

@Composable
private fun DirectionPad(
    onUp: () -> Unit,
    onDown: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        DirectionButton("▲", onUp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DirectionButton("◀", onLeft)
            DirectionButton("▼", onDown)
            DirectionButton("▶", onRight)
        }
    }
}

@Composable
private fun DirectionButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.size(62.dp).padding(3.dp),
        shape = RoundedCornerShape(13.dp),
        colors = ButtonDefaults.buttonColors(containerColor = PANEL, contentColor = NEON),
        contentPadding = PaddingValues(0.dp)
    ) {
        Text(label, fontSize = 23.sp, fontWeight = FontWeight.Bold)
    }
}
