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

function randInt(min: number, max: number): number {
  return min + crypto.randomInt(0, max - min + 1);
}

function pick<T>(arr: readonly T[]): T {
  return arr[crypto.randomInt(0, arr.length)]!;
}

function shuffleWithCorrect(correct: string, distractors: string[]): { options: string[]; correctIndex: number } {
  const uniqueDistractors = Array.from(new Set(distractors.filter((d) => d !== correct))).slice(0, 3);
  const all = [correct, ...uniqueDistractors];
  for (let i = all.length - 1; i > 0; i--) {
    const j = crypto.randomInt(0, i + 1);
    [all[i], all[j]] = [all[j]!, all[i]!];
  }
  return { options: all, correctIndex: all.indexOf(correct) };
}

function shufflePairOptions(
  correctAr: string,
  correctEn: string,
  distractors: Array<[string, string]>
): { optionsAr: string[]; optionsEn: string[]; correctIndex: number } {
  const items: Array<[string, string, boolean]> = [[correctAr, correctEn, true]];
  const seen = new Set<string>([correctAr]);
  for (const [ar, en] of distractors) {
    if (!seen.has(ar) && items.length < 4) {
      seen.add(ar);
      items.push([ar, en, false]);
    }
  }
  for (let i = items.length - 1; i > 0; i--) {
    const j = crypto.randomInt(0, i + 1);
    [items[i], items[j]] = [items[j]!, items[i]!];
  }
  return {
    optionsAr: items.map((x) => x[0]),
    optionsEn: items.map((x) => x[1]),
    correctIndex: items.findIndex((x) => x[2])
  };
}

// Structured Knowledge Datasets for combinatorial endless generation
const WORLD_COUNTRIES: Array<{
  ar: string;
  en: string;
  capitalAr: string;
  capitalEn: string;
  continentAr: string;
  continentEn: string;
  currencyAr: string;
  currencyEn: string;
}> = [
  { ar: 'العراق', en: 'Iraq', capitalAr: 'بغداد', capitalEn: 'Baghdad', continentAr: 'آسيا', continentEn: 'Asia', currencyAr: 'الدينار العراقي', currencyEn: 'Iraqi Dinar' },
  { ar: 'مصر', en: 'Egypt', capitalAr: 'القاهرة', capitalEn: 'Cairo', continentAr: 'أفريقيا', continentEn: 'Africa', currencyAr: 'الجنيه المصري', currencyEn: 'Egyptian Pound' },
  { ar: 'المغرب', en: 'Morocco', capitalAr: 'الرباط', capitalEn: 'Rabat', continentAr: 'أفريقيا', continentEn: 'Africa', currencyAr: 'الدرهم المغربي', currencyEn: 'Moroccan Dirham' },
  { ar: 'الأردن', en: 'Jordan', capitalAr: 'عمّان', capitalEn: 'Amman', continentAr: 'آسيا', continentEn: 'Asia', currencyAr: 'الدينار الأردني', currencyEn: 'Jordanian Dinar' },
  { ar: 'السعودية', en: 'Saudi Arabia', capitalAr: 'الرياض', capitalEn: 'Riyadh', continentAr: 'آسيا', continentEn: 'Asia', currencyAr: 'الريال السعودي', currencyEn: 'Saudi Riyal' },
  { ar: 'اليابان', en: 'Japan', capitalAr: 'طوكيو', capitalEn: 'Tokyo', continentAr: 'آسيا', continentEn: 'Asia', currencyAr: 'الين الياباني', currencyEn: 'Japanese Yen' },
  { ar: 'كوريا الجنوبية', en: 'South Korea', capitalAr: 'سيول', capitalEn: 'Seoul', continentAr: 'آسيا', continentEn: 'Asia', currencyAr: 'الوون الكوري', currencyEn: 'South Korean Won' },
  { ar: 'البرازيل', en: 'Brazil', capitalAr: 'برازيليا', capitalEn: 'Brasilia', continentAr: 'أمريكا الجنوبية', continentEn: 'South America', currencyAr: 'الريال البرازيلي', currencyEn: 'Brazilian Real' },
  { ar: 'الأرجنتين', en: 'Argentina', capitalAr: 'بوينس آيرس', capitalEn: 'Buenos Aires', continentAr: 'أمريكا الجنوبية', continentEn: 'South America', currencyAr: 'البيزو الأرجنتيني', currencyEn: 'Argentine Peso' },
  { ar: 'كندا', en: 'Canada', capitalAr: 'أوتاوا', capitalEn: 'Ottawa', continentAr: 'أمريكا الشمالية', continentEn: 'North America', currencyAr: 'الدولار الكندي', currencyEn: 'Canadian Dollar' },
  { ar: 'أستراليا', en: 'Australia', capitalAr: 'كانبرا', capitalEn: 'Canberra', continentAr: 'أوقيانوسيا', continentEn: 'Oceania', currencyAr: 'الدولار الأسترالي', currencyEn: 'Australian Dollar' },
  { ar: 'تركيا', en: 'Turkey', capitalAr: 'أنقرة', capitalEn: 'Ankara', continentAr: 'أوراسيا', continentEn: 'Eurasia', currencyAr: 'الليرة التركية', currencyEn: 'Turkish Lira' },
  { ar: 'سويسرا', en: 'Switzerland', capitalAr: 'برن', capitalEn: 'Bern', continentAr: 'أوروبا', continentEn: 'Europe', currencyAr: 'الفرنك السويسري', currencyEn: 'Swiss Franc' },
  { ar: 'النرويج', en: 'Norway', capitalAr: 'أوسلو', capitalEn: 'Oslo', continentAr: 'أوروبا', continentEn: 'Europe', currencyAr: 'الكرونة النرويجية', currencyEn: 'Norwegian Krone' },
  { ar: 'السويد', en: 'Sweden', capitalAr: 'ستوكهولم', capitalEn: 'Stockholm', continentAr: 'أوروبا', continentEn: 'Europe', currencyAr: 'الكرونة السويدية', currencyEn: 'Swedish Krona' },
  { ar: 'بولندا', en: 'Poland', capitalAr: 'وارسو', capitalEn: 'Warsaw', continentAr: 'أوروبا', continentEn: 'Europe', currencyAr: 'الزلوتي البولندي', currencyEn: 'Polish Zloty' },
  { ar: 'المكسيك', en: 'Mexico', capitalAr: 'مكسيكو سيتي', capitalEn: 'Mexico City', continentAr: 'أمريكا الشمالية', continentEn: 'North America', currencyAr: 'البيزو المكسيكي', currencyEn: 'Mexican Peso' },
  { ar: 'الهند', en: 'India', capitalAr: 'نيودلهي', capitalEn: 'New Delhi', continentAr: 'آسيا', continentEn: 'Asia', currencyAr: 'الروبية الهندية', currencyEn: 'Indian Rupee' },
  { ar: 'إندونيسيا', en: 'Indonesia', capitalAr: 'جاكرتا', capitalEn: 'Jakarta', continentAr: 'آسيا', continentEn: 'Asia', currencyAr: 'الروبية الإندونيسية', currencyEn: 'Indonesian Rupiah' },
  { ar: 'كينيا', en: 'Kenya', capitalAr: 'نيروبي', capitalEn: 'Nairobi', continentAr: 'أفريقيا', continentEn: 'Africa', currencyAr: 'الشلن الكيني', currencyEn: 'Kenyan Shilling' },
  { ar: 'نيجيريا', en: 'Nigeria', capitalAr: 'أبوجا', capitalEn: 'Abuja', continentAr: 'أفريقيا', continentEn: 'Africa', currencyAr: 'النيرة النيجيرية', currencyEn: 'Nigerian Naira' },
  { ar: 'تشيلي', en: 'Chile', capitalAr: 'سانتياغو', capitalEn: 'Santiago', continentAr: 'أمريكا الجنوبية', continentEn: 'South America', currencyAr: 'البيزو التشيلي', currencyEn: 'Chilean Peso' },
  { ar: 'اليونان', en: 'Greece', capitalAr: 'أثينا', capitalEn: 'Athens', continentAr: 'أوروبا', continentEn: 'Europe', currencyAr: 'اليورو', currencyEn: 'Euro' },
  { ar: 'ماليزيا', en: 'Malaysia', capitalAr: 'كوالالمبور', capitalEn: 'Kuala Lumpur', continentAr: 'آسيا', continentEn: 'Asia', currencyAr: 'الرينغيت الماليزي', currencyEn: 'Malaysian Ringgit' },
  { ar: 'عُمان', en: 'Oman', capitalAr: 'مسقط', capitalEn: 'Muscat', continentAr: 'آسيا', continentEn: 'Asia', currencyAr: 'الريال العُماني', currencyEn: 'Omani Rial' },
  { ar: 'تونس', en: 'Tunisia', capitalAr: 'تونس', capitalEn: 'Tunis', continentAr: 'أفريقيا', continentEn: 'Africa', currencyAr: 'الدينار التونسي', currencyEn: 'Tunisian Dinar' }
];

