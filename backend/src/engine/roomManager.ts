import crypto from 'node:crypto';
import type { DB } from '../db/connection.js';
import type { Difficulty } from './xpSystem.js';

export interface RoomMemberView {
  userId: string;
  displayName: string;
  username: string | null;
  photoUrl: string | null;
  level: number;
  role: 'HOST' | 'PLAYER';
  isReady: boolean;
  isConnected: boolean;
  inVoice: boolean;
  isMicMuted: boolean;
}

export interface RoomView {
  id: string;
  code: string;
  name: string;
  hostId: string;
  visibility: 'PRIVATE' | 'PUBLIC';
  maxPlayers: number;
  status: 'WAITING' | 'PLAYING' | 'FINISHED' | 'CLOSED';
  categoryId: string | null;
  difficulty: Difficulty;
  roundsPerPlayer: number;
  timeLimitSeconds: number;
  allowEmbarrassing: boolean;
  voiceEnabled: boolean;
  activeMatchId: string | null;
  members: RoomMemberView[];
  createdAt: string;
}

const CODE_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

export function generateRoomCode(db: DB): string {
  for (let attempt = 0; attempt < 20; attempt++) {
    let code = '';
    const bytes = crypto.randomBytes(6);
    for (let i = 0; i < 6; i++) {
      code += CODE_ALPHABET[bytes[i]! % CODE_ALPHABET.length];
    }
    const exists = db.prepare('SELECT 1 FROM rooms WHERE code = ?').get(code);
    if (!exists) return code;
  }
  return crypto.randomBytes(4).toString('hex').toUpperCase();
}

export class RoomManager {
  constructor(private readonly db: DB) {}

  createRoom(params: {
    hostId: string;
    name?: string;
    visibility: 'PRIVATE' | 'PUBLIC';
    maxPlayers?: number;
    categoryId?: string;
    difficulty?: Difficulty;
    roundsPerPlayer?: number;
    timeLimitSeconds?: number;
    allowEmbarrassing?: boolean;
    voiceEnabled?: boolean;
  }): RoomView {
    const id = `room_${crypto.randomUUID()}`;
    const code = generateRoomCode(this.db);
    const now = new Date().toISOString();
    const maxPlayers = Math.max(2, Math.min(6, params.maxPlayers ?? 2));
    const categoryId = params.categoryId || 'general_culture';
    const difficulty = params.difficulty || 'medium';
    const roundsPerPlayer = Math.max(1, Math.min(20, params.roundsPerPlayer ?? 5));
    const timeLimitSeconds = Math.max(10, Math.min(90, params.timeLimitSeconds ?? 25));
    const roomName = (params.name || '').trim() || `غرفة ${code}`;

    this.db.transaction(() => {
      this.db
        .prepare(
          `INSERT INTO rooms (
            id, code, name, host_id, visibility, max_players, status, category_id,
            difficulty, rounds_per_player, time_limit_seconds, allow_embarrassing,
            voice_enabled, created_at, updated_at
          ) VALUES (?, ?, ?, ?, ?, ?, 'WAITING', ?, ?, ?, ?, ?, ?, ?, ?)`
        )
        .run(
          id,
          code,
          roomName,
          params.hostId,
          params.visibility,
          maxPlayers,
          categoryId,
          difficulty,
          roundsPerPlayer,
          timeLimitSeconds,
          params.allowEmbarrassing ? 1 : 0,
          params.voiceEnabled === false ? 0 : 1,
          now,
          now
        );

      this.db
        .prepare(
          `INSERT INTO room_members (room_id, user_id, role, is_ready, is_connected, in_voice, is_mic_muted, joined_at)
           VALUES (?, ?, 'HOST', 1, 1, 0, 0, ?)`
        )
        .run(id, params.hostId, now);
    })();

    return this.getRoomById(id)!;
  }

  getRoomById(roomId: string): RoomView | null {
    const row = this.db.prepare('SELECT * FROM rooms WHERE id = ?').get(roomId) as
      | {
          id: string;
          code: string;
          name: string;
          host_id: string;
          visibility: 'PRIVATE' | 'PUBLIC';
          max_players: number;
          status: 'WAITING' | 'PLAYING' | 'FINISHED' | 'CLOSED';
          category_id: string | null;
          difficulty: Difficulty;
          rounds_per_player: number;
          time_limit_seconds: number;
          allow_embarrassing: number;
          voice_enabled: number;
          active_match_id: string | null;
          created_at: string;
        }
      | undefined;

    if (!row) return null;

    const memberRows = this.db
      .prepare(
        `SELECT rm.user_id, rm.role, rm.is_ready, rm.is_connected, rm.in_voice, rm.is_mic_muted,
                u.display_name, u.username, u.photo_url, u.level
         FROM room_members rm
         JOIN users u ON u.id = rm.user_id
         WHERE rm.room_id = ?
         ORDER BY CASE rm.role WHEN 'HOST' THEN 0 ELSE 1 END, rm.joined_at ASC`
      )
      .all(roomId) as Array<{
      user_id: string;
      role: 'HOST' | 'PLAYER';
      is_ready: number;
      is_connected: number;
      in_voice: number;
      is_mic_muted: number;
      display_name: string;
      username: string | null;
      photo_url: string | null;
      level: number;
    }>;

    return {
      id: row.id,
      code: row.code,
      name: row.name,
      hostId: row.host_id,
      visibility: row.visibility,
      maxPlayers: row.max_players,
      status: row.status,
      categoryId: row.category_id,
      difficulty: row.difficulty,
      roundsPerPlayer: row.rounds_per_player,
      timeLimitSeconds: row.time_limit_seconds,
      allowEmbarrassing: row.allow_embarrassing === 1,
      voiceEnabled: row.voice_enabled === 1,
      activeMatchId: row.active_match_id,
      createdAt: row.created_at,
      members: memberRows.map((m) => ({
        userId: m.user_id,
        displayName: m.display_name,
        username: m.username,
        photoUrl: m.photo_url,
        level: m.level,
        role: m.role,
        isReady: m.is_ready === 1,
        isConnected: m.is_connected === 1,
        inVoice: m.in_voice === 1,
        isMicMuted: m.is_mic_muted === 1
      }))
    };
  }

