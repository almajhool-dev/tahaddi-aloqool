import crypto from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import type { Server as SocketIOServer } from 'socket.io';
import { z } from 'zod';
import type { AppConfig } from '../config/env.js';
import type { DB } from '../db/connection.js';
import { createAdminGuard } from '../auth/middleware.js';
import type { MatchEngine } from '../engine/matchEngine.js';
import type { RoomManager } from '../engine/roomManager.js';
import type { NotificationService } from '../notifications/pushService.js';

const questionSchema = z.object({
  categoryId: z.string().min(2),
  difficulty: z.enum(['easy', 'medium', 'very_hard']),
  questionType: z.enum(['objective', 'open']),
  textAr: z.string().trim().min(5).max(500),
  textEn: z.string().trim().min(5).max(500),
  optionsAr: z.array(z.string().trim().min(1)).length(4).optional().nullable(),
  optionsEn: z.array(z.string().trim().min(1)).length(4).optional().nullable(),
  correctIndex: z.number().int().min(0).max(3).optional().nullable(),
  explanationAr: z.string().trim().max(500).default(''),
  explanationEn: z.string().trim().max(500).default(''),
  isActive: z.boolean().default(true)
});

const categoryUpdateSchema = z.object({
  nameAr: z.string().trim().min(2).max(80).optional(),
  nameEn: z.string().trim().min(2).max(80).optional(),
  descriptionAr: z.string().trim().max(250).optional(),
  descriptionEn: z.string().trim().max(250).optional(),
  isSensitive: z.boolean().optional(),
  isEnabled: z.boolean().optional(),
  sortOrder: z.number().int().min(0).max(100).optional()
});

const banSchema = z.object({
  isBanned: z.boolean(),
  reason: z.string().trim().max(300).optional()
});

const broadcastSchema = z.object({
  titleAr: z.string().trim().min(2).max(120),
  titleEn: z.string().trim().min(2).max(120),
  bodyAr: z.string().trim().min(2).max(400),
  bodyEn: z.string().trim().min(2).max(400)
});

const reportResolveSchema = z.object({
  status: z.enum(['REVIEWING', 'RESOLVED', 'DISMISSED']),
  adminNotes: z.string().trim().max(500).default('')
});

const settingsPatchSchema = z.record(z.string(), z.string());