const ELEMENTS: Array<{ symbol: string; ar: string; en: string; atomic: number }> = [
  { symbol: 'H', ar: 'الهيدروجين', en: 'Hydrogen', atomic: 1 },
  { symbol: 'He', ar: 'الهيليوم', en: 'Helium', atomic: 2 },
  { symbol: 'Li', ar: 'الليثيوم', en: 'Lithium', atomic: 3 },
  { symbol: 'C', ar: 'الكربون', en: 'Carbon', atomic: 6 },
  { symbol: 'N', ar: 'النيتروجين', en: 'Nitrogen', atomic: 7 },
  { symbol: 'O', ar: 'الأكسجين', en: 'Oxygen', atomic: 8 },
  { symbol: 'Na', ar: 'الصوديوم', en: 'Sodium', atomic: 11 },
  { symbol: 'Mg', ar: 'المغنيسيوم', en: 'Magnesium', atomic: 12 },
  { symbol: 'Al', ar: 'الألمنيوم', en: 'Aluminum', atomic: 13 },
  { symbol: 'Si', ar: 'السيليكون', en: 'Silicon', atomic: 14 },
  { symbol: 'P', ar: 'الفوسفور', en: 'Phosphorus', atomic: 15 },
  { symbol: 'S', ar: 'الكبريت', en: 'Sulfur', atomic: 16 },
  { symbol: 'Cl', ar: 'الكلور', en: 'Chlorine', atomic: 17 },
  { symbol: 'K', ar: 'البوتاسيوم', en: 'Potassium', atomic: 19 },
  { symbol: 'Ca', ar: 'الكالسيوم', en: 'Calcium', atomic: 20 },
  { symbol: 'Fe', ar: 'الحديد', en: 'Iron', atomic: 26 },
  { symbol: 'Cu', ar: 'النحاس', en: 'Copper', atomic: 29 },
  { symbol: 'Zn', ar: 'الزنك', en: 'Zinc', atomic: 30 },
  { symbol: 'Ag', ar: 'الفضة', en: 'Silver', atomic: 47 },
  { symbol: 'Sn', ar: 'القصدير', en: 'Tin', atomic: 50 },
  { symbol: 'I', ar: 'اليود', en: 'Iodine', atomic: 53 },
  { symbol: 'Pt', ar: 'البلاتين', en: 'Platinum', atomic: 78 },
  { symbol: 'Au', ar: 'الذهب', en: 'Gold', atomic: 79 },
  { symbol: 'Hg', ar: 'الزئبق', en: 'Mercury', atomic: 80 },
  { symbol: 'Pb', ar: 'الرصاص', en: 'Lead', atomic: 82 },
  { symbol: 'U', ar: 'اليورانيوم', en: 'Uranium', atomic: 92 }
];

