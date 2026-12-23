import type { FastifyInstance } from 'fastify';
import type { Server as SocketIOServer } from 'socket.io';
import { z } from 'zod';
import type { AppConfig } from '../config/env.js';
import type { DB } from '../db/connection.js';
import { createAuthGuard } from '../auth/middleware.js';
import type { RoomManager } from '../engine/roomManager.js';
import type { MatchEngine } from '../engine/matchEngine.js';
import type { NotificationService } from '../notifications/pushService.js';

const createRoomSchema = z.object({
  name: z.string().trim().max(50).optional(),
  visibility: z.enum(['PRIVATE', 'PUBLIC']).default('PRIVATE'),
  maxPlayers: z.number().int().min(2).max(6).default(2),
  categoryId: z.string().default('general_culture'),
  difficulty: z.enum(['easy', 'medium', 'very_hard']).default('medium'),
  roundsPerPlayer: z.number().int().min(1).max(20).default(5),
  timeLimitSeconds: z.number().int().min(10).max(90).default(25),
  allowEmbarrassing: z.boolean().default(false),
  voiceEnabled: z.boolean().default(true)
});

const updateRoomSchema = z.object({
  name: z.string().trim().max(50).optional(),
  categoryId: z.string().optional(),
  difficulty: z.enum(['easy', 'medium', 'very_hard']).optional(),
  roundsPerPlayer: z.number().int().min(1).max(20).optional(),
  timeLimitSeconds: z.number().int().min(10).max(90).optional(),
  allowEmbarrassing: z.boolean().optional(),
  maxPlayers: z.number().int().min(2).max(6).optional(),
  voiceEnabled: z.boolean().optional()
});

const joinByCodeSchema = z.object({
  code: z.string().trim().min(4).max(12)
});

const inviteSchema = z.object({
  friendUserId: z.string().min(4)
});

const chatSchema = z.object({
  message: z.string().trim().min(1).max(500)
});

