package com.nexos.zombies

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexos.zombies.sim.Game
import com.nexos.zombies.sim.Upgrade
import com.nexos.zombies.sim.Vec
import com.nexos.zombies.sim.ZombieKind
import kotlin.math.sqrt

private const val STEP_NS = 1_000_000_000L / 60
private const val ZOOM = 2.2f
private const val JOY_RADIUS = 160f

@Composable
fun GameScreen(onRestart: () -> Unit) {
    val ctx = LocalContext.current
    val game = remember { Game(System.currentTimeMillis()) }
    var frame by remember { mutableStateOf(0L) }
    var started by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf<List<Upgrade>?>(null) }
    var finalRec by remember { mutableStateOf<Records?>(null) }
    var finalBroken by remember { mutableStateOf(emptySet<String>()) }
    val move = remember { Vec(0f, 0f) }
    val joyOrigin = remember { Vec(-1f, -1f) }
    var joyNub by remember { mutableStateOf<Vec?>(null) }
    val startRec = remember { loadRecords(ctx) }

    LaunchedEffect(game) {
        var last = withFrameNanos { it }
        var acc = 0L
        while (true) {
            val now = withFrameNanos { it }
            val dt = (now - last).coerceAtMost(100_000_000L)
            last = now
            if (started && !paused && !game.over && game.pendingLevelUps == 0) {
                acc += dt
                var steps = 0
                while (acc >= STEP_NS && steps < 3) {
                    game.update(move.x, move.y)
                    acc -= STEP_NS
                    steps++
                }
            } else {
                acc = 0
            }
            frame++
        }
    }

    if (game.pendingLevelUps > 0 && options == null) {
        options = game.rollUpgrades()
    }

    Box(Modifier.fillMaxSize()) {
        key(frame) {
            Battlefield(
                game = game,
                joyOrigin = joyOrigin,
                joyNub = joyNub,
                onJoyStart = { x, y ->
                    joyOrigin.x = x
                    joyOrigin.y = y
                    joyNub = Vec(x, y)
                },
                onJoyMove = { x, y ->
                    val vx = (x - joyOrigin.x) / JOY_RADIUS
                    val vy = (y - joyOrigin.y) / JOY_RADIUS
                    val len = sqrt(vx * vx + vy * vy)
                    val s = if (len > 1f) 1f / len else 1f
                    move.x = vx * s
                    move.y = vy * s
                    joyNub = Vec(joyOrigin.x + vx * s * JOY_RADIUS, joyOrigin.y + vy * s * JOY_RADIUS)
                },
                onJoyEnd = {
                    joyOrigin.x = -1f
                    joyNub = null
                    move.x = 0f
                    move.y = 0f
                },
            )
        }
        Hud(
            game = game,
            paused = paused,
            onPause = { paused = !paused },
            modifier = Modifier.align(Alignment.TopCenter),
        )
        val opts = options
        if (opts != null && !game.over) {
            LevelUpDialog(level = game.player.level, options = opts) { u ->
                game.applyUpgrade(u)
                options = if (game.pendingLevelUps > 0) game.rollUpgrades() else null
            }
        }
        if (!started) {
            StartOverlay(rec = startRec, onStart = { started = true })
        }
        if (game.over) {
            LaunchedEffect(Unit) {
                val (rec, broken) = saveRecords(ctx, game.timeSec.toInt(), game.kills)
                finalRec = rec
                finalBroken = broken
            }
            GameOverOverlay(
                game = game,
                rec = finalRec,
                broken = finalBroken,
                onRestart = onRestart,
            )
        }
    }
}