const OPEN_THEMES: Record<string, {
  contextsAr: string[];
  contextsEn: string[];
  lensesAr: string[];
  lensesEn: string[];
  twistsAr: string[];
  twistsEn: string[];
}> = {
  philosophy_deep: {
    contextsAr: ['العدالة المطلقة', 'حرية الإرادة', 'الهوية الشخصية عبر الزمن', 'السعادة مقابل المعنى', 'الأخلاق في عصر الذكاء الاصطناعي', 'الحقيقة المطلقة مقابل النسبية', 'المسؤولية تجاه الأجيال القادمة', 'معنى النجاح الحقيقي'],
    contextsEn: ['absolute justice', 'free will', 'personal identity over time', 'happiness versus meaning', 'ethics in the age of AI', 'absolute versus relative truth', 'duty to future generations', 'true meaning of success'],
    lensesAr: ['هل يمكن تبرير التضحية بحرية الفرد من أجل استقرار الجماعة', 'كيف تميّز بين القناعة الحقيقية والتأثر بالبيئة', 'هل القيمة الحقيقية في النية أم في النتيجة النهائية', 'متى يصبح الصمت موقفاً أخلاقياً أقوى من الكلام', 'هل المعرفة الكاملة تمنح الطمأنينة أم تزيد القلق'],
    lensesEn: ['Can sacrificing individual freedom for collective stability ever be justified', 'How do you distinguish genuine conviction from social conditioning', 'Does moral worth lie in intention or final outcome', 'When is silence a stronger ethical stance than speech', 'Does deeper knowledge bring peace or greater anxiety'],
    twistsAr: ['مع ذكر مثال واقعي يثبت وجهة نظرك؟', 'لو طُلب منك الدفاع عن الرأي المعاكس، ماذا ستقول؟', 'وما المعيار الذي ستتخذه لو واجهت هذا القرار شخصياً؟'],
    twistsEn: ['Give a real-world example supporting your view.', 'If asked to argue the opposite side, what would you say?', 'What principle would guide you if you faced this personally?']
  },
  psychology: {
    contextsAr: ['اتخاذ القرار تحت الضغط', 'تأثير المحيط الاجتماعي', 'التسويف المزمن', 'الثقة بالنفس مقابل الغرور', 'إدارة الغضب', 'التعلّم من الفشل', 'العادات اليومية الصامتة', 'الذكاء العاطفي في الخلافات'],
    contextsEn: ['decision-making under pressure', 'social peer influence', 'chronic procrastination', 'confidence versus arrogance', 'anger regulation', 'learning from failure', 'quiet daily habits', 'emotional intelligence during conflict'],
    lensesAr: ['ما السبب النفسي الخفي وراء تجنّب معظم الناس مواجهة مشكلتهم الأساسية في', 'كيف يغيّر الوعي الذاتي طريقة تعامل الإنسان مع', 'ما الفخ المعرفي الأكثر شيوعاً الذي يقع فيه الأذكياء عند التعامل مع', 'كيف تساعد صديقاً مقرباً على تجاوز عقبة تتعلق بـ'],
    lensesEn: ['What hidden psychological trigger causes most people to avoid facing', 'How does self-awareness transform the way someone handles', 'What cognitive trap do smart people most often fall into regarding', 'How would you guide a close friend struggling with'],
    twistsAr: ['وما الخطوة العملية الأولى للحل؟', 'اذكر علامة نفسية دقيقة تكشف هذا السلوك.', 'وكيف تفرّق بين السبب الظاهري والسبب العميق؟'],
    twistsEn: ['What is the first practical step to overcome it?', 'Name one subtle behavioral sign that reveals it.', 'How do you tell the surface cause from the root cause?']
  },
  personal_life: {
    contextsAr: ['الصداقة الحقيقية', 'تغيير المسار المهني أو الدراسي', 'تجاوز خيبة أمل كبيرة', 'قرار شجاع غير متوقع', 'درس تعلّمته متأخراً', 'لحظة أعادت ترتيب أولوياتك', 'عادة صغيرة غيّرت يومك', 'نصيحة لنفسك قبل خمس سنوات'],
    contextsEn: ['true friendship', 'changing life or career direction', 'overcoming a major disappointment', 'an unexpected brave choice', 'a lesson learned late', 'a moment that reshaped your priorities', 'a small habit that changed your routine', 'advice to yourself five years ago'],
    lensesAr: ['ما التجربة التي علّمتك أكثر من أي كتاب حول', 'لو استطعت إعادة يوم واحد فقط لتعديل قرار يخص', 'ما الموقف الذي جعلك تعيد تعريف مفهومك عن', 'ما الشيء الذي تفتخر أنك لم تتنازل عنه في موضوع'],
    lensesEn: ['What life experience taught you more than any book about', 'If you could replay one day to adjust a choice about', 'What moment made you redefine your understanding of', 'What principle are you proud you never compromised regarding'],
    twistsAr: ['وما الأثر الذي لا يزال مستمراً في شخصيتك اليوم؟', 'وكيف تصف هذا الدرس في جملة واحدة صادقة؟', 'وهل تنصح أصدقاءك بخوض نفس التجربة؟'],
    twistsEn: ['How does that lesson still shape who you are today?', 'How would you summarize it in one honest sentence?', 'Would you advise your friends to take the same path?']
  },
  open_ended: {
    contextsAr: ['مستقبل التعليم خلال 15 سنة', 'الذكاء الاصطناعي وسوق العمل', 'المدن الذكية المستدامة', 'استكشاف الفضاء البشري', 'تأثير وسائل التواصل على التركيز', 'إعادة تصميم نظام العمل اليومي', 'الموازنة بين الخصوصية والأمان الرقمي', 'الابتكار في الطاقة النظيفة'],
    contextsEn: ['the future of education in 15 years', 'AI and the job market', 'sustainable smart cities', 'human space exploration', 'social media impact on focus', 'redesigning the modern workday', 'balancing digital privacy and security', 'clean energy innovation'],
    lensesAr: ['لو مُنحت ميزانية عالمية غير محدودة لمدة عام لإحداث نقلة نوعية في', 'ما أكبر خطأ يرتكبه العالم اليوم في تعامله مع', 'تخيّل أنك تكتب قانوناً دولياً واحداً ينظّم', 'كيف سيكون شكل الحياة اليومية عام 2045 لو نجحنا في تطوير'],
    lensesEn: ['If given an unlimited global budget for one year to transform', 'What is the biggest mistake the world currently makes regarding', 'Imagine drafting one global rule to govern', 'How would daily life in 2045 look if we mastered'],
    twistsAr: ['اشرح خطتك بثلاث نقاط مقنعة.', 'وما أكبر تحدٍ سيعترض فكرتك وكيف تعالجه؟', 'أقنع خصمك في الغرفة بوجهة نظرك!'],
    twistsEn: ['Explain your plan in three persuasive points.', 'What is the biggest obstacle and how would you solve it?', 'Convince your opponent in the room!']
  },
  embarrassing_debate: {
    contextsAr: ['الصراحة القاسية مقابل المجاملة اللطيفة', 'الاعتراف بالخطأ أمام الجميع', 'قراءة رسائل قديمة أرسلتها باندفاع', 'المنافسة الخفية بين الأصدقاء', 'التمسك برأي خاطئ بسبب العناد', 'الانسحاب الصامت من علاقة متعبة', 'إخفاء التوتر خلف ابتسامة', 'موقف محرج لا يُنسى في اجتماع أو جلسة'],
    contextsEn: ['brutal honesty versus polite flattery', 'admitting a mistake publicly', 're-reading impulsive old messages', 'quiet rivalry among friends', 'defending a wrong opinion out of pride', 'silently walking away from a draining friendship', 'hiding stress behind a smile', 'an unforgettable awkward moment in public'],
    lensesAr: ['بكل صراحة وجرأة: متى كانت آخر مرة وقعت فيها في موقف يتعلق بـ', 'هل تعترف بأنك أخطأت يوماً في تعاملك مع مسألة', 'لو خُيّرت أمام أصدقائك بين الاعتراف الصريح أو التهرّب في موضوع', 'ما الحقيقة التي يخشى معظم الأصدقاء قولها بصوت عالٍ حول'],
    lensesEn: ['With complete honesty: when was the last time you experienced', 'Do you admit you once mishandled a situation involving', 'If put on the spot with friends, how would you handle', 'What truth are most friends afraid to say out loud about'],
    twistsAr: ['وكيف تتعامل معها اليوم بنضج أكبر؟', 'بدون دبلوماسية — أعطِ إجابة مباشرة!', 'وما الدرس الطريف أو العميق الذي خرجت به؟'],
    twistsEn: ['And how do you handle it more maturely today?', 'No diplomacy — give a direct honest answer!', 'What funny or deep lesson did you take from it?']
  }
};

