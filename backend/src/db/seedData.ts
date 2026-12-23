export interface SeedCategory {
  id: string;
  nameAr: string;
  nameEn: string;
  descriptionAr: string;
  descriptionEn: string;
  icon: string;
  colorHex: string;
  isSensitive: boolean;
  sortOrder: number;
}

export interface SeedBadge {
  id: string;
  code: string;
  nameAr: string;
  nameEn: string;
  descriptionAr: string;
  descriptionEn: string;
  icon: string;
  tier: 'BRONZE' | 'SILVER' | 'GOLD' | 'PLATINUM' | 'LEGEND';
}

export const SEED_CATEGORIES: SeedCategory[] = [
  {
    id: 'general_culture',
    nameAr: 'أسئلة عامة وثقافية',
    nameEn: 'General & Cultural',
    descriptionAr: 'معارف عامة وثقافة عالمية وفنون وآداب',
    descriptionEn: 'General knowledge, world culture, arts and literature',
    icon: 'public',
    colorHex: '#2563EB',
    isSensitive: false,
    sortOrder: 1
  },
  {
    id: 'religious_islamic',
    nameAr: 'أسئلة دينية وإسلامية',
    nameEn: 'Religious & Islamic',
    descriptionAr: 'القرآن الكريم، السيرة النبوية، الفقه، والتاريخ الإسلامي',
    descriptionEn: 'Quran, Seerah, Islamic jurisprudence and history',
    icon: 'mosque',
    colorHex: '#059669',
    isSensitive: false,
    sortOrder: 2
  },
  {
    id: 'sports_football',
    nameAr: 'الرياضة وكرة القدم',
    nameEn: 'Sports & Football',
    descriptionAr: 'كأس العالم، دوري الأبطال، البطولات العربية والآسيوية وأساطير الرياضة',
    descriptionEn: 'World Cup, Champions League, Arab & Asian football, and sports legends',
    icon: 'sports_soccer',
    colorHex: '#16A34A',
    isSensitive: false,
    sortOrder: 3
  },
  {
    id: 'philosophy_deep',
    nameAr: 'الفلسفة والتفكير العميق',
    nameEn: 'Philosophy & Deep Thinking',
    descriptionAr: 'مدارس الفلسفة، المنطق الأخلاقي، والتأمل الفكري العميق',
    descriptionEn: 'Philosophical schools, ethics, and deep contemplation',
    icon: 'psychology',
    colorHex: '#7C3AED',
    isSensitive: false,
    sortOrder: 4
  },
  {
    id: 'psychology',
    nameAr: 'علم النفس',
    nameEn: 'Psychology',
    descriptionAr: 'السلوك البشري، الانحيازات المعرفية، والذكاء العاطفي',
    descriptionEn: 'Human behavior, cognitive biases, and emotional intelligence',
    icon: 'self_improvement',
    colorHex: '#DB2777',
    isSensitive: false,
    sortOrder: 5
  },
  {
    id: 'personal_life',
    nameAr: 'الحياة الشخصية والتجارب',
    nameEn: 'Personal Life & Experiences',
    descriptionAr: 'أسئلة عميقة تكشف المواقف والقيم والتجارب الحياتية',
    descriptionEn: 'Deep personal questions about values, choices and life stories',
    icon: 'favorite',
    colorHex: '#EA580C',
    isSensitive: false,
    sortOrder: 6
  },
  {
    id: 'logic_puzzles',
    nameAr: 'الذكاء والمنطق والألغاز',
    nameEn: 'Intelligence, Logic & Puzzles',
    descriptionAr: 'مسائل ذهنية، أنماط رياضية، وألغاز تتطلب سرعة بديهة',
    descriptionEn: 'Brain teasers, mathematical patterns, and deductive puzzles',
    icon: 'extension',
    colorHex: '#D97706',
    isSensitive: false,
    sortOrder: 7
  },
  {
    id: 'science_tech',
    nameAr: 'العلوم والتكنولوجيا',
    nameEn: 'Science & Technology',
    descriptionAr: 'الفيزياء، الفضاء، الأحياء، الذكاء الاصطناعي والبرمجة',
    descriptionEn: 'Physics, space, biology, AI, and modern technology',
    icon: 'science',
    colorHex: '#0891B2',
    isSensitive: false,
    sortOrder: 8
  },
  {
    id: 'history_geo',
    nameAr: 'التاريخ والجغرافيا',
    nameEn: 'History & Geography',
    descriptionAr: 'حضارات العالم، العواصم، الجغرافيا، والأحداث التاريخية',
    descriptionEn: 'World civilizations, capitals, geography, and historic events',
    icon: 'explore',
    colorHex: '#B45309',
    isSensitive: false,
    sortOrder: 9
  },
  {
    id: 'open_ended',
    nameAr: 'أسئلة حرة ومفتوحة',
    nameEn: 'Free & Open-Ended',
    descriptionAr: 'أسئلة إبداعية ونقاشية تُقيَّم بمعايير الوضوح والعمق والإقناع',
    descriptionEn: 'Creative open-ended prompts evaluated by clarity, depth and persuasion',
    icon: 'forum',
    colorHex: '#4F46E5',
    isSensitive: false,
    sortOrder: 10
  },
  {
    id: 'embarrassing_debate',
    nameAr: 'أسئلة محرجة ومحفزة للنقاش',
    nameEn: 'Embarrassing & Debate',
    descriptionAr: 'أسئلة جريئة وصريحة للنقاش بين الأصدقاء (قابلة للتعطيل)',
    descriptionEn: 'Bold, candid debate prompts for friends (can be disabled)',
    icon: 'local_fire_department',
    colorHex: '#DC2626',
    isSensitive: true,
    sortOrder: 11
  }
];

