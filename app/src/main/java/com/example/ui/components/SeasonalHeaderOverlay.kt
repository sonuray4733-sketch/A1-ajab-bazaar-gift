package com.example.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieComposition
import com.example.data.model.SeasonalEffectConfig
import com.example.data.model.SeasonalMediaType
import com.example.data.model.StoreOccasion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class SeasonalParticle(
  val xFraction: Float,
  val yOffset: Float,
  val speed: Float,
  val sizeDp: Float,
  val swayAmplitude: Float,
  val swayFrequency: Float,
  val phaseShift: Float,
  val rotationSpeed: Float,
  val colorIndex: Int,
  val variant: Int,
)

private fun buildParticleSeeds(seedKey: Int, count: Int): List<SeasonalParticle> {
  val rng = Random(seedKey)
  return List(count) { idx ->
    SeasonalParticle(
      xFraction = rng.nextFloat(),
      yOffset = rng.nextFloat(),
      speed = 0.65f + rng.nextFloat() * 0.85f,
      sizeDp = 0.65f + rng.nextFloat() * 0.85f,
      swayAmplitude = 6f + rng.nextFloat() * 14f,
      swayFrequency = 1f + rng.nextFloat() * 2f,
      phaseShift = rng.nextFloat() * (2f * PI.toFloat()),
      rotationSpeed = (rng.nextFloat() - 0.5f) * 140f,
      colorIndex = idx,
      variant = rng.nextInt(4),
    )
  }
}

/**
 * Non-blocking, GPU-friendly background animation layer for the Store Top Navbar & Category Strip.
 * Never attaches touch/click modifiers so search typing, taps, and scrolling remain uninterrupted.
 */
@Composable
fun SeasonalHeaderOverlay(
  effect: SeasonalEffectConfig,
  modifier: Modifier = Modifier,
  isLightSurface: Boolean = false,
  allowVideoPlayback: Boolean = true,
  readabilityTintColor: Color? = null,
  fadeTopColor: Color? = null,
  fadeBottomColor: Color? = null,
  blendToWhiteAtBottom: Boolean = false,
  edgeFeatherTop: Boolean = false,
  edgeFeatherBottom: Boolean = false,
) {
  val occasion = remember(effect.occasionId) { effect.resolvedOccasion() }
  if (occasion == StoreOccasion.NONE) return

  // Uses the 0-1000 scale (overlayOpacity = value / 1000f, default 850 -> 0.85f)
  // so seasonal artwork remains clearly visible across all 5 themes.
  val effectiveAlpha =
    remember(effect.overlayOpacity, isLightSurface) {
      val base = effect.overlayOpacity.coerceIn(0f, 1f)
      if (isLightSurface) (base * 0.48f).coerceIn(0f, 0.48f) else base
    }
  if (effectiveAlpha <= 0f) return

  val applyTopFeather = edgeFeatherTop || fadeTopColor != null
  val applyBottomFeather = edgeFeatherBottom || fadeBottomColor != null || blendToWhiteAtBottom
  val applyAlphaMask = applyTopFeather || applyBottomFeather

  // Pure alpha mask (BlendMode.DstIn) feathers only top/bottom edges so the active
  // theme's backdrop shines smoothly at y=0 and bottom without injecting any blue or
  // accent color tint onto the seasonal PNG's own colors.
  val alphaFeatherModifier =
    if (applyAlphaMask) {
      val topStop = if (applyTopFeather) 0.14f else 0.0f
      val bottomStart =
        when {
          !applyBottomFeather -> 1.0f
          blendToWhiteAtBottom -> 0.78f
          else -> 0.86f
        }
      val edgeStops = buildList {
        add(0.0f to Color.Black.copy(alpha = if (applyTopFeather) 0.0f else 1.0f))
        if (topStop > 0.0f) add(topStop to Color.Black)
        if (bottomStart < 1.0f) add(bottomStart to Color.Black)
        add(1.0f to Color.Black.copy(alpha = if (applyBottomFeather) 0.0f else 1.0f))
      }.toTypedArray()

      Modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
          drawContent()
          drawRect(
            brush = Brush.verticalGradient(colorStops = edgeStops),
            blendMode = BlendMode.DstIn,
          )
        }
    } else {
      Modifier
    }

  Box(modifier = modifier.clipToBounds()) {
    Box(modifier = Modifier.fillMaxSize().then(alphaFeatherModifier)) {
      if (occasion == StoreOccasion.CUSTOM) {
        CustomSeasonalMediaOverlay(
          url = effect.customMediaUrl.trim(),
          mediaType = effect.customMediaType,
          alpha = effectiveAlpha,
          isLightSurface = isLightSurface,
          allowVideoPlayback = allowVideoPlayback,
        )
      } else {
        BuiltInOccasionCanvasOverlay(
          occasion = occasion,
          alpha = effectiveAlpha,
          isLightSurface = isLightSurface,
        )
      }
    }
  }
}

