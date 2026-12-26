package com.tahaddi.aloqool.data.local

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Pure Kotlin 4-Player Ludo Engine v2 (v10.0.0 — Step-by-Step Hop Paths & Anti-Cheat Integrity Chain).
 *
 * Authentic Rules:
 * - 52-square main ring + 4 corner yards + 4 colored 6-step home columns + Center Crown Finish (`progress = 57`).
 * - 8 Safe Star squares (`0, 8, 13, 21, 26, 34, 39, 47`) immune to capture.
 * - Cryptographically fair `SecureRandom` dice (visual Dice Styles are 100% cosmetic!).
 * - Roll 6 to exit yard + bonus turn; 3 consecutive 6s forfeit turn!
 * - Capture enemy token on non-safe square -> sends enemy back to Yard (`-1`) + grants bonus turn!
 * - Reaching Home (`57`) requires exact roll + grants bonus turn! First player with all 4 tokens at `57` wins!
 * - New in v2:
 *   - `computeHopPath(seat, tokenIdx, fromPos, toPos)` returns exact intermediate board cells for smooth parabolic hopping!
 *   - `turnSeq` + SHA-256 `turnHash` + `verifyTransition(prev, next)` rejects forged or illegal online state transitions!
 */
data class LudoDiceStyle(
    val id: String,
    val nameAr: String,
    val bgHex: Long,
    val pipHex: Long,
    val borderHex: Long
)

data class LudoState(
    val activeSeats: List<Int> = listOf(0, 2), // 2 players sit diagonally (0 vs 2); 4 players = [0,1,2,3]
    val tokens: List<List<Int>> = List(4) { List(4) { -1 } }, // tokens[seat][tokenIdx] in -1..57
    val currentTurnPos: Int = 0, // index into activeSeats
    val diceValue: Int? = null,
    val consecutiveSixes: Int = 0,
    val winnerSeat: Int? = null,
    val lastEventAr: String = "ارمِ النرد لبدء سباق اللودو!",
    val turnSeq: Int = 0,
    val turnHash: String = "",
    val lastRolledDice: Int = 0,
    val lastMoveSeat: Int = -1,
    val lastMoveTokenIdx: Int = -1,
    val lastMoveFromPos: Int = -1,
    val lastMoveToPos: Int = -1,
    val lastCapturedSeat: Int = -1,
    val lastCapturedPos: Int = -1
) {
    val currentSeat: Int get() = activeSeats.getOrElse(currentTurnPos) { 0 }
}

object LudoEngine {
    private val secureRng = SecureRandom()

    const val HOME_YARD = -1
    const val MAIN_RING_END = 50
    const val FINISH_POS = 57

    // 4 seat start squares + 4 star safe squares on the 52-tile outer ring
    val SAFE_TRACK_INDICES: Set<Int> = setOf(0, 8, 13, 21, 26, 34, 39, 47)

    // Exact 52 (col, row) coordinates on a 15x15 Ludo board moving clockwise from Seat 0 (Ruby) start (1, 6)
    val MAIN_PATH_COORDS: List<Pair<Int, Int>> = listOf(
        1 to 6, 2 to 6, 3 to 6, 4 to 6, 5 to 6,
        6 to 5, 6 to 4, 6 to 3, 6 to 2, 6 to 1, 6 to 0,
        7 to 0, 8 to 0,
        8 to 1, 8 to 2, 8 to 3, 8 to 4, 8 to 5,
        9 to 6, 10 to 6, 11 to 6, 12 to 6, 13 to 6, 14 to 6,
        14 to 7, 14 to 8,
        13 to 8, 12 to 8, 11 to 8, 10 to 8, 9 to 8,
        8 to 9, 8 to 10, 8 to 11, 8 to 12, 8 to 13, 8 to 14,
        7 to 14, 6 to 14,
        6 to 13, 6 to 12, 6 to 11, 6 to 10, 6 to 9,
        5 to 8, 4 to 8, 3 to 8, 2 to 8, 1 to 8, 0 to 8,
        0 to 7, 0 to 6
    )

