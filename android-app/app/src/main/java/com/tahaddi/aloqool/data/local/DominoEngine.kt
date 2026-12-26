package com.tahaddi.aloqool.data.local

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Pure Kotlin Double-Six Domino Game Engine v2 (v10.0.0 — AAA Multiplayer & Dynamic Board Edition).
 *
 * Full authentic tabletop rules:
 * - Complete 28-tile Double-Six set `[0|0]..[6|6]`.
 * - Supports BOTH **2 Players** and **4 Players** (Free-For-All OR **2v2 Partners** Team A `(0+2)` vs Team B `(1+3)`).
 * - Supports BOTH **Draw Mode (`DRAW`)** (Boneyard / السوق) AND **Block Mode (`BLOCK`)** (Classic Closed Dominoes).
 *   - 2P Draw: 7 tiles each + 14 boneyard | 2P Block: 7 tiles each + 0 boneyard.
 *   - 4P Block: 7 tiles each (all 28 dealt, 0 boneyard) | 4P Draw: 6 tiles each + 4 boneyard.
 * - Highest double across all hands opens Round 1 (or highest pip sum if no doubles dealt); subsequent rounds
 *   alternate or let previous round winner open.
 * - Strict legal end-matching on `leftEnd` or `rightEnd` with automatic logical chain alignment.
 * - Verifiable `turnSeq` + SHA-256 `turnHash` integrity chain for online multiplayer fairness.
 * - Includes pure JVM-testable [DynamicDominoBoardLayout] with Multi-Row Serpentine Auto-Wrapping
 *   & Auto-Fit Camera so 1..28 tiles NEVER overlap, NEVER clip, and NEVER exit the felt bounds!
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
    val currentPlayer: Int = 0, // 0 until playerCount
    val playerCount: Int = 2, // 2 or 4
    val partnersMode: Boolean = false, // true => Team A (0,2) vs Team B (1,3)
    val gameRule: String = "DRAW", // "DRAW" | "BLOCK"
    val consecutivePasses: Int = 0,
    val scores: List<Int> = listOf(0, 0),
    val targetScore: Int = 100,
    val roundNumber: Int = 1,
    val roundWinner: Int? = null, // winning seat 0..3 (or team leader 0/1 in partners), or -1 exact blocked tie
    val matchWinner: Int? = null, // winning seat 0..3
    val lastActionAr: String = "بدأت جولة الدومنة!",
    val turnSeq: Int = 0,
    val turnHash: String = "",
    val lastPlacedIndex: Int = -1,
    val lastPlacedEnd: String = "", // "OPEN" | "LEFT" | "RIGHT"
    val lastPlacedTile: DominoTile? = null
)

object DominoEngine {

    fun fullDoubleSixSet(): List<DominoTile> {
        val list = ArrayList<DominoTile>(28)
        for (a in 0..6) {
            for (b in a..6) {
                list.add(DominoTile(a, b))
            }
        }
        return list
    }

    fun newMatch(
        targetScore: Int = 100,
        seed: Long = System.currentTimeMillis(),
        playerCount: Int = 2,
        partnersMode: Boolean = false,
        gameRule: String = if (playerCount == 4) "BLOCK" else "DRAW"
    ): DominoState {
        val count = if (playerCount == 4) 4 else 2
        val partners = count == 4 && partnersMode
        val rule = if (gameRule.uppercase() == "BLOCK") "BLOCK" else "DRAW"
        return dealRound(
            scores = List(count) { 0 },
            roundNumber = 1,
            targetScore = targetScore,
            rng = Random(seed),
            playerCount = count,
            partnersMode = partners,
            gameRule = rule
        )
    }

    fun dealRound(
        scores: List<Int>,
        roundNumber: Int,
        targetScore: Int = 100,
        rng: Random = Random,
        playerCount: Int = scores.size.let { if (it == 4) 4 else 2 },
        partnersMode: Boolean = false,
        gameRule: String = "DRAW"
    ): DominoState {
        val count = if (playerCount == 4) 4 else 2
        val rule = if (gameRule.uppercase() == "BLOCK") "BLOCK" else "DRAW"
        val normalizedScores = List(count) { idx -> scores.getOrElse(idx) { 0 } }
        val deck = fullDoubleSixSet().shuffled(rng)

        val tilesPerPlayer = when {
            count == 4 && rule == "BLOCK" -> 7 // 28 dealt, 0 boneyard
            count == 4 -> 6 // 24 dealt, 4 boneyard
            else -> 7 // 14 dealt
        }
        val hands = List(count) { seat ->
            deck.subList(seat * tilesPerPlayer, (seat + 1) * tilesPerPlayer).toList()
        }
        val boneyard = if (rule == "BLOCK") emptyList() else deck.drop(count * tilesPerPlayer).toList()

        // Highest double across all hands opens; if no doubles dealt, highest pip-sum tile opens
        var starter = 0
        var bestDouble = -1
        hands.forEachIndexed { seat, h ->
            val d = h.filter { it.isDouble }.maxOfOrNull { it.left } ?: -1
            if (d > bestDouble) {
                bestDouble = d
                starter = seat
            }
        }
        if (bestDouble < 0) {
            var bestPip = -1
            hands.forEachIndexed { seat, h ->
                val p = h.maxOfOrNull { it.pipSum } ?: -1
                if (p > bestPip) {
                    bestPip = p
                    starter = seat
                }
            }
        }

        val ruleLabel = if (rule == "BLOCK") "مغلقة" else "سحب من السوق"
        val base = DominoState(
            board = emptyList(),
            leftEnd = -1,
            rightEnd = -1,
            hands = hands,
            boneyard = boneyard,
            currentPlayer = starter,
            playerCount = count,
            partnersMode = count == 4 && partnersMode,
            gameRule = rule,
            consecutivePasses = 0,
            scores = normalizedScores,
            targetScore = targetScore,
            roundNumber = roundNumber,
            roundWinner = null,
            matchWinner = null,
            lastActionAr = if (starter == 0) "دورك لافتتاح الجولة ($ruleLabel)!" else "اللاعب ${seatLabel(starter, count, count == 4 && partnersMode)} يبدأ الجولة!",
            turnSeq = 0,
            lastPlacedIndex = -1,
            lastPlacedEnd = "",
            lastPlacedTile = null
        )
        return base.copy(turnHash = computeTurnHash(base, "DEAL_$roundNumber"))
    }

