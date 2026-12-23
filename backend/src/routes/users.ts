import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { AppConfig } from '../config/env.js';
import type { DB } from '../db/connection.js';
import { createAuthGuard } from '../auth/middleware.js';
import { formatUserProfile } from './auth.js';

const updateProfileSchema = z.object({
  displayName: z.string().trim().min(2).max(40).optional(),
  username: z
    .string()
    .trim()
    .toLowerCase()
    .regex(/^[a-z0-9_]{3,24}$/, 'Username must be 3-24 characters (a-z, 0-9, _)')
    .optional(),
  bio: z.string().trim().max(240).optional(),
  allowEmbarrassing: z.boolean().optional(),
  language: z.enum(['ar', 'en']).optional(),
  theme: z.enum(['dark', 'light']).optional(),
  soundEnabled: z.boolean().optional()
});

const fcmTokenSchema = z.object({
  fcmToken: z.string().min(10).max(500)
});

function detectImageExt(buf: Buffer): 'jpg' | 'png' | 'webp' | null {
  if (buf.length < 12) return null;
  if (buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff) return 'jpg';
  if (buf[0] === 0x89 && buf[1] === 0x50 && buf[2] === 0x4e && buf[3] === 0x47) return 'png';
  if (
    buf[0] === 0x52 &&
    buf[1] === 0x49 &&
    buf[2] === 0x46 &&
    buf[3] === 0x46 &&
    buf[8] === 0x57 &&
    buf[9] === 0x45 &&
    buf[10] === 0x42 &&
    buf[11] === 0x50
  ) {
    return 'webp';
  }
  return null;
}

export function registerUserRoutes(app: FastifyInstance, db: DB, config: AppConfig) {
  const requireAuth = createAuthGuard(db, config);

  app.patch('/api/users/me', { preHandler: requireAuth }, async (request, reply) => {
    const parsed = updateProfileSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'VALIDATION_ERROR', details: parsed.error.flatten() });
    }

    const userId = request.authUser!.id;
    const data = parsed.data;

    if (data.username) {
      const taken = db
        .prepare('SELECT id FROM users WHERE LOWER(username) = LOWER(?) AND id != ?')
        .get(data.username, userId);
      if (taken) {
        return reply.code(409).send({ error: 'USERNAME_TAKEN', message: 'This username is already taken' });
      }
    }

    const fields: string[] = [];
    const values: unknown[] = [];

    if (data.displayName !== undefined) {
      fields.push('display_name = ?');
      values.push(data.displayName);
    }
    if (data.username !== undefined) {
      fields.push('username = ?');
      values.push(data.username);
    }
    if (data.bio !== undefined) {
      fields.push('bio = ?');
      values.push(data.bio);
    }
    if (data.allowEmbarrassing !== undefined) {
      fields.push('allow_embarrassing = ?');
      values.push(data.allowEmbarrassing ? 1 : 0);
    }
    if (data.language !== undefined) {
      fields.push('language = ?');
      values.push(data.language);
    }
    if (data.theme !== undefined) {
      fields.push('theme = ?');
      values.push(data.theme);
    }
    if (data.soundEnabled !== undefined) {
      fields.push('sound_enabled = ?');
      values.push(data.soundEnabled ? 1 : 0);
    }

    if (fields.length > 0) {
      fields.push('updated_at = ?');
      values.push(new Date().toISOString(), userId);
      db.prepare(`UPDATE users SET ${fields.join(', ')} WHERE id = ?`).run(...values);
    }

    return reply.send({ user: formatUserProfile(db, userId) });
  });

  app.post('/api/users/me/fcm-token', { preHandler: requireAuth }, async (request, reply) => {
    const parsed = fcmTokenSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'VALIDATION_ERROR' });
    }
    db.prepare('UPDATE users SET fcm_token = ?, updated_at = ? WHERE id = ?').run(
      parsed.data.fcmToken,
      new Date().toISOString(),
      request.authUser!.id
    );
    return reply.send({ ok: true });
  });

  app.post('/api/users/me/avatar', { preHandler: requireAuth }, async (request, reply) => {
    const file = await request.file();
    if (!file) {
      return reply.code(400).send({ error: 'NO_FILE', message: 'Image file is required' });
    }
    const buf = await file.toBuffer();
    if (buf.length > 2 * 1024 * 1024) {
      return reply.code(413).send({ error: 'FILE_TOO_LARGE', message: 'Max avatar size is 2MB' });
    }
    const ext = detectImageExt(buf);
    if (!ext) {
      return reply.code(400).send({ error: 'INVALID_IMAGE', message: 'Only JPEG, PNG, and WebP images are allowed' });
    }

    const avatarsDir = path.join(config.uploadDir, 'avatars');
    fs.mkdirSync(avatarsDir, { recursive: true });
    const filename = `${request.authUser!.id}_${crypto.randomBytes(6).toString('hex')}.${ext}`;
    fs.writeFileSync(path.join(avatarsDir, filename), buf);

    const photoUrl = `${config.publicBaseUrl}/uploads/avatars/${filename}`;
    db.prepare('UPDATE users SET photo_url = ?, updated_at = ? WHERE id = ?').run(
      photoUrl,
      new Date().toISOString(),
      request.authUser!.id
    );

    return reply.send({ photoUrl, user: formatUserProfile(db, request.authUser!.id) });
  });

  app.get('/api/users/check-username/:username', { preHandler: requireAuth }, async (request, reply) => {
    const { username } = request.params as { username: string };
    const clean = username.trim().toLowerCase();
    if (!/^[a-z0-9_]{3,24}$/.test(clean)) {
      return reply.send({ available: false, reason: 'INVALID_FORMAT' });
    }
    const existing = db
      .prepare('SELECT id FROM users WHERE LOWER(username) = LOWER(?) AND id != ?')
      .get(clean, request.authUser!.id);
    return reply.send({ available: !existing });
  });

  app.get('/api/users/search', { preHandler: requireAuth }, async (request, reply) => {
    const q = String((request.query as { q?: string }).q || '').trim();
    if (q.length < 2) {
      return reply.send({ users: [] });
    }
    const like = `%${q}%`;
    const rows = db
      .prepare(
        `SELECT id, display_name, username, photo_url, bio, level, rank_score, wins, losses
         FROM users
         WHERE is_banned = 0 AND id != ?
           AND (LOWER(username) LIKE LOWER(?) OR LOWER(display_name) LIKE LOWER(?))
         ORDER BY level DESC, rank_score DESC
         LIMIT 25`
      )
      .all(request.authUser!.id, like, like) as Array<{
      id: string;
      display_name: string;
      username: string | null;
      photo_url: string | null;
      bio: string;
      level: number;
      rank_score: number;
      wins: number;
      losses: number;
    }>;

    return reply.send({
      users: rows.map((r) => ({
        id: r.id,
        displayName: r.display_name,
        username: r.username,
        photoUrl: r.photo_url,
        bio: r.bio,
        level: r.level,
        rankScore: r.rank_score,
        wins: r.wins,
        losses: r.losses
      }))
    });
  });

  app.get('/api/users/:id', { preHandler: requireAuth }, async (request, reply) => {
    const { id } = request.params as { id: string };
    const profile = formatUserProfile(db, id);
    if (!profile || profile.isBanned) {
      return reply.code(404).send({ error: 'USER_NOT_FOUND' });
    }
    // Strip private email from other players' public profiles
    const { email: _privateEmail, ...publicProfile } = profile;
    const isSelf = id === request.authUser!.id;
    return reply.send({ user: isSelf ? profile : publicProfile });
  });
}
