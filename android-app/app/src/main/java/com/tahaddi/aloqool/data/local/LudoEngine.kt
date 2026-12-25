package com.tahaddi.aloqool.data.local

import com.google.gson.Gson
import java.security.SecureRandom

/**
 * Pure Kotlin 4-Player Ludo Engine (Phase 7 — Original Branded Tahaddi Aloqool Rules, JVM Unit-Testable).
 * - 52-square main ring + 4 home yards + 4 colored 6-step home columns + Center Crown Finish (`progress = 57`).
 * - 8 Safe Star squares (`0, 8, 13, 21, 26, 34, 39, 47`) immune to capture.
 * - Cryptographically fair `SecureRandom` dice (ZERO rigging — visual Dice Styles only!).
 * - Roll 6 to exit yard + bonus turn; 3 consecutive 6s forfeit turn!
 * - Capture enemy token on non-safe square -> sends enemy back to Yard (`-1`) + grants bonus turn!
 * - Reaching Home (`57`) requires exact roll + grants bonus turn!
 * - First player to get all 4 tokens to `57` wins!
 * - Supports 2, 3, or 4 players + Strategic AI + JSON serialization for Firestore `game_rooms`.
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
    val lastEventAr: String = "ارمِ النرد لبدء سباق اللودو!"
) {
    val currentSeat: Int get() = activeSeats.getOrElse(currentTurnPos) { 0 }
}

object LudoEngine {
    private val gson = Gson()
    private val secureRng = SecureRandom()

    const val HOME_YARD = -1
    const val MAIN_RING_END = 50
    const val FINISH_POS = 57

    // 4 seat start squares + 4 star safe squares on the 52-tile outer ring
    val SAFE_TRACK_INDICES: Set<Int> = setOf(0, 8, 13, 21, 26, 34, 39, 47)

    // Exact 52 (col, row) coordinates on a 15x15 Ludo board moving clockwise from Seat 0 (Red) start (1, 6)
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
        listOf(1 to 7, 2 to 7, 3 to 7, 4 to 7, 5 to 7, 6 to 7), // Seat 0 (Ruby / Left)
        listOf(7 to 1, 7 to 2, 7 to 3, 7 to 4, 7 to 5, 7 to 6), // Seat 1 (Emerald / Top)
        listOf(13 to 7, 12 to 7, 11 to 7, 10 to 7, 9 to 7, 8 to 7), // Seat 2 (Gold / Right)
        listOf(7 to 13, 7 to 12, 7 to 11, 7 to 10, 7 to 9, 7 to 8)  // Seat 3 (Sapphire / Bottom)
    )

    // Yard token anchor positions inside each 6x6 corner yard
    val YARD_TOKEN_COORDS: List<List<Pair<Float, Float>>> = listOf(
        listOf(1.6f to 1.6f, 4.0f to 1.6f, 1.6f to 4.0f, 4.0f to 4.0f),       // Seat 0 Top-Left
        listOf(10.6f to 1.6f, 13.0f to 1.6f, 10.6f to 4.0f, 13.0f to 4.0f),   // Seat 1 Top-Right
        listOf(10.6f to 10.6f, 13.0f to 10.6f, 10.6f to 13.0f, 13.0f to 13.0f), // Seat 2 Bottom-Right
        listOf(1.6f to 10.6f, 4.0f to 10.6f, 1.6f to 13.0f, 4.0f to 13.0f)    // Seat 3 Bottom-Left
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
        return LudoState(
            activeSeats = seats,
            tokens = List(4) { List(4) { HOME_YARD } },
            currentTurnPos = 0,
            diceValue = null,
            consecutiveSixes = 0,
            winnerSeat = null,
            lastEventAr = "بدأت مباراة اللودو ($playerCount لاعبين) — دور ${seatNameAr(seats.first())}!"
        )
    }

    fun rollFairDice(): Int = secureRng.nextInt(6) + 1

    fun toGlobalTrackIndex(seat: Int, progress: Int): Int? {
        if (progress !in 0..MAIN_RING_END) return null
        return ((seat * 13) + progress) % 52
    }

    fun tokenBoardCoords(seat: Int, tokenIdx: Int, progress: Int): Pair<Float, Float> {
        return when {
            progress == HOME_YARD -> YARD_TOKEN_COORDS[seat][tokenIdx]
            progress in 0..MAIN_RING_END -> {
                val trackIdx = toGlobalTrackIndex(seat, progress)!!
                val (c, r) = MAIN_PATH_COORDS[trackIdx]
                (c + 0.5f) to (r + 0.5f)
            }
            progress in 51..56 -> {
                val (c, r) = HOME_COLUMN_COORDS[seat][progress - 51]
                (c + 0.5f) to (r + 0.5f)
            }
            else -> {
                // Finished inside center trophy zone
                val offsets = listOf(6.9f to 7.0f, 7.5f to 6.9f, 8.1f to 7.5f, 7.5f to 8.1f)
                offsets[seat.coerceIn(0, 3)]
            }
        }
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
     * Applies a rolled die (`forcedDice` supported strictly for deterministic JUnit testing;
     * production UI always calls `rollFairDice()`!).
     */
    fun applyDiceRoll(state: LudoState, rolled: Int = rollFairDice()): LudoState {
        if (state.winnerSeat != null || state.diceValue != null) return state
        val d = rolled.coerceIn(1, 6)
        val seat = state.currentSeat
        val nextSixes = if (d == 6) state.consecutiveSixes + 1 else 0

        // Standard Ludo rule: 3 consecutive sixes forfeit the turn!
        if (nextSixes >= 3) {
            val nextTurnPos = (state.currentTurnPos + 1) % state.activeSeats.size
            val nextSeat = state.activeSeats[nextTurnPos]
            return state.copy(
                currentTurnPos = nextTurnPos,
                diceValue = null,
                consecutiveSixes = 0,
                lastEventAr = "ثلاث ستّات متتالية لـ ${seatNameAr(seat)}! ينتقل الدور إلى ${seatNameAr(nextSeat)}."
            )
        }

        val movable = movableTokenIndices(state, seat, d)
        if (movable.isEmpty()) {
            val nextTurnPos = (state.currentTurnPos + 1) % state.activeSeats.size
            val nextSeat = state.activeSeats[nextTurnPos]
            return state.copy(
                currentTurnPos = nextTurnPos,
                diceValue = null,
                consecutiveSixes = 0,
                lastEventAr = "ظهر النرد ($d) — لا حركة متاحة لـ ${seatNameAr(seat)}. الدور لـ ${seatNameAr(nextSeat)}."
            )
        }

        return state.copy(
            diceValue = d,
            consecutiveSixes = nextSixes,
            lastEventAr = if (d == 6) "نرد 6 رائع! اختر قطعة لإخراجها أو تحريكها (دور إضافي!)" else "ظهر النرد ($d) — اختر قطعة لتحريكها"
        )
    }

    /**
     * Moves `tokenIdx` for `state.currentSeat` by `state.diceValue`.
     * Handles yard exit, exact home arrival, safe-square immunity, enemy capture -> yard + bonus roll!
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

        var capturedAny = false
        val landedGlobal = toGlobalTrackIndex(seat, newPos)
        if (landedGlobal != null && landedGlobal !in SAFE_TRACK_INDICES) {
            for (otherSeat in state.activeSeats) {
                if (otherSeat == seat) continue
                for (tIdx in 0..3) {
                    val otherGlobal = toGlobalTrackIndex(otherSeat, mutableTokens[otherSeat][tIdx])
                    if (otherGlobal == landedGlobal) {
                        mutableTokens[otherSeat][tIdx] = HOME_YARD
                        capturedAny = true
                    }
                }
            }
        }

        val reachedHomeNow = newPos == FINISH_POS
        val wonMatch = mutableTokens[seat].all { it == FINISH_POS }
        if (wonMatch) {
            return state.copy(
                tokens = mutableTokens.map { it.toList() },
                diceValue = null,
                consecutiveSixes = 0,
                winnerSeat = seat,
                lastEventAr = "انتصار ساحق! فاز اللاعب ${seatNameAr(seat)} بمباراة اللودو!"
            )
        }

        val bonusTurn = dice == 6 || capturedAny || reachedHomeNow
        val nextTurnPos = if (bonusTurn) state.currentTurnPos else (state.currentTurnPos + 1) % state.activeSeats.size
        val nextSeat = state.activeSeats[nextTurnPos]
        val msg = when {
            capturedAny -> "إقصاء رائع! أعدت قطعة الخصم للمنزل وحصلت على رمية إضافية!"
            reachedHomeNow -> "وصلت القطعة للنهاية! رمية إضافية لـ ${seatNameAr(seat)}!"
            dice == 6 -> "رمية 6 تمنح ${seatNameAr(seat)} دوراً إضافياً!"
            else -> "تم التحريك — الدور الآن لـ ${seatNameAr(nextSeat)}"
        }
        return state.copy(
            tokens = mutableTokens.map { it.toList() },
            currentTurnPos = nextTurnPos,
            diceValue = null,
            consecutiveSixes = if (dice == 6) state.consecutiveSixes else 0,
            lastEventAr = msg
        )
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

    fun toJson(state: LudoState): String = gson.toJson(state)
    fun fromJson(json: String): LudoState? = runCatching { gson.fromJson(json, LudoState::class.java) }.getOrNull()
}