@Composable
private fun BuiltInOccasionCanvasOverlay(
  occasion: StoreOccasion,
  alpha: Float,
  isLightSurface: Boolean,
) {
  val transition = rememberInfiniteTransition(label = "seasonal_effect_${occasion.id}")
  val cycle by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 11000, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "seasonal_cycle",
  )
  val pulse by transition.animateFloat(
    initialValue = 0f,
    targetValue = (2f * PI.toFloat()),
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 4800, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "seasonal_pulse",
  )

  val particleCount = if (isLightSurface) 16 else 24
  val particles = remember(occasion, particleCount) {
    buildParticleSeeds(occasion.ordinal * 997 + particleCount, particleCount)
  }

  val heartPath = remember { Path() }
  val petalPath = remember { Path() }
  val sparklePath = remember { Path() }

  Canvas(modifier = Modifier.fillMaxSize().clipToBounds()) {
    val w = size.width
    val h = size.height
    if (w <= 1f || h <= 1f) return@Canvas

    when (occasion) {
      StoreOccasion.NONE -> Unit
      StoreOccasion.ROSE_DAY -> {
        val petalColors = listOf(Color(0xFFFDA4AF), Color(0xFFFB7185), Color(0xFFE11D48), Color(0xFFFFE4E6))
        particles.forEach { p ->
          val progress = (p.yOffset + cycle * p.speed) % 1f
          val y = -18.dp.toPx() + progress * (h + 36.dp.toPx())
          val x = (p.xFraction * w) + sin(cycle * 2f * PI.toFloat() * p.swayFrequency + p.phaseShift) * p.swayAmplitude.dp.toPx() * 0.65f
          val c = petalColors[p.colorIndex % petalColors.size]
          val angle = p.rotationSpeed * cycle + (p.phaseShift * 28f)
          when (p.variant) {
            0 -> drawSparkleStar(sparklePath, Offset(x, y), 4.8.dp.toPx() * p.sizeDp, Color.White.copy(alpha = alpha * 0.85f))
            1 -> drawLayeredRosePetal(petalPath, Offset(x, y), 8.5.dp.toPx() * p.sizeDp, angle, c, alpha * 0.90f)
            else -> drawLayeredRosePetal(petalPath, Offset(x, y), 6.8.dp.toPx() * p.sizeDp, -angle * 0.8f, c, alpha * 0.82f)
          }
        }
      }

      StoreOccasion.CHOCOLATE_DAY -> {
        val chocoColors = listOf(Color(0xFF78350F), Color(0xFF92400E), Color(0xFFD97706), Color(0xFFFDE68A))
        particles.forEach { p ->
          val progress = (p.yOffset + cycle * p.speed * 0.82f) % 1f
          val y = -14.dp.toPx() + progress * (h + 28.dp.toPx())
          val x = (p.xFraction * w) + cos(cycle * 2f * PI.toFloat() + p.phaseShift) * p.swayAmplitude.dp.toPx() * 0.45f
          val c = chocoColors[p.colorIndex % chocoColors.size]
          val radius = 5.2.dp.toPx() * p.sizeDp
          when (p.variant % 3) {
            0 -> drawCocoaTruffle(Offset(x, y), radius, c, alpha * 0.88f)
            1 -> drawSparkleStar(sparklePath, Offset(x, y), 5.2.dp.toPx() * p.sizeDp, Color(0xFFFDE68A).copy(alpha = alpha * 0.88f))
            else -> {
              drawCircle(color = Color(0xFFF59E0B).copy(alpha = alpha * 0.25f), radius = radius * 1.15f, center = Offset(x, y))
              drawCircle(color = Color(0xFFFEF3C7).copy(alpha = alpha * 0.65f), radius = radius * 0.42f, center = Offset(x, y))
            }
          }
        }
      }

      StoreOccasion.VALENTINES_DAY -> {
        val heartColors = listOf(Color(0xFFFDA4AF), Color(0xFFF472B6), Color(0xFFFB7185), Color(0xFFFFE4E6))
        particles.forEach { p ->
          val progress = (p.yOffset + (1f - (cycle * p.speed % 1f)) + 1f) % 1f
          val y = progress * (h + 28.dp.toPx()) - 14.dp.toPx()
          val x = (p.xFraction * w) + sin(cycle * 2f * PI.toFloat() * p.swayFrequency + p.phaseShift) * p.swayAmplitude.dp.toPx() * 0.5f
          val c = heartColors[p.colorIndex % heartColors.size]
          when (p.variant) {
            0 -> drawSparkleStar(sparklePath, Offset(x, y), 4.8.dp.toPx() * p.sizeDp, Color(0xFFFDE68A).copy(alpha = alpha * 0.86f))
            1 -> drawOutlineHeart(heartPath, Offset(x, y), 8.dp.toPx() * p.sizeDp, Color.White.copy(alpha = alpha * 0.72f))
            else -> drawGlossyHeart(heartPath, Offset(x, y), 8.2.dp.toPx() * p.sizeDp, c, alpha * 0.84f)
          }
        }
      }

      StoreOccasion.NEW_YEAR -> {
        drawFireworkBurst(Offset(w * 0.16f, h * 0.28f), (cycle * 2f) % 1f, 32.dp.toPx(), Color(0xFFFDE047), alpha * 0.88f)
        drawFireworkBurst(Offset(w * 0.84f, h * 0.34f), ((cycle * 2f) + 0.45f) % 1f, 34.dp.toPx(), Color(0xFF38BDF8), alpha * 0.84f)
        val confettiColors = listOf(Color(0xFFFBBF24), Color(0xFF38BDF8), Color(0xFFF472B6), Color(0xFFA78BFA), Color.White)
        particles.forEach { p ->
          val progress = (p.yOffset + cycle * p.speed) % 1f
          val y = -14.dp.toPx() + progress * (h + 28.dp.toPx())
          val x = (p.xFraction * w) + sin(pulse + p.phaseShift) * p.swayAmplitude.dp.toPx() * 0.42f
          val c = confettiColors[p.colorIndex % confettiColors.size]
          when (p.variant) {
            0 -> drawSparkleStar(sparklePath, Offset(x, y), 5.2.dp.toPx() * p.sizeDp, Color(0xFFFEF08A).copy(alpha = alpha * 0.90f))
            1 -> drawConfettiRibbon(petalPath, Offset(x, y), 7.dp.toPx() * p.sizeDp, p.rotationSpeed * cycle, c.copy(alpha = alpha * 0.85f))
            else -> rotate(degrees = p.rotationSpeed * cycle, pivot = Offset(x, y)) {
              drawRect(
                color = c.copy(alpha = alpha * 0.85f),
                topLeft = Offset(x - 3.2.dp.toPx(), y - 1.5.dp.toPx()),
                size = Size(6.4.dp.toPx() * p.sizeDp, 3.dp.toPx() * p.sizeDp),
              )
            }
          }
        }
      }

      StoreOccasion.INDEPENDENCE_DAY -> {
        val ribbonStroke = Stroke(width = if (isLightSurface) 2.2.dp.toPx() else 3.2.dp.toPx(), cap = StrokeCap.Round)
        drawTricolorWave(petalPath, w, h * 0.16f, pulse, 4.5.dp.toPx(), Color(0xFFFF9933).copy(alpha = alpha * 0.72f), ribbonStroke)
        drawTricolorWave(petalPath, w, h * 0.30f, pulse + 1.0f, 3.5.dp.toPx(), Color.White.copy(alpha = alpha * 0.65f), ribbonStroke)
        drawTricolorWave(petalPath, w, h * 0.44f, pulse + 2.0f, 4.5.dp.toPx(), Color(0xFF138808).copy(alpha = alpha * 0.72f), ribbonStroke)
        // Subtle rotating Ashoka Chakra emblem in upper corner
        drawAshokaChakra(
          center = Offset(w * 0.86f, h * 0.24f),
          radius = 12.dp.toPx(),
          angleDeg = cycle * 120f,
          color = Color(0xFF1E3A8A).copy(alpha = alpha * 0.62f),
        )
        val triColors = listOf(Color(0xFFFF9933), Color.White, Color(0xFF138808), Color(0xFF1E40AF))
        particles.forEach { p ->
          val progress = (p.yOffset + cycle * p.speed * 0.78f) % 1f
          val y = -12.dp.toPx() + progress * (h + 24.dp.toPx())
          val x = (p.xFraction * w) + sin(pulse + p.phaseShift) * p.swayAmplitude.dp.toPx() * 0.5f
          val c = triColors[p.colorIndex % triColors.size]
          if (p.variant == 0) {
            drawSparkleStar(sparklePath, Offset(x, y), 4.8.dp.toPx() * p.sizeDp, c.copy(alpha = alpha * 0.88f))
          } else {
            drawConfettiRibbon(petalPath, Offset(x, y), 6.2.dp.toPx() * p.sizeDp, p.rotationSpeed * cycle * 0.6f, c.copy(alpha = alpha * 0.82f))
          }
        }
      }

      StoreOccasion.DIWALI -> {
        val diwaliColors = listOf(Color(0xFFFDE047), Color(0xFFFBBF24), Color(0xFFF97316), Color(0xFFFEF08A))
        particles.forEach { p ->
          val progress = (p.yOffset + (1f - (cycle * p.speed % 1f)) + 1f) % 1f
          val y = progress * (h + 20.dp.toPx()) - 10.dp.toPx()
          val x = (p.xFraction * w) + sin(pulse + p.phaseShift) * p.swayAmplitude.dp.toPx() * 0.35f
          val c = diwaliColors[p.colorIndex % diwaliColors.size]
          val twinkle = 0.60f + 0.40f * sin(pulse * 2f + p.phaseShift)
          when (p.variant % 3) {
            0 -> drawDiyaFlame(petalPath, Offset(x, y), 6.2.dp.toPx() * p.sizeDp, c, alpha * 0.88f * twinkle)
            1 -> drawMandalaSparkle(Offset(x, y), 6.dp.toPx() * p.sizeDp, p.rotationSpeed * cycle * 0.35f, c.copy(alpha = alpha * 0.88f * twinkle))
            else -> {
              drawCircle(color = c.copy(alpha = alpha * 0.26f * twinkle), radius = 7.dp.toPx() * p.sizeDp, center = Offset(x, y))
              drawSparkleStar(sparklePath, Offset(x, y), 4.5.dp.toPx() * p.sizeDp, Color(0xFFFFFBEB).copy(alpha = alpha * 0.90f * twinkle))
            }
          }
        }
      }

      StoreOccasion.CHRISTMAS_WINTER -> {
        val winterColors = listOf(Color.White, Color(0xFFE0F2FE), Color(0xFFBAE6FD), Color(0xFFF8FAFC))
        particles.forEach { p ->
          val progress = (p.yOffset + cycle * p.speed * 0.82f) % 1f
          val y = -16.dp.toPx() + progress * (h + 32.dp.toPx())
          val x = (p.xFraction * w) + sin(cycle * 2f * PI.toFloat() + p.phaseShift) * p.swayAmplitude.dp.toPx() * 0.58f
          val c = winterColors[p.colorIndex % winterColors.size]
          when (p.variant % 3) {
            0 -> drawCrystallineSnowflake(Offset(x, y), 7.8.dp.toPx() * p.sizeDp, p.rotationSpeed * cycle * 0.45f, c.copy(alpha = alpha * 0.92f))
            1 -> drawCrystallineSnowflake(Offset(x, y), 5.2.dp.toPx() * p.sizeDp, -p.rotationSpeed * cycle * 0.35f, c.copy(alpha = alpha * 0.78f))
            else -> {
              val r = 2.8.dp.toPx() * p.sizeDp
              drawCircle(color = c.copy(alpha = alpha * 0.28f), radius = r * 1.9f, center = Offset(x, y))
              drawCircle(color = c.copy(alpha = alpha * 0.82f), radius = r, center = Offset(x, y))
            }
          }
        }
      }

      StoreOccasion.FAIR_FESTIVE -> {
        val bulbColors = listOf(Color(0xFFFBBF24), Color(0xFFF472B6), Color(0xFF22D3EE), Color(0xFFA78BFA), Color(0xFF4ADE80))
        val wirePath = petalPath.apply { reset() }
        val wireSteps = 24
        for (s in 0..wireSteps) {
          val frac = s / wireSteps.toFloat()
          val wx = frac * w
          val wy = 10.dp.toPx() + kotlin.math.abs(sin(frac * PI.toFloat() * 3f)) * 12.dp.toPx()
          if (s == 0) wirePath.moveTo(wx, wy) else wirePath.lineTo(wx, wy)
        }
        drawPath(
          path = wirePath,
          color = Color.White.copy(alpha = alpha * 0.42f),
          style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round),
        )
        val bulbCount = 12
        for (i in 0 until bulbCount) {
          val frac = (i + 0.5f) / bulbCount
          val bx = frac * w
          val by = 10.dp.toPx() + kotlin.math.abs(sin(frac * PI.toFloat() * 3f)) * 12.dp.toPx()
          val glow = 0.55f + 0.45f * sin(pulse * 1.5f + i * 0.9f)
          val c = bulbColors[i % bulbColors.size]
          drawCircle(color = c.copy(alpha = alpha * 0.32f * glow), radius = 8.5.dp.toPx(), center = Offset(bx, by))
          drawCircle(color = c.copy(alpha = alpha * 0.92f), radius = 3.dp.toPx(), center = Offset(bx, by))
          drawCircle(color = Color.White.copy(alpha = alpha * 0.85f * glow), radius = 1.2.dp.toPx(), center = Offset(bx, by))
        }
        particles.take(14).forEach { p ->
          val progress = (p.yOffset + cycle * p.speed * 0.58f) % 1f
          val y = progress * h
          val x = p.xFraction * w + sin(pulse + p.phaseShift) * 8.dp.toPx()
          val c = bulbColors[p.colorIndex % bulbColors.size]
          drawCircle(color = c.copy(alpha = alpha * 0.24f), radius = 7.dp.toPx() * p.sizeDp, center = Offset(x, y))
          drawSparkleStar(sparklePath, Offset(x, y), 3.6.dp.toPx() * p.sizeDp, Color.White.copy(alpha = alpha * 0.72f))
        }
      }

      StoreOccasion.CUSTOM -> Unit
    }
  }
}

