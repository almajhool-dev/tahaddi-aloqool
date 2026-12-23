import crypto from 'node:crypto';
import type { DB } from '../db/connection.js';
import type { Difficulty } from './xpSystem.js';

export interface GeneratedQuestionRecord {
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

const DEFAULT_RUBRIC = JSON.stringify([
  { key: 'clarity', labelAr: 'وضوح الفكرة', labelEn: 'Clarity', maxScore: 5 },
  { key: 'depth', labelAr: 'العمق والصدق', labelEn: 'Depth & Honesty', maxScore: 5 },
  { key: 'persuasion', labelAr: 'قوة الإقناع والأسلوب', labelEn: 'Persuasion & Style', maxScore: 5 }
]);

const CATEGORY_AI_FOCUS: Record<string, string> = {
  general_culture: 'Strictly World Culture, Literature, Arts, Architecture, Classical Music, Nobel Prizes, and World Trivia (Millionaire-level).',
  religious_islamic: 'Strictly Authentic Islamic Knowledge: Quranic sciences, Tafsir, Seerah, Companions, Prophets, Fiqh, and Islamic scholars/history. NO math or Zakat percentage calculations.',
  sports_football: 'Strictly Sports & Football ONLY: FIFA World Cup, UEFA Champions League, AFC Asian Cup, Arab & Iraqi football history, legendary players, clubs, managers, and Olympic records.',
  philosophy_deep: 'Strictly Philosophy ONLY: Greek philosophers, Islamic philosophers (Ibn Sina, Ibn Rushd, Al-Farabi, Al-Ghazali), modern philosophy, ethics, epistemology, and philosophical paradoxes.',
  psychology: 'Strictly Psychology ONLY: famous psychological experiments, cognitive biases, behavioral & clinical psychology, neuropsychology, memory, and emotional intelligence.',
  personal_life: 'Strictly deep, reflective Personal Life & Human Experience open-ended questions.',
  logic_puzzles: 'Strictly Intelligence, Logic, Deduction, Lateral Thinking, and Brain Teasers.',
  science_tech: 'Strictly Science & Technology: Physics, Astrophysics, Medicine, Genetics, Chemistry, Computing, and AI.',
  history_geo: 'Strictly World, Arab & Mesopotamian History and World Geography.',
  open_ended: 'Strictly creative, analytical, and persuasive Free Open-Ended debate questions.',
  embarrassing_debate: 'Strictly bold, witty, respectful candid debate prompts for friends.'
};

function normalizeAr(text: string): Set<string> {
  return new Set(
    text
      .replace(/[^\u0600-\u06FFa-zA-Z0-9\s]/g, ' ')
      .toLowerCase()
      .split(/\s+/)
      .filter((w) => w.length > 2)
  );
}

/**
 * Semantic Jaccard similarity guard — prevents near-duplicate reworded questions!
 */
export function isNearDuplicate(candidateAr: string, existingTexts: string[]): boolean {
  const candSet = normalizeAr(candidateAr);
  if (candSet.size === 0) return true;
  for (const existing of existingTexts) {
    if (existing.trim() === candidateAr.trim()) return true;
    const exSet = normalizeAr(existing);
    if (exSet.size === 0) continue;
    let overlap = 0;
    for (const w of candSet) {
      if (exSet.has(w)) overlap++;
    }
    const union = candSet.size + exSet.size - overlap;
    if (union > 0 && overlap / union >= 0.65) return true;
  }
  return false;
}

function randInt(min: number, max: number): number {
  return min + crypto.randomInt(0, max - min + 1);
}

function shuffleWithCorrect(correct: string, distractors: string[]): { options: string[]; correctIndex: number } {
  const unique = Array.from(new Set(distractors.filter((d) => d !== correct))).slice(0, 3);
  const all = [correct, ...unique];
  for (let i = all.length - 1; i > 0; i--) {
    const j = crypto.randomInt(0, i + 1);
    [all[i], all[j]] = [all[j]!, all[i]!];
  }
  return { options: all, correctIndex: all.indexOf(correct) };
}

/**
 * Strictly-Specialized Millionaire-Tier Infinite Question Engine:
 * - ZERO repetitive Zakat math or reworded fill-in-the-blank templates!
 * - STRICT category isolation (Religion = Religion only, Sports = Sports only, Psychology = Psychology only, etc.)
 * - Tracks per-player seen questions (`user_seen_questions`) across matches.
 * - Uses Millionaire-level Gemini AI generation (when GEMINI_API_KEY is configured) with
 *   semantic Jaccard anti-rewording deduplication, saving every fresh question permanently to SQLite!
 */
export class InfiniteQuestionEngine {
  constructor(private readonly db: DB) {}

