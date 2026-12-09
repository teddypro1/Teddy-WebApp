package com.teddy.bpositive.ui.system

import android.app.Activity
import androidx.core.view.WindowCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

@Composable
fun UnauthenticatedStatusBarEffect(
    activity: Activity?,
    composeView: android.view.View
) {
    val window = activity?.window
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val applyAppearance = remember(window, composeView) {
        {
            window?.let { currentWindow ->
                val lightSurface = android.graphics.Color.rgb(234, 244, 238)
                composeView.setBackgroundColor(lightSurface)
                currentWindow.decorView.setBackgroundColor(lightSurface)
                currentWindow.writeStatusBarColorCompat(lightSurface)
                WindowCompat.getInsetsController(currentWindow, currentWindow.decorView)
                    .isAppearanceLightStatusBars = true
            }
        }
    }
    SideEffect { applyAppearance() }
    DisposableEffect(window, lifecycleOwner, applyAppearance) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) applyAppearance()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

/**
 * Applies a contrast-safe status bar across every authenticated app screen.
 * Messages and New Chat retain their white/transparent treatments; Profile
 * follows its saved accent. Other screens match the selected app appearance.
 */
@Composable
fun AppSystemBarEffect(
    newChatScreen: Boolean,
    messagesScreen: Boolean,
    profileScreen: Boolean,
    profileStatusBarColor: Int,
    darkMode: Boolean,
    activity: Activity?,
    composeView: android.view.View
) {
    val window = activity?.window
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val originalStatusBarColor = remember(window) {
        window?.readStatusBarColorCompat() ?: android.graphics.Color.TRANSPARENT
    }
    val originalStatusBarIconsAreLight = remember(window) {
        window?.let {
            WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars
        } ?: false
    }
    val originalComposeBackground = remember(composeView) { composeView.background }
    val originalDecorBackground = remember(window) { window?.decorView?.background }

    val applyAppearance = remember(window, composeView, newChatScreen, messagesScreen, profileScreen, profileStatusBarColor, darkMode) {
        {
            val currentWindow = window
            if (currentWindow != null) {
                val statusBarBackground = when {
                    newChatScreen -> android.graphics.Color.TRANSPARENT
                    profileScreen -> profileStatusBarColor
                    messagesScreen -> android.graphics.Color.WHITE
                    darkMode -> android.graphics.Color.rgb(7, 26, 20)
                    else -> android.graphics.Color.rgb(234, 244, 238)
                }
                composeView.setBackgroundColor(statusBarBackground)
                currentWindow.decorView.setBackgroundColor(statusBarBackground)
                currentWindow.writeStatusBarColorCompat(statusBarBackground)
                WindowCompat.getInsetsController(currentWindow, currentWindow.decorView)
                    .isAppearanceLightStatusBars = messagesScreen || (!newChatScreen && !profileScreen && !darkMode)
            }
        }
    }

    // Apply immediately after each screen/theme update.
    SideEffect { applyAppearance() }

    // Reapply on resume so system UI changes cannot leave stale dark-mode icons.
    DisposableEffect(window, lifecycleOwner, applyAppearance) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                applyAppearance()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (window != null) {
                composeView.background = originalComposeBackground
                window.decorView.background = originalDecorBackground
                window.writeStatusBarColorCompat(originalStatusBarColor)
                WindowCompat.getInsetsController(window, window.decorView)
                    .isAppearanceLightStatusBars = originalStatusBarIconsAreLight
            }
        }
    }
}

fun profileAccentStatusBarColor(value: String): Int = when (value.lowercase()) {
    "ocean" -> android.graphics.Color.rgb(22, 119, 184)
    "violet" -> android.graphics.Color.rgb(121, 83, 200)
    "rose" -> android.graphics.Color.rgb(198, 77, 120)
    else -> android.graphics.Color.rgb(19, 132, 86)
}





// Android 15+ enforces edge-to-edge and may ignore this legacy color, but keeping
// the guarded compatibility access preserves the existing status-bar appearance
// on Android versions where Window.statusBarColor is still honored.
@Suppress("DEPRECATION")
private fun android.view.Window.readStatusBarColorCompat(): Int = statusBarColor

@Suppress("DEPRECATION")
private fun android.view.Window.writeStatusBarColorCompat(color: Int) {
    statusBarColor = color
}