@Composable
private fun CustomSeasonalMediaOverlay(
  url: String,
  mediaType: SeasonalMediaType,
  alpha: Float,
  isLightSurface: Boolean,
  allowVideoPlayback: Boolean,
) {
  if (url.isBlank()) {
    CustomAmbientSparkleFallback(alpha = alpha, isLightSurface = isLightSurface)
    return
  }

  val resolvedType = remember(url, mediaType) {
    if (mediaType != SeasonalMediaType.AUTO) {
      mediaType
    } else {
      val lower = url.lowercase().substringBefore('?')
      when {
        lower.endsWith(".json") || lower.contains("lottie") -> SeasonalMediaType.LOTTIE
        lower.endsWith(".mp4") || lower.endsWith(".webm") || lower.endsWith(".mov") || lower.endsWith(".m3u8") -> SeasonalMediaType.VIDEO
        else -> SeasonalMediaType.IMAGE
      }
    }
  }

  when (resolvedType) {
    SeasonalMediaType.LOTTIE -> {
      val compositionResult = rememberLottieComposition(LottieCompositionSpec.Url(url))
      val composition = compositionResult.value
      if (compositionResult.isFailure) {
        CustomAmbientSparkleFallback(alpha = alpha, isLightSurface = isLightSurface)
      } else if (composition != null) {
        LottieAnimation(
          composition = composition,
          iterations = LottieConstants.IterateForever,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().alpha(alpha),
        )
      } else {
        CustomAmbientSparkleFallback(alpha = alpha * 0.65f, isLightSurface = isLightSurface)
      }
    }

    SeasonalMediaType.VIDEO -> {
      if (!allowVideoPlayback) {
        CustomAmbientSparkleFallback(alpha = alpha, isLightSurface = isLightSurface)
      } else {
        var videoFailed by remember(url) { mutableStateOf(false) }
        if (videoFailed) {
          CustomAmbientSparkleFallback(alpha = alpha, isLightSurface = isLightSurface)
        } else {
          MutedLoopingTextureVideo(
            url = url,
            alpha = alpha,
            onError = { videoFailed = true },
          )
        }
      }
    }

    SeasonalMediaType.IMAGE, SeasonalMediaType.AUTO -> {
      val context = LocalContext.current
      var imageFailed by remember(url) { mutableStateOf(false) }
      if (imageFailed) {
        CustomAmbientSparkleFallback(alpha = alpha, isLightSurface = isLightSurface)
      } else {
        val request =
          remember(url, context) {
            ImageRequest.Builder(context)
              .data(url)
              .decoderFactory(
                if (Build.VERSION.SDK_INT >= 28) ImageDecoderDecoder.Factory()
                else GifDecoder.Factory()
              )
              .crossfade(true)
              .build()
          }
        AsyncImage(
          model = request,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          onError = { imageFailed = true },
          modifier = Modifier.fillMaxSize().alpha(alpha),
        )
      }
    }
  }
}

