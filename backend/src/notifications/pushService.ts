import crypto from 'node:crypto';
import type { Server as SocketIOServer } from 'socket.io';
import type { AppConfig } from '../config/env.js';
import type { DB } from '../db/connection.js';
import { ensureFirebaseAdmin } from '../auth/googleVerifier.js';

export type NotificationType =
  | 'CHALLENGE_RECEIVED'
  | 'CHALLENGE_ACCEPTED'
  | 'CHALLENGE_REJECTED'
  | 'ROOM_INVITE'
  | 'FRIEND_REQUEST'
  | 'FRIEND_ACCEPTED'
  | 'MATCH_ENDED'
  | 'LEVEL_UP'
  | 'ACHIEVEMENT_UNLOCKED'
  | 'ADMIN_BROADCAST';

export interface NotificationInput {
  userId: string;
  type: NotificationType;
  titleAr: string;
  titleEn: string;
  bodyAr: string;
  bodyEn: string;
  payload?: Record<string, unknown>;
}

export class NotificationService {
  private io: SocketIOServer | null = null;

  constructor(
    private readonly db: DB,
    private readonly config: AppConfig
  ) {}

  attachSocketServer(io: SocketIOServer): void {
    this.io = io;
  }

  async send(input: NotificationInput): Promise<{ id: string; fcmDispatched: boolean }> {
    const id = `notif_${crypto.randomUUID()}`;
    const now = new Date().toISOString();
    const payloadJson = input.payload ? JSON.stringify(input.payload) : null;

    this.db
      .prepare(
        `INSERT INTO notifications (id, user_id, type, title_ar, title_en, body_ar, body_en, payload, is_read, created_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, ?)`
      )
      .run(id, input.userId, input.type, input.titleAr, input.titleEn, input.bodyAr, input.bodyEn, payloadJson, now);

    const notificationRecord = {
      id,
      userId: input.userId,
      type: input.type,
      titleAr: input.titleAr,
      titleEn: input.titleEn,
      bodyAr: input.bodyAr,
      bodyEn: input.bodyEn,
      payload: input.payload || {},
      isRead: false,
      createdAt: now
    };

    // 1. Real-time in-app Socket.IO push (works immediately for online users)
    if (this.io) {
      this.io.to(`user:${input.userId}`).emit('notification:new', notificationRecord);
    }

    // 2. Firebase Cloud Messaging (FCM) push for background/closed Android devices
    let fcmDispatched = false;
    const user = this.db
      .prepare('SELECT fcm_token, language FROM users WHERE id = ?')
      .get(input.userId) as { fcm_token: string | null; language: 'ar' | 'en' } | undefined;

    if (user?.fcm_token) {
      const firebaseApp = ensureFirebaseAdmin(this.config);
      if (firebaseApp) {
        try {
          const isAr = user.language !== 'en';
          const stringData: Record<string, string> = {
            notificationId: id,
            type: input.type
          };
          if (input.payload) {
            for (const [k, v] of Object.entries(input.payload)) {
              stringData[k] = typeof v === 'string' ? v : JSON.stringify(v);
            }
          }
          await firebaseApp.messaging().send({
            token: user.fcm_token,
            notification: {
              title: isAr ? input.titleAr : input.titleEn,
              body: isAr ? input.bodyAr : input.bodyEn
            },
            data: stringData,
            android: {
              priority: 'high',
              notification: {
                channelId: 'tahaddi_alerts',
                sound: 'default'
              }
            }
          });
          fcmDispatched = true;
        } catch (err) {
          console.warn('[FCM] Failed to deliver push:', (err as Error).message);
        }
      }
    }

    return { id, fcmDispatched };
  }

  async broadcastToAll(input: {
    titleAr: string;
    titleEn: string;
    bodyAr: string;
    bodyEn: string;
    payload?: Record<string, unknown>;
  }): Promise<number> {
    const users = this.db.prepare('SELECT id FROM users WHERE is_banned = 0').all() as Array<{ id: string }>;
    for (const u of users) {
      await this.send({
        userId: u.id,
        type: 'ADMIN_BROADCAST',
        titleAr: input.titleAr,
        titleEn: input.titleEn,
        bodyAr: input.bodyAr,
        bodyEn: input.bodyEn,
        payload: input.payload
      });
    }
    return users.length;
  }
}
