package com.tahaddi.aloqool.data.local

import com.google.gson.Gson
import kotlin.random.Random

/**
 * Pure Kotlin Double-Six Domino Game Engine (Phase 6 — 100% Real Playable Rules, JVM Unit-Testable).
 * Rules implemented faithfully:
 * - Full 28-tile Double-Six set `[0|0]..[6|6]`.
 * - 7 tiles dealt to each player, 14 tiles in the Boneyard (السوق).
 * - Highest double starts the opening turn (or highest pip tile if neither holds a double).
 * - Strict legal end-matching on `leftEnd` or `rightEnd` with automatic tile orientation/flipping.
 * - Mandatory Boneyard draw when the active player has no legal move; Pass only when Boneyard is empty.
 * - Round ends on Domino (empty hand -> winner scores opponent's remaining pip sum) OR Blocked board
 *   (both players pass consecutively -> lowest remaining pip sum wins the pip difference!).
 * - Multi-round match support + Smart Strategic AI Opponent + JSON serialization for Firestore `game_rooms`.
 */
data class DominoTile(
    val left: Int,
    val right: Int
) {
    val isDouble: Boolean get() = left == right
    val pipSum: Int get() = left + right
    fun flipped(): DominoTile = DominoTile(right, left)
    fun matches(endValue: Int): Boolean = left == endValue || right == endValue
    fun key(): String = if (left <= right) "$left-$right" else "$right-$left"
}

enum class DominoEnd { LEFT, RIGHT }

data class DominoMove(
    val tileIndex: Int,
    val tile: DominoTile,
    val end: DominoEnd
)

data class DominoState(
    val board: List<DominoTile> = emptyList(),
    val leftEnd: Int = -1,
    val rightEnd: Int = -1,
    val hands: List<List<DominoTile>> = listOf(emptyList(), emptyList()),
    val boneyard: List<DominoTile> = emptyList(),
    val currentPlayer: Int = 0, // 0 or 1
    val consecutivePasses: Int = 0,
    val scores: List<Int> = listOf(0, 0),
    val targetScore: Int = 100,
    val roundNumber: Int = 1,
    val roundWinner: Int? = null, // 0, 1, or -1 (blocked exact tie -> replay)
    val matchWinner: Int? = null, // 0 or 1
    val lastActionAr: String = "بدأت جولة الدومنة!"
)

object DominoEngine {
    private val gson = Gson()

    fun fullDoubleSixSet(): List<DominoTile> {
        val list = ArrayList<DominoTile>(28)
        for (a in 0..6) {
            for (b in a..6) {
                list.add(DominoTile(a, b))
            }
        }
        return list
    }

    fun newMatch(targetScore: Int = 100, seed: Long = System.currentTimeMillis()): DominoState =
        dealRound(scores = listOf(0, 0), roundNumber = 1, targetScore = targetScore, rng = Random(seed))

    fun dealRound(
        scores: List<Int>,
        roundNumber: Int,
        targetScore: Int = 100,
        rng: Random = Random
    ): DominoState {
        val deck = fullDoubleSixSet().shuffled(rng)
        val p0 = deck.subList(0, 7).toList()
        val p1 = deck.subList(7, 14).toList()
        val boneyard = deck.subList(14, 28).toList()

        // Highest double opens; if none, highest pip tile opens
        val bestDouble0 = p0.filter { it.isDouble }.maxOfOrNull { it.left } ?: -1
        val bestDouble1 = p1.filter { it.isDouble }.maxOfOrNull { it.left } ?: -1
        val starter = when {
            bestDouble0 != bestDouble1 -> if (bestDouble0 > bestDouble1) 0 else 1
            else -> {
                val max0 = p0.maxOf { it.pipSum }
                val max1 = p1.maxOf { it.pipSum }
                if (max0 >= max1) 0 else 1
            }
        }
        return DominoState(
            board = emptyList(),
            leftEnd = -1,
            rightEnd = -1,
            hands = listOf(p0, p1),
            boneyard = boneyard,
            currentPlayer = starter,
            consecutivePasses = 0,
            scores = scores,
            targetScore = targetScore,
            roundNumber = roundNumber,
            roundWinner = null,
            matchWinner = null,
            lastActionAr = if (starter == 0) "دورك لوضع أول قطعة دومنة!" else "الخصم يبدأ الجولة!"
        )
    }

