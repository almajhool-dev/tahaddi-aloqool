package com.tahaddi.aloqool.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.tahaddi.aloqool.data.local.*
import com.tahaddi.aloqool.service.NotificationHelper
import com.tahaddi.aloqool.service.Sfx150Catalog
import com.tahaddi.aloqool.service.VoiceStudioCatalog
import com.tahaddi.aloqool.ui.GameViewModel
import com.tahaddi.aloqool.ui.theme.*
import kotlinx.coroutines.launch

/**
 * =========================================================================
 * 1. VOICE STUDIO SCREEN (Section 3 — Personal Real Voice Clips, ZERO AI!)
 * =========================================================================
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceStudioScreen(
    vm: GameViewModel,
    onPickAudioFile: (gameScope: String, eventId: String) -> Unit,
    onBack: () -> Unit
) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val uid = state.user?.id.orEmpty()
    var selectedScope by remember { mutableStateOf("ALL") }
    var recordingEventId by remember { mutableStateOf<String?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    val rev = state.voiceStudioRevision

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) statusBanner = "يرجى منح إذن المايكروفون لتسجيل بصمتك الصوتية."
    }

    DisposableEffect(Unit) {
        onDispose {
            if (recordingEventId != null) {
                vm.voiceStudio.stopRecording(save = false)
            }
            vm.voiceStudio.stopPlayback()
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("VOICE STUDIO — استوديو صوتك الشخصي", fontWeight = FontWeight.Black, fontSize = 17.sp)
                        Text("سجّل بصمتك الحقيقية أو ارفع MP3/WAV/M4A/AAC لكل حدث", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    TextButton(onClick = {
                        vm.voiceStudio.resetAllForUser(uid)
                        vm.notifyVoiceStudioChanged()
                        statusBanner = "تمت استعادة جميع الأصوات الافتراضية."
                    }) {
                        Text("استعادة الافتراضي", color = RoyalCrimson, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xCC0D1428))
            )
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(horizontal = 14.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "intro_$rev") {
                val configured = remember(uid, rev) { vm.voiceStudio.listConfiguredCount(uid) }
                GameCard3D(accent = Color(0xFF38BDF8)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Mic, contentDescription = null, tint = Color(0xFF38BDF8))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "أصواتك الحقيقية بدون أي تعديل ذكاء اصطناعي",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "المقاطع المخصّصة حالياً لحسابك: $configured مقطع. عند تخصيص أي حدث، سيتم تشغيل صوتك مباشرة بدلاً من الصوت الافتراضي.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val bannerMsg = statusBanner
                        if (!bannerMsg.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(bannerMsg, color = RoyalGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VoiceStudioCatalog.gameScopes.forEach { (scopeId, labelAr) ->
                        FilterChip(
                            selected = selectedScope == scopeId,
                            onClick = { selectedScope = scopeId },
                            label = { Text(labelAr, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }

            items(VoiceStudioCatalog.events, key = { "${selectedScope}_${it.id}_$rev" }) { ev ->
                val hasCustom = vm.voiceStudio.hasCustomClip(uid, selectedScope, ev.id)
                val isRecThis = recordingEventId == ev.id
                GameCard3D(accent = if (hasCustom) RoyalEmerald else MaterialTheme.colorScheme.primary) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.titleAr, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                Text(ev.exampleAr, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Surface(
                                color = if (hasCustom) RoyalEmerald.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = if (hasCustom) "مخصّص بصوتك ✓" else "افتراضي",
                                    color = if (hasCustom) RoyalEmerald else Color(0xFF94A3B8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (isRecThis) {
                                        val saved = vm.voiceStudio.stopRecording(save = true)
                                        recordingEventId = null
                                        vm.notifyVoiceStudioChanged()
                                        statusBanner = if (saved != null) "تم حفظ تسجيلك الصوتي لحدث «${ev.titleAr}»!"
                                        else "التسجيل قصير جداً — حاول مرة أخرى."
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        } else {
                                            val started = vm.voiceStudio.startRecording(uid, selectedScope, ev.id)
                                            if (started) {
                                                recordingEventId = ev.id
                                                statusBanner = "جاري التسجيل لـ «${ev.titleAr}»... اضغط إيقاف عند الانتهاء."
                                            } else {
                                                statusBanner = "تعذّر فتح المايكروفون حالياً."
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isRecThis) RoyalCrimson else RoyalBlue
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(if (isRecThis) Icons.Default.Stop else Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isRecThis) "إيقاف وحفظ" else "سجّل", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { onPickAudioFile(selectedScope, ev.id) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("رفع ملف", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }

                            if (hasCustom) {
                                IconButton(
                                    onClick = { vm.voiceStudio.previewSlot(uid, selectedScope, ev.id) },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(RoyalEmerald.copy(alpha = 0.2f))
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "معاينة", tint = RoyalEmerald)
                                }
                                IconButton(
                                    onClick = {
                                        vm.voiceStudio.deleteClip(uid, selectedScope, ev.id)
                                        vm.notifyVoiceStudioChanged()
                                        statusBanner = "تم حذف الصوت المخصّص لـ «${ev.titleAr}»."
                                    },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(RoyalCrimson.copy(alpha = 0.2f))
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف", tint = RoyalCrimson)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * =========================================================================
 * 2. 150-SOUND BUTTON & GAME SFX LIBRARY SCREEN (Section 4)
 * =========================================================================
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sfx150LibraryScreen(
    vm: GameViewModel,
    onBack: () -> Unit
) {
    val state by vm.state.collectAsState()
    var selectedCat by remember { mutableStateOf("clicks") }
    var selectedAction by remember { mutableStateOf("button_click") }
    var search by remember { mutableStateOf("") }
    var volume by remember { mutableFloatStateOf(vm.sfx150.masterVolume) }
    var sfxOn by remember { mutableStateOf(vm.sfx150.sfxEnabled) }
    val rev = state.sfxLibraryRevision

    val assignedId = remember(selectedAction, rev) { vm.sfx150.getAssignedPresetId(selectedAction) }
    val filtered = remember(selectedCat, search) {
        val base = if (search.isNotBlank()) Sfx150Catalog.all150 else Sfx150Catalog.byCategory(selectedCat)
        if (search.isBlank()) base else base.filter { it.titleAr.contains(search.trim(), ignoreCase = true) || it.id.contains(search.trim(), ignoreCase = true) }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("مكتبة 150 مؤثر صوتي للأزرار والألعاب", fontWeight = FontWeight.Black, fontSize = 16.sp)
                        Text("10 تصنيفات × 15 مؤثراً فورياً مع منع التداخل", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    TextButton(onClick = {
                        vm.sfx150.resetDefaults()
                        volume = vm.sfx150.masterVolume
                        sfxOn = vm.sfx150.sfxEnabled
                        vm.notifySfxChanged()
                    }) {
                        Text("افتراضي", color = RoyalGold, fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xCC0D1428))
            )
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(horizontal = 14.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                GameCard3D(accent = RoyalGold) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("تفعيل مؤثرات الأزرار والألعاب", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Switch(
                                checked = sfxOn,
                                onCheckedChange = {
                                    sfxOn = it
                                    vm.sfx150.sfxEnabled = it
                                    vm.notifySfxChanged()
                                }
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("مستوى الصوت الرئيسي: ${(volume * 100).toInt()}%", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Slider(
                            value = volume,
                            onValueChange = {
                                volume = it
                                vm.sfx150.masterVolume = it
                            }
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("اختر الحدث الذي تريد تخصيص صوته:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Sfx150Catalog.assignableActions.forEach { (actKey, actLabel) ->
                                FilterChip(
                                    selected = selectedAction == actKey,
                                    onClick = { selectedAction = actKey },
                                    label = { Text(actLabel, fontSize = 11.sp) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "المؤثر المعيّن حالياً لهذا الحدث: ${Sfx150Catalog.byId(assignedId)?.titleAr ?: assignedId} (#${assignedId.removePrefix("sfx_")})",
                            fontSize = 11.sp,
                            color = RoyalEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("ابحث بين الـ 150 مؤثراً...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Sfx150Catalog.categories.forEach { (catId, catName) ->
                        FilterChip(
                            selected = selectedCat == catId,
                            onClick = { selectedCat = catId },
                            label = { Text(catName, fontSize = 12.sp) }
                        )
                    }
                }
            }

            items(filtered, key = { it.id }) { preset ->
                val isAssigned = assignedId == preset.id
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isAssigned) RoyalEmerald.copy(alpha = 0.16f) else Color(0xCC141C34),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (isAssigned) RoyalEmerald else Color.White.copy(alpha = 0.08f),
                            RoundedCornerShape(14.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(RoyalBlue.copy(alpha = 0.25f))
                                .clickable { vm.sfx150.playPresetById(preset.id, ignoreDebounce = true) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "تشغيل", tint = Color(0xFF38BDF8))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "#${preset.number} • ${preset.titleAr}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                "${preset.waveform} • ${preset.durationMs}ms",
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                        Button(
                            onClick = {
                                vm.sfx150.assignPresetToAction(selectedAction, preset.id)
                                vm.sfx150.playPresetById(preset.id, ignoreDebounce = true)
                                vm.notifySfxChanged()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isAssigned) RoyalEmerald else RoyalGold
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                if (isAssigned) "مُعيّن ✓" else "تعيين",
                                color = Color.Black,
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * =========================================================================
 * 3. 150-CHAT-WALLPAPERS GALLERY SCREEN (Section 9)
 * =========================================================================
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatWallpaperGalleryScreen(
    vm: GameViewModel,
    targetPairId: String?,
    onPickCustomPhoto: (pairId: String?) -> Unit,
    onBack: () -> Unit
) {
    val state by vm.state.collectAsState()
    var selectedCat by remember { mutableStateOf("all") }
    var previewSpec by remember { mutableStateOf<ChatWallpaperSpec?>(null) }
    val rev = state.directChatWallpaperRevision
    val activeId = remember(targetPairId, rev) {
        if (!targetPairId.isNullOrBlank()) vm.chatWallpapers.getChatWallpaperId(targetPairId)
        else vm.chatWallpapers.getGlobalWallpaperId()
    }
    val list = remember(selectedCat) { ChatWallpaperCatalog.byCategory(selectedCat) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("مكتبة خلفيات المحادثات (150 خلفية)", fontWeight = FontWeight.Black, fontSize = 16.sp)
                        Text(
                            if (!targetPairId.isNullOrBlank()) "اختر خلفية لهذه المحادثة أو للجميع"
                            else "اختر خلفية افتراضية لجميع محادثاتك",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    TextButton(onClick = {
                        if (!targetPairId.isNullOrBlank()) vm.chatWallpapers.clearChatWallpaper(targetPairId)
                        else vm.chatWallpapers.resetAll()
                        vm.notifyWallpaperChanged()
                    }) {
                        Text("افتراضي", color = RoyalCrimson, fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xCC0D1428))
            )
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(horizontal = 12.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onPickCustomPhoto(targetPairId) },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("رفع صورة من معرض هاتفي", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ChatWallpaperCatalog.categories.forEach { (catId, label) ->
                    FilterChip(
                        selected = selectedCat == catId,
                        onClick = { selectedCat = catId },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 110.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(list, key = { it.id }) { spec ->
                    val isSelected = spec.id == activeId
                    Box(
                        modifier = Modifier
                            .aspectRatio(0.68f)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) RoyalEmerald else Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { previewSpec = spec }
                    ) {
                        ChatWallpaperCanvas(spec = spec, modifier = Modifier.fillMaxSize())
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.58f))
                                .padding(horizontal = 5.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "#${spec.number} ${spec.titleAr}",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(RoyalEmerald),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("✓", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
    }

    // Live Full Chat Preview Modal before applying
    previewSpec?.let { spec ->
        Dialog(onDismissRequest = { previewSpec = null }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(470.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.5.dp, Color(spec.accent), RoundedCornerShape(22.dp))
            ) {
                ChatWallpaperCanvas(spec = spec, modifier = Modifier.fillMaxSize())
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(color = Color.Black.copy(alpha = 0.55f), shape = RoundedCornerShape(12.dp)) {
                        Text(
                            "#${spec.number} • ${spec.titleAr}",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            color = Color(0xE01E293B),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                "أهلاً صديقي! جاهز لجولة تحدّي العقول الآن؟",
                                color = Color.White,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Surface(
                                color = Color(0xE6047857),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(
                                    "أكيد جاهز! الخلفية الجديدة فخمة جداً ✓✓",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!targetPairId.isNullOrBlank()) {
                            Button(
                                onClick = {
                                    vm.chatWallpapers.setChatWallpaperId(targetPairId, spec.id)
                                    vm.notifyWallpaperChanged()
                                    previewSpec = null
                                    onBack()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("تطبيق لهذه المحادثة فقط", fontWeight = FontWeight.Black)
                            }
                        }
                        Button(
                            onClick = {
                                vm.chatWallpapers.setGlobalWallpaperId(spec.id)
                                vm.notifyWallpaperChanged()
                                previewSpec = null
                                onBack()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RoyalGold),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("تطبيق لجميع المحادثات", color = Color.Black, fontWeight = FontWeight.Black)
                        }
                        TextButton(
                            onClick = { previewSpec = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("إغلاق المعاينة", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

/**
 * =========================================================================
 * 4. GLOBAL SERVERS, LIVE PING DIAGNOSTICS, PRIVACY & NOTIFICATIONS SCREEN
 * =========================================================================
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalServersAndPrivacyScreen(
    vm: GameViewModel,
    onBack: () -> Unit
) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = state.user

    var selectedRegion by remember(user?.preferredServerRegion) {
        mutableStateOf(user?.preferredServerRegion ?: "AUTO")
    }
    var readReceipts by remember(user?.readReceiptsEnabled) {
        mutableStateOf(user?.readReceiptsEnabled ?: true)
    }
    var showLastSeen by remember(user?.showLastSeen) {
        mutableStateOf(user?.showLastSeen ?: true)
    }
    var muteCalls by remember { mutableStateOf(NotificationHelper.isCategoryMuted(context, "calls")) }
    var muteMessages by remember { mutableStateOf(NotificationHelper.isCategoryMuted(context, "messages")) }
    var muteSocial by remember { mutableStateOf(NotificationHelper.isCategoryMuted(context, "social")) }
    var muteGeneral by remember { mutableStateOf(NotificationHelper.isCategoryMuted(context, "general")) }

    var pingResults by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var testingPing by remember { mutableStateOf(false) }

    fun runRealPingCheck() {
        scope.launch {
            testingPing = true
            val map = mutableMapOf<String, Long>()
            for (svc in GlobalServerRegistry.activeLiveServices) {
                map[svc.id] = GlobalServerRegistry.measureRealPingMs(svc.probeUrl)
            }
            pingResults = map
            testingPing = false
        }
    }

    LaunchedEffect(Unit) { runRealPingCheck() }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("السيرفرات العالمية، الإشعارات والخصوصية", fontWeight = FontWeight.Black, fontSize = 16.sp)
                        Text("خريطة البنية التحتية الحقيقية • فحص زمن الاستجابة المباشر", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xCC0D1428))
            )
        }
    ) { pad ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad)
                .padding(horizontal = 14.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Matchmaking Region Selector
            item {
                GameCard3D(accent = Color(0xFF38BDF8)) {
                    Column {
                        Text("منطقة اللعب والمطابقة السريعة", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "اختيار المنطقة يحسّن سرعة المطابقة واللغة القريبة منك — ولا يمنعك أبداً من اللعب أو المحادثة مع أصدقائك في أي دولة بالعالم!",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        GlobalServerRegistry.regions.forEach { reg ->
                            val isSel = selectedRegion.equals(reg.code, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) Color(0xFF38BDF8).copy(alpha = 0.16f) else Color.Transparent)
                                    .clickable {
                                        selectedRegion = reg.code
                                        vm.updatePrivacyAndServerPrefs(preferredServerRegion = reg.code)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = isSel, onClick = {
                                    selectedRegion = reg.code
                                    vm.updatePrivacyAndServerPrefs(preferredServerRegion = reg.code)
                                })
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(reg.nameAr, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(reg.coverageAr, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Live Honest Infrastructure Map + Real Measured HTTPS Ping
            item {
                GameCard3D(accent = RoyalEmerald) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("الخوادم والخدمات النشطة فعلياً الآن", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            TextButton(onClick = { if (!testingPing) runRealPingCheck() }) {
                                Text(if (testingPing) "جاري الفحص..." else "فحص Ping الآن", color = RoyalEmerald, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        GlobalServerRegistry.activeLiveServices.forEach { svc ->
                            val ms = pingResults[svc.id]
                            val pingLabel = when {
                                ms == null -> "..."
                                ms < 0L -> "غير متصل"
                                else -> "${ms}ms"
                            }
                            val pingColor = when {
                                ms == null -> Color(0xFF94A3B8)
                                ms in 1..250 -> RoyalEmerald
                                ms in 251..650 -> RoyalGold
                                else -> RoyalCrimson
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.05f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(svc.layerAr, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(pingLabel, color = pingColor, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                    }
                                    Text(svc.provider, fontSize = 11.sp, color = Color(0xFF38BDF8))
                                    Text(svc.freeTierLimitAr, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            // 3. WhatsApp Privacy Settings
            item {
                GameCard3D(accent = RoyalGold) {
                    Column {
                        Text("خصوصية المحادثات والظهور", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("مؤشرات قراءة الرسائل (الصحين الزرقاء)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("عند التعطيل يظهر «تم التسليم» فقط بدلاً من «تمت القراءة»", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = readReceipts,
                                onCheckedChange = {
                                    readReceipts = it
                                    vm.updatePrivacyAndServerPrefs(readReceiptsEnabled = it)
                                }
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = Color.White.copy(alpha = 0.08f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("إظهار وقت «آخر ظهور» للأصدقاء", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("يمكنك إخفاء وقت نشاطك عن الآخرين في أي وقت", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = showLastSeen,
                                onCheckedChange = {
                                    showLastSeen = it
                                    vm.updatePrivacyAndServerPrefs(showLastSeen = it)
                                }
                            )
                        }
                    }
                }
            }

            // 4. Per-Channel Notification Mute Controls
            item {
                GameCard3D(accent = RoyalPurple) {
                    Column {
                        Text("إدارة قنوات الإشعارات والتنبيهات", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        Spacer(Modifier.height(6.dp))
                        listOf(
                            Triple("calls", "كتم إشعارات المكالمات الواردة", muteCalls),
                            Triple("messages", "كتم إشعارات الرسائل الخاصة", muteMessages),
                            Triple("social", "كتم إشعارات الصداقة والدعوات", muteSocial),
                            Triple("general", "كتم الإشعارات العامة والإنجازات", muteGeneral)
                        ).forEach { (key, label, isMuted) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Switch(
                                    checked = isMuted,
                                    onCheckedChange = { next ->
                                        NotificationHelper.setCategoryMuted(context, key, next)
                                        when (key) {
                                            "calls" -> muteCalls = next
                                            "messages" -> muteMessages = next
                                            "social" -> muteSocial = next
                                            "general" -> muteGeneral = next
                                        }
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "ملاحظة شفافة: الإشعارات الفورية تعمل تلقائياً أثناء فتح التطبيق أو عمله بالخلفية عبر Firestore. لتسليم Push عند الإغلاق التام للتطبيق يتطلب تشغيل وسيط FCM المجاني (server/fcm-relay) بمفتاح خدمة Firebase.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
