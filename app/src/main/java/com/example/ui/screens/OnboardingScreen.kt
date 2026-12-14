package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.SafetyNoticeBanner
import com.example.ui.theme.LocalAccessibilityStyle

private data class OnboardingSlide(
    val title: String,
    val description: String,
    val imageRes: Int,
    val imageDescription: String
)

@Composable
fun OnboardingScreen(
    onSpeak: (String) -> Unit,
    onComplete: () -> Unit
) {
    val a11y = LocalAccessibilityStyle.current
    val slides = listOf(
        OnboardingSlide(
            title = "Navigate with Confidence",
            description = "Follow real OpenStreetMap walking routes with clear turn-by-turn spoken directions, gentle haptic cues, and automatic off-route alerts.",
            imageRes = R.drawable.img_onboarding_nav_1797265431726,
            imageDescription = "Illustration of a glowing electric blue walking path across city streets with location pins"
        ),
        OnboardingSlide(
            title = "Understand Your Surroundings",
            description = "Use your smartphone's rear camera alongside live navigation for on-demand AI scene descriptions, directional obstacle awareness, and demo testing.",
            imageRes = R.drawable.img_onboarding_vision_1797265430940,
            imageDescription = "Illustration of a smart rear camera lens scanning a walkway with guiding arcs"
        ),
        OnboardingSlide(
            title = "Your Personal Voice Companion",
            description = "Speak naturally in English or Hindi to find nearby hospitals, bus stops, or pharmacies, control camera assistance, and tailor your accessibility theme.",
            imageRes = R.drawable.img_onboarding_voice_1797265430493,
            imageDescription = "Illustration of glowing soundwaves flowing from a microphone into a forward navigation arrow"
        )
    )

    var currentPage by rememberSaveable { mutableIntStateOf(0) }
    val slide = slides[currentPage]

    LaunchedEffect(currentPage) {
        onSpeak("${slide.title}. ${slide.description}")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .verticalScroll(rememberScrollState())
            .testTag("onboarding_screen"),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Header row with Speak Aloud and Skip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onSpeak("${slide.title}. ${slide.description}") },
                modifier = Modifier
                    .size(52.dp)
                    .testTag("onboarding_speak_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Read slide aloud",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            TextButton(
                onClick = onComplete,
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .testTag("onboarding_skip_button")
            ) {
                Text(
                    text = "Skip",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Slide Visual
        Image(
            painter = painterResource(id = slide.imageRes),
            contentDescription = slide.imageDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(24.dp))
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Slide Indicator Dots
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.semantics {
                contentDescription = "Slide ${currentPage + 1} of ${slides.size}"
            }
        ) {
            slides.indices.forEach { index ->
                val active = index == currentPage
                Box(
                    modifier = Modifier
                        .height(8.dp)
                        .width(if (active) 32.dp else 10.dp)
                        .clip(CircleShape)
                        .background(
                            if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = slide.title,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = slide.description,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (currentPage == 1) {
            Spacer(modifier = Modifier.height(16.dp))
            SafetyNoticeBanner(
                text = "RaahSaathi AI assists awareness but never replaces a white cane, guide dog, or safe street-crossing checks."
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Primary Bottom Button (Next or Get Started)
        val isLast = currentPage == slides.lastIndex
        Button(
            onClick = {
                if (isLast) onComplete() else currentPage++
            },
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = a11y.minTouchTarget.coerceAtLeast(60.dp))
                .testTag(if (isLast) "onboarding_get_started_button" else "onboarding_next_button")
        ) {
            Text(
                text = if (isLast) "Get Started" else "Next",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(10.dp))
            Icon(
                imageVector = if (isLast) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null
            )
        }
    }
}