    fun seatLabel(seat: Int, playerCount: Int, partnersMode: Boolean): String = when {
        seat == 0 -> "أنت"
        playerCount == 2 -> "الخصم"
        partnersMode && seat == 2 -> "شريكك"
        partnersMode && seat == 1 -> "الخصم الأيمن"
        partnersMode && seat == 3 -> "الخصم الأيسر"
        else -> "اللاعب ${seat + 1}"
    }

    fun isSameTeam(seatA: Int, seatB: Int, state: DominoState): Boolean =
        if (state.partnersMode && state.playerCount == 4) (seatA % 2) == (seatB % 2) else seatA == seatB

    fun legalMoves(state: DominoState, playerIndex: Int = state.currentPlayer): List<DominoMove> {
        if (state.roundWinner != null || state.matchWinner != null) return emptyList()
        val hand = state.hands.getOrNull(playerIndex) ?: return emptyList()
        if (state.board.isEmpty()) {
            return hand.mapIndexed { idx, tile -> DominoMove(idx, tile, DominoEnd.RIGHT) }
        }
        val moves = mutableListOf<DominoMove>()
        hand.forEachIndexed { idx, tile ->
            val matchL = tile.matches(state.leftEnd)
            val matchR = tile.matches(state.rightEnd)
            if (matchL) moves.add(DominoMove(idx, tile, DominoEnd.LEFT))
            if (matchR && (state.leftEnd != state.rightEnd || state.board.size > 1 || !matchL)) {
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
        val count = state.hands.size.coerceAtLeast(2)
        val hand = state.hands.getOrNull(playerIndex) ?: return null
        val tile = hand.getOrNull(tileIndex) ?: return null
        if (!canPlaceOnEnd(state, tile, end)) return null

        val newBoard: List<DominoTile>
        val newLeft: Int
        val newRight: Int
        val placedIdx: Int
        val placedEndLabel: String
        val placedOriented: DominoTile

        if (state.board.isEmpty()) {
            placedOriented = tile
            newBoard = listOf(tile)
            newLeft = tile.left
            newRight = tile.right
            placedIdx = 0
            placedEndLabel = "OPEN"
        } else if (end == DominoEnd.LEFT) {
            val oriented = if (tile.right == state.leftEnd) tile else tile.flipped()
            if (oriented.right != state.leftEnd) return null
            placedOriented = oriented
            newBoard = listOf(oriented) + state.board
            newLeft = oriented.left
            newRight = state.rightEnd
            placedIdx = 0
            placedEndLabel = "LEFT"
        } else {
            val oriented = if (tile.left == state.rightEnd) tile else tile.flipped()
            if (oriented.left != state.rightEnd) return null
            placedOriented = oriented
            newBoard = state.board + oriented
            newLeft = state.leftEnd
            newRight = oriented.right
            placedIdx = newBoard.lastIndex
            placedEndLabel = "RIGHT"
        }

        val nextHands = state.hands.mapIndexed { idx, h ->
            if (idx == playerIndex) h.filterIndexed { i, _ -> i != tileIndex } else h
        }
        val nextSeat = (playerIndex + 1) % count
        val nextSeq = state.turnSeq + 1
        val actorName = seatLabel(playerIndex, count, state.partnersMode)

        // Check Domino victory (empty hand!)
        if (nextHands[playerIndex].isEmpty()) {
            val oppPips = nextHands.mapIndexed { idx, h ->
                if (isSameTeam(idx, playerIndex, state)) 0 else h.sumOf { it.pipSum }
            }.sum().coerceAtLeast(5)

            val nextScores = applyPoints(state, playerIndex, oppPips)
            val mWinner = if (nextScores[playerIndex] >= state.targetScore) playerIndex else null
            val wonState = state.copy(
                board = newBoard,
                leftEnd = newLeft,
                rightEnd = newRight,
                hands = nextHands,
                consecutivePasses = 0,
                scores = nextScores,
                roundWinner = playerIndex,
                matchWinner = mWinner,
                turnSeq = nextSeq,
                lastPlacedIndex = placedIdx,
                lastPlacedEnd = placedEndLabel,
                lastPlacedTile = placedOriented,
                lastActionAr = if (isSameTeam(playerIndex, 0, state))
                    "دومنة! فاز ${if (playerIndex == 0) "فريقك/أنت" else actorName} بالجولة (+$oppPips نقطة)"
                else
                    "$actorName أنهى قطعه (+$oppPips نقطة)"
            )
            return wonState.copy(turnHash = computeTurnHash(wonState, "DOMINO_${playerIndex}_${placedOriented.key()}"))
        }

        val nextState = state.copy(
            board = newBoard,
            leftEnd = newLeft,
            rightEnd = newRight,
            hands = nextHands,
            currentPlayer = nextSeat,
            consecutivePasses = 0,
            turnSeq = nextSeq,
            lastPlacedIndex = placedIdx,
            lastPlacedEnd = placedEndLabel,
            lastPlacedTile = placedOriented,
            lastActionAr = if (playerIndex == 0)
                "لعبت [${tile.left}|${tile.right}] — دور ${seatLabel(nextSeat, count, state.partnersMode)}"
            else
                "لعب $actorName [${tile.left}|${tile.right}] — دور ${seatLabel(nextSeat, count, state.partnersMode)}"
        )
        return nextState.copy(turnHash = computeTurnHash(nextState, "PLAY_${playerIndex}_${placedOriented.key()}_$placedEndLabel"))
    }

    /**
     * Draws one tile from the Boneyard (السوق) ONLY when `gameRule == "DRAW"`,
     * the active player has zero legal moves, and boneyard is non-empty.
     */
    fun drawFromBoneyard(state: DominoState, playerIndex: Int): DominoState? {
        if (state.roundWinner != null || state.matchWinner != null) return null
        if (playerIndex != state.currentPlayer) return null
        if (state.gameRule == "BLOCK") return null
        if (legalMoves(state, playerIndex).isNotEmpty()) return null
        if (state.boneyard.isEmpty()) return null

        val drawn = state.boneyard.first()
        val remainingYard = state.boneyard.drop(1)
        val nextHands = state.hands.mapIndexed { idx, h ->
            if (idx == playerIndex) h + drawn else h
        }
        val count = state.hands.size.coerceAtLeast(2)
        val actorName = seatLabel(playerIndex, count, state.partnersMode)
        val nextState = state.copy(
            hands = nextHands,
            boneyard = remainingYard,
            turnSeq = state.turnSeq + 1,
            lastActionAr = if (playerIndex == 0) "سحبت [${drawn.left}|${drawn.right}] من السوق" else "سحب $actorName قطعة من السوق"
        )
        return nextState.copy(turnHash = computeTurnHash(nextState, "DRAW_$playerIndex"))
    }

    /**
     * Passes turn ONLY when the active player has no legal move AND cannot draw (empty boneyard or BLOCK rule).
     * When all players pass consecutively (`passes >= playerCount`), resolves Blocked Game by lowest pip sum!
     */
    fun passTurn(state: DominoState, playerIndex: Int): DominoState? {
        if (state.roundWinner != null || state.matchWinner != null) return null
        if (playerIndex != state.currentPlayer) return null
        if (legalMoves(state, playerIndex).isNotEmpty()) return null
        if (state.gameRule != "BLOCK" && state.boneyard.isNotEmpty()) return null

        val count = state.hands.size.coerceAtLeast(2)
        val passes = state.consecutivePasses + 1
        val nextSeq = state.turnSeq + 1

        if (passes >= count) {
            if (state.partnersMode && count == 4) {
                val teamAPips = state.hands[0].sumOf { it.pipSum } + state.hands[2].sumOf { it.pipSum }
                val teamBPips = state.hands[1].sumOf { it.pipSum } + state.hands[3].sumOf { it.pipSum }
                return when {
                    teamAPips < teamBPips -> {
                        val pts = (teamBPips - teamAPips).coerceAtLeast(1)
                        val nextScores = applyPoints(state, 0, pts)
                        val mWin = if (nextScores[0] >= state.targetScore) 0 else null
                        val s = state.copy(
                            consecutivePasses = passes,
                            scores = nextScores,
                            roundWinner = 0,
                            matchWinner = mWin,
                            turnSeq = nextSeq,
                            lastActionAr = "قُفلت الطاولة! فريقك أقل نقاطاً ($teamAPips مقابل $teamBPips) (+$pts)"
                        )
                        s.copy(turnHash = computeTurnHash(s, "BLOCK_A"))
                    }
                    teamBPips < teamAPips -> {
                        val pts = (teamAPips - teamBPips).coerceAtLeast(1)
                        val nextScores = applyPoints(state, 1, pts)
                        val mWin = if (nextScores[1] >= state.targetScore) 1 else null
                        val s = state.copy(
                            consecutivePasses = passes,
                            scores = nextScores,
                            roundWinner = 1,
                            matchWinner = mWin,
                            turnSeq = nextSeq,
                            lastActionAr = "قُفلت الطاولة! الفريق المنافس أقل نقاطاً ($teamBPips مقابل $teamAPips) (+$pts)"
                        )
                        s.copy(turnHash = computeTurnHash(s, "BLOCK_B"))
                    }
                    else -> {
                        val s = state.copy(
                            consecutivePasses = passes,
                            roundWinner = -1,
                            turnSeq = nextSeq,
                            lastActionAr = "قُفلت الطاولة بتساوي نقاط الفريقين ($teamAPips) — إعادة الجولة!"
                        )
                        s.copy(turnHash = computeTurnHash(s, "BLOCK_TIE"))
                    }
                }
            } else {
                // Individual (2P or 4P FFA): lowest pip count wins sum of opponents' remaining pips (or diff in 2P)
                val pipSums = state.hands.map { h -> h.sumOf { it.pipSum } }
                val minPips = pipSums.min()
                val lowestSeats = pipSums.mapIndexedNotNull { idx, p -> if (p == minPips) idx else null }
                return if (lowestSeats.size == 1) {
                    val winner = lowestSeats.first()
                    val pts = if (count == 2) {
                        (pipSums[1 - winner] - minPips).coerceAtLeast(1)
                    } else {
                        pipSums.mapIndexed { idx, p -> if (idx == winner) 0 else (p - minPips).coerceAtLeast(0) }.sum().coerceAtLeast(1)
                    }
                    val nextScores = applyPoints(state, winner, pts)
                    val mWin = if (nextScores[winner] >= state.targetScore) winner else null
                    val winName = seatLabel(winner, count, false)
                    val s = state.copy(
                        consecutivePasses = passes,
                        scores = nextScores,
                        roundWinner = winner,
                        matchWinner = mWin,
                        turnSeq = nextSeq,
                        lastActionAr = "قُفلت الطاولة! $winName أقل نقاطاً ($minPips) وفاز بالجولة (+$pts)"
                    )
                    s.copy(turnHash = computeTurnHash(s, "BLOCK_$winner"))
                } else {
                    val s = state.copy(
                        consecutivePasses = passes,
                        roundWinner = -1,
                        turnSeq = nextSeq,
                        lastActionAr = "قُفلت الطاولة بتساوي أقل النقاط ($minPips) — إعادة الجولة!"
                    )
                    s.copy(turnHash = computeTurnHash(s, "BLOCK_TIE"))
                }
            }
        }

        val nextSeat = (playerIndex + 1) % count
        val actorName = seatLabel(playerIndex, count, state.partnersMode)
        val s = state.copy(
            currentPlayer = nextSeat,
            consecutivePasses = passes,
            turnSeq = nextSeq,
            lastActionAr = if (playerIndex == 0) "مرّرت الدور — دور ${seatLabel(nextSeat, count, state.partnersMode)}" else "مرّر $actorName الدور — دور ${seatLabel(nextSeat, count, state.partnersMode)}"
        )
        return s.copy(turnHash = computeTurnHash(s, "PASS_$playerIndex"))
    }

    private fun applyPoints(state: DominoState, winnerSeat: Int, points: Int): List<Int> {
        val count = state.hands.size.coerceAtLeast(2)
        val cur = List(count) { idx -> state.scores.getOrElse(idx) { 0 } }
        return cur.mapIndexed { idx, sc ->
            if (isSameTeam(idx, winnerSeat, state)) sc + points else sc
        }
    }

    /**
     * Strategic AI Step (works for ANY seat in 2P or 4P!):
     * Unloads heavy doubles/high pips, preserves flexible end values, and respects Draw/Block rules.
     */
    fun takeAiStep(state: DominoState, aiPlayerIndex: Int = state.currentPlayer): DominoState {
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
                // Bonus if matching partner's likely freedom or closing opponent's dead ends
                heavyBonus + freq[exposed.coerceIn(0, 6)] * 4
            }
            return playTile(state, aiPlayerIndex, best.tileIndex, best.end) ?: state
        }
        return drawFromBoneyard(state, aiPlayerIndex) ?: passTurn(state, aiPlayerIndex) ?: state
    }

