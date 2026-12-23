import type { DB } from '../db/connection.js';

export const MAX_LEVEL = 100;

export type Difficulty = 'easy' | 'medium' | 'very_hard';

/**
 * Progressive XP required to advance from level L to L+1.
 * Level 1 -> 2: 125 XP
 * Level 10 -> 11: ~805 XP
 * Level 50 -> 51: ~7,358 XP
 * Level 99 -> 100: ~19,704 XP
 */
export function xpRequiredForNextLevel(level: number): number {
  if (level >= MAX_LEVEL) return 0;
  const clamped = Math.max(1, Math.min(MAX_LEVEL - 1, Math.floor(level)));
  return Math.round(100 + 25 * Math.pow(clamped, 1.45));
}

export function totalXpForLevel(targetLevel: number): number {
  const clamped = Math.max(1, Math.min(MAX_LEVEL, Math.floor(targetLevel)));
  let total = 0;
  for (let l = 1; l < clamped; l++) {
    total += xpRequiredForNextLevel(l);
  }
  return total;
}

export function computeLevelProgress(totalXp: number): {
  level: number;
  currentLevelXp: number;
  nextLevelXp: number;
  progressPercent: number;
} {
  let remaining = Math.max(0, Math.floor(totalXp));
  let level = 1;

  while (level < MAX_LEVEL) {
    const needed = xpRequiredForNextLevel(level);
    if (remaining >= needed) {
      remaining -= needed;
      level++;
    } else {
      return {
        level,
        currentLevelXp: remaining,
        nextLevelXp: needed,
        progressPercent: Math.min(100, Math.round((remaining / needed) * 100))
      };
    }
  }

  return {
    level: MAX_LEVEL,
    currentLevelXp: 0,
    nextLevelXp: 0,
    progressPercent: 100
  };
}

export function calculateQuestionPoints(
  difficulty: Difficulty,
  responseMs: number,
  timeLimitSeconds: number
): number {
  const basePoints: Record<Difficulty, number> = {
    easy: 10,
    medium: 20,
    very_hard: 35
  };
  const maxSpeedBonus: Record<Difficulty, number> = {
    easy: 3,
    medium: 5,
    very_hard: 10
  };

  const limitMs = Math.max(1000, timeLimitSeconds * 1000);
  const clampedMs = Math.max(0, Math.min(limitMs, responseMs));
  const speedRatio = 1 - clampedMs / limitMs;
  const bonus = Math.round(speedRatio * maxSpeedBonus[difficulty]);
  return basePoints[difficulty] + Math.max(0, bonus);
}

export function calculateWinXp(params: {
  difficulty: Difficulty;
  correctAnswers: number;
  newWinStreak: number;
  wonInTieBreaker: boolean;
}): number {
  const difficultyBonus: Record<Difficulty, number> = {
    easy: 20,
    medium: 50,
    very_hard: 100
  };
  const baseWinXp = 100;
  const accuracyXp = Math.min(60, params.correctAnswers * 8);
  const streakXp = Math.min(100, Math.max(0, params.newWinStreak - 1) * 15);
  const tieBreakerXp = params.wonInTieBreaker ? 40 : 0;
  return baseWinXp + difficultyBonus[params.difficulty] + accuracyXp + streakXp + tieBreakerXp;
}

export interface AwardResult {
  userId: string;
  xpEarned: number;
  oldLevel: number;
  newLevel: number;
  leveledUp: boolean;
  newBadges: Array<{ id: string; code: string; nameAr: string; nameEn: string; tier: string }>;
}

/**
 * Updates winner and loser statistics atomically.
 * Rule: Winner gets XP and rank points; Loser gets 0 win XP (never rewarded for losing).
 */
