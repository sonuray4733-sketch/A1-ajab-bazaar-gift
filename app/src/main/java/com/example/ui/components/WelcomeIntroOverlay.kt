package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.imageLoader
import coil.request.ImageRequest
import com.example.data.model.AppLanguage
import com.example.data.model.ShopConfig
import com.example.data.model.SplashPromoConfig
import com.example.data.model.WelcomeSlide
import com.example.ui.theme.VerifiedGold
import com.example.ui.theme.parseHexColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun StartupSplashOverlay(
  visible: Boolean,
  config: SplashPromoConfig,
  shopConfig: ShopConfig,
  onFinished: () -> Unit,
) {
  AnimatedVisibility(
    visible = visible,
    enter = EnterTransition.None,
    exit = fadeOut(animationSpec = tween(220)),
  ) {
    val context = LocalContext.current
    val durationMs = config.splashDurationMs.coerceIn(2000L, 4000L)

    LaunchedEffect(durationMs, config.openingPromoImageUri) {
      // Prefetch promo image during the splash so stage 2 appears instantaneously
      val promoUri = config.openingPromoImageUri.trim()
      if (promoUri.startsWith("http", ignoreCase = true)) {
        runCatching {
          context.imageLoader.enqueue(
            ImageRequest.Builder(context)
              .data(promoUri)
              .memoryCacheKey("uri_${promoUri.hashCode()}_${promoUri.length}")
              .build()
          )
        }
      }
    }

    LaunchedEffect(durationMs, visible) {
      if (!visible) return@LaunchedEffect
      delay(durationMs)
      onFinished()
    }

    val customSplashLogo = config.splashLogoUri.trim()
    val hasCustomSplash = config.useCustomSplashLogo && customSplashLogo.isNotEmpty()

    if (!hasCustomSplash) {
      androidx.compose.foundation.Image(
        painter = painterResource(id = com.example.R.drawable.img_ajab_bazaar_splash),
        contentDescription = shopConfig.shopName,
        contentScale = ContentScale.Crop,
        modifier =
          Modifier.fillMaxSize()
            .testTag("startup_splash_overlay"),
      )
    } else {
      val bg = parseHexColor(config.splashBgHex, Color(0xFF050817))
      val resolvedTitle = config.splashTitle.ifBlank { shopConfig.shopName }
      val resolvedSubtitle = config.splashSubtitle.ifBlank { shopConfig.tagline }
      val logoScale = remember { Animatable(0.92f) }
      val loadProgress = remember { Animatable(0f) }

      LaunchedEffect(durationMs, visible) {
        if (!visible) return@LaunchedEffect
        logoScale.snapTo(0.92f)
        loadProgress.snapTo(0f)
        launch {
          logoScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
          )
        }
        loadProgress.animateTo(
          targetValue = 1f,
          animationSpec = tween(durationMillis = durationMs.toInt(), easing = LinearEasing),
        )
      }

      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(bg, Color(0xFF050817))))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("startup_splash_overlay"),
        contentAlignment = Alignment.Center,
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.08f),
            border = BorderStroke(2.5.dp, Brush.linearGradient(listOf(Color(0xFFD946EF), Color(0xFF00E5FF)))),
            shadowElevation = 20.dp,
            modifier = Modifier.size(132.dp).scale(logoScale.value),
          ) {
            GiftMediaImage(
              imageUri = customSplashLogo,
              imageResName = "img_a1_splash",
              contentDescription = resolvedTitle,
              modifier = Modifier.fillMaxSize().clip(CircleShape),
              contentScale = ContentScale.Crop,
            )
          }

          Text(
            text = resolvedTitle,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            textAlign = TextAlign.Center,
          )

          if (resolvedSubtitle.isNotBlank()) {
            Text(
              text = resolvedSubtitle,
              style = MaterialTheme.typography.bodyMedium,
              color = Color.White.copy(alpha = 0.86f),
              textAlign = TextAlign.Center,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Spacer(Modifier.height(10.dp))
          Box(
            modifier =
              Modifier.width(148.dp)
                .height(5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
          ) {
            Box(
              modifier =
                Modifier.fillMaxWidth(loadProgress.value.coerceIn(0.08f, 1f))
                  .fillMaxHeight()
                  .clip(CircleShape)
                  .background(Brush.horizontalGradient(listOf(Color(0xFFD946EF), Color(0xFF00E5FF))))
            )
          }
        }
      }
    }
  }
}

