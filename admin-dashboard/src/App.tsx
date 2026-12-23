import React, { useEffect, useState } from 'react';
import {
  BarChart3,
  Bell,
  BookOpen,
  Flag,
  LogOut,
  Plus,
  Radio,
  Settings,
  ShieldAlert,
  ShieldCheck,
  Trash2,
  Users
} from 'lucide-react';
import { onAuthStateChanged, signInWithPopup, signOut, type User } from 'firebase/auth';
import {
  addDoc,
  collection,
  deleteDoc,
  doc,
  limit,
  onSnapshot,
  orderBy,
  query,
  setDoc,
  updateDoc
} from 'firebase/firestore';
import { ADMIN_EMAIL, auth, db, googleProvider } from './firebase';

type Tab = 'overview' | 'users' | 'questions' | 'live' | 'reports' | 'broadcast' | 'settings';

const CATEGORIES = [
  { id: 'general_culture', nameAr: 'عامة وثقافية' },
  { id: 'religious_islamic', nameAr: 'دينية وإسلامية' },
  { id: 'sports_football', nameAr: 'الرياضة وكرة القدم' },
  { id: 'philosophy_deep', nameAr: 'الفلسفة والتفكير' },
  { id: 'psychology', nameAr: 'علم النفس' },
  { id: 'logic_puzzles', nameAr: 'الذكاء والألغاز' },
  { id: 'science_tech', nameAr: 'العلوم والتكنولوجيا' },
  { id: 'history_geo', nameAr: 'التاريخ والجغرافيا' },
  { id: 'personal_life', nameAr: 'الحياة الشخصية' },
  { id: 'open_ended', nameAr: 'أسئلة حرة ومفتوحة' },
  { id: 'embarrassing_debate', nameAr: 'محرجة للنقاش' }
];

const DEFAULT_CONFIG: Record<string, string> = {
  appNameAr: 'تحدّي العقول',
  appNameEn: 'Mind Challenge',
  forceUpdate: 'false',
  appMinVersionCode: '5',
  appLatestVersionName: '3.0.0',
  appUpdateUrl: 'https://github.com/almajhool-dev/tahaddi-aloqool/releases/latest',
  appUpdateMessageAr: 'يتوفر إصدار جديد أكثر أماناً وسرعة من تحدّي العقول — يرجى التحديث الآن.',
  appUpdateMessageEn: 'A new update of Mind Challenge is required to continue.',
  maintenanceMode: 'false',
  maintenanceMessageAr: 'التطبيق في صيانة تطويرية سريعة — نعود خلال دقائق.',
  maintenanceMessageEn: 'App is under quick maintenance — back soon.',
  liveAnnouncementAr: '',
  liveAnnouncementEn: '',
  enableEmbarrassingGlobally: 'true',
  enableVoiceChatGlobally: 'true',
  xpMultiplier: '1'
};

