package com.tahaddi.aloqool.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import com.tahaddi.aloqool.data.model.AdminUserItem
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlin.random.Random

/**
 * Full In-App Live Admin Studio — STRICTLY restricted to pendragonartoriasama@gmail.com
 * Features:
 * - Total Users Count, Emails, Last IPs, DOB, Warnings, Ban & Permanent Delete
 * - Live User Reports Moderation Queue (Warn / Ban / Delete / Resolve)
 * - 1,000 Modern Templates + iPhone iOS 18 Pro Mode + Per-Section Templates + 8 Fonts + 6 Dynamic Launcher Icons
 * - Custom Hero Logo & Background Gallery Upload + Live Previews + Home Layout Reordering
 * - Instant Maintenance Lock & Live In-App OTA Update Publisher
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
    val design = state.designConfig

    // Tab 0: Control & OTA Update
    var maintenanceOn by remember(cfg["maintenanceMode"]) { mutableStateOf(cfg["maintenanceMode"] == "true") }
    var maintenanceMsg by remember(cfg["maintenanceMessageAr"]) { mutableStateOf(cfg["maintenanceMessageAr"] ?: "اللعبة في صيانة سريعة وسنعود خلال دقائق.") }
    var forceUpdateOn by remember(cfg["forceUpdate"]) { mutableStateOf(cfg["forceUpdate"] == "true") }
    var latestVersion by remember(cfg["appLatestVersionName"]) { mutableStateOf(cfg["appLatestVersionName"] ?: BuildConfig.VERSION_NAME) }
    var minVersionCode by remember(cfg["appMinVersionCode"]) { mutableStateOf(cfg["appMinVersionCode"] ?: BuildConfig.VERSION_CODE.toString()) }
    var updateUrl by remember(cfg["appUpdateUrl"]) { mutableStateOf(cfg["appUpdateUrl"] ?: "https://almajhool-dev.github.io/tahaddi-aloqool/tahaddi-latest.apk") }
    var updateMsg by remember(cfg["appUpdateMessageAr"]) { mutableStateOf(cfg["appUpdateMessageAr"] ?: "يتوفر تحديث جديد بمزايا قوية — حدّث مباشرة من داخل التطبيق!") }
    var announcementAr by remember(cfg["liveAnnouncementAr"]) { mutableStateOf(cfg["liveAnnouncementAr"].orEmpty()) }
    var appTitleAr by remember(cfg["appTitleAr"]) { mutableStateOf(cfg["appTitleAr"] ?: "تحدّي العقول") }

    // Tab 1: 1,000 Templates & Layout Order
    var presetInput by remember(design.templateNumber) { mutableStateOf(design.templateNumber.toString()) }
    var layoutOrder by remember(state.homeSectionOrder) { mutableStateOf(state.homeSectionOrder) }

    // Tab 2: Users & Reports Moderation Dialogs
    var userSearch by remember { mutableStateOf("") }
    var warnTargetUser by remember { mutableStateOf<Pair<String, String>?>(null) }
    var warnReasonInput by remember { mutableStateOf("مخالفة قوانين اللعب النظيف") }
    var deleteTargetUser by remember { mutableStateOf<Pair<String, String>?>(null) }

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
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("👑 استوديو المدير", fontWeight = FontWeight.ExtraBold, color = RoyalGold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = null) } },
                actions = {
                    IconButton(onClick = { vm.loadAdminDashboardData() }) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = RoyalGold)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // Live KPI Overview Strip (Total Users, Active Rooms, Open Reports)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdminKpiChip("👥 اللاعبون", "${state.adminUsers.size}", RoyalGold, Modifier.weight(1f))
                AdminKpiChip("🎙 الغرف", "${state.adminRooms.size}", RoyalEmerald, Modifier.weight(1f))
                val openReps = state.adminReports.count { it.status == "OPEN" }
                AdminKpiChip("🚩 البلاغات", "$openReps", if (openReps > 0) RoyalCrimson else RoyalBlue, Modifier.weight(1f))
            }

            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("التحكم والتحديث", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("الـ 1000 قالب و iOS", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("المستخدمون والبلاغات", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("الغرف والأسئلة", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
            }

            when (selectedTab) {
                0 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        GameCard3D(accent = if (maintenanceOn) RoyalCrimson else RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text("إغلاق اللعبة عن الجميع (وضع الصيانة)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                    Text(
                                        if (maintenanceOn) "🔒 مغلقة حالياً على اللاعبين (أنت تدخل فقط)" else "✅ مفتوحة وتعمل للجميع",
                                        fontSize = 12.sp,
                                        color = if (maintenanceOn) RoyalCrimson else RoyalEmerald
                                    )
                                }
                                Switch(checked = maintenanceOn, onCheckedChange = { maintenanceOn = it })
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = maintenanceMsg, onValueChange = { maintenanceMsg = it }, label = { Text("رسالة الإغلاق للاعبين") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(10.dp))
                            GameButton3D(
                                text = if (maintenanceOn) "تأكيد إغلاق اللعبة الآن" else "حفظ وفتح اللعبة للجميع",
                                topColor = if (maintenanceOn) RoyalCrimson else RoyalEmerald,
                                bottomColor = if (maintenanceOn) Color(0xFFB91C1C) else Color(0xFF047857),
                                lipColor = if (maintenanceOn) Color(0xFF7F1D1D) else Color(0xFF064E3B),
                                textColor = Color.White,
                                onClick = {
                                    vm.adminSaveRemoteConfig(
                                        mapOf("maintenanceMode" to maintenanceOn.toString(), "maintenanceMessageAr" to maintenanceMsg, "maintenanceMessageEn" to maintenanceMsg),
                                        if (maintenanceOn) "تم إغلاق اللعبة فوراً عن جميع اللاعبين!" else "تم فتح اللعبة للجميع!"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    item {
                        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                            Text("🚀 إطلاق تحديث مباشر داخل التطبيق (OTA)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold)
                            Text("الإصدار الحالي: v${BuildConfig.VERSION_NAME} (Code: ${BuildConfig.VERSION_CODE})", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("فرض التحديث المباشر على الجميع", fontWeight = FontWeight.Bold)
                                Switch(checked = forceUpdateOn, onCheckedChange = { forceUpdateOn = it })
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = latestVersion, onValueChange = { latestVersion = it }, label = { Text("الإصدار الجديد") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = minVersionCode, onValueChange = { minVersionCode = it.filter { c -> c.isDigit() } }, label = { Text("أقل كود إصدار") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = updateUrl, onValueChange = { updateUrl = it }, label = { Text("رابط APK المباشر (HTTPS)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = updateMsg, onValueChange = { updateMsg = it }, label = { Text("رسالة التحديث") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(10.dp))
                            GameButton3D(
                                text = "نشر التحديث المباشر الآن",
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
                                        "تم نشر التحديث المباشر لجميع اللاعبين!"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    item {
                        GameCard3D(accent = RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                            Text("✏️ تغيير اسم اللعبة وشريط الإعلان الحي", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = appTitleAr, onValueChange = { appTitleAr = it }, label = { Text("اسم التطبيق (يظهر فوراً للجميع)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = announcementAr, onValueChange = { announcementAr = it }, label = { Text("شريط الإعلان أعلى الشاشة (فارغ للإخفاء)") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    vm.adminSaveRemoteConfig(
                                        mapOf("appTitleAr" to appTitleAr.trim(), "liveAnnouncementAr" to announcementAr.trim(), "liveAnnouncementEn" to announcementAr.trim()),
                                        "تم تحديث اسم اللعبة والإعلان فوراً للجميع!"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("حفظ ونشر فوراً", fontWeight = FontWeight.Bold) }
                        }
                    }
                }

                1 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1-Tap iPhone iOS 18 Pro Mode + 1,000 Curated Modern Templates Picker!
                    item {
                        GameCard3D(accent = IosBlue, modifier = Modifier.fillMaxWidth()) {
                            Text("🍎 نظام الآيفون iOS 18 Pro + مكتبة الـ 1,000 قالب حديث", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold)
                            Spacer(Modifier.height(8.dp))
                            GameButton3D(
                                text = if (design.isIosMode) "✅ وضع الآيفون iOS 18 مفعّل الآن" else "🍎 تفعيل نظام الآيفون (iOS 18) بضغطة واحدة",
                                topColor = IosBlue,
                                bottomColor = Color(0xFF0051B3),
                                lipColor = Color(0xFF00387A),
                                textColor = Color.White,
                                onClick = { vm.adminApplyPresetNumber(1) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(12.dp))
                            Text("اختر أي قالب حديث من #1 إلى #1000 (ينعكس فوراً على كل اللعبة):", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = presetInput,
                                    onValueChange = { presetInput = it.filter { c -> c.isDigit() }.take(4) },
                                    label = { Text("رقم القالب (1-1000)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(onClick = {
                                    val n = (presetInput.toIntOrNull() ?: 1).coerceIn(1, 1000)
                                    presetInput = n.toString()
                                    vm.adminApplyPresetNumber(n)
                                }) { Text("تطبيق") }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        val next = (design.templateNumber - 1).coerceAtLeast(1)
                                        presetInput = next.toString()
                                        vm.adminApplyPresetNumber(next)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("◀ السابق", fontSize = 11.sp) }
                                Button(
                                    onClick = {
                                        val rnd = Random.nextInt(1, 1001)
                                        presetInput = rnd.toString()
                                        vm.adminApplyPresetNumber(rnd)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalPurple),
                                    modifier = Modifier.weight(1.3f)
                                ) { Text("🎲 عشوائي", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = {
                                        val next = (design.templateNumber + 1).coerceAtMost(1000)
                                        presetInput = next.toString()
                                        vm.adminApplyPresetNumber(next)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("التالي ▶", fontSize = 11.sp) }
                            }
                        }
                    }

                    // Dynamic Home Screen Launcher Icons + Custom Logo & Background Gallery Upload
                    item {
                        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                            Text("🖼️ الشعار، الخلفية، وتغيير أيقونة التطبيق على الهاتف", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold)
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                AppLogo3D(size = 60.dp, customLogoUri = state.customLogoUri)
                                Box(Modifier.weight(1f).height(60.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface)) {
                                    if (!state.customBgUri.isNullOrBlank()) {
                                        SmartImage(source = state.customBgUri, contentDescription = null, modifier = Modifier.fillMaxSize())
                                    } else {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text("الخلفية الافتراضية", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onPickHeroLogo, enabled = !state.loading, modifier = Modifier.weight(1f)) { Text("تغيير الشعار", fontSize = 12.sp) }
                                OutlinedButton(onClick = { vm.adminClearMedia(clearLogo = true) }) { Text("افتراضي", fontSize = 11.sp) }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onPickBackgroundImage, enabled = !state.loading, colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald), modifier = Modifier.weight(1f)) { Text("تغيير الخلفية", fontSize = 12.sp) }
                                OutlinedButton(onClick = { vm.adminClearMedia(clearBg = true) }) { Text("إزالة", fontSize = 11.sp) }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("📱 أيقونة التطبيق على شاشة الهاتف:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(DesignStudioCatalog.launcherIcons) { (key, label, _) ->
                                    FilterChip(
                                        selected = design.launcherIcon == key,
                                        onClick = { vm.adminSaveRemoteConfig(mapOf("launcherIcon" to key), "تم تغيير أيقونة التطبيق على شاشة الهاتف!") },
                                        label = { Text(label, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                    }

                    // Per-Part Modular Selectors (Colors, Fonts, Questions, Profile, Rooms, Backgrounds)
                    item {
                        ModularChipSelectorCard(
                            title = "🎨 لوحات الألوان الحديثة (12 لوحة)",
                            options = DesignStudioCatalog.palettes.map { it.first to it.second },
                            selectedKey = design.paletteKey,
                            onSelect = { key -> vm.adminSaveRemoteConfig(mapOf("uiTemplate" to key, "iosMode" to (key == "IOS_IPHONE").toString())) }
                        )
                    }
                    item {
                        ModularChipSelectorCard(
                            title = "🔤 خطوط التطبيق الحديثة (8 خطوط)",
                            options = DesignStudioCatalog.fontStyles,
                            selectedKey = design.fontStyle,
                            onSelect = { key -> vm.adminSaveRemoteConfig(mapOf("fontStyle" to key)) }
                        )
                    }
                    item {
                        ModularChipSelectorCard(
                            title = "❓ قوالب بطاقات الأسئلة (10 قوالب)",
                            options = DesignStudioCatalog.questionStyles,
                            selectedKey = design.questionStyle,
                            onSelect = { key -> vm.adminSaveRemoteConfig(mapOf("questionTemplate" to key)) }
                        )
                    }
                    item {
                        ModularChipSelectorCard(
                            title = "👤 قوالب الملف الشخصي (8 قوالب)",
                            options = DesignStudioCatalog.profileStyles,
                            selectedKey = design.profileStyle,
                            onSelect = { key -> vm.adminSaveRemoteConfig(mapOf("profileTemplate" to key)) }
                        )
                    }
                    item {
                        ModularChipSelectorCard(
                            title = "🎙️ قوالب الغرف (8 قوالب)",
                            options = DesignStudioCatalog.roomStyles,
                            selectedKey = design.roomStyle,
                            onSelect = { key -> vm.adminSaveRemoteConfig(mapOf("roomTemplate" to key)) }
                        )
                    }
                    item {
                        ModularChipSelectorCard(
                            title = "🎬 الخلفيات المتحركة (10 خلفيات)",
                            options = DesignStudioCatalog.animatedBgs,
                            selectedKey = design.animatedBg,
                            onSelect = { key -> vm.adminSaveRemoteConfig(mapOf("animatedBg" to key)) }
                        )
                    }

                    // Live Home Layout Reorderer
                    item {
                        val sectionLabels = mapOf(
                            "ANNOUNCEMENT" to "📢 شريط الإعلانات",
                            "PROFILE" to "👤 بطاقة اللاعب والمستوى",
                            "ARENA" to "🎮 أزرار الساحة والغرف",
                            "SPECTATE" to "👁 المباريات المتاحة للمشاهدة",
                            "CHALLENGES" to "⚡ التحديات والغرفة النشطة"
                        )
                        GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                            Text("🧩 ترتيب أقسام الصفحة الرئيسية للجميع", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Spacer(Modifier.height(8.dp))
                            layoutOrder.forEachIndexed { idx, key ->
                                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                    Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("${idx + 1}. ${sectionLabels[key] ?: key}", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                        IconButton(onClick = {
                                            if (idx > 0) {
                                                val m = layoutOrder.toMutableList(); val t = m[idx - 1]; m[idx - 1] = m[idx]; m[idx] = t; layoutOrder = m
                                            }
                                        }, enabled = idx > 0) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = null) }
                                        IconButton(onClick = {
                                            if (idx < layoutOrder.lastIndex) {
                                                val m = layoutOrder.toMutableList(); val t = m[idx + 1]; m[idx + 1] = m[idx]; m[idx] = t; layoutOrder = m
                                            }
                                        }, enabled = idx < layoutOrder.lastIndex) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = null) }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { vm.adminSaveRemoteConfig(mapOf("homeLayoutOrder" to layoutOrder.joinToString(",")), "تم تحديث ترتيب اللعبة للجميع!") },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("حفظ ترتيب الصفحة الرئيسية للجميع", fontWeight = FontWeight.Bold) }
                        }
                    }
                }

                2 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Live Reports Queue (Warn / Ban / Delete Target User directly!)
                    item {
                        Text("🚩 البلاغات الواردة (${state.adminReports.size})", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = RoyalCrimson)
                    }
                    if (state.adminReports.isEmpty()) {
                        item { Text("لا توجد بلاغات حالياً — المجتمع نظيف!", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    } else {
                        items(state.adminReports, key = { it.id }) { rep ->
                            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${rep.targetType} • ${rep.reason}", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                        Text(rep.status, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (rep.status == "OPEN") RoyalCrimson else RoyalEmerald)
                                    }
                                    if (rep.details.isNotBlank()) Text(rep.details, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("المُبلَّغ عنه: ${rep.targetId}", fontSize = 11.sp, color = RoyalGold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (rep.targetType == "USER" && rep.targetId.isNotBlank()) {
                                            OutlinedButton(
                                                onClick = { warnTargetUser = rep.targetId to rep.targetId },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) { Text("⚠️ تحذير", fontSize = 11.sp) }
                                            Button(
                                                onClick = { deleteTargetUser = rep.targetId to rep.targetId },
                                                colors = ButtonDefaults.buttonColors(containerColor = RoyalCrimson),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) { Text("🗑️ حذف", fontSize = 11.sp) }
                                        }
                                        if (rep.status == "OPEN") {
                                            TextButton(onClick = { vm.adminResolveReport(rep.id, "RESOLVED") }) {
                                                Text("✅ إغلاق", fontSize = 11.sp, color = RoyalEmerald)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Full Users Directory (Count, Email, IP, DOB, Warnings, Warn / Ban / Delete)
                    item {
                        Spacer(Modifier.height(6.dp))
                        Text("👥 جميع مستخدمي اللعبة (${state.adminUsers.size})", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = RoyalGold)
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = userSearch,
                            onValueChange = { userSearch = it },
                            placeholder = { Text("بحث بالاسم، اليوزر، الإيميل، أو الـ IP...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    val filteredUsers = state.adminUsers.filter { u ->
                        val q = userSearch.trim().lowercase()
                        q.isBlank() || u.displayName.lowercase().contains(q) ||
                            (u.username?.lowercase()?.contains(q) == true) ||
                            u.email.lowercase().contains(q) || u.lastIp.contains(q)
                    }
                    items(filteredUsers, key = { it.uid }) { u: AdminUserItem ->
                        val isOwner = u.email.equals("pendragonartoriasama@gmail.com", ignoreCase = true)
                        Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${u.displayName} (@${u.username ?: "-"})", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                    Text("Lv.${u.level} • ${u.wins}W/${u.losses}L", fontSize = 11.sp, color = RoyalGold, fontWeight = FontWeight.Bold)
                                }
                                Text("📧 ${u.email.ifBlank { "غير مسجل بعد" }}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "🌐 IP: ${u.lastIp.ifBlank { "—" }} • 🎂 ${u.birthDate.ifBlank { "—" }} • ⚠️ تحذيرات: ${u.warningsCount}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!isOwner) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                                        OutlinedButton(
                                            onClick = { warnTargetUser = u.uid to u.displayName },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) { Text("⚠️ تحذير", fontSize = 11.sp) }
                                        Button(
                                            onClick = { vm.adminToggleBan(u.uid, !u.isBanned, "مخالفة قوانين اللعبة") },
                                            colors = ButtonDefaults.buttonColors(containerColor = if (u.isBanned) RoyalEmerald else RoyalGold, contentColor = Color(0xFF111827)),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) { Text(if (u.isBanned) "فك حظر" else "حظر", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        Button(
                                            onClick = { deleteTargetUser = u.uid to u.displayName },
                                            colors = ButtonDefaults.buttonColors(containerColor = RoyalCrimson),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) { Text("🗑️ حذف", fontSize = 11.sp) }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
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

                    item {
                        GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                            Text("➕ إضافة سؤال حي فوري (${state.adminQuestions.size} مضاف)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("easy" to "سهل", "medium" to "متوسط", "very_hard" to "صعب جداً").forEach { (d, lbl) ->
                                    FilterChip(selected = qDiff == d, onClick = { qDiff = d }, label = { Text(lbl, fontSize = 11.sp) })
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = qCat, onValueChange = { qCat = it }, label = { Text("القسم (religious_islamic / sports_football...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = qText, onValueChange = { qText = it }, label = { Text("نص السؤال") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = qOpt0, onValueChange = { qOpt0 = it }, label = { Text("الخيار 1") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = qOpt1, onValueChange = { qOpt1 = it }, label = { Text("الخيار 2") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = qOpt2, onValueChange = { qOpt2 = it }, label = { Text("الخيار 3") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = qOpt3, onValueChange = { qOpt3 = it }, label = { Text("الخيار 4") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("الصحيح:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                (0..3).forEach { i -> FilterChip(selected = qCorrect == i, onClick = { qCorrect = i }, label = { Text("${i + 1}") }) }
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

                    item { Text("🎙 الغرف النشطة (${state.adminRooms.size})", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold) }
                    items(state.adminRooms, key = { it.id }) { room ->
                        Card(shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${room.name} (${room.code})", fontWeight = FontWeight.Bold)
                                    Text("${room.members.size}/${room.maxPlayers} لاعب • 👁 ${room.spectatorIds.size}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { vm.adminCloseRoom(room.id) }) { Text("إغلاق", color = RoyalCrimson, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }
        }
    }

    // Warn User Dialog
    warnTargetUser?.let { (uid, name) ->
        AlertDialog(
            onDismissRequest = { warnTargetUser = null },
            title = { Text("⚠️ إرسال تحذير رسمي إلى $name") },
            text = {
                OutlinedTextField(
                    value = warnReasonInput,
                    onValueChange = { warnReasonInput = it },
                    label = { Text("سبب التحذير") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.adminWarnUser(uid, warnReasonInput)
                    warnTargetUser = null
                }) { Text("إرسال التحذير") }
            },
            dismissButton = { TextButton(onClick = { warnTargetUser = null }) { Text("إلغاء") } }
        )
    }

    // Confirm Delete User Dialog
    deleteTargetUser?.let { (uid, name) ->
        AlertDialog(
            onDismissRequest = { deleteTargetUser = null },
            title = { Text("🗑️ تأكيد حذف الحساب نهائياً") },
            text = { Text("هل أنت متأكد من حذف حساب ($name) نهائياً من اللعبة؟ لا يمكن التراجع عن هذا الإجراء.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalCrimson),
                    onClick = {
                        vm.adminDeleteUser(uid)
                        deleteTargetUser = null
                    }
                ) { Text("حذف نهائياً") }
            },
            dismissButton = { TextButton(onClick = { deleteTargetUser = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun AdminKpiChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Column(Modifier.padding(vertical = 8.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = color)
            Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun ModularChipSelectorCard(
    title: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    onSelect: (String) -> Unit
) {
    GameCard3D(accent = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth()) {
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(options, key = { it.first }) { (key, label) ->
                FilterChip(
                    selected = selectedKey == key,
                    onClick = { onSelect(key) },
                    label = { Text(label, fontSize = 11.sp, fontWeight = if (selectedKey == key) FontWeight.Bold else FontWeight.Normal) }
                )
            }
        }
    }
}