@Composable
private fun MutedLoopingTextureVideo(
  url: String,
  alpha: Float,
  onError: () -> Unit,
) {
  var mediaPlayer by remember(url) { mutableStateOf<MediaPlayer?>(null) }

  DisposableEffect(url) {
    onDispose {
      runCatching {
        mediaPlayer?.stop()
        mediaPlayer?.release()
      }
      mediaPlayer = null
    }
  }

  AndroidView(
    factory = { ctx ->
      val tv = TextureView(ctx)
      tv.apply {
        isOpaque = false
        isClickable = false
        isFocusable = false
        isFocusableInTouchMode = false
        this.alpha = alpha
        surfaceTextureListener =
          object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
              runCatching {
                val player =
                  MediaPlayer().apply {
                    setSurface(Surface(st))
                    setDataSource(url)
                    isLooping = true
                    setVolume(0f, 0f)
                    setOnVideoSizeChangedListener { _, vw, vh ->
                      applyCenterCropMatrix(tv, vw, vh)
                    }
                    setOnPreparedListener { mp ->
                      applyCenterCropMatrix(tv, mp.videoWidth, mp.videoHeight)
                      mp.start()
                    }
                    setOnErrorListener { _, _, _ ->
                      onError()
                      true
                    }
                    prepareAsync()
                  }
                mediaPlayer = player
              }.onFailure { onError() }
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
              mediaPlayer?.let { mp ->
                applyCenterCropMatrix(tv, mp.videoWidth, mp.videoHeight)
              }
            }

            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
              runCatching {
                mediaPlayer?.stop()
                mediaPlayer?.release()
              }
              mediaPlayer = null
              return true
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
          }
      }
    },
    update = { tv ->
      tv.alpha = alpha
    },
    modifier = Modifier.fillMaxSize(),
  )
}

