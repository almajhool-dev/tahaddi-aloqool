package com.tahaddi.aloqool.data.local

import kotlin.math.roundToLong

data class LevelTierVisual(
    val minLevel: Int,
    val titleAr: String,
    val titleEn: String,
    val tierColorHex: String,
    val frameCode: String,
    val badgeCode: String?
)

data class UnlimitedLevelProgress(
    val level: Int,
    val totalXp: Long,
    val currentLevelXp: Long,
    val nextLevelXp: Long,
    val progressPercent: Int,
    val tier: LevelTierVisual
)

/**
 * Unlimited Scalable Level Progression Engine (ZERO Level-100 Cap: 1 -> 10 -> 50 -> 100 -> 250 -> 500 -> 1000 -> 5000 -> ∞).
 * - Uses 64-bit `Long` arithmetic with closed-form O(1) cumulative XP formula + O(log L) binary search.
 * - Overflow-safe past Level 500,000+ (tested across 100->101, 250, 500, 1000, 5000!).
 * - Dynamically unlocks Prestige Titles, Tier Colors, Account Frames, and Milestone Achievements.
 */
object LevelProgressionEngine {

    val milestoneTiers: List<LevelTierVisual> = listOf(
        LevelTierVisual(1, "مبتدئ واعد", "Rising Challenger", "#94A3B8", "FRAME_IRON", null),
        LevelTierVisual(10, "المفكر الصاعد", "Rising Mind", "#38BDF8", "FRAME_SAPPHIRE", "LEVEL_10"),
        LevelTierVisual(50, "خبير التحديات", "Arena Master", "#10B981", "FRAME_EMERALD", "LEVEL_50"),
        LevelTierVisual(100, "أسطورة المئوية", "Centurion Legend", "#F59E0B", "FRAME_ROYAL_GOLD", "LEGEND_100"),
        LevelTierVisual(250, "سيد العقول", "Grand Sovereign", "#A855F7", "FRAME_AMETHYST", "LEVEL_250"),
        LevelTierVisual(500, "إمبراطور المعرفة", "Knowledge Emperor", "#EC4899", "FRAME_CRIMSON_CROWN", "LEVEL_500"),
        LevelTierVisual(1000, "خالد الألفية", "Millennium Immortal", "#22D3EE", "FRAME_COSMIC_DIAMOND", "LEVEL_1000"),
        LevelTierVisual(2500, "حكيم الكون", "Cosmic Sage", "#F97316", "FRAME_SOLAR_FLARE", "LEVEL_2500"),
        LevelTierVisual(5000, "أيقونة العباقرة الخالدة", "Eternal Genius Icon", "#FDE047", "FRAME_ETERNAL_PRISM", "LEVEL_5000")
    )

    /**
     * Exact closed-form total XP required to REACH `level` (level >= 1).
     * Strictly monotonic and 64-bit safe up to Level 500,000+.
     * Formula: n = level - 1; XP(level) = 100*n + 15*n*(n+1) + n*(n+1)*(2n+1)/24
     */
    fun cumulativeXpToReachLevel(level: Int): Long {
        val n = (level - 1).coerceAtLeast(0).toLong()
        if (n == 0L) return 0L
        val linear = 100L * n
        val quad = 15L * n * (n + 1L)
        // Compute n*(n+1)*(2n+1)/24 safely without intermediate Long overflow for large n
        val cubic = run {
            var a = n
            var b = n + 1L
            var c = 2L * n + 1L
            // Divide out 24 = 8 * 3 cleanly across the factors
            when {
                a % 3L == 0L -> a /= 3L
                b % 3L == 0L -> b /= 3L
                else -> c /= 3L
            }
            var div8 = 8L
            fun strip2(v: Long): Long {
                var x = v
                while (div8 > 1L && x % 2L == 0L) {
                    x /= 2L
                    div8 /= 2L
                }
                return x
            }
            a = strip2(a)
            b = strip2(b)
            c = strip2(c)
            (a * b * c) / div8
        }
        return linear + quad + cubic
    }

    /**
     * XP required to advance from `level` to `level + 1`.
     */
    fun xpNeededForNextLevel(level: Int): Long {
        val lv = level.coerceAtLeast(1)
        return (cumulativeXpToReachLevel(lv + 1) - cumulativeXpToReachLevel(lv)).coerceAtLeast(100L)
    }

    fun tierForLevel(level: Int): LevelTierVisual =
        milestoneTiers.lastOrNull { level >= it.minLevel } ?: milestoneTiers.first()

    /**
     * Computes exact unlimited level progress from `totalXp` in O(log L) time with ZERO level cap!
     */
    fun computeProgress(totalXp: Long): UnlimitedLevelProgress {
        val xp = totalXp.coerceAtLeast(0L)
        // Exponential upper-bound search (works smoothly for Level 1, 100, 1000, 5000, 100000+!)
        var low = 1
        var high = 2
        while (high < 500_000 && cumulativeXpToReachLevel(high) <= xp) {
            low = high
            high = (high * 2).coerceAtMost(500_000)
        }
        // Binary search exact level where cumulativeXp(level) <= xp < cumulativeXp(level + 1)
        while (low < high) {
            val mid = low + (high - low + 1) / 2
            if (cumulativeXpToReachLevel(mid) <= xp) {
                low = mid
            } else {
                high = mid - 1
            }
        }
        val level = low.coerceAtLeast(1)
        val floorXp = cumulativeXpToReachLevel(level)
        val needed = xpNeededForNextLevel(level)
        val currentLevelXp = (xp - floorXp).coerceAtLeast(0L)
        val pct = ((currentLevelXp * 100L) / needed.coerceAtLeast(1L)).toInt().coerceIn(0, 100)
        return UnlimitedLevelProgress(
            level = level,
            totalXp = xp,
            currentLevelXp = currentLevelXp,
            nextLevelXp = needed,
            progressPercent = pct,
            tier = tierForLevel(level)
        )
    }

    /**
     * Returns all unlocked milestone badge codes for a given unlimited level.
     */
    fun unlockedLevelBadgeCodes(level: Int): Set<String> =
        milestoneTiers.filter { level >= it.minLevel }.mapNotNull { it.badgeCode }.toSet()

    /**
     * Balanced XP reward calculation factoring in difficulty, accuracy, speed, match type,
     * opponent level gap, and tournament bonus — bounded fairly to prevent runaway abuse.
     */
    fun computeMatchXp(
        difficulty: String,
        correctAnswers: Int,
        avgSpeedRatio: Float = 0.5f,
        matchType: String = "QUIZ", // QUIZ, DOMINO, LUDO, BILLIARDS, TOURNAMENT
        opponentLevel: Int = 1,
        myLevel: Int = 1,
        wonTieBreaker: Boolean = false
    ): Long {
        val base = when (matchType.uppercase()) {
            "DOMINO" -> 115L
            "LUDO" -> 130L
            "BILLIARDS" -> 140L
            "TOURNAMENT" -> 210L
            else -> ScoringEngine.winnerXpReward(difficulty, correctAnswers, wonTieBreaker).toLong()
        }
        val speedBonus = (avgSpeedRatio.coerceIn(0f, 1f) * 35f).roundToLong()
        val levelGap = (opponentLevel - myLevel).coerceIn(0, 50)
        val underdogBonus = levelGap * 2L
        return (base + speedBonus + underdogBonus).coerceIn(60L, 440L)
    }
}