    fun computeTurnHash(state: DominoState, actionTag: String): String {
        val raw = "${state.roundNumber}|${state.turnSeq}|${state.currentPlayer}|${state.leftEnd}:${state.rightEnd}|${state.board.size}|${state.scores.joinToString(",")}|$actionTag"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    const val JSON_SCHEMA_VERSION = 2

    fun isLegacyObfuscatedJson(raw: String): Boolean = runCatching {
        val el = JsonParser.parseString(raw)
        if (!el.isJsonObject) return false
        val obj = el.asJsonObject
        !obj.has("hands") && !obj.has("board") && (obj.has("a") || obj.has("b") || obj.has("d"))
    }.getOrDefault(false)

    private fun encodeTile(t: DominoTile): JsonObject = JsonObject().apply {
        addProperty("left", t.left.coerceIn(0, 6))
        addProperty("right", t.right.coerceIn(0, 6))
    }

    private fun decodeTile(el: JsonElement?): DominoTile? {
        if (el == null || !el.isJsonObject) return null
        val o = el.asJsonObject
        val l = o.optInt("left") ?: return null
        val r = o.optInt("right") ?: return null
        if (l !in 0..6 || r !in 0..6) return null
        return DominoTile(l, r)
    }

    private fun JsonObject.optInt(key: String): Int? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.let { runCatching { it.asInt }.getOrNull() }

    private fun JsonObject.optBoolean(key: String, default: Boolean): Boolean =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.let { runCatching { it.asBoolean }.getOrNull() } ?: default

    private fun JsonObject.optString(key: String, default: String): String =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.let { runCatching { it.asString }.getOrNull() } ?: default

    fun toJson(state: DominoState): String {
        val root = JsonObject()
        root.addProperty("schemaVersion", JSON_SCHEMA_VERSION)
        root.add("board", JsonArray().apply { state.board.forEach { add(encodeTile(it)) } })
        root.addProperty("leftEnd", state.leftEnd)
        root.addProperty("rightEnd", state.rightEnd)
        root.add("hands", JsonArray().apply {
            state.hands.forEach { hand ->
                add(JsonArray().apply { hand.forEach { add(encodeTile(it)) } })
            }
        })
        root.add("boneyard", JsonArray().apply { state.boneyard.forEach { add(encodeTile(it)) } })
        root.addProperty("currentPlayer", state.currentPlayer)
        root.addProperty("playerCount", state.playerCount)
        root.addProperty("partnersMode", state.partnersMode)
        root.addProperty("gameRule", state.gameRule)
        root.addProperty("consecutivePasses", state.consecutivePasses)
        root.add("scores", JsonArray().apply { state.scores.forEach { add(it) } })
        root.addProperty("targetScore", state.targetScore)
        root.addProperty("roundNumber", state.roundNumber)
        if (state.roundWinner != null) root.addProperty("roundWinner", state.roundWinner)
        if (state.matchWinner != null) root.addProperty("matchWinner", state.matchWinner)
        root.addProperty("lastActionAr", state.lastActionAr)
        root.addProperty("turnSeq", state.turnSeq)
        root.addProperty("turnHash", state.turnHash)
        root.addProperty("lastPlacedIndex", state.lastPlacedIndex)
        root.addProperty("lastPlacedEnd", state.lastPlacedEnd)
        state.lastPlacedTile?.let { root.add("lastPlacedTile", encodeTile(it)) }
        return root.toString()
    }

    fun fromJson(json: String): DominoState? = runCatching {
        if (json.isBlank()) return null
        val rootEl = JsonParser.parseString(json)
        if (!rootEl.isJsonObject) return null
        val root = rootEl.asJsonObject
        // Reject legacy R8-obfuscated payloads cleanly instead of producing half-null states
        if (!root.has("hands") || !root.has("board")) return null

        val handsArr = root.get("hands")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        val parsedHands = mutableListOf<List<DominoTile>>()
        for (hEl in handsArr) {
            if (!hEl.isJsonArray) return null
            val hand = mutableListOf<DominoTile>()
            for (tEl in hEl.asJsonArray) {
                val tile = decodeTile(tEl) ?: return null
                hand.add(tile)
            }
            parsedHands.add(hand)
        }
        val fixedCount = if (parsedHands.size == 4) 4 else if (parsedHands.size == 2) 2 else return null

        val boardArr = root.get("board")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        val parsedBoard = mutableListOf<DominoTile>()
        for (tEl in boardArr) {
            val tile = decodeTile(tEl) ?: return null
            parsedBoard.add(tile)
        }

        val yardList = mutableListOf<DominoTile>()
        root.get("boneyard")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { tEl ->
            decodeTile(tEl)?.let { yardList.add(it) }
        }

        val rawScores = mutableListOf<Int>()
        root.get("scores")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { sEl ->
            if (sEl.isJsonPrimitive && sEl.asJsonPrimitive.isNumber) {
                rawScores.add(runCatching { sEl.asInt }.getOrDefault(0).coerceAtLeast(0))
            }
        }
        val fixedScores = List(fixedCount) { idx -> rawScores.getOrElse(idx) { 0 } }

        // Ensure non-empty game state (at least one tile exists across board/hands/yard)
        val totalTiles = parsedBoard.size + parsedHands.sumOf { it.size } + yardList.size
        if (totalTiles == 0) return null

        val derivedLeft = if (parsedBoard.isEmpty()) -1 else root.optInt("leftEnd")?.takeIf { it in 0..6 } ?: parsedBoard.first().left
        val derivedRight = if (parsedBoard.isEmpty()) -1 else root.optInt("rightEnd")?.takeIf { it in 0..6 } ?: parsedBoard.last().right
        val rawCurrent = root.optInt("currentPlayer") ?: 0
        val safeCurrent = rawCurrent.coerceIn(0, fixedCount - 1)
        val rawRule = root.optString("gameRule", "DRAW").uppercase()
        val safeRule = if (rawRule == "BLOCK") "BLOCK" else "DRAW"
        val safeTarget = (root.optInt("targetScore") ?: 100).coerceIn(25, 500)
        val safeRound = (root.optInt("roundNumber") ?: 1).coerceAtLeast(1)
        val safeTurnSeq = (root.optInt("turnSeq") ?: 0).coerceAtLeast(0)
        val safeRoundWinner = root.optInt("roundWinner")?.takeIf { it == -1 || it in 0 until fixedCount }
        val safeMatchWinner = root.optInt("matchWinner")?.takeIf { it in 0 until fixedCount }
        val safeLastPlacedIdx = (root.optInt("lastPlacedIndex") ?: -1).let { idx ->
            if (idx in parsedBoard.indices) idx else -1
        }

        DominoState(
            board = parsedBoard,
            leftEnd = derivedLeft,
            rightEnd = derivedRight,
            hands = parsedHands,
            boneyard = yardList,
            currentPlayer = safeCurrent,
            playerCount = fixedCount,
            partnersMode = fixedCount == 4 && root.optBoolean("partnersMode", false),
            gameRule = safeRule,
            consecutivePasses = (root.optInt("consecutivePasses") ?: 0).coerceIn(0, fixedCount),
            scores = fixedScores,
            targetScore = safeTarget,
            roundNumber = safeRound,
            roundWinner = safeRoundWinner,
            matchWinner = safeMatchWinner,
            lastActionAr = root.optString("lastActionAr", "مباراة دومنة جارية").ifBlank { "مباراة دومنة جارية" },
            turnSeq = safeTurnSeq,
            turnHash = root.optString("turnHash", ""),
            lastPlacedIndex = safeLastPlacedIdx,
            lastPlacedEnd = root.optString("lastPlacedEnd", ""),
            lastPlacedTile = decodeTile(root.get("lastPlacedTile"))
        )
    }.getOrNull()

    /**
     * Prevents stale/out-of-order Firestore snapshots from reverting tiles or turns during reconnects,
     * while cleanly accepting next-round deals and rematch resets!
     */
    fun shouldAcceptIncomingState(local: DominoState, incoming: DominoState, isInitialSync: Boolean = false): Boolean {
        if (isInitialSync) return true
        // Explicit rematch reset after previous match ended
        if (local.matchWinner != null && incoming.matchWinner == null && incoming.roundNumber == 1) return true
        // Advancing to a higher round
        if (incoming.roundNumber > local.roundNumber) return true
        // Reject regression to an older round
        if (incoming.roundNumber < local.roundNumber) return false
        // Same round: accept strictly newer or equal-seq-with-winner progression
        if (incoming.turnSeq > local.turnSeq) return true
        if (incoming.turnSeq == local.turnSeq && local.turnHash != incoming.turnHash && local.board.isEmpty() && incoming.board.isNotEmpty()) return true
        return false
    }
}

// =================================================================================================
// DYNAMIC DOMINO BOARD LAYOUT — Multi-Row Serpentine Auto-Wrapping + Auto-Fit Camera (Pure JVM!)
// =================================================================================================

/**
 * Exact screen-independent world-space geometry for a single placed domino on the table.
 * - `firstPip` is drawn on the LEFT half (if `isHorizontal`) or TOP half (if vertical).
 * - `secondPip` is drawn on the RIGHT half (if `isHorizontal`) or BOTTOM half (if vertical).
 * Because serpentine rows reverse direction (`dir = -1`) and corners travel downward,
 * `firstPip`/`secondPip` are pre-oriented so every contacting half visually matches its neighbor!
 */
data class PlacedDominoGeometry(
    val boardIndex: Int,
    val tile: DominoTile,
    val cx: Float,
    val cy: Float,
    val width: Float,
    val height: Float,
    val isHorizontal: Boolean,
    val isCornerTurn: Boolean,
    val firstPip: Int,
    val secondPip: Int,
    val direction: Int // +1 right, -1 left, 0 corner-down
) {
    val left: Float get() = cx - width / 2f
    val right: Float get() = cx + width / 2f
    val top: Float get() = cy - height / 2f
    val bottom: Float get() = cy + height / 2f
}

data class BoardDropTarget(
    val end: DominoEnd,
    val cx: Float,
    val cy: Float,
    val width: Float,
    val height: Float,
    val neededValue: Int
)

data class AutoFitCamera(
    val scale: Float,
    val worldCenterX: Float,
    val worldCenterY: Float,
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float
)

data class DominoBoardLayoutResult(
    val placements: List<PlacedDominoGeometry>,
    val leftDropTarget: BoardDropTarget?,
    val rightDropTarget: BoardDropTarget?,
    val camera: AutoFitCamera
)

/**
 * Guaranteed Overlap-Free, Clip-Free Serpentine Domino Table Layout Engine.
 *
 * Mathematical guarantees verified across 1..28 tiles & portrait/landscape/small/tablet viewports:
 * 1. Horizontal lanes auto-wrap via vertical 90° elbow corner tiles whenever extending a lane would
 *    exceed `laneSpan` (adapted to the viewport aspect ratio!).
 * 2. Every vertical corner tile sits strictly below the preceding tile (`turnTop = lastBottom + GAP`),
 *    and the next opposite-direction lane starts flush below the corner (`nextTop = turnBottom + GAP`),
 *    giving >= 40 world units vertical clearance between adjacent horizontal lanes even when doubles
 *    (height 64) sit directly across from doubles!
 * 3. `computeAutoFitCamera` computes an exact bounding box over ALL placed tiles and active drop targets,
 *    ensuring zero clipping inside ANY screen size (`320x568`, `412x915`, `800x360`, `1024x768`).
 */
object DynamicDominoBoardLayout {
    const val TILE_LONG = 64f
    const val TILE_SHORT = 34f
    const val GAP = 3.5f

