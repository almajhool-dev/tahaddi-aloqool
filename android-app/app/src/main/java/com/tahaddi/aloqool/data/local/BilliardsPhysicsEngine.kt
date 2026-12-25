package com.tahaddi.aloqool.data.local

import com.google.gson.Gson
import kotlin.math.*
import kotlin.random.Random

/**
 * Real 2D Rigid-Body Physics Engine for 8-Ball Pool Billiards (Phase 8 — JVM Unit-Testable).
 * - Portrait mobile table space: WIDTH = 1.0f, HEIGHT = 1.92f, 6 corner/side pockets.
 * - Cue ball (0) + 15 numbered balls (1..7 Solids, 8 Black Eight-Ball, 9..15 Stripes) in standard triangle rack.
 * - Fixed-timestep 60Hz integration with 4 sub-steps per frame (zero tunneling even on max break shots!).
 * - Elastic circle-circle impulse collisions (`COR_BALL = 0.94f`), rail restitution (`COR_RAIL = 0.84f`),
 *   realistic rolling & cloth friction damping.
 * - Authentic 8-Ball rules: Solids/Stripes assignment, continuation on legal pot, cue-ball scratch foul & respawn,
 *   8-ball win when cleared vs early 8-ball / scratch-on-8 instant loss.
 * - Ghost-ball raycast aim preview + Smart AI pocket-line shot solver + Firestore JSON serialization.
 */
data class PoolBall(
    val id: Int, // 0 = cue, 1..7 = solids, 8 = eight-ball, 9..15 = stripes
    val x: Float,
    val y: Float,
    val vx: Float = 0f,
    val vy: Float = 0f,
    val pocketed: Boolean = false
) {
    val isCue: Boolean get() = id == 0
    val isEight: Boolean get() = id == 8
    val isSolid: Boolean get() = id in 1..7
    val isStripe: Boolean get() = id in 9..15
    val speed: Float get() = hypot(vx, vy)
}

data class BilliardsTableTheme(
    val id: String,
    val nameAr: String,
    val feltCenterHex: Long,
    val feltEdgeHex: Long,
    val railHex: Long,
    val cueHex: Long
)

data class AimGuide(
    val hitX: Float,
    val hitY: Float,
    val targetBallId: Int?,
    val deflectX: Float,
    val deflectY: Float
)

data class BilliardsStepResult(
    val state: BilliardsState,
    val ballCollisionCount: Int,
    val newlyPocketedIds: List<Int>
)

data class BilliardsState(
    val balls: List<PoolBall> = emptyList(),
    val currentPlayer: Int = 0, // 0 or 1
    val playerGroups: List<String> = listOf("OPEN", "OPEN"), // OPEN | SOLIDS | STRIPES
    val isMoving: Boolean = false,
    val pocketedThisShot: List<Int> = emptyList(),
    val winner: Int? = null, // 0 or 1
    val statusAr: String = "وجّه العصا واسحب القوة لكسر المثلث!"
)

object BilliardsPhysicsEngine {
    private val gson = Gson()

    const val TABLE_W = 1.0f
    const val TABLE_H = 1.92f
    const val BALL_RADIUS = 0.036f
    const val POCKET_RADIUS = 0.068f
    const val MAX_SHOT_SPEED = 3.15f
    const val COR_BALL = 0.94f
    const val COR_RAIL = 0.84f
    const val FRICTION_LINEAR = 0.42f
    const val FRICTION_DAMPING = 0.988f
    const val STOP_SPEED = 0.014f

    val POCKETS: List<Pair<Float, Float>> = listOf(
        0.025f to 0.025f,          // Top-Left
        (TABLE_W - 0.025f) to 0.025f, // Top-Right
        0.010f to (TABLE_H * 0.5f),   // Mid-Left
        (TABLE_W - 0.010f) to (TABLE_H * 0.5f), // Mid-Right
        0.025f to (TABLE_H - 0.025f), // Bottom-Left
        (TABLE_W - 0.025f) to (TABLE_H - 0.025f) // Bottom-Right
    )

    val tableThemes: List<BilliardsTableTheme> = listOf(
        BilliardsTableTheme("emerald_classic", "طاولة الزمرد الملكي", 0xFF126E4A, 0xFF073B27, 0xFF5C3317, 0xFFD9A05B),
        BilliardsTableTheme("royal_sapphire", "طاولة الياقوت الأزرق", 0xFF1D4ED8, 0xFF0F2557, 0xFF334155, 0xFFE2E8F0),
        BilliardsTableTheme("crimson_velvet", "طاولة المخمل القرمزي", 0xFF991B1B, 0xFF450A0A, 0xFF3F2305, 0xFFF59E0B),
        BilliardsTableTheme("obsidian_gold", "طاولة الأوبسيديان الذهبية", 0xFF1E293B, 0xFF0B1120, 0xFF92400E, 0xFFFBBF24)
    )