export const SEED_BADGES: SeedBadge[] = [
  {
    id: 'badge_first_win',
    code: 'FIRST_WIN',
    nameAr: 'الانتصار الأول',
    nameEn: 'First Victory',
    descriptionAr: 'فز بأول مباراة لك في تحدّي العقول',
    descriptionEn: 'Win your very first match in Mind Challenge',
    icon: 'emoji_events',
    tier: 'BRONZE'
  },
  {
    id: 'badge_streak_3',
    code: 'STREAK_3',
    nameAr: 'سلسلة مشتعلة',
    nameEn: 'Hot Streak',
    descriptionAr: 'حقق 3 انتصارات متتالية',
    descriptionEn: 'Win 3 matches in a row',
    icon: 'whatshot',
    tier: 'BRONZE'
  },
  {
    id: 'badge_streak_5',
    code: 'STREAK_5',
    nameAr: 'عقل لا يُقهر',
    nameEn: 'Unbeatable Mind',
    descriptionAr: 'حقق 5 انتصارات متتالية',
    descriptionEn: 'Win 5 matches in a row',
    icon: 'bolt',
    tier: 'SILVER'
  },
  {
    id: 'badge_clutch_tb',
    code: 'CLUTCH_TIEBREAKER',
    nameAr: 'بطل كسر التعادل',
    nameEn: 'Tie-Breaker Champion',
    descriptionAr: 'افز بمباراة عبر جولة كسر التعادل الحاسمة',
    descriptionEn: 'Win a match in a sudden-death tie-breaker',
    icon: 'military_tech',
    tier: 'SILVER'
  },
  {
    id: 'badge_genius_slayer',
    code: 'GENIUS_SLAYER',
    nameAr: 'قاهر المستوى الصعب جداً',
    nameEn: 'Very Hard Conqueror',
    descriptionAr: 'فز بمباراة في مستوى صعب جداً',
    descriptionEn: 'Win a match on Very Hard difficulty',
    icon: 'auto_awesome',
    tier: 'GOLD'
  },
  {
    id: 'badge_veteran_10',
    code: 'VETERAN_10',
    nameAr: 'منافس محترف',
    nameEn: 'Seasoned Competitor',
    descriptionAr: 'حقق 10 انتصارات إجمالية',
    descriptionEn: 'Achieve 10 total victories',
    icon: 'workspace_premium',
    tier: 'SILVER'
  },
  {
    id: 'badge_level_10',
    code: 'LEVEL_10',
    nameAr: 'المفكر الصاعد',
    nameEn: 'Rising Thinker',
    descriptionAr: 'الوصول إلى المستوى 10',
    descriptionEn: 'Reach Level 10',
    icon: 'stars',
    tier: 'BRONZE'
  },
  {
    id: 'badge_champion_50',
    code: 'CHAMPION_50',
    nameAr: 'بطل الساحة',
    nameEn: 'Arena Champion',
    descriptionAr: 'حقق 50 انتصاراً إجمالياً',
    descriptionEn: 'Achieve 50 total victories',
    icon: 'diamond',
    tier: 'GOLD'
  },
  {
    id: 'badge_unstoppable_10',
    code: 'UNSTOPPABLE_10',
    nameAr: 'إعصار العقول',
    nameEn: 'Unstoppable Force',
    descriptionAr: 'حقق 10 انتصارات متتالية بدون هزيمة',
    descriptionEn: 'Win 10 consecutive matches undefeated',
    icon: 'flare',
    tier: 'PLATINUM'
  },
  {
    id: 'badge_level_50',
    code: 'LEVEL_50',
    nameAr: 'حكيم العقول',
    nameEn: 'Mind Sage',
    descriptionAr: 'الوصول إلى المستوى 50',
    descriptionEn: 'Reach Level 50',
    icon: 'psychology_alt',
    tier: 'PLATINUM'
  },
  {
    id: 'badge_legend_100',
    code: 'LEGEND_100',
    nameAr: 'أسطورة العقول',
    nameEn: 'Mind Legend',
    descriptionAr: 'الوصول إلى المستوى الأقصى 100',
    descriptionEn: 'Reach the maximum Level 100',
    icon: 'crown',
    tier: 'LEGEND'
  }
];

export const DEFAULT_GAME_SETTINGS: Record<string, string> = {
  appNameAr: 'تحدّي العقول',
  appNameEn: 'Mind Challenge',
  defaultRoundsPerPlayer: '5',
  defaultTimeLimitSeconds: '25',
  minTimeLimitSeconds: '10',
  maxTimeLimitSeconds: '90',
  disconnectGraceSeconds: '45',
  xpMultiplier: '1',
  enableEmbarrassingGlobally: 'true',
  enableVoiceChatGlobally: 'true',
  maintenanceMode: 'false',
  maintenanceMessageAr: 'التطبيق تحت الصيانة التطويرية حالياً — نعود خلال دقائق.',
  maintenanceMessageEn: 'App is under maintenance — we will be right back.',
  liveAnnouncementAr: '',
  liveAnnouncementEn: '',
  forceUpdate: 'false',
  appMinVersionCode: '3',
  appLatestVersionName: '2.0.0',
  appUpdateUrl: '',
  appUpdateMessageAr: 'يتوفر إصدار جديد أكثر أماناً وسرعة من تحدّي العقول — يرجى التحديث للمتابعة.',
  appUpdateMessageEn: 'A new, faster and more secure version of Mind Challenge is required to continue.'
};