private fun applyCenterCropMatrix(view: TextureView, videoWidth: Int, videoHeight: Int) {
  if (videoWidth <= 0 || videoHeight <= 0 || view.width <= 0 || view.height <= 0) return
  val viewWidth = view.width.toFloat()
  val viewHeight = view.height.toFloat()
  val scaleX = viewWidth / videoWidth.toFloat()
  val scaleY = viewHeight / videoHeight.toFloat()
  val maxScale = maxOf(scaleX, scaleY)
  val sx = maxScale / scaleX
  val sy = maxScale / scaleY
  val matrix = Matrix()
  matrix.setScale(sx, sy, viewWidth / 2f, viewHeight / 2f)
  view.setTransform(matrix)
}

@Composable
private fun CustomAmbientSparkleFallback(
  alpha: Float,
  isLightSurface: Boolean,
) {
  BuiltInOccasionCanvasOverlay(
    occasion = StoreOccasion.DIWALI,
    alpha = (alpha * 0.85f).coerceIn(0f, 0.90f),
    isLightSurface = isLightSurface,
  )
}

private fun DrawScope.drawLayeredRosePetal(
  path: Path,
  center: Offset,
  size: Float,
  angleDeg: Float,
  color: Color,
  alpha: Float,
) {
  path.reset()
  path.moveTo(center.x, center.y - size)
  path.cubicTo(
    center.x + size * 0.95f,
    center.y - size * 0.35f,
    center.x + size * 0.7f,
    center.y + size * 0.85f,
    center.x,
    center.y + size * 0.9f,
  )
  path.cubicTo(
    center.x - size * 0.85f,
    center.y + size * 0.55f,
    center.x - size * 0.65f,
    center.y - size * 0.55f,
    center.x,
    center.y - size,
  )
  path.close()
  rotate(degrees = angleDeg, pivot = center) {
    drawPath(path = path, color = color.copy(alpha = alpha))
    drawLine(
      color = Color.White.copy(alpha = alpha * 0.45f),
      start = Offset(center.x - size * 0.1f, center.y - size * 0.55f),
      end = Offset(center.x + size * 0.08f, center.y + size * 0.45f),
      strokeWidth = 0.9.dp.toPx(),
      cap = StrokeCap.Round,
    )
  }
}