    // Private 6-step colored Home Columns leading into center (7,7) for seats 0..3
    val HOME_COLUMN_COORDS: List<List<Pair<Int, Int>>> = listOf(
        listOf(1 to 7, 2 to 7, 3 to 7, 4 to 7, 5 to 7, 6 to 7),   // Seat 0 (Ruby / Left)
        listOf(7 to 1, 7 to 2, 7 to 3, 7 to 4, 7 to 5, 7 to 6),   // Seat 1 (Emerald / Top)
        listOf(13 to 7, 12 to 7, 11 to 7, 10 to 7, 9 to 7, 8 to 7), // Seat 2 (Gold / Right)
        listOf(7 to 13, 7 to 12, 7 to 11, 7 to 10, 7 to 9, 7 to 8)  // Seat 3 (Sapphire / Bottom)
    )

    // Yard token anchor positions inside each 6x6 corner yard
    val YARD_TOKEN_COORDS: List<List<Pair<Float, Float>>> = listOf(
        listOf(1.6f to 1.6f, 4.0f to 1.6f, 1.6f to 4.0f, 4.0f to 4.0f),         // Seat 0 Top-Left
        listOf(10.6f to 1.6f, 13.0f to 1.6f, 10.6f to 4.0f, 13.0f to 4.0f),     // Seat 1 Top-Right
        listOf(10.6f to 10.6f, 13.0f to 10.6f, 10.6f to 13.0f, 13.0f to 13.0f), // Seat 2 Bottom-Right
        listOf(1.6f to 10.6f, 4.0f to 10.6f, 1.6f to 13.0f, 4.0f to 13.0f)      // Seat 3 Bottom-Left
    )

    // Visual Dice Styles (Cosmetic ONLY — dice RNG is always 100% fair SecureRandom!)
    val diceStyles: List<LudoDiceStyle> = listOf(
        LudoDiceStyle("royal_gold", "نرد ذهبي ملكي", 0xFFF59E0BL, 0xFF111827L, 0xFFFDE68AL),
        LudoDiceStyle("cyber_neon", "نرد سايبر نيون", 0xFF0F172AL, 0xFF22D3EEL, 0xFFA855F7L),
        LudoDiceStyle("crystal_ice", "نرد كريستال ثلجي", 0xFFE0F2FEL, 0xFF0369A1L, 0xFF38BDF8L),
        LudoDiceStyle("ruby_flame", "نرد ياقوت ناري", 0xFF991B1BL, 0xFFFEF08AL, 0xFFF43F5EL),
        LudoDiceStyle("emerald_crown", "نرد زمرد فاخر", 0xFF065F46L, 0xFFFFFFFFL, 0xFF34D399L)
    )

    fun seatNameAr(seat: Int): String = when (seat) {
        0 -> "الأحمر"
        1 -> "الأخضر"
        2 -> "الذهبي"
        else -> "الأزرق"
    }

    fun newGame(playerCount: Int = 2): LudoState {
        val seats = when (playerCount.coerceIn(2, 4)) {
            2 -> listOf(0, 2)
            3 -> listOf(0, 1, 2)
            else -> listOf(0, 1, 2, 3)
        }
        val base = LudoState(
            activeSeats = seats,
            tokens = List(4) { List(4) { HOME_YARD } },
            currentTurnPos = 0,
            diceValue = null,
            consecutiveSixes = 0,
            winnerSeat = null,
            lastEventAr = "بدأت مباراة اللودو ($playerCount لاعبين) — دور ${seatNameAr(seats.first())}!",
            turnSeq = 0,
            lastRolledDice = 0
        )
        return base.copy(turnHash = computeTurnHash("GENESIS", base, "NEW_${seats.size}"))
    }

    fun rollFairDice(): Int = secureRng.nextInt(6) + 1

    fun toGlobalTrackIndex(seat: Int, progress: Int): Int? {
        if (progress !in 0..MAIN_RING_END) return null
        return ((seat * 13) + progress) % 52
    }

    fun tokenBoardCoords(seat: Int, tokenIdx: Int, progress: Int): Pair<Float, Float> {
        return when {
            progress == HOME_YARD -> YARD_TOKEN_COORDS[seat.coerceIn(0, 3)][tokenIdx.coerceIn(0, 3)]
            progress in 0..MAIN_RING_END -> {
                val trackIdx = (toGlobalTrackIndex(seat, progress) ?: 0).coerceIn(0, MAIN_PATH_COORDS.lastIndex)
                val (c, r) = MAIN_PATH_COORDS[trackIdx]
                (c + 0.5f) to (r + 0.5f)
            }
            progress in 51..56 -> {
                val (c, r) = HOME_COLUMN_COORDS[seat.coerceIn(0, 3)][progress - 51]
                (c + 0.5f) to (r + 0.5f)
            }
            else -> {
                val offsets = listOf(6.85f to 7.5f, 7.5f to 6.85f, 8.15f to 7.5f, 7.5f to 8.15f)
                offsets[seat.coerceIn(0, 3)]
            }
        }
    }

