package com.teddy.bpositive.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.teddy.bpositive.R

private val VerificationBlue = Color(0xFF1D9BF0)

/** Renders a verified name only after the caller matches its immutable user ID to the server-provided admin ID. */
@Composable
fun VerifiedName(
    name: String,
    isVerified: Boolean,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    color: Color = Color.Unspecified,
    badgeSize: Dp = 16.dp,
    badgeSpacing: Dp = 4.dp,
    maxLines: Int = 1
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(badgeSpacing)
    ) {
        Text(
            text = name,
            modifier = Modifier.weight(1f, fill = false),
            fontSize = fontSize,
            fontWeight = fontWeight,
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
        if (isVerified) {
            Icon(
                painter = painterResource(R.drawable.ic_verified),
                contentDescription = "Verified account",
                tint = VerificationBlue,
                modifier = Modifier.size(badgeSize)
            )
        }
    }
}
