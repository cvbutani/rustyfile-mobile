package com.sonicstarsolutions.rustyfiles.app.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonicstarsolutions.rustyfiles.app.R
import com.sonicstarsolutions.rustyfiles.app.ui.theme.BarlowCondensedFamily
import com.sonicstarsolutions.rustyfiles.app.ui.theme.DMMonoFamily
import com.sonicstarsolutions.rustyfiles.app.ui.theme.FoundryTheme
import kotlinx.coroutines.delay

// Fixed splash palette: the splash is always the Foundry rust ground, in both themes.
private val SplashRust = Color(0xFFB8431C)
private val SplashBone = Color(0xFFF7F4EE)
private val SplashMeniscus = Color(0xFFFFF1E8)
private val SplashHeat = Color(0xFFFFD9C6)

/** Minimum time the Foundry splash stays on screen before it fades into the app. */
const val SPLASH_HOLD_MILLIS: Long = 950L

/** Fade-out duration used by the splash overlay (skipped under Remove animations). */
const val SPLASH_FADE_MILLIS: Int = 240

/**
 * Full-screen Foundry brand splash shown while startup restores the saved session.
 *
 * The Cast Plate lockup sits at screen centre (matching the iOS launch image and the Android
 * system splash icon position) with a quieter caption and the brand's Pour Line signature below.
 */
@Composable
fun FoundrySplashScreen(modifier: Modifier = Modifier) {
    val reducedMotion = FoundryTheme.reducedMotion
    val enter = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val pour = remember { Animatable(if (reducedMotion) 0.78f else 0.06f) }

    LaunchedEffect(Unit) {
        if (!reducedMotion) {
            enter.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
            )
        }
    }
    LaunchedEffect(Unit) {
        if (!reducedMotion) {
            delay(80)
            pour.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 820, easing = LinearEasing),
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SplashRust),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                // Keeps the lockup's centre on the screen centre; caption and Pour Line sit below.
                .offset(y = 28.dp)
                .graphicsLayer {
                    alpha = enter.value
                    translationY = (1f - enter.value) * 6.dp.toPx()
                }
                .semantics(mergeDescendants = true) {
                    contentDescription = "RustyFiles is starting"
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_splash_lockup),
                contentDescription = null,
                modifier = Modifier
                    .width(200.dp)
                    .height(215.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "PRIVATE FILE SERVER",
                style = TextStyle(
                    fontFamily = DMMonoFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    letterSpacing = 1.8.sp,
                    color = SplashBone.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
            Spacer(Modifier.height(24.dp))
            SplashPourLine(
                progress = pour.value,
                modifier = Modifier
                    .width(176.dp)
                    .height(14.dp),
            )
        }
    }
}

/** Compact bone-on-rust adaptation of the Foundry Pour Line for the splash ground. */
@Composable
private fun SplashPourLine(progress: Float, modifier: Modifier = Modifier) {
    val clamped = progress.coerceIn(0f, 1f)
    Canvas(modifier) {
        val padY = 3.dp.toPx()
        val trackH = size.height - padY * 2f
        val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        val inset = 1.dp.toPx()

        // Track.
        drawRoundRect(
            color = SplashBone.copy(alpha = 0.22f),
            topLeft = Offset(0f, padY),
            size = Size(size.width, trackH),
            cornerRadius = radius,
        )

        // Fill + bright leading meniscus.
        val fillW = size.width * clamped
        if (fillW > 0f) {
            val fillH = (trackH - inset * 2f).coerceAtLeast(1f)
            clipRect(right = fillW) {
                drawRoundRect(
                    color = SplashBone,
                    topLeft = Offset(0f, padY + inset),
                    size = Size(fillW, fillH),
                    cornerRadius = radius,
                )
                if (clamped < 0.995f) {
                    val band = size.width * 0.16f
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                SplashHeat.copy(alpha = 0.55f),
                                Color.Transparent,
                            ),
                            startX = (fillW - band).coerceAtLeast(0f),
                            endX = fillW,
                        ),
                        topLeft = Offset(0f, padY + inset),
                        size = Size(fillW, fillH),
                    )
                }
            }
            if (clamped < 0.999f) {
                val mW = 2.dp.toPx()
                val mH = trackH + 6.dp.toPx()
                val mLeft = (fillW - mW / 2f).coerceIn(0f, size.width - mW)
                val mTop = (size.height - mH) / 2f
                drawRoundRect(
                    color = SplashBone,
                    topLeft = Offset(mLeft, mTop),
                    size = Size(mW, mH),
                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                )
                drawRoundRect(
                    color = SplashMeniscus,
                    topLeft = Offset(mLeft, mTop),
                    size = Size(mW, mH),
                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }

        // Quarter ticks stay visible above the fill.
        val tickColor = SplashBone.copy(alpha = 0.55f)
        for (t in listOf(0.25f, 0.5f, 0.75f)) {
            val x = (size.width * t).coerceIn(0.5.dp.toPx(), size.width - 0.5.dp.toPx())
            drawLine(
                color = tickColor,
                start = Offset(x, padY - 2.dp.toPx() + 0.5f),
                end = Offset(x, padY + trackH + 2.dp.toPx() - 0.5f),
                strokeWidth = 1.dp.toPx(),
            )
        }
    }
}
