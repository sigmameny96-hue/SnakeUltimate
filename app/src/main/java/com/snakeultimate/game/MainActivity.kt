package com.snakeultimate.game

import android.os.Bundle
import android.content.pm.ActivityInfo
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.random.Random
import kotlin.math.abs

private val BG = Color(0xFF080B18)
private val PANEL = Color(0xFF141B30)
private val NEON = Color(0xFF00F5D4)
private val PURPLE = Color(0xFF9B5DE5)
private val RED = Color(0xFFFF3864)
private val GREEN = Color(0xFF39FF88)
private val GOLD = Color(0xFFFFD700)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        window.statusBarColor = android.graphics.Color.rgb(8, 11, 24)
        window.navigationBarColor = android.graphics.Color.rgb(8, 11, 24)
        setContent {
            SnakeApp(getSharedPreferences("snake", MODE_PRIVATE))
        }
    }
}

private enum class Screen { MENU, MODES, SETTINGS, GAME, SHOP, STATS }
private enum class Direction { UP, DOWN, LEFT, RIGHT }

private enum class Mode(val title: String, val description: String) {
    CLASSIC("Классический", "Обычная змейка без бонусов и монет."),
    ARCADE("Новый режим", "Монеты, комбо, бонусы и магазин.")
}

private data class Cell(val x: Int, val y: Int)

private data class Skin(
    val name: String,
    val color: Color,
    val price: Int,
    val pattern: Int
)

private val skins = listOf(
    Skin("Неоновый", GREEN, 0, 0),
    Skin("Голубой", Color(0xFF00BFFF), 100, 1),
    Skin("Фиолетовый", PURPLE, 150, 2),
    Skin("Огненный", Color(0xFFFF6B35), 200, 3),
    Skin("Золотой", GOLD, 300, 4),
    Skin("Розовый", Color(0xFFFF4FA3), 400, 5),
    Skin("Ледяной", Color(0xFFB8F3FF), 500, 6)
)

