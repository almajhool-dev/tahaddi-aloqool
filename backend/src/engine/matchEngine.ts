import crypto from 'node:crypto';
import type { Server as SocketIOServer } from 'socket.io';
import type { DB } from '../db/connection.js';
import type { NotificationService } from '../notifications/pushService.js';
import { applyMatchOutcome, calculateQuestionPoints, type Difficulty } from './xpSystem.js';

export interface EvaluationCriterion {
  key: string;
  labelAr: string;
  labelEn: string;
  maxScore: number;
}

interface QuestionRow {
  id: string;
  category_id: string;
  difficulty: Difficulty;
  question_type: 'objective' | 'open';
  text_ar: string;
  text_en: string;
  options_ar: string | null;
  options_en: string | null;
  correct_index: number | null;
  explanation_ar: string;
  explanation_en: string;
  evaluation_criteria: string | null;
}

export interface SanitizedQuestion {
  id: string;
  categoryId: string;
  difficulty: Difficulty;
  questionType: 'objective' | 'open';
  textAr: string;
  textEn: string;
  optionsAr: string[] | null;
  optionsEn: string[] | null;
  evaluationCriteria: EvaluationCriterion[] | null;
}

export interface MatchPlayerState {
  userId: string;
  displayName: string;
  username: string | null;
  photoUrl: string | null;
  level: number;
  turnOrder: number;
  score: number;
  correctAnswers: number;
  totalAnswers: number;
  connected: boolean;
}

interface ActiveTurnState {
  turnNumber: number;
  roundNumber: number;
  isTieBreaker: boolean;
  playerId: string;
  question: QuestionRow;
  startedAt: number;
  deadlineAt: number;
  answered: boolean;
  phase: 'ANSWERING' | 'VOTING';
  openAnswerText?: string;
  openAnswerResponseMs?: number;
  votes: Map<string, Record<string, number>>; // voterUserId -> criterion scores (1..5)
  votingDeadlineAt?: number;
  timer?: NodeJS.Timeout;
  votingTimer?: NodeJS.Timeout;
}

export interface ActiveMatchState {
  id: string;
  roomId: string;
  categoryId: string;
  difficulty: Difficulty;
  roundsPerPlayer: number;
  timeLimitSeconds: number;
  allowEmbarrassing: boolean;
  status: 'ACTIVE' | 'TIE_BREAKER' | 'COMPLETED' | 'ABORTED';
  players: MatchPlayerState[];
  usedQuestionIds: Set<string>;
  turnQueue: string[]; // playerIds for current phase
  turnQueueIndex: number;
  turnNumber: number;
  roundNumber: number;
  tieBreakerRounds: number;
  currentTurn: ActiveTurnState | null;
  disconnectTimers: Map<string, NodeJS.Timeout>;
  startedAt: string;
}

export interface MatchSnapshot {
  matchId: string;
  roomId: string;
  categoryId: string;
  difficulty: Difficulty;
  roundsPerPlayer: number;
  timeLimitSeconds: number;
  status: ActiveMatchState['status'];
  roundNumber: number;
  tieBreakerRounds: number;
  players: MatchPlayerState[];
  currentTurn: {
    turnNumber: number;
    roundNumber: number;
    isTieBreaker: boolean;
    playerId: string;
    phase: 'ANSWERING' | 'VOTING';
    remainingMs: number;
    question: SanitizedQuestion;
    openAnswerText?: string;
    votesSubmittedCount: number;
    votesRequiredCount: number;
  } | null;
}

export class MatchEngine {
  private readonly activeMatches = new Map<string, ActiveMatchState>();
  private readonly roomToMatch = new Map<string, string>();
  private io: SocketIOServer | null = null;

  constructor(
    private readonly db: DB,
    private readonly notifications: NotificationService,
    private readonly options?: {
      graceMs?: number;
      votingTimeoutMs?: number;
      nextTurnDelayMs?: number;
    }
  ) {}

  attachSocketServer(io: SocketIOServer): void {
    this.io = io;
  }

  getActiveMatchByRoom(roomId: string): ActiveMatchState | undefined {
    const matchId = this.roomToMatch.get(roomId);
    return matchId ? this.activeMatches.get(matchId) : undefined;
  }

  getActiveMatch(matchId: string): ActiveMatchState | undefined {
    return this.activeMatches.get(matchId);
  }

  listActiveMatches(): MatchSnapshot[] {
    return Array.from(this.activeMatches.values()).map((m) => this.buildSnapshot(m));
  }