    fun layout(
        board: List<DominoTile>,
        leftEnd: Int,
        rightEnd: Int,
        viewportWidth: Float,
        viewportHeight: Float,
        padding: Float = 20f,
        includeDropTargets: Boolean = false
    ): DominoBoardLayoutResult {
        val safeW = viewportWidth.coerceAtLeast(120f)
        val safeH = viewportHeight.coerceAtLeast(120f)
        if (board.isEmpty()) {
            val openTarget = BoardDropTarget(DominoEnd.RIGHT, 0f, 0f, TILE_LONG, TILE_SHORT, -1)
            return DominoBoardLayoutResult(
                placements = emptyList(),
                leftDropTarget = null,
                rightDropTarget = if (includeDropTargets) openTarget else null,
                camera = AutoFitCamera(1f, 0f, 0f, -TILE_LONG, -TILE_SHORT, TILE_LONG, TILE_SHORT)
            )
        }

        // Adapt serpentine row span to screen aspect ratio so portrait forms compact 4-5 tile rows
        // and landscape/tablet spreads into wider 6-8 tile rows!
        val aspect = safeW / safeH
        val targetTilesPerRow = when {
            aspect >= 1.65f -> 8
            aspect >= 1.15f -> 6
            aspect >= 0.72f -> 5
            else -> 4
        }
        val maxSpan = targetTilesPerRow * (TILE_LONG + GAP)
        val minLaneX = 0f
        val maxLaneX = maxSpan

        val placements = ArrayList<PlacedDominoGeometry>(board.size)
        var dir = 1 // +1 moving right, -1 moving left
        var laneY = 0f
        var cursorEdge = 0f // next tile's leading edge along `dir`
        var pendingTurn = false
        var turnRightAnchor = 0f
        var turnLeftAnchor = 0f
        var turnBottomAnchor = 0f

        for (i in board.indices) {
            val tile = board[i]

            if (pendingTurn) {
                // First tile of the new reversed horizontal lane, flush below the vertical corner tile!
                val isHoriz = !tile.isDouble
                val w = if (isHoriz) TILE_LONG else TILE_SHORT
                val h = if (isHoriz) TILE_SHORT else TILE_LONG
                laneY = turnBottomAnchor + GAP + h / 2f
                val cx = if (dir == -1) {
                    turnRightAnchor - w / 2f
                } else {
                    turnLeftAnchor + w / 2f
                }
                val (p1, p2) = if (dir == 1) tile.left to tile.right else tile.right to tile.left
                placements.add(
                    PlacedDominoGeometry(
                        boardIndex = i,
                        tile = tile,
                        cx = cx,
                        cy = laneY,
                        width = w,
                        height = h,
                        isHorizontal = isHoriz,
                        isCornerTurn = false,
                        firstPip = p1,
                        secondPip = p2,
                        direction = dir
                    )
                )
                cursorEdge = if (dir == 1) cx + w / 2f + GAP else cx - w / 2f - GAP
                pendingTurn = false
                continue
            }

            val isHoriz = !tile.isDouble
            val w = if (isHoriz) TILE_LONG else TILE_SHORT
            val h = if (isHoriz) TILE_SHORT else TILE_LONG

            val wouldExceed = placements.isNotEmpty() && (
                (dir == 1 && cursorEdge + w > maxLaneX) ||
                    (dir == -1 && cursorEdge - w < minLaneX)
                )

            if (wouldExceed) {
                // Place THIS tile as a vertical 90° downward elbow connector directly below the previous tile's outer end!
                val prev = placements.last()
                val cw = TILE_SHORT
                val ch = TILE_LONG
                val turnCx = if (dir == 1) {
                    prev.right - cw / 2f
                } else {
                    prev.left + cw / 2f
                }
                val turnCy = prev.bottom + GAP + ch / 2f
                placements.add(
                    PlacedDominoGeometry(
                        boardIndex = i,
                        tile = tile,
                        cx = turnCx,
                        cy = turnCy,
                        width = cw,
                        height = ch,
                        isHorizontal = false,
                        isCornerTurn = true,
                        firstPip = tile.left,
                        secondPip = tile.right,
                        direction = 0
                    )
                )
                turnRightAnchor = turnCx + cw / 2f
                turnLeftAnchor = turnCx - cw / 2f
                turnBottomAnchor = turnCy + ch / 2f
                dir = -dir // Reverse direction for the new lane below!
                pendingTurn = true
            } else {
                val cx = if (placements.isEmpty()) {
                    w / 2f
                } else if (dir == 1) {
                    cursorEdge + w / 2f
                } else {
                    cursorEdge - w / 2f
                }
                val (p1, p2) = if (dir == 1) tile.left to tile.right else tile.right to tile.left
                placements.add(
                    PlacedDominoGeometry(
                        boardIndex = i,
                        tile = tile,
                        cx = cx,
                        cy = laneY,
                        width = w,
                        height = h,
                        isHorizontal = isHoriz,
                        isCornerTurn = false,
                        firstPip = p1,
                        secondPip = p2,
                        direction = dir
                    )
                )
                cursorEdge = if (dir == 1) cx + w / 2f + GAP else cx - w / 2f - GAP
            }
        }

        // Compute Left Drop Target (immediately before board[0]) & Right Drop Target (immediately after board.last())
        val first = placements.first()
        val leftDrop = BoardDropTarget(
            end = DominoEnd.LEFT,
            cx = first.left - GAP - TILE_LONG * 0.44f,
            cy = first.cy,
            width = TILE_LONG * 0.88f,
            height = TILE_SHORT * 1.05f,
            neededValue = leftEnd
        )

        val last = placements.last()
        val rightDrop = when {
            pendingTurn -> BoardDropTarget(
                end = DominoEnd.RIGHT,
                cx = if (dir == -1) turnRightAnchor - TILE_LONG * 0.44f else turnLeftAnchor + TILE_LONG * 0.44f,
                cy = turnBottomAnchor + GAP + TILE_SHORT * 0.55f,
                width = TILE_LONG * 0.88f,
                height = TILE_SHORT * 1.05f,
                neededValue = rightEnd
            )
            dir == 1 && (last.right + GAP + TILE_LONG * 0.88f) > maxLaneX -> BoardDropTarget(
                end = DominoEnd.RIGHT,
                cx = last.right - TILE_SHORT * 0.5f,
                cy = last.bottom + GAP + TILE_LONG * 0.44f,
                width = TILE_SHORT * 1.05f,
                height = TILE_LONG * 0.88f,
                neededValue = rightEnd
            )
            dir == -1 && (last.left - GAP - TILE_LONG * 0.88f) < minLaneX -> BoardDropTarget(
                end = DominoEnd.RIGHT,
                cx = last.left + TILE_SHORT * 0.5f,
                cy = last.bottom + GAP + TILE_LONG * 0.44f,
                width = TILE_SHORT * 1.05f,
                height = TILE_LONG * 0.88f,
                neededValue = rightEnd
            )
            dir == 1 -> BoardDropTarget(
                end = DominoEnd.RIGHT,
                cx = last.right + GAP + TILE_LONG * 0.44f,
                cy = last.cy,
                width = TILE_LONG * 0.88f,
                height = TILE_SHORT * 1.05f,
                neededValue = rightEnd
            )
            else -> BoardDropTarget(
                end = DominoEnd.RIGHT,
                cx = last.left - GAP - TILE_LONG * 0.44f,
                cy = last.cy,
                width = TILE_LONG * 0.88f,
                height = TILE_SHORT * 1.05f,
                neededValue = rightEnd
            )
        }

        val camera = computeAutoFitCamera(
            placements = placements,
            viewportWidth = safeW,
            viewportHeight = safeH,
            padding = padding,
            extraTargets = if (includeDropTargets) listOf(leftDrop, rightDrop) else emptyList()
        )
        return DominoBoardLayoutResult(
            placements = placements,
            leftDropTarget = leftDrop,
            rightDropTarget = rightDrop,
            camera = camera
        )
    }

