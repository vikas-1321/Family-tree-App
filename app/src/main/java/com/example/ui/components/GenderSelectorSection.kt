package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.Gender
import com.example.ui.theme.FemaleSoftPinkLight
import com.example.ui.theme.LocalKinRootColors
import com.example.ui.theme.MaleSoftBlueLight

/**
 * Compact, accessible Gender selector with color-coded Male (Blue) and Female (Pink)
 * pill buttons matching the family tree node border colors.
 */
@Composable
fun GenderSelectorSection(
    selectedGender: Gender?,
    onSelectGender: (Gender) -> Unit,
    allowedGenders: List<Gender> = listOf(Gender.MALE, Gender.FEMALE),
    title: String = "Gender *",
    subtitle: String? = null,
    lockedReason: String? = null,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalKinRootColors.current
    val isLocked = lockedReason != null && allowedGenders.size == 1
    val isMissing = selectedGender == null && !isLocked

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gender_selector_section"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (isMissing) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface
            )

            if (isLocked) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "Auto-set",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Compact side-by-side Male & Female pill buttons (accessible 48dp height)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CompactGenderButton(
                label = "Male",
                iconRes = R.drawable.ic_profile_male,
                iconTint = MaleSoftBlueLight,
                selected = selectedGender == Gender.MALE,
                enabled = Gender.MALE in allowedGenders,
                borderColor = semanticColors.maleNodeBorder,
                selectedContainer = semanticColors.maleContainer,
                selectedContent = semanticColors.onMaleContainer,
                onClick = { onSelectGender(Gender.MALE) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("gender_chip_male")
            )

            CompactGenderButton(
                label = "Female",
                iconRes = R.drawable.ic_profile_female,
                iconTint = FemaleSoftPinkLight,
                selected = selectedGender == Gender.FEMALE,
                enabled = Gender.FEMALE in allowedGenders,
                borderColor = semanticColors.femaleNodeBorder,
                selectedContainer = semanticColors.femaleContainer,
                selectedContent = semanticColors.onFemaleContainer,
                onClick = { onSelectGender(Gender.FEMALE) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("gender_chip_female")
            )
        }

        val helperMessage = when {
            lockedReason != null -> lockedReason
            isMissing -> "Tap Male or Female to continue"
            subtitle != null -> subtitle
            else -> null
        }
        if (helperMessage != null) {
            Text(
                text = helperMessage,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = if (isMissing) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactGenderButton(
    label: String,
    @DrawableRes iconRes: Int,
    iconTint: Color,
    selected: Boolean,
    enabled: Boolean,
    borderColor: Color,
    selectedContainer: Color,
    selectedContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) selectedContainer else MaterialTheme.colorScheme.surface
    val contentColor = if (selected) selectedContent else MaterialTheme.colorScheme.onSurface
    val strokeWidth = if (selected) 2.dp else 1.dp
    val strokeColor = if (selected) borderColor else borderColor.copy(alpha = 0.45f)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(strokeWidth, strokeColor),
        modifier = modifier
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(borderColor.copy(alpha = if (selected) 0.22f else 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = iconRes),
                    contentDescription = label,
                    colorFilter = ColorFilter.tint(iconTint),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = contentColor,
                maxLines = 1
            )
            if (selected) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "$label selected",
                    tint = borderColor,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
