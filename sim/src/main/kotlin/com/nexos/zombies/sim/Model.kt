package com.nexos.zombies.sim

import kotlin.math.sqrt
import kotlin.random.Random

/** Ticks por segundo de la simulación (paso fijo). */
const val TPS = 60

data class Vec(var x: Float, var y: Float) {
    fun distTo(o: Vec): Float {
        val dx = x - o.x
        val dy = y - o.y
        return sqrt(dx * dx + dy * dy)
    }
}

enum class ZombieKind(val hp: Float, val speed: Float, val dmg: Float, val radius: Float, val xp: Int) {
    NORMAL(20f, 70f, 10f, 13f, 1),
    FAST(12f, 125f, 7f, 10f, 1),
    TANK(90f, 45f, 20f, 20f, 4),
}

class Zombie(
    val kind: ZombieKind,
    val pos: Vec,
    var hp: Float,
    var speed: Float,
    var hitCd: Int = 0,
    var maxHp: Float = hp,
) {
    val radius: Float get() = kind.radius
    val dmg: Float get() = kind.dmg
    val xp: Int get() = kind.xp
    val alive: Boolean get() = hp > 0
}

class Bullet(
    val pos: Vec,
    val vel: Vec,
    val damage: Float,
    var life: Int,
    var pierce: Int,
    val hit: MutableSet<Zombie> = mutableSetOf(),
) {
    val radius = 5f
}

class Gem(val pos: Vec, var value: Int, var age: Int = 0) {
    val radius = 7f
}

/** Mejoras elegibles al subir de nivel. */
enum class Upgrade(
    val title: String,
    val desc: String,
    val maxStacks: Int,
) {
    DMG("Daño +30%", "Tus balas pegan más fuerte", 99),
    RATE("Cadencia +20%", "Disparas más seguido", 99),
    HP("Vida +25", "Más vida máxima y cura 25", 99),
    SPEED("Velocidad +12%", "Corres más rápido", 99),
    MAGNET("Imán +45%", "Atraes gemas más lejos", 99),
    MULTI("+1 proyectil", "Una bala extra por disparo", 4),
    PIERCE("+1 perforación", "Las balas atraviesan zombies", 4),
    REGEN("Regeneración", "+0.8 vida por segundo", 5),
}

/** Estado mutable del jugador. */
class PlayerState(val pos: Vec = Vec(0f, 0f)) {
    var hp = 100f
    var maxHp = 100f
    var speed = 200f
    var level = 1
    var xp = 0
    var xpNext = 8
    var damage = 12f
    var fireInterval = 24
    var fireCd = 0
    var bulletSpeed = 520f
    var bulletLife = 60
    var projectiles = 1
    var pierce = 0
    var range = 460f
    var magnet = 90f
    var regen = 0f
    var radius = 14f
    var facing = 0f
    val stacks = mutableMapOf<Upgrade, Int>()

    fun heal(amount: Float) {
        hp = (hp + amount).coerceAtMost(maxHp)
    }
}
