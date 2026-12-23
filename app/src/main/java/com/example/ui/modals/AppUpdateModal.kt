package com.example.ui.modals

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SecurityUpdateWarning
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.AppLanguage
import com.example.data.model.AppUpdateInfo
import com.example.ui.theme.LocalStoreBrandColors
import com.example.ui.theme.PriceTypography
import com.example.ui.theme.SuccessGreen

@Composable
fun AppUpdateModal(
  updateInfo: AppUpdateInfo,
  currentVersionName: String,
  appLanguage: AppLanguage = AppLanguage.EN,
  onUpdateNow: () -> Unit,
  onDismissLater: () -> Unit,
) {
  val brand = LocalStoreBrandColors.current
  val isBn = appLanguage == AppLanguage.BN
  val isForce = updateInfo.forceUpdate
  val displayTitle = updateInfo.updateTitle.ifBlank {
    if (isBn) "নতুন অ্যাপ আপডেট উপলব্ধ" else "New App Update Available"
  }
  val displayMessage = updateInfo.updateMessage.ifBlank {
    if (isBn) {
      "আরও ভালো পারফরম্যান্স, দ্রুত ব্রাউজিং ও নতুন ফিচার পেতে নতুন ভার্সনটি ডাউনলোড করুন।"
    } else {
      "A newer version of the app is ready with improvements, bug fixes, and the latest features."
    }
  }

  Dialog(
    onDismissRequest = {
      if (!isForce) onDismissLater()
    },
    properties = DialogProperties(
      dismissOnBackPress = !isForce,
      dismissOnClickOutside = !isForce,
      usePlatformDefaultWidth = false,
    ),
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = Color.White,
      tonalElevation = 8.dp,
      shadowElevation = 16.dp,
      border = BorderStroke(1.dp, if (isForce) Color(0xFFFCA5A5) else Color(0xFFE7E5E4)),
      modifier = Modifier
        .widthIn(max = 420.dp)
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .testTag("app_update_modal"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        // Gradient Hero Header
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .background(
              Brush.linearGradient(
                colors =
                  if (isForce) listOf(Color(0xFF991B1B), brand.primary, Color(0xFF7F1D1D))
                  else listOf(Color(0xFF0F172A), brand.primary, Color(0xFF1E293B))
              )
            )
            .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              color = if (isForce) Color(0xFFFEF2F2) else Color.White.copy(alpha = 0.16f),
              shape = RoundedCornerShape(999.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Icon(
                  if (isForce) Icons.Rounded.SecurityUpdateWarning else Icons.Rounded.NewReleases,
                  contentDescription = null,
                  tint = if (isForce) Color(0xFFB91C1C) else Color(0xFFFDE68A),
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text =
                    if (isForce) (if (isBn) "আবশ্যিক আপডেট" else "REQUIRED UPDATE")
                    else (if (isBn) "নতুন ভার্সন" else "UPDATE AVAILABLE"),
                  color = if (isForce) Color(0xFF991B1B) else Color.White,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.6.sp,
                )
              }
            }

            Box(
              modifier = Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                Icons.Rounded.SystemUpdate,
                contentDescription = "App update icon",
                tint = Color.White,
                modifier = Modifier.size(32.dp),
              )
            }

            Text(
              text = displayTitle,
              color = Color.White,
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.ExtraBold,
              textAlign = TextAlign.Center,
            )

            // Current -> Latest Version Pill
            Surface(
              color = Color.White.copy(alpha = 0.14f),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = "v$currentVersionName",
                  color = Color.White.copy(alpha = 0.85f),
                  style = PriceTypography.ledgerAmount.copy(fontSize = 13.sp),
                )
                Icon(
                  Icons.Rounded.ArrowForward,
                  contentDescription = null,
                  tint = Color(0xFFFDE68A),
                  modifier = Modifier.size(15.dp),
                )
                Surface(
                  color = SuccessGreen,
                  shape = RoundedCornerShape(6.dp),
                ) {
                  Text(
                    text = "v${updateInfo.latestVersionName} (#${updateInfo.latestVersionCode})",
                    color = Color.White,
                    style = PriceTypography.ledgerAmount.copy(fontSize = 12.sp),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  )
                }
              }
            }
          }
        }

        // Release Notes & Action Buttons
        Column(
          modifier = Modifier.fillMaxWidth().padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Surface(
            color = Color(0xFFF8FAFC),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = if (isBn) "নতুন কী কী থাকছে:" else "What's New:",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A),
              )
              Text(
                text = displayMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF334155),
                lineHeight = 20.sp,
              )
            }
          }

          if (isForce) {
            Text(
              text =
                if (isBn) "অ্যাপটি ব্যবহার চালিয়ে যেতে অনুগ্রহ করে নতুন APK আপডেট করুন।"
                else "Please update to the latest version to continue using the app.",
              style = MaterialTheme.typography.labelMedium,
              color = Color(0xFFDC2626),
              fontWeight = FontWeight.SemiBold,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth(),
            )
          }

          Button(
            onClick = onUpdateNow,
            colors = ButtonDefaults.buttonColors(
              containerColor = brand.primary,
              contentColor = Color.White,
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("app_update_now_button"),
          ) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
              text = if (isBn) "এখনই আপডেট করুন" else "Update Now",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
          }

          if (!isForce) {
            TextButton(
              onClick = onDismissLater,
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("app_update_later_button"),
            ) {
              Text(
                text = if (isBn) "পরে করব" else "Later",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFF64748B),
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }
    }
  }
}