    fun legalMoves(state: DominoState, playerIndex: Int = state.currentPlayer): List<DominoMove> {
        if (state.roundWinner != null || state.matchWinner != null) return emptyList()
        val hand = state.hands.getOrNull(playerIndex) ?: return emptyList()
        if (state.board.isEmpty()) {
            return hand.mapIndexed { idx, tile -> DominoMove(idx, tile, DominoEnd.RIGHT) }
        }
        val moves = mutableListOf<DominoMove>()
        hand.forEachIndexed { idx, tile ->
            if (tile.matches(state.leftEnd)) {
                moves.add(DominoMove(idx, tile, DominoEnd.LEFT))
            }
            if (tile.matches(state.rightEnd) && state.leftEnd != state.rightEnd) {
                moves.add(DominoMove(idx, tile, DominoEnd.RIGHT))
            } else if (tile.matches(state.rightEnd) && state.leftEnd == state.rightEnd && !tile.matches(state.leftEnd)) {
                moves.add(DominoMove(idx, tile, DominoEnd.RIGHT))
            }
        }
        return moves
    }

    fun canPlaceOnEnd(state: DominoState, tile: DominoTile, end: DominoEnd): Boolean {
        if (state.roundWinner != null || state.matchWinner != null) return false
        if (state.board.isEmpty()) return true
        val needed = if (end == DominoEnd.LEFT) state.leftEnd else state.rightEnd
        return tile.matches(needed)
    }

    /**
     * Strictly validates and plays a tile at `end` with automatic orientation alignment.
     * Returns null if the move is illegal!
     */
    fun playTile(state: DominoState, playerIndex: Int, tileIndex: Int, end: DominoEnd): DominoState? {
        if (state.roundWinner != null || state.matchWinner != null) return null
        if (playerIndex != state.currentPlayer) return null
        val hand = state.hands.getOrNull(playerIndex) ?: return null
        val tile = hand.getOrNull(tileIndex) ?: return null
        if (!canPlaceOnEnd(state, tile, end)) return null

        val newBoard: List<DominoTile>
        val newLeft: Int
        val newRight: Int

        if (state.board.isEmpty()) {
            newBoard = listOf(tile)
            newLeft = tile.left
            newRight = tile.right
        } else if (end == DominoEnd.LEFT) {
            val oriented = if (tile.right == state.leftEnd) tile else tile.flipped()
            if (oriented.right != state.leftEnd) return null
            newBoard = listOf(oriented) + state.board
            newLeft = oriented.left
            newRight = state.rightEnd
        } else {
            val oriented = if (tile.left == state.rightEnd) tile else tile.flipped()
            if (oriented.left != state.rightEnd) return null
            newBoard = state.board + oriented
            newLeft = state.leftEnd
            newRight = oriented.right
        }

        val nextHands = state.hands.mapIndexed { idx, h ->
            if (idx == playerIndex) h.filterIndexed { i, _ -> i != tileIndex } else h
        }
        val other = 1 - playerIndex

        // Check Domino victory (empty hand)
        if (nextHands[playerIndex].isEmpty()) {
            val oppPips = nextHands[other].sumOf { it.pipSum }.coerceAtLeast(5)
            val nextScores = state.scores.mapIndexed { idx, s -> if (idx == playerIndex) s + oppPips else s }
            val mWinner = if (nextScores[playerIndex] >= state.targetScore) playerIndex else null
            return state.copy(
                board = newBoard,
                leftEnd = newLeft,
                rightEnd = newRight,
                hands = nextHands,
                consecutivePasses = 0,
                scores = nextScores,
                roundWinner = playerIndex,
                matchWinner = mWinner,
                lastActionAr = if (playerIndex == 0) "دومنة! فزت بالجولة (+$oppPips نقطة)" else "الخصم أنهى قطعه (+$oppPips نقطة)"
            )
        }

        return state.copy(
            board = newBoard,
            leftEnd = newLeft,
            rightEnd = newRight,
            hands = nextHands,
            currentPlayer = other,
            consecutivePasses = 0,
            lastActionAr = if (playerIndex == 0) "لعبت [${tile.left}|${tile.right}] — دور الخصم" else "لعب الخصم [${tile.left}|${tile.right}] — دورك!"
        )
    }

