package com.tahaddi.aloqool.data.local

/**
 * Balanced 6-Tier Competitive Scoring & Penalty Engine with Anti-Cheat Bounds:
 * - Higher difficulty tiers award proportionally larger base points + speed bonuses.
 * - Wrong answers apply a fair, bounded penalty (never excessive so players stay motivated; match score floored at 0).
 * - Strict upper/lower bounds protect against client tampering.
 */
object ScoringEngine {
    fun basePoints(difficulty: String): Int = when (difficulty.lowercase()) {
        "very_easy" -> 8
        "easy" -> 12
        "medium" -> 20
        "hard" -> 30
        "very_hard" -> 42
        "genius" -> 60
        else -> 20
    }

    fun wrongAnswerPenalty(difficulty: String): Int = when (difficulty.lowercase()) {
        "very_easy" -> 2
        "easy" -> 3
        "medium" -> 4
        "hard" -> 5
        "very_hard" -> 6
        "genius" -> 8
        else -> 4
    }

    fun computeTurnDelta(
        difficulty: String,
        isCorrect: Boolean,
        remainingSec: Int,
        timeLimitSec: Int,
        isTieBreaker: Boolean = false
    ): Int {
        val safeLimit = timeLimitSec.coerceIn(5, 120)
        val safeRem = remainingSec.coerceIn(0, safeLimit)
        if (!isCorrect) {
            return -wrongAnswerPenalty(difficulty)
        }
        val base = basePoints(difficulty)
        val speedRatio = safeRem.toDouble() / safeLimit.toDouble()
        val speedBonus = (speedRatio * (base * 0.35)).toInt().coerceIn(0, 22)
        val tbBonus = if (isTieBreaker) 10 else 0
        return (base + speedBonus + tbBonus).coerceIn(1, 95)
    }

    fun applyScoreDelta(currentScore: Int, delta: Int): Int =
        (currentScore + delta).coerceAtLeast(0)

    fun winnerXpReward(difficulty: String, correctAnswers: Int, wonTieBreaker: Boolean): Int {
        val diffBonus = when (difficulty.lowercase()) {
            "very_easy" -> 10
            "easy" -> 25
            "medium" -> 50
            "hard" -> 80
            "very_hard" -> 115
            "genius" -> 160
            else -> 50
        }
        val accuracyBonus = (correctAnswers.coerceIn(0, 20) * 8).coerceAtMost(80)
        val tbBonus = if (wonTieBreaker) 45 else 0
        return (100 + diffBonus + accuracyBonus + tbBonus).coerceIn(100, 420)
    }

    fun winnerRankDelta(difficulty: String): Int = when (difficulty.lowercase()) {
        "very_easy" -> 10
        "easy" -> 16
        "medium" -> 24
        "hard" -> 32
        "very_hard" -> 42
        "genius" -> 55
        else -> 24
    }
}
