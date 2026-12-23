import type { FastifyReply, FastifyRequest } from 'fastify';
import type { AppConfig } from '../config/env.js';
import type { DB } from '../db/connection.js';
import { verifyAccessToken } from './jwt.js';

export interface AuthenticatedUser {
  id: string;
  email: string;
  displayName: string;
  username: string | null;
  role: 'USER' | 'ADMIN';
  isBanned: boolean;
}

declare module 'fastify' {
  interface FastifyRequest {
    authUser?: AuthenticatedUser;
  }
}

export function createAuthGuard(db: DB, config: AppConfig) {
  return async function requireAuth(request: FastifyRequest, reply: FastifyReply) {
    const authHeader = request.headers.authorization;
    if (!authHeader || !authHeader.startsWith('Bearer ')) {
      return reply.code(401).send({ error: 'UNAUTHORIZED', message: 'Missing Bearer token' });
    }
    const token = authHeader.slice('Bearer '.length).trim();
    try {
      const payload = verifyAccessToken(token, config);
      const row = db
        .prepare('SELECT id, email, display_name, username, role, is_banned, ban_reason FROM users WHERE id = ?')
        .get(payload.sub) as
        | {
            id: string;
            email: string;
            display_name: string;
            username: string | null;
            role: 'USER' | 'ADMIN';
            is_banned: number;
            ban_reason: string | null;
          }
        | undefined;

      if (!row) {
        return reply.code(401).send({ error: 'USER_NOT_FOUND', message: 'Account does not exist' });
      }
      if (row.is_banned === 1) {
        return reply.code(403).send({
          error: 'ACCOUNT_BANNED',
          message: row.ban_reason || 'This account has been suspended by an administrator.'
        });
      }

      db.prepare('UPDATE users SET last_active_at = ? WHERE id = ?').run(new Date().toISOString(), row.id);

      request.authUser = {
        id: row.id,
        email: row.email,
        displayName: row.display_name,
        username: row.username,
        role: row.role,
        isBanned: false
      };
    } catch {
      return reply.code(401).send({ error: 'INVALID_TOKEN', message: 'Invalid or expired access token' });
    }
  };
}

export function createAdminGuard(db: DB, config: AppConfig) {
  const requireAuth = createAuthGuard(db, config);
  return async function requireAdmin(request: FastifyRequest, reply: FastifyReply) {
    await requireAuth(request, reply);
    if (reply.sent) return;
    if (!request.authUser || request.authUser.role !== 'ADMIN') {
      return reply.code(403).send({ error: 'FORBIDDEN', message: 'Administrator privileges required' });
    }
  };
}
