package com.tahaddi.aloqool.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.tahaddi.aloqool.service.PerformanceMonitor
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlin.random.Random

/**
 * Separate, Server-Verified Protected Admin Control Center.
 * Completely removed from the Player Home Screen — accessible strictly from Profile/Settings
 * only when BOTH owner email AND Firestore server-side authorization pass!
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

    val perf by PerformanceMonitor.snapshot.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    val cfg = state.remoteConfig
    val design = state.designConfig
    val ota = state.otaConfig

    // Tab 0: OTA & System Settings State
    var maintenanceOn by remember(cfg["maintenanceMode"]) { mutableStateOf(cfg["maintenanceMode"] == "true") }
    var maintenanceMsg by remember(cfg["maintenanceMessageAr"]) { mutableStateOf(cfg["maintenanceMessageAr"] ?: "اللعبة في صيانة سريعة وسنعود خلال دقائق.") }
    var otaEnabled by remember(cfg["appUpdateEnabled"]) { mutableStateOf(ota.enabled) }
    var otaMode by remember(cfg["appUpdateMode"], cfg["forceUpdate"]) { mutableStateOf(ota.mode) }
    var latestVersion by remember(cfg["appLatestVersionName"]) { mutableStateOf(cfg["appLatestVersionName"] ?: BuildConfig.VERSION_NAME) }
    var latestCode by remember(cfg["appLatestVersionCode"]) { mutableStateOf(cfg["appLatestVersionCode"] ?: BuildConfig.VERSION_CODE.toString()) }
    var minVersionCode by remember(cfg["appMinVersionCode"]) { mutableStateOf(cfg["appMinVersionCode"] ?: BuildConfig.VERSION_CODE.toString()) }
    var releaseDate by remember(cfg["appUpdateReleaseDate"]) { mutableStateOf(cfg["appUpdateReleaseDate"] ?: "2026-12-23") }
    var updateUrl by remember(cfg["appUpdateUrl"]) { mutableStateOf(cfg["appUpdateUrl"] ?: "https://almajhool-dev.github.io/tahaddi-aloqool/tahaddi-v6.0.0.apk") }
    var updateSha256 by remember(cfg["appUpdateSha256"]) { mutableStateOf(cfg["appUpdateSha256"].orEmpty()) }
    var updateMsg by remember(cfg["appUpdateMessageAr"]) { mutableStateOf(cfg["appUpdateMessageAr"] ?: "تحديث جديد بمزايا قوية — حدّث مباشرة من داخل التطبيق!") }
    var announcementAr by remember(cfg["liveAnnouncementAr"]) { mutableStateOf(cfg["liveAnnouncementAr"].orEmpty()) }
    var appTitleAr by remember(cfg["appTitleAr"]) { mutableStateOf(cfg["appTitleAr"] ?: "تحدّي العقول") }

    // Tab 1: Visual Template Studio + Preview Dialog
    var presetInput by remember(design.templateNumber) { mutableStateOf(design.templateNumber.toString()) }
    var previewingItem by remember { mutableStateOf<VisualTemplatePreviewItem?>(null) }

    // Tab 2: Users, Outdated Devices & Reports
    var userSearch by remember { mutableStateOf("") }
    var showOutdatedOnly by remember { mutableStateOf(false) }
    var warnTargetUser by remember { mutableStateOf<Pair<String, String>?>(null) }
    var warnReasonInput by remember { mutableStateOf("مخالفة قوانين اللعب النظيف") }
    var deleteTargetUser by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Tab 3: Rooms, Questions & Broadcast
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

    // Live Executive Analytics
    val totalUsers = state.adminUsers.size
    val totalWins = state.adminUsers.sumOf { it.wins }
    val totalLosses = state.adminUsers.sumOf { it.losses }
    val openReps = state.adminReports.count { it.status == "OPEN" }
    val targetCode = (latestCode.toIntOrNull() ?: BuildConfig.VERSION_CODE).coerceAtLeast(BuildConfig.VERSION_CODE)
    val updatedUsersCount = state.adminUsers.count { it.appVersionCode >= targetCode }
    val outdatedUsersCount = (totalUsers - updatedUsersCount).coerceAtLeast(0)
    val adoptionPct = if (totalUsers > 0) (updatedUsersCount * 100) / totalUsers else 100

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Column {
                        Text("لوحة تحكم المدير المحمية", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 17.sp)
                        Text("صلاحية موثّقة من السيرفر • v${BuildConfig.VERSION_NAME}", fontSize = 10.sp, color = RoyalEmerald)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                },
                actions = {
                    IconButton(onClick = { vm.loadAdminDashboardData() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "تحديث", tint = RoyalGold)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("الإحصائيات و OTA", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("القوالب المصوّرة", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("اللاعبون والبلاغات", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("الغرف والأسئلة", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
            }

            when (selectedTab) {
                0 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    // Executive KPI Grid (Moved completely out of Player Home Screen!)
                    item {
                        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                            Text("إحصائيات المنصة الحية", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 15.sp)
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AdminKpiChip("المسجلون", "$totalUsers", RoyalGold, Modifier.weight(1f))
                                AdminKpiChip("الغرف النشطة", "${state.adminRooms.size}", RoyalEmerald, Modifier.weight(1f))
                                AdminKpiChip("المباريات", "${state.adminTotalMatches}", RoyalBlue, Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AdminKpiChip("الانتصارات", "$totalWins", RoyalEmerald, Modifier.weight(1f))
                                AdminKpiChip("الخسائر", "$totalLosses", RoyalCrimson, Modifier.weight(1f))
                                AdminKpiChip("بلاغات مفتوحة", "$openReps", if (openReps > 0) RoyalCrimson else RoyalPurple, Modifier.weight(1f))
                            }
                        }
                    }

                    // OTA Adoption & Quality Diagnostics Card
                    item {
                        GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                            Text("إحصائيات التحديثات والإصدارات (OTA)", fontWeight = FontWeight.ExtraBold, color = RoyalEmerald, fontSize = 15.sp)
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("حدّثوا إلى v$latestVersion+: $updatedUsersCount", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RoyalEmerald)
                                Text("أجهزة بإصدار قديم: $outdatedUsersCount", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (outdatedUsersCount > 0) RoyalCrimson else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (adoptionPct / 100f).coerceIn(0f, 1f) },
                                color = RoyalEmerald,
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(Modifier.height(6.dp))
                            Text("نسبة تبنّي آخر إصدار: $adoptionPct%", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            HorizontalDivider(Modifier.padding(vertical = 8.dp))
                            Text("مراقبة الأداء والجودة (الذاكرة والسرعة)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = RoyalBlue)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "الإقلاع: ${perf.startupMs}ms • استجابة الأزرار: ${perf.avgActionLatencyMs}ms • الذاكرة: ${perf.usedHeapMb}/${perf.maxHeapMb} MB • الشبكة: ${perf.networkType} • أخطاء: ${perf.errorCount}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Full OTA Release Control Center
                    item {
                        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                            Text("مركز التحكم بالتحديثات (OTA)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold)
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("تفعيل نظام التحديث للمستخدمين", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Switch(checked = otaEnabled, onCheckedChange = { otaEnabled = it })
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = otaMode == "MANDATORY",
                                    onClick = { otaMode = "MANDATORY" },
                                    label = { Text("تحديث إجباري (Mandatory)") }
                                )
                                FilterChip(
                                    selected = otaMode == "OPTIONAL",
                                    onClick = { otaMode = "OPTIONAL" },
                                    label = { Text("تحديث اختياري (Optional)") }
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = latestVersion, onValueChange = { latestVersion = it }, label = { Text("رقم الإصدار") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = latestCode, onValueChange = { latestCode = it.filter { c -> c.isDigit() } }, label = { Text("كود الإصدار") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = minVersionCode, onValueChange = { minVersionCode = it.filter { c -> c.isDigit() } }, label = { Text("أقل كود مسموح") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = releaseDate, onValueChange = { releaseDate = it }, label = { Text("تاريخ النشر") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = updateUrl, onValueChange = { updateUrl = it }, label = { Text("رابط APK المباشر (HTTPS)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = updateSha256, onValueChange = { updateSha256 = it }, label = { Text("بصمة التحقق SHA-256 (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = updateMsg, onValueChange = { updateMsg = it }, label = { Text("وصف الميزات والإصلاحات الجديدة") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(10.dp))
                            GameButton3D(
                                text = "حفظ ونشر إعدادات التحديث الآن",
                                icon = Icons.Default.SystemUpdate,
                                onClick = {
                                    vm.adminSaveRemoteConfig(
                                        mapOf(
                                            "appUpdateEnabled" to otaEnabled.toString(),
                                            "appUpdateMode" to otaMode,
                                            "forceUpdate" to (otaEnabled && otaMode == "MANDATORY").toString(),
                                            "appLatestVersionName" to latestVersion.trim(),
                                            "appLatestVersionCode" to (latestCode.toIntOrNull() ?: BuildConfig.VERSION_CODE).toString(),
                                            "appMinVersionCode" to (minVersionCode.toIntOrNull() ?: BuildConfig.VERSION_CODE).toString(),
                                            "appUpdateReleaseDate" to releaseDate.trim(),
                                            "appUpdateUrl" to updateUrl.trim(),
                                            "appUpdateSha256" to updateSha256.trim().lowercase(),
                                            "appUpdateMessageAr" to updateMsg.trim(),
                                            "appUpdateMessageEn" to updateMsg.trim()
                                        ),
                                        "تم نشر إعدادات التحديث OTA لجميع الأجهزة!"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Maintenance Lock & Branding
                    item {
                        GameCard3D(accent = if (maintenanceOn) RoyalCrimson else RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("وضع الصيانة (إغلاق اللعبة مؤقتاً)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                Switch(checked = maintenanceOn, onCheckedChange = { maintenanceOn = it })
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = maintenanceMsg, onValueChange = { maintenanceMsg = it }, label = { Text("رسالة الصيانة") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = appTitleAr, onValueChange = { appTitleAr = it }, label = { Text("اسم التطبيق") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = announcementAr, onValueChange = { announcementAr = it }, label = { Text("شريط الإعلان الحي (فارغ للإخفاء)") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(10.dp))
                            GameButton3D(
                                text = "حفظ إعدادات النظام والهوية",
                                icon = Icons.Default.Save,
                                topColor = RoyalBlue,
                                bottomColor = Color(0xFF1D4ED8),
                                lipColor = Color(0xFF1E3A8A),
                                textColor = Color.White,
                                onClick = {
                                    vm.adminSaveRemoteConfig(
                                        mapOf(
                                            "maintenanceMode" to maintenanceOn.toString(),
                                            "maintenanceMessageAr" to maintenanceMsg.trim(),
                                            "maintenanceMessageEn" to maintenanceMsg.trim(),
                                            "appTitleAr" to appTitleAr.trim(),
                                            "liveAnnouncementAr" to announcementAr.trim(),
                                            "liveAnnouncementEn" to announcementAr.trim()
                                        ),
                                        "تم حفظ إعدادات النظام للجميع فوراً!"
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Tab 1: REAL VISUAL PREVIEW TEMPLATE GALLERY (No Emoji-Only Chips!)
                1 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    if (state.previousDesignBackup != null) {
                        item {
                            GameButton3D(
                                text = "استعادة التصميم السابق (تراجع فوري)",
                                icon = Icons.Default.Undo,
                                topColor = Color(0xFFFBBF24),
                                bottomColor = Color(0xFFD97706),
                                lipColor = Color(0xFF92400E),
                                textColor = Color(0xFF111827),
                                onClick = { vm.adminUndoLastDesign() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // 1. Visual Game Color Themes Gallery
                    item {
                        VisualGallerySection(
                            title = "قوالب ألوان وهوية اللعبة (معاينة حقيقية)",
                            subtitle = "اضغط أي تصميم لعرض معاينة كبيرة وتطبيقه فوراً",
                            items = DesignStudioCatalog.palettes.map { (k, label, c) ->
                                VisualTemplatePreviewItem("PALETTE", k, label, c)
                            },
                            selectedKey = design.paletteKey,
                            onPreviewTap = { previewingItem = it }
                        )
                    }

                    // 2. Visual Backgrounds Gallery
                    item {
                        VisualGallerySection(
                            title = "قوالب الخلفيات المصوّرة",
                            subtitle = "خلفيات ألعاب احترافية مصممة مع معاينة حية",
                            items = DesignStudioCatalog.animatedBgs.map { (k, label) ->
                                VisualTemplatePreviewItem("BG", k, label, RoyalBlue)
                            },
                            selectedKey = design.animatedBg,
                            onPreviewTap = { previewingItem = it }
                        )
                    }

                    // 3. Visual Question Card Styles Gallery
                    item {
                        VisualGallerySection(
                            title = "قوالب بطاقات الأسئلة",
                            subtitle = "معاينة بطاقة السؤال وأزرار الخيارات لكل تصميم",
                            items = DesignStudioCatalog.questionStyles.map { (k, label) ->
                                VisualTemplatePreviewItem("QUESTION", k, label, RoyalGold)
                            },
                            selectedKey = design.questionStyle,
                            onPreviewTap = { previewingItem = it }
                        )
                    }

                    // 4. Visual Profile Card Styles Gallery
                    item {
                        VisualGallerySection(
                            title = "قوالب تصميم الملف الشخصي",
                            subtitle = "معاينة بانر وإطار ملف اللاعب",
                            items = DesignStudioCatalog.profileStyles.map { (k, label) ->
                                VisualTemplatePreviewItem("PROFILE", k, label, RoyalPurple)
                            },
                            selectedKey = design.profileStyle,
                            onPreviewTap = { previewingItem = it }
                        )
                    }

                    // 5. Visual Button Styles Gallery
                    item {
                        VisualGallerySection(
                            title = "قوالب أشكال الأزرار التفاعلية",
                            subtitle = "معاينة شكل الأزرار واستجابتها داخل اللعبة",
                            items = DesignStudioCatalog.buttonStyles.map { (k, label) ->
                                VisualTemplatePreviewItem("BUTTON", k, label, RoyalEmerald)
                            },
                            selectedKey = design.buttonStyle,
                            onPreviewTap = { previewingItem = it }
                        )
                    }

                    // 6. Visual Typography Fonts Gallery
                    item {
                        VisualGallerySection(
                            title = "قوالب الخطوط العربية",
                            subtitle = "مثال حقيقي مكتوب بنفس الخط قبل التطبيق",
                            items = DesignStudioCatalog.fontStyles.map { (k, label) ->
                                VisualTemplatePreviewItem("FONT", k, label, RoyalGold)
                            },
                            selectedKey = design.fontStyle,
                            onPreviewTap = { previewingItem = it }
                        )
                    }

                    // Custom Gallery Logo / Wallpaper + Dynamic Launcher Icons + 1000 Presets
                    item {
                        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                            Text("الشعار والخلفية وأيقونة الهاتف + قوالب #1–#5000", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = RoyalGold)
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                AppLogo3D(size = 54.dp, customLogoUri = state.customLogoUri)
                                Box(Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface)) {
                                    if (!state.customBgUri.isNullOrBlank()) {
                                        SmartImage(source = state.customBgUri, contentDescription = null, modifier = Modifier.fillMaxSize())
                                    } else {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text("خلفية القالب النشط", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onPickHeroLogo, enabled = !state.loading, modifier = Modifier.weight(1f)) { Text("رفع شعار", fontSize = 12.sp) }
                                Button(onClick = onPickBackgroundImage, enabled = !state.loading, colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald), modifier = Modifier.weight(1f)) { Text("رفع خلفية", fontSize = 12.sp) }
                                OutlinedButton(onClick = { vm.adminClearMedia(clearLogo = true, clearBg = true) }) { Text("افتراضي", fontSize = 11.sp) }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("أيقونة التطبيق على شاشة الهاتف (Activity Aliases أصلية):", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(DesignStudioCatalog.launcherIcons) { (key, label, _) ->
                                    FilterChip(
                                        selected = design.launcherIcon == key,
                                        onClick = { vm.adminSaveRemoteConfig(mapOf("launcherIcon" to key), "تم تغيير أيقونة التطبيق!") },
                                        label = { Text(label, fontSize = 11.sp) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = presetInput,
                                    onValueChange = { presetInput = it.filter { c -> c.isDigit() }.take(4) },
                                    label = { Text("توليفة قالب (1-5000)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(onClick = {
                                    val n = (presetInput.toIntOrNull() ?: 1).coerceIn(1, 5000)
                                    presetInput = n.toString()
                                    vm.adminApplyPresetNumber(n)
                                }) { Text("تطبيق") }
                                OutlinedButton(onClick = {
                                    val rnd = Random.nextInt(1, 5001)
                                    presetInput = rnd.toString()
                                    vm.adminApplyPresetNumber(rnd)
                                }) { Text("عشوائي") }
                            }
                        }
                    }
                }

                // Tab 2: Users, Outdated Devices & Reports Queue
                2 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    if (state.adminReports.isNotEmpty()) {
                        item {
                            Text("طابور البلاغات الواردة (${openReps} مفتوح)", fontWeight = FontWeight.ExtraBold, color = RoyalCrimson, fontSize = 15.sp)
                        }
                        items(state.adminReports, key = { it.id }) { rep ->
                            GameCard3D(accent = if (rep.status == "OPEN") RoyalCrimson else RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                                Text("النوع: ${rep.targetType} • الحالة: ${rep.status}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = RoyalGold)
                                Text("السبب: ${rep.reason}", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                if (rep.details.isNotBlank()) Text(rep.details, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                    if (rep.targetType == "USER" && rep.targetId.isNotBlank()) {
                                        Button(
                                            onClick = { warnTargetUser = rep.targetId to rep.targetId },
                                            colors = ButtonDefaults.buttonColors(containerColor = RoyalGold),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("تحذير", fontSize = 11.sp, color = Color.Black, fontWeight = FontWeight.Bold) }
                                        Button(
                                            onClick = { deleteTargetUser = rep.targetId to rep.targetId },
                                            colors = ButtonDefaults.buttonColors(containerColor = RoyalCrimson),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("حذف الحساب", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold) }
                                    }
                                    if (rep.status == "OPEN") {
                                        OutlinedButton(onClick = { vm.adminResolveReport(rep.id, "RESOLVED") }, modifier = Modifier.weight(1f)) {
                                            Text("إغلاق البلاغ", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("اللاعبون والأجهزة ($totalUsers)", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 15.sp)
                            FilterChip(
                                selected = showOutdatedOnly,
                                onClick = { showOutdatedOnly = !showOutdatedOnly },
                                label = { Text("إصدار قديم فقط ($outdatedUsersCount)", fontSize = 11.sp) }
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = userSearch,
                            onValueChange = { userSearch = it },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            placeholder = { Text("ابحث بالاسم، اليوزر، الإيميل، IP أو الجهاز...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    val filteredUsers = state.adminUsers.filter { u ->
                        val matchesOutdated = !showOutdatedOnly || u.appVersionCode < targetCode
                        val q = userSearch.trim()
                        val matchesQuery = q.isBlank() ||
                            u.displayName.contains(q, ignoreCase = true) ||
                            (u.username?.contains(q, ignoreCase = true) == true) ||
                            u.email.contains(q, ignoreCase = true) ||
                            u.lastIp.contains(q, ignoreCase = true) ||
                            u.deviceModel.contains(q, ignoreCase = true)
                        matchesOutdated && matchesQuery
                    }

                    items(filteredUsers, key = { it.uid }) { u ->
                        val isOutdated = u.appVersionCode < targetCode
                        GameCard3D(accent = if (u.isBanned) RoyalCrimson else if (isOutdated) RoyalGold else RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(u.displayName, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                    Text("@${u.username ?: "..."} • Lv.${u.level} • ${u.wins} فوز / ${u.losses} خسارة", fontSize = 12.sp, color = RoyalGold)
                                    if (u.email.isNotBlank()) Text("البريد: ${u.email}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (u.lastIp.isNotBlank()) Text("IP: ${u.lastIp}", fontSize = 11.sp, color = RoyalBlue)
                                    Text(
                                        "الإصدار: ${if (u.appVersionName.isNotBlank()) "v${u.appVersionName} (${u.appVersionCode})" else "قديم/غير مسجل"} • الجهاز: ${u.deviceModel.ifBlank { "Android" }}",
                                        fontSize = 11.sp,
                                        color = if (isOutdated) RoyalCrimson else RoyalEmerald,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (u.birthDate.isNotBlank()) Text("الميلاد: ${u.birthDate} • تحذيرات: ${u.warningsCount}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(onClick = { warnTargetUser = u.uid to u.displayName }, modifier = Modifier.weight(1f)) {
                                    Text("تحذير", fontSize = 11.sp, color = RoyalGold)
                                }
                                Button(
                                    onClick = { vm.adminToggleBan(u.uid, !u.isBanned, "تم الحظر من قبل إدارة اللعبة") },
                                    colors = ButtonDefaults.buttonColors(containerColor = if (u.isBanned) RoyalEmerald else RoyalBlue),
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (u.isBanned) "فك حظر" else "حظر", fontSize = 11.sp, color = Color.White) }
                                Button(
                                    onClick = { deleteTargetUser = u.uid to u.displayName },
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalCrimson),
                                    modifier = Modifier.weight(1f)
                                ) { Text("حذف", fontSize = 11.sp, color = Color.White) }
                            }
                        }
                    }
                }

                // Tab 3: Broadcast, Questions & Active Rooms
                3 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    item {
                        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                            Text("إرسال إشعار فوري لجميع اللاعبين", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold)
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = broadcastTitle, onValueChange = { broadcastTitle = it }, label = { Text("عنوان الإشعار") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = broadcastBody, onValueChange = { broadcastBody = it }, label = { Text("نص الإشعار") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    if (broadcastTitle.isNotBlank() && broadcastBody.isNotBlank()) {
                                        vm.adminBroadcast(broadcastTitle, broadcastBody)
                                        broadcastTitle = ""
                                        broadcastBody = ""
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("إرسال للجميع الآن") }
                        }
                    }

                    item {
                        GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                            Text("إضافة سؤال جديد إلى السحابة فوراً", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalEmerald)
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val cats = listOf("religious_islamic", "sports_football", "general_culture", "philosophy_deep", "psychology", "science_tech", "history_geo", "logic_puzzles")
                                items(cats) { c ->
                                    FilterChip(selected = qCat == c, onClick = { qCat = c }, label = { Text(DesignStudioCatalog.arabicCategoryName(c), fontSize = 11.sp) })
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("easy" to "سهل", "medium" to "متوسط", "very_hard" to "صعب جداً").forEach { (d, lbl) ->
                                    FilterChip(selected = qDiff == d, onClick = { qDiff = d }, label = { Text(lbl, fontSize = 11.sp) })
                                }
                            }
                            OutlinedTextField(value = qText, onValueChange = { qText = it }, label = { Text("نص السؤال") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = qOpt0, onValueChange = { qOpt0 = it }, label = { Text("خيار 1") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = qOpt1, onValueChange = { qOpt1 = it }, label = { Text("خيار 2") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = qOpt2, onValueChange = { qOpt2 = it }, label = { Text("خيار 3") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = qOpt3, onValueChange = { qOpt3 = it }, label = { Text("خيار 4") }, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("الصحيح:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                (0..3).forEach { idx ->
                                    FilterChip(selected = qCorrect == idx, onClick = { qCorrect = idx }, label = { Text("${idx + 1}") })
                                }
                            }
                            OutlinedTextField(value = qExplain, onValueChange = { qExplain = it }, label = { Text("تفسير الإجابة") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    if (qText.isNotBlank() && qOpt0.isNotBlank() && qOpt1.isNotBlank()) {
                                        vm.adminAddQuestion(qCat, qDiff, qText, listOf(qOpt0, qOpt1, qOpt2.ifBlank { "—" }, qOpt3.ifBlank { "—" }), qCorrect, qExplain)
                                        qText = ""; qOpt0 = ""; qOpt1 = ""; qOpt2 = ""; qOpt3 = ""; qExplain = ""
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("نشر السؤال في بنك الأسئلة") }
                        }
                    }

                    item { Text("الغرف النشطة (${state.adminRooms.size})", fontWeight = FontWeight.ExtraBold, color = RoyalGold) }
                    items(state.adminRooms, key = { it.id }) { room ->
                        GameCard3D(accent = RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${room.name} (${room.code})", fontWeight = FontWeight.Bold)
                                    Text("${room.members.size}/${room.maxPlayers} لاعب • ${DesignStudioCatalog.arabicCategoryName(room.categoryId)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Button(onClick = { vm.adminCloseRoom(room.id) }, colors = ButtonDefaults.buttonColors(containerColor = RoyalCrimson)) {
                                    Text("إغلاق", color = Color.White, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Large Visual Template Preview Dialog
    previewingItem?.let { item ->
        VisualTemplatePreviewDialog(
            item = item,
            canUndo = state.previousDesignBackup != null,
            onApply = {
                val updates: Map<String, Any> = when (item.category) {
                    "PALETTE" -> mapOf("uiTemplate" to item.key, "iosMode" to (item.key == "IOS_IPHONE").toString())
                    "BG" -> mapOf("animatedBg" to item.key)
                    "QUESTION" -> mapOf("questionTemplate" to item.key)
                    "PROFILE" -> mapOf("profileTemplate" to item.key)
                    "BUTTON" -> mapOf("buttonStyle" to item.key)
                    "FONT" -> mapOf("fontStyle" to item.key)
                    else -> emptyMap()
                }
                if (updates.isNotEmpty()) {
                    vm.adminSaveRemoteConfig(updates, "تم تطبيق القالب (${item.title}) فوراً على اللعبة!")
                }
            },
            onUndo = { vm.adminUndoLastDesign() },
            onDismiss = { previewingItem = null }
        )
    }

    warnTargetUser?.let { (uid, name) ->
        AlertDialog(
            onDismissRequest = { warnTargetUser = null },
            title = { Text("إرسال تحذير رسمي إلى $name") },
            text = {
                OutlinedTextField(value = warnReasonInput, onValueChange = { warnReasonInput = it }, label = { Text("سبب التحذير") }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(onClick = {
                    vm.adminWarnUser(uid, warnReasonInput)
                    warnTargetUser = null
                }, colors = ButtonDefaults.buttonColors(containerColor = RoyalGold)) { Text("إرسال التحذير", color = Color.Black, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { warnTargetUser = null }) { Text("إلغاء") } }
        )
    }

    deleteTargetUser?.let { (uid, name) ->
        AlertDialog(
            onDismissRequest = { deleteTargetUser = null },
            title = { Text("حذف حساب نهائي") },
            text = { Text("هل أنت متأكد من حذف حساب ($name) نهائياً؟ لا يمكن التراجع عن هذا الإجراء.") },
            confirmButton = {
                Button(onClick = {
                    vm.adminDeleteUser(uid)
                    deleteTargetUser = null
                }, colors = ButtonDefaults.buttonColors(containerColor = RoyalCrimson)) { Text("حذف نهائي", color = Color.White, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { deleteTargetUser = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun AdminKpiChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.14f),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = color)
            Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}
