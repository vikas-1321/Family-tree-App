package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MediaUtils
import com.example.domain.Gender
import com.example.ui.theme.FemaleSoftPinkLight
import com.example.ui.theme.LocalKinRootColors
import com.example.ui.theme.MaleSoftBlueLight

data class GenderAvatarStyle(
    val badgeFill: Color,
    val iconTint: Color,
    val ringBorder: Color
)

@Composable
fun rememberGenderAvatarStyle(gender: Gender): GenderAvatarStyle {
    val semantic = LocalKinRootColors.current
    val scheme = MaterialTheme.colorScheme
    return when (gender) {
        Gender.MALE -> GenderAvatarStyle(
            badgeFill = semantic.maleContainer,
            iconTint = MaleSoftBlueLight,
            ringBorder = semantic.maleNodeBorder
        )
        Gender.FEMALE -> GenderAvatarStyle(
            badgeFill = semantic.femaleContainer,
            iconTint = FemaleSoftPinkLight,
            ringBorder = semantic.femaleNodeBorder
        )
        Gender.OTHER -> GenderAvatarStyle(
            badgeFill = scheme.surfaceVariant,
            iconTint = scheme.onSurfaceVariant,
            ringBorder = scheme.outline
        )
    }
}

/**
 * Shared circular member avatar badge used across profile sheets, directory lists, and dialogs.
 * Priority 1: Uploaded custom portrait photo (if provided).
 * Priority 2: User-supplied male/female minimalist bust silhouette tinted Soft Blue / Soft Pink
 *             inside a subtle tinted dark circular badge with a crisp gender accent ring.
 */
@Composable
fun MemberAvatar(
    gender: Gender,
    contentDescription: String,
    modifier: Modifier = Modifier,
    avatarThumbBase64: String? = null,
    avatarBitmap: ImageBitmap? = null,
    size: Dp = 52.dp,
    borderWidth: Dp = 2.dp,
    showBorder: Boolean = true
) {
    val decodedBitmap = avatarBitmap ?: remember(avatarThumbBase64) {
        MediaUtils.decodeBase64Image(avatarThumbBase64)
    }
    val style = rememberGenderAvatarStyle(gender)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .then(
                if (showBorder) Modifier.border(borderWidth, style.ringBorder, CircleShape)
                else Modifier
            )
            .background(style.badgeFill),
        contentAlignment = Alignment.Center
    ) {
        if (decodedBitmap != null) {
            Image(
                bitmap = decodedBitmap,
                contentDescription = contentDescription,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (showBorder) borderWidth else 0.dp)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            when (gender) {
                Gender.MALE -> Image(
                    painter = painterResource(id = R.drawable.ic_profile_male),
                    contentDescription = contentDescription,
                    colorFilter = ColorFilter.tint(style.iconTint),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(size * 0.14f)
                )
                Gender.FEMALE -> Image(
                    painter = painterResource(id = R.drawable.ic_profile_female),
                    contentDescription = contentDescription,
                    colorFilter = ColorFilter.tint(style.iconTint),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(size * 0.14f)
                )
                Gender.OTHER -> Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = contentDescription,
                    tint = style.iconTint,
                    modifier = Modifier.size(size * 0.56f)
                )
            }
        }
    }
}
