import jwt from 'jsonwebtoken';
import type { AppConfig } from '../config/env.js';

export interface AccessTokenPayload {
  sub: string; // user.id
  email: string;
  role: 'USER' | 'ADMIN';
  type: 'access';
}

export interface RefreshTokenPayload {
  sub: string;
  type: 'refresh';
}

export function signAccessToken(
  user: { id: string; email: string; role: 'USER' | 'ADMIN' },
  config: AppConfig
): string {
  const payload: AccessTokenPayload = {
    sub: user.id,
    email: user.email,
    role: user.role,
    type: 'access'
  };
  return jwt.sign(payload, config.jwtSecret, { expiresIn: '2h' });
}

export function signRefreshToken(userId: string, config: AppConfig): string {
  const payload: RefreshTokenPayload = {
    sub: userId,
    type: 'refresh'
  };
  return jwt.sign(payload, config.jwtRefreshSecret, { expiresIn: '30d' });
}

export function verifyAccessToken(token: string, config: AppConfig): AccessTokenPayload {
  const decoded = jwt.verify(token, config.jwtSecret) as AccessTokenPayload;
  if (decoded.type !== 'access' || !decoded.sub) {
    throw new Error('Invalid access token');
  }
  return decoded;
}

export function verifyRefreshToken(token: string, config: AppConfig): RefreshTokenPayload {
  const decoded = jwt.verify(token, config.jwtRefreshSecret) as RefreshTokenPayload;
  if (decoded.type !== 'refresh' || !decoded.sub) {
    throw new Error('Invalid refresh token');
  }
  return decoded;
}
