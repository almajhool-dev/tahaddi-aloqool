package com.tahaddi.aloqool.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.BuildConfig
import com.tahaddi.aloqool.ui.theme.*

/**
 * Official Founder, Owner & Game Information Screen.
 * Showcases the verified founder identity ("المبرمج المجهول" — "محمد حمزه هاشم"),
 * platform security & privacy policy, data retention, and account control info.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FounderCreditsScreen(
    language: String,
    customLogoUri: String?,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(LocalizationEngine.t(language, "founder_credits", "المطورون ومعلومات اللعبة"), fontWeight = FontWeight.ExtraBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            item {
                GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AppLogo3D(size = 82.dp, customLogoUri = customLogoUri)
                        Spacer(Modifier.height(10.dp))
                        Text("تحدّي العقول — GLOBAL EDITION", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = RoyalGold)
                        Text("الإصدار الرسمي v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Official Verified Founder & Owner Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF0F172A))))
                        .border(1.8.dp, RoyalGold, RoundedCornerShape(22.dp))
                        .padding(18.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(70.dp)
                                .clip(CircleShape)
                                .background(RoyalGold.copy(alpha = 0.2f))
                                .border(2.dp, RoyalGold, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(38.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RoyalGold.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, RoyalGold)
                        ) {
                            Text(
                                "المالك والمؤسس الموثّق رسمياً",
                                color = RoyalGold,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text("المبرمج المجهول", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        Text("محمد حمزه هاشم", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = RoyalGoldLight)
                        Text(
                            "مالك منصة «تحدّي العقول» ومؤسسها ومبرمجها",
                            fontSize = 13.sp,
                            color = Color(0xFFCBD5E1),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Security, Privacy & Data Policy Card
            item {
                GameCard3D(accent = RoyalEmerald, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = RoyalEmerald)
                        Text("سياسة الخصوصية وحماية البيانات", fontWeight = FontWeight.ExtraBold, color = RoyalEmerald, fontSize = 15.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "• جميع الاتصالات مشفّرة بالكامل عبر TLS/HTTPS وتعتمد مصادقة Google وFirebase الرسمية.\n" +
                            "• البريد الإلكتروني ورمز المصادقة الثنائية (2FA) مخفيان عن بقية اللاعبين بقواعد خادم صارمة.\n" +
                            "• صلاحيات المالك موثّقة على مستوى السيرفر ولا يمكن تقليدها من الواجهة.\n" +
                            "• يتم التحقق تلقائياً من بصمة SHA-256 وشهادة التوقيع الرقمي لأي تحديث قبل تثبيته.\n" +
                            "• يمكنك طلب حذف حسابك وبياناتك في أي وقت من الإعدادات أو عبر إدارة المنصة.",
                        fontSize = 12.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
