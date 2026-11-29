package com.nexos.zombies.sim

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Partida completa. Llamar [update] a 60 ticks por segundo. */
class Game(seed: Long = 0L) {
    val rng = Random(seed)
    val player = PlayerState()
    val zombies = mutableListOf<Zombie>()
    val bullets = mutableListOf<Bullet>()
    val gems = mutableListOf<Gem>()
    var tick = 0L
    var kills = 0
    var pendingLevelUps = 0
    var over = false
    var hurtFlash = 0
    private var spawnCd = 0

    val timeSec: Float get() = tick / TPS.toFloat()

    fun update(mx: Float, my: Float) {
        if (over) return
        tick++
        val p = player
        val dt = 1f / TPS

        // Movimiento (el vector ya viene 0..1 del joystick).
        val len = sqrt(mx * mx + my * my)
        if (len > 0.05f) {
            val s = if (len > 1f) 1f / len else 1f
            p.pos.x += mx * s * p.speed * dt
            p.pos.y += my * s * p.speed * dt
            p.facing = atan2(my, mx)
        }

        if (p.regen > 0f) p.heal(p.regen * dt)
        if (hurtFlash > 0) hurtFlash--

        spawnTick()

        // Zombies: persiguen y golpean por contacto con cooldown.
        for (z in zombies) {
            if (z.hitCd > 0) z.hitCd--
            val dx = p.pos.x - z.pos.x
            val dy = p.pos.y - z.pos.y
            val d = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
            z.pos.x += dx / d * z.speed * dt
            z.pos.y += dy / d * z.speed * dt
            if (d < z.radius + p.radius && z.hitCd == 0) {
                p.hp -= z.dmg
                z.hitCd = 40
                hurtFlash = 12
                if (p.hp <= 0f) {
                    p.hp = 0f
                    over = true
                    return
                }
            }
        }

        // Auto-disparo.
        if (p.fireCd > 0) p.fireCd--
        if (p.fireCd == 0) fire()

        // Balas.
        val bIt = bullets.iterator()
        while (bIt.hasNext()) {
            val b = bIt.next()
            b.pos.x += b.vel.x * dt
            b.pos.y += b.vel.y * dt
            b.life--
            var dead = b.life <= 0
            if (!dead) {
                for (z in zombies) {
                    if (!z.alive || z in b.hit) continue
                    if (b.pos.distTo(z.pos) >= b.radius + z.radius) continue
                    z.hp -= b.damage
                    b.hit.add(z)
                    val bl = sqrt(b.vel.x * b.vel.x + b.vel.y * b.vel.y).coerceAtLeast(1f)
                    z.pos.x += b.vel.x / bl * 14f
                    z.pos.y += b.vel.y / bl * 14f
                    if (!z.alive) killZombie(z)
                    if (b.pierce > 0) b.pierce-- else {
                        dead = true
                        break
                    }
                }
            }
            if (dead) bIt.remove()
        }
        zombies.removeAll { !it.alive }

        // Gemas: imán, recolección y caducidad.
        val gIt = gems.iterator()
        while (gIt.hasNext()) {
            val g = gIt.next()
            g.age++
            if (g.age > 45 * TPS) {
                gIt.remove()
                continue
            }
            val d = g.pos.distTo(p.pos)
            if (d < p.magnet && d > 1f) {
                val sp = 380f * dt
                g.pos.x += (p.pos.x - g.pos.x) / d * sp
                g.pos.y += (p.pos.y - g.pos.y) / d * sp
            }
            if (g.pos.distTo(p.pos) < p.radius + 12f) {
                gainXp(g.value)
                gIt.remove()
            }
        }
    }

    private fun spawnTick() {
        if (zombies.size >= 220) return
        if (spawnCd > 0) {
            spawnCd--
            return
        }
        val t = timeSec
        spawnCd = (40 - t / 10).toInt().coerceAtLeast(8)
        val count = 1 + (t / 75).toInt()
        repeat(count) { spawnZombie() }
    }

    private fun spawnZombie() {
        val t = timeSec
        val r = rng.nextFloat()
        val kind = when {
            t > 150 && r < 0.12 -> ZombieKind.TANK
            t > 60 && r < 0.40 -> ZombieKind.FAST
            else -> ZombieKind.NORMAL
        }
        val a = rng.nextFloat() * 2f * PI.toFloat()
        val dist = 800f + rng.nextFloat() * 150f
        val hpScale = 1f + t / 240f
        val spScale = min(1.5f, 1f + t / 600f)
        zombies.add(
            Zombie(
                kind = kind,
                pos = Vec(player.pos.x + cos(a) * dist, player.pos.y + sin(a) * dist),
                hp = kind.hp * hpScale,
                speed = kind.speed * spScale,
            )
        )
    }

    private fun fire() {
        val p = player
        var best: Zombie? = null
        var bestD = p.range
        for (z in zombies) {
            if (!z.alive) continue
            val d = p.pos.distTo(z.pos)
            if (d < bestD) {
                bestD = d
                best = z
            }
        }
        val target = best
        if (target == null) {
            p.fireCd = 8
            return
        }
        p.fireCd = p.fireInterval
        val base = atan2(target.pos.y - p.pos.y, target.pos.x - p.pos.x)
        val n = p.projectiles
        for (i in 0 until n) {
            val a = base + (i - (n - 1) / 2f) * 0.12f
            bullets.add(
                Bullet(
                    pos = Vec(p.pos.x, p.pos.y),
                    vel = Vec(cos(a) * p.bulletSpeed, sin(a) * p.bulletSpeed),
                    damage = p.damage,
                    life = p.bulletLife,
                    pierce = p.pierce,
                )
            )
        }
    }

    private fun killZombie(z: Zombie) {
        kills++
        if (gems.size >= 250) {
            gems[rng.nextInt(gems.size)].value += z.xp
        } else {
            gems.add(Gem(Vec(z.pos.x, z.pos.y), z.xp))
        }
    }

    fun gainXp(v: Int) {
        val p = player
        p.xp += v
        while (p.xp >= p.xpNext) {
            p.xp -= p.xpNext
            p.level++
            p.xpNext = 8 + p.level * 4
            pendingLevelUps++
        }
    }

    /** Tres opciones distintas entre las mejoras disponibles. */
    fun rollUpgrades(): List<Upgrade> {
        val avail = Upgrade.values().filter { (player.stacks[it] ?: 0) < it.maxStacks }
        return avail.shuffled(rng).take(3)
    }

    fun applyUpgrade(u: Upgrade) {
        val p = player
        p.stacks[u] = (p.stacks[u] ?: 0) + 1
        when (u) {
            Upgrade.DMG -> p.damage *= 1.3f
            Upgrade.RATE -> p.fireInterval = (p.fireInterval * 0.82f).toInt().coerceAtLeast(6)
            Upgrade.HP -> {
                p.maxHp += 25f
                p.heal(25f)
            }
            Upgrade.SPEED -> p.speed *= 1.12f
            Upgrade.MAGNET -> p.magnet *= 1.45f
            Upgrade.MULTI -> p.projectiles++
            Upgrade.PIERCE -> p.pierce++
            Upgrade.REGEN -> p.regen += 0.8f
        }
        if (pendingLevelUps > 0) pendingLevelUps--
    }
}