export function applyMatchOutcome(
  db: DB,
  params: {
    winnerId: string;
    loserIds: string[];
    difficulty: Difficulty;
    winnerCorrectAnswers: number;
    wonInTieBreaker: boolean;
  }
): { winnerAward: AwardResult; loserAwards: AwardResult[] } {
  const now = new Date().toISOString();

  const winnerRow = db
    .prepare('SELECT id, level, xp, wins, losses, total_matches, win_streak, best_streak, rank_score FROM users WHERE id = ?')
    .get(params.winnerId) as {
    id: string;
    level: number;
    xp: number;
    wins: number;
    losses: number;
    total_matches: number;
    win_streak: number;
    best_streak: number;
    rank_score: number;
  };

  const newStreak = winnerRow.win_streak + 1;
  const bestStreak = Math.max(winnerRow.best_streak, newStreak);
  const xpEarned = calculateWinXp({
    difficulty: params.difficulty,
    correctAnswers: params.winnerCorrectAnswers,
    newWinStreak: newStreak,
    wonInTieBreaker: params.wonInTieBreaker
  });

  const newTotalXp = winnerRow.xp + xpEarned;
  const progress = computeLevelProgress(newTotalXp);
  const rankDelta = params.difficulty === 'very_hard' ? 35 : params.difficulty === 'medium' ? 25 : 18;

  db.prepare(
    `UPDATE users
     SET xp = ?, level = ?, wins = wins + 1, total_matches = total_matches + 1,
         win_streak = ?, best_streak = ?, rank_score = rank_score + ?, updated_at = ?
     WHERE id = ?`
  ).run(newTotalXp, progress.level, newStreak, bestStreak, rankDelta, now, params.winnerId);

  const newBadges = evaluateAndGrantBadges(db, params.winnerId, {
    wins: winnerRow.wins + 1,
    level: progress.level,
    winStreak: newStreak,
    wonInTieBreaker: params.wonInTieBreaker,
    difficulty: params.difficulty
  });

  const winnerAward: AwardResult = {
    userId: params.winnerId,
    xpEarned,
    oldLevel: winnerRow.level,
    newLevel: progress.level,
    leveledUp: progress.level > winnerRow.level,
    newBadges
  };

  const loserAwards: AwardResult[] = [];
  for (const loserId of params.loserIds) {
    const loserRow = db
      .prepare('SELECT id, level, rank_score FROM users WHERE id = ?')
      .get(loserId) as { id: string; level: number; rank_score: number } | undefined;
    if (!loserRow) continue;

    const newRank = Math.max(100, loserRow.rank_score - 12);
    db.prepare(
      `UPDATE users
       SET losses = losses + 1, total_matches = total_matches + 1,
           win_streak = 0, rank_score = ?, updated_at = ?
       WHERE id = ?`
    ).run(newRank, now, loserId);

    loserAwards.push({
      userId: loserId,
      xpEarned: 0,
      oldLevel: loserRow.level,
      newLevel: loserRow.level,
      leveledUp: false,
      newBadges: []
    });
  }

  return { winnerAward, loserAwards };
}

function evaluateAndGrantBadges(
  db: DB,
  userId: string,
  stats: {
    wins: number;
    level: number;
    winStreak: number;
    wonInTieBreaker: boolean;
    difficulty: Difficulty;
  }
): Array<{ id: string; code: string; nameAr: string; nameEn: string; tier: string }> {
  const candidateCodes: string[] = [];
  if (stats.wins >= 1) candidateCodes.push('FIRST_WIN');
  if (stats.wins >= 10) candidateCodes.push('VETERAN_10');
  if (stats.wins >= 50) candidateCodes.push('CHAMPION_50');
  if (stats.winStreak >= 3) candidateCodes.push('STREAK_3');
  if (stats.winStreak >= 5) candidateCodes.push('STREAK_5');
  if (stats.winStreak >= 10) candidateCodes.push('UNSTOPPABLE_10');
  if (stats.wonInTieBreaker) candidateCodes.push('CLUTCH_TIEBREAKER');
  if (stats.difficulty === 'very_hard') candidateCodes.push('GENIUS_SLAYER');
  if (stats.level >= 10) candidateCodes.push('LEVEL_10');
  if (stats.level >= 50) candidateCodes.push('LEVEL_50');
  if (stats.level >= 100) candidateCodes.push('LEGEND_100');

  const awarded: Array<{ id: string; code: string; nameAr: string; nameEn: string; tier: string }> = [];
  const now = new Date().toISOString();

  for (const code of candidateCodes) {
    const badge = db
      .prepare('SELECT id, code, name_ar, name_en, tier FROM badges WHERE code = ?')
      .get(code) as { id: string; code: string; name_ar: string; name_en: string; tier: string } | undefined;
    if (!badge) continue;

    const existing = db
      .prepare('SELECT 1 FROM user_badges WHERE user_id = ? AND badge_id = ?')
      .get(userId, badge.id);
    if (!existing) {
      db.prepare('INSERT INTO user_badges (user_id, badge_id, earned_at) VALUES (?, ?, ?)').run(
        userId,
        badge.id,
        now
      );
      awarded.push({
        id: badge.id,
        code: badge.code,
        nameAr: badge.name_ar,
        nameEn: badge.name_en,
        tier: badge.tier
      });
    }
  }

  return awarded;
}