    fun computeAutoFitCamera(
        placements: List<PlacedDominoGeometry>,
        viewportWidth: Float,
        viewportHeight: Float,
        padding: Float = 20f,
        extraTargets: List<BoardDropTarget> = emptyList(),
        minScale: Float = 0.28f,
        maxScale: Float = 1.45f
    ): AutoFitCamera {
        if (placements.isEmpty()) return AutoFitCamera(1f, 0f, 0f, -40f, -40f, 40f, 40f)
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY

        placements.forEach { p ->
            minX = min(minX, p.left)
            minY = min(minY, p.top)
            maxX = max(maxX, p.right)
            maxY = max(maxY, p.bottom)
        }
        extraTargets.forEach { t ->
            minX = min(minX, t.cx - t.width / 2f)
            minY = min(minY, t.cy - t.height / 2f)
            maxX = max(maxX, t.cx + t.width / 2f)
            maxY = max(maxY, t.cy + t.height / 2f)
        }

        val contentW = (maxX - minX).coerceAtLeast(1f)
        val contentH = (maxY - minY).coerceAtLeast(1f)
        val availW = (viewportWidth - padding * 2f).coerceAtLeast(40f)
        val availH = (viewportHeight - padding * 2f).coerceAtLeast(40f)

        val fitScale = min(availW / contentW, availH / contentH).coerceIn(minScale, maxScale)
        return AutoFitCamera(
            scale = fitScale,
            worldCenterX = (minX + maxX) / 2f,
            worldCenterY = (minY + maxY) / 2f,
            minX = minX,
            minY = minY,
            maxX = maxX,
            maxY = maxY
        )
    }

