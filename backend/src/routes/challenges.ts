import crypto from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import type { Server as SocketIOServer } from 'socket.io';
import { z } from 'zod';
import type { AppConfig } from '../config/env.js';
import type { DB } from '../db/connection.js';
import { createAuthGuard } from '../auth/middleware.js';
import type { RoomManager } from '../engine/roomManager.js';
import type { NotificationService } from '../notifications/pushService.js';

const sendChallengeSchema = z.object({
  receiverId: z.string().min(4),
  categoryId: z.string().default('general_culture'),
  difficulty: z.enum(['easy', 'medium', 'very_hard']).default('medium'),
  roundsPerPlayer: z.number().int().min(1).max(20).default(5),
  timeLimitSeconds: z.number().int().min(10).max(90).default(25)
});

export function registerChallengeRoutes(
  app: FastifyInstance,
  db: DB,
  config: AppConfig,
  roomManager: RoomManager,
  notifications: NotificationService,
  getIo: () => SocketIOServer | null
) {
  const requireAuth = createAuthGuard(db, config);

  app.get('/api/challenges', { preHandler: requireAuth }, async (request, reply) => {
    const userId = request.authUser!.id;
    const rows = db
      .prepare(
        `SELECT c.*,
                s.display_name AS sender_name, s.username AS sender_username, s.photo_url AS sender_photo, s.level AS sender_level,
                r.display_name AS receiver_name, r.username AS receiver_username, r.photo_url AS receiver_photo, r.level AS receiver_level
         FROM challenges c
         JOIN users s ON s.id = c.sender_id
         JOIN users r ON r.id = c.receiver_id
         WHERE c.sender_id = ? OR c.receiver_id = ?
         ORDER BY c.created_at DESC
         LIMIT 50`
      )
      .all(userId, userId) as Array<{
      id: string;
      sender_id: string;
      receiver_id: string;
      status: string;
      category_id: string;
      difficulty: string;
      rounds_per_player: number;
      time_limit_seconds: number;
      room_id: string | null;
      created_at: string;
      sender_name: string;
      sender_username: string | null;
      sender_photo: string | null;
      sender_level: number;
      receiver_name: string;
      receiver_username: string | null;
      receiver_photo: string | null;
      receiver_level: number;
    }>;

    return reply.send({
      challenges: rows.map((c) => ({
        id: c.id,
        senderId: c.sender_id,
        receiverId: c.receiver_id,
        direction: c.sender_id === userId ? 'OUTGOING' : 'INCOMING',
        status: c.status,
        categoryId: c.category_id,
        difficulty: c.difficulty,
        roundsPerPlayer: c.rounds_per_player,
        timeLimitSeconds: c.time_limit_seconds,
        roomId: c.room_id,
        sender: {
          id: c.sender_id,
          displayName: c.sender_name,
          username: c.sender_username,
          photoUrl: c.sender_photo,
          level: c.sender_level
        },
        receiver: {
          id: c.receiver_id,
          displayName: c.receiver_name,
          username: c.receiver_username,
          photoUrl: c.receiver_photo,
          level: c.receiver_level
        },
        createdAt: c.created_at
      }))
    });
  });

  app.post('/api/challenges', { preHandler: requireAuth }, async (request, reply) => {
    const parsed = sendChallengeSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'VALIDATION_ERROR', details: parsed.error.flatten() });
    }
    const senderId = request.authUser!.id;
    const { receiverId, categoryId, difficulty, roundsPerPlayer, timeLimitSeconds } = parsed.data;

    if (senderId === receiverId) {
      return reply.code(400).send({ error: 'CANNOT_CHALLENGE_SELF' });
    }

    const receiver = db.prepare('SELECT id, display_name FROM users WHERE id = ? AND is_banned = 0').get(receiverId) as
      | { id: string; display_name: string }
      | undefined;
    if (!receiver) {
      return reply.code(404).send({ error: 'RECEIVER_NOT_FOUND' });
    }

    const challengeId = `ch_${crypto.randomUUID()}`;
    const now = new Date().toISOString();

    db.prepare(
      `INSERT INTO challenges (id, sender_id, receiver_id, status, category_id, difficulty, rounds_per_player, time_limit_seconds, created_at, updated_at)
       VALUES (?, ?, ?, 'PENDING', ?, ?, ?, ?, ?, ?)`
    ).run(challengeId, senderId, receiverId, categoryId, difficulty, roundsPerPlayer, timeLimitSeconds, now, now);

    const payload = {
      id: challengeId,
      senderId,
      senderName: request.authUser!.displayName,
      receiverId,
      categoryId,
      difficulty,
      roundsPerPlayer,
      timeLimitSeconds,
      status: 'PENDING',
      createdAt: now
    };

    getIo()?.to(`user:${receiverId}`).emit('challenge:received', payload);

    await notifications.send({
      userId: receiverId,
      type: 'CHALLENGE_RECEIVED',
      titleAr: 'تحدّي جديد!',
      titleEn: 'New Challenge!',
      bodyAr: `يتحداك ${request.authUser!.displayName} في مباراة ذكاء مباشرة!`,
      bodyEn: `${request.authUser!.displayName} challenged you to a live match!`,
      payload: { challengeId, senderId, categoryId, difficulty }
    });

    return reply.code(201).send({ challenge: payload });
  });

  app.post('/api/challenges/:challengeId/accept', { preHandler: requireAuth }, async (request, reply) => {
    const { challengeId } = request.params as { challengeId: string };
    const userId = request.authUser!.id;

    const challenge = db.prepare('SELECT * FROM challenges WHERE id = ?').get(challengeId) as
      | {
          id: string;
          sender_id: string;
          receiver_id: string;
          status: string;
          category_id: string;
          difficulty: 'easy' | 'medium' | 'very_hard';
          rounds_per_player: number;
          time_limit_seconds: number;
        }
      | undefined;

    if (!challenge || challenge.receiver_id !== userId) {
      return reply.code(404).send({ error: 'CHALLENGE_NOT_FOUND' });
    }
    if (challenge.status !== 'PENDING') {
      return reply.code(409).send({ error: 'CHALLENGE_NOT_PENDING', status: challenge.status });
    }

    // Create private room between both players automatically
    const room = roomManager.createRoom({
      hostId: challenge.sender_id,
      name: `تحدّي خاص`,
      visibility: 'PRIVATE',
      maxPlayers: 2,
      categoryId: challenge.category_id,
      difficulty: challenge.difficulty,
      roundsPerPlayer: challenge.rounds_per_player,
      timeLimitSeconds: challenge.time_limit_seconds,
      allowEmbarrassing: challenge.category_id === 'embarrassing_debate',
      voiceEnabled: true
    });
    const joinedRoom = roomManager.joinRoom(room.id, userId);

    db.prepare(`UPDATE challenges SET status = 'ACCEPTED', room_id = ?, updated_at = ? WHERE id = ?`).run(
      joinedRoom.id,
      new Date().toISOString(),
      challengeId
    );

    const acceptedEvent = {
      challengeId,
      room: joinedRoom
    };
    getIo()?.to(`user:${challenge.sender_id}`).emit('challenge:accepted', acceptedEvent);
    getIo()?.to(`user:${userId}`).emit('challenge:accepted', acceptedEvent);

    await notifications.send({
      userId: challenge.sender_id,
      type: 'CHALLENGE_ACCEPTED',
      titleAr: 'تم قبول التحدي!',
      titleEn: 'Challenge Accepted!',
      bodyAr: `قبل ${request.authUser!.displayName} التحدي، الغرفة الخاصة جاهزة الآن!`,
      bodyEn: `${request.authUser!.displayName} accepted your challenge! The private room is ready.`,
      payload: { challengeId, roomId: joinedRoom.id, roomCode: joinedRoom.code }
    });

    return reply.send({ challengeId, status: 'ACCEPTED', room: joinedRoom });
  });

  app.post('/api/challenges/:challengeId/reject', { preHandler: requireAuth }, async (request, reply) => {
    const { challengeId } = request.params as { challengeId: string };
    const userId = request.authUser!.id;
    const challenge = db.prepare('SELECT id, sender_id, receiver_id, status FROM challenges WHERE id = ?').get(challengeId) as
      | { id: string; sender_id: string; receiver_id: string; status: string }
      | undefined;

    if (!challenge || challenge.receiver_id !== userId || challenge.status !== 'PENDING') {
      return reply.code(404).send({ error: 'CHALLENGE_NOT_FOUND' });
    }

    db.prepare(`UPDATE challenges SET status = 'REJECTED', updated_at = ? WHERE id = ?`).run(
      new Date().toISOString(),
      challengeId
    );

    getIo()?.to(`user:${challenge.sender_id}`).emit('challenge:rejected', { challengeId });

    await notifications.send({
      userId: challenge.sender_id,
      type: 'CHALLENGE_REJECTED',
      titleAr: 'تم رفض التحدي',
      titleEn: 'Challenge Declined',
      bodyAr: `اعتذر ${request.authUser!.displayName} عن التحدي حالياً`,
      bodyEn: `${request.authUser!.displayName} declined the challenge for now`,
      payload: { challengeId }
    });

    return reply.send({ ok: true, status: 'REJECTED' });
  });
}