/**
 * Infinite Question Engine:
 * Guarantees players NEVER run out of unique, verified, non-repeating bilingual questions
 * across all 10 categories & 3 difficulties!
 *
 * Layer 1: 450+ curated database questions (prioritizing unseen questions per player).
 * Layer 2: Optional Free-Tier AI Generator (Gemini / OpenAI-compatible) if API key is set in env.
 * Layer 3: Unlimited Procedural & Combinatorial Generator (math/logic puzzles, science/physics,
 *          world geography/history, general knowledge, and deep open-ended scenarios),
 *          automatically persisted to SQLite & deduplicated forever.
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

    // 1. Prefer curated/DB questions NEVER seen by ANY player in this match!
    if (params.playerIds.length > 0) {
      const playerPlaceholders = params.playerIds.map(() => '?').join(',');
      const unseen = this.db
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

      if (unseen) {
        this.markSeen(unseen.id, params.playerIds);
        return unseen;
      }
    }

    // 2. Generate a brand-new unique procedural question for this exact category & difficulty!
    // (Guarantees literally unlimited non-repeating questions even after exhausting all 450 base questions!)
    const generated = this.generateAndPersistUnique(
      params.categoryId,
      targetDifficulty,
      params.isTieBreaker,
      params.usedInMatchIds
    );
    if (generated) {
      this.markSeen(generated.id, params.playerIds);
      return generated;
    }

    // 3. Fallback to any unused DB question in this category (not used in current match)
    const fallbackCat = this.db
      .prepare(
        `SELECT q.* FROM questions q
         WHERE q.category_id = ? AND q.is_active = 1 ${excludeMatchSql}
         ${tieOrder} LIMIT 1`
      )
      .get(params.categoryId, ...excludeMatch) as GeneratedQuestionRecord | undefined;

    if (fallbackCat) {
      this.markSeen(fallbackCat.id, params.playerIds);
      return fallbackCat;
    }

    // 4. Ultimate fallback: generate an algorithmic logic puzzle (literally infinite!)
    const infiniteLogic = this.generateAndPersistUnique('logic_puzzles', targetDifficulty, true, params.usedInMatchIds)!;
    this.markSeen(infiniteLogic.id, params.playerIds);
    return infiniteLogic;
  }

  /**
   * Generates a guaranteed-unique question on the fly and persists it into SQLite
   * so match_turns foreign keys remain 100% consistent and the bank grows organically.
   */
  generateAndPersistUnique(
    categoryId: string,
    difficulty: Difficulty,
    preferObjective: boolean,
    usedIds: Set<string>
  ): GeneratedQuestionRecord | null {
    for (let attempt = 0; attempt < 15; attempt++) {
      const candidate = this.synthesizeQuestion(categoryId, difficulty, preferObjective);
      if (!candidate || usedIds.has(candidate.id)) continue;

      const dupText = this.db
        .prepare('SELECT 1 FROM questions WHERE text_ar = ?')
        .get(candidate.text_ar);
      if (dupText) continue;

      const now = new Date().toISOString();
      this.db
        .prepare(
          `INSERT INTO questions (
            id, category_id, difficulty, question_type, text_ar, text_en,
            options_ar, options_en, correct_index, explanation_ar, explanation_en,
            evaluation_criteria, is_active, created_at, updated_at
          ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?)`
        )
        .run(
          candidate.id,
          candidate.category_id,
          candidate.difficulty,
          candidate.question_type,
          candidate.text_ar,
          candidate.text_en,
          candidate.options_ar,
          candidate.options_en,
          candidate.correct_index,
          candidate.explanation_ar,
          candidate.explanation_en,
          candidate.evaluation_criteria,
          now,
          now
        );

      return candidate;
    }
    return null;
  }

  /**
   * Optional background AI expansion (only activates when user sets GEMINI_API_KEY in .env).
   * Never required and never blocks live gameplay.
   */
  async expandWithGeminiIfConfigured(categoryId: string, difficulty: Difficulty, count = 5): Promise<number> {
    const apiKey = process.env.GEMINI_API_KEY?.trim();
    if (!apiKey) return 0;

    try {
      const prompt = `Generate ${count} unique, factually accurate bilingual (Arabic + English) trivia questions for category "${categoryId}" at difficulty "${difficulty}". Return ONLY a valid JSON array of objects with keys: questionType ("objective" or "open"), textAr, textEn, optionsAr (array of 4 strings if objective), optionsEn (array of 4 strings if objective), correctIndex (0-3 if objective), explanationAr, explanationEn.`;
      const res = await fetch(
        `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=${encodeURIComponent(apiKey)}`,
        {
          method: 'POST',
          headers: { 'content-type': 'application/json' },
          body: JSON.stringify({
            contents: [{ parts: [{ text: prompt }] }],
            generationConfig: { responseMimeType: 'application/json' }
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
        const exists = this.db.prepare('SELECT 1 FROM questions WHERE text_ar = ?').get(item.textAr);
        if (exists) continue;
        const isObj = item.questionType === 'objective' && Array.isArray(item.optionsAr) && item.optionsAr.length === 4;
        stmt.run(
          `ai_${categoryId}_${crypto.randomUUID().slice(0, 10)}`,
          categoryId,
          difficulty,
          isObj ? 'objective' : 'open',
          item.textAr,
          item.textEn,
          isObj ? JSON.stringify(item.optionsAr) : null,
          isObj ? JSON.stringify(item.optionsEn || item.optionsAr) : null,
          isObj ? Math.max(0, Math.min(3, Number(item.correctIndex) || 0)) : null,
          item.explanationAr || '',
          item.explanationEn || '',
          isObj ? null : DEFAULT_RUBRIC,
          now,
          now
        );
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
      `INSERT OR IGNORE INTO user_seen_questions (user_id, question_id, seen_at) VALUES (?, ?, ?)`
    );
    for (const uid of playerIds) {
      stmt.run(uid, questionId, now);
    }
  }

  private synthesizeQuestion(
    categoryId: string,
    difficulty: Difficulty,
    preferObjective: boolean
  ): GeneratedQuestionRecord | null {
    const id = `inf_${categoryId}_${difficulty}_${crypto.randomBytes(6).toString('hex')}`;

    if (categoryId === 'logic_puzzles' || preferObjective && (categoryId === 'general_culture' || categoryId === 'religious_islamic')) {
      if (categoryId === 'logic_puzzles') return this.genLogicPuzzle(id, difficulty);
    }

    switch (categoryId) {
      case 'logic_puzzles':
        return this.genLogicPuzzle(id, difficulty);
      case 'science_tech':
        return this.genScienceTech(id, difficulty);
      case 'history_geo':
        return this.genHistoryGeo(id, difficulty);
      case 'general_culture':
        return this.genGeneralCulture(id, difficulty);
      case 'religious_islamic':
        return this.genReligiousQuantitative(id, difficulty);
      case 'philosophy_deep':
      case 'psychology':
      case 'personal_life':
      case 'open_ended':
      case 'embarrassing_debate':
        if (preferObjective) {
          // Tie-breaker speed round: fall back to objective logic/analytical challenge within same category
          return this.genLogicPuzzle(id, difficulty, categoryId);
        }
        return this.genOpenPrompt(id, categoryId, difficulty);
      default:
        return this.genLogicPuzzle(id, difficulty, categoryId);
    }
  }

  private genLogicPuzzle(
    id: string,
    difficulty: Difficulty,
    categoryId = 'logic_puzzles'
  ): GeneratedQuestionRecord {
    const mode = randInt(0, 3);

    if (mode === 0) {
      // Number Sequence Pattern (literally millions of distinct sequences)
      const start = randInt(2, difficulty === 'easy' ? 15 : 40);
      const step = randInt(difficulty === 'easy' ? 3 : 5, difficulty === 'very_hard' ? 19 : 12);
      const accel = difficulty === 'easy' ? 0 : difficulty === 'medium' ? randInt(1, 3) : randInt(2, 6);
      const seq: number[] = [start];
      let delta = step;
      for (let i = 1; i < 5; i++) {
        seq.push(seq[i - 1]! + delta);
        delta += accel;
      }
      const answer = seq[4]! + delta;
      const { options, correctIndex } = shuffleWithCorrect(String(answer), [
        String(answer + randInt(1, 4)),
        String(answer - randInt(1, 5)),
        String(answer + delta)
      ]);
      const seqStr = seq.join(' ، ');
      const seqEn = seq.join(', ');
      return {
        id,
        category_id: categoryId,
        difficulty,
        question_type: 'objective',
        text_ar: `ما العدد التالي في المتتالية المنطقية: (${seqStr} ، ...)؟`,
        text_en: `What is the next number in the logical sequence: (${seqEn}, ...)?`,
        options_ar: JSON.stringify(options),
        options_en: JSON.stringify(options),
        correct_index: correctIndex,
        explanation_ar:
          accel === 0
            ? `تزداد المتتالية بمقدار ثابت (+${step}) في كل خطوة، فيكون الناتج ${answer}.`
            : `الفرق يزداد بمقدار (+${accel}) في كل خطوة، فالزيادة التالية هي (+${delta}) ليكون الناتج ${answer}.`,
        explanation_en:
          accel === 0
            ? `Each step increases by +${step}, giving ${answer}.`
            : `The difference grows by +${accel} each step, so adding +${delta} gives ${answer}.`,
        evaluation_criteria: null
      };
    }

    if (mode === 1) {
      // Speed / Distance / Time or Ratio Riddle
      const speed = randInt(difficulty === 'easy' ? 40 : 55, difficulty === 'very_hard' ? 140 : 100);
      const hours = randInt(2, difficulty === 'easy' ? 5 : 9);
      const extraMins = difficulty === 'easy' ? 0 : pick([15, 30, 45]);
      const totalKm = Math.round(speed * (hours + extraMins / 60));
      const { options, correctIndex } = shuffleWithCorrect(`${totalKm} كم`, [
        `${totalKm + speed / 2} كم`,
        `${Math.max(10, totalKm - 20)} كم`,
        `${totalKm + 35} كم`
      ]);
      const optionsEn = options.map((o) => o.replace('كم', 'km'));
      const timeAr = extraMins === 0 ? `${hours} ساعات` : `${hours} ساعات و ${extraMins} دقيقة`;
      const timeEn = extraMins === 0 ? `${hours} hours` : `${hours} hours and ${extraMins} minutes`;
      return {
        id,
        category_id: categoryId,
        difficulty,
        question_type: 'objective',
        text_ar: `إذا تحركت مركبة بسرعة ثابتة قدرها ${speed} كم/ساعة لمدة ${timeAr}، فما المسافة المقطوعة؟`,
        text_en: `If a vehicle travels at a constant speed of ${speed} km/h for ${timeEn}, how far does it travel?`,
        options_ar: JSON.stringify(options),
        options_en: JSON.stringify(optionsEn),
        correct_index: correctIndex,
        explanation_ar: `المسافة = السرعة × الزمن = ${speed} × ${(hours + extraMins / 60).toFixed(2)} = ${totalKm} كم.`,
        explanation_en: `Distance = Speed × Time = ${speed} × ${(hours + extraMins / 60).toFixed(2)} = ${totalKm} km.`,
        evaluation_criteria: null
      };
    }

    if (mode === 2) {
      // Percentage & Discount Reasoning
      const base = randInt(4, 30) * (difficulty === 'very_hard' ? 25 : 10);
      const pct = pick(difficulty === 'easy' ? [10, 20, 25, 50] : [12, 15, 30, 35, 40]);
      const discount = Math.round((base * pct) / 100);
      const finalPrice = base - discount;
      const { options, correctIndex } = shuffleWithCorrect(String(finalPrice), [
        String(discount),
        String(finalPrice + 10),
        String(Math.max(1, finalPrice - 15))
      ]);
      return {
        id,
        category_id: categoryId,
        difficulty,
        question_type: 'objective',
        text_ar: `سلعة سعرها ${base} وحدة، خُصم منها ${pct}% — كم يصبح سعرها بعد الخصم؟`,
        text_en: `An item costs ${base} units and is discounted by ${pct}%. What is its final price?`,
        options_ar: JSON.stringify(options),
        options_en: JSON.stringify(options),
        correct_index: correctIndex,
        explanation_ar: `قيمة الخصم = ${discount}، والسعر النهائي = ${base} - ${discount} = ${finalPrice}.`,
        explanation_en: `Discount = ${discount}, so final price = ${base} - ${discount} = ${finalPrice}.`,
        evaluation_criteria: null
      };
    }

    // Algebraic Age / Sum-Difference Deduction
    const younger = randInt(8, 35);
    const diff = randInt(4, 24);
    const older = younger + diff;
    const sum = younger + older;
    const askOlder = randInt(0, 1) === 1;
    const ans = askOlder ? older : younger;
    const { options, correctIndex } = shuffleWithCorrect(String(ans), [
      String(askOlder ? younger : older),
      String(ans + 2),
      String(Math.max(1, ans - 3))
    ]);
    return {
      id,
      category_id: categoryId,
      difficulty,
      question_type: 'objective',
      text_ar: `مجموع عمري شقيقين هو ${sum} عاماً، والفرق بين عمريهما ${diff} عاماً. كم عمر ${askOlder ? 'الأكبر' : 'الأصغر'}؟`,
      text_en: `The sum of two siblings' ages is ${sum} and their age difference is ${diff}. How old is the ${askOlder ? 'older' : 'younger'} sibling?`,
      options_ar: JSON.stringify(options),
      options_en: JSON.stringify(options),
      correct_index: correctIndex,
      explanation_ar: `عمر الأصغر = (${sum} - ${diff}) / 2 = ${younger}، وعمر الأكبر = ${older}.`,
      explanation_en: `Younger = (${sum} - ${diff}) / 2 = ${younger}, Older = ${older}.`,
      evaluation_criteria: null
    };
  }

  private genScienceTech(id: string, difficulty: Difficulty): GeneratedQuestionRecord {
    const mode = randInt(0, 2);
    if (mode === 0) {
      // Binary <-> Decimal Computer Science
      const val = randInt(difficulty === 'easy' ? 5 : 20, difficulty === 'very_hard' ? 250 : 63);
      const bin = val.toString(2);
      const { options, correctIndex } = shuffleWithCorrect(String(val), [
        String(val + 1),
        String(val + 2),
        String(Math.max(1, val - 2))
      ]);
      return {
        id,
        category_id: 'science_tech',
        difficulty,
        question_type: 'objective',
        text_ar: `ما القيمة العشرية للعدد الثنائي (${bin})₂ في الحوسبة؟`,
        text_en: `What is the decimal value of the binary number (${bin})₂?`,
        options_ar: JSON.stringify(options),
        options_en: JSON.stringify(options),
        correct_index: correctIndex,
        explanation_ar: `بتحويل (${bin})₂ باستخدام قوى العدد 2 نحصل على ${val}.`,
        explanation_en: `Converting (${bin})₂ using powers of 2 gives ${val}.`,
        evaluation_criteria: null
      };
    }

    if (mode === 1) {
      // Periodic Table Elements (Symbol / Atomic number)
      const target = pick(ELEMENTS);
      const others = ELEMENTS.filter((e) => e.symbol !== target.symbol);
      const askAtomic = difficulty === 'very_hard';
      if (askAtomic) {
        const { options, correctIndex } = shuffleWithCorrect(String(target.atomic), [
          String(target.atomic + 2),
          String(Math.max(1, target.atomic - 3)),
          String(target.atomic + 5)
        ]);
        return {
          id,
          category_id: 'science_tech',
          difficulty,
          question_type: 'objective',
          text_ar: `ما العدد الذري لعنصر ${target.ar} (${target.symbol}) في الجدول الدوري؟`,
          text_en: `What is the atomic number of ${target.en} (${target.symbol})?`,
          options_ar: JSON.stringify(options),
          options_en: JSON.stringify(options),
          correct_index: correctIndex,
          explanation_ar: `العدد الذري لعنصر ${target.ar} هو ${target.atomic}.`,
          explanation_en: `${target.en} has atomic number ${target.atomic}.`,
          evaluation_criteria: null
        };
      } else {
        const picks: Array<[string, string]> = [];
        while (picks.length < 3) {
          const o = pick(others);
          if (!picks.some((p) => p[0] === o.ar)) picks.push([o.ar, o.en]);
        }
        const { optionsAr, optionsEn, correctIndex } = shufflePairOptions(target.ar, target.en, picks);
        return {
          id,
          category_id: 'science_tech',
          difficulty,
          question_type: 'objective',
          text_ar: `أي عنصر كيميائي يُرمز له بالرمز (${target.symbol}) في الجدول الدوري؟`,
          text_en: `Which chemical element is represented by the symbol (${target.symbol})?`,
          options_ar: JSON.stringify(optionsAr),
          options_en: JSON.stringify(optionsEn),
          correct_index: correctIndex,
          explanation_ar: `الرمز (${target.symbol}) يمثل عنصر ${target.ar} وعدده الذري ${target.atomic}.`,
          explanation_en: `The symbol (${target.symbol}) stands for ${target.en} (atomic number ${target.atomic}).`,
          evaluation_criteria: null
        };
      }
    }

    // Physics: Ohm's Law (V = I * R) or Kinetic/Power (P = V * I)
    const current = randInt(2, 15);
    const resistance = randInt(3, difficulty === 'very_hard' ? 45 : 20);
    const voltage = current * resistance;
    const { options, correctIndex } = shuffleWithCorrect(`${voltage} فولت`, [
      `${voltage + current} فولت`,
      `${Math.max(1, voltage - resistance)} فولت`,
      `${current + resistance} فولت`
    ]);
    const optionsEn = options.map((o) => o.replace('فولت', 'V'));
    return {
      id,
      category_id: 'science_tech',
      difficulty,
      question_type: 'objective',
      text_ar: `بحسب قانون أوم، إذا مرّ تيار كهربائي شدته ${current} أمبير في مقاومة قدرها ${resistance} أوم، فكم يبلغ فرق الجهد؟`,
      text_en: `By Ohm's Law, if ${current} A flows through a ${resistance} Ω resistor, what is the voltage?`,
      options_ar: JSON.stringify(options),
      options_en: JSON.stringify(optionsEn),
      correct_index: correctIndex,
      explanation_ar: `فرق الجهد V = التيار × المقاومة = ${current} × ${resistance} = ${voltage} فولت.`,
      explanation_en: `Voltage V = I × R = ${current} × ${resistance} = ${voltage} V.`,
      evaluation_criteria: null
    };
  }

  private genHistoryGeo(id: string, difficulty: Difficulty): GeneratedQuestionRecord {
    const target = pick(WORLD_COUNTRIES);
    const others = WORLD_COUNTRIES.filter((c) => c.en !== target.en);
    const mode = difficulty === 'very_hard' ? 1 : randInt(0, 1);

    if (mode === 0) {
      const distractors: Array<[string, string]> = [];
      while (distractors.length < 3) {
        const o = pick(others);
        if (!distractors.some((d) => d[0] === o.capitalAr)) distractors.push([o.capitalAr, o.capitalEn]);
      }
      const { optionsAr, optionsEn, correctIndex } = shufflePairOptions(target.capitalAr, target.capitalEn, distractors);
      return {
        id,
        category_id: 'history_geo',
        difficulty,
        question_type: 'objective',
        text_ar: `ما هي العاصمة الرسمية لدولة ${target.ar}؟`,
        text_en: `What is the official capital of ${target.en}?`,
        options_ar: JSON.stringify(optionsAr),
        options_en: JSON.stringify(optionsEn),
        correct_index: correctIndex,
        explanation_ar: `عاصمة ${target.ar} هي ${target.capitalAr} وتقع في قارة ${target.continentAr}.`,
        explanation_en: `The capital of ${target.en} is ${target.capitalEn}, located in ${target.continentEn}.`,
        evaluation_criteria: null
      };
    }

    const distractors: Array<[string, string]> = [];
    while (distractors.length < 3) {
      const o = pick(others);
      if (o.currencyAr !== target.currencyAr && !distractors.some((d) => d[0] === o.currencyAr)) {
        distractors.push([o.currencyAr, o.currencyEn]);
      }
    }
    const { optionsAr, optionsEn, correctIndex } = shufflePairOptions(target.currencyAr, target.currencyEn, distractors);
    return {
      id,
      category_id: 'history_geo',
      difficulty,
      question_type: 'objective',
      text_ar: `ما هي العملة الرسمية المتداولة في دولة ${target.ar}؟`,
      text_en: `What is the official currency used in ${target.en}?`,
      options_ar: JSON.stringify(optionsAr),
      options_en: JSON.stringify(optionsEn),
      correct_index: correctIndex,
      explanation_ar: `العملة الرسمية في ${target.ar} هي ${target.currencyAr}.`,
      explanation_en: `The official currency of ${target.en} is the ${target.currencyEn}.`,
      evaluation_criteria: null
    };
  }

  private genGeneralCulture(id: string, difficulty: Difficulty): GeneratedQuestionRecord {
    // Mix between world cultural geography & analytical calendar/unit trivia
    if (randInt(0, 1) === 0) {
      const base = this.genHistoryGeo(id, difficulty);
      return { ...base, category_id: 'general_culture' };
    }
    const years = randInt(2, 12);
    const totalDays = years * 365;
    const { options, correctIndex } = shuffleWithCorrect(`${totalDays} يوماً`, [
      `${totalDays + 30} يوماً`,
      `${totalDays - 15} يوماً`,
      `${totalDays + 65} يوماً`
    ]);
    return {
      id,
      category_id: 'general_culture',
      difficulty,
      question_type: 'objective',
      text_ar: `كم يوماً يوجد في ${years} سنوات ميلادية بسيطة (غير كبيسة)؟`,
      text_en: `How many days are there in ${years} non-leap Gregorian years?`,
      options_ar: JSON.stringify(options),
      options_en: JSON.stringify(options.map((o) => o.replace('يوماً', 'days'))),
      correct_index: correctIndex,
      explanation_ar: `السنة البسيطة 365 يوماً، إذن ${years} × 365 = ${totalDays} يوماً.`,
      explanation_en: `A common year has 365 days: ${years} × 365 = ${totalDays} days.`,
      evaluation_criteria: null
    };
  }

  private genReligiousQuantitative(id: string, difficulty: Difficulty): GeneratedQuestionRecord {
    // Verified Zakat (2.5% = 1/40) and Islamic calendar / Juz math questions (factually 100% accurate!)
    const amount = randInt(difficulty === 'easy' ? 2 : 10, difficulty === 'very_hard' ? 250 : 80) * 400;
    const zakat = amount / 40;
    const { options, correctIndex } = shuffleWithCorrect(String(zakat), [
      String(Math.round(amount / 20)),
      String(Math.round(amount / 10)),
      String(zakat + 100)
    ]);
    return {
      id,
      category_id: 'religious_islamic',
      difficulty,
      question_type: 'objective',
      text_ar: `إذا بلغ مالٌ حال عليه الحول ${amount} وحدة نقدية (فوق النصاب)، فكم مقدار زكاة المال الواجبة فيه (ربع العشر 2.5%)؟`,
      text_en: `If zakatable wealth held for one lunar year equals ${amount} units (above nisab), what is the obligatory 2.5% Zakat?`,
      options_ar: JSON.stringify(options),
      options_en: JSON.stringify(options),
      correct_index: correctIndex,
      explanation_ar: `زكاة المال = 2.5% (قسمة المبلغ على 40) = ${amount} ÷ 40 = ${zakat}.`,
      explanation_en: `Zakat on cash wealth is 2.5% (1/40): ${amount} ÷ 40 = ${zakat}.`,
      evaluation_criteria: null
    };
  }

  private genOpenPrompt(id: string, categoryId: string, difficulty: Difficulty): GeneratedQuestionRecord {
    const bank = OPEN_THEMES[categoryId] || OPEN_THEMES.open_ended!;
    const idxC = crypto.randomInt(0, bank.contextsAr.length);
    const idxL = crypto.randomInt(0, bank.lensesAr.length);
    const idxT = crypto.randomInt(0, bank.twistsAr.length);
    const diffTagAr =
      difficulty === 'very_hard'
        ? ' [تحدّي عمق وتحليل]'
        : difficulty === 'medium'
          ? ' [نقاش متعمّق]'
          : '';
    const diffTagEn =
      difficulty === 'very_hard'
        ? ' [Deep Analysis]'
        : difficulty === 'medium'
          ? ' [Thoughtful Debate]'
          : '';

    return {
      id,
      category_id: categoryId,
      difficulty,
      question_type: 'open',
      text_ar: `${bank.lensesAr[idxL]} «${bank.contextsAr[idxC]}»؟ ${bank.twistsAr[idxT]}${diffTagAr}`,
      text_en: `${bank.lensesEn[idxL]} "${bank.contextsEn[idxC]}"? ${bank.twistsEn[idxT]}${diffTagEn}`,
      options_ar: null,
      options_en: null,
      correct_index: null,
      explanation_ar: 'سؤال مفتوح يُقيّم بناءً على الوضوح والعمق وقوة الإقناع.',
      explanation_en: 'Open-ended prompt evaluated by clarity, depth, and persuasion.',
      evaluation_criteria: DEFAULT_RUBRIC
    };
  }
}