export function registerRoomRoutes(
  app: FastifyInstance,
  db: DB,
  config: AppConfig,
  roomManager: RoomManager,
  matchEngine: MatchEngine,
  notifications: NotificationService,
  getIo: () => SocketIOServer | null
) {
  const requireAuth = createAuthGuard(db, config);

  app.get('/api/rooms/public', { preHandler: requireAuth }, async (_request, reply) => {
    return reply.send({ rooms: roomManager.listPublicRooms() });
  });

  app.get('/api/rooms/mine', { preHandler: requireAuth }, async (request, reply) => {
    return reply.send({ rooms: roomManager.listUserRooms(request.authUser!.id) });
  });

  app.post('/api/rooms', { preHandler: requireAuth }, async (request, reply) => {
    const parsed = createRoomSchema.safeParse(request.body || {});
    if (!parsed.success) {
      return reply.code(400).send({ error: 'VALIDATION_ERROR', details: parsed.error.flatten() });
    }
    const room = roomManager.createRoom({
      hostId: request.authUser!.id,
      ...parsed.data
    });
    return reply.code(201).send({ room });
  });

  app.post('/api/rooms/join-by-code', { preHandler: requireAuth }, async (request, reply) => {
    const parsed = joinByCodeSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'VALIDATION_ERROR' });
    }
    const found = roomManager.getRoomByCode(parsed.data.code);
    if (!found) {
      return reply.code(404).send({ error: 'ROOM_NOT_FOUND' });
    }
    try {
      const room = roomManager.joinRoom(found.id, request.authUser!.id);
      getIo()?.to(`room:${room.id}`).emit('room:updated', room);
      return reply.send({ room, activeMatch: matchEngine.getSnapshotForRoom(room.id) });
    } catch (err) {
      return reply.code(409).send({ error: (err as Error).message });
    }
  });

  app.get('/api/rooms/:roomId', { preHandler: requireAuth }, async (request, reply) => {
    const { roomId } = request.params as { roomId: string };
    const room = roomManager.getRoomById(roomId);
    if (!room) return reply.code(404).send({ error: 'ROOM_NOT_FOUND' });
    return reply.send({
      room,
      messages: roomManager.listMessages(roomId, 50),
      activeMatch: matchEngine.getSnapshotForRoom(roomId)
    });
  });

  app.post('/api/rooms/:roomId/join', { preHandler: requireAuth }, async (request, reply) => {
    const { roomId } = request.params as { roomId: string };
    try {
      const room = roomManager.joinRoom(roomId, request.authUser!.id);
      getIo()?.to(`room:${room.id}`).emit('room:updated', room);
      return reply.send({ room, activeMatch: matchEngine.getSnapshotForRoom(room.id) });
    } catch (err) {
      const msg = (err as Error).message;
      return reply.code(msg === 'ROOM_NOT_FOUND' ? 404 : 409).send({ error: msg });
    }
  });

  app.post('/api/rooms/:roomId/leave', { preHandler: requireAuth }, async (request, reply) => {
    const { roomId } = request.params as { roomId: string };
    const result = roomManager.leaveRoom(roomId, request.authUser!.id);
    if (result.closed) {
      const active = matchEngine.getActiveMatchByRoom(roomId);
      if (active) matchEngine.abortMatch(active.id, 'ROOM_EMPTY');
      getIo()?.to(`room:${roomId}`).emit('room:closed', { roomId });
    } else if (result.room) {
      getIo()?.to(`room:${roomId}`).emit('room:updated', result.room);
    }
    return reply.send({ ok: true, closed: result.closed, room: result.room });
  });

  app.patch('/api/rooms/:roomId/settings', { preHandler: requireAuth }, async (request, reply) => {
    const { roomId } = request.params as { roomId: string };
    const parsed = updateRoomSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.code(400).send({ error: 'VALIDATION_ERROR', details: parsed.error.flatten() });
    }
    try {
      const room = roomManager.updateSettings(roomId, request.authUser!.id, parsed.data);
      getIo()?.to(`room:${roomId}`).emit('room:updated', room);
      return reply.send({ room });
    } catch (err) {
      const msg = (err as Error).message;
      const code = msg === 'ONLY_HOST_CAN_UPDATE' ? 403 : msg === 'ROOM_NOT_FOUND' ? 404 : 409;
      return reply.code(code).send({ error: msg });
    }
  });

  app.post('/api/rooms/:roomId/invite', { preHandler: requireAuth }, async (request, reply) => {
    const { roomId } = request.params as { roomId: string };
    const parsed = inviteSchema.safeParse(request.body);
    if (!parsed.success) return reply.code(400).send({ error: 'VALIDATION_ERROR' });

    const room = roomManager.getRoomById(roomId);
    if (!room) return reply.code(404).send({ error: 'ROOM_NOT_FOUND' });

    const invitePayload = {
      roomId: room.id,
      roomCode: room.code,
      roomName: room.name,
      inviterId: request.authUser!.id,
      inviterName: request.authUser!.displayName
    };

    getIo()?.to(`user:${parsed.data.friendUserId}`).emit('room:invite_received', invitePayload);

    await notifications.send({
      userId: parsed.data.friendUserId,
      type: 'ROOM_INVITE',
      titleAr: 'دعوة إلى غرفة لعب',
      titleEn: 'Room Invitation',
      bodyAr: `يدعوك ${request.authUser!.displayName} للانضمام إلى الغرفة (${room.code})`,
      bodyEn: `${request.authUser!.displayName} invited you to join room (${room.code})`,
      payload: invitePayload
    });

    return reply.send({ ok: true });
  });

  app.post('/api/rooms/:roomId/messages', { preHandler: requireAuth }, async (request, reply) => {
    const { roomId } = request.params as { roomId: string };
    const parsed = chatSchema.safeParse(request.body);
    if (!parsed.success) return reply.code(400).send({ error: 'VALIDATION_ERROR' });

    const room = roomManager.getRoomById(roomId);
    if (!room || !room.members.some((m) => m.userId === request.authUser!.id)) {
      return reply.code(403).send({ error: 'NOT_A_ROOM_MEMBER' });
    }

    const msg = roomManager.addChatMessage(roomId, request.authUser!.id, parsed.data.message);
    getIo()?.to(`room:${roomId}`).emit('room:chat_message', msg);
    return reply.code(201).send({ message: msg });
  });

  app.post('/api/rooms/:roomId/start-match', { preHandler: requireAuth }, async (request, reply) => {
    const { roomId } = request.params as { roomId: string };
    const room = roomManager.getRoomById(roomId);
    if (!room) return reply.code(404).send({ error: 'ROOM_NOT_FOUND' });
    if (room.hostId !== request.authUser!.id) {
      return reply.code(403).send({ error: 'ONLY_HOST_CAN_START' });
    }
    if (room.members.length < 2) {
      return reply.code(409).send({ error: 'NEED_AT_LEAST_2_PLAYERS' });
    }

    try {
      const snapshot = matchEngine.startMatch({
        roomId: room.id,
        categoryId: room.categoryId || 'general_culture',
        difficulty: room.difficulty,
        roundsPerPlayer: room.roundsPerPlayer,
        timeLimitSeconds: room.timeLimitSeconds,
        allowEmbarrassing: room.allowEmbarrassing,
        playerIds: room.members.map((m) => m.userId)
      });
      const updatedRoom = roomManager.getRoomById(roomId);
      if (updatedRoom) getIo()?.to(`room:${roomId}`).emit('room:updated', updatedRoom);
      return reply.code(201).send({ match: snapshot });
    } catch (err) {
      return reply.code(409).send({ error: (err as Error).message });
    }
  });
}