private fun DrawScope.drawCocoaTruffle(
  center: Offset,
  radius: Float,
  color: Color,
  alpha: Float,
) {
  drawCircle(color = color.copy(alpha = alpha), radius = radius, center = center)
  drawCircle(
    color = Color(0xFFFEF3C7).copy(alpha = alpha * 0.55f),
    radius = radius * 0.34f,
    center = Offset(center.x - radius * 0.28f, center.y - radius * 0.28f),
  )
}

private fun DrawScope.drawGlossyHeart(
  path: Path,
  center: Offset,
  size: Float,
  color: Color,
  alpha: Float,
) {
  val topY = center.y - size * 0.3f
  path.reset()
  path.moveTo(center.x, center.y + size * 0.7f)
  path.cubicTo(
    center.x - size * 1.1f,
    center.y + size * 0.1f,
    center.x - size * 0.9f,
    topY - size * 0.65f,
    center.x,
    topY,
  )
  path.cubicTo(
    center.x + size * 0.9f,
    topY - size * 0.65f,
    center.x + size * 1.1f,
    center.y + size * 0.1f,
    center.x,
    center.y + size * 0.7f,
  )
  path.close()
  drawPath(path = path, color = color.copy(alpha = alpha))
  drawCircle(
    color = Color.White.copy(alpha = alpha * 0.52f),
    radius = size * 0.16f,
    center = Offset(center.x - size * 0.32f, topY - size * 0.12f),
  )
}

