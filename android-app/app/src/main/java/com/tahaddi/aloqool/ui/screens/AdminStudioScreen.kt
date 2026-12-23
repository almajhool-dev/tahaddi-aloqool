package com.tahaddi.aloqool.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.BuildConfig
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*

/**
 * Full In-App Live Admin Studio — STRICTLY visible & accessible ONLY to pendragonartoriasama@gmail.com
 * (Double-enforced by Firebase Auth + Firestore Security Rules isAdmin()).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminStudioScreen(
    state: UiState,
    vm: GameViewModel,
    onBack: () -> Unit,
    onPickHeroLogo: () -> Unit,
    onPickBackgroundImage: () -> Unit
) {
    if (!state.isAdmin) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    LaunchedEffect(Unit) { vm.loadAdminDashboardData() }

    var selectedTab by remember { mutableIntStateOf(0) }
    val cfg = state.remoteConfig

    // Tab 1: Control & Force Update state
    var maintenanceOn by remember(cfg["maintenanceMode"]) { mutableStateOf(cfg["maintenanceMode"] == "true") }
    var maintenanceMsg by remember(cfg["maintenanceMessageAr"]) { mutableStateOf(cfg["maintenanceMessageAr"] ?: "اللعبة في صيانة سريعة وسنعود خلال دقائق.") }
    var forceUpdateOn by remember(cfg["forceUpdate"]) { mutableStateOf(cfg["forceUpdate"] == "true") }
    var latestVersion by remember(cfg["appLatestVersionName"]) { mutableStateOf(cfg["appLatestVersionName"] ?: BuildConfig.VERSION_NAME) }
    var minVersionCode by remember(cfg["appMinVersionCode"]) { mutableStateOf(cfg["appMinVersionCode"] ?: BuildConfig.VERSION_CODE.toString()) }
    var updateUrl by remember(cfg["appUpdateUrl"]) { mutableStateOf(cfg["appUpdateUrl"] ?: "https://github.com/almajhool-dev/tahaddi-aloqool/releases/latest") }
    var updateMsg by remember(cfg["appUpdateMessageAr"]) { mutableStateOf(cfg["appUpdateMessageAr"] ?: "يتوفر تحديث جديد بمزايا وأمان أقوى — حدّث التطبيق الآن!") }
    var announcementAr by remember(cfg["liveAnnouncementAr"]) { mutableStateOf(cfg["liveAnnouncementAr"].orEmpty()) }
    var appTitleAr by remember(cfg["appTitleAr"]) { mutableStateOf(cfg["appTitleAr"] ?: "تحدّي العقول") }

    // Tab 2: Pro Templates, Animated BG, and Live Section Ordering
    var layoutOrder by remember(state.homeSectionOrder) { mutableStateOf(state.homeSectionOrder) }

    // Tab 3: Broadcast & Question Authoring
    var broadcastTitle by remember { mutableStateOf("") }
    var broadcastBody by remember { mutableStateOf("") }
    var qCat by remember { mutableStateOf("religious_islamic") }
    var qDiff by remember { mutableStateOf("medium") }
    var qText by remember { mutableStateOf("") }
    var qOpt0 by remember { mutableStateOf("") }
    var qOpt1 by remember { mutableStateOf("") }
    var qOpt2 by remember { mutableStateOf("") }
    var qOpt3 by remember { mutableStateOf("") }
    var qCorrect by remember { mutableIntStateOf(0) }
    var qExplain by remember { mutableStateOf("") }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("👑 لوحة تحكم المدير", fontWeight = FontWeight.ExtraBold, color = RoyalGold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = null) }
                },
                actions = {
                    IconButton(onClick = { vm.loadAdminDashboardData() }) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = RoyalGold)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("الإغلاق والتحديث", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("القوالب والتصميم", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("اللاعبين والأسئلة", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
            }

            when (selectedTab) {
                0 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Lock / Maintenance Mode
                    item {
                        GameCard3D(accent = if (maintenanceOn) RoyalCrimson else RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text("إغلاق اللعبة عن الجميع (وضع الصيانة)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                    Text(
                                        if (maintenanceOn) "🔒 اللعبة مغلقة حالياً على اللاعبين (أنت فقط تدخل)" else "✅ اللعبة مفتوحة وتعمل للجميع",
                                        fontSize = 12.sp,
                                        color = if (maintenanceOn) RoyalCrimson else RoyalEmerald
                                    )
                                }
                                Switch(checked = maintenanceOn, onCheckedChange = { maintenanceOn = it })
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = maintenanceMsg,
                                onValueChange = { maintenanceMsg = it },
                                label = { Text("رسالة الإغلاق للاعبين") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            GameButton3D(
                                text = if (maintenanceOn) "تأكيد إغلاق اللعبة الآن" else "حفظ وفتح اللعبة للجميع",
                                topColor = if (maintenanceOn) RoyalCrimson else RoyalEmerald,
                                bottomColor = if (maintenanceOn) Color(0xFFB91C1C) else Color(0xFF047857),
                                lipColor = if (maintenanceOn) Color(0xFF7F1D1D) else Color(0xFF064E3B),
                                textColor = Color.White,
                                onClick = {
                                    vm.adminSaveRemoteConfig(
                                        mapOf(
                                            "maintenanceMode" to maintenanceOn.toString(),
                                            "maintenanceMessageAr" to maintenanceMsg,
                                            "maintenanceMessageEn" to maintenanceMsg
                                        ),
                                        if (maintenanceOn) "تم إغلاق اللعبة فوراً عن جميع اللاعبين!" else "تم فتح اللعبة للجميع بنجاح!"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // 2. Force In-App Update Publisher
                    item {
                        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                            Text("🚀 فرض تحديث اللعبة من داخل التطبيق", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = RoyalGold)
                            Text("الإصدار المثبت حالياً: v${BuildConfig.VERSION_NAME} (Code: ${BuildConfig.VERSION_CODE})", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("تفعيل التحديث الإجباري للجميع", fontWeight = FontWeight.Bold)
                                Switch(checked = forceUpdateOn, onCheckedChange = { forceUpdateOn = it })
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = latestVersion,
                                    onValueChange = { latestVersion = it },
                                    label = { Text("رقم الإصدار الجديد") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = minVersionCode,
                                    onValueChange = { minVersionCode = it.filter { c -> c.isDigit() } },
                                    label = { Text("أقل كود إصدار") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = updateUrl,
                                onValueChange = { updateUrl = it },
                                label = { Text("رابط تحميل ملف الـ APK الجديد") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = updateMsg,
                                onValueChange = { updateMsg = it },
                                label = { Text("رسالة التحديث للاعبين") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            GameButton3D(
                                text = "نشر التحديث الإجباري فوراً",
                                icon = Icons.Default.SystemUpdate,
                                onClick = {
                                    vm.adminSaveRemoteConfig(
                                        mapOf(
                                            "forceUpdate" to forceUpdateOn.toString(),
                                            "appLatestVersionName" to latestVersion.trim(),
                                            "appMinVersionCode" to (minVersionCode.toIntOrNull() ?: BuildConfig.VERSION_CODE).toString(),
                                            "appUpdateUrl" to updateUrl.trim(),
                                            "appUpdateMessageAr" to updateMsg.trim(),
                                            "appUpdateMessageEn" to updateMsg.trim()
                                        ),
                                        "تم نشر إعدادات التحديث الإجباري فوراً!"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // 3. App Title & Live Top Announcement
                    item {
                        GameCard3D(accent = RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                            Text("📢 إعلان مباشر واسم اللعبة", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = appTitleAr,
                                onValueChange = { appTitleAr = it },
                                label = { Text("اسم اللعبة بالواجهة") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = announcementAr,
                                onValueChange = { announcementAr = it },
                                label = { Text("شريط إعلان أعلى الصفحة الرئيسية (اتركه فارغاً للإخفاء)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    vm.adminSaveRemoteConfig(
                                        mapOf(
                                            "appTitleAr" to appTitleAr.trim(),
                                            "liveAnnouncementAr" to announcementAr.trim(),
                                            "liveAnnouncementEn" to announcementAr.trim()
                                        )
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("حفظ ونشر للجميع", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                1 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Custom Hero Logo & Custom Background Image Upload (with LIVE visual previews!)
                    item {
                        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                            Text("🖼️ تغيير صور الواجهة والخلفية (فوراً للجميع)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold)
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AppLogo3D(size = 64.dp, customLogoUri = state.customLogoUri)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(64.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                ) {
                                    if (!state.customBgUri.isNullOrBlank()) {
                                        SmartImage(
                                            source = state.customBgUri,
                                            contentDescription = "خلفية اللعبة",
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text("الخلفية الافتراضية", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onPickHeroLogo, enabled = !state.loading, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تغيير الشعار", fontSize = 12.sp)
                                }
                                OutlinedButton(onClick = { vm.adminClearMedia(clearLogo = true) }) {
                                    Text("افتراضي", fontSize = 12.sp)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onPickBackgroundImage, enabled = !state.loading, colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald), modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Wallpaper, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تغيير الخلفية", fontSize = 12.sp)
                                }
                                OutlinedButton(onClick = { vm.adminClearMedia(clearBg = true) }) {
                                    Text("إزالة", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    // 2. Animated Live 3D Background Picker
                    item {
                        val anims = listOf(
                            "ROYAL_AURORA" to "✨ شفق ملكي متحرك",
                            "COSMIC_STARS" to "🌌 نجوم ومجرة متحركة",
                            "GOLDEN_PARTICLES" to "👑 جزيئات ذهبية فاخرة",
                            "CYBER_NEON" to "⚡ شبكة نيون سايبر",
                            "EMERALD_WAVES" to "💎 أمواج زمردية متوهجة",
                            "NONE" to "🧊 خلفية ثابتة بدون حركة"
                        )
                        GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                            Text("🎬 الخلفيات المتحركة 3D (60fps للجميع)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                anims.forEach { (key, label) ->
                                    val active = state.animatedBgStyle == key
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (active) RoyalGold.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(if (active) 2.dp else 1.dp, if (active) RoyalGold else Color.Gray.copy(alpha = 0.3f)),
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            vm.adminSaveRemoteConfig(mapOf("animatedBg" to key), "تم تفعيل الخلفية المتحركة للجميع!")
                                        }
                                    ) {
                                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            if (active) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = RoyalGold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3. 5 Pro UI Design Templates
                    item {
                        val templates = listOf(
                            Triple("ROYAL_3D", "👑 القالب الملكي 3D الفاخر", Color(0xFFF59E0B)),
                            Triple("ESPORTS_PRO", "🔥 قالب حلبة البطولات Esports", Color(0xFFF43F5E)),
                            Triple("CYBER_VIOLET", "⚡ قالب سايبر بنفسجي 3D", Color(0xFFA855F7)),
                            Triple("GOLD_MAJLIS", "🏛️ قالب المجلس الذهبي الزمردي", Color(0xFF10B981)),
                            Triple("ULTRA_CLEAN", "💎 قالب ياقوتي فائق السلاسة", Color(0xFF38BDF8))
                        )
                        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                            Text("🎨 قوالب التصميم الاحترافية القوية", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold)
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                templates.forEach { (key, title, accentColor) ->
                                    val selected = state.activeTemplate == key
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) accentColor.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(if (selected) 2.dp else 1.dp, accentColor.copy(alpha = if (selected) 1f else 0.4f)),
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            vm.adminSaveRemoteConfig(mapOf("uiTemplate" to key), "تم تطبيق القالب الجديد على جميع المستخدمين!")
                                        }
                                    ) {
                                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(accentColor))
                                            Spacer(Modifier.width(10.dp))
                                            Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                            if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = accentColor)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. Live Home Screen Layout Order Editor
                    item {
                        val sectionLabels = mapOf(
                            "ANNOUNCEMENT" to "📢 شريط الإعلانات الحية",
                            "PROFILE" to "👤 بطاقة اللاعب والمستوى",
                            "ARENA" to "🎮 أزرار الساحة والغرف 3D",
                            "SPECTATE" to "👁 المباريات المتاحة للمشاهدة",
                            "CHALLENGES" to "⚡ تنبيهات التحديات والغرفة النشطة"
                        )
                        GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                            Text("🧩 ترتيب قوالب الصفحة الرئيسية للجميع", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Spacer(Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                layoutOrder.forEachIndexed { idx, key ->
                                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                                        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text("${idx + 1}. ${sectionLabels[key] ?: key}", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                            IconButton(
                                                onClick = {
                                                    if (idx > 0) {
                                                        val m = layoutOrder.toMutableList()
                                                        val tmp = m[idx - 1]; m[idx - 1] = m[idx]; m[idx] = tmp
                                                        layoutOrder = m
                                                    }
                                                },
                                                enabled = idx > 0
                                            ) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = null) }
                                            IconButton(
                                                onClick = {
                                                    if (idx < layoutOrder.lastIndex) {
                                                        val m = layoutOrder.toMutableList()
                                                        val tmp = m[idx + 1]; m[idx + 1] = m[idx]; m[idx] = tmp
                                                        layoutOrder = m
                                                    }
                                                },
                                                enabled = idx < layoutOrder.lastIndex
                                            ) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = null) }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            GameButton3D(
                                text = "حفظ وتطبيق ترتيب القوالب للجميع",
                                onClick = {
                                    vm.adminSaveRemoteConfig(
                                        mapOf("homeLayoutOrder" to layoutOrder.joinToString(",")),
                                        "تم تحديث ترتيب قوالب اللعبة للجميع!"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                2 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Broadcast Notification
                    item {
                        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                            Text("📣 إرسال إشعار فوري لجميع اللاعبين", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = broadcastTitle, onValueChange = { broadcastTitle = it }, label = { Text("عنوان الإشعار") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = broadcastBody, onValueChange = { broadcastBody = it }, label = { Text("نص الإشعار") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    if (broadcastTitle.isNotBlank() && broadcastBody.isNotBlank()) {
                                        vm.adminBroadcast(broadcastTitle, broadcastBody)
                                        broadcastTitle = ""; broadcastBody = ""
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("إرسال للجميع الآن", fontWeight = FontWeight.Bold) }
                        }
                    }

                    // Add Live Question
                    item {
                        GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                            Text("➕ إضافة سؤال حي فوري للبنك (${state.adminQuestions.size} مضاف)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("easy" to "سهل", "medium" to "متوسط", "very_hard" to "صعب جداً").forEach { (d, lbl) ->
                                    FilterChip(selected = qDiff == d, onClick = { qDiff = d }, label = { Text(lbl, fontSize = 11.sp) })
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = qCat, onValueChange = { qCat = it }, label = { Text("معرف القسم (مثلاً religious_islamic أو sports_football)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = qText, onValueChange = { qText = it }, label = { Text("نص السؤال") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = qOpt0, onValueChange = { qOpt0 = it }, label = { Text("الخيار 1 (رقم 0)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = qOpt1, onValueChange = { qOpt1 = it }, label = { Text("الخيار 2 (رقم 1)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = qOpt2, onValueChange = { qOpt2 = it }, label = { Text("الخيار 3 (رقم 2)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = qOpt3, onValueChange = { qOpt3 = it }, label = { Text("الخيار 4 (رقم 3)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("الصحيح:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                (0..3).forEach { i ->
                                    FilterChip(selected = qCorrect == i, onClick = { qCorrect = i }, label = { Text("${i + 1}") })
                                }
                            }
                            OutlinedTextField(value = qExplain, onValueChange = { qExplain = it }, label = { Text("التفسير (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    if (qText.isNotBlank() && qOpt0.isNotBlank() && qOpt1.isNotBlank()) {
                                        vm.adminAddQuestion(qCat.trim(), qDiff, qText, listOf(qOpt0, qOpt1, qOpt2, qOpt3), qCorrect, qExplain)
                                        qText = ""; qOpt0 = ""; qOpt1 = ""; qOpt2 = ""; qOpt3 = ""; qExplain = ""
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("نشر السؤال فوراً", fontWeight = FontWeight.Bold) }
                        }
                    }

                    // Active Rooms Moderation
                    item {
                        Text("🎙 الغرف النشطة حالياً (${state.adminRooms.size})", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold)
                    }
                    items(state.adminRooms, key = { it.id }) { room ->
                        Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${room.name} (${room.code})", fontWeight = FontWeight.Bold)
                                    Text("${room.members.size}/${room.maxPlayers} لاعب • ${room.spectatorIds.size} مشاهد • ${room.status}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { vm.adminCloseRoom(room.id) }) {
                                    Text("إغلاق", color = RoyalCrimson, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Registered Users & Ban/Unban
                    item {
                        Text("👥 اللاعبون المسجلون (${state.adminUsers.size})", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold)
                    }
                    items(state.adminUsers, key = { it.uid }) { u ->
                        Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${u.displayName} (Lv.${u.level})", fontWeight = FontWeight.Bold)
                                    Text("${u.email} • ${u.wins}W/${u.losses}L", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (!u.email.equals("pendragonartoriasama@gmail.com", ignoreCase = true)) {
                                    Button(
                                        onClick = { vm.adminToggleBan(u.uid, !u.isBanned, "مخالفة قوانين اللعبة") },
                                        colors = ButtonDefaults.buttonColors(containerColor = if (u.isBanned) RoyalEmerald else RoyalCrimson),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(if (u.isBanned) "فك حظر" else "حظر", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