    fun ballColorHex(id: Int): Long = when (id) {
        0 -> 0xFFFFFDF7L
        1, 9 -> 0xFFFACC15L   // Yellow
        2, 10 -> 0xFF2563EBL  // Blue
        3, 11 -> 0xFFEF4444L  // Red
        4, 12 -> 0xFF7C3AEDL  // Purple
        5, 13 -> 0xFFF97316L  // Orange
        6, 14 -> 0xFF16A34AL  // Green
        7, 15 -> 0xFF991B1BL  // Burgundy
        8 -> 0xFF0F172AL      // Black 8-ball
        else -> 0xFFFFFFFFL
    }

    fun newRack(): BilliardsState {
        val balls = mutableListOf<PoolBall>()
        // Cue ball at foot spot
        balls.add(PoolBall(id = 0, x = TABLE_W * 0.5f, y = TABLE_H * 0.77f))

        // Standard 8-Ball Triangle Rack (8-ball strictly in row 2 center; one solid & one stripe in back corners!)
        val rackOrder = listOf(
            1,
            9, 2,
            3, 8, 10,
            11, 4, 12, 5,
            6, 13, 7, 14, 15
        )
        val apexX = TABLE_W * 0.5f
        val apexY = TABLE_H * 0.28f
        val spacing = BALL_RADIUS * 2.04f
        val rowDy = spacing * 0.866f // sin(60°)
        var idx = 0
        for (row in 0..4) {
            val y = apexY - row * rowDy
            val startX = apexX - (row * spacing) / 2f
            for (col in 0..row) {
                val id = rackOrder[idx++]
                balls.add(PoolBall(id = id, x = startX + col * spacing, y = y))
            }
        }
        return BilliardsState(
            balls = balls,
            currentPlayer = 0,
            playerGroups = listOf("OPEN", "OPEN"),
            isMoving = false,
            pocketedThisShot = emptyList(),
            winner = null,
            statusAr = "دورك! وجّه العصا واضرب الكرة البيضاء لكسر المثلث"
        )
    }

    /**
     * Strikes the cue ball along `angleRad` with normalized `power` in [0.12f, 1.0f].
     */
    fun shootCueBall(state: BilliardsState, angleRad: Float, power: Float): BilliardsState {
        if (state.winner != null || state.isMoving) return state
        val p = power.coerceIn(0.12f, 1.0f)
        val speed = p * MAX_SHOT_SPEED
        val vx = cos(angleRad) * speed
        val vy = sin(angleRad) * speed
        val nextBalls = state.balls.map { b ->
            if (b.isCue) b.copy(vx = vx, vy = vy, pocketed = false) else b
        }
        return state.copy(
            balls = nextBalls,
            isMoving = true,
            pocketedThisShot = emptyList(),
            statusAr = if (state.currentPlayer == 0) "ضربة قوية جارية..." else "الخصم نفّذ ضربته..."
        )
    }