export default function App() {
  const [user, setUser] = useState<User | null>(null);
  const [authReady, setAuthReady] = useState(false);
  const [authError, setAuthError] = useState('');
  const [activeTab, setActiveTab] = useState<Tab>('overview');
  const [statusMsg, setStatusMsg] = useState('');
  const [errorMsg, setErrorMsg] = useState('');

  const [users, setUsers] = useState<any[]>([]);
  const [userSearch, setUserSearch] = useState('');
  const [questions, setQuestions] = useState<any[]>([]);
  const [rooms, setRooms] = useState<any[]>([]);
  const [matches, setMatches] = useState<any[]>([]);
  const [reports, setReports] = useState<any[]>([]);
  const [config, setConfig] = useState<Record<string, string>>(DEFAULT_CONFIG);

  const [newQ, setNewQ] = useState({
    categoryId: 'sports_football',
    difficulty: 'medium',
    questionType: 'objective',
    textAr: '',
    textEn: '',
    optAr0: '',
    optAr1: '',
    optAr2: '',
    optAr3: '',
    correctIndex: 0,
    explanationAr: ''
  });

  const [broadcast, setBroadcast] = useState({ titleAr: '', bodyAr: '', titleEn: '', bodyEn: '' });

  const flash = (msg: string, isErr = false) => {
    if (isErr) {
      setErrorMsg(msg);
      setStatusMsg('');
    } else {
      setStatusMsg(msg);
      setErrorMsg('');
    }
    setTimeout(() => {
      setStatusMsg('');
      setErrorMsg('');
    }, 4500);
  };

  useEffect(() => {
    return onAuthStateChanged(auth, (u) => {
      if (u && u.email?.toLowerCase() !== ADMIN_EMAIL.toLowerCase()) {
        setAuthError(`الحساب (${u.email}) غير مصرح له. الدخول مخصص للمدير (${ADMIN_EMAIL}) فقط.`);
        void signOut(auth);
        setUser(null);
      } else {
        setUser(u);
        setAuthError('');
      }
      setAuthReady(true);
    });
  }, []);

  useEffect(() => {
    if (!user) return;
    const unsubs = [
      onSnapshot(query(collection(db, 'users'), limit(150)), (snap) => {
        setUsers(snap.docs.map((d) => ({ id: d.id, ...d.data() })));
      }),
      onSnapshot(query(collection(db, 'questions'), limit(200)), (snap) => {
        setQuestions(snap.docs.map((d) => ({ id: d.id, ...d.data() })));
      }),
      onSnapshot(query(collection(db, 'rooms'), limit(100)), (snap) => {
        setRooms(snap.docs.map((d) => ({ id: d.id, ...d.data() })));
      }),
      onSnapshot(query(collection(db, 'matches'), limit(100)), (snap) => {
        setMatches(snap.docs.map((d) => ({ id: d.id, ...d.data() })));
      }),
      onSnapshot(query(collection(db, 'reports'), orderBy('createdAt', 'desc'), limit(100)), (snap) => {
        setReports(snap.docs.map((d) => ({ id: d.id, ...d.data() })));
      }, () => {}),
      onSnapshot(doc(db, 'config', 'public'), (snap) => {
        if (snap.exists()) {
          setConfig({ ...DEFAULT_CONFIG, ...(snap.data() as Record<string, string>) });
        }
      })
    ];
    return () => unsubs.forEach((u) => u());
  }, [user]);

  const handleGoogleSignIn = async () => {
    setAuthError('');
    try {
      await signInWithPopup(auth, googleProvider);
    } catch (err) {
      setAuthError((err as Error).message);
    }
  };

  if (!authReady) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-950 text-amber-400 font-bold">
        جاري التحقق من جلسة المدير...
      </div>
    );
  }

  if (!user) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-gradient-to-br from-slate-950 via-indigo-950 to-slate-950 p-4">
        <div className="w-full max-w-md bg-slate-900/95 border border-amber-500/40 rounded-3xl p-8 shadow-2xl text-center">
          <div className="w-16 h-16 mx-auto mb-4 rounded-2xl bg-amber-500/20 border border-amber-400/50 flex items-center justify-center text-amber-400">
            <ShieldCheck className="w-9 h-9" />
          </div>
          <h1 className="text-2xl font-extrabold text-white mb-1">تحدّي العقول</h1>
          <p className="text-sm text-slate-400 mb-6">لوحة تحكم المدير الحية (Firebase Cloud)</p>
          {authError && (
            <div className="mb-4 p-3 rounded-xl bg-red-500/15 border border-red-500/40 text-red-200 text-xs">
              {authError}
            </div>
          )}
          <button
            onClick={() => void handleGoogleSignIn()}
            className="w-full py-3.5 rounded-2xl bg-amber-500 hover:bg-amber-400 text-slate-950 font-extrabold text-base transition cursor-pointer shadow-lg shadow-amber-500/20"
          >
            دخول المدير بحساب Google
          </button>
          <p className="text-xs text-slate-500 mt-4">مقيدة بحساب المدير المعتمد فقط</p>
        </div>
      </div>
    );
  }

  const handleToggleBan = async (u: any) => {
    const nextBanned = !u.isBanned;
    const reason = nextBanned ? window.prompt('سبب الحظر:', 'مخالفة قواعد اللعبة') || 'مخالفة القواعد' : '';
    try {
      await updateDoc(doc(db, 'users', u.id), { isBanned: nextBanned, banReason: reason });
      flash(nextBanned ? 'تم حظر الحساب فوراً' : 'تم فك الحظر عن الحساب');
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const handleAddQuestion = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const payload: Record<string, unknown> = {
        categoryId: newQ.categoryId,
        difficulty: newQ.difficulty,
        questionType: newQ.questionType,
        textAr: newQ.textAr.trim(),
        textEn: (newQ.textEn || newQ.textAr).trim(),
        explanationAr: newQ.explanationAr.trim(),
        explanationEn: newQ.explanationAr.trim(),
        isActive: true,
        createdAt: new Date().toISOString()
      };
      if (newQ.questionType === 'objective') {
        const opts = [newQ.optAr0, newQ.optAr1, newQ.optAr2, newQ.optAr3].map((s) => s.trim());
        payload.optionsAr = opts;
        payload.optionsEn = opts;
        payload.correctIndex = Number(newQ.correctIndex);
      }
      await addDoc(collection(db, 'questions'), payload);
      flash('تمت إضافة السؤال الحيّ إلى Firestore — سيظهر فوراً لكل اللاعبين!');
      setNewQ((p) => ({ ...p, textAr: '', textEn: '', optAr0: '', optAr1: '', optAr2: '', optAr3: '', explanationAr: '' }));
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const handleDeleteQuestion = async (id: string) => {
    if (!window.confirm('حذف هذا السؤال نهائياً؟')) return;
    try {
      await deleteDoc(doc(db, 'questions', id));
      flash('تم حذف السؤال');
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const handleCloseRoom = async (roomId: string) => {
    if (!window.confirm('إغلاق هذه الغرفة فوراً؟')) return;
    try {
      await deleteDoc(doc(db, 'rooms', roomId));
      flash('تم إغلاق الغرفة');
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const handleResolveReport = async (id: string, status: string) => {
    try {
      await updateDoc(doc(db, 'reports', id), { status, updatedAt: new Date().toISOString() });
      flash('تم تحديث حالة البلاغ');
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const handleBroadcast = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const now = new Date().toISOString();
      for (const u of users.filter((x) => !x.isBanned)) {
        await addDoc(collection(db, 'notifications'), {
          userId: u.id,
          type: 'ADMIN_BROADCAST',
          titleAr: broadcast.titleAr,
          titleEn: broadcast.titleEn || broadcast.titleAr,
          bodyAr: broadcast.bodyAr,
          bodyEn: broadcast.bodyEn || broadcast.bodyAr,
          isRead: false,
          createdAt: now
        });
      }
      flash(`تم إرسال الإشعار العام إلى ${users.filter((x) => !x.isBanned).length} لاعب!`);
      setBroadcast({ titleAr: '', bodyAr: '', titleEn: '', bodyEn: '' });
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const handleSaveConfig = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await setDoc(doc(db, 'config', 'public'), { ...config, updatedAt: new Date().toISOString() }, { merge: true });
      flash('تم حفظ وبث الإعدادات والتحديث الإجباري فوراً لجميع الهواتف!');
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const filteredUsers = users.filter((u) => {
    const q = userSearch.trim().toLowerCase();
    if (!q) return true;
    return (
      String(u.displayName || '').toLowerCase().includes(q) ||
      String(u.username || '').toLowerCase().includes(q) ||
      String(u.email || '').toLowerCase().includes(q)
    );
  });

  const navItems: Array<{ id: Tab; label: string; icon: React.ReactNode }> = [
    { id: 'overview', label: 'الإحصائيات الحية', icon: <BarChart3 className="w-5 h-5" /> },
    { id: 'settings', label: 'التحكم والتحديث الإجباري', icon: <Settings className="w-5 h-5" /> },
    { id: 'users', label: 'إدارة المستخدمين', icon: <Users className="w-5 h-5" /> },
    { id: 'questions', label: 'إضافة أسئلة حية', icon: <BookOpen className="w-5 h-5" /> },
    { id: 'live', label: 'الغرف والمباريات', icon: <Radio className="w-5 h-5" /> },
    { id: 'reports', label: 'البلاغات', icon: <Flag className="w-5 h-5" /> },
    { id: 'broadcast', label: 'إشعار عام', icon: <Bell className="w-5 h-5" /> }
  ];

  return (
    <div className="min-h-screen flex flex-col md:flex-row bg-slate-950 text-slate-100">
      <aside className="w-full md:w-64 shrink-0 bg-slate-900 border-b md:border-b-0 md:border-l border-slate-800 flex flex-col">
        <div className="p-5 border-b border-slate-800 flex items-center gap-2.5">
          <ShieldCheck className="w-7 h-7 text-amber-400" />
          <div>
            <h1 className="font-extrabold text-lg text-white">تحدّي العقول</h1>
            <p className="text-xs text-emerald-400">متصل بـ Firebase الحي</p>
          </div>
        </div>
        <nav className="flex-1 p-3 flex md:flex-col gap-1 overflow-x-auto">
          {navItems.map((item) => (
            <button
              key={item.id}
              onClick={() => setActiveTab(item.id)}
              className={`flex items-center gap-2.5 px-4 py-2.5 rounded-xl text-sm font-semibold whitespace-nowrap transition cursor-pointer ${
                activeTab === item.id ? 'bg-amber-500 text-slate-950 font-extrabold' : 'text-slate-300 hover:bg-slate-800'
              }`}
            >
              {item.icon}
              <span>{item.label}</span>
            </button>
          ))}
        </nav>
        <div className="p-4 border-t border-slate-800 hidden md:block">
          <p className="text-xs text-slate-400 truncate mb-2">{user.email}</p>
          <button
            onClick={() => void signOut(auth)}
            className="w-full flex items-center justify-center gap-2 py-2 rounded-xl bg-slate-800 hover:bg-red-500/20 hover:text-red-300 text-sm font-semibold cursor-pointer"
          >
            <LogOut className="w-4 h-4" />
            خروج
          </button>
        </div>
      </aside>

      <main className="flex-1 p-5 lg:p-8 overflow-y-auto">
        <h2 className="text-2xl font-extrabold text-white mb-5">
          {navItems.find((n) => n.id === activeTab)?.label}
        </h2>

        {statusMsg && (
          <div className="mb-4 p-3.5 rounded-xl bg-emerald-500/15 border border-emerald-500/40 text-emerald-200 text-sm font-bold">
            {statusMsg}
          </div>
        )}
        {errorMsg && (
          <div className="mb-4 p-3.5 rounded-xl bg-red-500/15 border border-red-500/40 text-red-200 text-sm font-bold">
            {errorMsg}
          </div>
        )}

        {activeTab === 'overview' && (
          <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-5 gap-4">
            {[
              { label: 'اللاعبون المسجلون', val: users.length, color: 'text-amber-400' },
              { label: 'حسابات محظورة', val: users.filter((u) => u.isBanned).length, color: 'text-rose-400' },
              { label: 'الغرف النشطة', val: rooms.length, color: 'text-emerald-400' },
              { label: 'المباريات المسجلة', val: matches.length, color: 'text-cyan-400' },
              { label: 'الأسئلة الإضافية الحية', val: questions.length, color: 'text-indigo-400' },
              { label: 'بلاغات مفتوحة', val: reports.filter((r) => r.status === 'OPEN').length, color: 'text-orange-400' }
            ].map((c) => (
              <div key={c.label} className="bg-slate-900 border border-slate-800 rounded-2xl p-4">
                <p className="text-xs text-slate-400 mb-1">{c.label}</p>
                <p className={`text-3xl font-extrabold ${c.color}`}>{c.val}</p>
              </div>
            ))}
          </div>
        )}

        {activeTab === 'settings' && (
          <form onSubmit={handleSaveConfig} className="max-w-3xl space-y-5">
            <div className="bg-slate-900 border border-amber-500/40 rounded-2xl p-6 space-y-4">
              <h3 className="text-lg font-extrabold text-amber-400">التحكم الحي والتحديث الإجباري داخل التطبيق</h3>
              <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                <label className="flex items-center justify-between bg-slate-950 p-3.5 rounded-xl border border-slate-800">
                  <span className="text-sm font-bold">تفعيل التحديث الإجباري</span>
                  <input
                    type="checkbox"
                    checked={config.forceUpdate === 'true'}
                    onChange={(e) => setConfig({ ...config, forceUpdate: e.target.checked ? 'true' : 'false' })}
                    className="w-5 h-5 accent-amber-500"
                  />
                </label>
                <label className="flex items-center justify-between bg-slate-950 p-3.5 rounded-xl border border-slate-800">
                  <span className="text-sm font-bold text-rose-400">وضع الصيانة الشامل</span>
                  <input
                    type="checkbox"
                    checked={config.maintenanceMode === 'true'}
                    onChange={(e) => setConfig({ ...config, maintenanceMode: e.target.checked ? 'true' : 'false' })}
                    className="w-5 h-5 accent-rose-500"
                  />
                </label>
                <div>
                  <label className="block text-xs text-slate-400 mb-1">أقل رقم إصدار مسموح (الحالي: 5)</label>
                  <input
                    type="number"
                    value={config.appMinVersionCode || '5'}
                    onChange={(e) => setConfig({ ...config, appMinVersionCode: e.target.value })}
                    dir="ltr"
                    className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs text-slate-400 mb-1">اسم أحدث إصدار</label>
                  <input
                    value={config.appLatestVersionName || '3.0.0'}
                    onChange={(e) => setConfig({ ...config, appLatestVersionName: e.target.value })}
                    dir="ltr"
                    className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                  />
                </div>
              </div>
              <div>
                <label className="block text-xs text-slate-400 mb-1">رابط تحميل التحديث المباشر</label>
                <input
                  value={config.appUpdateUrl || ''}
                  onChange={(e) => setConfig({ ...config, appUpdateUrl: e.target.value })}
                  dir="ltr"
                  className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs text-slate-400 mb-1">رسالة التحديث الإجباري</label>
                <input
                  value={config.appUpdateMessageAr || ''}
                  onChange={(e) => setConfig({ ...config, appUpdateMessageAr: e.target.value })}
                  className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs text-slate-400 mb-1">شريط إعلان حيّ أعلى التطبيق</label>
                <input
                  value={config.liveAnnouncementAr || ''}
                  onChange={(e) => setConfig({ ...config, liveAnnouncementAr: e.target.value })}
                  placeholder="اتركه فارغاً لإخفائه..."
                  className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                />
              </div>
              <button
                type="submit"
                className="px-6 py-3 rounded-xl bg-amber-500 hover:bg-amber-400 text-slate-950 font-extrabold text-sm cursor-pointer"
              >
                حفظ وبث التعديلات فوراً لكل الهواتف
              </button>
            </div>
          </form>
        )}

        {activeTab === 'users' && (
          <div className="space-y-4">
            <input
              value={userSearch}
              onChange={(e) => setUserSearch(e.target.value)}
              placeholder="ابحث بالاسم أو البريد أو اسم المستخدم..."
              className="w-full max-w-md rounded-xl bg-slate-900 border border-slate-700 px-4 py-2.5 text-sm"
            />
            <div className="bg-slate-900 border border-slate-800 rounded-2xl overflow-x-auto">
              <table className="w-full text-sm text-right">
                <thead className="text-slate-400 border-b border-slate-800">
                  <tr>
                    <th className="p-3">اللاعب</th>
                    <th className="p-3">البريد</th>
                    <th className="p-3">المستوى</th>
                    <th className="p-3">فوز/خسارة</th>
                    <th className="p-3">إجراء</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredUsers.map((u) => (
                    <tr key={u.id} className="border-b border-slate-800/60">
                      <td className="p-3 font-bold">
                        {u.displayName} <span className="text-xs text-slate-400">@{u.username || '—'}</span>
                      </td>
                      <td className="p-3 text-slate-300">{u.email}</td>
                      <td className="p-3 text-amber-400 font-bold">Lv.{u.level || 1}</td>
                      <td className="p-3">
                        <span className="text-emerald-400">{u.wins || 0}</span> /{' '}
                        <span className="text-rose-400">{u.losses || 0}</span>
                      </td>
                      <td className="p-3">
                        <button
                          onClick={() => void handleToggleBan(u)}
                          className={`px-3 py-1.5 rounded-lg text-xs font-bold cursor-pointer ${
                            u.isBanned ? 'bg-emerald-600 text-white' : 'bg-red-600 text-white'
                          }`}
                        >
                          {u.isBanned ? 'فك الحظر' : 'حظر'}
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {activeTab === 'questions' && (
          <div className="space-y-6">
            <form onSubmit={handleAddQuestion} className="bg-slate-900 border border-slate-800 rounded-2xl p-5 space-y-3">
              <h3 className="font-bold flex items-center gap-2">
                <Plus className="w-5 h-5 text-amber-400" />
                إضافة سؤال حيّ جديد (يصل فوراً لكل اللاعبين)
              </h3>
              <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
                <select
                  value={newQ.categoryId}
                  onChange={(e) => setNewQ({ ...newQ, categoryId: e.target.value })}
                  className="rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                >
                  {CATEGORIES.map((c) => (
                    <option key={c.id} value={c.id}>{c.nameAr}</option>
                  ))}
                </select>
                <select
                  value={newQ.difficulty}
                  onChange={(e) => setNewQ({ ...newQ, difficulty: e.target.value })}
                  className="rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                >
                  <option value="easy">سهل</option>
                  <option value="medium">متوسط</option>
                  <option value="very_hard">صعب جداً</option>
                </select>
                <select
                  value={newQ.questionType}
                  onChange={(e) => setNewQ({ ...newQ, questionType: e.target.value })}
                  className="rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                >
                  <option value="objective">اختيار من متعدد</option>
                  <option value="open">مفتوح</option>
                </select>
              </div>
              <input
                required
                value={newQ.textAr}
                onChange={(e) => setNewQ({ ...newQ, textAr: e.target.value })}
                placeholder="نص السؤال بالعربية..."
                className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
              />
              {newQ.questionType === 'objective' && (
                <div className="grid grid-cols-1 md:grid-cols-2 gap-2">
                  {[0, 1, 2, 3].map((i) => (
                    <input
                      key={i}
                      required
                      value={(newQ as any)[`optAr${i}`]}
                      onChange={(e) => setNewQ({ ...newQ, [`optAr${i}`]: e.target.value })}
                      placeholder={`الخيار ${i + 1}`}
                      className="rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                    />
                  ))}
                  <select
                    value={newQ.correctIndex}
                    onChange={(e) => setNewQ({ ...newQ, correctIndex: Number(e.target.value) })}
                    className="rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                  >
                    <option value={0}>الصحيح: الخيار 1</option>
                    <option value={1}>الصحيح: الخيار 2</option>
                    <option value={2}>الصحيح: الخيار 3</option>
                    <option value={3}>الصحيح: الخيار 4</option>
                  </select>
                </div>
              )}
              <button type="submit" className="px-6 py-2.5 rounded-xl bg-amber-500 text-slate-950 font-bold text-sm cursor-pointer">
                نشر السؤال الآن
              </button>
            </form>

            <div className="space-y-2">
              {questions.map((q) => (
                <div key={q.id} className="bg-slate-900 border border-slate-800 rounded-xl p-4 flex justify-between items-start gap-3">
                  <div>
                    <span className="text-xs text-amber-400">{q.categoryId} • {q.difficulty}</span>
                    <p className="font-bold">{q.textAr}</p>
                  </div>
                  <button onClick={() => void handleDeleteQuestion(q.id)} className="text-rose-400 p-1.5 cursor-pointer">
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              ))}
            </div>
          </div>
        )}

        {activeTab === 'live' && (
          <div className="space-y-3">
            {rooms.length === 0 ? (
              <p className="text-slate-400">لا توجد غرف نشطة حالياً.</p>
            ) : (
              rooms.map((r) => (
                <div key={r.id} className="bg-slate-900 border border-slate-800 rounded-xl p-4 flex items-center justify-between">
                  <div>
                    <p className="font-bold">{r.name} <span className="text-amber-400 text-xs">({r.code})</span></p>
                    <p className="text-xs text-slate-400">{r.visibility} • الحالة: {r.status}</p>
                  </div>
                  <button onClick={() => void handleCloseRoom(r.id)} className="px-3 py-1.5 rounded-lg bg-red-600 text-xs font-bold cursor-pointer">
                    إغلاق
                  </button>
                </div>
              ))
            )}
          </div>
        )}

        {activeTab === 'reports' && (
          <div className="space-y-3">
            {reports.length === 0 ? (
              <p className="text-slate-400">لا توجد بلاغات.</p>
            ) : (
              reports.map((rep) => (
                <div key={rep.id} className="bg-slate-900 border border-slate-800 rounded-xl p-4 flex items-center justify-between">
                  <div>
                    <div className="flex items-center gap-2">
                      <ShieldAlert className="w-4 h-4 text-rose-400" />
                      <span className="text-xs text-amber-400">{rep.status}</span>
                    </div>
                    <p className="font-bold">{rep.reason}</p>
                    <p className="text-xs text-slate-400">{rep.details}</p>
                  </div>
                  <button onClick={() => void handleResolveReport(rep.id, 'RESOLVED')} className="px-3 py-1.5 rounded-lg bg-emerald-600 text-xs font-bold cursor-pointer">
                    تمت المعالجة
                  </button>
                </div>
              ))
            )}
          </div>
        )}

        {activeTab === 'broadcast' && (
          <form onSubmit={handleBroadcast} className="max-w-xl bg-slate-900 border border-slate-800 rounded-2xl p-6 space-y-4">
            <input
              required
              value={broadcast.titleAr}
              onChange={(e) => setBroadcast({ ...broadcast, titleAr: e.target.value })}
              placeholder="عنوان الإشعار (عربي)"
              className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2.5 text-sm"
            />
            <textarea
              required
              rows={3}
              value={broadcast.bodyAr}
              onChange={(e) => setBroadcast({ ...broadcast, bodyAr: e.target.value })}
              placeholder="نص الإشعار لجميع اللاعبين..."
              className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2.5 text-sm"
            />
            <button type="submit" className="px-6 py-2.5 rounded-xl bg-amber-500 text-slate-950 font-extrabold text-sm cursor-pointer">
              إرسال فوري لكل اللاعبين
            </button>
          </form>
        )}
      </main>
    </div>
  );
}
