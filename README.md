# تحدّي العقول (Mind Challenge) — لعبة الأسئلة والتحديات الاجتماعية للأندرويد

مشروع متكامل يتكوّن من:
1. **`android-app/`**: تطبيق أندرويد أصلي بالكامل (Kotlin + Jetpack Compose + Material 3)، يدعم العربية RTL والإنجليزية LTR، الوضع الليلي والنهاري، تسجيل الدخول بحساب Google، غرف اللعب الشبيهة بـ Ludo King، الدردشة الكتابية، **الدردشة الصوتية المباشرة بـ WebRTC**، الإشعارات الفورية (FCM)، والمؤثرات الصوتية المدمجة. يدعم من `Android 6.0 (API 23)` حتى `Android 15 (API 35)`.
2. **`backend/`**: خادم مرجعي (Node.js 22 + TypeScript + Fastify + Socket.IO + SQLite WAL) يمنع الغش والتلاعب بالنقاط، يتحقق من الإجابات والوقت على السيرفر، يطبق جولات **كسر التعادل الإجبارية (لا تعادل نهائياً)**، ويدير نظام المستويات (1–100) والأوسمة وإشارات WebRTC الصوتية.
3. **`admin-dashboard/`**: لوحة تحكم مدير منفصلة ومحمية بصلاحية `ADMIN` فقط (React + TypeScript + Tailwind CSS) لإدارة المستخدمين والحظر، وبنك الأسئلة، والتصنيفات، ومراقبة الغرف والمباريات الحية، والبلاغات، والإشعارات العامة، وإعدادات اللعبة.
4. **`data/questions/`**: بنك أسئلة مُدقّق ثنائي اللغة (عربي / إنجليزي) يحتوي على **450 سؤالاً فريداً بدون تكرار** موزّعة بالتساوي على **10 أقسام × 3 مستويات صعوبة** (سهل، متوسط، صعب جداً).

---

## التشغيل السريع للسيرفر ولوحة المدير

```bash
# 1. تثبيت وبناء لوحة المدير (تُخدم تلقائياً على /admin/)
cd admin-dashboard && npm install && npm run build

# 2. إعداد متغيرات البيئة وتشغيل السيرفر
cd ../backend
cp .env.example .env
# عدّل JWT_SECRET و JWT_REFRESH_SECRET و GOOGLE_CLIENT_IDS و ADMIN_EMAILS داخل .env
npm install
npm run build
npm start
```

أو عبر Docker:
```bash
docker compose up -d --build
```

## بناء تطبيق الأندرويد (Release APK & AAB)

```bash
cd android-app
# ضع GOOGLE_WEB_CLIENT_ID و SERVER_URL في local.properties
# وضع ملف google-services.json من Firebase Console داخل android-app/app/ لتفعيل FCM
gradle assembleRelease bundleRelease
```

مخرجات البناء:
- **APK قابل للتثبيت:** `android-app/app/build/outputs/apk/release/app-release.apk`
- **App Bundle للنشر على Google Play:** `android-app/app/build/outputs/bundle/release/app-release.aab`
