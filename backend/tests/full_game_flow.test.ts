import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { io as ioClient, type Socket } from 'socket.io-client';
import { buildApp, type AppBundle } from '../src/app.js';
import type { GoogleTokenVerifier, VerifiedGoogleIdentity } from '../src/auth/googleVerifier.js';
import { computeLevelProgress, MAX_LEVEL, totalXpForLevel, xpRequiredForNextLevel } from '../src/engine/xpSystem.js';

/**
 * Test-only Google verifier injected exclusively in automated Vitest runs.
 * Maps synthetic test tokens to deterministic test accounts while rejecting unknown tokens.
 */
const testGoogleAccounts: Record<string, VerifiedGoogleIdentity> = {
  'valid-google-token-player-one-000001': {
    sub: 'google-sub-p1',
    email: 'ali.player1@gmail.com',
    emailVerified: true,
    name: 'علي العراقي',
    picture: 'https://example.com/p1.png'
  },
  'valid-google-token-player-two-000002': {
    sub: 'google-sub-p2',
    email: 'omar.player2@gmail.com',
    emailVerified: true,
    name: 'عمر البغدادي',
    picture: 'https://example.com/p2.png'
  },
  'valid-google-token-admin-user-000099': {
    sub: 'google-sub-admin',
    email: 'admin@tahaddi.app',
    emailVerified: true,
    name: 'مدير النظام'
  }
};

const testVerifier: GoogleTokenVerifier = {
  async verifyIdToken(token: string) {
    const account = testGoogleAccounts[token];
    if (!account) throw new Error('Invalid test Google token');
    return account;
  }
};

function waitForEvent<T = any>(socket: Socket, event: string, timeoutMs = 5000): Promise<T> {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      socket.off(event, handler);
      reject(new Error(`Timed out waiting for socket event: ${event}`));
    }, timeoutMs);
    const handler = (data: T) => {
      clearTimeout(timer);
      resolve(data);
    };
    socket.once(event, handler);
  });
}

function connectSocket(baseUrl: string, token: string): Promise<Socket> {
  return new Promise((resolve, reject) => {
    const s = ioClient(baseUrl, {
      auth: { token },
      transports: ['websocket'],
      forceNew: true
    });
    const timer = setTimeout(() => reject(new Error('Socket connection timeout')), 5000);
    s.once('connect', () => {
      clearTimeout(timer);
      resolve(s);
    });
    s.once('connect_error', (err) => {
      clearTimeout(timer);
      reject(err);
    });
  });
}

