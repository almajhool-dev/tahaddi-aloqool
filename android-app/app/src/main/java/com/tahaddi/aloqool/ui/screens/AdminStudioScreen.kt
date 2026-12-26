package com.tahaddi.aloqool.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.BuildConfig
import com.tahaddi.aloqool.R
import com.tahaddi.aloqool.data.model.CustomTemplateItem
import com.tahaddi.aloqool.service.PerformanceMonitor
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.UiState
import com.tahaddi.aloqool.ui.theme.*
import kotlin.random.Random

/**
 * Separate, Server-Verified Protected Owner Control Center.
 * Tab 0: هوية التطبيق وإدارة الأيقونة (Change App Icon with interactive Crop/Zoom/Pan + Restore Previous + Change Game Name + 6 Native Activity Aliases)
 * Tab 1: مكتبة القوالب الحقيقية (10 Categories + Real Illustrated Artworks + Favorites + Pagination + Owner Cloud Template Upload/Manage)
 * Tab 2: الإحصائيات و OTA (KPIs, Adoption, Performance, Mandatory/Optional OTA, Maintenance)
 * Tab 3: اللاعبون والبلاغات (Users, Outdated devices, Reports, Warn/Ban/Delete)
 * Tab 4: الغرف والأسئلة (Broadcast, Cloud Question Authoring, Active Rooms)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminStudioScreen(
    state: UiState,
    vm: GameViewModel,
    onBack: () -> Unit,
    onPickHeroLogoForCrop: () -> Unit,
    onPickBackgroundImage: () -> Unit,
    onPickNewTemplatePhoto: () -> Unit
) {
    if (!state.isAdmin) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(120)
        vm.loadAdminDashboardData(force = false)
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val perf by PerformanceMonitor.snapshot.collectAsState()
    val localHealthEvents by com.tahaddi.aloqool.service.GlobalGameHealthEngine.events.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var healthFilter by remember { mutableStateOf("ALL") }
    var showClearHealthConfirm by remember { mutableStateOf(false) }
    LaunchedEffect(selectedTab) {
        if (selectedTab == 2 || selectedTab == 5) PerformanceMonitor.refreshSnapshotNow()
        if (selectedTab == 5) vm.refreshAdminHealthEvents()
    }
    val cfg = state.remoteConfig
    val design = state.designConfig
    val ota = state.otaConfig

    // Tab 0: Brand Identity & App Icon
    var appTitleAr by remember(cfg["appTitleAr"]) { mutableStateOf(cfg["appTitleAr"] ?: "تحدّي العقول") }
    var notifyOnIconChange by remember { mutableStateOf(true) }
    var showCurrentIconPreview by remember { mutableStateOf(false) }

    // Tab 1: Real 13-Category 520-Template Library + Cloud Templates
    val allBuiltInTemplates = BuiltInTemplatesCache.all
    var selectedCategory by remember { mutableStateOf("BUTTON") }
    var templateSearch by remember { mutableStateOf("") }
    var currentPage by remember(selectedCategory, templateSearch) { mutableIntStateOf(0) }
    var presetInput by remember(design.templateNumber) { mutableStateOf(design.templateNumber.toString()) }
    var previewingItem by remember { mutableStateOf<VisualTemplatePreviewItem?>(null) }
    var managingCustomTemplate by remember { mutableStateOf<CustomTemplateItem?>(null) }

    // Tab 2: OTA & System Settings State
    var maintenanceOn by remember(cfg["maintenanceMode"]) { mutableStateOf(cfg["maintenanceMode"] == "true") }
    var maintenanceMsg by remember(cfg["maintenanceMessageAr"]) { mutableStateOf(cfg["maintenanceMessageAr"] ?: "اللعبة في صيانة سريعة وسنعود خلال دقائق.") }
    var otaEnabled by remember(cfg["appUpdateEnabled"]) { mutableStateOf(ota.enabled) }
    var otaMode by remember(cfg["appUpdateMode"], cfg["forceUpdate"]) { mutableStateOf(ota.mode) }
    var latestVersion by remember(cfg["appLatestVersionName"]) { mutableStateOf(cfg["appLatestVersionName"] ?: BuildConfig.VERSION_NAME) }
    var latestCode by remember(cfg["appLatestVersionCode"]) { mutableStateOf(cfg["appLatestVersionCode"] ?: BuildConfig.VERSION_CODE.toString()) }
    var minVersionCode by remember(cfg["appMinVersionCode"]) { mutableStateOf(cfg["appMinVersionCode"] ?: BuildConfig.VERSION_CODE.toString()) }
    var releaseDate by remember(cfg["appUpdateReleaseDate"]) { mutableStateOf(cfg["appUpdateReleaseDate"] ?: "2026-12-23") }
    var updateUrl by remember(cfg["appUpdateUrl"]) { mutableStateOf(cfg["appUpdateUrl"] ?: "https://almajhool-dev.github.io/tahaddi-aloqool/tahaddi-v7.1.0.apk") }
    var updateSha256 by remember(cfg["appUpdateSha256"]) { mutableStateOf(cfg["appUpdateSha256"].orEmpty()) }
    var updateMsg by remember(cfg["appUpdateMessageAr"]) { mutableStateOf(cfg["appUpdateMessageAr"] ?: "تحديث جديد بمزايا قوية — حدّث مباشرة من داخل التطبيق!") }
    var announcementAr by remember(cfg["liveAnnouncementAr"]) { mutableStateOf(cfg["liveAnnouncementAr"].orEmpty()) }

    // Tab 3: Users, Outdated Devices & Reports
    var userSearch by remember { mutableStateOf("") }
    var showOutdatedOnly by remember { mutableStateOf(false) }
    var warnTargetUser by remember { mutableStateOf<Pair<String, String>?>(null) }
    var warnReasonInput by remember { mutableStateOf("مخالفة قوانين اللعب النظيف") }
    var deleteTargetUser by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Tab 4: Rooms, Questions & Broadcast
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

    fun isTemplateSelected(item: VisualTemplatePreviewItem): Boolean = when (item.category) {
        "BUTTON" -> item.configUpdates["buttonStyle"] == design.buttonStyle &&
            (item.configUpdates["buttonAccentHex"].orEmpty() == design.buttonAccentHex)
        "SETTINGS" -> item.configUpdates["settingsStyle"] == design.settingsStyle &&
            (item.configUpdates["settingsAccentHex"].orEmpty() == design.settingsAccentHex)
        "BG" -> item.configUpdates["animatedBg"] == design.animatedBg &&
            item.configUpdates["bgTintHex"].orEmpty() == design.bgTintHex && state.customBgUri.isNullOrBlank()
        "LOGO" -> item.configUpdates["logoStyle"] == design.logoStyle
        "PROFILE" -> item.configUpdates["profileTemplate"] == design.profileStyle
        "LOGIN" -> item.configUpdates["loginStyle"] == design.loginStyle
        "HOME" -> item.configUpdates["homeStyle"] == design.homeStyle
        "QUESTION" -> item.configUpdates["questionTemplate"] == design.questionStyle
        "RESULT" -> item.configUpdates["resultStyle"] == design.resultStyle
        "ROOM" -> item.configUpdates["roomTemplate"] == design.roomStyle
        "TRANSITION" -> design.transitionStyle == item.key
        "PALETTE" -> design.paletteKey == item.key
        "FONT" -> design.fontStyle == item.key
        else -> false
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Column {
                        Text("لوحة تحكم المالك المحمية", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 17.sp)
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
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("الهوية والأيقونة", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("مكتبة القوالب", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("الإحصائيات و OTA", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("اللاعبون والبلاغات", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("الغرف والأسئلة", fontWeight = FontWeight.Bold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 5, onClick = { selectedTab = 5 }, text = { Text("صحة النظام والأعطال", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp) })
                Tab(selected = selectedTab == 6, onClick = { selectedTab = 6 }, text = { Text("إدارة البحث الصوتي", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp) })
            }

            when (selectedTab) {
                // TAB 0: هوية التطبيق وإدارة الأيقونة + تغيير اسم اللعبة
                0 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    item {
                        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Verified, contentDescription = null, tint = RoyalGold)
                                    Text("هوية التطبيق وإدارة الأيقونة", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 16.sp)
                                }
                                Surface(shape = RoundedCornerShape(10.dp), color = RoyalEmerald.copy(alpha = 0.2f)) {
                                    Text(
                                        "هوية #${state.identityVersion}",
                                        fontSize = 11.sp,
                                        color = RoyalEmerald,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            // Side-by-side Live Current Icon vs Backed-Up Previous Icon
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    AppLogo3D(size = 86.dp, customLogoUri = state.customLogoUri)
                                    Spacer(Modifier.height(6.dp))
                                    Text("الأيقونة الحالية", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = RoyalGold)
                                    Text(
                                        if (state.customLogoUri.isNullOrBlank()) "الافتراضية 3D" else "مخصصة من المعرض",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(66.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surface)
                                            .border(1.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!state.previousLogoUri.isNullOrBlank()) {
                                            SmartImage(source = state.previousLogoUri, contentDescription = null, modifier = Modifier.fillMaxSize())
                                        } else {
                                            Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text("الأيقونة السابقة", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    Text(
                                        if (state.previousLogoUri.isNullOrBlank()) "لا توجد نسخة سابقة" else "محفوظة احتياطياً",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("إرسال إشعار للاعبين عند نشر الأيقونة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Switch(checked = notifyOnIconChange, onCheckedChange = { notifyOnIconChange = it })
                            }

                            Spacer(Modifier.height(10.dp))

                            // PRIMARY PROMINENT BUTTON: تغيير أيقونة التطبيق
                            GameButton3D(
                                text = "تغيير أيقونة التطبيق (من معرض الهاتف)",
                                icon = Icons.Default.AddPhotoAlternate,
                                topColor = Color(0xFFFBBF24),
                                bottomColor = Color(0xFFD97706),
                                lipColor = Color(0xFF92400E),
                                textColor = Color(0xFF111827),
                                loading = state.loading,
                                onClick = onPickHeroLogoForCrop,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(Modifier.height(10.dp))

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { showCurrentIconPreview = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("معاينة", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    enabled = !state.previousLogoUri.isNullOrBlank() && !state.loading,
                                    onClick = { vm.adminRestorePreviousLogo() },
                                    modifier = Modifier.weight(1.3f)
                                ) {
                                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(15.dp), tint = RoyalGold)
                                    Spacer(Modifier.width(4.dp))
                                    Text("استعادة السابقة", fontSize = 11.sp, color = RoyalGold)
                                }
                                OutlinedButton(
                                    enabled = !state.customLogoUri.isNullOrBlank() && !state.loading,
                                    onClick = { vm.adminClearMedia(clearLogo = true) },
                                    modifier = Modifier.weight(0.95f)
                                ) {
                                    Text("افتراضي", fontSize = 11.sp)
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            OutlinedButton(
                                onClick = { vm.pinCurrentLogoShortcut(context) },
                                enabled = !state.loading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.AddToHomeScreen, contentDescription = null, tint = RoyalEmerald, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("تثبيت أيقونتك المخصصة على شاشة الهاتف مباشرة", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RoyalEmerald)
                            }

                            Spacer(Modifier.height(12.dp))

                            // Honest Technical Distinction Callout
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = RoyalBlue.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("توضيح تقني حول تغيير أيقونة الهاتف:", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = RoyalBlue)
                                    Text(
                                        "1) أيقونات أندرويد الثماني المدمجة بالأسفل تغيّر الأيقونة الأصلية على شاشة هاتفك وهواتف جميع اللاعبين مباشرة عبر Activity Alias (@mipmap متكيّف).",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        "2) صورة مخصصة من معرض هاتفك: تتحدّث فوراً داخل اللعبة للجميع، ويمكنك تثبيتها كاختصار مباشر على شاشة هاتفك عبر الزر الأخضر أعلاه (Android 8+).",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // 8 Real Pre-Packaged 3D Adaptive Android Launcher Icon Activity Aliases
                    item {
                        GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                            Text("أيقونة الشاشة الرئيسية للهاتف (8 أيقونات 3D أصلية)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = RoyalGold)
                            Text("اضغط أي أيقونة لتفعيلها فوراً على مشغّل أندرويد عندك وعند جميع المستخدمين:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(DesignStudioCatalog.launcherIcons) { (key, label, _) ->
                                    val isSelected = design.launcherIcon == key
                                    val iconRes = launcherIconResFor(key)
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(
                                            if (isSelected) 2.2.dp else 1.dp,
                                            if (isSelected) RoyalEmerald else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                                        ),
                                        modifier = Modifier
                                            .width(106.dp)
                                            .clickable {
                                                vm.adminSaveRemoteConfig(
                                                    mapOf("launcherIcon" to key),
                                                    "تم تفعيل أيقونة أندرويد ($label)!"
                                                )
                                            }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Image(
                                                painter = painterResource(iconRes),
                                                contentDescription = label,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(54.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .border(1.dp, RoyalGold.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center)
                                            if (isSelected) {
                                                Text("مفعّلة ✓", fontSize = 10.sp, color = RoyalEmerald, fontWeight = FontWeight.ExtraBold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Card 2: تغيير اسم اللعبة (Right inside the same Brand Identity section!)
                    item {
                        GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = null, tint = RoyalEmerald)
                                Text("تغيير اسم اللعبة", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = RoyalEmerald)
                            }
                            Text(
                                "يتحدّث فوراً في شاشة البداية، تسجيل الدخول، الصفحة الرئيسية، الإشعارات، ومعلومات التطبيق لجميع المستخدمين.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
                            )
                            OutlinedTextField(
                                value = appTitleAr,
                                onValueChange = { appTitleAr = it },
                                label = { Text("الاسم الجديد للعبة") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                GameButton3D(
                                    text = "حفظ اسم اللعبة للجميع",
                                    icon = Icons.Default.Save,
                                    topColor = Color(0xFF34D399),
                                    bottomColor = Color(0xFF059669),
                                    lipColor = Color(0xFF065F46),
                                    textColor = Color.White,
                                    onClick = { vm.adminSaveAppName(appTitleAr) },
                                    modifier = Modifier.weight(1.6f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        appTitleAr = "تحدّي العقول"
                                        vm.adminSaveAppName("تحدّي العقول")
                                    },
                                    modifier = Modifier.weight(0.8f).height(56.dp)
                                ) {
                                    Text("افتراضي", fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    // Custom Wallpaper Quick Picker
                    item {
                        GameCard3D(accent = RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                            Text("خلفية مخصصة مباشرة من معرض الهاتف", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = RoyalBlue)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = onPickBackgroundImage,
                                    enabled = !state.loading,
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                                    modifier = Modifier.weight(1.3f)
                                ) {
                                    Icon(Icons.Default.Wallpaper, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("اختيار خلفية من الهاتف", fontSize = 12.sp, color = Color.White)
                                }
                                OutlinedButton(
                                    onClick = { vm.adminClearMedia(clearBg = true) },
                                    modifier = Modifier.weight(0.8f)
                                ) {
                                    Text("إزالة الخلفية", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }

                // TAB 1: مكتبة القوالب الحقيقية (520 قالباً عبر 13 تصنيفاً تشمل الأزرار والإعدادات + رفع قوالب من الهاتف)
                1 -> {
                    val filteredBuiltIn = remember(selectedCategory, templateSearch, state.favoriteTemplateIds, allBuiltInTemplates) {
                        val base = when (selectedCategory) {
                            "ALL" -> allBuiltInTemplates
                            "FAVORITES" -> allBuiltInTemplates.filter { state.favoriteTemplateIds.contains(it.id) }
                            "CLOUD" -> emptyList()
                            else -> allBuiltInTemplates.filter { it.category == selectedCategory }
                        }
                        val q = templateSearch.trim()
                        if (q.isBlank()) base else base.filter {
                            it.title.contains(q, ignoreCase = true) ||
                                it.id.contains(q, ignoreCase = true) ||
                                it.description.contains(q, ignoreCase = true)
                        }
                    }
                    val pageSize = 12
                    val totalPages = ((filteredBuiltIn.size + pageSize - 1) / pageSize).coerceAtLeast(1)
                    val safePage = currentPage.coerceIn(0, totalPages - 1)
                    val pageItems = filteredBuiltIn.drop(safePage * pageSize).take(pageSize)
                    val rows = pageItems.chunked(2)

                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        item {
                            GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                                Text("مكتبة الـ ${allBuiltInTemplates.size} قالباً المصوّرة", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 16.sp)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "تشمل 72 قالب أزرار • 60 قالب إعدادات • 64 خلفية مصوّرة • 48 رئيسية/ملف/أسئلة/غرف • 36 شعار/دخول/نتائج • ألوان وانتقالات وخطوط • السحابية: ${state.customTemplates.size}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = templateSearch,
                                    onValueChange = { templateSearch = it },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                    placeholder = { Text("بحث في ${allBuiltInTemplates.size} قالباً (أزرار، إعدادات، نيون، ذهبي...)", fontSize = 12.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                                GameButton3D(
                                    text = "رفع قالب جديد من معرض الهاتف",
                                    icon = Icons.Default.CloudUpload,
                                    topColor = Color(0xFF34D399),
                                    bottomColor = Color(0xFF059669),
                                    lipColor = Color(0xFF065F46),
                                    textColor = Color.White,
                                    onClick = onPickNewTemplatePhoto,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (state.previousDesignBackup != null) {
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { vm.adminUndoLastDesign() },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Undo, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("استعادة التصميم السابق (تراجع فوري)", color = RoyalGold, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // Category Filter Bar (All 10 Categories + Palette + Font + Favorites + Cloud)
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = selectedCategory == "CLOUD",
                                        onClick = { selectedCategory = "CLOUD" },
                                        label = { Text("قوالبي السحابية (${state.customTemplates.size})", fontSize = 11.sp) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = selectedCategory == "FAVORITES",
                                        onClick = { selectedCategory = "FAVORITES" },
                                        label = { Text("المفضلة (${state.favoriteTemplateIds.size})", fontSize = 11.sp) }
                                    )
                                }
                                items(DesignStudioCatalog.templateCategories10) { (code, label) ->
                                    FilterChip(
                                        selected = selectedCategory == code,
                                        onClick = { selectedCategory = code },
                                        label = { Text(label, fontSize = 11.sp) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = selectedCategory == "ALL",
                                        onClick = { selectedCategory = "ALL" },
                                        label = { Text("الكل (${allBuiltInTemplates.size})", fontSize = 11.sp) }
                                    )
                                }
                            }
                        }

                        if (selectedCategory == "CLOUD") {
                            if (state.customTemplates.isEmpty()) {
                                item {
                                    GameCard3D(accent = RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                                        Text("لا توجد قوالب مرفوعة من هاتفك بعد", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "اضغط «رفع قالب جديد من معرض الهاتف» بالأعلى لإضافة خلفيات أو شعارات أو بطاقات مخصصة، والتحكم بنشرها أو إخفائها أو تعديلها وحذفها ومتابعة عدد استخداماتها.",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                items(state.customTemplates, key = { it.id }) { tpl ->
                                    GameCard3D(accent = if (tpl.isPublished) RoyalEmerald else RoyalCrimson, modifier = Modifier.fillMaxWidth()) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(72.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .border(1.dp, RoyalGold.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                            ) {
                                                SmartImage(source = tpl.thumbDataUri.ifBlank { tpl.imageDataUri }, contentDescription = null, modifier = Modifier.fillMaxSize())
                                            }
                                            Column(Modifier.weight(1f)) {
                                                Text(tpl.name, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${categoryArabicLabel(tpl.category)} • ${if (tpl.isPublished) "منشور" else "مخفي"} • استخدام: ${tpl.usageCount}", fontSize = 11.sp, color = RoyalGold)
                                                if (tpl.description.isNotBlank()) {
                                                    Text(tpl.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                            Button(
                                                onClick = { vm.applyCustomTemplate(tpl) },
                                                colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald),
                                                modifier = Modifier.weight(1f)
                                            ) { Text("تطبيق", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold) }
                                            OutlinedButton(
                                                onClick = { managingCustomTemplate = tpl },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("تعديل/معاينة", fontSize = 11.sp) }
                                            OutlinedButton(
                                                onClick = { vm.adminToggleCustomTemplatePublished(tpl) },
                                                modifier = Modifier.weight(0.9f)
                                            ) { Text(if (tpl.isPublished) "إخفاء" else "نشر", fontSize = 11.sp) }
                                        }
                                    }
                                }
                            }
                        } else {
                            if (rows.isEmpty()) {
                                item {
                                    GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                                        Text("لا توجد قوالب في هذا الفلتر حالياً", fontWeight = FontWeight.Bold)
                                        Text("اضغط رمز القلب على أي قالب لإضافته إلى المفضلة.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            } else {
                                items(rows) { pair ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        pair.forEach { item ->
                                            VisualTemplateGridCard(
                                                item = item,
                                                isSelected = isTemplateSelected(item),
                                                isFavorite = state.favoriteTemplateIds.contains(item.id),
                                                customLogoUri = state.customLogoUri,
                                                onToggleFavorite = { vm.toggleFavoriteTemplate(item.id) },
                                                onPreviewTap = { previewingItem = item },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }

                            if (totalPages > 1) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            enabled = safePage > 0,
                                            onClick = { currentPage = (safePage - 1).coerceAtLeast(0) }
                                        ) { Text("السابق") }
                                        Text("صفحة ${safePage + 1} من $totalPages", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = RoyalGold)
                                        OutlinedButton(
                                            enabled = safePage < totalPages - 1,
                                            onClick = { currentPage = (safePage + 1).coerceAtMost(totalPages - 1) }
                                        ) { Text("التالي") }
                                    }
                                }
                            }
                        }

                        // Preset Mixer (#1 - #5000 combinations) + Reset All
                        item {
                            GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                                Text("مولّد توليفات التصميم المتكاملة (#1–#5000)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = RoyalGold)
                                Text(
                                    "يمزج القوالب الحقيقية الجاهزة في توليفة كاملة متناسقة (ألوان + خلفية + أزرار + بطاقات + خط + حركة):",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = presetInput,
                                        onValueChange = { presetInput = it.filter { c -> c.isDigit() }.take(4) },
                                        label = { Text("رقم التوليفة") },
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
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        vm.adminClearMedia(clearLogo = false, clearBg = true)
                                        vm.adminApplyPresetNumber(2)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("استعادة التصميم الملكي الافتراضي", color = RoyalGold, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // TAB 2: الإحصائيات و OTA
                2 -> LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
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
                                "الإقلاع: ${perf.startupMs}ms • استجابة الأزرار: ${perf.avgActionLatencyMs}ms • الذاكرة: ${perf.usedHeapMb}/${perf.maxHeapMb} MB • الشبكة: ${perf.networkType} • قراءات السحابة: ${perf.firestoreReadCount} • الكاش: ${perf.cacheHitCount} • أخطاء: ${perf.errorCount}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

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

                    item {
                        GameCard3D(accent = if (maintenanceOn) RoyalCrimson else RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("وضع الصيانة (إغلاق اللعبة مؤقتاً)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                Switch(checked = maintenanceOn, onCheckedChange = { maintenanceOn = it })
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = maintenanceMsg, onValueChange = { maintenanceMsg = it }, label = { Text("رسالة الصيانة") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = announcementAr, onValueChange = { announcementAr = it }, label = { Text("شريط الإعلان الحي (فارغ للإخفاء)") }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(10.dp))
                            GameButton3D(
                                text = "حفظ إعدادات الصيانة والإعلان",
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

                // TAB 3: اللاعبون والبلاغات
                3 -> LazyColumn(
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
                            Column(Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(u.displayName, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                    VerifiedBadgeIcon(isVerified = u.isVerified, isOwner = u.isOwner, size = 16.dp)
                                    if (u.isOwner) {
                                        Text("(المالك)", fontSize = 10.sp, color = RoyalGold, fontWeight = FontWeight.Bold)
                                    }
                                }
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
                            Spacer(Modifier.height(8.dp))
                            if (!u.isOwner) {
                                Button(
                                    onClick = { vm.adminSetUserVerified(u.uid, !u.isVerified) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (u.isVerified) Color(0xFF334155) else Color(0xFF1D9BF0)
                                    ),
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                                ) {
                                    Text(
                                        if (u.isVerified) "إزالة شارة التوثيق الزرقاء" else "منح شارة التوثيق الزرقاء ✓",
                                        fontSize = 12.sp,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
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

                // TAB 4: الغرف والأسئلة والإشعارات
                4 -> LazyColumn(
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
                                val cats = vm.firebase.questionEngine.categories.map { it.id }
                                items(cats) { c ->
                                    FilterChip(selected = qCat == c, onClick = { qCat = c }, label = { Text(DesignStudioCatalog.arabicCategoryName(c), fontSize = 11.sp) })
                                }
                            }
                            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(
                                    listOf(
                                        "very_easy" to "سهل جداً",
                                        "easy" to "سهل",
                                        "medium" to "متوسط",
                                        "hard" to "صعب",
                                        "very_hard" to "صعب جداً",
                                        "genius" to "العباقرة"
                                    )
                                ) { (d, lbl) ->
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

                    item {
                        var recordingEventKey by remember { mutableStateOf<String?>(null) }
                        val clipCount = remember(recordingEventKey, state.info) { vm.dialectVoice.installedClipCount("iq") }
                        GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                            Text("استوديو تسجيل الصوت العراقي الحقيقي (٦ أحداث)", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = RoyalGold)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "سجّل العبارات بصوت عراقي بشري حقيقي من مايكروفون هاتفك لتصل فوراً لكل اللاعبين بدلاً من محرك TTS العام ($clipCount/6 مقاطع مسجّلة).",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            com.tahaddi.aloqool.service.DialectVoiceManager.ALL_EVENT_KEYS.forEach { evKey ->
                                val isRecThis = recordingEventKey == evKey
                                val hasClip = vm.dialectVoice.findRecordedClip("iq", evKey) != null
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            com.tahaddi.aloqool.service.DialectVoiceManager.eventLabelAr(evKey),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            if (hasClip) "✔ مقطع بشري مسجّل ومنشور" else "يستخدم محرك الجهاز حالياً",
                                            fontSize = 10.sp,
                                            color = if (hasClip) RoyalEmerald else RoyalGold
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { vm.speakDialectFeedback(evKey) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) { Text("▶", fontSize = 11.sp) }
                                    Button(
                                        onClick = {
                                            if (isRecThis) {
                                                recordingEventKey = null
                                                vm.stopAndPublishAdminVoiceClip("iq", evKey)
                                            } else if (recordingEventKey == null) {
                                                if (vm.startAdminVoiceClipRecord("iq", evKey)) {
                                                    recordingEventKey = evKey
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = if (isRecThis) RoyalCrimson else RoyalEmerald),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                    ) {
                                        Text(if (isRecThis) "إيقاف ونشر" else "تسجيل", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        var turnUrlsInput by remember(state.remoteConfig["turnUrls"]) { mutableStateOf(state.remoteConfig["turnUrls"].orEmpty()) }
                        var turnUserInput by remember(state.remoteConfig["turnUsername"]) { mutableStateOf(state.remoteConfig["turnUsername"].orEmpty()) }
                        var turnPassInput by remember(state.remoteConfig["turnCredential"]) { mutableStateOf(state.remoteConfig["turnCredential"].orEmpty()) }
                        GameCard3D(accent = Color(0xFF38BDF8), modifier = Modifier.fillMaxWidth()) {
                            Text("خادم TURN Relay للمكالمات والغرف الصوتية (اختياري لـ 4G/5G)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color(0xFF38BDF8))
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "أدخل بيانات خادم TURN (مثل Metered Free TURN أو Coturn) لتعزيز عبور شبكات الجوال المقيدة NAT فوراً لجميع اللاعبين دون تحديث التطبيق.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = turnUrlsInput,
                                onValueChange = { turnUrlsInput = it },
                                label = { Text("TURN URLs (مثال: turn:a.relay.metered.ca:80)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = turnUserInput,
                                    onValueChange = { turnUserInput = it },
                                    label = { Text("Username") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = turnPassInput,
                                    onValueChange = { turnPassInput = it },
                                    label = { Text("Credential") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    vm.adminSaveRemoteConfig(
                                        mapOf(
                                            "turnUrls" to turnUrlsInput.trim(),
                                            "turnUsername" to turnUserInput.trim(),
                                            "turnCredential" to turnPassInput.trim()
                                        ),
                                        "تم حفظ وتفعيل إعدادات TURN للصوت للجميع فوراً!"
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("حفظ وتفعيل TURN للجميع", color = Color.White, fontWeight = FontWeight.Bold)
                            }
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

                // TAB 5: SYSTEM HEALTH & CRASH MONITOR (Real Cloud + Local Crash, Freeze, Disconnect & Recovery Telemetry)
                5 -> {
                    val mergedHealth = remember(state.adminHealthEvents, localHealthEvents) {
                        (state.adminHealthEvents + localHealthEvents)
                            .associateBy { it.id }
                            .values
                            .sortedByDescending { it.timestampMs }
                    }
                    val healthSummary = remember(mergedHealth) {
                        com.tahaddi.aloqool.service.HealthAnalyticsAggregator.summarize(mergedHealth)
                    }
                    val filteredHealth = remember(mergedHealth, healthFilter) {
                        when (healthFilter) {
                            "CRASH" -> mergedHealth.filter { it.category in setOf("CRASH", "SUDDEN_EXIT") }
                            "FREEZE" -> mergedHealth.filter { it.category == "UI_FREEZE" }
                            "RESUME" -> mergedHealth.filter { it.category == "RESUME_FAILURE" }
                            "NETWORK" -> mergedHealth.filter { it.category == "NETWORK_DISCONNECT" }
                            "SYNC" -> mergedHealth.filter { it.category in setOf("SYNC_CONFLICT", "ENGINE_ERROR", "SCREEN_ERROR") }
                            "RECOVERY" -> mergedHealth.filter { it.category == "RECOVERY_SUCCESS" }
                            else -> mergedHealth
                        }
                    }
                    val timeFmt = remember { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        item {
                            GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text("SYSTEM HEALTH & CRASH MONITOR", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 15.sp)
                                        Text(
                                            "مراقبة حقيقية ومباشرة من محرك GLOBAL GAME HEALTH ENGINE (${mergedHealth.size} سجل)",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        IconButton(onClick = { vm.refreshAdminHealthEvents() }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Default.Refresh, contentDescription = "تحديث", tint = RoyalGold)
                                        }
                                        IconButton(onClick = { showClearHealthConfirm = true }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Default.DeleteSweep, contentDescription = "تنظيف السجل", tint = RoyalCrimson)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                // Live Infrastructure Status Row
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AdminKpiChip(
                                        label = "الاتصال",
                                        value = if (perf.isNetworkOnline) perf.networkType else "منقطع",
                                        color = if (perf.isNetworkOnline) RoyalEmerald else RoyalCrimson,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AdminKpiChip(
                                        label = "الاستجابة",
                                        value = "${perf.avgActionLatencyMs}ms",
                                        color = Color(0xFF38BDF8),
                                        modifier = Modifier.weight(1f)
                                    )
                                    AdminKpiChip(
                                        label = "الذاكرة MB",
                                        value = "${perf.usedHeapMb}/${perf.maxHeapMb}",
                                        color = if (perf.maxHeapMb > 0 && perf.usedHeapMb * 100 / perf.maxHeapMb > 80) RoyalCrimson else RoyalGold,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                // Crash / Freeze / Disconnect KPI Grid
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AdminKpiChip("أعطال حرجة", "${healthSummary.totalCrashes}", RoyalCrimson, Modifier.weight(1f))
                                    AdminKpiChip("خروج مفاجئ", "${healthSummary.suddenExits}", Color(0xFFFB7185), Modifier.weight(1f))
                                    AdminKpiChip("حالات تجمّد", "${healthSummary.uiFreezes}", Color(0xFFF59E0B), Modifier.weight(1f))
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AdminKpiChip("انقطاعات", "${healthSummary.disconnects}", Color(0xFF38BDF8), Modifier.weight(1f))
                                    AdminKpiChip("فشل استكمال", "${healthSummary.resumeFailures}", Color(0xFFA855F7), Modifier.weight(1f))
                                    AdminKpiChip("استعادة ناجحة", "${healthSummary.recoveries}", RoyalEmerald, Modifier.weight(1f))
                                }
                            }
                        }

                        // Top Affected Screens & Games + Resume Failure Causes
                        if (healthSummary.topErrorScreens.isNotEmpty() || healthSummary.topAffectedGames.isNotEmpty() || healthSummary.topResumeFailureReasons.isNotEmpty()) {
                            item {
                                GameCard3D(accent = Color(0xFFF59E0B), modifier = Modifier.fillMaxWidth()) {
                                    Text("تحليل النقاط الأكثر تأثراً", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                                    Spacer(Modifier.height(8.dp))
                                    if (healthSummary.topErrorScreens.isNotEmpty()) {
                                        Text("أكثر الصفحات تسجيلاً للأخطاء:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(4.dp))
                                        healthSummary.topErrorScreens.forEach { (scr, cnt) ->
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("• $scr", fontSize = 12.sp)
                                                Text("$cnt خطأ", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = RoyalCrimson)
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                    }
                                    if (healthSummary.topAffectedGames.isNotEmpty()) {
                                        Text("أكثر الألعاب تأثراً:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(4.dp))
                                        healthSummary.topAffectedGames.forEach { (gm, cnt) ->
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("• $gm", fontSize = 12.sp)
                                                Text("$cnt حدث", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = RoyalGold)
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                    }
                                    if (healthSummary.topResumeFailureReasons.isNotEmpty()) {
                                        Text("أسباب فشل استكمال المباريات:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC084FC))
                                        Spacer(Modifier.height(4.dp))
                                        healthSummary.topResumeFailureReasons.forEach { (rsn, cnt) ->
                                            Text("• ($cnt×) $rsn", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        // Filter Chips
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val filters = listOf(
                                    "ALL" to "الكل (${mergedHealth.size})",
                                    "CRASH" to "أعطال حرجة",
                                    "FREEZE" to "تجمّد",
                                    "RESUME" to "استكمال",
                                    "NETWORK" to "شبكة",
                                    "SYNC" to "تزامن ومحركات",
                                    "RECOVERY" to "استعادة ناجحة"
                                )
                                items(filters, key = { it.first }) { (key, label) ->
                                    FilterChip(
                                        selected = healthFilter == key,
                                        onClick = { healthFilter = key },
                                        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                    )
                                }
                            }
                        }

                        if (filteredHealth.isEmpty()) {
                            item {
                                GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = RoyalEmerald, modifier = Modifier.size(34.dp))
                                        Text("لا توجد أعطال مسجّلة في هذا الفلتر حالياً", fontWeight = FontWeight.ExtraBold, color = RoyalEmerald, fontSize = 14.sp)
                                        Text("أي خطأ أو تجمّد أو تعارض مزامنة يُسجّل هنا فورياً مع الوقت والسبب والإجراء العلاجي", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                    }
                                }
                            }
                        } else {
                            items(filteredHealth, key = { it.id }) { ev ->
                                val badgeColor = when (ev.severity) {
                                    "CRITICAL" -> RoyalCrimson
                                    "ERROR" -> Color(0xFFF97316)
                                    "WARNING" -> RoyalGold
                                    else -> RoyalEmerald
                                }
                                GameCard3D(accent = badgeColor, modifier = Modifier.fillMaxWidth()) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Surface(shape = RoundedCornerShape(8.dp), color = badgeColor.copy(alpha = 0.2f)) {
                                            Text(
                                                "${ev.severity} • ${ev.category}",
                                                color = badgeColor,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 10.sp,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                            )
                                        }
                                        Text(
                                            if (ev.timestampMs > 0L) timeFmt.format(java.util.Date(ev.timestampMs)) else "",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(ev.reason, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "اللعبة: ${ev.gameType} • الشاشة: ${ev.screen} • الإصدار: v${ev.appVersion.ifBlank { "?" }} • الشبكة: ${ev.networkState} • RAM: ${ev.usedHeapMb}/${ev.maxHeapMb}MB",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (ev.userName.isNotBlank() || ev.matchId.isNotBlank()) {
                                        Text(
                                            "المستخدم: ${ev.userName.ifBlank { ev.userId.take(8) }} ${if (ev.matchId.isNotBlank()) "• معرّف المباراة: ${ev.matchId.take(16)}" else ""}",
                                            fontSize = 10.sp,
                                            color = RoyalGold
                                        )
                                    }
                                    if (ev.technicalDetails.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Surface(shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = 0.25f), modifier = Modifier.fillMaxWidth()) {
                                            Text(
                                                ev.technicalDetails,
                                                fontSize = 10.sp,
                                                color = Color(0xFFFCA5A5),
                                                modifier = Modifier.padding(6.dp)
                                            )
                                        }
                                    }
                                    if (ev.recoveryAction.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            "المعالجة التلقائية: ${ev.recoveryAction}",
                                            fontSize = 11.sp,
                                            color = RoyalEmerald,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // TAB 6: AUDIO SEARCH MANAGEMENT (Live Sources Control, FULL_STREAM vs PREVIEW_ONLY Capabilities, Jamendo Client ID, Rejection Reasons & Cloud Library)
                6 -> {
                    val audioTelemetry by com.tahaddi.aloqool.data.local.AudioSearchTelemetry.snapshot.collectAsState()
                    var jamendoKeyInput by remember(state.remoteConfig["jamendoClientId"]) {
                        mutableStateOf(state.remoteConfig["jamendoClientId"].orEmpty())
                    }
                    var addTitle by remember { mutableStateOf("") }
                    var addArtist by remember { mutableStateOf("") }
                    var addAlbum by remember { mutableStateOf("") }
                    var addCategory by remember { mutableStateOf("latmiyat") }
                    var addUrl by remember { mutableStateOf("") }
                    var addArtUrl by remember { mutableStateOf("") }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        item {
                            GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text("AUDIO PROVIDER MANAGER & SEARCH CONTROL", fontWeight = FontWeight.ExtraBold, color = RoyalGold, fontSize = 14.sp)
                                        Text(
                                            "إدارة مصادر التشغيل الكامل (FULL_STREAM) ومراقبة المطابقة والروابط التالفة مباشرة",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { com.tahaddi.aloqool.data.local.AudioSearchTelemetry.resetMetrics() },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Default.DeleteSweep, contentDescription = "تصفير الإحصائيات", tint = RoyalCrimson)
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AdminKpiChip("بث كامل", "${audioTelemetry.totalFullStreamResults}", RoyalEmerald, Modifier.weight(1f))
                                    AdminKpiChip("معاينة 30ث", "${audioTelemetry.totalPreviewOnlyResults}", RoyalGold, Modifier.weight(1f))
                                    AdminKpiChip("تمت ترقيتها", "${audioTelemetry.totalUpgradedFromPreview}", Color(0xFF38BDF8), Modifier.weight(1f))
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AdminKpiChip("جودة المطابقة", "${audioTelemetry.matchQualityPercent}%", RoyalGold, Modifier.weight(1f))
                                    AdminKpiChip("مرفوضة", "${audioTelemetry.totalRejectedResults}", RoyalCrimson, Modifier.weight(1f))
                                    AdminKpiChip("روابط منتهية", "${audioTelemetry.expiredLinks}", Color(0xFFA855F7), Modifier.weight(1f))
                                }
                            }
                        }

                        // Connected Legal Audio Sources with Full Capability Matrix & Live Switches
                        item {
                            GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                                Text("مصادر الصوت المتصلة (FULL_STREAM vs PREVIEW_ONLY)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = RoyalEmerald)
                                Spacer(Modifier.height(8.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    audioTelemetry.sources.forEach { src ->
                                        val statusColor = when (src.status) {
                                            "ONLINE" -> RoyalEmerald
                                            "NEEDS_API_KEY" -> RoyalGold
                                            "DEGRADED" -> Color(0xFFF59E0B)
                                            else -> RoyalCrimson
                                        }
                                        val statusAr = when (src.status) {
                                            "ONLINE" -> "متصل"
                                            "NEEDS_API_KEY" -> "يحتاج مفتاح API"
                                            "DEGRADED" -> "متعثر"
                                            else -> "معطّل"
                                        }
                                        val capColor = if (src.sourceId.streamCapability == com.tahaddi.aloqool.data.local.StreamAvailability.FULL_STREAM) RoyalEmerald else RoyalGold
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(src.sourceId.displayNameAr, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Surface(shape = RoundedCornerShape(5.dp), color = capColor.copy(alpha = 0.2f)) {
                                                            Text(
                                                                src.sourceId.streamCapability.name,
                                                                fontSize = 9.sp,
                                                                color = capColor,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                        Text(
                                                            "الحالة: $statusAr • ${src.lastLatencyMs}ms",
                                                            fontSize = 10.sp,
                                                            color = statusColor,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                    Text(
                                                        "مقبول: ${src.acceptedCount} • مرفوض: ${src.rejectedCount} • ${if (src.sourceId.urlsExpire) "روابط مؤقتة" else "روابط دائمة"} • ${src.sourceId.rateLimitNoteAr}",
                                                        fontSize = 9.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                    if (src.lastError.isNotBlank()) {
                                                        Text("آخر خطأ: ${src.lastError}", fontSize = 9.sp, color = RoyalCrimson, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    }
                                                }
                                                Switch(
                                                    checked = src.enabled,
                                                    onCheckedChange = { newVal ->
                                                        com.tahaddi.aloqool.data.local.AudioSearchTelemetry.setSourceEnabledLocal(src.sourceId, newVal)
                                                        vm.adminSaveRemoteConfig(
                                                            mapOf(src.sourceId.configKey to newVal.toString()),
                                                            "${if (newVal) "تم تفعيل" else "تم تعطيل"} ${src.sourceId.displayNameAr} للجميع!"
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Optional Jamendo API v3 Client ID Config (Activates 600K+ CC Full-Length Music Live!)
                        item {
                            GameCard3D(accent = Color(0xFF38BDF8), modifier = Modifier.fillMaxWidth()) {
                                Text("تفعيل Jamendo API v3 (اختياري — بث كامل CC)", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color(0xFF38BDF8))
                                Text(
                                    "إذا أنشأت مفتاح Client ID مجاني من devportal.jamendo.com، ضعه هنا لتفعيل مئات الآلاف من المعزوفات والموسيقى الكاملة فوراً لجميع اللاعبين دون تحديث التطبيق.",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = jamendoKeyInput,
                                    onValueChange = { jamendoKeyInput = it },
                                    label = { Text("Jamendo Client ID") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(6.dp))
                                Button(
                                    onClick = {
                                        vm.adminSaveRemoteConfig(
                                            mapOf("jamendoClientId" to jamendoKeyInput.trim()),
                                            "تم حفظ مفتاح Jamendo وتفعيله للجميع!"
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("حفظ وتفعيل Jamendo للجميع", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Rejection Reasons Breakdown & Top Searched Queries
                        if (audioTelemetry.rejectionBreakdown.isNotEmpty() || audioTelemetry.topQueries.isNotEmpty()) {
                            item {
                                GameCard3D(accent = Color(0xFFF59E0B), modifier = Modifier.fillMaxWidth()) {
                                    Text("تقارير دقة المطابقة وأسباب الرفض", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = RoyalGold)
                                    Spacer(Modifier.height(8.dp))
                                    if (audioTelemetry.rejectionBreakdown.isNotEmpty()) {
                                        Text("أسباب رفض النتائج غير الصالحة / العشوائية:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(4.dp))
                                        audioTelemetry.rejectionBreakdown.forEach { (reasonAr, count) ->
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("• $reasonAr", fontSize = 11.sp, modifier = Modifier.weight(1f))
                                                Text("$count", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = RoyalCrimson)
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                    }
                                    if (audioTelemetry.topQueries.isNotEmpty()) {
                                        Text("أكثر عبارات البحث استخداماً:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(4.dp))
                                        audioTelemetry.topQueries.forEach { (qStr, count) ->
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("• $qStr", fontSize = 11.sp, modifier = Modifier.weight(1f))
                                                Text("${count}×", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = RoyalEmerald)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Owner Cloud Full-Length Track Publisher
                        item {
                            GameCard3D(accent = RoyalPurple, modifier = Modifier.fillMaxWidth()) {
                                Text("إضافة مقطع كامل مرخّص للمكتبة السحابية", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = RoyalGold)
                                Text(
                                    "يُفحص الرابط تلقائياً (HTTP + ترويسة صوتية) قبل النشر الفوري لجميع اللاعبين (${state.cloudAudioTracks.size} مقطع سحابي حالياً)",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(value = addTitle, onValueChange = { addTitle = it }, label = { Text("عنوان الأغنية / اللطمية / القصيدة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedTextField(value = addArtist, onValueChange = { addArtist = it }, label = { Text("الفنان / الرادود") }, singleLine = true, modifier = Modifier.weight(1f))
                                    OutlinedTextField(value = addAlbum, onValueChange = { addAlbum = it }, label = { Text("الألبوم (اختياري)") }, singleLine = true, modifier = Modifier.weight(1f))
                                }
                                Spacer(Modifier.height(6.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    items(com.tahaddi.aloqool.data.local.SmartAudioDiscoveryEngine.AUDIO_CATEGORIES_15, key = { it.first }) { (catId, catLabel) ->
                                        FilterChip(
                                            selected = addCategory == catId,
                                            onClick = { addCategory = catId },
                                            label = { Text(catLabel, fontSize = 10.sp) }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                OutlinedTextField(value = addUrl, onValueChange = { addUrl = it }, label = { Text("رابط HTTPS مباشر لملف MP3 / M4A / OGG") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Spacer(Modifier.height(6.dp))
                                OutlinedTextField(value = addArtUrl, onValueChange = { addArtUrl = it }, label = { Text("رابط صورة الغلاف (اختياري HTTPS)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        vm.adminAddLicensedAudioTrack(addTitle, addArtist, addAlbum, addCategory, addUrl, addArtUrl)
                                        addTitle = ""; addArtist = ""; addAlbum = ""; addUrl = ""; addArtUrl = ""
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("فحص ونشر المقطع للجميع", color = Color.White, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }

                        // Live Audio Discovery & Validation Log
                        if (audioTelemetry.recentEvents.isNotEmpty()) {
                            item {
                                GameCard3D(accent = RoyalBlue, modifier = Modifier.fillMaxWidth()) {
                                    Text("سجل أحداث البحث والتشغيل الصوتي (${audioTelemetry.recentEvents.size})", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color(0xFF93C5FD))
                                    Spacer(Modifier.height(6.dp))
                                    audioTelemetry.recentEvents.take(15).forEach { evLine ->
                                        Text("• $evLine", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearHealthConfirm) {
        AlertDialog(
            onDismissRequest = { showClearHealthConfirm = false },
            title = { Text("تنظيف سجلات صحة النظام؟", fontWeight = FontWeight.ExtraBold) },
            text = { Text("سيتم حذف سجلات الأعطال والمزامنة السابقة من لوحة المراقبة بعد مراجعتها.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalCrimson),
                    onClick = {
                        showClearHealthConfirm = false
                        vm.clearAdminHealthEvents()
                    }
                ) { Text("تنظيف السجل", color = Color.White, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showClearHealthConfirm = false }) { Text("إلغاء") } }
        )
    }

    // Interactive Icon Crop / Zoom / Position Editor Dialog
    state.pendingIconCropUri?.let { uri ->
        IconCropEditorDialog(
            sourceUri = uri,
            appTitle = state.customAppTitle ?: "تحدّي العقول",
            onApprove = { cropped -> vm.adminApproveCroppedIcon(cropped, notifyPlayers = notifyOnIconChange) },
            onCancel = { vm.dismissIconCropEditor() }
        )
    }

    // Current Icon Full Preview Dialog
    if (showCurrentIconPreview) {
        AlertDialog(
            onDismissRequest = { showCurrentIconPreview = false },
            title = { Text("معاينة الهوية والأيقونة الحالية", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppLogo3D(size = 128.dp, customLogoUri = state.customLogoUri)
                    Text(state.customAppTitle ?: "تحدّي العقول", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = RoyalGold)
                    Text("إصدار الهوية السحابية: #${state.identityVersion}", fontSize = 12.sp, color = RoyalEmerald)
                }
            },
            confirmButton = {
                Button(onClick = { showCurrentIconPreview = false }) { Text("إغلاق") }
            }
        )
    }

    // New Cloud Custom Template Upload Dialog (from phone gallery)
    state.pendingTemplatePhotoUri?.let { uri ->
        CustomTemplateUploadDialog(
            photoUri = uri,
            loading = state.loading,
            onSubmit = { name, desc, cat ->
                vm.adminCreateCustomTemplate(uri, name, desc, cat)
            },
            onDismiss = { vm.dismissNewTemplateDraft() }
        )
    }

    // Manage / Edit / Preview / Apply Cloud Custom Template Dialog
    managingCustomTemplate?.let { item ->
        CustomTemplateManageDialog(
            item = item,
            onApply = { vm.applyCustomTemplate(item) },
            onSaveEdit = { n, d, ord, pub -> vm.adminEditCustomTemplate(item.id, n, d, ord, pub) },
            onDelete = { vm.adminDeleteCustomTemplate(item.id) },
            onDismiss = { managingCustomTemplate = null }
        )
    }

    // Large Visual Built-In Template Preview Dialog
    previewingItem?.let { item ->
        VisualTemplatePreviewDialog(
            item = item,
            isFavorite = state.favoriteTemplateIds.contains(item.id),
            canUndo = state.previousDesignBackup != null,
            customLogoUri = state.customLogoUri,
            onToggleFavorite = { vm.toggleFavoriteTemplate(item.id) },
            onApply = {
                val updates: Map<String, Any> = item.configUpdates.mapValues { it.value }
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

private fun launcherIconResFor(key: String): Int = when (key) {
    "ANON_CODER" -> R.drawable.ic_launcher_anon_3d
    "CYBER_NEON" -> R.drawable.ic_launcher_cyber_3d
    "ESPORTS_FIRE" -> R.drawable.ic_launcher_esports_3d
    "EMERALD_PRO" -> R.drawable.ic_launcher_emerald_3d
    "IOS_MINIMAL" -> R.drawable.ic_launcher_ios_3d
    "OBSIDIAN_VIP" -> R.drawable.ic_launcher_obsidian_3d
    "COSMIC_MIND" -> R.drawable.ic_launcher_cosmic_3d
    else -> R.drawable.app_logo_3d
}

@Composable
private fun AdminKpiChip(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = color)
            Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}