  selectOrGenerateQuestion(params: {
    categoryId: string;
    difficulty: Difficulty;
    isTieBreaker: boolean;
    allowEmbarrassing: boolean;
    usedInMatchIds: Set<string>;
    playerIds: string[];
  }): GeneratedQuestionRecord {
    const targetDifficulty: Difficulty = params.isTieBreaker
      ? params.difficulty === 'easy'
        ? 'medium'
        : 'very_hard'
      : params.difficulty;

    const excludeMatch = Array.from(params.usedInMatchIds);
    const excludeMatchSql =
      excludeMatch.length > 0 ? `AND q.id NOT IN (${excludeMatch.map(() => '?').join(',')})` : '';
    const tieOrder = params.isTieBreaker
      ? `ORDER BY CASE WHEN q.question_type = 'objective' THEN 0 ELSE 1 END, RANDOM()`
      : `ORDER BY RANDOM()`;

    // 1. STRICT SAME-CATEGORY + TARGET DIFFICULTY NEVER SEEN BY THESE PLAYERS
    if (params.playerIds.length > 0) {
      const playerPlaceholders = params.playerIds.map(() => '?').join(',');
      const unseenExact = this.db
        .prepare(
          `SELECT q.* FROM questions q
           WHERE q.category_id = ? AND q.difficulty = ? AND q.is_active = 1
             ${excludeMatchSql}
             AND NOT EXISTS (
               SELECT 1 FROM user_seen_questions usq
               WHERE usq.question_id = q.id AND usq.user_id IN (${playerPlaceholders})
             )
           ${tieOrder} LIMIT 1`
        )
        .get(params.categoryId, targetDifficulty, ...excludeMatch, ...params.playerIds) as
        | GeneratedQuestionRecord
        | undefined;

      if (unseenExact) {
        this.markSeen(unseenExact.id, params.playerIds);
        return unseenExact;
      }

      // 2. STRICT SAME-CATEGORY (other difficulties) NEVER SEEN BY THESE PLAYERS
      const unseenSameCat = this.db
        .prepare(
          `SELECT q.* FROM questions q
           WHERE q.category_id = ? AND q.is_active = 1
             ${excludeMatchSql}
             AND NOT EXISTS (
               SELECT 1 FROM user_seen_questions usq
               WHERE usq.question_id = q.id AND usq.user_id IN (${playerPlaceholders})
             )
           ${tieOrder} LIMIT 1`
        )
        .get(params.categoryId, ...excludeMatch, ...params.playerIds) as GeneratedQuestionRecord | undefined;

      if (unseenSameCat) {
        this.markSeen(unseenSameCat.id, params.playerIds);
        return unseenSameCat;
      }
    }

    // 3. For purely algorithmic categories (logic_puzzles ONLY), synthesize a distinct mathematical brain-teaser
    if (params.categoryId === 'logic_puzzles') {
      const generated = this.generateLogicBrainTeaser(targetDifficulty, params.usedInMatchIds);
      if (generated) {
        this.markSeen(generated.id, params.playerIds);
        return generated;
      }
    }

    // 4. STRICT SAME-CATEGORY least-recently-seen rotation (NEVER repeats in same match, NEVER leaks another category!)
    const leastRecentSameCat = this.db
      .prepare(
        `SELECT q.* FROM questions q
         LEFT JOIN (
           SELECT question_id, MAX(seen_at) AS last_seen
           FROM user_seen_questions
           GROUP BY question_id
         ) s ON s.question_id = q.id
         WHERE q.category_id = ? AND q.is_active = 1 ${excludeMatchSql}
         ORDER BY CASE WHEN q.difficulty = ? THEN 0 ELSE 1 END, COALESCE(s.last_seen, '1970-01-01') ASC, RANDOM()
         LIMIT 1`
      )
      .get(params.categoryId, ...excludeMatch, targetDifficulty) as GeneratedQuestionRecord | undefined;

    if (leastRecentSameCat) {
      this.markSeen(leastRecentSameCat.id, params.playerIds);
      return leastRecentSameCat;
    }

    // 5. Ultimate safety guard only if an admin manually deleted every question in a category
    const safety = this.generateLogicBrainTeaser(targetDifficulty, params.usedInMatchIds)!;
    this.markSeen(safety.id, params.playerIds);
    return safety;
  }