@Composable
fun StartupOpeningPromoOverlay(
  visible: Boolean,
  config: SplashPromoConfig,
  shopConfig: ShopConfig,
  selectedLanguage: AppLanguage = AppLanguage.EN,
  onSelectLanguage: (AppLanguage) -> Unit = {},
  onExplorePromo: (SplashPromoConfig) -> Unit = {},
  onSkip: () -> Unit,
) {
  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(animationSpec = tween(200)),
    exit = fadeOut(animationSpec = tween(240)),
  ) {
    val isBn = selectedLanguage == AppLanguage.BN
    val durationMs = config.openingPromoDurationMs.coerceIn(800L, 10000L)
    val progress = remember { Animatable(0f) }

    LaunchedEffect(durationMs, visible) {
      if (!visible) return@LaunchedEffect
      progress.snapTo(0f)
      progress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = durationMs.toInt(), easing = LinearEasing),
      )
      onSkip()
    }

    val bg = parseHexColor(config.splashBgHex, Color(0xFF991B1B))
    val resolvedBadge = config.openingPromoBadge.ifBlank { if (isBn) "ওপেনিং অফার" else "OPENING PROMO" }
    val resolvedTitle = config.openingPromoTitle.ifBlank { shopConfig.shopName }
    val resolvedSubtitle = config.openingPromoSubtitle.ifBlank { shopConfig.featuredDiscount.subtitle }
    val ctaLabel = config.openingPromoCtaText.ifBlank { if (isBn) "অফার দেখুন" else "Explore Offer" }

    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Brush.verticalGradient(listOf(bg, Color(0xFF1C1917))))
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .testTag("opening_promo_overlay"),
    ) {
      GiftMediaImage(
        imageUri = config.openingPromoImageUri.ifBlank { null },
        imageResName = "img_hero_gifts",
        contentDescription = resolvedTitle,
        modifier =
          Modifier.fillMaxSize().clickable {
            onExplorePromo(config)
          },
        contentScale = ContentScale.Crop,
      )

      if (!config.openingPromoPureImage) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.verticalGradient(
                  listOf(
                    Color.Black.copy(alpha = 0.50f),
                    Color.Black.copy(alpha = 0.24f),
                    bg.copy(alpha = 0.92f),
                  )
                )
              )
        )
      } else {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(148.dp)
              .align(Alignment.TopCenter)
              .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.58f), Color.Transparent)))
        )
      }

      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp).align(Alignment.TopCenter),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f))
        ) {
          Box(
            modifier =
              Modifier.fillMaxWidth(progress.value.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(VerifiedGold)
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            color = Color.Black.copy(alpha = 0.48f),
            shape = CircleShape,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              GiftMediaImage(
                imageUri = config.splashLogoUri.ifBlank { shopConfig.logoUri }.ifBlank { null },
                imageResName = "ic_gift_logo",
                contentDescription = shopConfig.shopName,
                modifier = Modifier.size(22.dp).clip(CircleShape),
              )
              Text(
                shopConfig.shopName,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          FilledTonalButton(
            onClick = onSkip,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("opening_promo_skip_button"),
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = Color.Black.copy(alpha = 0.56f),
                contentColor = Color.White,
              ),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
          ) {
            Icon(Icons.Rounded.Close, contentDescription = "Skip promo", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("Skip / বাদ দিন", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (isBn) "অ্যাপের ভাষা:" else "App Language:",
            color = Color.White.copy(alpha = 0.92f),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
          )
          AppLanguageSelectorRow(
            selectedLanguage = selectedLanguage,
            onSelectLanguage = onSelectLanguage,
            darkBackground = true,
          )
        }
      }

      Column(
        modifier = Modifier.fillMaxWidth().align(Alignment.BottomStart).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (!config.openingPromoPureImage) {
          Surface(color = VerifiedGold, shape = RoundedCornerShape(8.dp)) {
            Text(
              text = resolvedBadge,
              color = Color(0xFF1C1917),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
          Text(
            text = resolvedTitle,
            style = MaterialTheme.typography.displayLarge.copy(fontSize = 30.sp, lineHeight = 36.sp),
            color = Color.White,
          )
          if (resolvedSubtitle.isNotBlank()) {
            Text(
              text = resolvedSubtitle,
              style = MaterialTheme.typography.bodyLarge,
              color = Color.White.copy(alpha = 0.92f),
            )
          }
          Spacer(Modifier.height(6.dp))
        }
        Button(
          onClick = { onExplorePromo(config) },
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("opening_promo_explore_button"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = bg),
        ) {
          Text(ctaLabel, fontWeight = FontWeight.Bold)
          Spacer(Modifier.width(8.dp))
          Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
        }
      }
    }
  }
}

@Composable
fun WelcomeFullScreenIntro(
  visible: Boolean,
  slides: List<WelcomeSlide>,
  slideDurationMs: Long,
  shopConfig: ShopConfig,
  selectedLanguage: AppLanguage = AppLanguage.EN,
  onSelectLanguage: (AppLanguage) -> Unit = {},
  onExploreSlide: (WelcomeSlide) -> Unit = {},
  onDismiss: () -> Unit,
) {
  val activeSlides = remember(slides) { slides.filter { it.isEnabled }.sortedBy { it.sortOrder } }
  AnimatedVisibility(
    visible = visible && activeSlides.isNotEmpty(),
    enter = fadeIn(),
    exit = fadeOut(),
  ) {
    val isBn = selectedLanguage == AppLanguage.BN
    var currentIndex by remember { mutableIntStateOf(0) }
    val safeIndex = currentIndex.coerceIn(0, (activeSlides.size - 1).coerceAtLeast(0))
    val slide = activeSlides[safeIndex]

    LaunchedEffect(safeIndex, activeSlides.size, slideDurationMs) {
      delay(slideDurationMs.coerceIn(1200L, 10000L))
      if (safeIndex < activeSlides.lastIndex) {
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
        imageResName = slide.imageResName.ifBlank { "img_hero_gifts" },
        contentDescription = slide.title.ifBlank { shopConfig.shopName },
        modifier =
          Modifier.fillMaxSize().clickable {
            onExploreSlide(slide)
            onDismiss()
          },
        contentScale = ContentScale.Crop,
      )

      if (!slide.pureImageMode) {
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
      } else {
        // Subtle top gradient only so progress bar & Skip stay legible over bright posters
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .height(140.dp)
              .align(Alignment.TopCenter)
              .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
        )
      }

      // Top Progress Bars, Brand Logo Pill, Language Picker & Skip Button
      Column(
        modifier = Modifier.fillMaxWidth().padding(16.dp).align(Alignment.TopCenter),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          activeSlides.forEachIndexed { idx, _ ->
            Box(
              modifier =
                Modifier.weight(1f)
                  .height(4.dp)
                  .clip(CircleShape)
                  .background(
                    if (idx <= safeIndex) Color.White else Color.White.copy(alpha = 0.3f)
                  )
                  .clickable { currentIndex = idx }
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
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (shopConfig.logoUri.isNotBlank()) {
                GiftMediaImage(
                  imageUri = shopConfig.logoUri,
                  imageResName = "ic_gift_logo",
                  contentDescription = shopConfig.shopName,
                  modifier = Modifier.size(22.dp).clip(CircleShape),
                )
              } else {
                Icon(Icons.Rounded.Verified, contentDescription = null, tint = VerifiedGold, modifier = Modifier.size(16.dp))
              }
              Text(shopConfig.shopName, color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
          }
          FilledTonalButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("welcome_skip_button"),
            colors = ButtonDefaults.filledTonalButtonColors(
              containerColor = Color.White.copy(alpha = 0.24f),
              contentColor = Color.White,
            ),
          ) {
            Icon(Icons.Rounded.Close, contentDescription = "Skip intro", modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (isBn) "বাদ দিন" else "Skip")
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (isBn) "অ্যাপের ভাষা:" else "App Language:",
            color = Color.White.copy(alpha = 0.92f),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
          )
          AppLanguageSelectorRow(
            selectedLanguage = selectedLanguage,
            onSelectLanguage = onSelectLanguage,
            darkBackground = true,
          )
        }
      }

      // Bottom Content
      Column(
        modifier = Modifier.fillMaxWidth().align(Alignment.BottomStart).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (!slide.pureImageMode) {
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
          if (slide.title.isNotBlank()) {
            Text(
              text = slide.title,
              style = MaterialTheme.typography.displayLarge.copy(fontSize = 30.sp, lineHeight = 36.sp),
              color = Color.White,
            )
          }
          if (slide.subtitle.isNotBlank()) {
            Text(
              text = slide.subtitle,
              style = MaterialTheme.typography.bodyLarge,
              color = Color.White.copy(alpha = 0.9f),
            )
          }
          Spacer(Modifier.height(6.dp))
        }
        val ctaLabel =
          slide.ctaText.ifBlank {
            if (isBn) "পার্সোনালাইজড গিফট দেখুন" else "Explore Personalized Gifts"
          }
        Button(
          onClick = {
            onExploreSlide(slide)
            onDismiss()
          },
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("welcome_explore_button"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = bg),
        ) {
          Text(ctaLabel, fontWeight = FontWeight.Bold)
          Spacer(Modifier.width(8.dp))
          Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
        }
      }
    }
  }
}
