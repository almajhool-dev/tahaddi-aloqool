import type { Server as HttpServer } from 'node:http';
import { Server as SocketIOServer, type Socket } from 'socket.io';
import type { AppConfig } from '../config/env.js';
import type { DB } from '../db/connection.js';
import { verifyAccessToken } from '../auth/jwt.js';
import type { MatchEngine } from '../engine/matchEngine.js';
import type { RoomManager } from '../engine/roomManager.js';

interface SocketUserData {
  userId: string;
  email: string;
  displayName: string;
  role: 'USER' | 'ADMIN';
  activeRooms: Set<string>;
}

export function attachSocketServer(
  httpServer: HttpServer,
  db: DB,
  config: AppConfig,
  roomManager: RoomManager,
  matchEngine: MatchEngine
): SocketIOServer {
  const io = new SocketIOServer(httpServer, {
    cors: {
      origin: config.corsOrigins,
      methods: ['GET', 'POST']
    },
    pingInterval: 15000,
    pingTimeout: 20000
  });

  // Track active socket count per user to accurately detect true offline disconnects
  const userSocketCount = new Map<string, number>();

  io.use((socket, next) => {
    const rawToken =
      (socket.handshake.auth?.token as string | undefined) ||
      (socket.handshake.headers.authorization?.replace(/^Bearer\s+/i, '') ?? '');

    if (!rawToken) {
      return next(new Error('UNAUTHORIZED'));
    }

    try {
      const payload = verifyAccessToken(rawToken, config);
      const user = db
        .prepare('SELECT id, email, display_name, role, is_banned FROM users WHERE id = ?')
        .get(payload.sub) as
        | { id: string; email: string; display_name: string; role: 'USER' | 'ADMIN'; is_banned: number }
        | undefined;
      if (!user || user.is_banned === 1) {
        return next(new Error('FORBIDDEN'));
      }
      socket.data.user = {
        userId: user.id,
        email: user.email,
        displayName: user.display_name,
        role: user.role,
        activeRooms: new Set<string>()
      } satisfies SocketUserData;
      return next();
    } catch {
      return next(new Error('INVALID_TOKEN'));
    }
  });

  io.on('connection', (socket: Socket) => {
    const u = socket.data.user as SocketUserData;
    socket.join(`user:${u.userId}`);

    // Anti-flood / DoS protection per socket (max 45 events per 5s window)
    let eventWindowStart = Date.now();
    let eventCount = 0;
    socket.use((_packet, next) => {
      const now = Date.now();
      if (now - eventWindowStart > 5000) {
        eventWindowStart = now;
        eventCount = 0;
      }
      eventCount++;
      if (eventCount > 45) {
        return next(new Error('RATE_LIMITED'));
      }
      return next();
    });

    const prevCount = userSocketCount.get(u.userId) ?? 0;
    userSocketCount.set(u.userId, prevCount + 1);

    // Reconnect recovery: automatically re-join user's rooms and restore active match snapshots!
    const existingRooms = roomManager.listUserRooms(u.userId);
    for (const r of existingRooms) {
      socket.join(`room:${r.id}`);
      u.activeRooms.add(r.id);
      db.prepare('UPDATE room_members SET is_connected = 1 WHERE room_id = ? AND user_id = ?').run(r.id, u.userId);
      const refreshed = roomManager.getRoomById(r.id);
      if (refreshed) io.to(`room:${r.id}`).emit('room:updated', refreshed);
    }

    const recoveredMatches = matchEngine.handlePlayerReconnect(u.userId);
    if (recoveredMatches.length > 0) {
      socket.emit('match:state_sync', { matches: recoveredMatches });
    }

    // --- Room Presence & Chat ---
    socket.on('room:subscribe', (payload: { roomId: string }, ack?: (res: unknown) => void) => {
      try {
        const room = roomManager.getRoomById(payload.roomId);
        if (!room || !room.members.some((m) => m.userId === u.userId)) {
          ack?.({ ok: false, error: 'NOT_A_ROOM_MEMBER' });
          return;
        }
        socket.join(`room:${room.id}`);
        u.activeRooms.add(room.id);
        ack?.({
          ok: true,
          room,
          messages: roomManager.listMessages(room.id, 50),
          activeMatch: matchEngine.getSnapshotForRoom(room.id),
          iceServers: config.webrtcIceServers
        });
      } catch (err) {
        ack?.({ ok: false, error: (err as Error).message });
      }
    });

    socket.on('room:set_ready', (payload: { roomId: string; isReady: boolean }, ack?: (res: unknown) => void) => {
      try {
        const room = roomManager.setReady(payload.roomId, u.userId, Boolean(payload.isReady));
        io.to(`room:${room.id}`).emit('room:updated', room);
        ack?.({ ok: true, room });
      } catch (err) {
        ack?.({ ok: false, error: (err as Error).message });
      }
    });

    socket.on('room:chat', (payload: { roomId: string; message: string }, ack?: (res: unknown) => void) => {
      try {
        const room = roomManager.getRoomById(payload.roomId);
        if (!room || !room.members.some((m) => m.userId === u.userId)) {
          ack?.({ ok: false, error: 'NOT_A_ROOM_MEMBER' });
          return;
        }
        const msg = roomManager.addChatMessage(payload.roomId, u.userId, payload.message);
        io.to(`room:${payload.roomId}`).emit('room:chat_message', msg);
        ack?.({ ok: true, message: msg });
      } catch (err) {
        ack?.({ ok: false, error: (err as Error).message });
      }
    });

    // --- Real-Time Authoritative Match Events ---
    socket.on(
      'match:submit_answer',
      (
        payload: { matchId: string; turnNumber: number; selectedIndex?: number; openAnswer?: string },
        ack?: (res: unknown) => void
      ) => {
        const res = matchEngine.submitAnswer({
          matchId: payload.matchId,
          userId: u.userId,
          turnNumber: payload.turnNumber,
          selectedIndex: payload.selectedIndex,
          openAnswer: payload.openAnswer
        });
        ack?.(res);
      }
    );

    socket.on(
      'match:submit_open_vote',
      (
        payload: { matchId: string; turnNumber: number; scores: Record<string, number> },
        ack?: (res: unknown) => void
      ) => {
        const res = matchEngine.submitOpenVote({
          matchId: payload.matchId,
          voterUserId: u.userId,
          turnNumber: payload.turnNumber,
          scores: payload.scores
        });
        ack?.(res);
      }
    );

    socket.on('match:request_sync', (payload: { matchId: string }, ack?: (res: unknown) => void) => {
      const snapshot = matchEngine.getSnapshot(payload.matchId);
      ack?.({ ok: Boolean(snapshot), match: snapshot });
    });

    // --- Real-Time WebRTC Voice Chat Signaling (P2P Mesh) ---
    socket.on('voice:join', (payload: { roomId: string }, ack?: (res: unknown) => void) => {
      const room = roomManager.getRoomById(payload.roomId);
      if (!room || !room.voiceEnabled || !room.members.some((m) => m.userId === u.userId)) {
        ack?.({ ok: false, error: 'VOICE_NOT_AVAILABLE' });
        return;
      }
      const updated = roomManager.setVoiceState(payload.roomId, u.userId, { inVoice: true, isMicMuted: false });
      const existingVoicePeers = (updated?.members || [])
        .filter((m) => m.inVoice && m.userId !== u.userId)
        .map((m) => ({ userId: m.userId, displayName: m.displayName, isMicMuted: m.isMicMuted }));

      socket.to(`room:${payload.roomId}`).emit('voice:peer_joined', {
        roomId: payload.roomId,
        userId: u.userId,
        displayName: u.displayName
      });
      if (updated) io.to(`room:${payload.roomId}`).emit('room:updated', updated);

      ack?.({
        ok: true,
        peers: existingVoicePeers,
        iceServers: config.webrtcIceServers
      });
    });

    socket.on('voice:leave', (payload: { roomId: string }, ack?: (res: unknown) => void) => {
      const updated = roomManager.setVoiceState(payload.roomId, u.userId, { inVoice: false, isMicMuted: false });
      socket.to(`room:${payload.roomId}`).emit('voice:peer_left', {
        roomId: payload.roomId,
        userId: u.userId
      });
      if (updated) io.to(`room:${payload.roomId}`).emit('room:updated', updated);
      ack?.({ ok: true });
    });

    socket.on('voice:mute', (payload: { roomId: string; isMuted: boolean }, ack?: (res: unknown) => void) => {
      const updated = roomManager.setVoiceState(payload.roomId, u.userId, { isMicMuted: Boolean(payload.isMuted) });
      io.to(`room:${payload.roomId}`).emit('voice:mute_changed', {
        roomId: payload.roomId,
        userId: u.userId,
        isMuted: Boolean(payload.isMuted)
      });
      if (updated) io.to(`room:${payload.roomId}`).emit('room:updated', updated);
      ack?.({ ok: true });
    });

    socket.on(
      'webrtc:offer',
      (payload: { roomId: string; targetUserId: string; sdp: unknown }) => {
        io.to(`user:${payload.targetUserId}`).emit('webrtc:offer', {
          roomId: payload.roomId,
          fromUserId: u.userId,
          sdp: payload.sdp
        });
      }
    );

    socket.on(
      'webrtc:answer',
      (payload: { roomId: string; targetUserId: string; sdp: unknown }) => {
        io.to(`user:${payload.targetUserId}`).emit('webrtc:answer', {
          roomId: payload.roomId,
          fromUserId: u.userId,
          sdp: payload.sdp
        });
      }
    );

    socket.on(
      'webrtc:ice_candidate',
      (payload: { roomId: string; targetUserId: string; candidate: unknown }) => {
        io.to(`user:${payload.targetUserId}`).emit('webrtc:ice_candidate', {
          roomId: payload.roomId,
          fromUserId: u.userId,
          candidate: payload.candidate
        });
      }
    );

    socket.on('disconnect', () => {
      const remaining = Math.max(0, (userSocketCount.get(u.userId) ?? 1) - 1);
      if (remaining === 0) {
        userSocketCount.delete(u.userId);
        for (const roomId of u.activeRooms) {
          db.prepare('UPDATE room_members SET is_connected = 0, in_voice = 0 WHERE room_id = ? AND user_id = ?').run(
            roomId,
            u.userId
          );
          const refreshed = roomManager.getRoomById(roomId);
          if (refreshed) {
            io.to(`room:${roomId}`).emit('voice:peer_left', { roomId, userId: u.userId });
            io.to(`room:${roomId}`).emit('room:updated', refreshed);
          }
        }
        matchEngine.handlePlayerDisconnect(u.userId);
      } else {
        userSocketCount.set(u.userId, remaining);
      }
    });
  });

  return io;
}