  /**
   * Free-tier Gemini AI expansion for Millionaire-tier non-repeating questions strictly inside `categoryId`.
   * Rejects any semantically similar/reworded duplicates via Jaccard overlap guard!
   */
  async expandWithGeminiIfConfigured(categoryId: string, difficulty: Difficulty, count = 5): Promise<number> {
    const apiKey = process.env.GEMINI_API_KEY?.trim();
    if (!apiKey) return 0;

    try {
      const existingRows = this.db
        .prepare('SELECT text_ar FROM questions WHERE category_id = ? ORDER BY created_at DESC LIMIT 80')
        .all(categoryId) as Array<{ text_ar: string }>;
      const existingTexts = existingRows.map((r) => r.text_ar);
      const focusRule = CATEGORY_AI_FOCUS[categoryId] || 'Strictly stay within this exact category.';
      const isOpenCategory = ['personal_life', 'open_ended', 'embarrassing_debate'].includes(categoryId);

      const prompt = `You are a master Arabic & English trivia author writing questions HARDER and RICHER than "Who Wants to Be a Millionaire".
Category ID: "${categoryId}"
Strict Specialty Rule: ${focusRule}
Difficulty: "${difficulty}"
Question Type: ${isOpenCategory ? '"open"' : '"objective" (4 distinct choices, 1 verified factual answer)'}

Generate ${count} COMPLETELY NEW, 100% distinct questions that do NOT repeat or reword ANY of these existing topics:
${existingTexts.slice(0, 25).join('\n')}

Return ONLY a JSON array of objects with fields: questionType, textAr, textEn, optionsAr (4 strings if objective), optionsEn (4 strings if objective), correctIndex (0-3 if objective), explanationAr, explanationEn.`;

      const res = await fetch(
        `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=${encodeURIComponent(apiKey)}`,
        {
          method: 'POST',
          headers: { 'content-type': 'application/json' },
          body: JSON.stringify({
            contents: [{ parts: [{ text: prompt }] }],
            generationConfig: { responseMimeType: 'application/json', temperature: 0.9 }
          })
        }
      );
      if (!res.ok) return 0;
      const body = (await res.json()) as any;
      const rawText = body?.candidates?.[0]?.content?.parts?.[0]?.text;
      if (!rawText) return 0;
      const items = JSON.parse(rawText) as Array<any>;
      const now = new Date().toISOString();
      let inserted = 0;

      const stmt = this.db.prepare(
        `INSERT OR IGNORE INTO questions (
          id, category_id, difficulty, question_type, text_ar, text_en,
          options_ar, options_en, correct_index, explanation_ar, explanation_en,
          evaluation_criteria, is_active, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?)`
      );

      for (const item of items) {
        if (!item?.textAr || !item?.textEn) continue;
        if (isNearDuplicate(item.textAr, existingTexts)) continue;
        const isObj =
          !isOpenCategory &&
          item.questionType === 'objective' &&
          Array.isArray(item.optionsAr) &&
          item.optionsAr.length === 4;

        stmt.run(
          `ai_${categoryId}_${crypto.randomUUID().slice(0, 10)}`,
          categoryId,
          difficulty,
          isObj ? 'objective' : 'open',
          String(item.textAr).trim(),
          String(item.textEn).trim(),
          isObj ? JSON.stringify(item.optionsAr) : null,
          isObj ? JSON.stringify(item.optionsEn || item.optionsAr) : null,
          isObj ? Math.max(0, Math.min(3, Number(item.correctIndex) || 0)) : null,
          String(item.explanationAr || '').trim(),
          String(item.explanationEn || '').trim(),
          isObj ? null : DEFAULT_RUBRIC,
          now,
          now
        );
        existingTexts.push(String(item.textAr).trim());
        inserted++;
      }
      return inserted;
    } catch {
      return 0;
    }
  }