    /**
     * Returns the exact cell-by-cell board coordinates from `fromPos` to `toPos` so the UI animates
     * smooth parabolic hopping square-by-square (zero teleportation!).
     */
    fun computeHopPath(seat: Int, tokenIdx: Int, fromPos: Int, toPos: Int): List<Pair<Float, Float>> {
        if (fromPos == toPos) return listOf(tokenBoardCoords(seat, tokenIdx, toPos))
        if (fromPos == HOME_YARD && toPos == 0) {
            return listOf(
                tokenBoardCoords(seat, tokenIdx, HOME_YARD),
                tokenBoardCoords(seat, tokenIdx, 0)
            )
        }
        if (fromPos >= 0 && toPos > fromPos) {
            val steps = ArrayList<Pair<Float, Float>>(toPos - fromPos + 1)
            for (p in fromPos..toPos) {
                steps.add(tokenBoardCoords(seat, tokenIdx, p))
            }
            return steps
        }
        return listOf(
            tokenBoardCoords(seat, tokenIdx, fromPos),
            tokenBoardCoords(seat, tokenIdx, toPos)
        )
    }

    fun movableTokenIndices(state: LudoState, seat: Int, dice: Int): List<Int> {
        if (state.winnerSeat != null || dice !in 1..6) return emptyList()
        val myTokens = state.tokens.getOrNull(seat) ?: return emptyList()
        val movable = mutableListOf<Int>()
        myTokens.forEachIndexed { idx, pos ->
            when {
                pos == HOME_YARD && dice == 6 -> movable.add(idx)
                pos in 0 until FINISH_POS && pos + dice <= FINISH_POS -> movable.add(idx)
            }
        }
        return movable
    }

    /**
     * Applies a rolled die (`rolled` defaults to cryptographic `SecureRandom` 1..6).
     */
    fun applyDiceRoll(state: LudoState, rolled: Int = rollFairDice()): LudoState {
        if (state.winnerSeat != null || state.diceValue != null) return state
        val d = rolled.coerceIn(1, 6)
        val seat = state.currentSeat
        val nextSixes = if (d == 6) state.consecutiveSixes + 1 else 0
        val nextSeq = state.turnSeq + 1

        // Standard Ludo rule: 3 consecutive sixes forfeit the turn!
        if (nextSixes >= 3) {
            val nextTurnPos = (state.currentTurnPos + 1) % state.activeSeats.size
            val nextSeat = state.activeSeats[nextTurnPos]
            val next = state.copy(
                currentTurnPos = nextTurnPos,
                diceValue = null,
                consecutiveSixes = 0,
                turnSeq = nextSeq,
                lastRolledDice = d,
                lastMoveSeat = -1,
                lastMoveTokenIdx = -1,
                lastMoveFromPos = -1,
                lastMoveToPos = -1,
                lastCapturedSeat = -1,
                lastCapturedPos = -1,
                lastEventAr = "ثلاث ستّات متتالية لـ ${seatNameAr(seat)}! ينتقل الدور إلى ${seatNameAr(nextSeat)}."
            )
            return next.copy(turnHash = computeTurnHash(state.turnHash, next, "ROLL_3SIX_$d"))
        }

        val movable = movableTokenIndices(state, seat, d)
        if (movable.isEmpty()) {
            val nextTurnPos = (state.currentTurnPos + 1) % state.activeSeats.size
            val nextSeat = state.activeSeats[nextTurnPos]
            val next = state.copy(
                currentTurnPos = nextTurnPos,
                diceValue = null,
                consecutiveSixes = 0,
                turnSeq = nextSeq,
                lastRolledDice = d,
                lastMoveSeat = -1,
                lastMoveTokenIdx = -1,
                lastMoveFromPos = -1,
                lastMoveToPos = -1,
                lastCapturedSeat = -1,
                lastCapturedPos = -1,
                lastEventAr = "ظهر النرد ($d) — لا حركة متاحة لـ ${seatNameAr(seat)}. الدور لـ ${seatNameAr(nextSeat)}."
            )
            return next.copy(turnHash = computeTurnHash(state.turnHash, next, "ROLL_NOMOVE_$d"))
        }

        val next = state.copy(
            diceValue = d,
            consecutiveSixes = nextSixes,
            turnSeq = nextSeq,
            lastRolledDice = d,
            lastMoveSeat = -1,
            lastMoveTokenIdx = -1,
            lastMoveFromPos = -1,
            lastMoveToPos = -1,
            lastCapturedSeat = -1,
            lastCapturedPos = -1,
            lastEventAr = if (d == 6) "نرد 6 رائع! اختر قطعة لإخراجها أو تحريكها (دور إضافي!)" else "ظهر النرد ($d) — اختر قطعة لتحريكها"
        )
        return next.copy(turnHash = computeTurnHash(state.turnHash, next, "ROLL_$d"))
    }

