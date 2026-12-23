import crypto from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { AppConfig } from '../config/env.js';
import type { DB } from '../db/connection.js';
import { createAuthGuard } from '../auth/middleware.js';
import type { MatchEngine } from '../engine/matchEngine.js';

const createReportSchema = z.object({
  targetType: z.enum(['USER', 'ROOM', 'QUESTION', 'MESSAGE']),
  targetId: z.string().min(2).max(120),
  reason: z.string().trim().min(3).max(120),
  details: z.string().trim().max(1000).default('')
});

export function registerGameDataRoutes(
  app: FastifyInstance,
  db: DB,
  config: AppConfig,
  matchEngine: MatchEngine
) {
  const requireAuth = createAuthGuard(db, config);

  app.get('/api/health', async () => {
    const qCount = (db.prepare('SELECT COUNT(*) AS c FROM questions WHERE is_active = 1').get() as { c: number }).c;
    return {
      status: 'ok',
      service: 'tahaddi-aloqool-backend',
      activeQuestions: qCount,
      activeMatches: matchEngine.listActiveMatches().length,
      timestamp: new Date().toISOString()
    };
  });

  app.get('/api/config/public', async () => {
    const rows = db.prepare('SELECT key, value FROM game_settings').all() as Array<{ key: string; value: string }>;
    const settings: Record<string, string> = {};
    for (const r of rows) settings[r.key] = r.value;
    return {
      settings,
      iceServers: config.webrtcIceServers
    };
  });

  app.get('/api/categories', { preHandler: requireAuth }, async (request, reply) => {
    const includeSensitiveParam = (request.query as { includeSensitive?: string }).includeSensitive;
    const userRow = db
      .prepare('SELECT allow_embarrassing FROM users WHERE id = ?')
      .get(request.authUser!.id) as { allow_embarrassing: number };

    const globalSensitive = db
      .prepare("SELECT value FROM game_settings WHERE key = 'enableEmbarrassingGlobally'")
      .get() as { value: string } | undefined;

    const allowSensitive =
      globalSensitive?.value !== 'false' &&
      (includeSensitiveParam === 'true' ? true : includeSensitiveParam === 'false' ? false : userRow.allow_embarrassing === 1);

    const rows = db
      .prepare(
        `SELECT c.*,
                SUM(CASE WHEN q.is_active = 1 THEN 1 ELSE 0 END) AS total_questions,
                SUM(CASE WHEN q.is_active = 1 AND q.difficulty = 'easy' THEN 1 ELSE 0 END) AS easy_count,
                SUM(CASE WHEN q.is_active = 1 AND q.difficulty = 'medium' THEN 1 ELSE 0 END) AS medium_count,
                SUM(CASE WHEN q.is_active = 1 AND q.difficulty = 'very_hard' THEN 1 ELSE 0 END) AS very_hard_count
         FROM categories c
         LEFT JOIN questions q ON q.category_id = c.id
         WHERE c.is_enabled = 1
         GROUP BY c.id
         ORDER BY c.sort_order ASC`
      )
      .all() as Array<{
      id: string;
      name_ar: string;
      name_en: string;
      description_ar: string;
      description_en: string;
      icon: string;
      color_hex: string;
      is_sensitive: number;
      sort_order: number;
      total_questions: number | null;
      easy_count: number | null;
      medium_count: number | null;
      very_hard_count: number | null;
    }>;

    return reply.send({
      categories: rows
        .filter((c) => allowSensitive || c.is_sensitive === 0)
        .map((c) => ({
          id: c.id,
          nameAr: c.name_ar,
          nameEn: c.name_en,
          descriptionAr: c.description_ar,
          descriptionEn: c.description_en,
          icon: c.icon,
          colorHex: c.color_hex,
          isSensitive: c.is_sensitive === 1,
          isUnlimited: true,
          counts: {
            total: c.total_questions || 0,
            easy: c.easy_count || 0,
            medium: c.medium_count || 0,
            veryHard: c.very_hard_count || 0
          }
        }))
    });
  });

  app.get('/api/leaderboard', { preHandler: requireAuth }, async (request, reply) => {
    const scope = ((request.query as { scope?: string }).scope || 'global').toLowerCase();
    const userId = request.authUser!.id;

    let rows: Array<{
      id: string;
      display_name: string;
      username: string | null;
      photo_url: string | null;
      level: number;
      xp: number;
      wins: number;
      losses: number;
      total_matches: number;
      rank_score: number;
    }>;

    if (scope === 'friends') {
      rows = db
        .prepare(
          `SELECT u.id, u.display_name, u.username, u.photo_url, u.level, u.xp, u.wins, u.losses, u.total_matches, u.rank_score
           FROM users u
           WHERE u.is_banned = 0 AND (
             u.id = ? OR u.id IN (
               SELECT CASE WHEN requester_id = ? THEN addressee_id ELSE requester_id END
               FROM friendships
               WHERE (requester_id = ? OR addressee_id = ?) AND status = 'ACCEPTED'
             )
           )
           ORDER BY u.rank_score DESC, u.level DESC, u.xp DESC
           LIMIT 100`
        )
        .all(userId, userId, userId, userId) as typeof rows;
    } else {
      rows = db
        .prepare(
          `SELECT id, display_name, username, photo_url, level, xp, wins, losses, total_matches, rank_score
           FROM users
           WHERE is_banned = 0
           ORDER BY rank_score DESC, level DESC, xp DESC
           LIMIT 100`
        )
        .all() as typeof rows;
    }

    return reply.send({
      scope,
      leaderboard: rows.map((r, idx) => ({
        rank: idx + 1,
        userId: r.id,
        displayName: r.display_name,
        username: r.username,
        photoUrl: r.photo_url,
        level: r.level,
        xp: r.xp,
        wins: r.wins,
        losses: r.losses,
        totalMatches: r.total_matches,
        rankScore: r.rank_score,
        isCurrentUser: r.id === userId
      }))
    });
  });

  app.get('/api/matches/history', { preHandler: requireAuth }, async (request, reply) => {
    const userId = request.authUser!.id;
    const rows = db
      .prepare(
        `SELECT m.id, m.category_id, m.difficulty, m.status, m.winner_id, m.tie_breaker_rounds,
                m.started_at, m.ended_at, mp.score, mp.correct_answers, mp.total_answers, mp.xp_earned, mp.is_winner,
                c.name_ar AS category_name_ar, c.name_en AS category_name_en
         FROM match_players mp
         JOIN matches m ON m.id = mp.match_id
         JOIN categories c ON c.id = m.category_id
         WHERE mp.user_id = ?
         ORDER BY m.started_at DESC
         LIMIT 30`
      )
      .all(userId) as Array<{
      id: string;
      category_id: string;
      difficulty: string;
      status: string;
      winner_id: string | null;
      tie_breaker_rounds: number;
      started_at: string;
      ended_at: string | null;
      score: number;
      correct_answers: number;
      total_answers: number;
      xp_earned: number;
      is_winner: number;
      category_name_ar: string;
      category_name_en: string;
    }>;

    return reply.send({
      matches: rows.map((r) => ({
        matchId: r.id,
        categoryId: r.category_id,
        categoryNameAr: r.category_name_ar,
        categoryNameEn: r.category_name_en,
        difficulty: r.difficulty,
        status: r.status,
        isWinner: r.is_winner === 1,
        score: r.score,
        correctAnswers: r.correct_answers,
        totalAnswers: r.total_answers,
        xpEarned: r.xp_earned,
        tieBreakerRounds: r.tie_breaker_rounds,
        startedAt: r.started_at,
        endedAt: r.ended_at
      }))
    });
  });

  app.get('/api/matches/:matchId', { preHandler: requireAuth }, async (request, reply) => {
    const { matchId } = request.params as { matchId: string };
    const live = matchEngine.getSnapshot(matchId);
    if (live) return reply.send({ live: true, match: live });

    const row = db.prepare('SELECT * FROM matches WHERE id = ?').get(matchId);
    if (!row) return reply.code(404).send({ error: 'MATCH_NOT_FOUND' });
    const players = db
      .prepare(
        `SELECT mp.*, u.display_name, u.username, u.photo_url, u.level
         FROM match_players mp JOIN users u ON u.id = mp.user_id
         WHERE mp.match_id = ? ORDER BY mp.score DESC`
      )
      .all(matchId);
    return reply.send({ live: false, match: row, players });
  });

  app.get('/api/badges', { preHandler: requireAuth }, async (request, reply) => {
    const userId = request.authUser!.id;
    const rows = db
      .prepare(
        `SELECT b.*, ub.earned_at
         FROM badges b
         LEFT JOIN user_badges ub ON ub.badge_id = b.id AND ub.user_id = ?
         ORDER BY CASE b.tier WHEN 'BRONZE' THEN 1 WHEN 'SILVER' THEN 2 WHEN 'GOLD' THEN 3 WHEN 'PLATINUM' THEN 4 ELSE 5 END`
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
      earned_at: string | null;
    }>;

    return reply.send({
      badges: rows.map((b) => ({
        id: b.id,
        code: b.code,
        nameAr: b.name_ar,
        nameEn: b.name_en,
        descriptionAr: b.description_ar,
        descriptionEn: b.description_en,
        icon: b.icon,
        tier: b.tier,
        unlocked: Boolean(b.earned_at),
        earnedAt: b.earned_at
      }))
    });
  });

  app.get('/api/notifications', { preHandler: requireAuth }, async (request, reply) => {
    const rows = db
      .prepare(
        `SELECT id, type, title_ar, title_en, body_ar, body_en, payload, is_read, created_at
         FROM notifications WHERE user_id = ?
         ORDER BY created_at DESC LIMIT 50`
      )
      .all(request.authUser!.id) as Array<{
      id: string;
      type: string;
      title_ar: string;
      title_en: string;
      body_ar: string;
      body_en: string;
      payload: string | null;
      is_read: number;
      created_at: string;
    }>;

    return reply.send({
      notifications: rows.map((n) => ({
        id: n.id,
        type: n.type,
        titleAr: n.title_ar,
        titleEn: n.title_en,
        bodyAr: n.body_ar,
        bodyEn: n.body_en,
        payload: n.payload ? JSON.parse(n.payload) : {},
        isRead: n.is_read === 1,
        createdAt: n.created_at
      }))
    });
  });

  app.post('/api/notifications/read-all', { preHandler: requireAuth }, async (request, reply) => {
    db.prepare('UPDATE notifications SET is_read = 1 WHERE user_id = ?').run(request.authUser!.id);
    return reply.send({ ok: true });
  });

  app.post('/api/reports', { preHandler: requireAuth }, async (request, reply) => {
    const parsed = createReportSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'VALIDATION_ERROR', details: parsed.error.flatten() });
    }
    const id = `rep_${crypto.randomUUID()}`;
    const now = new Date().toISOString();
    db.prepare(
      `INSERT INTO reports (id, reporter_id, target_type, target_id, reason, details, status, created_at, updated_at)
       VALUES (?, ?, ?, ?, ?, ?, 'OPEN', ?, ?)`
    ).run(id, request.authUser!.id, parsed.data.targetType, parsed.data.targetId, parsed.data.reason, parsed.data.details, now, now);

    return reply.code(201).send({ reportId: id, status: 'OPEN' });
  });
}