    /**
     * Draws one tile from the Boneyard (السوق) ONLY when the active player has zero legal moves.
     */
    fun drawFromBoneyard(state: DominoState, playerIndex: Int): DominoState? {
        if (state.roundWinner != null || state.matchWinner != null) return null
        if (playerIndex != state.currentPlayer) return null
        if (legalMoves(state, playerIndex).isNotEmpty()) return null
        if (state.boneyard.isEmpty()) return null

        val drawn = state.boneyard.first()
        val remainingYard = state.boneyard.drop(1)
        val nextHands = state.hands.mapIndexed { idx, h ->
            if (idx == playerIndex) h + drawn else h
        }
        return state.copy(
            hands = nextHands,
            boneyard = remainingYard,
            lastActionAr = if (playerIndex == 0) "سحبت قطعة من السوق [${drawn.left}|${drawn.right}]" else "سحب الخصم قطعة من السوق"
        )
    }

    /**
     * Passes turn ONLY when the active player has no legal move AND the Boneyard is empty.
     * If both players pass consecutively, resolves the Blocked Game by lowest remaining pip count!
     */
    fun passTurn(state: DominoState, playerIndex: Int): DominoState? {
        if (state.roundWinner != null || state.matchWinner != null) return null
        if (playerIndex != state.currentPlayer) return null
        if (legalMoves(state, playerIndex).isNotEmpty() || state.boneyard.isNotEmpty()) return null

        val passes = state.consecutivePasses + 1
        if (passes >= 2) {
            val p0Pips = state.hands[0].sumOf { it.pipSum }
            val p1Pips = state.hands[1].sumOf { it.pipSum }
            return when {
                p0Pips < p1Pips -> {
                    val pts = (p1Pips - p0Pips).coerceAtLeast(1)
                    val nextScores = listOf(state.scores[0] + pts, state.scores[1])
                    val mWin = if (nextScores[0] >= state.targetScore) 0 else null
                    state.copy(
                        consecutivePasses = passes,
                        scores = nextScores,
                        roundWinner = 0,
                        matchWinner = mWin,
                        lastActionAr = "قُفلت الطاولة! نقاطك أقل ($p0Pips مقابل $p1Pips) — فزت بالجولة (+$pts)"
                    )
                }
                p1Pips < p0Pips -> {
                    val pts = (p0Pips - p1Pips).coerceAtLeast(1)
                    val nextScores = listOf(state.scores[0], state.scores[1] + pts)
                    val mWin = if (nextScores[1] >= state.targetScore) 1 else null
                    state.copy(
                        consecutivePasses = passes,
                        scores = nextScores,
                        roundWinner = 1,
                        matchWinner = mWin,
                        lastActionAr = "قُفلت الطاولة! الخصم نقاطه أقل ($p1Pips مقابل $p0Pips) (+$pts)"
                    )
                }
                else -> state.copy(
                    consecutivePasses = passes,
                    roundWinner = -1,
                    lastActionAr = "قُفلت الطاولة بتساوي النقاط ($p0Pips) — إعادة الجولة!"
                )
            }
        }
        return state.copy(
            currentPlayer = 1 - playerIndex,
            consecutivePasses = passes,
            lastActionAr = if (playerIndex == 0) "مرّرت الدور لعدم توفر قطعة مطابقة" else "مرّر الخصم الدور — دورك الآن!"
        )
    }

    /**
     * Strategic AI Step: prefers unloading heavy doubles/high pips & keeping frequent end values in hand.
     */
    fun takeAiStep(state: DominoState, aiPlayerIndex: Int = 1): DominoState {
        if (state.roundWinner != null || state.matchWinner != null || state.currentPlayer != aiPlayerIndex) return state
        val moves = legalMoves(state, aiPlayerIndex)
        if (moves.isNotEmpty()) {
            val hand = state.hands[aiPlayerIndex]
            val freq = IntArray(7)
            hand.forEach { t -> freq[t.left]++; if (!t.isDouble) freq[t.right]++ }
            val best = moves.maxBy { m ->
                val heavyBonus = m.tile.pipSum * 3 + if (m.tile.isDouble) 14 else 0
                val exposed = if (state.board.isEmpty()) m.tile.left
                else if (m.end == DominoEnd.LEFT) {
                    if (m.tile.right == state.leftEnd) m.tile.left else m.tile.right
                } else {
                    if (m.tile.left == state.rightEnd) m.tile.right else m.tile.left
                }
                heavyBonus + freq[exposed.coerceIn(0, 6)] * 4
            }
            return playTile(state, aiPlayerIndex, best.tileIndex, best.end) ?: state
        }
        return drawFromBoneyard(state, aiPlayerIndex) ?: passTurn(state, aiPlayerIndex) ?: state
    }

    fun toJson(state: DominoState): String = gson.toJson(state)
    fun fromJson(json: String): DominoState? = runCatching { gson.fromJson(json, DominoState::class.java) }.getOrNull()
}
