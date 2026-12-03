package com.snakeultimate.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlin.random.Random

private val Background = Color(0xFF080D18)
private val Panel = Color(0xFF111C2E)
private val Green = Color(0xFF35F59B)
private val Muted = Color(0xFF8A9BB5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(8, 13, 24)
        window.navigationBarColor = android.graphics.Color.rgb(8, 13, 24)

        setContent {
            MaterialTheme {
                SnakeApp()
            }
        }
    }
}

enum class Screen {
    MENU, GAME, MODES, RECORDS, SETTINGS
}

enum class Direction {
    UP, DOWN, LEFT, RIGHT
}

data class Cell(val x: Int, val y: Int)

@Composable
fun SnakeApp() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("snake_data", 0)
    }

    var screen by remember { mutableStateOf(Screen.MENU) }
    var mode by remember { mutableStateOf("Классический") }
    var best by remember { mutableIntStateOf(prefs.getInt("best", 0)) }
    var sound by remember { mutableStateOf(prefs.getBoolean("sound", true)) }
    var speed by remember { mutableIntStateOf(150) }

    var snake by remember {
        mutableStateOf(listOf(Cell(8, 10), Cell(7, 10), Cell(6, 10)))
    }
    var food by remember { mutableStateOf(Cell(13, 10)) }
    var direction by remember { mutableStateOf(Direction.RIGHT) }
    var nextDirection by remember { mutableStateOf(Direction.RIGHT) }
    var score by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }

    fun newFood(body: List<Cell>): Cell {
        var result: Cell
        do {
            result = Cell(Random.nextInt(0, 20), Random.nextInt(0, 20))
        } while (result in body)
        return result
    }

    fun startGame() {
        snake = listOf(Cell(8, 10), Cell(7, 10), Cell(6, 10))
        direction = Direction.RIGHT
        nextDirection = Direction.RIGHT
        food = Cell(13, 10)
        score = 0
        paused = false
        gameOver = false
        running = true
        screen = Screen.GAME
    }

    fun turn(d: Direction) {
        val opposite = when (direction) {
            Direction.UP -> Direction.DOWN
            Direction.DOWN -> Direction.UP
            Direction.LEFT -> Direction.RIGHT
            Direction.RIGHT -> Direction.LEFT
        }
        if (d != opposite) nextDirection = d
    }

    LaunchedEffect(running, paused, screen, speed, mode) {
        while (running && !paused && screen == Screen.GAME) {
            delay(speed.toLong())

            direction = nextDirection
            val head = snake.first()

            val newHead = when (direction) {
                Direction.UP -> Cell(head.x, head.y - 1)
                Direction.DOWN -> Cell(head.x, head.y + 1)
                Direction.LEFT -> Cell(head.x - 1, head.y)
                Direction.RIGHT -> Cell(head.x + 1, head.y)
            }

            val endless = mode == "Бесконечный"
            val movedHead = if (endless) {
                Cell((newHead.x + 20) % 20, (newHead.y + 20) % 20)
            } else newHead

            val eating = movedHead == food
            val collisionBody = if (eating) snake else snake.dropLast(1)
            val hitWall = !endless &&
                (newHead.x !in 0..19 || newHead.y !in 0..19)

            if (hitWall || movedHead in collisionBody) {
                running = false
                gameOver = true
                if (score > best) {
                    best = score
                    prefs.edit().putInt("best", best).apply()
                }
            } else {
                snake = listOf(movedHead) +
                    if (eating) snake else snake.dropLast(1)

                if (eating) {
                    score += 10
                    food = newFood(snake)
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
    ) {
        when (screen) {
            Screen.MENU -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("SNAKE", color = Green, fontSize = 48.sp,
                        fontWeight = FontWeight.Black)
                    Text("ULTIMATE", color = Color.White,
                        fontSize = 22.sp, fontWeight = FontWeight.Bold)

                    Spacer(Modifier.height(12.dp))
                    Text("NEON EDITION", color = Muted, letterSpacing = 4.sp)

                    Spacer(Modifier.height(45.dp))

                    Text("РЕКОРД: $best", color = Green, fontSize = 18.sp)

                    Spacer(Modifier.height(25.dp))

                    GameButton("ИГРАТЬ") { startGame() }
                    GameButton("ВЫБОР РЕЖИМА") { screen = Screen.MODES }
                    GameButton("РЕКОРДЫ") { screen = Screen.RECORDS }
                    GameButton("НАСТРОЙКИ") { screen = Screen.SETTINGS }

                    Spacer(Modifier.height(20.dp))
                    Text("SNAKE ULTIMATE • v1.0",
                        color = Muted, fontSize = 11.sp)
                }
            }

            Screen.MODES -> {
                Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("ВЫБОР РЕЖИМА", color = Green, fontSize = 28.sp,
                        fontWeight = FontWeight.Bold)

                    Spacer(Modifier.height(25.dp))

                    listOf("Классический", "Бесконечный",
                        "На время", "Выживание", "Лабиринт",
                        "Испытания").forEach {
                        GameButton(
                            if (mode == it) "✓  $it" else it
                        ) { mode = it }
                    }

                    Spacer(Modifier.height(20.dp))
                    GameButton("НАЗАД") { screen = Screen.MENU }
                }
            }

            Screen.RECORDS -> {
                Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("РЕКОРДЫ", color = Green, fontSize = 32.sp)
                    Spacer(Modifier.height(30.dp))
                    Text("Лучший результат", color = Muted)
                    Text("$best", color = Green, fontSize = 52.sp,
                        fontWeight = FontWeight.Bold)
                    GameButton("НАЗАД") { screen = Screen.MENU }
                }
            }

            Screen.SETTINGS -> {
                Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("НАСТРОЙКИ", color = Green, fontSize = 30.sp)
                    Spacer(Modifier.height(30.dp))

                    Text("Скорость: ${if (speed == 150) "Обычная" else if (speed == 100) "Быстрая" else "Медленная"}",
                        color = Color.White)
                    Row {
                        GameButton("МЕДЛЕННО") { speed = 220 }
                        GameButton("НОРМА") { speed = 150 }
                    }
                    GameButton("БЫСТРО") { speed = 100 }

                    Spacer(Modifier.height(15.dp))
                    GameButton("ЗВУК: ${if (sound) "ВКЛ" else "ВЫКЛ"}") {
                        sound = !sound
                        prefs.edit().putBoolean("sound", sound).apply()
                    }
                    GameButton("НАЗАД") { screen = Screen.MENU }
                }
            }

            Screen.GAME -> {
                Column(
                    Modifier.fillMaxSize().padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("SCORE", color = Muted, fontSize = 12.sp)
                            Text("$score", color = Green, fontSize = 28.sp,
                                fontWeight = FontWeight.Bold)
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(mode, color = Color.White, fontSize = 13.sp)
                            Text("BEST: $best", color = Muted)
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                var dx = 0f
                                var dy = 0f
                                detectDragGestures(
                                    onDragEnd = {
                                        if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                                            turn(if (dx > 0) Direction.RIGHT else Direction.LEFT)
                                        } else {
                                            turn(if (dy > 0) Direction.DOWN else Direction.UP)
                                        }
                                        dx = 0f
                                        dy = 0f
                                    }
                                ) { change, drag ->
                                    change.consume()
                                    dx += drag.x
                                    dy += drag.y
                                }
                            }
                    ) {
                        Canvas(
                            Modifier.fillMaxSize().background(Color(0xFF0D1725))
                        ) {
                            val cell = minOf(size.width, size.height) / 20f
                            val ox = (size.width - cell * 20) / 2
                            val oy = (size.height - cell * 20) / 2

                            for (i in 0..20) {
                                drawLine(
                                    Color(0xFF1A2A3B),
                                    Offset(ox + i * cell, oy),
                                    Offset(ox + i * cell, oy + cell * 20),
                                    1f
                                )
                                drawLine(
                                    Color(0xFF1A2A3B),
                                    Offset(ox, oy + i * cell),
                                    Offset(ox + cell * 20, oy + i * cell),
                                    1f
                                )
                            }

                            drawCircle(
                                Color(0xFFFF526B),
                                cell * 0.38f,
                                Offset(
                                    ox + (food.x + 0.5f) * cell,
                                    oy + (food.y + 0.5f) * cell
                                )
                            )

                            snake.reversed().forEachIndexed { index, part ->
                                val color = if (index == snake.size - 1)
                                    Color(0xFF8BFFC3) else Green

                                drawRoundRect(
                                    color,
                                    Offset(
                                        ox + part.x * cell + 1,
                                        oy + part.y * cell + 1
                                    ),
                                    androidx.compose.ui.geometry.Size(
                                        cell - 2, cell - 2
                                    ),
                                    androidx.compose.ui.geometry.CornerRadius(cell * 0.25f)
                                )
                            }
                        }

                        if (paused || gameOver) {
                            Column(
                                Modifier.align(Alignment.Center)
                                    .background(Color(0xEE101B2D),
                                        RoundedCornerShape(20.dp))
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    if (gameOver) "ИГРА ОКОНЧЕНА" else "ПАУЗА",
                                    color = Green, fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("Очки: $score", color = Color.White)
                                GameButton(
                                    if (gameOver) "ЕЩЁ РАЗ" else "ПРОДОЛЖИТЬ"
                                ) {
                                    if (gameOver) startGame()
                                    else paused = false
                                }
                                GameButton("В МЕНЮ") {
                                    running = false
                                    screen = Screen.MENU
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    DirectionPad(
                        onDirection = { turn(it) }
                    )

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GameButton("ПАУЗА") {
                            if (!gameOver) paused = !paused
                        }
                        GameButton("ВЫХОД") {
                            running = false
                            screen = Screen.MENU
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GameButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .padding(vertical = 5.dp)
            .fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
            containerColor = Panel,
            contentColor = Green
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Text(text, fontWeight = FontWeight.Bold,
            fontSize = 14.sp, modifier = Modifier.padding(5.dp))
    }
}

@Composable
fun DirectionPad(onDirection: (Direction) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        DirectionButton("▲") { onDirection(Direction.UP) }
        Row {
            DirectionButton("◀") { onDirection(Direction.LEFT) }
            Spacer(Modifier.width(45.dp))
            DirectionButton("▶") { onDirection(Direction.RIGHT) }
        }
        DirectionButton("▼") { onDirection(Direction.DOWN) }
    }
}

@Composable
fun DirectionButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.padding(3.dp).size(55.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Panel,
            contentColor = Green
        ),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(0.dp)
    ) {
        Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}
