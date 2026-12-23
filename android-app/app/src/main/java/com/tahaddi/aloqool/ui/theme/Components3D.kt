package com.tahaddi.aloqool.ui.theme

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tahaddi.aloqool.R

/**
 * Tactile 3D Raised Game Button with glossy gradient top, beveled 3D depth lip,
 * and smooth press-down animation (Ludo King / Supercell 3D feel).
 */
@Composable
fun GameButton3D(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    topColor: Color = Color(0xFFFBBF24),
    bottomColor: Color = Color(0xFFD97706),
    lipColor: Color = Color(0xFF92400E),
    textColor: Color = Color(0xFF111827),
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 58.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val lipDepth by animateDpAsState(targetValue = if (pressed || !enabled) 1.dp else 6.dp, label = "btn3d")
    val topOffset by animateDpAsState(targetValue = if (pressed || !enabled) 5.dp else 0.dp, label = "btn3dOff")

    Box(
        modifier = modifier
            .height(height + 6.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
    ) {
        // 3D Base / Lip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .align(Alignment.BottomCenter)
                .shadow(8.dp, RoundedCornerShape(20.dp), ambientColor = lipColor, spotColor = lipColor)
                .clip(RoundedCornerShape(20.dp))
                .background(if (enabled) lipColor else Color(0xFF334155))
        )
        // Raised Glossy Face
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .offset(y = topOffset)
                .padding(bottom = if (lipDepth > 2.dp) 0.dp else 0.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    if (enabled) Brush.verticalGradient(listOf(topColor, bottomColor))
                    else Brush.verticalGradient(listOf(Color(0xFF475569), Color(0xFF334155)))
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent)),
                    shape = RoundedCornerShape(20.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = textColor, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = text,
                    color = if (enabled) textColor else Color(0xFFCBD5E1),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * 3D Layered Glass-Bevel Royal Card.
 */
@Composable
fun GameCard3D(
    modifier: Modifier = Modifier,
    accent: Color = RoyalGold,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier
            .shadow(14.dp, RoundedCornerShape(26.dp), ambientColor = accent.copy(alpha = 0.3f), spotColor = accent.copy(alpha = 0.35f))
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.96f),
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.98f)
                    )
                )
            )
            .border(
                width = 1.5.dp,
                brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.65f), accent.copy(alpha = 0.12f))),
                shape = RoundedCornerShape(26.dp)
            )
    ) {
        Column(modifier = Modifier.padding(20.dp), content = content)
    }
}

/**
 * Glowing 3D Generated App Logo (Crown + Sapphire Brain).
 */
@Composable
fun AppLogo3D(size: Dp = 116.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .shadow(20.dp, CircleShape, ambientColor = RoyalGold, spotColor = RoyalGold)
            .clip(CircleShape)
            .border(3.dp, Brush.linearGradient(listOf(RoyalGoldLight, RoyalGold, Color(0xFFB45309))), CircleShape)
    ) {
        Image(
            painter = painterResource(id = R.drawable.app_logo_3d),
            contentDescription = "تحدّي العقول",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Non-dismissible Mandatory In-App Update Overlay controlled live from the Admin Dashboard.
 */
@Composable
fun ForceUpdateOverlay3D(
    language: String,
    latestVersion: String,
    message: String,
    updateUrl: String
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RoyalNavy, Color(0xFF172554), RoyalNavy)))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        GameCard3D(accent = RoyalGold, modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(14.dp))
                Text(
                    text = tr(language, "تحديث إجباري جديد ($latestVersion)", "Required Update ($latestVersion)"),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = message.ifBlank {
                        tr(language, "يتوفر إصدار جديد من تحدّي العقول — يرجى التحديث الآن للاستمرار.", "A new version of Mind Challenge is required to continue.")
                    },
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(22.dp))
                GameButton3D(
                    text = tr(language, "تحديث التطبيق الآن", "Update App Now"),
                    icon = Icons.Default.SystemUpdate,
                    onClick = {
                        val target = updateUrl.ifBlank { "https://github.com/almajhool-dev/tahaddi-aloqool/releases/latest" }
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/**
 * Live Maintenance Mode Overlay controlled from the Admin Dashboard.
 */
@Composable
fun MaintenanceOverlay3D(language: String, message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RoyalNavy, Color(0xFF1E1B4B), RoyalNavy)))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        GameCard3D(accent = RoyalCrimson, modifier = Modifier.fillMaxWidth()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Build, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(14.dp))
                Text(
                    text = tr(language, "التطبيق في وضع الصيانة", "Under Maintenance"),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = message.ifBlank { tr(language, "نجري تحسينات سريعة وسنعود خلال دقائق.", "We are making quick upgrades and will be right back.") },
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
