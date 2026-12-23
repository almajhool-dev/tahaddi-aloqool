import 'dotenv/config';
import path from 'node:path';

export interface AppConfig {
  nodeEnv: 'development' | 'production' | 'test';
  port: number;
  host: string;
  publicBaseUrl: string;
  databasePath: string;
  uploadDir: string;
  jwtSecret: string;
  jwtRefreshSecret: string;
  googleClientIds: string[];
  firebaseServiceAccountPath: string;
  firebaseServiceAccountJson: string;
  adminEmails: string[];
  corsOrigins: string[] | true;
  webrtcIceServers: Array<{
    urls: string | string[];
    username?: string;
    credential?: string;
  }>;
}

function parseCsv(value: string | undefined): string[] {
  if (!value) return [];
  return value
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
}

export function loadConfig(overrides?: Partial<AppConfig>): AppConfig {
  const nodeEnv = (process.env.NODE_ENV as AppConfig['nodeEnv']) || 'development';
  const jwtSecret = process.env.JWT_SECRET || (nodeEnv === 'production' ? '' : 'dev-jwt-secret-change-in-production-64-chars-minimum-00000000');
  const jwtRefreshSecret =
    process.env.JWT_REFRESH_SECRET ||
    (nodeEnv === 'production' ? '' : 'dev-refresh-secret-change-in-production-64-chars-minimum-1111');

  if (nodeEnv === 'production' && (!jwtSecret || jwtSecret.length < 32 || !jwtRefreshSecret || jwtRefreshSecret.length < 32)) {
    throw new Error('JWT_SECRET and JWT_REFRESH_SECRET must be set to at least 32 characters in production.');
  }

  const stunUrls = parseCsv(
    process.env.WEBRTC_STUN_URLS || 'stun:stun.l.google.com:19302,stun:stun1.l.google.com:19302'
  );
  const iceServers: AppConfig['webrtcIceServers'] = [{ urls: stunUrls }];
  if (process.env.WEBRTC_TURN_URL) {
    iceServers.push({
      urls: process.env.WEBRTC_TURN_URL,
      username: process.env.WEBRTC_TURN_USERNAME || undefined,
      credential: process.env.WEBRTC_TURN_CREDENTIAL || undefined
    });
  }

  const corsRaw = process.env.CORS_ORIGINS || '*';
  const corsOrigins: string[] | true = corsRaw === '*' ? true : parseCsv(corsRaw);

  const base: AppConfig = {
    nodeEnv,
    port: Number(process.env.PORT || 8080),
    host: process.env.HOST || '0.0.0.0',
    publicBaseUrl: (process.env.PUBLIC_BASE_URL || `http://localhost:${process.env.PORT || 8080}`).replace(/\/$/, ''),
    databasePath: path.resolve(process.cwd(), process.env.DATABASE_PATH || './data/tahaddi.db'),
    uploadDir: path.resolve(process.cwd(), process.env.UPLOAD_DIR || './uploads'),
    jwtSecret,
    jwtRefreshSecret,
    googleClientIds: parseCsv(process.env.GOOGLE_CLIENT_IDS),
    firebaseServiceAccountPath: process.env.FIREBASE_SERVICE_ACCOUNT_PATH || '',
    firebaseServiceAccountJson: process.env.FIREBASE_SERVICE_ACCOUNT_JSON || '',
    adminEmails: parseCsv(process.env.ADMIN_EMAILS).map((e) => e.toLowerCase()),
    corsOrigins,
    webrtcIceServers: iceServers
  };

  return { ...base, ...overrides };
}
