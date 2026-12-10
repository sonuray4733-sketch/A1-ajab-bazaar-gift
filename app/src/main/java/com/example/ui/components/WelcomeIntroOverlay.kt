package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ShopConfig
import com.example.data.model.WelcomeSlide
import com.example.ui.theme.VerifiedGold
import com.example.ui.theme.parseHexColor
import kotlinx.coroutines.delay

@Composable
fun WelcomeFullScreenIntro(
  visible: Boolean,
  slides: List<WelcomeSlide>,
  slideDurationMs: Long,
  shopConfig: ShopConfig,
  onDismiss: () -> Unit,
) {
  AnimatedVisibility(
    visible = visible && slides.isNotEmpty(),
    enter = fadeIn(),
    exit = fadeOut(),
  ) {
    var currentIndex by remember { mutableIntStateOf(0) }
    val safeIndex = currentIndex.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
    val slide = slides[safeIndex]

    LaunchedEffect(safeIndex, slides.size, slideDurationMs) {
      delay(slideDurationMs.coerceIn(1200L, 8000L))
      if (safeIndex < slides.lastIndex) {
        currentIndex = safeIndex + 1
      } else {
        onDismiss()
      }
    }

    val bg = parseHexColor(slide.bgHex, Color(0xFF991B1B))

    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Brush.verticalGradient(listOf(bg, Color(0xFF1C1917))))
          .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
      GiftMediaImage(
        imageUri = slide.imageUri,
        imageResName = slide.imageResName,
        contentDescription = slide.title,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
      )
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(
                  Color.Black.copy(alpha = 0.45f),
                  Color.Black.copy(alpha = 0.25f),
                  bg.copy(alpha = 0.92f),
                )
              )
            )
      )

      // Top Progress Bars & Skip Button
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp).align(Alignment.TopCenter),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          slides.forEachIndexed { idx, _ ->
            Box(
              modifier =
                Modifier.weight(1f)
                  .height(4.dp)
                  .clip(CircleShape)
                  .background(
                    if (idx <= safeIndex) Color.White else Color.White.copy(alpha = 0.3f)
                  )
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            color = Color.Black.copy(alpha = 0.45f),
            shape = CircleShape,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Rounded.Verified, contentDescription = null, tint = VerifiedGold, modifier = Modifier.size(16.dp))
              Text(shopConfig.shopName, color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
          }
          FilledTonalButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("welcome_skip_button"),
            colors = ButtonDefaults.filledTonalButtonColors(
              containerColor = Color.White.copy(alpha = 0.22f),
              contentColor = Color.White,
            ),
          ) {
            Icon(Icons.Rounded.Close, contentDescription = "Skip intro", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Skip")
          }
        }
      }

      // Bottom Content
      Column(
        modifier = Modifier.fillMaxWidth().align(Alignment.BottomStart).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (slide.badge.isNotBlank()) {
          Surface(
            color = VerifiedGold,
            shape = RoundedCornerShape(8.dp),
          ) {
            Text(
              text = slide.badge,
              color = Color(0xFF1C1917),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }
        Text(
          text = slide.title,
          style = MaterialTheme.typography.displayLarge.copy(fontSize = 30.sp, lineHeight = 36.sp),
          color = Color.White,
        )
        Text(
          text = slide.subtitle,
          style = MaterialTheme.typography.bodyLarge,
          color = Color.White.copy(alpha = 0.9f),
        )
        Spacer(Modifier.height(8.dp))
        Button(
          onClick = onDismiss,
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("welcome_explore_button"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = bg),
        ) {
          Text("Explore Personalized Gifts", fontWeight = FontWeight.Bold)
          Spacer(Modifier.width(8.dp))
          Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
        }
      }
    }
  }
}