  getRoomByCode(code: string): RoomView | null {
    const row = this.db
      .prepare('SELECT id FROM rooms WHERE UPPER(code) = UPPER(?)')
      .get(code.trim()) as { id: string } | undefined;
    return row ? this.getRoomById(row.id) : null;
  }

  joinRoom(roomId: string, userId: string): RoomView {
    const room = this.getRoomById(roomId);
    if (!room) throw new Error('ROOM_NOT_FOUND');
    if (room.status === 'CLOSED') throw new Error('ROOM_CLOSED');

    const alreadyMember = room.members.find((m) => m.userId === userId);
    if (alreadyMember) {
      this.db
        .prepare('UPDATE room_members SET is_connected = 1 WHERE room_id = ? AND user_id = ?')
        .run(roomId, userId);
      return this.getRoomById(roomId)!;
    }

    if (room.status === 'PLAYING') throw new Error('MATCH_ALREADY_STARTED');
    if (room.members.length >= room.maxPlayers) throw new Error('ROOM_FULL');

    this.db
      .prepare(
        `INSERT INTO room_members (room_id, user_id, role, is_ready, is_connected, in_voice, is_mic_muted, joined_at)
         VALUES (?, ?, 'PLAYER', 0, 1, 0, 0, ?)`
      )
      .run(roomId, userId, new Date().toISOString());

    return this.getRoomById(roomId)!;
  }

  leaveRoom(roomId: string, userId: string): { room: RoomView | null; closed: boolean } {
    const room = this.getRoomById(roomId);
    if (!room) return { room: null, closed: true };

    const now = new Date().toISOString();
    this.db.prepare('DELETE FROM room_members WHERE room_id = ? AND user_id = ?').run(roomId, userId);

    const remaining = this.db
      .prepare('SELECT user_id FROM room_members WHERE room_id = ? ORDER BY joined_at ASC')
      .all(roomId) as Array<{ user_id: string }>;

    if (remaining.length === 0) {
      this.db.prepare(`UPDATE rooms SET status = 'CLOSED', updated_at = ? WHERE id = ?`).run(now, roomId);
      return { room: null, closed: true };
    }

    // Transfer host if the host left
    if (room.hostId === userId) {
      const nextHostId = remaining[0]!.user_id;
      this.db.prepare('UPDATE rooms SET host_id = ?, updated_at = ? WHERE id = ?').run(nextHostId, now, roomId);
      this.db
        .prepare(`UPDATE room_members SET role = 'HOST', is_ready = 1 WHERE room_id = ? AND user_id = ?`)
        .run(roomId, nextHostId);
    }

    return { room: this.getRoomById(roomId), closed: false };
  }

  updateSettings(
    roomId: string,
    actorId: string,
    patch: {
      name?: string;
      categoryId?: string;
      difficulty?: Difficulty;
      roundsPerPlayer?: number;
      timeLimitSeconds?: number;
      allowEmbarrassing?: boolean;
      maxPlayers?: number;
      voiceEnabled?: boolean;
    }
  ): RoomView {
    const room = this.getRoomById(roomId);
    if (!room) throw new Error('ROOM_NOT_FOUND');
    if (room.hostId !== actorId) throw new Error('ONLY_HOST_CAN_UPDATE');
    if (room.status === 'PLAYING') throw new Error('CANNOT_EDIT_DURING_MATCH');

    const now = new Date().toISOString();
    const maxPlayers = patch.maxPlayers
      ? Math.max(room.members.length, Math.min(6, patch.maxPlayers))
      : room.maxPlayers;

    this.db
      .prepare(
        `UPDATE rooms SET
          name = ?,
          category_id = ?,
          difficulty = ?,
          rounds_per_player = ?,
          time_limit_seconds = ?,
          allow_embarrassing = ?,
          max_players = ?,
          voice_enabled = ?,
          updated_at = ?
         WHERE id = ?`
      )
      .run(
        patch.name?.trim() || room.name,
        patch.categoryId ?? room.categoryId,
        patch.difficulty ?? room.difficulty,
        patch.roundsPerPlayer ? Math.max(1, Math.min(20, patch.roundsPerPlayer)) : room.roundsPerPlayer,
        patch.timeLimitSeconds ? Math.max(10, Math.min(90, patch.timeLimitSeconds)) : room.timeLimitSeconds,
        patch.allowEmbarrassing !== undefined ? (patch.allowEmbarrassing ? 1 : 0) : room.allowEmbarrassing ? 1 : 0,
        maxPlayers,
        patch.voiceEnabled !== undefined ? (patch.voiceEnabled ? 1 : 0) : room.voiceEnabled ? 1 : 0,
        now,
        roomId
      );

    return this.getRoomById(roomId)!;
  }