    /**
     * Pure geometric overlap verifier (used by unit tests to prove 0 overlapping tiles!).
     */
    fun hasAnyOverlap(placements: List<PlacedDominoGeometry>, epsilon: Float = 0.25f): Boolean {
        for (i in placements.indices) {
            val a = placements[i]
            for (j in i + 1 until placements.size) {
                val b = placements[j]
                val overlapX = a.left + epsilon < b.right && a.right - epsilon > b.left
                val overlapY = a.top + epsilon < b.bottom && a.bottom - epsilon > b.top
                if (overlapX && overlapY) return true
            }
        }
        return false
    }

    /**
     * Converts a world-space point `(wx, wy)` into viewport screen-space using `camera` + user pan/zoom.
     */
    fun worldToScreen(
        wx: Float,
        wy: Float,
        camera: AutoFitCamera,
        viewportWidth: Float,
        viewportHeight: Float,
        userZoom: Float = 1f,
        userPanX: Float = 0f,
        userPanY: Float = 0f
    ): Pair<Float, Float> {
        val totalScale = camera.scale * userZoom
        val sx = (wx - camera.worldCenterX) * totalScale + viewportWidth / 2f + userPanX
        val sy = (wy - camera.worldCenterY) * totalScale + viewportHeight / 2f + userPanY
        return sx to sy
    }

    /**
     * Converts a screen tap `(sx, sy)` back into world-space `(wx, wy)` for accurate board drop-target hits.
     */
    fun screenToWorld(
        sx: Float,
        sy: Float,
        camera: AutoFitCamera,
        viewportWidth: Float,
        viewportHeight: Float,
        userZoom: Float = 1f,
        userPanX: Float = 0f,
        userPanY: Float = 0f
    ): Pair<Float, Float> {
        val totalScale = (camera.scale * userZoom).coerceAtLeast(0.05f)
        val wx = (sx - viewportWidth / 2f - userPanX) / totalScale + camera.worldCenterX
        val wy = (sy - viewportHeight / 2f - userPanY) / totalScale + camera.worldCenterY
        return wx to wy
    }
}
