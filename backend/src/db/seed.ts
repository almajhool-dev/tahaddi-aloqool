import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import type { DB } from './connection.js';
import { DEFAULT_GAME_SETTINGS, SEED_BADGES, SEED_CATEGORIES } from './seedData.js';

export interface QuestionSeedItem {
  id: string;
  categoryId: string;
  difficulty: 'easy' | 'medium' | 'very_hard';
  questionType: 'objective' | 'open';
  textAr: string;
  textEn: string;
  optionsAr?: string[];
  optionsEn?: string[];
  correctIndex?: number | null;
  explanationAr?: string;
  explanationEn?: string;
  evaluationCriteria?: Array<{
    key: string;
    labelAr: string;
    labelEn: string;
    maxScore: number;
  }>;
}

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

export function resolveQuestionsDir(): string {
  const candidates = [
    path.resolve(__dirname, '../../../data/questions'),
    path.resolve(process.cwd(), '../data/questions'),
    path.resolve(process.cwd(), 'data/questions')
  ];
  for (const dir of candidates) {
    if (fs.existsSync(dir)) return dir;
  }
  return candidates[0]!;
}

export function seedDatabase(db: DB, questionsDir?: string): {
  categoriesCount: number;
  badgesCount: number;
  questionsInserted: number;
  totalQuestions: number;
} {
  const now = new Date().toISOString();

  const tx = db.transaction(() => {
    const upsertCategory = db.prepare(`
      INSERT INTO categories (id, name_ar, name_en, description_ar, description_en, icon, color_hex, is_sensitive, is_enabled, sort_order)
      VALUES (@id, @nameAr, @nameEn, @descriptionAr, @descriptionEn, @icon, @colorHex, @isSensitive, 1, @sortOrder)
      ON CONFLICT(id) DO UPDATE SET
        name_ar = excluded.name_ar,
        name_en = excluded.name_en,
        description_ar = excluded.description_ar,
        description_en = excluded.description_en,
        icon = excluded.icon,
        color_hex = excluded.color_hex,
        is_sensitive = excluded.is_sensitive,
        sort_order = excluded.sort_order
    `);

    for (const cat of SEED_CATEGORIES) {
      upsertCategory.run({
        ...cat,
        isSensitive: cat.isSensitive ? 1 : 0
      });
    }

    const upsertBadge = db.prepare(`
      INSERT INTO badges (id, code, name_ar, name_en, description_ar, description_en, icon, tier)
      VALUES (@id, @code, @nameAr, @nameEn, @descriptionAr, @descriptionEn, @icon, @tier)
      ON CONFLICT(id) DO UPDATE SET
        name_ar = excluded.name_ar,
        name_en = excluded.name_en,
        description_ar = excluded.description_ar,
        description_en = excluded.description_en,
        icon = excluded.icon,
        tier = excluded.tier
    `);

    for (const badge of SEED_BADGES) {
      upsertBadge.run(badge);
    }

    const insertSetting = db.prepare(`
      INSERT OR IGNORE INTO game_settings (key, value, updated_at) VALUES (?, ?, ?)
    `);
    for (const [key, value] of Object.entries(DEFAULT_GAME_SETTINGS)) {
      insertSetting.run(key, value, now);
    }

    const dir = questionsDir || resolveQuestionsDir();
    let inserted = 0;

    if (fs.existsSync(dir)) {
      const files = fs
        .readdirSync(dir)
        .filter((f) => f.endsWith('.json'))
        .sort();

      const upsertQuestion = db.prepare(`
        INSERT OR IGNORE INTO questions (
          id, category_id, difficulty, question_type, text_ar, text_en,
          options_ar, options_en, correct_index, explanation_ar, explanation_en,
          evaluation_criteria, is_active, created_at, updated_at
        ) VALUES (
          @id, @categoryId, @difficulty, @questionType, @textAr, @textEn,
          @optionsAr, @optionsEn, @correctIndex, @explanationAr, @explanationEn,
          @evaluationCriteria, 1, @now, @now
        )
      `);

      for (const file of files) {
        const raw = fs.readFileSync(path.join(dir, file), 'utf8');
        const items = JSON.parse(raw) as QuestionSeedItem[];
        for (const q of items) {
          const res = upsertQuestion.run({
            id: q.id,
            categoryId: q.categoryId,
            difficulty: q.difficulty,
            questionType: q.questionType,
            textAr: q.textAr,
            textEn: q.textEn,
            optionsAr: q.optionsAr ? JSON.stringify(q.optionsAr) : null,
            optionsEn: q.optionsEn ? JSON.stringify(q.optionsEn) : null,
            correctIndex: q.questionType === 'objective' ? (q.correctIndex ?? 0) : null,
            explanationAr: q.explanationAr || '',
            explanationEn: q.explanationEn || '',
            evaluationCriteria: q.evaluationCriteria ? JSON.stringify(q.evaluationCriteria) : null,
            now
          });
          if (res.changes > 0) inserted++;
        }
      }
    }

    return inserted;
  });

  const questionsInserted = tx();
  const totalQuestions = (db.prepare('SELECT COUNT(*) as c FROM questions').get() as { c: number }).c;

  return {
    categoriesCount: SEED_CATEGORIES.length,
    badgesCount: SEED_BADGES.length,
    questionsInserted,
    totalQuestions
  };
}
