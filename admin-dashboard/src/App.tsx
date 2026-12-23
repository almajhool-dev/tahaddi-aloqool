import React, { useCallback, useEffect, useState } from 'react';
import {
  BarChart3,
  Bell,
  BookOpen,
  Flag,
  FolderKanban,
  LogOut,
  Plus,
  Radio,
  RefreshCw,
  Settings,
  ShieldAlert,
  ShieldCheck,
  Trash2,
  Users
} from 'lucide-react';
import { adminFetch, getStoredToken, setStoredToken } from './api';

type Tab =
  | 'overview'
  | 'users'
  | 'questions'
  | 'categories'
  | 'live'
  | 'reports'
  | 'broadcast'
  | 'settings';

export default function App() {
  const [token, setToken] = useState(getStoredToken());
  const [tokenInput, setTokenInput] = useState('');
  const [googleTokenInput, setGoogleTokenInput] = useState('');
  const [authError, setAuthError] = useState('');
  const [adminUser, setAdminUser] = useState<{ displayName: string; email: string } | null>(null);
  const [activeTab, setActiveTab] = useState<Tab>('overview');
  const [statusMsg, setStatusMsg] = useState('');
  const [errorMsg, setErrorMsg] = useState('');

  // Section data
  const [stats, setStats] = useState<any>(null);
  const [topPlayers, setTopPlayers] = useState<any[]>([]);
  const [users, setUsers] = useState<any[]>([]);
  const [userSearch, setUserSearch] = useState('');
  const [questions, setQuestions] = useState<any[]>([]);
  const [qFilterCat, setQFilterCat] = useState('');
  const [qFilterDiff, setQFilterDiff] = useState('');
  const [categories, setCategories] = useState<any[]>([]);
  const [liveRooms, setLiveRooms] = useState<any[]>([]);
  const [liveMatches, setLiveMatches] = useState<any[]>([]);
  const [reports, setReports] = useState<any[]>([]);
  const [settings, setSettings] = useState<Record<string, string>>({});

  // New Question Form
  const [newQ, setNewQ] = useState({
    categoryId: 'general_culture',
    difficulty: 'medium',
    questionType: 'objective',
    textAr: '',
    textEn: '',
    optAr0: '',
    optAr1: '',
    optAr2: '',
    optAr3: '',
    optEn0: '',
    optEn1: '',
    optEn2: '',
    optEn3: '',
    correctIndex: 0,
    explanationAr: '',
    explanationEn: ''
  });

  // Broadcast Form
  const [broadcast, setBroadcast] = useState({
    titleAr: '',
    titleEn: '',
    bodyAr: '',
    bodyEn: ''
  });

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

  const verifySession = useCallback(async () => {
    if (!token) return;
    try {
      const me = await adminFetch<{ user: { displayName: string; email: string; role: string } }>('/api/auth/me');
      if (me.user.role !== 'ADMIN') {
        throw new Error('هذا الحساب لا يملك صلاحيات المدير (ADMIN).');
      }
      setAdminUser({ displayName: me.user.displayName, email: me.user.email });
      setAuthError('');
    } catch (err) {
      setAuthError((err as Error).message);
      setAdminUser(null);
      setStoredToken('');
      setToken('');
    }
  }, [token]);

  useEffect(() => {
    void verifySession();
  }, [verifySession]);

  const loadTabData = useCallback(async () => {
    if (!adminUser) return;
    try {
      if (activeTab === 'overview') {
        const res = await adminFetch('/api/admin/stats');
        setStats(res.stats);
        setTopPlayers(res.topPlayers || []);
      } else if (activeTab === 'users') {
        const res = await adminFetch(`/api/admin/users?q=${encodeURIComponent(userSearch)}`);
        setUsers(res.users || []);
      } else if (activeTab === 'questions') {
        const qs = new URLSearchParams();
        if (qFilterCat) qs.set('categoryId', qFilterCat);
        if (qFilterDiff) qs.set('difficulty', qFilterDiff);
        const [qRes, cRes] = await Promise.all([
          adminFetch(`/api/admin/questions?${qs.toString()}`),
          adminFetch('/api/admin/categories')
        ]);
        setQuestions(qRes.questions || []);
        setCategories(cRes.categories || []);
      } else if (activeTab === 'categories') {
        const res = await adminFetch('/api/admin/categories');
        setCategories(res.categories || []);
      } else if (activeTab === 'live') {
        const res = await adminFetch('/api/admin/live');
        setLiveRooms(res.rooms || []);
        setLiveMatches(res.liveMatches || []);
      } else if (activeTab === 'reports') {
        const res = await adminFetch('/api/admin/reports');
        setReports(res.reports || []);
      } else if (activeTab === 'settings') {
        const res = await adminFetch('/api/admin/settings');
        const map: Record<string, string> = {};
        for (const row of res.settings || []) map[row.key] = row.value;
        setSettings(map);
      }
    } catch (err) {
      flash((err as Error).message, true);
    }
  }, [adminUser, activeTab, userSearch, qFilterCat, qFilterDiff]);

  useEffect(() => {
    void loadTabData();
  }, [loadTabData]);

  const handleDirectTokenLogin = (e: React.FormEvent) => {
    e.preventDefault();
    if (!tokenInput.trim()) return;
    setStoredToken(tokenInput.trim());
    setToken(tokenInput.trim());
  };

  const handleGoogleIdTokenLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!googleTokenInput.trim()) return;
    try {
      const res = await fetch('/api/auth/google', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ idToken: googleTokenInput.trim() })
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.message || data.error || 'فشل تسجيل الدخول');
      if (data.user?.role !== 'ADMIN') throw new Error('الحساب لا يملك صلاحية المدير.');
      setStoredToken(data.accessToken);
      setToken(data.accessToken);
    } catch (err) {
      setAuthError((err as Error).message);
    }
  };

  const handleLogout = () => {
    setStoredToken('');
    setToken('');
    setAdminUser(null);
  };

  if (!adminUser) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-gradient-to-br from-slate-950 via-indigo-950 to-slate-950 p-4">
        <div className="w-full max-w-md bg-slate-900/90 border border-indigo-500/30 rounded-2xl p-8 shadow-2xl">
          <div className="flex items-center gap-3 mb-6">
            <div className="w-12 h-12 rounded-xl bg-amber-500/20 border border-amber-400/40 flex items-center justify-center text-amber-400">
              <ShieldCheck className="w-7 h-7" />
            </div>
            <div>
              <h1 className="text-2xl font-extrabold text-white">تحدّي العقول</h1>
              <p className="text-sm text-slate-400">لوحة تحكم المدير (مقيدة بصلاحية ADMIN)</p>
            </div>
          </div>

          {authError && (
            <div className="mb-4 p-3 rounded-xl bg-red-500/15 border border-red-500/40 text-red-200 text-sm">
              {authError}
            </div>
          )}

          <form onSubmit={handleGoogleIdTokenLogin} className="space-y-3 mb-6">
            <label className="block text-sm font-semibold text-slate-300">تسجيل الدخول برمز Google ID Token</label>
            <input
              type="password"
              value={googleTokenInput}
              onChange={(e) => setGoogleTokenInput(e.target.value)}
              placeholder="Google ID Token لحساب المدير..."
              className="w-full rounded-xl bg-slate-950 border border-slate-700 px-4 py-2.5 text-sm text-white focus:outline-none focus:border-amber-400"
            />
            <button
              type="submit"
              className="w-full py-2.5 rounded-xl bg-amber-500 hover:bg-amber-400 text-slate-950 font-bold transition cursor-pointer"
            >
              دخول عبر Google Auth
            </button>
          </form>

          <div className="border-t border-slate-800 pt-5">
            <form onSubmit={handleDirectTokenLogin} className="space-y-3">
              <label className="block text-xs font-semibold text-slate-400">أو باستخدام Admin Bearer Access Token</label>
              <input
                type="password"
                value={tokenInput}
                onChange={(e) => setTokenInput(e.target.value)}
                placeholder="eyJhbGciOi..."
                className="w-full rounded-xl bg-slate-950 border border-slate-800 px-4 py-2 text-xs text-white focus:outline-none focus:border-indigo-400"
              />
              <button
                type="submit"
                className="w-full py-2 rounded-xl bg-indigo-600 hover:bg-indigo-500 text-white font-semibold text-sm transition cursor-pointer"
              >
                دخول بالرمز المباشر
              </button>
            </form>
          </div>
        </div>
      </div>
    );
  }

  const navItems: Array<{ id: Tab; label: string; icon: React.ReactNode }> = [
    { id: 'overview', label: 'الإحصائيات العامة', icon: <BarChart3 className="w-5 h-5" /> },
    { id: 'users', label: 'إدارة المستخدمين', icon: <Users className="w-5 h-5" /> },
    { id: 'questions', label: 'بنك الأسئلة', icon: <BookOpen className="w-5 h-5" /> },
    { id: 'categories', label: 'التصنيفات', icon: <FolderKanban className="w-5 h-5" /> },
    { id: 'live', label: 'الغرف والمباريات الحية', icon: <Radio className="w-5 h-5" /> },
    { id: 'reports', label: 'البلاغات', icon: <Flag className="w-5 h-5" /> },
    { id: 'broadcast', label: 'إشعار عام', icon: <Bell className="w-5 h-5" /> },
    { id: 'settings', label: 'إعدادات اللعبة', icon: <Settings className="w-5 h-5" /> }
  ];

  const handleToggleBan = async (user: any) => {
    const isBanned = user.is_banned !== 1;
    const reason = isBanned ? window.prompt('سبب الحظر:', 'مخالفة قواعد اللعبة') || 'مخالفة القواعد' : '';
    try {
      await adminFetch(`/api/admin/users/${user.id}/ban`, {
        method: 'PATCH',
        body: JSON.stringify({ isBanned, reason })
      });
      flash(isBanned ? 'تم حظر الحساب بنجاح' : 'تم فك الحظر عن الحساب');
      void loadTabData();
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const handleCreateQuestion = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const body: Record<string, unknown> = {
        categoryId: newQ.categoryId,
        difficulty: newQ.difficulty,
        questionType: newQ.questionType,
        textAr: newQ.textAr,
        textEn: newQ.textEn,
        explanationAr: newQ.explanationAr,
        explanationEn: newQ.explanationEn
      };
      if (newQ.questionType === 'objective') {
        body.optionsAr = [newQ.optAr0, newQ.optAr1, newQ.optAr2, newQ.optAr3];
        body.optionsEn = [newQ.optEn0, newQ.optEn1, newQ.optEn2, newQ.optEn3];
        body.correctIndex = Number(newQ.correctIndex);
      }
      await adminFetch('/api/admin/questions', { method: 'POST', body: JSON.stringify(body) });
      flash('تمت إضافة السؤال إلى قاعدة البيانات بنجاح');
      setNewQ((prev) => ({
        ...prev,
        textAr: '',
        textEn: '',
        optAr0: '',
        optAr1: '',
        optAr2: '',
        optAr3: '',
        optEn0: '',
        optEn1: '',
        optEn2: '',
        optEn3: '',
        explanationAr: '',
        explanationEn: ''
      }));
      void loadTabData();
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const handleDeleteQuestion = async (id: string) => {
    if (!window.confirm('هل تريد حذف هذا السؤال نهائياً؟')) return;
    try {
      await adminFetch(`/api/admin/questions/${id}`, { method: 'DELETE' });
      flash('تم حذف السؤال');
      void loadTabData();
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const handleToggleCategory = async (cat: any, field: 'isEnabled' | 'isSensitive') => {
    try {
      const value = field === 'isEnabled' ? cat.is_enabled !== 1 : cat.is_sensitive !== 1;
      await adminFetch(`/api/admin/categories/${cat.id}`, {
        method: 'PATCH',
        body: JSON.stringify({ [field]: value })
      });
      flash('تم تحديث التصنيف');
      void loadTabData();
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const handleForceCloseRoom = async (roomId: string) => {
    if (!window.confirm('إغلاق الغرفة وإيقاف أي مباراة جارية فيها؟')) return;
    try {
      await adminFetch(`/api/admin/rooms/${roomId}/close`, { method: 'POST' });
      flash('تم إغلاق الغرفة');
      void loadTabData();
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const handleResolveReport = async (reportId: string, status: 'RESOLVED' | 'DISMISSED') => {
    try {
      await adminFetch(`/api/admin/reports/${reportId}`, {
        method: 'PATCH',
        body: JSON.stringify({ status, adminNotes: 'تمت المعالجة من لوحة المدير' })
      });
      flash('تم تحديث حالة البلاغ');
      void loadTabData();
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const handleSendBroadcast = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const res = await adminFetch<{ sentCount: number }>('/api/admin/notifications/broadcast', {
        method: 'POST',
        body: JSON.stringify(broadcast)
      });
      flash(`تم إرسال الإشعار العام إلى ${res.sentCount} لاعب`);
      setBroadcast({ titleAr: '', titleEn: '', bodyAr: '', bodyEn: '' });
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  const handleSaveSettings = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await adminFetch('/api/admin/settings', { method: 'PATCH', body: JSON.stringify(settings) });
      flash('تم حفظ إعدادات اللعبة بنجاح');
    } catch (err) {
      flash((err as Error).message, true);
    }
  };

  return (
    <div className="min-h-screen flex bg-slate-950 text-slate-100">
      {/* Sidebar */}
      <aside className="w-64 shrink-0 bg-slate-900 border-l border-slate-800 flex flex-col">
        <div className="p-5 border-b border-slate-800">
          <div className="flex items-center gap-2.5">
            <ShieldCheck className="w-7 h-7 text-amber-400" />
            <div>
              <h1 className="font-extrabold text-lg text-white">تحدّي العقول</h1>
              <p className="text-xs text-amber-400">لوحة المدير</p>
            </div>
          </div>
        </div>

        <nav className="flex-1 p-3 space-y-1">
          {navItems.map((item) => (
            <button
              key={item.id}
              onClick={() => setActiveTab(item.id)}
              className={`w-full flex items-center gap-3 px-4 py-2.5 rounded-xl text-sm font-semibold transition cursor-pointer ${
                activeTab === item.id
                  ? 'bg-indigo-600 text-white shadow-lg shadow-indigo-600/20'
                  : 'text-slate-300 hover:bg-slate-800'
              }`}
            >
              {item.icon}
              <span>{item.label}</span>
            </button>
          ))}
        </nav>

        <div className="p-4 border-t border-slate-800">
          <p className="text-xs text-slate-400 truncate mb-2">{adminUser.email}</p>
          <button
            onClick={handleLogout}
            className="w-full flex items-center justify-center gap-2 py-2 rounded-xl bg-slate-800 hover:bg-red-500/20 hover:text-red-300 text-sm font-semibold transition cursor-pointer"
          >
            <LogOut className="w-4 h-4" />
            تسجيل الخروج
          </button>
        </div>
      </aside>

      {/* Main Content */}
      <main className="flex-1 p-6 lg:p-8 overflow-y-auto">
        <div className="flex items-center justify-between mb-6">
          <h2 className="text-2xl font-extrabold text-white">
            {navItems.find((n) => n.id === activeTab)?.label}
          </h2>
          <button
            onClick={() => void loadTabData()}
            className="flex items-center gap-2 px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-sm font-semibold cursor-pointer"
          >
            <RefreshCw className="w-4 h-4" />
            تحديث
          </button>
        </div>

        {statusMsg && (
          <div className="mb-4 p-3.5 rounded-xl bg-emerald-500/15 border border-emerald-500/40 text-emerald-200 text-sm font-semibold">
            {statusMsg}
          </div>
        )}
        {errorMsg && (
          <div className="mb-4 p-3.5 rounded-xl bg-red-500/15 border border-red-500/40 text-red-200 text-sm font-semibold">
            {errorMsg}
          </div>
        )}

        {/* OVERVIEW */}
        {activeTab === 'overview' && stats && (
          <div className="space-y-6">
            <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-5 gap-4">
              {[
                { label: 'إجمالي اللاعبين', val: stats.totalUsers, color: 'text-indigo-400' },
                { label: 'نشطون (24 ساعة)', val: stats.activeUsers24h, color: 'text-emerald-400' },
                { label: 'المباريات الحية الآن', val: stats.liveMatches, color: 'text-amber-400' },
                { label: 'مباريات مكتملة', val: stats.completedMatches, color: 'text-cyan-400' },
                { label: 'الأسئلة الفعالة', val: stats.totalQuestions, color: 'text-purple-400' },
                { label: 'مباريات كسر التعادل', val: stats.tieBreakerMatches, color: 'text-orange-400' },
                { label: 'الغرف المفتوحة', val: stats.openRooms, color: 'text-blue-400' },
                { label: 'بلاغات مفتوحة', val: stats.openReports, color: 'text-rose-400' },
                { label: 'حسابات محظورة', val: stats.bannedUsers, color: 'text-red-400' }
              ].map((card) => (
                <div key={card.label} className="bg-slate-900 border border-slate-800 rounded-2xl p-4">
                  <p className="text-xs text-slate-400 mb-1">{card.label}</p>
                  <p className={`text-3xl font-extrabold ${card.color}`}>{card.val}</p>
                </div>
              ))}
            </div>

            <div className="bg-slate-900 border border-slate-800 rounded-2xl p-5">
              <h3 className="text-lg font-bold mb-4">أفضل 5 لاعبين</h3>
              <table className="w-full text-sm text-right">
                <thead className="text-slate-400 border-b border-slate-800">
                  <tr>
                    <th className="py-2">اللاعب</th>
                    <th className="py-2">اسم المستخدم</th>
                    <th className="py-2">المستوى</th>
                    <th className="py-2">الانتصارات</th>
                    <th className="py-2">التصنيف</th>
                  </tr>
                </thead>
                <tbody>
                  {topPlayers.map((p) => (
                    <tr key={p.id} className="border-b border-slate-800/60">
                      <td className="py-2.5 font-semibold">{p.display_name}</td>
                      <td className="py-2.5 text-slate-400">@{p.username || '—'}</td>
                      <td className="py-2.5 text-amber-400 font-bold">Lv.{p.level}</td>
                      <td className="py-2.5 text-emerald-400">{p.wins}</td>
                      <td className="py-2.5">{p.rank_score}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {/* USERS */}
        {activeTab === 'users' && (
          <div className="space-y-4">
            <input
              type="text"
              value={userSearch}
              onChange={(e) => setUserSearch(e.target.value)}
              placeholder="ابحث بالاسم أو البريد أو اسم المستخدم..."
              className="w-full max-w-md rounded-xl bg-slate-900 border border-slate-700 px-4 py-2.5 text-sm"
            />
            <div className="bg-slate-900 border border-slate-800 rounded-2xl overflow-x-auto">
              <table className="w-full text-sm text-right">
                <thead className="text-slate-400 border-b border-slate-800">
                  <tr>
                    <th className="p-3">الاسم</th>
                    <th className="p-3">البريد</th>
                    <th className="p-3">المستوى</th>
                    <th className="p-3">فوز / خسارة</th>
                    <th className="p-3">الحالة</th>
                    <th className="p-3">إجراء</th>
                  </tr>
                </thead>
                <tbody>
                  {users.map((u) => (
                    <tr key={u.id} className="border-b border-slate-800/60">
                      <td className="p-3 font-semibold">
                        {u.display_name}{' '}
                        <span className="text-xs text-slate-400">@{u.username || '—'}</span>
                      </td>
                      <td className="p-3 text-slate-300">{u.email}</td>
                      <td className="p-3 text-amber-400 font-bold">Lv.{u.level}</td>
                      <td className="p-3">
                        <span className="text-emerald-400">{u.wins}</span> /{' '}
                        <span className="text-rose-400">{u.losses}</span>
                      </td>
                      <td className="p-3">
                        {u.is_banned === 1 ? (
                          <span className="px-2.5 py-1 rounded-full bg-red-500/20 text-red-300 text-xs">محظور</span>
                        ) : (
                          <span className="px-2.5 py-1 rounded-full bg-emerald-500/20 text-emerald-300 text-xs">نشط</span>
                        )}
                      </td>
                      <td className="p-3">
                        <button
                          onClick={() => void handleToggleBan(u)}
                          className={`px-3 py-1.5 rounded-lg text-xs font-bold cursor-pointer ${
                            u.is_banned === 1
                              ? 'bg-emerald-600 hover:bg-emerald-500 text-white'
                              : 'bg-red-600 hover:bg-red-500 text-white'
                          }`}
                        >
                          {u.is_banned === 1 ? 'فك الحظر' : 'حظر الحساب'}
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {/* QUESTIONS */}
        {activeTab === 'questions' && (
          <div className="space-y-6">
            <form onSubmit={handleCreateQuestion} className="bg-slate-900 border border-slate-800 rounded-2xl p-5 space-y-4">
              <h3 className="font-bold text-lg flex items-center gap-2">
                <Plus className="w-5 h-5 text-amber-400" />
                إضافة سؤال جديد
              </h3>
              <div className="grid grid-cols-1 md:grid-cols-3 gap-3">
                <select
                  value={newQ.categoryId}
                  onChange={(e) => setNewQ({ ...newQ, categoryId: e.target.value })}
                  className="rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                >
                  {categories.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.name_ar}
                    </option>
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
                  <option value="objective">اختيار من متعدد (تصحيح آلي)</option>
                  <option value="open">سؤال مفتوح (تقييم بالمعايير)</option>
                </select>
              </div>
              <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                <input
                  required
                  value={newQ.textAr}
                  onChange={(e) => setNewQ({ ...newQ, textAr: e.target.value })}
                  placeholder="نص السؤال بالعربية"
                  className="rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                />
                <input
                  required
                  value={newQ.textEn}
                  onChange={(e) => setNewQ({ ...newQ, textEn: e.target.value })}
                  placeholder="Question text in English"
                  dir="ltr"
                  className="rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                />
              </div>
              {newQ.questionType === 'objective' && (
                <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
                  {[0, 1, 2, 3].map((i) => (
                    <div key={i} className="flex gap-2">
                      <input
                        required
                        value={(newQ as any)[`optAr${i}`]}
                        onChange={(e) => setNewQ({ ...newQ, [`optAr${i}`]: e.target.value })}
                        placeholder={`خيار عربي ${i + 1}`}
                        className="flex-1 rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                      />
                      <input
                        required
                        value={(newQ as any)[`optEn${i}`]}
                        onChange={(e) => setNewQ({ ...newQ, [`optEn${i}`]: e.target.value })}
                        placeholder={`EN Opt ${i + 1}`}
                        dir="ltr"
                        className="flex-1 rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                      />
                    </div>
                  ))}
                  <div className="flex items-center gap-3">
                    <label className="text-sm text-slate-300">رقم الإجابة الصحيحة:</label>
                    <select
                      value={newQ.correctIndex}
                      onChange={(e) => setNewQ({ ...newQ, correctIndex: Number(e.target.value) })}
                      className="rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                    >
                      <option value={0}>الخيار 1</option>
                      <option value={1}>الخيار 2</option>
                      <option value={2}>الخيار 3</option>
                      <option value={3}>الخيار 4</option>
                    </select>
                  </div>
                </div>
              )}
              <button
                type="submit"
                className="px-6 py-2.5 rounded-xl bg-amber-500 hover:bg-amber-400 text-slate-950 font-bold text-sm cursor-pointer"
              >
                حفظ السؤال
              </button>
            </form>

            <div className="flex gap-3">
              <select
                value={qFilterCat}
                onChange={(e) => setQFilterCat(e.target.value)}
                className="rounded-xl bg-slate-900 border border-slate-700 px-3 py-2 text-sm"
              >
                <option value="">كل التصنيفات</option>
                {categories.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name_ar}
                  </option>
                ))}
              </select>
              <select
                value={qFilterDiff}
                onChange={(e) => setQFilterDiff(e.target.value)}
                className="rounded-xl bg-slate-900 border border-slate-700 px-3 py-2 text-sm"
              >
                <option value="">كل الصعوبات</option>
                <option value="easy">سهل</option>
                <option value="medium">متوسط</option>
                <option value="very_hard">صعب جداً</option>
              </select>
            </div>

            <div className="space-y-2">
              {questions.map((q) => (
                <div
                  key={q.id}
                  className="bg-slate-900 border border-slate-800 rounded-xl p-4 flex items-start justify-between gap-4"
                >
                  <div>
                    <div className="flex items-center gap-2 mb-1">
                      <span className="text-xs px-2 py-0.5 rounded bg-indigo-500/20 text-indigo-300">{q.categoryId}</span>
                      <span className="text-xs px-2 py-0.5 rounded bg-amber-500/20 text-amber-300">{q.difficulty}</span>
                      <span className="text-xs px-2 py-0.5 rounded bg-slate-800 text-slate-300">{q.questionType}</span>
                    </div>
                    <p className="font-semibold text-white">{q.textAr}</p>
                    <p className="text-xs text-slate-400 mt-0.5" dir="ltr">
                      {q.textEn}
                    </p>
                  </div>
                  <button
                    onClick={() => void handleDeleteQuestion(q.id)}
                    className="p-2 rounded-lg text-rose-400 hover:bg-rose-500/15 cursor-pointer"
                    title="حذف السؤال"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              ))}
            </div>
          </div>
        )}

        {/* CATEGORIES */}
        {activeTab === 'categories' && (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {categories.map((cat) => (
              <div key={cat.id} className="bg-slate-900 border border-slate-800 rounded-2xl p-5 flex flex-col gap-3">
                <div className="flex items-center justify-between">
                  <div>
                    <h3 className="font-bold text-lg">{cat.name_ar}</h3>
                    <p className="text-xs text-slate-400">{cat.name_en} — {cat.question_count} سؤال</p>
                  </div>
                  <span
                    className={`px-2.5 py-1 rounded-full text-xs font-bold ${
                      cat.is_enabled === 1 ? 'bg-emerald-500/20 text-emerald-300' : 'bg-slate-800 text-slate-400'
                    }`}
                  >
                    {cat.is_enabled === 1 ? 'مفعّل' : 'معطّل'}
                  </span>
                </div>
                <div className="flex gap-2">
                  <button
                    onClick={() => void handleToggleCategory(cat, 'isEnabled')}
                    className="px-3 py-1.5 rounded-lg bg-indigo-600 hover:bg-indigo-500 text-xs font-bold cursor-pointer"
                  >
                    {cat.is_enabled === 1 ? 'تعطيل القسم' : 'تفعيل القسم'}
                  </button>
                  <button
                    onClick={() => void handleToggleCategory(cat, 'isSensitive')}
                    className="px-3 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-bold cursor-pointer"
                  >
                    {cat.is_sensitive === 1 ? 'تصنيف محرج (إلغاء)' : 'تعيين كقسم محرج'}
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}

        {/* LIVE ROOMS & MATCHES */}
        {activeTab === 'live' && (
          <div className="space-y-6">
            <div className="bg-slate-900 border border-slate-800 rounded-2xl p-5">
              <h3 className="font-bold text-lg mb-3">الغرف النشطة ({liveRooms.length})</h3>
              {liveRooms.length === 0 ? (
                <p className="text-sm text-slate-400">لا توجد غرف نشطة حالياً.</p>
              ) : (
                <div className="space-y-3">
                  {liveRooms.map((r) => (
                    <div key={r.id} className="flex items-center justify-between p-4 rounded-xl bg-slate-950 border border-slate-800">
                      <div>
                        <p className="font-bold">
                          {r.name} <span className="text-amber-400 text-xs">({r.code})</span>
                        </p>
                        <p className="text-xs text-slate-400">
                          {r.visibility} • الحالة: {r.status} • اللاعبون: {r.members.length}/{r.maxPlayers}
                        </p>
                      </div>
                      <button
                        onClick={() => void handleForceCloseRoom(r.id)}
                        className="px-3 py-1.5 rounded-lg bg-red-600 hover:bg-red-500 text-xs font-bold cursor-pointer"
                      >
                        إغلاق قسري
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </div>

            <div className="bg-slate-900 border border-slate-800 rounded-2xl p-5">
              <h3 className="font-bold text-lg mb-3">المباريات الجارية ({liveMatches.length})</h3>
              {liveMatches.length === 0 ? (
                <p className="text-sm text-slate-400">لا توجد مباريات جارية الآن.</p>
              ) : (
                <div className="space-y-3">
                  {liveMatches.map((m) => (
                    <div key={m.matchId} className="p-4 rounded-xl bg-slate-950 border border-slate-800">
                      <p className="font-bold text-amber-400">
                        {m.categoryId} ({m.difficulty}) — الجولة {m.roundNumber}
                      </p>
                      <p className="text-xs text-slate-300 mt-1">
                        {m.players.map((p: any) => `${p.displayName}: ${p.score}`).join('  |  ')}
                      </p>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}

        {/* REPORTS */}
        {activeTab === 'reports' && (
          <div className="space-y-3">
            {reports.length === 0 ? (
              <p className="text-slate-400">لا توجد بلاغات حالياً.</p>
            ) : (
              reports.map((rep) => (
                <div key={rep.id} className="bg-slate-900 border border-slate-800 rounded-2xl p-4 flex items-center justify-between gap-4">
                  <div>
                    <div className="flex items-center gap-2 mb-1">
                      <ShieldAlert className="w-4 h-4 text-rose-400" />
                      <span className="text-xs px-2 py-0.5 rounded bg-rose-500/20 text-rose-300">{rep.target_type}</span>
                      <span className="text-xs text-slate-400">الحالة: {rep.status}</span>
                    </div>
                    <p className="font-semibold">{rep.reason}</p>
                    <p className="text-xs text-slate-400">{rep.details}</p>
                  </div>
                  <div className="flex gap-2">
                    <button
                      onClick={() => void handleResolveReport(rep.id, 'RESOLVED')}
                      className="px-3 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-500 text-xs font-bold cursor-pointer"
                    >
                      تمت المعالجة
                    </button>
                    <button
                      onClick={() => void handleResolveReport(rep.id, 'DISMISSED')}
                      className="px-3 py-1.5 rounded-lg bg-slate-700 hover:bg-slate-600 text-xs font-bold cursor-pointer"
                    >
                      رفض
                    </button>
                  </div>
                </div>
              ))
            )}
          </div>
        )}

        {/* BROADCAST */}
        {activeTab === 'broadcast' && (
          <form onSubmit={handleSendBroadcast} className="max-w-2xl bg-slate-900 border border-slate-800 rounded-2xl p-6 space-y-4">
            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              <input
                required
                value={broadcast.titleAr}
                onChange={(e) => setBroadcast({ ...broadcast, titleAr: e.target.value })}
                placeholder="عنوان الإشعار (عربي)"
                className="rounded-xl bg-slate-950 border border-slate-700 px-3 py-2.5 text-sm"
              />
              <input
                required
                value={broadcast.titleEn}
                onChange={(e) => setBroadcast({ ...broadcast, titleEn: e.target.value })}
                placeholder="Notification Title (EN)"
                dir="ltr"
                className="rounded-xl bg-slate-950 border border-slate-700 px-3 py-2.5 text-sm"
              />
            </div>
            <textarea
              required
              rows={3}
              value={broadcast.bodyAr}
              onChange={(e) => setBroadcast({ ...broadcast, bodyAr: e.target.value })}
              placeholder="نص الإشعار بالعربية..."
              className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2.5 text-sm"
            />
            <textarea
              required
              rows={3}
              value={broadcast.bodyEn}
              onChange={(e) => setBroadcast({ ...broadcast, bodyEn: e.target.value })}
              placeholder="Notification body in English..."
              dir="ltr"
              className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2.5 text-sm"
            />
            <button
              type="submit"
              className="px-6 py-2.5 rounded-xl bg-amber-500 hover:bg-amber-400 text-slate-950 font-bold text-sm cursor-pointer"
            >
              إرسال إشعار فوري لجميع اللاعبين
            </button>
          </form>
        )}

        {/* SETTINGS & FORCE UPDATE REMOTE CONTROL */}
        {activeTab === 'settings' && (
          <form onSubmit={handleSaveSettings} className="max-w-3xl space-y-6">
            <div className="bg-slate-900 border border-amber-500/40 rounded-2xl p-6 space-y-4">
              <h3 className="text-lg font-extrabold text-amber-400">التحديث الإجباري داخل التطبيق (Force Update)</h3>
              <p className="text-xs text-slate-400">
                أي تغيير هنا يصل فوراً إلى جميع هواتف اللاعبين المتصلين. عند تفعيل التحديث الإجباري أو رفع الحد الأدنى لرقم الإصدار (appMinVersionCode)، سيظهر للمستخدمين إشعار إجباري بالتحديث داخل التطبيق.
              </p>
              <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                <label className="flex items-center justify-between bg-slate-950 p-3 rounded-xl border border-slate-800">
                  <span className="text-sm font-bold">تفعيل التحديث الإجباري</span>
                  <input
                    type="checkbox"
                    checked={settings.forceUpdate === 'true'}
                    onChange={(e) => setSettings({ ...settings, forceUpdate: e.target.checked ? 'true' : 'false' })}
                    className="w-5 h-5 accent-amber-500"
                  />
                </label>
                <label className="flex items-center justify-between bg-slate-950 p-3 rounded-xl border border-slate-800">
                  <span className="text-sm font-bold text-rose-400">وضع الصيانة الشامل</span>
                  <input
                    type="checkbox"
                    checked={settings.maintenanceMode === 'true'}
                    onChange={(e) => setSettings({ ...settings, maintenanceMode: e.target.checked ? 'true' : 'false' })}
                    className="w-5 h-5 accent-rose-500"
                  />
                </label>
                <div>
                  <label className="block text-xs text-slate-400 mb-1">أقل رقم إصدار مسموح (appMinVersionCode)</label>
                  <input
                    type="number"
                    value={settings.appMinVersionCode || '3'}
                    onChange={(e) => setSettings({ ...settings, appMinVersionCode: e.target.value })}
                    dir="ltr"
                    className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                  />
                </div>
                <div>
                  <label className="block text-xs text-slate-400 mb-1">اسم أحدث إصدار (appLatestVersionName)</label>
                  <input
                    value={settings.appLatestVersionName || '2.0.0'}
                    onChange={(e) => setSettings({ ...settings, appLatestVersionName: e.target.value })}
                    dir="ltr"
                    className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                  />
                </div>
              </div>
              <div>
                <label className="block text-xs text-slate-400 mb-1">رابط تحميل التحديث المباشر (APK أو Google Play)</label>
                <input
                  value={settings.appUpdateUrl || ''}
                  onChange={(e) => setSettings({ ...settings, appUpdateUrl: e.target.value })}
                  placeholder="https://github.com/.../releases/latest/download/Tahaddi-Aloqool.apk"
                  dir="ltr"
                  className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs text-slate-400 mb-1">رسالة التحديث للمستخدمين (عربي)</label>
                <input
                  value={settings.appUpdateMessageAr || ''}
                  onChange={(e) => setSettings({ ...settings, appUpdateMessageAr: e.target.value })}
                  className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs text-slate-400 mb-1">شريط إعلان حيّ أعلى التطبيق (اتركه فارغاً لإخفائه)</label>
                <input
                  value={settings.liveAnnouncementAr || ''}
                  onChange={(e) => setSettings({ ...settings, liveAnnouncementAr: e.target.value })}
                  placeholder="مثال: بطولة الجمعة تبدأ الساعة 9 مساءً بضعف نقاط الخبرة!"
                  className="w-full rounded-xl bg-slate-950 border border-slate-700 px-3 py-2 text-sm"
                />
              </div>
            </div>

            <div className="bg-slate-900 border border-slate-800 rounded-2xl p-6 space-y-3">
              <h3 className="text-base font-bold text-slate-200">كافة إعدادات اللعبة المتقدمة</h3>
              {Object.entries(settings).map(([k, v]) => (
                <div key={k} className="flex items-center justify-between gap-4">
                  <label className="text-xs font-semibold text-slate-400" dir="ltr">
                    {k}
                  </label>
                  <input
                    value={v}
                    onChange={(e) => setSettings({ ...settings, [k]: e.target.value })}
                    dir="ltr"
                    className="w-64 rounded-xl bg-slate-950 border border-slate-700 px-3 py-1.5 text-xs"
                  />
                </div>
              ))}
              <button
                type="submit"
                className="mt-4 px-6 py-3 rounded-xl bg-amber-500 hover:bg-amber-400 text-slate-950 font-extrabold text-sm cursor-pointer"
              >
                حفظ وبث التعديلات فوراً لجميع المستخدمين
              </button>
            </div>
          </form>
        )}
      </main>
    </div>
  );
}
