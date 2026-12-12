package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.KinRootMonoStyle

private val LogoMatchBackground = Color(0xFFF0F5EF)

/**
 * Branded Botanical loading & splash screen showcasing the custom Family Bond logo
 * seamlessly blended onto its exact #F0F5EF sage-ivory backdrop.
 */
@Composable
fun BrandLoadingScreen(
    statusLabel: String = "ROOTING YOUR FAMILY TREE",
    modifier: Modifier = Modifier
) {
    val enterScale = remember { Animatable(0.86f) }
    val enterAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        enterAlpha.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        enterScale.animateTo(1f, tween(durationMillis = 620, easing = FastOutSlowInEasing))
    }

    val pulseTransition = rememberInfiniteTransition(label = "brand_loading_pulse")
    val haloScale by pulseTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_scale"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LogoMatchBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("brand_loading_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .alpha(enterAlpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(216.dp)
            ) {
                // Soft breathing botanical sprout halo behind the emblem
                Box(
                    modifier = Modifier
                        .size(196.dp)
                        .scale(haloScale)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.28f))
                )

                Image(
                    painter = painterResource(id = R.drawable.logo_narasanna_bond),
                    contentDescription = "Family Bond Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(188.dp)
                        .scale(enterScale.value)
                        .clip(CircleShape)
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = "Living Family Heritage",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))

            LinearProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .width(156.dp)
                    .height(4.dp)
            )

            Spacer(Modifier.height(12.dp))

            Text(
                text = statusLabel,
                style = KinRootMonoStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