    /**
     * Advances the 2D physics simulation by `dt` seconds (typically 1/60f) with 4 sub-steps for precision.
     */
    fun stepFrame(state: BilliardsState, dt: Float = 1f / 60f): BilliardsStepResult {
        if (!state.isMoving) return BilliardsStepResult(state, 0, emptyList())
        val subSteps = 4
        val subDt = dt / subSteps

        val xs = FloatArray(state.balls.size) { state.balls[it].x }
        val ys = FloatArray(state.balls.size) { state.balls[it].y }
        val vxs = FloatArray(state.balls.size) { state.balls[it].vx }
        val vys = FloatArray(state.balls.size) { state.balls[it].vy }
        val pocketed = BooleanArray(state.balls.size) { state.balls[it].pocketed }
        val ids = IntArray(state.balls.size) { state.balls[it].id }

        var collisionCount = 0
        val newlyPocketed = mutableListOf<Int>()
        val minDist = BALL_RADIUS * 2f

        repeat(subSteps) {
            // 1. Integrate positions + rail bounce + pocket capture
            for (i in xs.indices) {
                if (pocketed[i]) continue
                xs[i] += vxs[i] * subDt
                ys[i] += vys[i] * subDt

                // Check 6 pockets FIRST so balls smoothly drop into corner/side openings
                var inPocket = false
                for ((px, py) in POCKETS) {
                    if (hypot(xs[i] - px, ys[i] - py) <= POCKET_RADIUS) {
                        pocketed[i] = true
                        vxs[i] = 0f
                        vys[i] = 0f
                        newlyPocketed.add(ids[i])
                        inPocket = true
                        break
                    }
                }
                if (inPocket) continue

                // Elastic table rail bounce
                if (xs[i] < BALL_RADIUS) {
                    xs[i] = BALL_RADIUS
                    vxs[i] = abs(vxs[i]) * COR_RAIL
                } else if (xs[i] > TABLE_W - BALL_RADIUS) {
                    xs[i] = TABLE_W - BALL_RADIUS
                    vxs[i] = -abs(vxs[i]) * COR_RAIL
                }
                if (ys[i] < BALL_RADIUS) {
                    ys[i] = BALL_RADIUS
                    vys[i] = abs(vys[i]) * COR_RAIL
                } else if (ys[i] > TABLE_H - BALL_RADIUS) {
                    ys[i] = TABLE_H - BALL_RADIUS
                    vys[i] = -abs(vys[i]) * COR_RAIL
                }
            }

            // 2. Pairwise elastic circle-circle collision impulse + overlap separation
            for (i in xs.indices) {
                if (pocketed[i]) continue
                for (j in i + 1 until xs.size) {
                    if (pocketed[j]) continue
                    val dx = xs[j] - xs[i]
                    val dy = ys[j] - ys[i]
                    val distSq = dx * dx + dy * dy
                    if (distSq < minDist * minDist && distSq > 1e-8f) {
                        val dist = sqrt(distSq)
                        val nx = dx / dist
                        val ny = dy / dist
                        // Separate overlap equally
                        val overlap = (minDist - dist) * 0.505f
                        xs[i] -= nx * overlap
                        ys[i] -= ny * overlap
                        xs[j] += nx * overlap
                        ys[j] += ny * overlap

                        // Normal relative velocity impulse (equal mass balls)
                        val rvx = vxs[j] - vxs[i]
                        val rvy = vys[j] - vys[i]
                        val velAlongNormal = rvx * nx + rvy * ny
                        if (velAlongNormal < 0f) {
                            val impulse = -(1f + COR_BALL) * velAlongNormal * 0.5f
                            vxs[i] -= impulse * nx
                            vys[i] -= impulse * ny
                            vxs[j] += impulse * nx
                            vys[j] += impulse * ny
                            collisionCount++
                        }
                    }
                }
            }
        }

        // 3. Apply realistic cloth friction once per frame
        var anyMoving = false
        for (i in xs.indices) {
            if (pocketed[i]) continue
            vxs[i] *= FRICTION_DAMPING
            vys[i] *= FRICTION_DAMPING
            val sp = hypot(vxs[i], vys[i])
            if (sp <= STOP_SPEED) {
                vxs[i] = 0f
                vys[i] = 0f
            } else {
                val nextSp = (sp - FRICTION_LINEAR * dt).coerceAtLeast(0f)
                if (nextSp <= STOP_SPEED) {
                    vxs[i] = 0f
                    vys[i] = 0f
                } else {
                    val scale = nextSp / sp
                    vxs[i] *= scale
                    vys[i] *= scale
                    anyMoving = true
                }
            }
        }

        val updatedBalls = state.balls.indices.map { i ->
            PoolBall(ids[i], xs[i], ys[i], vxs[i], vys[i], pocketed[i])
        }
        val allPocketedThisShot = state.pocketedThisShot + newlyPocketed
        val interim = state.copy(
            balls = updatedBalls,
            isMoving = anyMoving,
            pocketedThisShot = allPocketedThisShot
        )
        val finalState = if (!anyMoving) resolveShotEnd(interim) else interim
        return BilliardsStepResult(finalState, collisionCount, newlyPocketed)
    }