@Composable
private fun Battlefield(
    game: Game,
    joyOrigin: Vec,
    joyNub: Vec?,
    onJoyStart: (Float, Float) -> Unit,
    onJoyMove: (Float, Float) -> Unit,
    onJoyEnd: () -> Unit,
) {
    Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(game) {
                detectDragGestures(
                    onDragStart = { onJoyStart(it.x, it.y) },
                    onDragEnd = onJoyEnd,
                    onDragCancel = onJoyEnd,
                    onDrag = { change, _ -> onJoyMove(change.position.x, change.position.y) },
                )
            }
    ) {
        val cam = game.player.pos
        val cx = size.width / 2f
        val cy = size.height / 2f
        fun tx(x: Float) = cx + (x - cam.x) * ZOOM
        fun ty(y: Float) = cy + (y - cam.y) * ZOOM
        fun visible(x: Float, y: Float, m: Float) =
            x > -m && x < size.width + m && y > -m && y < size.height + m

        drawRect(Color(0xFF0D1A0D))
        val grid = Color(0xFF162816)
        val wx0 = cam.x - cx / ZOOM - 140f
        val wx1 = cam.x + cx / ZOOM + 140f
        val wy0 = cam.y - cy / ZOOM - 140f
        val wy1 = cam.y + cy / ZOOM + 140f
        var wx = wx0 - wx0 % 140f
        while (wx < wx1) {
            val sx = tx(wx)
            drawLine(grid, Offset(sx, 0f), Offset(sx, size.height), 2f)
            wx += 140f
        }
        var wy = wy0 - wy0 % 140f
        while (wy < wy1) {
            val sy = ty(wy)
            drawLine(grid, Offset(0f, sy), Offset(size.width, sy), 2f)
            wy += 140f
        }

        val gemC = Color(0xFF69F0AE)
        for (g in game.gems) {
            val px = tx(g.pos.x)
            val py = ty(g.pos.y)
            if (!visible(px, py, 40f)) continue
            val s = 9f * ZOOM
            rotate(45f, Offset(px, py)) {
                drawRect(gemC, Offset(px - s / 2, py - s / 2), Size(s, s))
            }
        }

        for (z in game.zombies) {
            val px = tx(z.pos.x)
            val py = ty(z.pos.y)
            val r = z.radius * ZOOM
            if (!visible(px, py, r + 30f)) continue
            val body = when (z.kind) {
                ZombieKind.NORMAL -> Color(0xFF7CB342)
                ZombieKind.FAST -> Color(0xFFDCE775)
                ZombieKind.TANK -> Color(0xFF2E7D32)
            }
            drawCircle(Color.Black, r, Offset(px, py))
            drawCircle(body, r * 0.78f, Offset(px, py))
            if (z.hp < z.maxHp) {
                val f = (z.hp / z.maxHp).coerceIn(0f, 1f)
                val w = r * 2f
                val barC = if (f > 0.4f) Color(0xFF9CCC65) else Color(0xFFE53935)
                drawRect(Color.Black, Offset(px - w / 2, py - r - 12f), Size(w, 8f))
                drawRect(barC, Offset(px - w / 2, py - r - 12f), Size(w * f, 8f))
            }
        }

        for (b in game.bullets) {
            val px = tx(b.pos.x)
            val py = ty(b.pos.y)
            if (!visible(px, py, 40f)) continue
            drawCircle(Color(0xFFFFF176).copy(alpha = 0.3f), b.radius * ZOOM * 2f, Offset(px, py))
            drawCircle(Color(0xFFFFF176), b.radius * ZOOM, Offset(px, py))
        }

        val p = game.player
        val px = tx(p.pos.x)
        val py = ty(p.pos.y)
        val pr = p.radius * ZOOM
        drawCircle(Color.Black, pr, Offset(px, py))
        drawCircle(Color(0xFF4FC3F7), pr * 0.8f, Offset(px, py))
        val fx = kotlin.math.cos(p.facing)
        val fy = kotlin.math.sin(p.facing)
        drawLine(Color.White, Offset(px, py), Offset(px + fx * pr * 1.1f, py + fy * pr * 1.1f), 6f)

        if (game.hurtFlash > 0) {
            drawRect(Color(0xFFE53935).copy(alpha = 0.22f * game.hurtFlash / 12f))
        }

        val nub = joyNub
        if (nub != null && joyOrigin.x >= 0f) {
            drawCircle(Color.White.copy(alpha = 0.10f), JOY_RADIUS, Offset(joyOrigin.x, joyOrigin.y))
            drawCircle(Color.White.copy(alpha = 0.30f), 60f, Offset(nub.x, nub.y))
        }
    }
}

@Composable
private fun Hud(game: Game, paused: Boolean, onPause: () -> Unit, modifier: Modifier = Modifier) {
    val p = game.player
    Column(modifier.padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                LinearProgressIndicator(
                    progress = (p.hp / p.maxHp).coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = (p.xp.toFloat() / p.xpNext).coerceIn(0f, 1f),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Button(onClick = onPause, modifier = Modifier.padding(start = 8.dp)) {
                Text(if (paused) "▶" else "⏸")
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            Text("Nv ${p.level}  ❤ ${p.hp.toInt()}/${p.maxHp.toInt()}", fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text(fmtTime(game.timeSec.toInt()), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("☠ ${game.kills}", fontSize = 13.sp)
        }
        if (paused) Text("EN PAUSA", fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LevelUpDialog(level: Int, options: List<Upgrade>, onPick: (Upgrade) -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("¡Nivel $level! Elige mejora") },
        text = {
            Column {
                options.forEach { u ->
                    Button(
                        onClick = { onPick(u) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(u.title, fontWeight = FontWeight.Bold)
                            Text(u.desc, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {},
    )
}

@Composable
private fun StartOverlay(rec: Records, onStart: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("NEXOS ZOMBIES", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7CB342))
            Spacer(Modifier.height(8.dp))
            Text("Arrastra para moverte. Sobrevive a la horda.", fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            if (rec.games > 0) {
                Text("Mejor: ${fmtTime(rec.bestTimeSec)} / ${rec.bestKills} zombies", fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
            }
            Button(onClick = onStart) { Text("JUGAR", fontSize = 18.sp) }
        }
    }
}

@Composable
private fun GameOverOverlay(game: Game, rec: Records?, broken: Set<String>, onRestart: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("FIN DEL JUEGO", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE53935))
            Spacer(Modifier.height(12.dp))
            Text("Sobreviviste ${fmtTime(game.timeSec.toInt())}", fontSize = 16.sp)
            Text("Zombies: ${game.kills}   Nivel: ${game.player.level}", fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            if ("time" in broken) Text("¡Récord de tiempo!", color = Color(0xFFFFF176), fontWeight = FontWeight.Bold)
            if ("kills" in broken) Text("¡Récord de zombies!", color = Color(0xFFFFF176), fontWeight = FontWeight.Bold)
            rec?.let { Text("Mejor: ${fmtTime(it.bestTimeSec)} / ${it.bestKills}", fontSize = 13.sp) }
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRestart) { Text("REINTENTAR", fontSize = 18.sp) }
        }
    }
}
