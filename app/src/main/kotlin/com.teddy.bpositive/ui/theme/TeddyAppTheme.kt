package com.teddy.bpositive.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun TeddyAppTheme(
    darkMode: Boolean,
    useEmeraldPalette: Boolean = true,
    content: @Composable () -> Unit
) {
    val emeraldLight = lightColorScheme(
        primary = Color(0xFF047857),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD1FAE5),
        onPrimaryContainer = Color(0xFF064E3B),
        secondary = Color(0xFF059669),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFDCFCE7),
        onSecondaryContainer = Color(0xFF14532D),
        tertiary = Color(0xFF0F766E),
        onTertiary = Color.White,
        background = Color(0xFFEAF4EE),
        onBackground = Color(0xFF123328),
        surface = Color(0xFFF7FBF8),
        onSurface = Color(0xFF123328),
        surfaceVariant = Color(0xFFE0EFE6),
        onSurfaceVariant = Color(0xFF4E6B5D),
        outline = Color(0xFF9ABBA8),
        outlineVariant = Color(0xFFC9DED0),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF3F9F5),
        surfaceContainer = Color(0xFFEDF5F0),
        surfaceContainerHigh = Color(0xFFE6F1E9),
        surfaceContainerHighest = Color(0xFFDDEBE2)
    )
    val emeraldDark = darkColorScheme(
        primary = Color(0xFF34D399),
        onPrimary = Color(0xFF063B2B),
        primaryContainer = Color(0xFF14532D),
        onPrimaryContainer = Color(0xFFBBF7D0),
        secondary = Color(0xFF6EE7B7),
        onSecondary = Color(0xFF063B2B),
        secondaryContainer = Color(0xFF164E3A),
        onSecondaryContainer = Color(0xFFD1FAE5),
        tertiary = Color(0xFF5EEAD4),
        onTertiary = Color(0xFF073B37),
        background = Color(0xFF071A14),
        onBackground = Color(0xFFE8F5ED),
        surface = Color(0xFF10271F),
        onSurface = Color(0xFFE8F5ED),
        surfaceVariant = Color(0xFF17372B),
        onSurfaceVariant = Color(0xFFA7C4B4),
        outline = Color(0xFF5D8B72),
        outlineVariant = Color(0xFF28513F),
        surfaceContainerLowest = Color(0xFF071A14),
        surfaceContainerLow = Color(0xFF0B2118),
        surfaceContainer = Color(0xFF10271F),
        surfaceContainerHigh = Color(0xFF17372B),
        surfaceContainerHighest = Color(0xFF1D4232)
    )
    val legacyLight = lightColorScheme(
        primary = Color(0xFF3459D6),
        secondary = Color(0xFF607CE5),
        background = Color(0xFFF3F5FB),
        surface = Color.White
    )
    val legacyDark = darkColorScheme(
        primary = Color(0xFF8BA9FF),
        secondary = Color(0xFFB8C7FF),
        background = Color(0xFF10131C),
        surface = Color(0xFF1A1E29)
    )

    MaterialTheme(
        colorScheme = when {
            useEmeraldPalette && darkMode -> emeraldDark
            useEmeraldPalette -> emeraldLight
            darkMode -> legacyDark
            else -> legacyLight
        },
        content = content
    )
}

@Preview(showBackground = true, name = "Teddy App Theme - Light")
@Composable
private fun TeddyAppThemeLightPreview() {
    TeddyAppTheme(darkMode = false) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Teddy WebApp")
            Text("Light emerald theme preview", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Preview(showBackground = true, name = "Teddy App Theme - Dark")
@Composable
private fun TeddyAppThemeDarkPreview() {
    TeddyAppTheme(darkMode = true) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Teddy WebApp")
            Text("Dark emerald theme preview", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