    /**
     * Enforces official 8-Ball Pool rules once all balls stop rolling.
     */
    fun resolveShotEnd(state: BilliardsState): BilliardsState {
        val p = state.currentPlayer
        val other = 1 - p
        val potted = state.pocketedThisShot
        val cueScratched = 0 in potted
        val eightPotted = 8 in potted

        // Respawn cue ball cleanly on foot spot if scratched
        var finalBalls = state.balls
        if (cueScratched) {
            var spawnX = TABLE_W * 0.5f
            val spawnY = TABLE_H * 0.77f
            // Shift slightly horizontally if another ball occupies exact spot
            while (finalBalls.any { !it.isCue && !it.pocketed && hypot(it.x - spawnX, it.y - spawnY) < BALL_RADIUS * 2.2f }) {
                spawnX = (spawnX + BALL_RADIUS * 2.3f).let { if (it > TABLE_W - 0.12f) 0.16f else it }
            }
            finalBalls = finalBalls.map { if (it.isCue) it.copy(x = spawnX, y = spawnY, vx = 0f, vy = 0f, pocketed = false) else it }
        }

        // Assign Solids / Stripes if table is still OPEN and a legal non-8 ball was pocketed without scratching
        var groups = state.playerGroups
        if (groups[p] == "OPEN" && !cueScratched) {
            val firstObj = potted.firstOrNull { it in 1..7 || it in 9..15 }
            if (firstObj != null) {
                val myGroup = if (firstObj in 1..7) "SOLIDS" else "STRIPES"
                val oppGroup = if (myGroup == "SOLIDS") "STRIPES" else "SOLIDS"
                groups = if (p == 0) listOf(myGroup, oppGroup) else listOf(oppGroup, myGroup)
            }
        }

        // Check remaining balls for active player's group
        val myGroup = groups[p]
        val remainingMyGroupBeforeEight = when (myGroup) {
            "SOLIDS" -> finalBalls.count { it.isSolid && !it.pocketed }
            "STRIPES" -> finalBalls.count { it.isStripe && !it.pocketed }
            else -> finalBalls.count { (it.isSolid || it.isStripe) && !it.pocketed }
        }

        // 8-Ball pocketed -> Immediate Match Resolution!
        if (eightPotted) {
            val legalEightWin = !cueScratched && myGroup != "OPEN" && remainingMyGroupBeforeEight == 0
            val matchWinner = if (legalEightWin) p else other
            val msg = when {
                legalEightWin && p == 0 -> "ضربة ذهبية! أسقطت الكرة 8 وفزت بمباراة البليارد!"
                legalEightWin -> "أسقط الخصم الكرة 8 وفاز بالمباراة!"
                cueScratched -> "خطأ (Scratch) مع الكرة 8 — فاز اللاعب الآخر!"
                else -> "سقطت الكرة 8 مبكراً قبل إنهاء المجموعة — فاز اللاعب الآخر!"
            }
            return state.copy(
                balls = finalBalls,
                playerGroups = groups,
                isMoving = false,
                pocketedThisShot = emptyList(),
                winner = matchWinner,
                statusAr = msg
            )
        }

        if (cueScratched) {
            return state.copy(
                balls = finalBalls,
                playerGroups = groups,
                currentPlayer = other,
                isMoving = false,
                pocketedThisShot = emptyList(),
                statusAr = "خطأ! سقطت الكرة البيضاء (Scratch) — ينتقل الدور للخصم"
            )
        }

        val pottedOwnBall = potted.any { id ->
            when (groups[p]) {
                "SOLIDS" -> id in 1..7
                "STRIPES" -> id in 9..15
                else -> id in 1..7 || id in 9..15
            }
        }

        return if (pottedOwnBall) {
            state.copy(
                balls = finalBalls,
                playerGroups = groups,
                currentPlayer = p,
                isMoving = false,
                pocketedThisShot = emptyList(),
                statusAr = if (p == 0) "إسقاط ممتاز! دور إضافي لك!" else "أسقط الخصم كرة ويكمل دوره!"
            )
        } else {
            state.copy(
                balls = finalBalls,
                playerGroups = groups,
                currentPlayer = other,
                isMoving = false,
                pocketedThisShot = emptyList(),
                statusAr = if (other == 0) "دورك الآن — وجّه العصا بدقة!" else "انتقل الدور إلى الخصم"
            )
        }
    }