  getSnapshotForRoom(roomId: string): MatchSnapshot | null {
    const m = this.getActiveMatchByRoom(roomId);
    return m ? this.buildSnapshot(m) : null;
  }

  getSnapshot(matchId: string): MatchSnapshot | null {
    const m = this.activeMatches.get(matchId);
    return m ? this.buildSnapshot(m) : null;
  }

  startMatch(params: {
    roomId: string;
    categoryId: string;
    difficulty: Difficulty;
    roundsPerPlayer: number;
    timeLimitSeconds: number;
    allowEmbarrassing: boolean;
    playerIds: string[];
  }): MatchSnapshot {
    if (this.roomToMatch.has(params.roomId)) {
      throw new Error('ROOM_ALREADY_IN_MATCH');
    }
    if (params.playerIds.length < 2) {
      throw new Error('NOT_ENOUGH_PLAYERS');
    }

    const cat = this.db
      .prepare('SELECT id, is_sensitive, is_enabled FROM categories WHERE id = ?')
      .get(params.categoryId) as { id: string; is_sensitive: number; is_enabled: number } | undefined;
    if (!cat || cat.is_enabled !== 1) {
      throw new Error('CATEGORY_NOT_AVAILABLE');
    }
    if (cat.is_sensitive === 1 && !params.allowEmbarrassing) {
      throw new Error('SENSITIVE_CATEGORY_DISABLED');
    }

    const players: MatchPlayerState[] = params.playerIds.map((uid, idx) => {
      const row = this.db
        .prepare('SELECT id, display_name, username, photo_url, level FROM users WHERE id = ?')
        .get(uid) as {
        id: string;
        display_name: string;
        username: string | null;
        photo_url: string | null;
        level: number;
      };
      if (!row) throw new Error(`PLAYER_NOT_FOUND:${uid}`);
      return {
        userId: row.id,
        displayName: row.display_name,
        username: row.username,
        photoUrl: row.photo_url,
        level: row.level,
        turnOrder: idx,
        score: 0,
        correctAnswers: 0,
        totalAnswers: 0,
        connected: true
      };
    });

    const matchId = `match_${crypto.randomUUID()}`;
    const now = new Date().toISOString();

    this.db.transaction(() => {
      this.db
        .prepare(
          `INSERT INTO matches (id, room_id, category_id, difficulty, rounds_per_player, time_limit_seconds, status, started_at)
           VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', ?)`
        )
        .run(
          matchId,
          params.roomId,
          params.categoryId,
          params.difficulty,
          params.roundsPerPlayer,
          params.timeLimitSeconds,
          now
        );

      const insertPlayer = this.db.prepare(
        `INSERT INTO match_players (match_id, user_id, turn_order, score, correct_answers, total_answers, xp_earned, is_winner)
         VALUES (?, ?, ?, 0, 0, 0, 0, 0)`
      );
      for (const p of players) {
        insertPlayer.run(matchId, p.userId, p.turnOrder);
      }

      this.db
        .prepare(`UPDATE rooms SET status = 'PLAYING', active_match_id = ?, updated_at = ? WHERE id = ?`)
        .run(matchId, now, params.roomId);
    })();

    // Build alternating turn queue across all regular rounds: P1, P2, ..., P1, P2, ...
    const turnQueue: string[] = [];
    for (let r = 0; r < params.roundsPerPlayer; r++) {
      for (const p of players) {
        turnQueue.push(p.userId);
      }
    }

    const state: ActiveMatchState = {
      id: matchId,
      roomId: params.roomId,
      categoryId: params.categoryId,
      difficulty: params.difficulty,
      roundsPerPlayer: params.roundsPerPlayer,
      timeLimitSeconds: params.timeLimitSeconds,
      allowEmbarrassing: params.allowEmbarrassing,
      status: 'ACTIVE',
      players,
      usedQuestionIds: new Set<string>(),
      turnQueue,
      turnQueueIndex: 0,
      turnNumber: 0,
      roundNumber: 1,
      tieBreakerRounds: 0,
      currentTurn: null,
      disconnectTimers: new Map(),
      startedAt: now
    };

    this.activeMatches.set(matchId, state);
    this.roomToMatch.set(params.roomId, matchId);

    this.advanceToNextTurn(state);
    const snapshot = this.buildSnapshot(state);
    this.io?.to(`room:${params.roomId}`).emit('match:started', snapshot);
    return snapshot;
  }