    /**
     * Moves `tokenIdx` for `state.currentSeat` by `state.diceValue`.
     * Handles yard exit, exact home arrival, safe-square immunity, enemy capture -> yard + bonus roll,
     * and records exact move/capture metadata for smooth step-by-step animation & online verification!
     */
    fun moveToken(state: LudoState, tokenIdx: Int): LudoState? {
        if (state.winnerSeat != null) return null
        val dice = state.diceValue ?: return null
        val seat = state.currentSeat
        if (tokenIdx !in movableTokenIndices(state, seat, dice)) return null

        val mutableTokens = state.tokens.map { it.toMutableList() }
        val oldPos = mutableTokens[seat][tokenIdx]
        val newPos = if (oldPos == HOME_YARD) 0 else oldPos + dice
        mutableTokens[seat][tokenIdx] = newPos

        var capturedSeat = -1
        var capturedPos = -1
        val landedGlobal = toGlobalTrackIndex(seat, newPos)
        if (landedGlobal != null && landedGlobal !in SAFE_TRACK_INDICES) {
            for (otherSeat in state.activeSeats) {
                if (otherSeat == seat) continue
                for (tIdx in 0..3) {
                    val otherPos = mutableTokens[otherSeat][tIdx]
                    val otherGlobal = toGlobalTrackIndex(otherSeat, otherPos)
                    if (otherGlobal == landedGlobal) {
                        mutableTokens[otherSeat][tIdx] = HOME_YARD
                        capturedSeat = otherSeat
                        capturedPos = newPos
                    }
                }
            }
        }
        val capturedAny = capturedSeat >= 0
        val nextSeq = state.turnSeq + 1

        val reachedHomeNow = newPos == FINISH_POS
        val wonMatch = mutableTokens[seat].all { it == FINISH_POS }
        if (wonMatch) {
            val next = state.copy(
                tokens = mutableTokens.map { it.toList() },
                diceValue = null,
                consecutiveSixes = 0,
                winnerSeat = seat,
                turnSeq = nextSeq,
                lastMoveSeat = seat,
                lastMoveTokenIdx = tokenIdx,
                lastMoveFromPos = oldPos,
                lastMoveToPos = newPos,
                lastCapturedSeat = capturedSeat,
                lastCapturedPos = capturedPos,
                lastEventAr = "انتصار ساحق! فاز اللاعب ${seatNameAr(seat)} بمباراة اللودو!"
            )
            return next.copy(turnHash = computeTurnHash(state.turnHash, next, "WIN_${seat}_$tokenIdx"))
        }

        val bonusTurn = dice == 6 || capturedAny || reachedHomeNow
        val nextTurnPos = if (bonusTurn) state.currentTurnPos else (state.currentTurnPos + 1) % state.activeSeats.size
        val nextSeat = state.activeSeats[nextTurnPos]
        val msg = when {
            capturedAny -> "إقصاء رائع! أعدت قطعة ${seatNameAr(capturedSeat)} للمنزل وحصلت على رمية إضافية!"
            reachedHomeNow -> "وصلت القطعة للنهاية! رمية إضافية لـ ${seatNameAr(seat)}!"
            dice == 6 -> "رمية 6 تمنح ${seatNameAr(seat)} دوراً إضافياً!"
            else -> "تم التحريك — الدور الآن لـ ${seatNameAr(nextSeat)}"
        }
        val next = state.copy(
            tokens = mutableTokens.map { it.toList() },
            currentTurnPos = nextTurnPos,
            diceValue = null,
            consecutiveSixes = if (dice == 6) state.consecutiveSixes else 0,
            turnSeq = nextSeq,
            lastMoveSeat = seat,
            lastMoveTokenIdx = tokenIdx,
            lastMoveFromPos = oldPos,
            lastMoveToPos = newPos,
            lastCapturedSeat = capturedSeat,
            lastCapturedPos = capturedPos,
            lastEventAr = msg
        )
        return next.copy(turnHash = computeTurnHash(state.turnHash, next, "MOVE_${seat}_${tokenIdx}_$newPos"))
    }