@Composable
private fun SnakeApp(prefs: android.content.SharedPreferences) {
    var screen by remember { mutableStateOf(Screen.MENU) }
    var mode by remember { mutableStateOf(Mode.CLASSIC) }

    var control by remember {
        mutableStateOf(prefs.getString("control", "buttons") ?: "buttons")
    }
    var speed by remember {
        mutableFloatStateOf(prefs.getFloat("speed", 0.5f))
    }

    var best by remember { mutableIntStateOf(prefs.getInt("best", 0)) }
    var coins by remember { mutableIntStateOf(prefs.getInt("coins", 0)) }
    var totalGames by remember { mutableIntStateOf(prefs.getInt("games", 0)) }
    var totalFood by remember { mutableIntStateOf(prefs.getInt("food", 0)) }
    var selectedSkin by remember {
        mutableIntStateOf(prefs.getInt("skin", 0).coerceIn(0, skins.lastIndex))
    }

    val ownedSkins = remember {
        mutableStateListOf<Int>().apply {
            addAll(
                prefs.getStringSet("owned", setOf("0"))!!
                    .mapNotNull { it.toIntOrNull() }
            )
            if (0 !in this) add(0)
        }
    }

    val snake = remember { mutableStateListOf<Cell>() }
    val obstacles = remember { mutableStateListOf<Cell>() }

    var food by remember { mutableStateOf(Cell(14, 14)) }
    var goldenFood by remember { mutableStateOf<Cell?>(null) }
    var shieldItem by remember { mutableStateOf<Cell?>(null) }
    var slowItem by remember { mutableStateOf<Cell?>(null) }

    var direction by remember { mutableStateOf(Direction.RIGHT) }
    var score by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var shield by remember { mutableIntStateOf(0) }
    var slowTicks by remember { mutableIntStateOf(0) }
    var combo by remember { mutableIntStateOf(0) }
    var comboTicks by remember { mutableIntStateOf(0) }
    var level by remember { mutableIntStateOf(1) }
    var tickCount by remember { mutableIntStateOf(0) }

    val cols = 20
    val rows = 28
    val arcade = mode == Mode.ARCADE
    val skin = if (arcade) skins[selectedSkin.coerceIn(0, skins.lastIndex)] else skins[0]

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

    fun addCoins(amount: Int) {
        if (!arcade) return
        coins += amount
        prefs.edit().putInt("coins", coins).apply()
    }

    fun startGame(selected: Mode = mode) {
        mode = selected
        snake.clear()
        snake.addAll(
            listOf(Cell(9, 14), Cell(8, 14), Cell(7, 14))
        )
        direction = Direction.RIGHT
        score = 0
        paused = false
        gameOver = false
        running = true
        shield = 0
        slowTicks = 0
        combo = 0
        comboTicks = 0
        level = 1
        tickCount = 0
        goldenFood = null
        shieldItem = null
        slowItem = null
        obstacles.clear()
        food = makeFood(snake, obstacles)

        totalGames++
        prefs.edit().putInt("games", totalGames).apply()
        screen = Screen.GAME
    }

    fun finishGame() {
        running = false
        paused = false
        gameOver = true

        if (score > best) {
            best = score
            prefs.edit().putInt("best", best).apply()
        }

        if (arcade) {
            addCoins((score / 2).coerceAtLeast(1))
        }
    }

    LaunchedEffect(screen, running, paused, speed, mode) {
        while (screen == Screen.GAME && running && !paused && !gameOver) {
            val baseDelay = 260f - speed * 190f
            val levelBonus = (level - 1) * 5
            val slowBonus = if (slowTicks > 0) 100 else 0
            val delayMs = (baseDelay - levelBonus + slowBonus)
                .toLong().coerceIn(65L, 450L)

            delay(delayMs)

            if (slowTicks > 0) slowTicks--
            if (comboTicks > 0) {
                comboTicks--
                if (comboTicks == 0) combo = 0
            }

            tickCount++

            var nx = snake.first().x
            var ny = snake.first().y

            when (direction) {
                Direction.UP -> ny--
                Direction.DOWN -> ny++
                Direction.LEFT -> nx--
                Direction.RIGHT -> nx++
            }

            val hitWall = nx !in 0 until cols || ny !in 0 until rows
            val next = Cell(nx, ny)
            val hitBody = next in snake.dropLast(1)
            val hitObstacle = next in obstacles

            if (hitWall || hitBody || hitObstacle) {
                if (arcade && shield > 0) {
                    shield--
                    if (hitWall) {
                        nx = nx.coerceIn(0, cols - 1)
                        ny = ny.coerceIn(0, rows - 1)
                    } else {
                        direction = when (direction) {
                            Direction.UP -> Direction.DOWN
                            Direction.DOWN -> Direction.UP
                            Direction.LEFT -> Direction.RIGHT
                            Direction.RIGHT -> Direction.LEFT
                        }
                        continue
                    }
                } else {
                    finishGame()
                    break
                }
            }

            val head = Cell(nx, ny)
            snake.add(0, head)
            var ate = false

            if (head == food) {
                ate = true
                score++
                level = score / 5 + 1

                totalFood++
                prefs.edit().putInt("food", totalFood).apply()

                if (arcade) {
                    combo = if (comboTicks > 0) combo + 1 else 1
                    comboTicks = 12
                    val points = (1 + combo / 3).coerceAtMost(5)
                    score += points - 1
                    level = score / 5 + 1
                    addCoins(1 + if (combo >= 3) 1 else 0)
                }

                food = makeFood(snake, obstacles)
            }

            if (arcade && head == goldenFood) {
                ate = true
                score += 5
                addCoins(10)
                goldenFood = null
                level = score / 5 + 1
            }

            if (arcade && head == shieldItem) {
                ate = true
                shield = (shield + 1).coerceAtMost(3)
                shieldItem = null
                addCoins(2)
            }

            if (arcade && head == slowItem) {
                ate = true
                slowTicks = 30
                slowItem = null
                addCoins(2)
            }

            if (!ate) snake.removeAt(snake.lastIndex)

            if (arcade) {
                if (tickCount % 35 == 0 && goldenFood == null) {
                    goldenFood = makeFood(snake, obstacles)
                }
                if (tickCount % 55 == 0 && shieldItem == null) {
                    shieldItem = makeFood(snake, obstacles)
                }
                if (tickCount % 75 == 0 && slowItem == null) {
                    slowItem = makeFood(snake, obstacles)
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
            Modifier
                .fillMaxSize()
                .background(BG)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            when (screen) {
                Screen.MENU -> {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "SNAKE",
                            fontSize = 43.sp,
                            fontWeight = FontWeight.Black,
                            color = NEON
                        )
                        Text(
                            "ULTIMATE 3.1",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = PURPLE
                        )

                        Spacer(Modifier.height(15.dp))
                        Text("РЕКОРД", color = Color.LightGray)
                        Text(
                            "$best",
                            color = GOLD,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (mode == Mode.ARCADE) {
                            Text("🪙 $coins монет", color = GOLD, fontSize = 17.sp)
                        }

                        Spacer(Modifier.height(20.dp))
                        MainButton("ИГРАТЬ", NEON) {
                            startGame(mode)
                        }
                        MainButton("ВЫБРАТЬ РЕЖИМ", PURPLE) {
                            screen = Screen.MODES
                        }
                        if (mode == Mode.ARCADE) {
                            MainButton("МАГАЗИН СКИНОВ", GOLD) {
                                screen = Screen.SHOP
                            }
                        }
                        MainButton("СТАТИСТИКА", Color(0xFF3478F6)) {
                            screen = Screen.STATS
                        }
                        MainButton("НАСТРОЙКИ", Color(0xFF53657A)) {
                            screen = Screen.SETTINGS
                        }
                    }
                }

                Screen.MODES -> {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "ВЫБОР РЕЖИМА",
                            color = NEON,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(12.dp))

                        Mode.entries.forEach { item ->
                            Card(
                                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = PANEL
                                )
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Text(
                                        item.title,
                                        color = NEON,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        item.description,
                                        color = Color.LightGray,
                                        fontSize = 13.sp
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Button(
                                        onClick = {
                                            mode = item
                                            screen = Screen.MENU
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = PURPLE
                                        )
                                    ) {
                                        Text("ВЫБРАТЬ")
                                    }
                                }
                            }
                        }

                        MainButton("НАЗАД", Color.DarkGray) {
                            screen = Screen.MENU
                        }
                    }
                }

                Screen.SHOP -> {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "МАГАЗИН",
                            color = GOLD,
                            fontSize = 29.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text("Твои монеты: $coins 🪙", color = Color.White)
                        Spacer(Modifier.height(15.dp))

                        skins.forEachIndexed { index, item ->
                            Card(
                                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = PANEL
                                )
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SkinPreview(item, Modifier.size(45.dp))
                                    Spacer(Modifier.width(12.dp))

                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            item.name,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            if (index in ownedSkins) "Куплен"
                                            else "${item.price} монет",
                                            color = GOLD,
                                            fontSize = 13.sp
                                        )
                                    }

                                    if (selectedSkin == index) {
                                        Text("ВЫБРАН", color = NEON, fontSize = 12.sp)
                                    } else {
                                        Button(
                                            onClick = {
                                                if (index in ownedSkins) {
                                                    selectedSkin = index
                                                    prefs.edit().putInt("skin", index).apply()
                                                } else if (coins >= item.price) {
                                                    coins -= item.price
                                                    ownedSkins.add(index)
                                                    selectedSkin = index
                                                    prefs.edit()
                                                        .putInt("coins", coins)
                                                        .putInt("skin", index)
                                                        .putStringSet(
                                                            "owned",
                                                            ownedSkins.map { it.toString() }.toSet()
                                                        )
                                                        .apply()
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (index in ownedSkins) PURPLE else NEON,
                                                contentColor = BG
                                            )
                                        ) {
                                            Text(
                                                if (index in ownedSkins) "Выбрать"
                                                else "Купить"
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        MainButton("НАЗАД", Color.DarkGray) {
                            screen = Screen.MENU
                        }
                    }
                }

                Screen.STATS -> {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "СТАТИСТИКА",
                            color = NEON,
                            fontSize = 29.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(25.dp))
                        StatLine("Лучший результат", "$best")
                        StatLine("Сыграно игр", "$totalGames")
                        StatLine("Собрано яблок", "$totalFood")
                        StatLine("Монеты", "$coins")
                        StatLine("Скинов", "${ownedSkins.size} / ${skins.size}")
                        Spacer(Modifier.height(30.dp))
                        MainButton("НАЗАД", PURPLE) {
                            screen = Screen.MENU
                        }
                    }
                }

                Screen.SETTINGS -> {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "НАСТРОЙКИ",
                            color = NEON,
                            fontSize = 29.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(25.dp))
                        Text("УПРАВЛЕНИЕ", color = Color.White, fontSize = 18.sp)

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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
                            ) {
                                Text("Стрелки")
                            }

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
                            ) {
                                Text("Свайпы")
                            }
                        }

                        Spacer(Modifier.height(25.dp))
                        Text("СКОРОСТЬ", color = Color.White, fontSize = 18.sp)
                        Text(
                            when {
                                speed < 0.2f -> "Очень медленно"
                                speed < 0.4f -> "Медленно"
                                speed < 0.6f -> "Средне"
                                speed < 0.8f -> "Быстро"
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
                            valueRange = 0f..1f
                        )

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Медленно", color = Color.LightGray, fontSize = 12.sp)
                            Text("Быстро", color = Color.LightGray, fontSize = 12.sp)
                        }

                        Spacer(Modifier.height(25.dp))
                        MainButton("НАЗАД", PURPLE) {
                            screen = Screen.MENU
                        }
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
                            }) {
                                Text("← Меню", color = NEON)
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    mode.title,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("Очки: $score", color = NEON, fontSize = 18.sp)
                            }

                            TextButton(onClick = {
                                if (!gameOver) paused = !paused
                            }) {
                                Text(
                                    if (paused) "▶" else "Ⅱ",
                                    color = NEON,
                                    fontSize = 22.sp
                                )
                            }
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Text("Уровень $level", color = PURPLE, fontSize = 13.sp)
                            if (arcade) {
                                Text("🪙 $coins", color = GOLD, fontSize = 13.sp)
                                if (shield > 0) {
                                    Text("Щит: $shield", color = NEON, fontSize = 13.sp)
                                }
                            }
                        }

                        if (arcade && combo >= 2 && comboTicks > 0) {
                            Text(
                                "КОМБО x$combo!",
                                color = GOLD,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (arcade && slowTicks > 0) {
                            Text(
                                "ЗАМЕДЛЕНИЕ",
                                color = Color(0xFF64B5FF),
                                fontSize = 12.sp
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        Canvas(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0D1424))
                                .then(
                                    if (control == "swipe" && !gameOver && !paused) {
                                        Modifier.pointerInput(Unit) {
                                            var dx = 0f
                                            var dy = 0f
                                            detectDragGestures(
                                                onDragEnd = {
                                                    if (abs(dx) > abs(dy)) {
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

                            for (x in 0..cols) {
                                drawLine(
                                    Color(0xFF18263A),
                                    Offset(x * cw, 0f),
                                    Offset(x * cw, size.height),
                                    1f
                                )
                            }

                            for (y in 0..rows) {
                                drawLine(
                                    Color(0xFF18263A),
                                    Offset(0f, y * ch),
                                    Offset(size.width, y * ch),
                                    1f
                                )
                            }

                            drawRoundRect(
                                color = NEON,
                                topLeft = Offset(2f, 2f),
                                size = Size(size.width - 4f, size.height - 4f),
                                cornerRadius = CornerRadius(8f),
                                style = Stroke(width = 5f)
                            )

                            obstacles.forEach {
                                drawRoundRect(
                                    RED,
                                    Offset(it.x * cw + 2f, it.y * ch + 2f),
                                    Size(cw - 4f, ch - 4f),
                                    CornerRadius(5f)
                                )
                            }

                            drawCircle(
                                RED,
                                cw * 0.38f,
                                Offset((food.x + 0.5f) * cw, (food.y + 0.5f) * ch)
                            )

                            if (arcade) {
                                goldenFood?.let {
                                    drawCircle(
                                        GOLD,
                                        cw * 0.42f,
                                        Offset((it.x + 0.5f) * cw, (it.y + 0.5f) * ch)
                                    )
                                    drawCircle(
                                        Color.White,
                                        cw * 0.12f,
                                        Offset((it.x + 0.35f) * cw, (it.y + 0.35f) * ch)
                                    )
                                }

                                shieldItem?.let {
                                    drawCircle(
                                        Color(0xFF40C4FF),
                                        cw * 0.4f,
                                        Offset((it.x + 0.5f) * cw, (it.y + 0.5f) * ch)
                                    )
                                }

                                slowItem?.let {
                                    drawCircle(
                                        PURPLE,
                                        cw * 0.4f,
                                        Offset((it.x + 0.5f) * cw, (it.y + 0.5f) * ch)
                                    )
                                }
                            }

                            snake.forEachIndexed { index, cell ->
                                val x = cell.x * cw
                                val y = cell.y * ch
                                val isHead = index == 0
                                val bodyColor = if (isHead) Color.White else skin.color

                                drawRoundRect(
                                    color = bodyColor,
                                    topLeft = Offset(x + 1.5f, y + 1.5f),
                                    size = Size(cw - 3f, ch - 3f),
                                    cornerRadius = CornerRadius(5f)
                                )

                                if (!isHead) {
                                    val cx = x + cw / 2f
                                    val cy = y + ch / 2f
                                    when (skin.pattern) {
                                        1 -> {
                                            drawLine(
                                                Color.White.copy(alpha = 0.8f),
                                                Offset(x + 3f, cy),
                                                Offset(x + cw - 3f, cy),
                                                2f
                                            )
                                        }
                                        2 -> {
                                            drawCircle(
                                                Color.White.copy(alpha = 0.8f),
                                                cw * 0.12f,
                                                Offset(cx, cy)
                                            )
                                        }
                                        3 -> {
                                            drawLine(
                                                Color.White.copy(alpha = 0.8f),
                                                Offset(x + 3f, y + ch - 3f),
                                                Offset(x + cw - 3f, y + 3f),
                                                2f
                                            )
                                        }
                                        4 -> {
                                            drawCircle(
                                                Color(0xFF8A5A00),
                                                cw * 0.12f,
                                                Offset(cx, cy)
                                            )
                                        }
                                        5 -> {
                                            drawLine(
                                                Color.White.copy(alpha = 0.8f),
                                                Offset(cx, y + 3f),
                                                Offset(cx, y + ch - 3f),
                                                2f
                                            )
                                        }
                                        6 -> {
                                            drawLine(
                                                Color.White,
                                                Offset(x + 3f, cy),
                                                Offset(x + cw - 3f, cy),
                                                1.5f
                                            )
                                            drawCircle(
                                                Color.White,
                                                cw * 0.09f,
                                                Offset(cx, cy)
                                            )
                                        }
                                    }
                                } else {
                                    val eyeY = y + ch * 0.35f
                                    val eyeX = x + cw * 0.5f
                                    drawCircle(
                                        BG,
                                        cw * 0.09f,
                                        Offset(eyeX - cw * 0.17f, eyeY)
                                    )
                                    drawCircle(
                                        BG,
                                        cw * 0.09f,
                                        Offset(eyeX + cw * 0.17f, eyeY)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(5.dp))

                        if (paused || gameOver) {
                            Text(
                                if (gameOver) "ИГРА ОКОНЧЕНА" else "ПАУЗА",
                                color = RED,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold
                            )

                            if (gameOver) {
                                Text("Результат: $score", color = Color.White)
                                if (arcade) {
                                    Text(
                                        "Награда начислена!",
                                        color = GOLD,
                                        fontSize = 13.sp
                                    )
                                }
                                MainButton("ЕЩЁ РАЗ", NEON) {
                                    startGame(mode)
                                }
                                MainButton("В МЕНЮ", PURPLE) {
                                    running = false
                                    screen = Screen.MENU
                                }
                            } else {
                                MainButton("ПРОДОЛЖИТЬ", NEON) {
                                    paused = false
                                }
                            }
                        } else if (control == "buttons") {
                            DirectionPad(
                                onUp = { changeDirection(Direction.UP) },
                                onDown = { changeDirection(Direction.DOWN) },
                                onLeft = { changeDirection(Direction.LEFT) },
                                onRight = { changeDirection(Direction.RIGHT) }
                            )
                        } else {
                            Text(
                                "Смахивай пальцем по полю",
                                color = Color.LightGray,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SkinPreview(skin: Skin, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRoundRect(
            skin.color,
            cornerRadius = CornerRadius(10f)
        )
        when (skin.pattern) {
            1, 5 -> drawLine(
                Color.White,
                Offset(0f, size.height / 2),
                Offset(size.width, size.height / 2),
                4f
            )
            2, 4, 6 -> drawCircle(
                Color.White,
                size.width * 0.15f,
                Offset(size.width / 2, size.height / 2)
            )
            3 -> drawLine(
                Color.White,
                Offset(0f, size.height),
                Offset(size.width, 0f),
                4f
            )
        }
    }
}

@Composable
private fun MainButton(
    text: String,
    color: Color,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .height(49.dp),
        shape = RoundedCornerShape(13.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = BG
        )
    ) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.LightGray)
        Text(value, color = NEON, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DirectionPad(
    onUp: () -> Unit,
    onDown: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(top = 2.dp)
    ) {
        DirectionButton("▲", onUp)
        Row {
            DirectionButton("◀", onLeft)
            Spacer(Modifier.width(55.dp))
            DirectionButton("▶", onRight)
        }
        DirectionButton("▼", onDown)
    }
}

@Composable
private fun DirectionButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.size(48.dp),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = PANEL,
            contentColor = NEON
        )
    ) {
        Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}
