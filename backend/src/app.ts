import fs from 'node:fs';
import path from 'node:path';
import Fastify, { type FastifyInstance } from 'fastify';
import cors from '@fastify/cors';
import helmet from '@fastify/helmet';
import multipart from '@fastify/multipart';
import rateLimit from '@fastify/rate-limit';
import fastifyStatic from '@fastify/static';
import type { Server as SocketIOServer } from 'socket.io';
import { loadConfig, type AppConfig } from './config/env.js';
import { openDatabase, type DB } from './db/connection.js';
import { seedDatabase } from './db/seed.js';
import { createGoogleVerifier, type GoogleTokenVerifier } from './auth/googleVerifier.js';
import { NotificationService } from './notifications/pushService.js';
import { RoomManager } from './engine/roomManager.js';
import { MatchEngine } from './engine/matchEngine.js';
import { registerAuthRoutes } from './routes/auth.js';
import { registerUserRoutes } from './routes/users.js';
import { registerFriendRoutes } from './routes/friends.js';
import { registerChallengeRoutes } from './routes/challenges.js';
import { registerRoomRoutes } from './routes/rooms.js';
import { registerGameDataRoutes } from './routes/gameData.js';
import { registerAdminRoutes } from './routes/admin.js';
import { attachSocketServer } from './realtime/socketServer.js';

export interface AppBundle {
  app: FastifyInstance;
  db: DB;
  config: AppConfig;
  roomManager: RoomManager;
  matchEngine: MatchEngine;
  notifications: NotificationService;
  getIo: () => SocketIOServer | null;
  start: (port?: number, host?: string) => Promise<{ url: string; io: SocketIOServer }>;
  close: () => Promise<void>;
}

export async function buildApp(options?: {
  configOverrides?: Partial<AppConfig>;
  googleVerifier?: GoogleTokenVerifier;
  questionsDir?: string;
  matchEngineOptions?: { graceMs?: number; votingTimeoutMs?: number; nextTurnDelayMs?: number };
}): Promise<AppBundle> {
  const config = loadConfig(options?.configOverrides);
  const db = openDatabase(config.databasePath);
  seedDatabase(db, options?.questionsDir);

  fs.mkdirSync(config.uploadDir, { recursive: true });

  const app = Fastify({
    logger: config.nodeEnv === 'development'
  });

  await app.register(cors, {
    origin: config.corsOrigins,
    credentials: true
  });

  await app.register(helmet, {
    contentSecurityPolicy: false,
    crossOriginResourcePolicy: { policy: 'cross-origin' }
  });

  await app.register(rateLimit, {
    max: config.nodeEnv === 'test' ? 10000 : 180,
    timeWindow: '1 minute'
  });

  await app.register(multipart, {
    limits: { fileSize: 2 * 1024 * 1024, files: 1 }
  });

  await app.register(fastifyStatic, {
    root: config.uploadDir,
    prefix: '/uploads/',
    decorateReply: false
  });

  // Optionally serve built Admin Dashboard if present
  const adminDist = path.resolve(process.cwd(), '../admin-dashboard/dist');
  if (fs.existsSync(adminDist)) {
    await app.register(fastifyStatic, {
      root: adminDist,
      prefix: '/admin/',
      decorateReply: false
    });
  }

  const googleVerifier = options?.googleVerifier ?? createGoogleVerifier(config);
  const notifications = new NotificationService(db, config);
  const roomManager = new RoomManager(db);
  const matchEngine = new MatchEngine(db, notifications, options?.matchEngineOptions);

  let io: SocketIOServer | null = null;
  const getIo = () => io;

  registerAuthRoutes(app, db, config, googleVerifier);
  registerUserRoutes(app, db, config);
  registerFriendRoutes(app, db, config, notifications);
  registerChallengeRoutes(app, db, config, roomManager, notifications, getIo);
  registerRoomRoutes(app, db, config, roomManager, matchEngine, notifications, getIo);
  registerGameDataRoutes(app, db, config, matchEngine);
  registerAdminRoutes(app, db, config, roomManager, matchEngine, notifications, getIo);

  return {
    app,
    db,
    config,
    roomManager,
    matchEngine,
    notifications,
    getIo,
    async start(port = config.port, host = config.host) {
      await app.ready();
      io = attachSocketServer(app.server, db, config, roomManager, matchEngine);
      notifications.attachSocketServer(io);
      matchEngine.attachSocketServer(io);
      const url = await app.listen({ port, host });
      return { url, io };
    },
    async close() {
      for (const m of matchEngine.listActiveMatches()) {
        matchEngine.abortMatch(m.matchId, 'SERVER_SHUTDOWN');
      }
      if (io) {
        await new Promise<void>((resolve) => io!.close(() => resolve()));
        io = null;
      }
      await app.close();
      db.close();
    }
  };
}