  setReady(roomId: string, userId: string, isReady: boolean): RoomView {
    this.db
      .prepare('UPDATE room_members SET is_ready = ? WHERE room_id = ? AND user_id = ?')
      .run(isReady ? 1 : 0, roomId, userId);
    const room = this.getRoomById(roomId);
    if (!room) throw new Error('ROOM_NOT_FOUND');
    return room;
  }

  setVoiceState(roomId: string, userId: string, state: { inVoice?: boolean; isMicMuted?: boolean }): RoomView | null {
    const existing = this.db
      .prepare('SELECT in_voice, is_mic_muted FROM room_members WHERE room_id = ? AND user_id = ?')
      .get(roomId, userId) as { in_voice: number; is_mic_muted: number } | undefined;
    if (!existing) return null;

    const inVoice = state.inVoice !== undefined ? (state.inVoice ? 1 : 0) : existing.in_voice;
    const isMicMuted = state.isMicMuted !== undefined ? (state.isMicMuted ? 1 : 0) : existing.is_mic_muted;

    this.db
      .prepare('UPDATE room_members SET in_voice = ?, is_mic_muted = ? WHERE room_id = ? AND user_id = ?')
      .run(inVoice, isMicMuted, roomId, userId);
    return this.getRoomById(roomId);
  }

  addChatMessage(roomId: string, userId: string, message: string) {
    const cleaned = message.trim().slice(0, 500);
    if (!cleaned) throw new Error('EMPTY_MESSAGE');
    const id = `msg_${crypto.randomUUID()}`;
    const now = new Date().toISOString();

    this.db
      .prepare('INSERT INTO room_messages (id, room_id, user_id, message, created_at) VALUES (?, ?, ?, ?, ?)')
      .run(id, roomId, userId, cleaned, now);

    const user = this.db
      .prepare('SELECT display_name, username, photo_url, level FROM users WHERE id = ?')
      .get(userId) as { display_name: string; username: string | null; photo_url: string | null; level: number };

    return {
      id,
      roomId,
      userId,
      displayName: user.display_name,
      username: user.username,
      photoUrl: user.photo_url,
      level: user.level,
      message: cleaned,
      createdAt: now
    };
  }

  listMessages(roomId: string, limit = 50) {
    const rows = this.db
      .prepare(
        `SELECT m.id, m.room_id, m.user_id, m.message, m.created_at,
                u.display_name, u.username, u.photo_url, u.level
         FROM room_messages m
         JOIN users u ON u.id = m.user_id
         WHERE m.room_id = ?
         ORDER BY m.created_at DESC
         LIMIT ?`
      )
      .all(roomId, limit) as Array<{
      id: string;
      room_id: string;
      user_id: string;
      message: string;
      created_at: string;
      display_name: string;
      username: string | null;
      photo_url: string | null;
      level: number;
    }>;

    return rows.reverse().map((r) => ({
      id: r.id,
      roomId: r.room_id,
      userId: r.user_id,
      displayName: r.display_name,
      username: r.username,
      photoUrl: r.photo_url,
      level: r.level,
      message: r.message,
      createdAt: r.created_at
    }));
  }

  listPublicRooms(): RoomView[] {
    const rows = this.db
      .prepare(
        `SELECT id FROM rooms
         WHERE visibility = 'PUBLIC' AND status IN ('WAITING', 'PLAYING')
         ORDER BY created_at DESC LIMIT 50`
      )
      .all() as Array<{ id: string }>;
    return rows.map((r) => this.getRoomById(r.id)).filter((r): r is RoomView => Boolean(r));
  }

  listUserRooms(userId: string): RoomView[] {
    const rows = this.db
      .prepare(
        `SELECT r.id FROM rooms r
         JOIN room_members rm ON rm.room_id = r.id
         WHERE rm.user_id = ? AND r.status IN ('WAITING', 'PLAYING')
         ORDER BY r.updated_at DESC`
      )
      .all(userId) as Array<{ id: string }>;
    return rows.map((r) => this.getRoomById(r.id)).filter((r): r is RoomView => Boolean(r));
  }

  closeRoom(roomId: string): boolean {
    const now = new Date().toISOString();
    const res = this.db
      .prepare(`UPDATE rooms SET status = 'CLOSED', active_match_id = NULL, updated_at = ? WHERE id = ?`)
      .run(now, roomId);
    this.db.prepare('DELETE FROM room_members WHERE room_id = ?').run(roomId);
    return res.changes > 0;
  }
}