  private markSeen(questionId: string, playerIds: string[]): void {
    const now = new Date().toISOString();
    const stmt = this.db.prepare(
      `INSERT INTO user_seen_questions (user_id, question_id, seen_at) VALUES (?, ?, ?)
       ON CONFLICT(user_id, question_id) DO UPDATE SET seen_at = excluded.seen_at`
    );
    for (const uid of playerIds) {
      stmt.run(uid, questionId, now);
    }
  }

  private generateLogicBrainTeaser(
    difficulty: Difficulty,
    usedIds: Set<string>
  ): GeneratedQuestionRecord | null {
    for (let attempt = 0; attempt < 10; attempt++) {
      const id = `inf_logic_${difficulty}_${crypto.randomBytes(6).toString('hex')}`;
      if (usedIds.has(id)) continue;

      const start = randInt(3, difficulty === 'easy' ? 18 : 45);
      const step = randInt(difficulty === 'easy' ? 3 : 6, difficulty === 'very_hard' ? 21 : 12);
      const accel = difficulty === 'easy' ? 0 : difficulty === 'medium' ? randInt(1, 3) : randInt(2, 6);
      const seq: number[] = [start];
      let delta = step;
      for (let i = 1; i < 5; i++) {
        seq.push(seq[i - 1]! + delta);
        delta += accel;
      }
      const answer = seq[4]! + delta;
      const textAr = `ما العدد التالي في المتتالية المنطقية: (${seq.join(' ، ')} ، ...)؟`;
      const dup = this.db.prepare('SELECT 1 FROM questions WHERE text_ar = ?').get(textAr);
      if (dup) continue;

      const { options, correctIndex } = shuffleWithCorrect(String(answer), [
        String(answer + randInt(1, 4)),
        String(answer - randInt(1, 5)),
        String(answer + delta)
      ]);
      const now = new Date().toISOString();
      const record: GeneratedQuestionRecord = {
        id,
        category_id: 'logic_puzzles',
        difficulty,
        question_type: 'objective',
        text_ar: textAr,
        text_en: `What is the next number in the logical sequence: (${seq.join(', ')}, ...)?`,
        options_ar: JSON.stringify(options),
        options_en: JSON.stringify(options),
        correct_index: correctIndex,
        explanation_ar:
          accel === 0
            ? `تزداد المتتالية بمقدار ثابت (+${step}) ليكون الناتج ${answer}.`
            : `الفرق يزداد بمقدار (+${accel}) كل خطوة، فتكون الزيادة التالية (+${delta}) والناتج ${answer}.`,
        explanation_en:
          accel === 0
            ? `Each step increases by +${step}, giving ${answer}.`
            : `The difference grows by +${accel} each step, adding +${delta} gives ${answer}.`,
        evaluation_criteria: null
      };

      this.db
        .prepare(
          `INSERT INTO questions (
            id, category_id, difficulty, question_type, text_ar, text_en,
            options_ar, options_en, correct_index, explanation_ar, explanation_en,
            evaluation_criteria, is_active, created_at, updated_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?)`
        )
        .run(
          record.id,
          record.category_id,
          record.difficulty,
          record.question_type,
          record.text_ar,
          record.text_en,
          record.options_ar,
          record.options_en,
          record.correct_index,
          record.explanation_ar,
          record.explanation_en,
          record.evaluation_criteria,
          now,
          now
        );
      return record;
    }
    return null;
  }
}