export function registerAdminRoutes(
  app: FastifyInstance,
  db: DB,
  config: AppConfig,
  roomManager: RoomManager,
  matchEngine: MatchEngine,
  notifications: NotificationService,
  getIo: () => SocketIOServer | null
) {
  const requireAdmin = createAdminGuard(db, config);

  // 1. Dashboard Overview Analytics
  app.get('/api/admin/stats', { preHandler: requireAdmin }, async () => {
    const now24h = new Date(Date.now() - 24 * 3600 * 1000).toISOString();
    const totalUsers = (db.prepare('SELECT COUNT(*) AS c FROM users').get() as { c: number }).c;
    const activeUsers24h = (
      db.prepare('SELECT COUNT(*) AS c FROM users WHERE last_active_at >= ?').get(now24h) as { c: number }
    ).c;
    const bannedUsers = (db.prepare('SELECT COUNT(*) AS c FROM users WHERE is_banned = 1').get() as { c: number }).c;
    const totalMatches = (db.prepare('SELECT COUNT(*) AS c FROM matches').get() as { c: number }).c;
    const completedMatches = (
      db.prepare("SELECT COUNT(*) AS c FROM matches WHERE status = 'COMPLETED'").get() as { c: number }
    ).c;
    const tieBreakerMatches = (
      db.prepare('SELECT COUNT(*) AS c FROM matches WHERE tie_breaker_rounds > 0').get() as { c: number }
    ).c;
    const totalQuestions = (db.prepare('SELECT COUNT(*) AS c FROM questions WHERE is_active = 1').get() as { c: number }).c;
    const openReports = (
      db.prepare("SELECT COUNT(*) AS c FROM reports WHERE status IN ('OPEN', 'REVIEWING')").get() as { c: number }
    ).c;
    const openRooms = (
      db.prepare("SELECT COUNT(*) AS c FROM rooms WHERE status IN ('WAITING', 'PLAYING')").get() as { c: number }
    ).c;

    const topPlayers = db
      .prepare(
        `SELECT id, display_name, username, level, wins, losses, rank_score
         FROM users WHERE is_banned = 0 ORDER BY wins DESC, rank_score DESC LIMIT 5`
      )
      .all();

    return {
      stats: {
        totalUsers,
        activeUsers24h,
        bannedUsers,
        totalMatches,
        completedMatches,
        liveMatches: matchEngine.listActiveMatches().length,
        tieBreakerMatches,
        totalQuestions,
        openReports,
        openRooms
      },
      topPlayers
    };
  });

  // 2. User Management (list, ban/unban, role)
  app.get('/api/admin/users', { preHandler: requireAdmin }, async (request) => {
    const q = String((request.query as { q?: string }).q || '').trim();
    const like = `%${q}%`;
    const rows = q
      ? db
          .prepare(
            `SELECT id, email, display_name, username, level, xp, wins, losses, rank_score, role, is_banned, ban_reason, last_active_at, created_at
             FROM users
             WHERE LOWER(email) LIKE LOWER(?) OR LOWER(display_name) LIKE LOWER(?) OR LOWER(COALESCE(username,'')) LIKE LOWER(?)
             ORDER BY created_at DESC LIMIT 100`
          )
          .all(like, like, like)
      : db
          .prepare(
            `SELECT id, email, display_name, username, level, xp, wins, losses, rank_score, role, is_banned, ban_reason, last_active_at, created_at
             FROM users ORDER BY created_at DESC LIMIT 100`
          )
          .all();
    return { users: rows };
  });

  app.patch('/api/admin/users/:userId/ban', { preHandler: requireAdmin }, async (request, reply) => {
    const { userId } = request.params as { userId: string };
    const parsed = banSchema.safeParse(request.body);
    if (!parsed.success) return reply.code(400).send({ error: 'VALIDATION_ERROR' });
    if (userId === request.authUser!.id) {
      return reply.code(400).send({ error: 'CANNOT_BAN_SELF' });
    }
    const res = db
      .prepare('UPDATE users SET is_banned = ?, ban_reason = ?, updated_at = ? WHERE id = ?')
      .run(parsed.data.isBanned ? 1 : 0, parsed.data.reason || null, new Date().toISOString(), userId);
    if (res.changes === 0) return reply.code(404).send({ error: 'USER_NOT_FOUND' });

    if (parsed.data.isBanned) {
      getIo()?.to(`user:${userId}`).emit('account:banned', { reason: parsed.data.reason || 'Suspended' });
    }
    return reply.send({ ok: true, userId, isBanned: parsed.data.isBanned });
  });

  // 3. Questions CRUD + Bulk Import
  app.get('/api/admin/questions', { preHandler: requireAdmin }, async (request) => {
    const { categoryId, difficulty, q } = request.query as {
      categoryId?: string;
      difficulty?: string;
      q?: string;
    };
    const clauses: string[] = [];
    const params: unknown[] = [];
    if (categoryId) {
      clauses.push('category_id = ?');
      params.push(categoryId);
    }
    if (difficulty) {
      clauses.push('difficulty = ?');
      params.push(difficulty);
    }
    if (q && q.trim()) {
      clauses.push('(text_ar LIKE ? OR text_en LIKE ?)');
      params.push(`%${q.trim()}%`, `%${q.trim()}%`);
    }
    const where = clauses.length > 0 ? `WHERE ${clauses.join(' AND ')}` : '';
    const rows = db
      .prepare(`SELECT * FROM questions ${where} ORDER BY updated_at DESC LIMIT 200`)
      .all(...params) as Array<Record<string, unknown>>;

    return {
      questions: rows.map((r) => ({
        id: r.id,
        categoryId: r.category_id,
        difficulty: r.difficulty,
        questionType: r.question_type,
        textAr: r.text_ar,
        textEn: r.text_en,
        optionsAr: r.options_ar ? JSON.parse(String(r.options_ar)) : null,
        optionsEn: r.options_en ? JSON.parse(String(r.options_en)) : null,
        correctIndex: r.correct_index,
        explanationAr: r.explanation_ar,
        explanationEn: r.explanation_en,
        isActive: r.is_active === 1
      }))
    };
  });

  app.post('/api/admin/questions', { preHandler: requireAdmin }, async (request, reply) => {
    const parsed = questionSchema.safeParse(request.body);
    if (!parsed.success) return reply.code(400).send({ error: 'VALIDATION_ERROR', details: parsed.error.flatten() });
    const d = parsed.data;
    if (d.questionType === 'objective' && (!d.optionsAr || !d.optionsEn || d.correctIndex == null)) {
      return reply.code(400).send({ error: 'OBJECTIVE_OPTIONS_REQUIRED' });
    }
    const id = `q_${crypto.randomUUID()}`;
    const now = new Date().toISOString();
    db.prepare(
      `INSERT INTO questions (
        id, category_id, difficulty, question_type, text_ar, text_en,
        options_ar, options_en, correct_index, explanation_ar, explanation_en,
        is_active, created_at, updated_at
      ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
    ).run(
      id,
      d.categoryId,
      d.difficulty,
      d.questionType,
      d.textAr,
      d.textEn,
      d.optionsAr ? JSON.stringify(d.optionsAr) : null,
      d.optionsEn ? JSON.stringify(d.optionsEn) : null,
      d.questionType === 'objective' ? d.correctIndex : null,
      d.explanationAr,
      d.explanationEn,
      d.isActive ? 1 : 0,
      now,
      now
    );
    return reply.code(201).send({ id, ...d });
  });

  app.patch('/api/admin/questions/:questionId', { preHandler: requireAdmin }, async (request, reply) => {
    const { questionId } = request.params as { questionId: string };
    const parsed = questionSchema.partial().safeParse(request.body);
    if (!parsed.success) return reply.code(400).send({ error: 'VALIDATION_ERROR' });

    const existing = db.prepare('SELECT * FROM questions WHERE id = ?').get(questionId) as Record<string, unknown> | undefined;
    if (!existing) return reply.code(404).send({ error: 'QUESTION_NOT_FOUND' });

    const d = parsed.data;
    db.prepare(
      `UPDATE questions SET
        category_id = ?, difficulty = ?, question_type = ?, text_ar = ?, text_en = ?,
        options_ar = ?, options_en = ?, correct_index = ?, explanation_ar = ?, explanation_en = ?,
        is_active = ?, updated_at = ?
       WHERE id = ?`
    ).run(
      d.categoryId ?? existing.category_id,
      d.difficulty ?? existing.difficulty,
      d.questionType ?? existing.question_type,
      d.textAr ?? existing.text_ar,
      d.textEn ?? existing.text_en,
      d.optionsAr !== undefined ? (d.optionsAr ? JSON.stringify(d.optionsAr) : null) : existing.options_ar,
      d.optionsEn !== undefined ? (d.optionsEn ? JSON.stringify(d.optionsEn) : null) : existing.options_en,
      d.correctIndex !== undefined ? d.correctIndex : existing.correct_index,
      d.explanationAr ?? existing.explanation_ar,
      d.explanationEn ?? existing.explanation_en,
      d.isActive !== undefined ? (d.isActive ? 1 : 0) : existing.is_active,
      new Date().toISOString(),
      questionId
    );
    return reply.send({ ok: true, id: questionId });
  });

  app.delete('/api/admin/questions/:questionId', { preHandler: requireAdmin }, async (request, reply) => {
    const { questionId } = request.params as { questionId: string };
    const res = db.prepare('DELETE FROM questions WHERE id = ?').run(questionId);
    if (res.changes === 0) return reply.code(404).send({ error: 'QUESTION_NOT_FOUND' });
    return reply.send({ ok: true });
  });

  // 4. Categories Management
  app.get('/api/admin/categories', { preHandler: requireAdmin }, async () => {
    const rows = db
      .prepare(
        `SELECT c.*, COUNT(q.id) AS question_count
         FROM categories c
         LEFT JOIN questions q ON q.category_id = c.id
         GROUP BY c.id ORDER BY c.sort_order ASC`
      )
      .all();
    return { categories: rows };
  });

  app.patch('/api/admin/categories/:categoryId', { preHandler: requireAdmin }, async (request, reply) => {
    const { categoryId } = request.params as { categoryId: string };
    const parsed = categoryUpdateSchema.safeParse(request.body);
    if (!parsed.success) return reply.code(400).send({ error: 'VALIDATION_ERROR' });
    const existing = db.prepare('SELECT * FROM categories WHERE id = ?').get(categoryId) as Record<string, unknown> | undefined;
    if (!existing) return reply.code(404).send({ error: 'CATEGORY_NOT_FOUND' });

    const d = parsed.data;
    db.prepare(
      `UPDATE categories SET name_ar = ?, name_en = ?, description_ar = ?, description_en = ?,
       is_sensitive = ?, is_enabled = ?, sort_order = ? WHERE id = ?`
    ).run(
      d.nameAr ?? existing.name_ar,
      d.nameEn ?? existing.name_en,
      d.descriptionAr ?? existing.description_ar,
      d.descriptionEn ?? existing.description_en,
      d.isSensitive !== undefined ? (d.isSensitive ? 1 : 0) : existing.is_sensitive,
      d.isEnabled !== undefined ? (d.isEnabled ? 1 : 0) : existing.is_enabled,
      d.sortOrder ?? existing.sort_order,
      categoryId
    );
    return reply.send({ ok: true });
  });

  // 5. Live Rooms & Matches Monitoring
  app.get('/api/admin/live', { preHandler: requireAdmin }, async () => {
    const roomIds = db
      .prepare("SELECT id FROM rooms WHERE status IN ('WAITING', 'PLAYING') ORDER BY updated_at DESC LIMIT 100")
      .all() as Array<{ id: string }>;
    const rooms = roomIds.map((r) => roomManager.getRoomById(r.id)).filter(Boolean);
    const liveMatches = matchEngine.listActiveMatches();
    return { rooms, liveMatches };
  });

  app.post('/api/admin/rooms/:roomId/close', { preHandler: requireAdmin }, async (request, reply) => {
    const { roomId } = request.params as { roomId: string };
    const active = matchEngine.getActiveMatchByRoom(roomId);
    if (active) matchEngine.abortMatch(active.id, 'ADMIN_CLOSED_ROOM');
    const closed = roomManager.closeRoom(roomId);
    getIo()?.to(`room:${roomId}`).emit('room:closed', { roomId, reason: 'ADMIN_CLOSED' });
    return reply.send({ ok: closed });
  });

  // 6. Reports Moderation
  app.get('/api/admin/reports', { preHandler: requireAdmin }, async () => {
    const rows = db
      .prepare(
        `SELECT r.*, u.display_name AS reporter_name, u.username AS reporter_username
         FROM reports r JOIN users u ON u.id = r.reporter_id
         ORDER BY CASE r.status WHEN 'OPEN' THEN 0 WHEN 'REVIEWING' THEN 1 ELSE 2 END, r.created_at DESC
         LIMIT 100`
      )
      .all();
    return { reports: rows };
  });

  app.patch('/api/admin/reports/:reportId', { preHandler: requireAdmin }, async (request, reply) => {
    const { reportId } = request.params as { reportId: string };
    const parsed = reportResolveSchema.safeParse(request.body);
    if (!parsed.success) return reply.code(400).send({ error: 'VALIDATION_ERROR' });
    const res = db
      .prepare('UPDATE reports SET status = ?, admin_notes = ?, resolved_by = ?, updated_at = ? WHERE id = ?')
      .run(parsed.data.status, parsed.data.adminNotes, request.authUser!.id, new Date().toISOString(), reportId);
    if (res.changes === 0) return reply.code(404).send({ error: 'REPORT_NOT_FOUND' });
    return reply.send({ ok: true });
  });

  // 7. Broadcast Global Notifications
  app.post('/api/admin/notifications/broadcast', { preHandler: requireAdmin }, async (request, reply) => {
    const parsed = broadcastSchema.safeParse(request.body);
    if (!parsed.success) return reply.code(400).send({ error: 'VALIDATION_ERROR' });
    const sentCount = await notifications.broadcastToAll(parsed.data);
    return reply.send({ ok: true, sentCount });
  });

  // 8. Global Game Settings + Live Remote Config Push (Force Update, Maintenance, Announcements)
  app.get('/api/admin/settings', { preHandler: requireAdmin }, async () => {
    const rows = db.prepare('SELECT key, value, updated_at FROM game_settings ORDER BY key ASC').all();
    return { settings: rows };
  });

  app.patch('/api/admin/settings', { preHandler: requireAdmin }, async (request, reply) => {
    const parsed = settingsPatchSchema.safeParse(request.body);
    if (!parsed.success) return reply.code(400).send({ error: 'VALIDATION_ERROR' });
    const now = new Date().toISOString();
    const stmt = db.prepare(
      `INSERT INTO game_settings (key, value, updated_at) VALUES (?, ?, ?)
       ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = excluded.updated_at`
    );
    db.transaction(() => {
      for (const [k, v] of Object.entries(parsed.data)) {
        stmt.run(k, v, now);
      }
      db.prepare(
        `INSERT INTO admin_audit_logs (id, admin_id, action, target, metadata, created_at) VALUES (?, ?, 'UPDATE_SETTINGS', 'game_settings', ?, ?)`
      ).run(`aud_${crypto.randomUUID()}`, request.authUser!.id, JSON.stringify(parsed.data), now);
    })();

    // Push updated config live to ALL connected phones immediately!
    const allRows = db.prepare('SELECT key, value FROM game_settings').all() as Array<{ key: string; value: string }>;
    const settingsMap: Record<string, string> = {};
    for (const r of allRows) settingsMap[r.key] = r.value;
    getIo()?.emit('app:config_updated', { settings: settingsMap, updatedAt: now });

    return reply.send({ ok: true, settings: settingsMap });
  });

  // 9. Security Audit Logs
  app.get('/api/admin/audit-logs', { preHandler: requireAdmin }, async () => {
    const rows = db
      .prepare(
        `SELECT a.id, a.action, a.target, a.metadata, a.created_at, u.display_name AS admin_name, u.email AS admin_email
         FROM admin_audit_logs a JOIN users u ON u.id = a.admin_id
         ORDER BY a.created_at DESC LIMIT 100`
      )
      .all();
    return { logs: rows };
  });
}