    /**
     * Computes ghost-ball aim guide raycast from the cue ball along `angleRad`.
     */
    fun computeAimPreview(state: BilliardsState, angleRad: Float): AimGuide {
        val cue = state.balls.firstOrNull { it.isCue && !it.pocketed }
            ?: return AimGuide(TABLE_W * 0.5f, TABLE_H * 0.5f, null, TABLE_W * 0.5f, TABLE_H * 0.5f)
        val dx = cos(angleRad)
        val dy = sin(angleRad)
        var bestT = 2.5f
        var hitBall: PoolBall? = null

        // Check rail intersection bounds
        if (dx < -1e-5f) bestT = minOf(bestT, (BALL_RADIUS - cue.x) / dx)
        if (dx > 1e-5f) bestT = minOf(bestT, (TABLE_W - BALL_RADIUS - cue.x) / dx)
        if (dy < -1e-5f) bestT = minOf(bestT, (BALL_RADIUS - cue.y) / dy)
        if (dy > 1e-5f) bestT = minOf(bestT, (TABLE_H - BALL_RADIUS - cue.y) / dy)

        // Check ray vs circle (radius = 2 * BALL_RADIUS) for every active object ball
        val hitRad = BALL_RADIUS * 2f
        for (b in state.balls) {
            if (b.isCue || b.pocketed) continue
            val ocx = cue.x - b.x
            val ocy = cue.y - b.y
            val bTerm = ocx * dx + ocy * dy
            val cTerm = ocx * ocx + ocy * ocy - hitRad * hitRad
            val disc = bTerm * bTerm - cTerm
            if (disc >= 0f) {
                val t = -bTerm - sqrt(disc)
                if (t > 0.001f && t < bestT) {
                    bestT = t
                    hitBall = b
                }
            }
        }

        val hitX = cue.x + dx * bestT
        val hitY = cue.y + dy * bestT
        return if (hitBall != null) {
            val nx = hitBall.x - hitX
            val ny = hitBall.y - hitY
            val len = hypot(nx, ny).coerceAtLeast(1e-4f)
            AimGuide(
                hitX = hitX,
                hitY = hitY,
                targetBallId = hitBall.id,
                deflectX = hitBall.x + (nx / len) * 0.24f,
                deflectY = hitBall.y + (ny / len) * 0.24f
            )
        } else {
            AimGuide(hitX, hitY, null, hitX, hitY)
        }
    }

    /**
     * AI Shot Solver: picks the cleanest legal target ball + pocket alignment and returns (angleRad, power).
     */
    fun computeAiShot(state: BilliardsState, aiPlayer: Int = 1, rng: Random = Random): Pair<Float, Float> {
        val cue = state.balls.firstOrNull { it.isCue && !it.pocketed } ?: return (-PI / 2).toFloat() to 0.7f
        val myGroup = state.playerGroups[aiPlayer]
        val groupTargets = state.balls.filter { b ->
            !b.pocketed && when (myGroup) {
                "SOLIDS" -> b.isSolid
                "STRIPES" -> b.isStripe
                else -> b.isSolid || b.isStripe
            }
        }
        val targets = groupTargets.ifEmpty { state.balls.filter { it.isEight && !it.pocketed } }
        if (targets.isEmpty()) return (-PI / 2).toFloat() to 0.7f

        var bestAngle = atan2(targets.first().y - cue.y, targets.first().x - cue.x)
        var bestPower = 0.65f
        var bestScore = Float.NEGATIVE_INFINITY

        for (t in targets) {
            for ((px, py) in POCKETS) {
                val toPktX = px - t.x
                val toPktY = py - t.y
                val distToPkt = hypot(toPktX, toPktY).coerceAtLeast(0.01f)
                val ghostX = t.x - (toPktX / distToPkt) * (BALL_RADIUS * 2f)
                val ghostY = t.y - (toPktY / distToPkt) * (BALL_RADIUS * 2f)
                val toGhostX = ghostX - cue.x
                val toGhostY = ghostY - cue.y
                val distToGhost = hypot(toGhostX, toGhostY).coerceAtLeast(0.01f)
                val dot = ((toGhostX / distToGhost) * (toPktX / distToPkt)) + ((toGhostY / distToGhost) * (toPktY / distToPkt))
                if (dot <= 0.18f) continue // acute cut impossible
                val score = dot * 3.0f - distToPkt - distToGhost * 0.6f
                if (score > bestScore) {
                    bestScore = score
                    bestAngle = atan2(toGhostY, toGhostX) + (rng.nextFloat() - 0.5f) * 0.045f
                    bestPower = ((distToGhost + distToPkt) * 0.45f + 0.35f).coerceIn(0.35f, 0.88f)
                }
            }
        }
        return bestAngle to bestPower
    }

    fun toJson(state: BilliardsState): String = gson.toJson(state)
    fun fromJson(json: String): BilliardsState? = runCatching { gson.fromJson(json, BilliardsState::class.java) }.getOrNull()
}