  /**
   * Authoritative answer submission with anti-cheat verification.
   */
  submitAnswer(params: {
    matchId: string;
    userId: string;
    turnNumber: number;
    selectedIndex?: number;
    openAnswer?: string;
  }): {
    accepted: boolean;
    error?: string;
    result?: Record<string, unknown>;
  } {
    const match = this.activeMatches.get(params.matchId);
    if (!match || (match.status !== 'ACTIVE' && match.status !== 'TIE_BREAKER')) {
      return { accepted: false, error: 'MATCH_NOT_ACTIVE' };
    }
    const turn = match.currentTurn;
    if (!turn) {
      return { accepted: false, error: 'NO_ACTIVE_TURN' };
    }
    if (turn.playerId !== params.userId) {
      return { accepted: false, error: 'NOT_YOUR_TURN' };
    }
    if (turn.turnNumber !== params.turnNumber) {
      return { accepted: false, error: 'TURN_MISMATCH' };
    }
    if (turn.answered || turn.phase !== 'ANSWERING') {
      return { accepted: false, error: 'ALREADY_ANSWERED' };
    }

    const nowMs = Date.now();
    const networkGraceMs = 1500;
    if (nowMs > turn.deadlineAt + networkGraceMs) {
      return { accepted: false, error: 'TIME_EXPIRED' };
    }

    const responseMs = Math.max(0, nowMs - turn.startedAt);

    if (turn.question.question_type === 'objective') {
      if (typeof params.selectedIndex !== 'number' || params.selectedIndex < 0 || params.selectedIndex > 3) {
        return { accepted: false, error: 'INVALID_OPTION_INDEX' };
      }

      turn.answered = true;
      if (turn.timer) clearTimeout(turn.timer);

      const isCorrect = params.selectedIndex === turn.question.correct_index;
      const pointsAwarded = isCorrect
        ? calculateQuestionPoints(turn.question.difficulty, responseMs, match.timeLimitSeconds)
        : 0;

      const result = this.finalizeTurn(match, turn, {
        selectedIndex: params.selectedIndex,
        openAnswer: null,
        isCorrect,
        pointsAwarded,
        responseMs,
        timedOut: false
      });

      return { accepted: true, result };
    } else {
      const cleaned = (params.openAnswer || '').trim();
      if (cleaned.length < 3) {
        return { accepted: false, error: 'OPEN_ANSWER_TOO_SHORT' };
      }
      if (cleaned.length > 1000) {
        return { accepted: false, error: 'OPEN_ANSWER_TOO_LONG' };
      }

      turn.answered = true;
      turn.phase = 'VOTING';
      turn.openAnswerText = cleaned;
      turn.openAnswerResponseMs = responseMs;
      if (turn.timer) clearTimeout(turn.timer);

      const votingTimeoutMs = this.options?.votingTimeoutMs ?? 25_000;
      turn.votingDeadlineAt = Date.now() + votingTimeoutMs;

      this.io?.to(`room:${match.roomId}`).emit('match:open_answer_submitted', {
        matchId: match.id,
        turnNumber: turn.turnNumber,
        playerId: turn.playerId,
        openAnswerText: cleaned,
        criteria: this.parseCriteria(turn.question.evaluation_criteria),
        votingDeadlineAt: turn.votingDeadlineAt,
        votingTimeoutMs
      });

      turn.votingTimer = setTimeout(() => {
        this.finalizeOpenVoting(match, turn);
      }, votingTimeoutMs);

      return {
        accepted: true,
        result: {
          phase: 'VOTING',
          turnNumber: turn.turnNumber,
          openAnswerText: cleaned
        }
      };
    }
  }

  /**
   * Peer/opponent rubric voting for open-ended/personal/philosophical questions.
   */
  submitOpenVote(params: {
    matchId: string;
    voterUserId: string;
    turnNumber: number;
    scores: Record<string, number>;
  }): { accepted: boolean; error?: string } {
    const match = this.activeMatches.get(params.matchId);
    if (!match || !match.currentTurn) {
      return { accepted: false, error: 'MATCH_NOT_ACTIVE' };
    }
    const turn = match.currentTurn;
    if (turn.turnNumber !== params.turnNumber || turn.phase !== 'VOTING') {
      return { accepted: false, error: 'NOT_IN_VOTING_PHASE' };
    }
    if (turn.playerId === params.voterUserId) {
      return { accepted: false, error: 'CANNOT_VOTE_OWN_ANSWER' };
    }
    const isMatchPlayer = match.players.some((p) => p.userId === params.voterUserId);
    if (!isMatchPlayer) {
      return { accepted: false, error: 'NOT_IN_MATCH' };
    }
    if (turn.votes.has(params.voterUserId)) {
      return { accepted: false, error: 'ALREADY_VOTED' };
    }

    const criteria = this.parseCriteria(turn.question.evaluation_criteria);
    const sanitizedScores: Record<string, number> = {};
    for (const c of criteria) {
      const val = Number(params.scores[c.key]);
      if (!Number.isFinite(val) || val < 1 || val > c.maxScore) {
        return { accepted: false, error: `INVALID_CRITERION_SCORE:${c.key}` };
      }
      sanitizedScores[c.key] = Math.round(val);
    }

    turn.votes.set(params.voterUserId, sanitizedScores);

    const eligibleVoters = match.players.filter((p) => p.userId !== turn.playerId);
    if (turn.votes.size >= eligibleVoters.length) {
      if (turn.votingTimer) clearTimeout(turn.votingTimer);
      this.finalizeOpenVoting(match, turn);
    }

    return { accepted: true };
  }

