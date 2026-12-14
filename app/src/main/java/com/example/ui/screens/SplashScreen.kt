package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.LocalAccessibilityStyle
import com.example.ui.theme.NavyCanvas
import com.example.ui.theme.NavyVoid
import com.example.ui.theme.SafeEmerald
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onboardingCompleted: Boolean,
    onFinished: (Boolean) -> Unit
) {
    val a11y = LocalAccessibilityStyle.current
    val transition = rememberInfiniteTransition(label = "splash_path")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 120f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dash_phase"
    )

    LaunchedEffect(onboardingCompleted) {
        delay(1750L)
        onFinished(onboardingCompleted)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(NavyVoid, NavyCanvas, Color(0xFF0E1B33))
                )
            )
            .systemBarsPadding()
            .padding(28.dp)
            .testTag("splash_screen")
            .semantics {
                contentDescription = "RaahSaathi AI. Your Eyes-Free Companion. Your Path to Independence. Loading."
            },
        contentAlignment = Alignment.Center
    ) {
        // Subtle animated glowing navigation path ribbon behind the logo
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(w * 0.12f, h * 0.88f)
                cubicTo(w * 0.18f, h * 0.65f, w * 0.85f, h * 0.68f, w * 0.5f, h * 0.45f)
                cubicTo(w * 0.25f, h * 0.30f, w * 0.72f, h * 0.18f, w * 0.56f, h * 0.08f)
            }
            drawPath(
                path = path,
                color = ElectricBlue.copy(alpha = 0.18f),
                style = Stroke(width = 14f, cap = StrokeCap.Round)
            )
            drawPath(
                path = path,
                brush = Brush.verticalGradient(listOf(SafeEmerald, ElectricBlue)),
                style = Stroke(
                    width = 5f,
                    cap = StrokeCap.Round,
                    pathEffect = if (a11y.reducedMotion) null
                    else PathEffect.dashPathEffect(floatArrayOf(28f, 18f), -phase)
                )
            )
            drawCircle(
                color = SafeEmerald.copy(alpha = 0.28f),
                radius = 44f,
                center = Offset(w * 0.56f, h * 0.08f)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_raahsaathi_icon_1797265428421),
                contentDescription = "RaahSaathi AI Logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(132.dp)
                    .clip(RoundedCornerShape(32.dp))
            )

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(40.dp))

            LinearProgressIndicator(
                color = ElectricBlue,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth(0.58f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .testTag("splash_loading_indicator")
            )
        }
    }
}
