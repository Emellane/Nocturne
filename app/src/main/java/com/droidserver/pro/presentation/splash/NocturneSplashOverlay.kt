// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.presentation.splash

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.droidserver.pro.R

private val SplashBackground = Color(0xFF16171B)
private val SplashHaloCenter = Color(0xFF30343E)
private val SplashHaloMid = Color(0xFF1B1D24)
private val SplashTitle = Color(0xFFF1F2F5)

private data class CubePalette(
    val shadow: Color,
    val main: Color,
    val bright: Color,
    val deep: Color,
    val highlight: Color
)

private val UpPalette = CubePalette(
    shadow = Color(0xFF5F8A7B),
    main = Color(0xFFB7E0CC),
    bright = Color(0xFFD6F0E3),
    deep = Color(0xFF8FBFAC),
    highlight = Color(0xFFF0FBF5)
)

private val DownPalette = CubePalette(
    shadow = Color(0xFF5A7391),
    main = Color(0xFFB4CDEB),
    bright = Color(0xFFD3E3F7),
    deep = Color(0xFF8AA9CC),
    highlight = Color(0xFFEEF5FE)
)

private const val CubeFillRatio = 2.2f / 2.8f
private const val FaceRatio = 0.84f
private const val GlintRatio = 0.26f
private const val HighlightAlpha = 0.88f
private const val PulseOverlayAlpha = 0.55f
private const val OvershootRatio = 0.62f
private const val StartScale = 0.60f
private const val OvershootScale = 1.06f

/**
 * Animation d'ouverture « Mosaïque qui s'assemble » (≈ 1,06 s) :
 * halo radial → 136 cubes révélés en vagues diagonales (flèche menthe puis bleue) → flux lumineux
 * montant/descendant → mot « Nocturne » → fondu vers l'interface.
 *
 * L'overlay intercepte les touches pendant l'animation et se retire via [onFinished] à la fin.
 * À n'afficher que sur un démarrage à froid, et jamais si les animations système sont désactivées.
 */
@Composable
fun NocturneSplashOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnFinished by rememberUpdatedState(onFinished)
    val title = stringResource(R.string.app_name)
    val textMeasurer = rememberTextMeasurer()
    var elapsedMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        val startNanos = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val elapsed = ((now - startNanos) / 1_000_000L).toLong()
            elapsedMs = elapsed.coerceAtMost(SplashMosaicSpec.TotalDurationMs)
            if (elapsed >= SplashMosaicSpec.TotalDurationMs) break
        }
        currentOnFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SplashBackground)
            .graphicsLayer { alpha = SplashMosaicSpec.overlayAlpha(elapsedMs.toFloat()) }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val elapsed = elapsedMs.toFloat()
            val logoSize = minOf(size.width * 0.60f, 224.dp.toPx())
            val logoCenter = Offset(size.width / 2f, size.height / 2f - 24.dp.toPx())

            drawHalo(logoCenter, logoSize, SplashMosaicSpec.haloAlpha(elapsed))
            drawMosaic(logoCenter, logoSize, elapsed)
            drawTitle(title, textMeasurer, logoCenter, logoSize, elapsed)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHalo(
    center: Offset,
    logoSize: Float,
    alpha: Float
) {
    if (alpha <= 0f) return
    val radius = logoSize * 0.95f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(SplashHaloCenter, SplashHaloMid, SplashBackground),
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center,
        alpha = alpha
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMosaic(
    center: Offset,
    logoSize: Float,
    elapsed: Float
) {
    val cell = logoSize / SplashMosaicSpec.GridSize
    val cube = cell * CubeFillRatio
    val halfGrid = SplashMosaicSpec.GridSize / 2f

    for (cubeSpec in SplashMosaicSpec.cubes) {
        val progress = SplashMosaicSpec.cubeAppearProgress(elapsed, cubeSpec)
        if (progress <= 0f) continue

        val scale = cubeScale(progress)
        val alpha = smoothStep((progress / 0.45f).coerceIn(0f, 1f))
        val palette = if (cubeSpec.arrow == SplashArrow.Up) UpPalette else DownPalette
        val faceColor = when (cubeSpec.tone) {
            0 -> palette.bright
            1 -> palette.deep
            else -> palette.main
        }
        val cellOrigin = Offset(
            x = center.x + (cubeSpec.column - halfGrid) * cell,
            y = center.y + (cubeSpec.row - halfGrid) * cell
        )
        val cubeCenter = Offset(cellOrigin.x + cube / 2f, cellOrigin.y + cube / 2f)
        val scaledSize = cube * scale
        val topLeft = Offset(cubeCenter.x - scaledSize / 2f, cubeCenter.y - scaledSize / 2f)

        drawRect(
            color = palette.shadow,
            topLeft = topLeft,
            size = Size(scaledSize, scaledSize),
            alpha = alpha
        )
        val faceSize = scaledSize * FaceRatio
        drawRect(
            color = faceColor,
            topLeft = topLeft,
            size = Size(faceSize, faceSize),
            alpha = alpha
        )
        val glintSize = scaledSize * GlintRatio
        drawRect(
            color = palette.highlight,
            topLeft = topLeft,
            size = Size(glintSize, glintSize),
            alpha = alpha * HighlightAlpha
        )

        val pulse = SplashMosaicSpec.pulseAlpha(elapsed, cubeSpec)
        if (pulse > 0f) {
            drawRect(
                color = palette.highlight,
                topLeft = topLeft,
                size = Size(scaledSize, scaledSize),
                alpha = PulseOverlayAlpha * pulse * alpha
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTitle(
    title: String,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    logoCenter: Offset,
    logoSize: Float,
    elapsed: Float
) {
    val progress = SplashMosaicSpec.titleProgress(elapsed)
    if (progress <= 0f) return
    val eased = FastOutSlowInEasing.transform(progress)
    val layout = textMeasurer.measure(
        text = title,
        style = TextStyle(
            color = SplashTitle,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 3.5.sp
        )
    )
    val slide = (1f - eased) * 8.dp.toPx()
    drawText(
        textLayoutResult = layout,
        color = SplashTitle,
        topLeft = Offset(
            x = (size.width - layout.size.width) / 2f,
            y = logoCenter.y + logoSize / 2f + 14.dp.toPx() + slide
        ),
        alpha = eased
    )
}

private fun cubeScale(progress: Float): Float {
    if (progress < OvershootRatio) {
        val first = FastOutSlowInEasing.transform((progress / OvershootRatio).coerceIn(0f, 1f))
        return StartScale + (OvershootScale - StartScale) * first
    }
    val second = ((progress - OvershootRatio) / (1f - OvershootRatio)).coerceIn(0f, 1f)
    return OvershootScale + (1f - OvershootScale) * second
}

private fun smoothStep(value: Float): Float = value * value * (3f - 2f * value)
