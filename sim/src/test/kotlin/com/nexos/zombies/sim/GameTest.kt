package com.nexos.zombies.sim

import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GameTest {

    @Test
    fun playerMovesWithInput() {
        val g = Game(1)
        repeat(60) { g.update(1f, 0f) }
        assertTrue(abs(g.player.pos.x - 200f) < 1f, "x=${g.player.pos.x}")
        assertTrue(abs(g.player.pos.y) < 1f)
    }

    @Test
    fun playerIdleWithoutInput() {
        val g = Game(1)
        repeat(60) { g.update(0f, 0f) }
        assertEquals(0f, g.player.pos.x)
        assertEquals(0f, g.player.pos.y)
    }

    @Test
    fun zombiesSpawnAndChase() {
        val g = Game(7)
        repeat(120) { g.update(0f, 0f) }
        assertTrue(g.zombies.isNotEmpty())
        val d0 = g.zombies.minOf { it.pos.distTo(g.player.pos) }
        assertTrue(d0 < 950f, "d0=$d0")
    }

    @Test
    fun autoFireTargetsNearest() {
        val g = Game(1)
        g.zombies.add(Zombie(ZombieKind.NORMAL, Vec(300f, 0f), 1000f, 0f))
        g.zombies.add(Zombie(ZombieKind.NORMAL, Vec(150f, 0f), 1000f, 0f))
        g.update(0f, 0f)
        assertTrue(g.bullets.isNotEmpty())
        val b = g.bullets.first()
        assertTrue(b.vel.x > 0f, "debería disparar hacia +x")
    }

    @Test
    fun bulletKillsAndDropsGem() {
        val g = Game(1)
        g.zombies.add(Zombie(ZombieKind.NORMAL, Vec(200f, 0f), 5f, 0f))
        repeat(120) { g.update(0f, 0f) }
        assertEquals(1, g.kills)
        assertTrue(g.gems.isNotEmpty())
    }

    @Test
    fun contactDamageHasCooldown() {
        val g = Game(1)
        g.zombies.add(Zombie(ZombieKind.NORMAL, Vec(0f, 0f), 1000f, 0f))
        val hp0 = g.player.hp
        g.update(0f, 0f)
        assertTrue(g.player.hp < hp0)
        val hp1 = g.player.hp
        g.update(0f, 0f)
        assertEquals(hp1, g.player.hp, "cooldown evita daño doble")
    }

    @Test
    fun deathEndsGame() {
        val g = Game(1)
        g.player.hp = 1f
        g.zombies.add(Zombie(ZombieKind.NORMAL, Vec(0f, 0f), 1000f, 0f))
        g.update(0f, 0f)
        assertTrue(g.over)
        val t = g.tick
        g.update(1f, 0f)
        assertEquals(t, g.tick, "muerto no avanza")
    }

    @Test
    fun xpLevelsUp() {
        val g = Game(1)
        g.gainXp(20)
        assertEquals(2, g.player.level)
        assertEquals(1, g.pendingLevelUps)
        assertEquals(8 + 2 * 4, g.player.xpNext)
    }

    @Test
    fun upgradesApply() {
        val g = Game(1)
        val d0 = g.player.damage
        g.applyUpgrade(Upgrade.DMG)
        assertTrue(g.player.damage > d0)
        val r0 = g.player.fireInterval
        g.applyUpgrade(Upgrade.RATE)
        assertTrue(g.player.fireInterval < r0)
        g.player.hp = 10f
        g.applyUpgrade(Upgrade.HP)
        assertTrue(g.player.maxHp > 100f && g.player.hp > 10f)
        val p0 = g.player.projectiles
        g.applyUpgrade(Upgrade.MULTI)
        assertEquals(p0 + 1, g.player.projectiles)
        g.applyUpgrade(Upgrade.REGEN)
        assertTrue(g.player.regen > 0f)
    }

    @Test
    fun rollUpgradesAreDistinctAndRespectMax() {
        val g = Game(3)
        repeat(4) { g.applyUpgrade(Upgrade.MULTI) }
        repeat(50) {
            val roll = g.rollUpgrades()
            assertEquals(3, roll.size)
            assertEquals(3, roll.toSet().size, "distintas")
            assertTrue(Upgrade.MULTI !in roll, "MULTI al máximo sale")
        }
    }

    @Test
    fun gemMagnetAndCollect() {
        val g = Game(1)
        g.gems.add(Gem(Vec(50f, 0f), 3))
        repeat(10) { g.update(0f, 0f) }
        assertTrue(g.gems.isEmpty(), "se recolectó")
        assertEquals(3, g.player.xp)
    }

    @Test
    fun spawnScalesWithTime() {
        val early = Game(9)
        repeat(200) { early.update(0f, 0f) }
        val late = Game(9)
        late.tick = 300 * 60L
        repeat(200) { late.update(0f, 0f) }
        assertTrue(
            late.zombies.size > early.zombies.size,
            "late=${late.zombies.size} early=${early.zombies.size}"
        )
    }

    @Test
    fun longSessionProgresses() {
        val g = Game(42)
        repeat(3 * 60 * 60) { i ->
            if (g.over) return
            val t = i / 90f
            g.update(kotlin.math.cos(t), kotlin.math.sin(t))
            while (g.pendingLevelUps > 0) g.applyUpgrade(g.rollUpgrades().first())
        }
        assertTrue(g.kills > 0, "mata zombies")
        assertTrue(g.player.level > 1, "sube de nivel")
        assertTrue(g.zombies.size <= 220 && g.gems.size <= 250, "topes respetados")
    }

    @Test
    fun pierceHitsSeveral() {
        val g = Game(1)
        g.player.pierce = 5
        g.player.damage = 5f
        repeat(3) { i -> g.zombies.add(Zombie(ZombieKind.NORMAL, Vec(120f + i * 30f, 0f), 1000f, 0f)) }
        repeat(90) { g.update(0f, 0f) }
        assertTrue(g.zombies.count { it.hp < 1000f } >= 2, "perforó al menos 2")
    }
}