  handlePlayerDisconnect(userId: string): void {
    const graceMs = this.options?.graceMs ?? this.getDisconnectGraceSeconds() * 1000;

    for (const match of this.activeMatches.values()) {
      if (match.status !== 'ACTIVE' && match.status !== 'TIE_BREAKER') continue;
      const player = match.players.find((p) => p.userId === userId);
      if (!player) continue;

      player.connected = false;
      this.io?.to(`room:${match.roomId}`).emit('match:player_connection', {
        matchId: match.id,
        userId,
        connected: false,
        graceSeconds: Math.round(graceMs / 1000)
      });

      const existing = match.disconnectTimers.get(userId);
      if (existing) clearTimeout(existing);

      const timer = setTimeout(() => {
        this.handleDisconnectForfeit(match.id, userId);
      }, graceMs);
      match.disconnectTimers.set(userId, timer);
    }
  }

  handlePlayerReconnect(userId: string): MatchSnapshot[] {
    const snapshots: MatchSnapshot[] = [];
    for (const match of this.activeMatches.values()) {
      if (match.status !== 'ACTIVE' && match.status !== 'TIE_BREAKER') continue;
      const player = match.players.find((p) => p.userId === userId);
      if (!player) continue;

      player.connected = true;
      const timer = match.disconnectTimers.get(userId);
      if (timer) {
        clearTimeout(timer);
        match.disconnectTimers.delete(userId);
      }

      this.io?.to(`room:${match.roomId}`).emit('match:player_connection', {
        matchId: match.id,
        userId,
        connected: true
      });
      snapshots.push(this.buildSnapshot(match));
    }
    return snapshots;
  }

  abortMatch(matchId: string, reason = 'ADMIN_CLOSED'): boolean {
    const match = this.activeMatches.get(matchId);
    if (!match) return false;
    this.clearTimers(match);
    match.status = 'ABORTED';
    const now = new Date().toISOString();
    this.db
      .prepare(`UPDATE matches SET status = 'ABORTED', ended_at = ? WHERE id = ?`)
      .run(now, match.id);
    this.db
      .prepare(`UPDATE rooms SET status = 'WAITING', active_match_id = NULL, updated_at = ? WHERE id = ?`)
      .run(now, match.roomId);
    this.activeMatches.delete(match.id);
    this.roomToMatch.delete(match.roomId);
    this.io?.to(`room:${match.roomId}`).emit('match:aborted', { matchId: match.id, reason });
    return true;
  }

  private handleDisconnectForfeit(matchId: string, disconnectedUserId: string): void {
    const match = this.activeMatches.get(matchId);
    if (!match || (match.status !== 'ACTIVE' && match.status !== 'TIE_BREAKER')) return;
    const player = match.players.find((p) => p.userId === disconnectedUserId);
    if (!player || player.connected) return;

    const connectedPlayers = match.players.filter((p) => p.connected);
    if (connectedPlayers.length === 0) {
      this.abortMatch(match.id, 'ALL_PLAYERS_DISCONNECTED');
      return;
    }

    // Highest-scoring connected player wins by forfeit (strict winner, no tie)
    connectedPlayers.sort((a, b) => b.score - a.score || a.turnOrder - b.turnOrder);
    const winner = connectedPlayers[0]!;
    this.completeMatch(match, winner.userId, 'OPPONENT_DISCONNECTED');
  }