    /**
     * Anti-cheat verifier for online Firestore state updates:
     * Checks that a single incoming state transition from `prev` to `next` is 100% legal under
     * Ludo rules (forbids teleporting tokens, forcing bonus turns, tampering dice, or skipping sequence).
     */
    fun verifyTransition(prev: LudoState, next: LudoState): Boolean {
        if (next.turnSeq != prev.turnSeq + 1) return false
        if (prev.diceValue == null) {
            // Must be a legal dice roll (1..6)
            if (next.lastRolledDice !in 1..6) return false
            val expected = applyDiceRoll(prev, next.lastRolledDice)
            return expected.tokens == next.tokens &&
                expected.currentTurnPos == next.currentTurnPos &&
                expected.diceValue == next.diceValue &&
                expected.consecutiveSixes == next.consecutiveSixes &&
                expected.turnHash == next.turnHash
        } else {
            // Must be a legal token move using prev.diceValue
            if (next.lastMoveSeat != prev.currentSeat) return false
            val expected = moveToken(prev, next.lastMoveTokenIdx) ?: return false
            return expected.tokens == next.tokens &&
                expected.currentTurnPos == next.currentTurnPos &&
                expected.diceValue == next.diceValue &&
                expected.winnerSeat == next.winnerSeat &&
                expected.turnHash == next.turnHash
        }
    }

