import crypto from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import { z } from 'zod';
import type { AppConfig } from '../config/env.js';
import type { DB } from '../db/connection.js';
import { createAuthGuard } from '../auth/middleware.js';
import type { NotificationService } from '../notifications/pushService.js';

const friendRequestSchema = z.object({
  targetUserId: z.string().min(4)
});

export function registerFriendRoutes(
  app: FastifyInstance,
  db: DB,
  config: AppConfig,
  notifications: NotificationService
) {
  const requireAuth = createAuthGuard(db, config);

  app.get('/api/friends', { preHandler: requireAuth }, async (request, reply) => {
    const userId = request.authUser!.id;
    const rows = db
      .prepare(
        `SELECT u.id, u.display_name, u.username, u.photo_url, u.bio, u.level, u.rank_score, u.wins, u.losses, u.last_active_at
         FROM friendships f
         JOIN users u ON u.id = CASE WHEN f.requester_id = ? THEN f.addressee_id ELSE f.requester_id END
         WHERE (f.requester_id = ? OR f.addressee_id = ?) AND f.status = 'ACCEPTED' AND u.is_banned = 0
         ORDER BY u.last_active_at DESC`
      )
      .all(userId, userId, userId) as Array<{
      id: string;
      display_name: string;
      username: string | null;
      photo_url: string | null;
      bio: string;
      level: number;
      rank_score: number;
      wins: number;
      losses: number;
      last_active_at: string;
    }>;

    const pendingIncoming = db
      .prepare(
        `SELECT f.id AS friendship_id, f.created_at,
                u.id, u.display_name, u.username, u.photo_url, u.level
         FROM friendships f
         JOIN users u ON u.id = f.requester_id
         WHERE f.addressee_id = ? AND f.status = 'PENDING' AND u.is_banned = 0
         ORDER BY f.created_at DESC`
      )
      .all(userId) as Array<{
      friendship_id: string;
      created_at: string;
      id: string;
      display_name: string;
      username: string | null;
      photo_url: string | null;
      level: number;
    }>;

    const pendingOutgoing = db
      .prepare(
        `SELECT f.id AS friendship_id, f.created_at,
                u.id, u.display_name, u.username, u.photo_url, u.level
         FROM friendships f
         JOIN users u ON u.id = f.addressee_id
         WHERE f.requester_id = ? AND f.status = 'PENDING' AND u.is_banned = 0
         ORDER BY f.created_at DESC`
      )
      .all(userId) as Array<{
      friendship_id: string;
      created_at: string;
      id: string;
      display_name: string;
      username: string | null;
      photo_url: string | null;
      level: number;
    }>;

    return reply.send({
      friends: rows.map((r) => ({
        id: r.id,
        displayName: r.display_name,
        username: r.username,
        photoUrl: r.photo_url,
        bio: r.bio,
        level: r.level,
        rankScore: r.rank_score,
        wins: r.wins,
        losses: r.losses,
        lastActiveAt: r.last_active_at
      })),
      incomingRequests: pendingIncoming.map((r) => ({
        friendshipId: r.friendship_id,
        userId: r.id,
        displayName: r.display_name,
        username: r.username,
        photoUrl: r.photo_url,
        level: r.level,
        createdAt: r.created_at
      })),
      outgoingRequests: pendingOutgoing.map((r) => ({
        friendshipId: r.friendship_id,
        userId: r.id,
        displayName: r.display_name,
        username: r.username,
        photoUrl: r.photo_url,
        level: r.level,
        createdAt: r.created_at
      }))
    });
  });

  app.post('/api/friends/request', { preHandler: requireAuth }, async (request, reply) => {
    const parsed = friendRequestSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'VALIDATION_ERROR' });
    }
    const requesterId = request.authUser!.id;
    const targetId = parsed.data.targetUserId;
    if (requesterId === targetId) {
      return reply.code(400).send({ error: 'CANNOT_ADD_SELF' });
    }

    const target = db.prepare('SELECT id FROM users WHERE id = ? AND is_banned = 0').get(targetId);
    if (!target) {
      return reply.code(404).send({ error: 'USER_NOT_FOUND' });
    }

    const existing = db
      .prepare(
        `SELECT id, requester_id, addressee_id, status FROM friendships
         WHERE (requester_id = ? AND addressee_id = ?) OR (requester_id = ? AND addressee_id = ?)`
      )
      .get(requesterId, targetId, targetId, requesterId) as
      | { id: string; requester_id: string; addressee_id: string; status: string }
      | undefined;

    const now = new Date().toISOString();

    if (existing) {
      if (existing.status === 'ACCEPTED') {
        return reply.code(409).send({ error: 'ALREADY_FRIENDS' });
      }
      if (existing.status === 'PENDING' && existing.requester_id === targetId) {
        // Mutual request -> auto-accept!
        db.prepare(`UPDATE friendships SET status = 'ACCEPTED', updated_at = ? WHERE id = ?`).run(now, existing.id);
        return reply.send({ friendshipId: existing.id, status: 'ACCEPTED' });
      }
      if (existing.status === 'PENDING') {
        return reply.code(409).send({ error: 'REQUEST_ALREADY_SENT' });
      }
      db.prepare(`UPDATE friendships SET requester_id = ?, addressee_id = ?, status = 'PENDING', updated_at = ? WHERE id = ?`).run(
        requesterId,
        targetId,
        now,
        existing.id
      );
      return reply.send({ friendshipId: existing.id, status: 'PENDING' });
    }

    const friendshipId = `fr_${crypto.randomUUID()}`;
    db.prepare(
      `INSERT INTO friendships (id, requester_id, addressee_id, status, created_at, updated_at)
       VALUES (?, ?, ?, 'PENDING', ?, ?)`
    ).run(friendshipId, requesterId, targetId, now, now);

    await notifications.send({
      userId: targetId,
      type: 'FRIEND_REQUEST',
      titleAr: 'طلب صداقة جديد',
      titleEn: 'New Friend Request',
      bodyAr: `أرسل لك ${request.authUser!.displayName} طلب صداقة`,
      bodyEn: `${request.authUser!.displayName} sent you a friend request`,
      payload: { friendshipId, fromUserId: requesterId }
    });

    return reply.code(201).send({ friendshipId, status: 'PENDING' });
  });

  app.post('/api/friends/:friendshipId/accept', { preHandler: requireAuth }, async (request, reply) => {
    const { friendshipId } = request.params as { friendshipId: string };
    const row = db
      .prepare('SELECT id, requester_id, addressee_id, status FROM friendships WHERE id = ?')
      .get(friendshipId) as { id: string; requester_id: string; addressee_id: string; status: string } | undefined;

    if (!row || row.addressee_id !== request.authUser!.id || row.status !== 'PENDING') {
      return reply.code(404).send({ error: 'REQUEST_NOT_FOUND' });
    }

    db.prepare(`UPDATE friendships SET status = 'ACCEPTED', updated_at = ? WHERE id = ?`).run(
      new Date().toISOString(),
      friendshipId
    );

    await notifications.send({
      userId: row.requester_id,
      type: 'FRIEND_ACCEPTED',
      titleAr: 'تم قبول طلب الصداقة',
      titleEn: 'Friend Request Accepted',
      bodyAr: `قبل ${request.authUser!.displayName} طلب صداقتك`,
      bodyEn: `${request.authUser!.displayName} accepted your friend request`,
      payload: { friendshipId, userId: request.authUser!.id }
    });

    return reply.send({ ok: true, status: 'ACCEPTED' });
  });

  app.post('/api/friends/:friendshipId/reject', { preHandler: requireAuth }, async (request, reply) => {
    const { friendshipId } = request.params as { friendshipId: string };
    const row = db
      .prepare('SELECT id, addressee_id, status FROM friendships WHERE id = ?')
      .get(friendshipId) as { id: string; addressee_id: string; status: string } | undefined;

    if (!row || row.addressee_id !== request.authUser!.id || row.status !== 'PENDING') {
      return reply.code(404).send({ error: 'REQUEST_NOT_FOUND' });
    }

    db.prepare(`UPDATE friendships SET status = 'REJECTED', updated_at = ? WHERE id = ?`).run(
      new Date().toISOString(),
      friendshipId
    );
    return reply.send({ ok: true, status: 'REJECTED' });
  });

  app.delete('/api/friends/:friendUserId', { preHandler: requireAuth }, async (request, reply) => {
    const { friendUserId } = request.params as { friendUserId: string };
    const userId = request.authUser!.id;
    db.prepare(
      `DELETE FROM friendships
       WHERE (requester_id = ? AND addressee_id = ?) OR (requester_id = ? AND addressee_id = ?)`
    ).run(userId, friendUserId, friendUserId, userId);
    return reply.send({ ok: true });
  });
}