  private finalizeOpenVoting(match: ActiveMatchState, turn: ActiveTurnState): void {
    if (match.currentTurn !== turn) return;
    if (turn.votingTimer) clearTimeout(turn.votingTimer);

    const criteria = this.parseCriteria(turn.question.evaluation_criteria);
    const maxTotalPerVoter = criteria.reduce((sum, c) => sum + c.maxScore, 0) || 15;

    let ratio = 0.6; // Fair default (3/5) if opponent does not vote before deadline
    if (turn.votes.size > 0) {
      let sumRatios = 0;
      for (const vote of turn.votes.values()) {
        const voterScore = Object.values(vote).reduce((a, b) => a + b, 0);
        sumRatios += voterScore / maxTotalPerVoter;
      }
      ratio = sumRatios / turn.votes.size;
    }

    const maxPoints = calculateQuestionPoints(turn.question.difficulty, 0, match.timeLimitSeconds);
    const pointsAwarded = Math.round(maxPoints * ratio);
    const isCorrect = ratio >= 0.5;

    this.finalizeTurn(match, turn, {
      selectedIndex: null,
      openAnswer: turn.openAnswerText || '',
      isCorrect,
      pointsAwarded,
      responseMs: turn.openAnswerResponseMs ?? match.timeLimitSeconds * 1000,
      timedOut: false
    });
  }