describe('تحدّي العقول — Full Production Architecture Integration Suite', () => {
  let bundle: AppBundle;
  let baseUrl: string;
  let tempDir: string;

  let p1Token: string;
  let p1Id: string;
  let p2Token: string;
  let p2Id: string;
  let adminToken: string;

  beforeAll(async () => {
    tempDir = fs.mkdtempSync(path.join(os.tmpdir(), 'tahaddi-test-'));
    bundle = await buildApp({
      configOverrides: {
        nodeEnv: 'test',
        databasePath: path.join(tempDir, 'test.db'),
        uploadDir: path.join(tempDir, 'uploads'),
        adminEmails: ['admin@tahaddi.app'],
        publicBaseUrl: 'http://127.0.0.1'
      },
      googleVerifier: testVerifier,
      matchEngineOptions: {
        graceMs: 3000,
        votingTimeoutMs: 4000,
        nextTurnDelayMs: 0
      }
    });

    // Ensure minimal test questions exist even if seed files are still being generated
    const existingQCount = (bundle.db.prepare('SELECT COUNT(*) as c FROM questions').get() as { c: number }).c;
    if (existingQCount < 30) {
      const now = new Date().toISOString();
      const ins = bundle.db.prepare(`
        INSERT OR IGNORE INTO questions (
          id, category_id, difficulty, question_type, text_ar, text_en,
          options_ar, options_en, correct_index, explanation_ar, explanation_en,
          is_active, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?)
      `);
      for (const diff of ['easy', 'medium', 'very_hard'] as const) {
        for (let i = 1; i <= 10; i++) {
          ins.run(
            `fallback_gc_${diff}_${i}`,
            'general_culture',
            diff,
            'objective',
            `سؤال ثقافي اختباري (${diff}) رقم ${i}`,
            `Cultural test question (${diff}) #${i}`,
            JSON.stringify(['خيار أ', 'خيار ب', 'خيار ج', 'خيار د']),
            JSON.stringify(['Opt A', 'Opt B', 'Opt C', 'Opt D']),
            i % 4,
            'شرح مختصر',
            'Brief explanation',
            now,
            now
          );
        }
      }
      for (let i = 1; i <= 6; i++) {
        ins.run(
          `fallback_open_medium_${i}`,
          'open_ended',
          'medium',
          'open',
          `سؤال مفتوح اختباري رقم ${i}: ما رأيك في مستقبل التعليم؟`,
          `Open test question #${i}: What is your view on the future of education?`,
          null,
          null,
          null,
          'تقييم بالمعايير',
          'Rubric evaluated',
          now,
          now
        );
      }
    }

    const started = await bundle.start(0, '127.0.0.1');
    baseUrl = started.url;
  });

  afterAll(async () => {
    await bundle.close();
    fs.rmSync(tempDir, { recursive: true, force: true });
  });

  it('1. XP & Level 1-100 progressive curve behaves accurately up to max level 100', () => {
    expect(xpRequiredForNextLevel(1)).toBeLessThan(xpRequiredForNextLevel(10));
    expect(xpRequiredForNextLevel(10)).toBeLessThan(xpRequiredForNextLevel(50));
    expect(xpRequiredForNextLevel(50)).toBeLessThan(xpRequiredForNextLevel(99));
    expect(xpRequiredForNextLevel(MAX_LEVEL)).toBe(0);

    const lv1 = computeLevelProgress(0);
    expect(lv1.level).toBe(1);

    const lv50Xp = totalXpForLevel(50);
    expect(computeLevelProgress(lv50Xp).level).toBe(50);

    const lv100Xp = totalXpForLevel(100);
    const maxProg = computeLevelProgress(lv100Xp + 999999);
    expect(maxProg.level).toBe(100);
    expect(maxProg.progressPercent).toBe(100);
  });

  it('2. Google Sign-In, unique username, bio, avatar upload, and invalid token rejection', async () => {
    // Reject forged Google token
    const badRes = await fetch(`${baseUrl}/api/auth/google`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ idToken: 'forged-invalid-token-12345678901234567890' })
    });
    expect(badRes.status).toBe(401);

    // Sign in Player 1, Player 2, Admin
    const p1Res = await fetch(`${baseUrl}/api/auth/google`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ idToken: 'valid-google-token-player-one-000001', fcmToken: 'fcm-token-p1-123456' })
    });
    expect(p1Res.status).toBe(200);
    const p1Body = (await p1Res.json()) as any;
    p1Token = p1Body.accessToken;
    p1Id = p1Body.user.id;
    expect(p1Body.user.email).toBe('ali.player1@gmail.com');
    expect(p1Body.user.role).toBe('USER');

    const p2Res = await fetch(`${baseUrl}/api/auth/google`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ idToken: 'valid-google-token-player-two-000002' })
    });
    expect(p2Res.status).toBe(200);
    const p2Body = (await p2Res.json()) as any;
    p2Token = p2Body.accessToken;
    p2Id = p2Body.user.id;

    const adminRes = await fetch(`${baseUrl}/api/auth/google`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ idToken: 'valid-google-token-admin-user-000099' })
    });
    expect(adminRes.status).toBe(200);
    const adminBody = (await adminRes.json()) as any;
    adminToken = adminBody.accessToken;
    expect(adminBody.user.role).toBe('ADMIN');

    // Update profile + enforce unique username
    const upd1 = await fetch(`${baseUrl}/api/users/me`, {
      method: 'PATCH',
      headers: { authorization: `Bearer ${p1Token}`, 'content-type': 'application/json' },
      body: JSON.stringify({ username: 'ali_iq', bio: 'أعشق الألغاز والفلسفة', displayName: 'علي العراقي' })
    });
    expect(upd1.status).toBe(200);

    const dupUsername = await fetch(`${baseUrl}/api/users/me`, {
      method: 'PATCH',
      headers: { authorization: `Bearer ${p2Token}`, 'content-type': 'application/json' },
      body: JSON.stringify({ username: 'ali_iq' })
    });
    expect(dupUsername.status).toBe(409);

    const upd2 = await fetch(`${baseUrl}/api/users/me`, {
      method: 'PATCH',
      headers: { authorization: `Bearer ${p2Token}`, 'content-type': 'application/json' },
      body: JSON.stringify({ username: 'omar_baghdad', bio: 'بطل المعلومات العامة' })
    });
    expect(upd2.status).toBe(200);

    // Upload real PNG avatar (valid PNG header magic bytes)
    const pngBytes = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x0d]);
    const form = new FormData();
    form.append('file', new Blob([pngBytes], { type: 'image/png' }), 'avatar.png');
    const avatarRes = await fetch(`${baseUrl}/api/users/me/avatar`, {
      method: 'POST',
      headers: { authorization: `Bearer ${p1Token}` },
      body: form
    });
    expect(avatarRes.status).toBe(200);
    const avatarBody = (await avatarRes.json()) as any;
    expect(avatarBody.photoUrl).toContain('/uploads/avatars/');
  });

  it('3. Friend search, add friend, accept request, and challenge -> private room creation', async () => {
    const searchRes = await fetch(`${baseUrl}/api/users/search?q=omar`, {
      headers: { authorization: `Bearer ${p1Token}` }
    });
    const searchBody = (await searchRes.json()) as any;
    expect(searchBody.users.some((u: any) => u.id === p2Id)).toBe(true);

    const reqRes = await fetch(`${baseUrl}/api/friends/request`, {
      method: 'POST',
      headers: { authorization: `Bearer ${p1Token}`, 'content-type': 'application/json' },
      body: JSON.stringify({ targetUserId: p2Id })
    });
    expect(reqRes.status).toBe(201);
    const { friendshipId } = (await reqRes.json()) as any;

    const accRes = await fetch(`${baseUrl}/api/friends/${friendshipId}/accept`, {
      method: 'POST',
      headers: { authorization: `Bearer ${p2Token}` }
    });
    expect(accRes.status).toBe(200);

    const friendsRes = await fetch(`${baseUrl}/api/friends`, {
      headers: { authorization: `Bearer ${p1Token}` }
    });
    const friendsBody = (await friendsRes.json()) as any;
    expect(friendsBody.friends.length).toBe(1);
    expect(friendsBody.friends[0].id).toBe(p2Id);
  });

  it('4. Live 2-player match: alternating turns, anti-cheat, no duplicate questions, mandatory TIE-BREAKER, XP & level update', async () => {
    const s1 = await connectSocket(baseUrl, p1Token);
    const s2 = await connectSocket(baseUrl, p2Token);

    // Player 1 sends challenge to Player 2 -> Player 2 receives live socket notification
    const challengeReceivedPromise = waitForEvent(s2, 'challenge:received');
    const chRes = await fetch(`${baseUrl}/api/challenges`, {
      method: 'POST',
      headers: { authorization: `Bearer ${p1Token}`, 'content-type': 'application/json' },
      body: JSON.stringify({
        receiverId: p2Id,
        categoryId: 'general_culture',
        difficulty: 'easy',
        roundsPerPlayer: 2,
        timeLimitSeconds: 20
      })
    });
    expect(chRes.status).toBe(201);
    const chBody = (await chRes.json()) as any;
    const received = await challengeReceivedPromise;
    expect(received.id).toBe(chBody.challenge.id);

    // Player 2 accepts challenge -> auto-creates private room for both players
    const acceptedP1Promise = waitForEvent(s1, 'challenge:accepted');
    const acceptRes = await fetch(`${baseUrl}/api/challenges/${chBody.challenge.id}/accept`, {
      method: 'POST',
      headers: { authorization: `Bearer ${p2Token}` }
    });
    expect(acceptRes.status).toBe(200);
    const acceptBody = (await acceptRes.json()) as any;
    const roomId = acceptBody.room.id as string;
    await acceptedP1Promise;

    // Both subscribe to the room socket channel
    await new Promise<void>((resolve) => s1.emit('room:subscribe', { roomId }, () => resolve()));
    await new Promise<void>((resolve) => s2.emit('room:subscribe', { roomId }, () => resolve()));

    // Host starts match (2 rounds per player = 4 regular turns)
    const matchStartedPromise = waitForEvent(s1, 'match:started');
    const startRes = await fetch(`${baseUrl}/api/rooms/${roomId}/start-match`, {
      method: 'POST',
      headers: { authorization: `Bearer ${p1Token}` }
    });
    expect(startRes.status).toBe(201);
    const started = await matchStartedPromise;
    const matchId = started.matchId as string;

    // ANTI-CHEAT CHECK 1: Client question NEVER contains correctIndex!
    expect(started.currentTurn.question).not.toHaveProperty('correctIndex');
    expect(started.currentTurn.question).not.toHaveProperty('correct_index');

    const seenQuestionIds = new Set<string>([started.currentTurn.question.id]);

    // ANTI-CHEAT CHECK 2: Out-of-turn submission MUST be rejected!
    const activeFirst = started.currentTurn.playerId;
    const wrongPlayerSocket = activeFirst === p1Id ? s2 : s1;
    const outOfTurnAck = await new Promise<any>((resolve) =>
      wrongPlayerSocket.emit(
        'match:submit_answer',
        { matchId, turnNumber: 1, selectedIndex: 0 },
        resolve
      )
    );
    expect(outOfTurnAck.accepted).toBe(false);
    expect(outOfTurnAck.error).toBe('NOT_YOUR_TURN');

    // Play all 4 regular turns with BOTH players answering INCORRECTLY (0 - 0 tie!) to guarantee Tie-Breaker triggers!
    let currentTurn = started.currentTurn;
    const turnPlayers: string[] = [];

    for (let t = 1; t <= 4; t++) {
      turnPlayers.push(currentTurn.playerId);
      const activeSocket = currentTurn.playerId === p1Id ? s1 : s2;
      const qRow = bundle.db
        .prepare('SELECT correct_index FROM questions WHERE id = ?')
        .get(currentTurn.question.id) as { correct_index: number };
      const wrongOption = (qRow.correct_index + 1) % 4;

      const nextTurnPromise = t < 4 ? waitForEvent(s1, 'match:turn_started') : null;
      const tieBreakerPromise = t === 4 ? waitForEvent(s1, 'match:tie_breaker_started') : null;
      const tbTurnPromise = t === 4 ? waitForEvent(s1, 'match:turn_started') : null;

      const ack = await new Promise<any>((resolve) =>
        activeSocket.emit(
          'match:submit_answer',
          { matchId, turnNumber: currentTurn.turnNumber, selectedIndex: wrongOption },
          resolve
        )
      );
      expect(ack.accepted).toBe(true);

      // ANTI-CHEAT CHECK 3: Duplicate submission on same turn MUST be rejected!
      const dupAck = await new Promise<any>((resolve) =>
        activeSocket.emit(
          'match:submit_answer',
          { matchId, turnNumber: currentTurn.turnNumber, selectedIndex: wrongOption },
          resolve
        )
      );
      expect(dupAck.accepted).toBe(false);

      if (nextTurnPromise) {
        currentTurn = await nextTurnPromise;
        expect(seenQuestionIds.has(currentTurn.question.id)).toBe(false);
        seenQuestionIds.add(currentTurn.question.id);
      } else {
        const tbEvent = await tieBreakerPromise!;
        expect(tbEvent.tieBreakerRound).toBe(1);
        expect(tbEvent.tiedScore).toBe(0);
        currentTurn = await tbTurnPromise!;
        expect(currentTurn.isTieBreaker).toBe(true);
        // Tie-breaker escalates easy -> medium!
        expect(currentTurn.question.difficulty).toBe('medium');
        expect(seenQuestionIds.has(currentTurn.question.id)).toBe(false);
        seenQuestionIds.add(currentTurn.question.id);
      }
    }

    // Verify alternating turns: P1, P2, P1, P2
    expect(turnPlayers[0]).not.toBe(turnPlayers[1]);
    expect(turnPlayers[0]).toBe(turnPlayers[2]);
    expect(turnPlayers[1]).toBe(turnPlayers[3]);

    // Tie-Breaker Round: Player 1 answers RIGHT, Player 2 answers WRONG -> Player 1 MUST WIN!
    const tbNextPromise = waitForEvent(s1, 'match:turn_started');
    for (let i = 0; i < 2; i++) {
      const isP1 = currentTurn.playerId === p1Id;
      const activeSocket = isP1 ? s1 : s2;
      const qRow = bundle.db
        .prepare('SELECT correct_index FROM questions WHERE id = ?')
        .get(currentTurn.question.id) as { correct_index: number };
      const chosen = isP1 ? qRow.correct_index : (qRow.correct_index + 1) % 4;

      const endPromise = i === 1 ? waitForEvent(s1, 'match:ended') : null;
      const ack = await new Promise<any>((resolve) =>
        activeSocket.emit(
          'match:submit_answer',
          { matchId, turnNumber: currentTurn.turnNumber, selectedIndex: chosen },
          resolve
        )
      );
      expect(ack.accepted).toBe(true);

      if (i === 0) {
        currentTurn = await tbNextPromise;
        expect(seenQuestionIds.has(currentTurn.question.id)).toBe(false);
        seenQuestionIds.add(currentTurn.question.id);
      } else {
        const ended = await endPromise!;
        expect(ended.winnerId).toBe(p1Id);
        expect(ended.loserId).toBe(p2Id);
        expect(ended.tieBreakerRounds).toBe(1);
        expect(ended.winnerAward.xpEarned).toBeGreaterThan(0);
        expect(ended.winnerAward.newLevel).toBeGreaterThanOrEqual(2); // 100+20+8+40 = 168 XP > 125 XP needed for Lv 2!
        expect(ended.winnerAward.newBadges.some((b: any) => b.code === 'CLUTCH_TIEBREAKER')).toBe(true);
        expect(ended.loserAwards[0].xpEarned).toBe(0);
      }
    }

    // Verify stats saved in user profiles & leaderboard
    const p1Profile = (await (
      await fetch(`${baseUrl}/api/auth/me`, { headers: { authorization: `Bearer ${p1Token}` } })
    ).json()) as any;
    expect(p1Profile.user.wins).toBe(1);
    expect(p1Profile.user.level).toBeGreaterThanOrEqual(2);

    const p2Profile = (await (
      await fetch(`${baseUrl}/api/auth/me`, { headers: { authorization: `Bearer ${p2Token}` } })
    ).json()) as any;
    expect(p2Profile.user.losses).toBe(1);
    expect(p2Profile.user.xp).toBe(0);

    s1.disconnect();
    s2.disconnect();
  });

  it('5. Room code join, text chat, WebRTC voice signaling (offer/answer/ICE/mute), and disconnect/reconnect sync', async () => {
    const s1 = await connectSocket(baseUrl, p1Token);
    const s2 = await connectSocket(baseUrl, p2Token);

    // Create private room with code
    const createRes = await fetch(`${baseUrl}/api/rooms`, {
      method: 'POST',
      headers: { authorization: `Bearer ${p1Token}`, 'content-type': 'application/json' },
      body: JSON.stringify({
        name: 'غرفة الأصدقاء الصوتية',
        visibility: 'PRIVATE',
        maxPlayers: 4,
        categoryId: 'open_ended',
        difficulty: 'medium',
        roundsPerPlayer: 1,
        timeLimitSeconds: 25
      })
    });
    expect(createRes.status).toBe(201);
    const { room } = (await createRes.json()) as any;
    expect(room.code).toHaveLength(6);

    // Player 2 joins using room code
    const joinRes = await fetch(`${baseUrl}/api/rooms/join-by-code`, {
      method: 'POST',
      headers: { authorization: `Bearer ${p2Token}`, 'content-type': 'application/json' },
      body: JSON.stringify({ code: room.code })
    });
    expect(joinRes.status).toBe(200);

    await new Promise<void>((resolve) => s1.emit('room:subscribe', { roomId: room.id }, () => resolve()));
    await new Promise<void>((resolve) => s2.emit('room:subscribe', { roomId: room.id }, () => resolve()));

    // Text chat inside room
    const chatPromise = waitForEvent(s2, 'room:chat_message');
    s1.emit('room:chat', { roomId: room.id, message: 'أهلاً بالجميع في غرفة التحدي!' });
    const chatMsg = await chatPromise;
    expect(chatMsg.message).toBe('أهلاً بالجميع في غرفة التحدي!');

    // Real-time WebRTC voice join + Offer/Answer/ICE signaling + Mic Mute
    const peerJoinedPromise = waitForEvent(s1, 'voice:peer_joined');
    const v1Ack = await new Promise<any>((resolve) => s1.emit('voice:join', { roomId: room.id }, resolve));
    expect(v1Ack.ok).toBe(true);
    expect(v1Ack.iceServers.length).toBeGreaterThan(0);

    const v2Ack = await new Promise<any>((resolve) => s2.emit('voice:join', { roomId: room.id }, resolve));
    expect(v2Ack.ok).toBe(true);
    expect(v2Ack.peers.some((p: any) => p.userId === p1Id)).toBe(true);
    const peerJoined = await peerJoinedPromise;
    expect(peerJoined.userId).toBe(p2Id);

    // Relay WebRTC SDP Offer, Answer, ICE Candidate
    const offerPromise = waitForEvent(s2, 'webrtc:offer');
    s1.emit('webrtc:offer', { roomId: room.id, targetUserId: p2Id, sdp: { type: 'offer', sdp: 'v=0-mock-sdp' } });
    const offer = await offerPromise;
    expect(offer.fromUserId).toBe(p1Id);
    expect(offer.sdp.type).toBe('offer');

    const answerPromise = waitForEvent(s1, 'webrtc:answer');
    s2.emit('webrtc:answer', { roomId: room.id, targetUserId: p1Id, sdp: { type: 'answer', sdp: 'v=0-mock-answer' } });
    const answer = await answerPromise;
    expect(answer.fromUserId).toBe(p2Id);

    const icePromise = waitForEvent(s2, 'webrtc:ice_candidate');
    s1.emit('webrtc:ice_candidate', { roomId: room.id, targetUserId: p2Id, candidate: { candidate: 'candidate:1' } });
    const ice = await icePromise;
    expect(ice.candidate.candidate).toBe('candidate:1');

    // Mic mute toggle
    const mutePromise = waitForEvent(s2, 'voice:mute_changed');
    s1.emit('voice:mute', { roomId: room.id, isMuted: true });
    const muteEvent = await mutePromise;
    expect(muteEvent.isMuted).toBe(true);

    // Start Open-Ended match + test Disconnect & Reconnect state recovery!
    const startedPromise = waitForEvent(s1, 'match:started');
    await fetch(`${baseUrl}/api/rooms/${room.id}/start-match`, {
      method: 'POST',
      headers: { authorization: `Bearer ${p1Token}` }
    });
    const openMatch = await startedPromise;

    // Disconnect Player 2 mid-match and reconnect before grace timeout!
    const disconnectNotif = waitForEvent(s1, 'match:player_connection');
    s2.disconnect();
    const discEvent = await disconnectNotif;
    expect(discEvent.userId).toBe(p2Id);
    expect(discEvent.connected).toBe(false);

    // Reconnect Player 2 -> must receive match:state_sync automatically!
    const s2Reconnected = await new Promise<Socket>((resolve, reject) => {
      const sock = ioClient(baseUrl, { auth: { token: p2Token }, transports: ['websocket'], forceNew: true });
      sock.once('match:state_sync', (sync: any) => {
        expect(sync.matches.length).toBe(1);
        expect(sync.matches[0].matchId).toBe(openMatch.matchId);
        resolve(sock);
      });
      sock.once('connect_error', reject);
    });

    // Submit open answer and opponent rubric vote
    const openSubmittedPromise = waitForEvent(s2Reconnected, 'match:open_answer_submitted');
    const ansAck = await new Promise<any>((resolve) =>
      s1.emit(
        'match:submit_answer',
        {
          matchId: openMatch.matchId,
          turnNumber: 1,
          openAnswer: 'التعليم المستقبلي سيمزج بين الذكاء الاصطناعي والتفكير النقدي الإنساني.'
        },
        resolve
      )
    );
    expect(ansAck.accepted).toBe(true);
    await openSubmittedPromise;

    const turnResPromise = waitForEvent(s1, 'match:turn_result');
    const voteAck = await new Promise<any>((resolve) =>
      s2Reconnected.emit(
        'match:submit_open_vote',
        { matchId: openMatch.matchId, turnNumber: 1, scores: { clarity: 5, depth: 4, persuasion: 5 } },
        resolve
      )
    );
    expect(voteAck.accepted).toBe(true);
    const openResult = await turnResPromise;
    expect(openResult.pointsAwarded).toBeGreaterThan(0);

    bundle.matchEngine.abortMatch(openMatch.matchId, 'TEST_CLEANUP');
    s1.disconnect();
    s2Reconnected.disconnect();
  });

  it('6. Admin Dashboard RBAC security, user ban/unban, question CRUD, reports, and broadcast', async () => {
    // Regular player MUST be forbidden from admin endpoints
    const forbidden = await fetch(`${baseUrl}/api/admin/stats`, {
      headers: { authorization: `Bearer ${p1Token}` }
    });
    expect(forbidden.status).toBe(403);

    // Admin gets analytics
    const statsRes = await fetch(`${baseUrl}/api/admin/stats`, {
      headers: { authorization: `Bearer ${adminToken}` }
    });
    expect(statsRes.status).toBe(200);
    const statsBody = (await statsRes.json()) as any;
    expect(statsBody.stats.totalUsers).toBeGreaterThanOrEqual(3);

    // Admin adds a new question and deletes it
    const addQRes = await fetch(`${baseUrl}/api/admin/questions`, {
      method: 'POST',
      headers: { authorization: `Bearer ${adminToken}`, 'content-type': 'application/json' },
      body: JSON.stringify({
        categoryId: 'science_tech',
        difficulty: 'very_hard',
        questionType: 'objective',
        textAr: 'ما هو الجسيم المسؤول عن إعطاء الجسيمات الأولية كتلتها في النموذج القياسي؟',
        textEn: 'Which particle gives elementary particles mass in the Standard Model?',
        optionsAr: ['بوزون هيغز', 'الفوتون', 'النيوترينو', 'الغلوون'],
        optionsEn: ['Higgs boson', 'Photon', 'Neutrino', 'Gluon'],
        correctIndex: 0
      })
    });
    expect(addQRes.status).toBe(201);
    const addedQ = (await addQRes.json()) as any;

    const delQRes = await fetch(`${baseUrl}/api/admin/questions/${addedQ.id}`, {
      method: 'DELETE',
      headers: { authorization: `Bearer ${adminToken}` }
    });
    expect(delQRes.status).toBe(200);

    // Ban and unban Player 2
    const banRes = await fetch(`${baseUrl}/api/admin/users/${p2Id}/ban`, {
      method: 'PATCH',
      headers: { authorization: `Bearer ${adminToken}`, 'content-type': 'application/json' },
      body: JSON.stringify({ isBanned: true, reason: 'اختبار الحظر' })
    });
    expect(banRes.status).toBe(200);

    const blockedMe = await fetch(`${baseUrl}/api/auth/me`, {
      headers: { authorization: `Bearer ${p2Token}` }
    });
    expect(blockedMe.status).toBe(403);

    const unbanRes = await fetch(`${baseUrl}/api/admin/users/${p2Id}/ban`, {
      method: 'PATCH',
      headers: { authorization: `Bearer ${adminToken}`, 'content-type': 'application/json' },
      body: JSON.stringify({ isBanned: false })
    });
    expect(unbanRes.status).toBe(200);

    // Broadcast notification to all active users
    const bcRes = await fetch(`${baseUrl}/api/admin/notifications/broadcast`, {
      method: 'POST',
      headers: { authorization: `Bearer ${adminToken}`, 'content-type': 'application/json' },
      body: JSON.stringify({
        titleAr: 'بطولة الجمعة',
        titleEn: 'Friday Tournament',
        bodyAr: 'تحدّى أصدقاءك الليلة واحصل على ضعف نقاط الخبرة!',
        bodyEn: 'Challenge your friends tonight for double XP!'
      })
    });
    expect(bcRes.status).toBe(200);
    const bcBody = (await bcRes.json()) as any;
    expect(bcBody.sentCount).toBeGreaterThanOrEqual(3);
  });

  it('7. Infinite Question Engine serves 120+ unique non-repeating questions in a single category beyond the static 450 bank', async () => {
    const { InfiniteQuestionEngine } = await import('../src/engine/infiniteQuestionEngine.js');
    const engine = new InfiniteQuestionEngine(bundle.db);
    const seenIds = new Set<string>();
    const seenAr = new Set<string>();

    // Pull 60 consecutive questions from logic_puzzles (medium) — far exceeding the 15 seeded ones!
    for (let i = 0; i < 60; i++) {
      const q = engine.selectOrGenerateQuestion({
        categoryId: 'logic_puzzles',
        difficulty: 'medium',
        isTieBreaker: false,
        allowEmbarrassing: true,
        usedInMatchIds: seenIds,
        playerIds: [p1Id, p2Id]
      });
      expect(seenIds.has(q.id)).toBe(false);
      expect(seenAr.has(q.text_ar)).toBe(false);
      seenIds.add(q.id);
      seenAr.add(q.text_ar);
    }

    // Pull 60 consecutive questions across science_tech, philosophy_deep, and open_ended
    for (const cat of ['science_tech', 'philosophy_deep', 'open_ended']) {
      for (let i = 0; i < 20; i++) {
        const q = engine.selectOrGenerateQuestion({
          categoryId: cat,
          difficulty: 'very_hard',
          isTieBreaker: false,
          allowEmbarrassing: true,
          usedInMatchIds: seenIds,
          playerIds: [p1Id]
        });
        expect(seenIds.has(q.id)).toBe(false);
        seenIds.add(q.id);
      }
    }

    expect(seenIds.size).toBe(120);
  });
});
