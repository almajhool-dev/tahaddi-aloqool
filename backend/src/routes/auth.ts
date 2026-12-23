import crypto from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { AppConfig } from '../config/env.js';
import type { DB } from '../db/connection.js';
import type { GoogleTokenVerifier } from '../auth/googleVerifier.js';
import { signAccessToken, signRefreshToken, verifyRefreshToken } from '../auth/jwt.js';
import { createAuthGuard } from '../auth/middleware.js';
import { computeLevelProgress } from '../engine/xpSystem.js';

const googleAuthSchema = z.object({
  idToken: z.string().min(20),
  fcmToken: z.string().max(500).optional()
});

const refreshSchema = z.object({
  refreshToken: z.string().min(20)
});

export function formatUserProfile(db: DB, userId: string) {
  const row = db
    .prepare(
      `SELECT id, email, display_name, username, photo_url, bio, level, xp, wins, losses,
              total_matches, win_streak, best_streak, rank_score, role, is_banned,
              allow_embarrassing, language, theme, sound_enabled, last_active_at, created_at
       FROM users WHERE id = ?`
    )
    .get(userId) as
    | {
        id: string;
        email: string;
        display_name: string;
        username: string | null;
        photo_url: string | null;
        bio: string;
        level: number;
        xp: number;
        wins: number;
        losses: number;
        total_matches: number;
        win_streak: number;
        best_streak: number;
        rank_score: number;
        role: 'USER' | 'ADMIN';
        is_banned: number;
        allow_embarrassing: number;
        language: 'ar' | 'en';
        theme: 'dark' | 'light';
        sound_enabled: number;
        last_active_at: string;
        created_at: string;
      }
    | undefined;

  if (!row) return null;

  const progress = computeLevelProgress(row.xp);
  const rankRow = db
    .prepare(
      `SELECT COUNT(*) + 1 AS global_rank FROM users
       WHERE is_banned = 0 AND (rank_score > ? OR (rank_score = ? AND xp > ?))`
    )
    .get(row.rank_score, row.rank_score, row.xp) as { global_rank: number };

  const badges = db
    .prepare(
      `SELECT b.id, b.code, b.name_ar, b.name_en, b.description_ar, b.description_en, b.icon, b.tier, ub.earned_at
       FROM user_badges ub
       JOIN badges b ON b.id = ub.badge_id
       WHERE ub.user_id = ?
       ORDER BY ub.earned_at DESC`
    )
    .all(userId) as Array<{
    id: string;
    code: string;
    name_ar: string;
    name_en: string;
    description_ar: string;
    description_en: string;
    icon: string;
    tier: string;
    earned_at: string;
  }>;

  return {
    id: row.id,
    email: row.email,
    displayName: row.display_name,
    username: row.username,
    photoUrl: row.photo_url,
    bio: row.bio,
    level: progress.level,
    xp: row.xp,
    currentLevelXp: progress.currentLevelXp,
    nextLevelXp: progress.nextLevelXp,
    levelProgressPercent: progress.progressPercent,
    wins: row.wins,
    losses: row.losses,
    totalMatches: row.total_matches,
    winRate: row.total_matches > 0 ? Math.round((row.wins / row.total_matches) * 100) : 0,
    winStreak: row.win_streak,
    bestStreak: row.best_streak,
    rankScore: row.rank_score,
    globalRank: rankRow.global_rank,
    role: row.role,
    isBanned: row.is_banned === 1,
    allowEmbarrassing: row.allow_embarrassing === 1,
    language: row.language,
    theme: row.theme,
    soundEnabled: row.sound_enabled === 1,
    needsProfileSetup: !row.username,
    badges: badges.map((b) => ({
      id: b.id,
      code: b.code,
      nameAr: b.name_ar,
      nameEn: b.name_en,
      descriptionAr: b.description_ar,
      descriptionEn: b.description_en,
      icon: b.icon,
      tier: b.tier,
      earnedAt: b.earned_at
    })),
    lastActiveAt: row.last_active_at,
    createdAt: row.created_at
  };
}

export function registerAuthRoutes(
  app: FastifyInstance,
  db: DB,
  config: AppConfig,
  googleVerifier: GoogleTokenVerifier
) {
  const requireAuth = createAuthGuard(db, config);

  app.post('/api/auth/google', async (request, reply) => {
    const parsed = googleAuthSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'VALIDATION_ERROR', details: parsed.error.flatten() });
    }

    let identity;
    try {
      identity = await googleVerifier.verifyIdToken(parsed.data.idToken);
    } catch (err) {
      return reply.code(401).send({
        error: 'GOOGLE_AUTH_FAILED',
        message: (err as Error).message
      });
    }

    const now = new Date().toISOString();
    const shouldBeAdmin = config.adminEmails.includes(identity.email.toLowerCase());

    let existing = db
      .prepare('SELECT id, email, role, is_banned, ban_reason FROM users WHERE google_sub = ? OR email = ?')
      .get(identity.sub, identity.email.toLowerCase()) as
      | { id: string; email: string; role: 'USER' | 'ADMIN'; is_banned: number; ban_reason: string | null }
      | undefined;

    let userId: string;
    let role: 'USER' | 'ADMIN';
    let isNewUser = false;

    if (!existing) {
      isNewUser = true;
      userId = `usr_${crypto.randomUUID()}`;
      role = shouldBeAdmin ? 'ADMIN' : 'USER';
      db.prepare(
        `INSERT INTO users (
          id, google_sub, email, display_name, photo_url, role, fcm_token,
          last_active_at, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
      ).run(
        userId,
        identity.sub,
        identity.email.toLowerCase(),
        identity.name,
        identity.picture || null,
        role,
        parsed.data.fcmToken || null,
        now,
        now,
        now
      );
    } else {
      if (existing.is_banned === 1) {
        return reply.code(403).send({
          error: 'ACCOUNT_BANNED',
          message: existing.ban_reason || 'This account has been suspended.'
        });
      }
      userId = existing.id;
      role = shouldBeAdmin ? 'ADMIN' : existing.role;
      db.prepare(
        `UPDATE users SET role = ?, fcm_token = COALESCE(?, fcm_token), last_active_at = ?, updated_at = ? WHERE id = ?`
      ).run(role, parsed.data.fcmToken || null, now, now, userId);
    }

    const accessToken = signAccessToken({ id: userId, email: identity.email.toLowerCase(), role }, config);
    const refreshToken = signRefreshToken(userId, config);

    return reply.send({
      isNewUser,
      accessToken,
      refreshToken,
      user: formatUserProfile(db, userId)
    });
  });

  app.post('/api/auth/refresh', async (request, reply) => {
    const parsed = refreshSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'VALIDATION_ERROR' });
    }
    try {
      const payload = verifyRefreshToken(parsed.data.refreshToken, config);
      const user = db
        .prepare('SELECT id, email, role, is_banned FROM users WHERE id = ?')
        .get(payload.sub) as
        | { id: string; email: string; role: 'USER' | 'ADMIN'; is_banned: number }
        | undefined;
      if (!user || user.is_banned === 1) {
        return reply.code(401).send({ error: 'INVALID_SESSION' });
      }
      const accessToken = signAccessToken(user, config);
      const refreshToken = signRefreshToken(user.id, config);
      return reply.send({ accessToken, refreshToken });
    } catch {
      return reply.code(401).send({ error: 'INVALID_REFRESH_TOKEN' });
    }
  });

  app.get('/api/auth/me', { preHandler: requireAuth }, async (request, reply) => {
    return reply.send({ user: formatUserProfile(db, request.authUser!.id) });
  });
}