private fun DrawScope.drawOutlineHeart(
  path: Path,
  center: Offset,
  size: Float,
  color: Color,
) {
  val topY = center.y - size * 0.3f
  path.reset()
  path.moveTo(center.x, center.y + size * 0.7f)
  path.cubicTo(
    center.x - size * 1.1f,
    center.y + size * 0.1f,
    center.x - size * 0.9f,
    topY - size * 0.65f,
    center.x,
    topY,
  )
  path.cubicTo(
    center.x + size * 0.9f,
    topY - size * 0.65f,
    center.x + size * 1.1f,
    center.y + size * 0.1f,
    center.x,
    center.y + size * 0.7f,
  )
  path.close()
  drawPath(path = path, color = color, style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round))
}

private fun DrawScope.drawSparkleStar(
  path: Path,
  center: Offset,
  radius: Float,
  color: Color,
) {
  val inner = radius * 0.28f
  path.reset()
  path.moveTo(center.x, center.y - radius)
  path.lineTo(center.x + inner, center.y - inner)
  path.lineTo(center.x + radius, center.y)
  path.lineTo(center.x + inner, center.y + inner)
  path.lineTo(center.x, center.y + radius)
  path.lineTo(center.x - inner, center.y + inner)
  path.lineTo(center.x - radius, center.y)
  path.lineTo(center.x - inner, center.y - inner)
  path.close()
  drawPath(path = path, color = color)
}

