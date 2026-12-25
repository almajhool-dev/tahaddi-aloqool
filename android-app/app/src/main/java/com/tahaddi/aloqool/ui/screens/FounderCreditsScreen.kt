package com.tahaddi.aloqool.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.BuildConfig
import com.tahaddi.aloqool.ui.theme.*
import java.net.URLEncoder

/**
 * Pure Kotlin Direct Official Owner WhatsApp Support Link Builder (JVM Unit-Testable).
 * Opens official WhatsApp app (or browser fallback via `https://wa.me/966598052773`) with a pre-filled
 * polite Arabic message — NEVER auto-sends without the user pressing Send inside WhatsApp!
 */
object OwnerSupportLinks {
    const val OWNER_WHATSAPP_DISPLAY = "+966598052773"
    const val OWNER_WHATSAPP_DIGITS = "966598052773"
    const val DEFAULT_SUPPORT_MESSAGE_AR =
        "السلام عليكم، أستخدم تطبيق تحدي العقول وأحتاج إلى مساعدة بخصوص التطبيق"

    fun messageForTopic(topic: String): String = when (topic.uppercase()) {
        "BUG" -> "$DEFAULT_SUPPORT_MESSAGE_AR — أرغب بالإبلاغ عن مشكلة:"
        "FEATURE" -> "$DEFAULT_SUPPORT_MESSAGE_AR — لدي اقتراح لميزة جديدة:"
        "NOTE" -> "$DEFAULT_SUPPORT_MESSAGE_AR — لدي ملاحظة بخصوص اللعبة:"
        else -> DEFAULT_SUPPORT_MESSAGE_AR
    }

    fun buildWhatsAppUrl(topic: String = "GENERAL"): String {
        val encoded = URLEncoder.encode(messageForTopic(topic), "UTF-8").replace("+", "%20")
        return "https://wa.me/$OWNER_WHATSAPP_DIGITS?text=$encoded"
    }

    fun openWhatsAppSupport(context: Context, topic: String = "GENERAL") {
        val url = buildWhatsAppUrl(topic)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

/**
 * Reusable «تواصل مع مالك اللعبة» WhatsApp Direct Support Card (used in BOTH Settings & Support/Founder screen).
 */
@Composable
fun OwnerWhatsAppSupportCard(
    language: String = "ar",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    GameCard3D(accent = RoyalEmerald, modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF25D366).copy(alpha = 0.22f))
                        .border(1.5.dp, Color(0xFF25D366), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.SupportAgent, contentDescription = null, tint = Color(0xFF25D366), modifier = Modifier.size(24.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        tr(language, "تواصل مع مالك اللعبة", "Contact Game Owner"),
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF25D366),
                        fontSize = 15.sp
                    )
                    Text(
                        tr(
                            language,
                            "دعم مباشر عبر واتساب الرسمي (${OwnerSupportLinks.OWNER_WHATSAPP_DISPLAY}) — رسالة جاهزة ويمكنك تعديلها قبل الإرسال",
                            "Direct official WhatsApp support (${OwnerSupportLinks.OWNER_WHATSAPP_DISPLAY})"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            GameButton3D(
                text = tr(language, "التواصل عبر واتساب المباشر", "Contact via WhatsApp"),
                icon = Icons.Default.Forum,
                topColor = Color(0xFF34D399),
                bottomColor = Color(0xFF16A34A),
                lipColor = Color(0xFF14532D),
                textColor = Color.White,
                onClick = { OwnerSupportLinks.openWhatsAppSupport(context, "GENERAL") },
                modifier = Modifier.fillMaxWidth(),
                height = 48.dp
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { OwnerSupportLinks.openWhatsAppSupport(context, "BUG") },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(tr(language, "الإبلاغ عن مشكلة", "Report Bug"), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { OwnerSupportLinks.openWhatsAppSupport(context, "FEATURE") },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(tr(language, "اقتراح ميزة", "Suggest Feature"), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { OwnerSupportLinks.openWhatsAppSupport(context, "NOTE") },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(tr(language, "إرسال ملاحظة", "Send Note"), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Official Founder, Owner, Direct Support & Game Information Screen.
 * Showcases the verified founder identity ("المبرمج المجهول" — "محمد حمزه هاشم"),
 * direct WhatsApp support (+966598052773), platform security & privacy policy, and data retention info.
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
                title = { Text(LocalizationEngine.t(language, "founder_credits", "المطورون والدعم ومعلومات اللعبة"), fontWeight = FontWeight.ExtraBold) },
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
                        Text("تحدّي العقول — GLOBAL GAME PLATFORM", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = RoyalGold)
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

            // Direct Official WhatsApp Support Card (+966598052773)
            item {
                OwnerWhatsAppSupportCard(language = language)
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