  private finalizeTurn(
    match: ActiveMatchState,
    turn: ActiveTurnState,
    outcome: {
      selectedIndex: number | null;
      openAnswer: string | null;
      isCorrect: boolean;
      pointsAwarded: number;
      responseMs: number;
      timedOut: boolean;
    }
  ): Record<string, unknown> {
    const player = match.players.find((p) => p.userId === turn.playerId)!;
    player.totalAnswers += 1;
    if (outcome.isCorrect) player.correctAnswers += 1;
    player.score += outcome.pointsAwarded;

    const now = new Date().toISOString();
    this.db.transaction(() => {
      this.db
        .prepare(
          `INSERT INTO match_turns (
            id, match_id, turn_number, round_number, is_tie_breaker, player_id, question_id,
            selected_index, open_answer, is_correct, points_awarded, response_ms, created_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
        )
        .run(
          `turn_${crypto.randomUUID()}`,
          match.id,
          turn.turnNumber,
          turn.roundNumber,
          turn.isTieBreaker ? 1 : 0,
          turn.playerId,
          turn.question.id,
          outcome.selectedIndex,
          outcome.openAnswer,
          outcome.isCorrect ? 1 : 0,
          outcome.pointsAwarded,
          outcome.responseMs,
          now
        );

      this.db
        .prepare(
          `UPDATE match_players SET score = ?, correct_answers = ?, total_answers = ?
           WHERE match_id = ? AND user_id = ?`
        )
        .run(player.score, player.correctAnswers, player.totalAnswers, match.id, player.userId);
    })();

    const turnResult = {
      matchId: match.id,
      turnNumber: turn.turnNumber,
      roundNumber: turn.roundNumber,
      isTieBreaker: turn.isTieBreaker,
      playerId: turn.playerId,
      questionId: turn.question.id,
      questionType: turn.question.question_type,
      selectedIndex: outcome.selectedIndex,
      correctIndex: turn.question.correct_index,
      openAnswer: outcome.openAnswer,
      isCorrect: outcome.isCorrect,
      timedOut: outcome.timedOut,
      pointsAwarded: outcome.pointsAwarded,
      explanationAr: turn.question.explanation_ar,
      explanationEn: turn.question.explanation_en,
      scores: match.players.map((p) => ({
        userId: p.userId,
        displayName: p.displayName,
        score: p.score,
        correctAnswers: p.correctAnswers
      }))
    };

    this.io?.to(`room:${match.roomId}`).emit('match:turn_result', turnResult);

    // Move to next turn or check end-of-match / tie-breaker
    match.turnQueueIndex += 1;
    const delayMs = this.options?.nextTurnDelayMs ?? 1200;

    if (match.turnQueueIndex < match.turnQueue.length) {
      if (delayMs === 0) {
        this.advanceToNextTurn(match);
      } else {
        setTimeout(() => {
          if (this.activeMatches.has(match.id)) {
            this.advanceToNextTurn(match);
          }
        }, delayMs);
      }
    } else {
      // Queue exhausted -> check for unique winner or launch mandatory TIE-BREAKER (NEVER a tie!)
      const sorted = [...match.players].sort((a, b) => b.score - a.score);
      const topScore = sorted[0]!.score;
      const topTied = sorted.filter((p) => p.score === topScore);

      if (topTied.length === 1) {
        this.completeMatch(match, topTied[0]!.userId, 'COMPLETED');
      } else {
        // Trigger mandatory sudden-death tie-breaker with harder questions!
        match.status = 'TIE_BREAKER';
        match.tieBreakerRounds += 1;
        match.turnQueue = topTied.map((p) => p.userId);
        match.turnQueueIndex = 0;

        this.db
          .prepare(`UPDATE matches SET status = 'TIE_BREAKER', tie_breaker_rounds = ? WHERE id = ?`)
          .run(match.tieBreakerRounds, match.id);

        this.io?.to(`room:${match.roomId}`).emit('match:tie_breaker_started', {
          matchId: match.id,
          tieBreakerRound: match.tieBreakerRounds,
          tiedPlayerIds: topTied.map((p) => p.userId),
          tiedScore: topScore
        });

        if (delayMs === 0) {
          this.advanceToNextTurn(match);
        } else {
          setTimeout(() => {
            if (this.activeMatches.has(match.id)) {
              this.advanceToNextTurn(match);
            }
          }, delayMs);
        }
      }
    }

    return turnResult;
  }

  private advanceToNextTurn(match: ActiveMatchState): void {
    if (match.status !== 'ACTIVE' && match.status !== 'TIE_BREAKER') return;

    const playerId = match.turnQueue[match.turnQueueIndex]!;
    const isTieBreaker = match.status === 'TIE_BREAKER';
    match.turnNumber += 1;

    if (!isTieBreaker) {
      match.roundNumber = Math.floor(match.turnQueueIndex / match.players.length) + 1;
    }

    const question = this.selectUniqueQuestion(match, isTieBreaker);
    match.usedQuestionIds.add(question.id);

    const startedAt = Date.now();
    const limitMs = match.timeLimitSeconds * 1000;
    const deadlineAt = startedAt + limitMs;

    const turn: ActiveTurnState = {
      turnNumber: match.turnNumber,
      roundNumber: match.roundNumber,
      isTieBreaker,
      playerId,
      question,
      startedAt,
      deadlineAt,
      answered: false,
      phase: 'ANSWERING',
      votes: new Map()
    };

    // Authoritative server-side timeout (adds small 500ms network cushion)
    turn.timer = setTimeout(() => {
      if (!turn.answered && match.currentTurn === turn) {
        turn.answered = true;
        this.finalizeTurn(match, turn, {
          selectedIndex: null,
          openAnswer: null,
          isCorrect: false,
          pointsAwarded: 0,
          responseMs: limitMs,
          timedOut: true
        });
      }
    }, limitMs + 500);

    match.currentTurn = turn;

    this.io?.to(`room:${match.roomId}`).emit('match:turn_started', {
      matchId: match.id,
      turnNumber: turn.turnNumber,
      roundNumber: turn.roundNumber,
      isTieBreaker,
      tieBreakerRound: match.tieBreakerRounds,
      playerId: turn.playerId,
      timeLimitSeconds: match.timeLimitSeconds,
      deadlineAt: turn.deadlineAt,
      question: this.sanitizeQuestion(turn.question)
    });
  }

  private completeMatch(
    match: ActiveMatchState,
    winnerId: string,
    endReason: 'COMPLETED' | 'OPPONENT_DISCONNECTED'
  ): void {
    this.clearTimers(match);
    match.status = 'COMPLETED';
    match.currentTurn = null;

    const loserPlayers = match.players.filter((p) => p.userId !== winnerId);
    const primaryLoser = [...loserPlayers].sort((a, b) => b.score - a.score)[0];
    const winnerPlayer = match.players.find((p) => p.userId === winnerId)!;
    const now = new Date().toISOString();

    const outcomes = this.db.transaction(() => {
      this.db
        .prepare(
          `UPDATE matches SET status = 'COMPLETED', winner_id = ?, loser_id = ?, tie_breaker_rounds = ?, ended_at = ?
           WHERE id = ?`
        )
        .run(winnerId, primaryLoser?.userId || null, match.tieBreakerRounds, now, match.id);

      const awardData = applyMatchOutcome(this.db, {
        winnerId,
        loserIds: loserPlayers.map((p) => p.userId),
        difficulty: match.difficulty,
        winnerCorrectAnswers: winnerPlayer.correctAnswers,
        wonInTieBreaker: match.tieBreakerRounds > 0
      });

      this.db
        .prepare(`UPDATE match_players SET is_winner = 1, xp_earned = ? WHERE match_id = ? AND user_id = ?`)
        .run(awardData.winnerAward.xpEarned, match.id, winnerId);

      this.db
        .prepare(`UPDATE rooms SET status = 'WAITING', active_match_id = NULL, updated_at = ? WHERE id = ?`)
        .run(now, match.roomId);

      return awardData;
    })();

    const payload = {
      matchId: match.id,
      roomId: match.roomId,
      endReason,
      winnerId,
      loserId: primaryLoser?.userId || null,
      tieBreakerRounds: match.tieBreakerRounds,
      standings: [...match.players]
        .sort((a, b) => {
          if (a.userId === winnerId) return -1;
          if (b.userId === winnerId) return 1;
          return b.score - a.score;
        })
        .map((p) => ({
          userId: p.userId,
          displayName: p.displayName,
          username: p.username,
          photoUrl: p.photoUrl,
          score: p.score,
          correctAnswers: p.correctAnswers,
          totalAnswers: p.totalAnswers,
          isWinner: p.userId === winnerId,
          xpEarned: p.userId === winnerId ? outcomes.winnerAward.xpEarned : 0
        })),
      winnerAward: outcomes.winnerAward,
      loserAwards: outcomes.loserAwards
    };

    this.activeMatches.delete(match.id);
    this.roomToMatch.delete(match.roomId);

    this.io?.to(`room:${match.roomId}`).emit('match:ended', payload);

    // Send persistent + FCM notifications asynchronously
    void this.dispatchEndNotifications(match, winnerPlayer, loserPlayers, outcomes.winnerAward);
  }

  private async dispatchEndNotifications(
    match: ActiveMatchState,
    winner: MatchPlayerState,
    losers: MatchPlayerState[],
    winnerAward: ReturnType<typeof applyMatchOutcome>['winnerAward']
  ): Promise<void> {
    await this.notifications.send({
      userId: winner.userId,
      type: 'MATCH_ENDED',
      titleAr: 'انتصار رائع!',
      titleEn: 'Victory!',
      bodyAr: `فزت في المباراة وحصلت على +${winnerAward.xpEarned} نقطة خبرة`,
      bodyEn: `You won the match and earned +${winnerAward.xpEarned} XP`,
      payload: { matchId: match.id, roomId: match.roomId, won: true }
    });

    if (winnerAward.leveledUp) {
      await this.notifications.send({
        userId: winner.userId,
        type: 'LEVEL_UP',
        titleAr: 'ترقية مستوى جديد!',
        titleEn: 'Level Up!',
        bodyAr: `مبارك! وصلت الآن إلى المستوى ${winnerAward.newLevel}`,
        bodyEn: `Congratulations! You reached Level ${winnerAward.newLevel}`,
        payload: { newLevel: winnerAward.newLevel }
      });
    }

    for (const badge of winnerAward.newBadges) {
      await this.notifications.send({
        userId: winner.userId,
        type: 'ACHIEVEMENT_UNLOCKED',
        titleAr: `إنجاز جديد: ${badge.nameAr}`,
        titleEn: `Achievement Unlocked: ${badge.nameEn}`,
        bodyAr: `حصلت على وسام ${badge.nameAr} (${badge.tier})`,
        bodyEn: `You unlocked the ${badge.nameEn} badge (${badge.tier})`,
        payload: { badgeId: badge.id, badgeCode: badge.code }
      });
    }

    for (const loser of losers) {
      await this.notifications.send({
        userId: loser.userId,
        type: 'MATCH_ENDED',
        titleAr: 'انتهت المباراة',
        titleEn: 'Match Ended',
        bodyAr: `فاز ${winner.displayName} في هذه الجولة. جرّب تحدياً جديداً للثأر!`,
        bodyEn: `${winner.displayName} won this match. Challenge again for a rematch!`,
        payload: { matchId: match.id, roomId: match.roomId, won: false }
      });
    }
  }

  private selectUniqueQuestion(match: ActiveMatchState, isTieBreaker: boolean): QuestionRow {
    const usedIds = Array.from(match.usedQuestionIds);
    const excludeClause = usedIds.length > 0 ? `AND id NOT IN (${usedIds.map(() => '?').join(',')})` : '';

    // Escalate difficulty during tie-breaker!
    const targetDifficulty: Difficulty = isTieBreaker
      ? match.difficulty === 'easy'
        ? 'medium'
        : 'very_hard'
      : match.difficulty;

    // 1. Primary pool: requested category + target difficulty (prefer objective during tie-breaker for decisive speed)
    const tieBreakerTypeOrder = isTieBreaker
      ? `ORDER BY CASE WHEN question_type = 'objective' THEN 0 ELSE 1 END, RANDOM()`
      : `ORDER BY RANDOM()`;

    const primary = this.db
      .prepare(
        `SELECT * FROM questions
         WHERE category_id = ? AND difficulty = ? AND is_active = 1 ${excludeClause}
         ${tieBreakerTypeOrder} LIMIT 1`
      )
      .get(match.categoryId, targetDifficulty, ...usedIds) as QuestionRow | undefined;
    if (primary) return primary;

    // 2. Fallback: same category, any difficulty not yet used
    const sameCategoryFallback = this.db
      .prepare(
        `SELECT * FROM questions
         WHERE category_id = ? AND is_active = 1 ${excludeClause}
         ORDER BY CASE difficulty WHEN 'very_hard' THEN 0 WHEN 'medium' THEN 1 ELSE 2 END, RANDOM()
         LIMIT 1`
      )
      .get(match.categoryId, ...usedIds) as QuestionRow | undefined;
    if (sameCategoryFallback) return sameCategoryFallback;

    // 3. Fallback: other enabled categories (respecting allowEmbarrassing)
    const sensitiveFilter = match.allowEmbarrassing ? '' : 'AND c.is_sensitive = 0';
    const globalFallback = this.db
      .prepare(
        `SELECT q.* FROM questions q
         JOIN categories c ON c.id = q.category_id
         WHERE q.is_active = 1 AND c.is_enabled = 1 ${sensitiveFilter} ${excludeClause.replaceAll('id NOT IN', 'q.id NOT IN')}
         ORDER BY CASE WHEN q.difficulty = ? THEN 0 ELSE 1 END, RANDOM()
         LIMIT 1`
      )
      .get(...usedIds, targetDifficulty) as QuestionRow | undefined;
    if (globalFallback) return globalFallback;

    throw new Error('NO_QUESTIONS_AVAILABLE');
  }

  private sanitizeQuestion(q: QuestionRow): SanitizedQuestion {
    // SECURITY: NEVER include correct_index in client-facing question payload!
    return {
      id: q.id,
      categoryId: q.category_id,
      difficulty: q.difficulty,
      questionType: q.question_type,
      textAr: q.text_ar,
      textEn: q.text_en,
      optionsAr: q.options_ar ? (JSON.parse(q.options_ar) as string[]) : null,
      optionsEn: q.options_en ? (JSON.parse(q.options_en) as string[]) : null,
      evaluationCriteria: this.parseCriteria(q.evaluation_criteria)
    };
  }

  private parseCriteria(raw: string | null): EvaluationCriterion[] {
    if (!raw) {
      return [
        { key: 'clarity', labelAr: 'وضوح الفكرة', labelEn: 'Clarity', maxScore: 5 },
        { key: 'depth', labelAr: 'العمق والمنطق', labelEn: 'Depth & Logic', maxScore: 5 },
        { key: 'persuasion', labelAr: 'قوة الإقناع', labelEn: 'Persuasion', maxScore: 5 }
      ];
    }
    return JSON.parse(raw) as EvaluationCriterion[];
  }

  private buildSnapshot(match: ActiveMatchState): MatchSnapshot {
    const turn = match.currentTurn;
    return {
      matchId: match.id,
      roomId: match.roomId,
      categoryId: match.categoryId,
      difficulty: match.difficulty,
      roundsPerPlayer: match.roundsPerPlayer,
      timeLimitSeconds: match.timeLimitSeconds,
      status: match.status,
      roundNumber: match.roundNumber,
      tieBreakerRounds: match.tieBreakerRounds,
      players: match.players.map((p) => ({ ...p })),
      currentTurn: turn
        ? {
            turnNumber: turn.turnNumber,
            roundNumber: turn.roundNumber,
            isTieBreaker: turn.isTieBreaker,
            playerId: turn.playerId,
            phase: turn.phase,
            remainingMs: Math.max(
              0,
              (turn.phase === 'VOTING' ? turn.votingDeadlineAt || Date.now() : turn.deadlineAt) - Date.now()
            ),
            question: this.sanitizeQuestion(turn.question),
            openAnswerText: turn.openAnswerText,
            votesSubmittedCount: turn.votes.size,
            votesRequiredCount: Math.max(1, match.players.length - 1)
          }
        : null
    };
  }

  private clearTimers(match: ActiveMatchState): void {
    if (match.currentTurn?.timer) clearTimeout(match.currentTurn.timer);
    if (match.currentTurn?.votingTimer) clearTimeout(match.currentTurn.votingTimer);
    for (const t of match.disconnectTimers.values()) clearTimeout(t);
    match.disconnectTimers.clear();
  }

  private getDisconnectGraceSeconds(): number {
    const row = this.db
      .prepare("SELECT value FROM game_settings WHERE key = 'disconnectGraceSeconds'")
      .get() as { value: string } | undefined;
    const parsed = Number(row?.value);
    return Number.isFinite(parsed) && parsed >= 5 ? parsed : 45;
  }
}