private fun DrawScope.drawConfettiRibbon(
  path: Path,
  center: Offset,
  length: Float,
  angleDeg: Float,
  color: Color,
) {
  path.reset()
  path.moveTo(center.x - length * 0.5f, center.y)
  path.quadraticTo(center.x - length * 0.15f, center.y - length * 0.35f, center.x, center.y)
  path.quadraticTo(center.x + length * 0.15f, center.y + length * 0.35f, center.x + length * 0.5f, center.y)
  rotate(degrees = angleDeg, pivot = center) {
    drawPath(path = path, color = color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
  }
}

private fun DrawScope.drawDiyaFlame(
  path: Path,
  center: Offset,
  size: Float,
  color: Color,
  alpha: Float,
) {
  drawCircle(color = color.copy(alpha = alpha * 0.28f), radius = size * 1.45f, center = center)
  path.reset()
  path.moveTo(center.x, center.y - size)
  path.cubicTo(
    center.x + size * 0.72f,
    center.y - size * 0.08f,
    center.x + size * 0.58f,
    center.y + size * 0.85f,
    center.x,
    center.y + size * 0.85f,
  )
  path.cubicTo(
    center.x - size * 0.58f,
    center.y + size * 0.85f,
    center.x - size * 0.72f,
    center.y - size * 0.08f,
    center.x,
    center.y - size,
  )
  path.close()
  drawPath(path = path, color = color.copy(alpha = alpha))
  drawCircle(
    color = Color(0xFFFFFBEB).copy(alpha = alpha * 0.92f),
    radius = size * 0.28f,
    center = Offset(center.x, center.y + size * 0.25f),
  )
}

private fun DrawScope.drawMandalaSparkle(
  center: Offset,
  radius: Float,
  angleDeg: Float,
  color: Color,
) {
  rotate(degrees = angleDeg, pivot = center) {
    for (i in 0 until 8) {
      val rad = i * (PI.toFloat() / 4f)
      val len = if (i % 2 == 0) radius else radius * 0.55f
      drawLine(
        color = color,
        start = center,
        end = Offset(center.x + cos(rad) * len, center.y + sin(rad) * len),
        strokeWidth = 1.2.dp.toPx(),
        cap = StrokeCap.Round,
      )
    }
    drawCircle(color = Color.White.copy(alpha = color.alpha), radius = radius * 0.16f, center = center)
  }
}

private fun DrawScope.drawFireworkBurst(
  center: Offset,
  progress: Float,
  maxRadius: Float,
  color: Color,
  alpha: Float,
) {
  val burstAlpha = (if (progress < 0.7f) alpha * (progress / 0.7f) else alpha * (1f - (progress - 0.7f) / 0.3f)).coerceIn(0f, 1f)
  val r = maxRadius * (0.22f + progress * 0.78f)
  val rays = 10
  for (i in 0 until rays) {
    val angle = (i * (2f * PI.toFloat() / rays))
    val end = Offset(center.x + cos(angle) * r, center.y + sin(angle) * r)
    val start = Offset(center.x + cos(angle) * (r * 0.38f), center.y + sin(angle) * (r * 0.38f))
    drawLine(
      color = color.copy(alpha = burstAlpha),
      start = start,
      end = end,
      strokeWidth = 1.6.dp.toPx(),
      cap = StrokeCap.Round,
    )
    drawCircle(
      color = Color.White.copy(alpha = burstAlpha * 0.9f),
      radius = 1.4.dp.toPx(),
      center = end,
    )
  }
}

private fun DrawScope.drawTricolorWave(
  path: Path,
  width: Float,
  baseY: Float,
  phase: Float,
  amplitude: Float,
  color: Color,
  stroke: Stroke,
) {
  path.reset()
  val step = width / 14f
  var x = 0f
  path.moveTo(0f, baseY + sin(phase) * amplitude)
  while (x <= width + step) {
    val y = baseY + sin((x / width) * 2f * PI.toFloat() * 2f + phase) * amplitude
    path.lineTo(x, y)
    x += step
  }
  drawPath(path = path, color = color, style = stroke)
}

private fun DrawScope.drawAshokaChakra(
  center: Offset,
  radius: Float,
  angleDeg: Float,
  color: Color,
) {
  drawCircle(color = color, radius = radius, center = center, style = Stroke(width = 1.4.dp.toPx()))
  drawCircle(color = color, radius = radius * 0.16f, center = center)
  rotate(degrees = angleDeg, pivot = center) {
    for (i in 0 until 12) {
      val rad = i * (PI.toFloat() / 6f)
      drawLine(
        color = color,
        start = center,
        end = Offset(center.x + cos(rad) * radius, center.y + sin(rad) * radius),
        strokeWidth = 0.9.dp.toPx(),
        cap = StrokeCap.Round,
      )
    }
  }
}

private fun DrawScope.drawCrystallineSnowflake(
  center: Offset,
  radius: Float,
  angleDeg: Float,
  color: Color,
) {
  rotate(degrees = angleDeg, pivot = center) {
    val stroke = 1.25.dp.toPx()
    val barbStroke = 0.95.dp.toPx()
    for (i in 0 until 6) {
      val rad = i * (PI.toFloat() / 3f)
      val cosA = cos(rad)
      val sinA = sin(rad)
      val tip = Offset(center.x + cosA * radius, center.y + sinA * radius)
      drawLine(color = color, start = center, end = tip, strokeWidth = stroke, cap = StrokeCap.Round)
      // Feathery V-barbs at 60% along each branch
      val mid = Offset(center.x + cosA * (radius * 0.62f), center.y + sinA * (radius * 0.62f))
      val barbLen = radius * 0.30f
      val leftRad = rad - 0.72f
      val rightRad = rad + 0.72f
      drawLine(
        color = color,
        start = mid,
        end = Offset(mid.x + cos(leftRad) * barbLen, mid.y + sin(leftRad) * barbLen),
        strokeWidth = barbStroke,
        cap = StrokeCap.Round,
      )
      drawLine(
        color = color,
        start = mid,
        end = Offset(mid.x + cos(rightRad) * barbLen, mid.y + sin(rightRad) * barbLen),
        strokeWidth = barbStroke,
        cap = StrokeCap.Round,
      )
    }
    drawCircle(color = Color.White.copy(alpha = color.alpha), radius = radius * 0.16f, center = center)
  }
}