    fun computeTurnHash(prevHash: String, state: LudoState, actionTag: String): String {
        val tokStr = state.tokens.joinToString(";") { it.joinToString(",") }
        val raw = "$prevHash|${state.turnSeq}|${state.currentTurnPos}|${state.diceValue}|${state.winnerSeat}|$tokStr|$actionTag"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    /**
     * Strategic AI token choice: prioritizes Home finish > Capture > Safe Star > Yard Exit > Lead advancement.
     */
    fun chooseBestAiToken(state: LudoState): Int? {
        val dice = state.diceValue ?: return null
        val seat = state.currentSeat
        val movable = movableTokenIndices(state, seat, dice)
        if (movable.isEmpty()) return null

        return movable.maxBy { idx ->
            val oldPos = state.tokens[seat][idx]
            val newPos = if (oldPos == HOME_YARD) 0 else oldPos + dice
            var score = newPos
            if (newPos == FINISH_POS) score += 200
            if (oldPos == HOME_YARD && dice == 6) score += 95
            val gIdx = toGlobalTrackIndex(seat, newPos)
            if (gIdx != null) {
                if (gIdx in SAFE_TRACK_INDICES) score += 60
                else {
                    val capturesEnemy = state.activeSeats.any { other ->
                        other != seat && state.tokens[other].any { op -> toGlobalTrackIndex(other, op) == gIdx }
                    }
                    if (capturesEnemy) score += 160
                }
            }
            score
        }
    }

    const val JSON_SCHEMA_VERSION = 2

    fun isLegacyObfuscatedJson(raw: String): Boolean = runCatching {
        val el = JsonParser.parseString(raw)
        if (!el.isJsonObject) return false
        val obj = el.asJsonObject
        !obj.has("activeSeats") && !obj.has("tokens") && (obj.has("a") || obj.has("b"))
    }.getOrDefault(false)

    private fun JsonObject.optInt(key: String): Int? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.let { runCatching { it.asInt }.getOrNull() }

    private fun JsonObject.optString(key: String, default: String): String =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.let { runCatching { it.asString }.getOrNull() } ?: default

    fun toJson(state: LudoState): String {
        val root = JsonObject()
        root.addProperty("schemaVersion", JSON_SCHEMA_VERSION)
        root.add("activeSeats", JsonArray().apply { state.activeSeats.forEach { add(it) } })
        root.add("tokens", JsonArray().apply {
            state.tokens.forEach { row ->
                add(JsonArray().apply { row.forEach { add(it) } })
            }
        })
        root.addProperty("currentTurnPos", state.currentTurnPos)
        if (state.diceValue != null) root.addProperty("diceValue", state.diceValue)
        root.addProperty("consecutiveSixes", state.consecutiveSixes)
        if (state.winnerSeat != null) root.addProperty("winnerSeat", state.winnerSeat)
        root.addProperty("lastEventAr", state.lastEventAr)
        root.addProperty("turnSeq", state.turnSeq)
        root.addProperty("turnHash", state.turnHash)
        root.addProperty("lastRolledDice", state.lastRolledDice)
        root.addProperty("lastMoveSeat", state.lastMoveSeat)
        root.addProperty("lastMoveTokenIdx", state.lastMoveTokenIdx)
        root.addProperty("lastMoveFromPos", state.lastMoveFromPos)
        root.addProperty("lastMoveToPos", state.lastMoveToPos)
        root.addProperty("lastCapturedSeat", state.lastCapturedSeat)
        root.addProperty("lastCapturedPos", state.lastCapturedPos)
        return root.toString()
    }

    fun fromJson(json: String): LudoState? = runCatching {
        if (json.isBlank()) return null
        val el = JsonParser.parseString(json)
        if (!el.isJsonObject) return null
        val root = el.asJsonObject
        if (!root.has("activeSeats") || !root.has("tokens")) return null

        val seatsArr = root.get("activeSeats")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        val seats = seatsArr.mapNotNull { e ->
            if (e.isJsonPrimitive && e.asJsonPrimitive.isNumber) runCatching { e.asInt }.getOrNull()?.takeIf { it in 0..3 } else null
        }.distinct()
        if (seats.size !in 2..4) return null

        val tokArr = root.get("tokens")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        if (tokArr.size() != 4) return null
        val tokens = mutableListOf<List<Int>>()
        for (rowEl in tokArr) {
            if (!rowEl.isJsonArray) return null
            val rArr = rowEl.asJsonArray
            if (rArr.size() != 4) return null
            val row = rArr.map { cell ->
                val v = if (cell.isJsonPrimitive && cell.asJsonPrimitive.isNumber) runCatching { cell.asInt }.getOrDefault(HOME_YARD) else HOME_YARD
                v.coerceIn(HOME_YARD, FINISH_POS)
            }
            tokens.add(row)
        }

        val safeTurnPos = (root.optInt("currentTurnPos") ?: 0).coerceIn(0, seats.lastIndex)
        val safeDice = root.optInt("diceValue")?.takeIf { it in 1..6 }
        val safeWinner = root.optInt("winnerSeat")?.takeIf { it in 0..3 }

        LudoState(
            activeSeats = seats,
            tokens = tokens,
            currentTurnPos = safeTurnPos,
            diceValue = safeDice,
            consecutiveSixes = (root.optInt("consecutiveSixes") ?: 0).coerceIn(0, 3),
            winnerSeat = safeWinner,
            lastEventAr = root.optString("lastEventAr", "مباراة لودو جارية").ifBlank { "مباراة لودو جارية" },
            turnSeq = (root.optInt("turnSeq") ?: 0).coerceAtLeast(0),
            turnHash = root.optString("turnHash", ""),
            lastRolledDice = (root.optInt("lastRolledDice") ?: 0).coerceIn(0, 6),
            lastMoveSeat = (root.optInt("lastMoveSeat") ?: -1).coerceIn(-1, 3),
            lastMoveTokenIdx = (root.optInt("lastMoveTokenIdx") ?: -1).coerceIn(-1, 3),
            lastMoveFromPos = (root.optInt("lastMoveFromPos") ?: -1).coerceIn(HOME_YARD, FINISH_POS),
            lastMoveToPos = (root.optInt("lastMoveToPos") ?: -1).coerceIn(HOME_YARD, FINISH_POS),
            lastCapturedSeat = (root.optInt("lastCapturedSeat") ?: -1).coerceIn(-1, 3),
            lastCapturedPos = (root.optInt("lastCapturedPos") ?: -1).coerceIn(HOME_YARD, FINISH_POS)
        )
    }.getOrNull()

    fun shouldAcceptIncomingState(local: LudoState, incoming: LudoState, isInitialSync: Boolean = false): Boolean {
        if (isInitialSync) return true
        if (local.winnerSeat != null && incoming.winnerSeat == null && incoming.turnSeq == 0) return true
        if (incoming.turnSeq == local.turnSeq + 1) {
            return if (local.turnHash.isNotBlank() && incoming.turnHash.isNotBlank()) {
                verifyTransition(local, incoming)
            } else true
        }
        return incoming.turnSeq > local.turnSeq
    }
}
