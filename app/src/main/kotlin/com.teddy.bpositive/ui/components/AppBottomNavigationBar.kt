package com.teddy.bpositive.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teddy.bpositive.R
import com.teddy.bpositive.ui.theme.PlusJakartaSans
import com.teddy.bpositive.ui.theme.TeddyAppTheme

private data class AppNavTab(
    val key: String,
    val icon: Int,
    val label: String,
    val showNotificationDot: Boolean = false
)

private val DockTop = Color(0xFF0D231D)
private val DockBottom = Color(0xFF081713)
private val Emerald = Color(0xFF34D399)
private val InactiveTint = Color(0xFF94A3B8)

/**
 * Edge-to-edge emerald navigation dock inspired by the supplied HTML concept.
 * Keeps the app's existing destinations and selection callback intact.
 */
@Composable
fun AppBottomNavigationBar(
    selectedTab: String,
    onTabSelected: (String) -> Unit,
    showAdmin: Boolean = false,
    hasUnreadInbox: Boolean = false,
    hasUnreadChats: Boolean = false
) {
    val tabs = remember(showAdmin, hasUnreadInbox, hasUnreadChats) {
        buildList {
            add(AppNavTab("Home", R.drawable.ic_home, "Home"))
            add(AppNavTab("Trash", R.drawable.ic_delete, "Trash"))
            add(AppNavTab("Inbox", R.drawable.ic_inbox, "Inbox", showNotificationDot = hasUnreadInbox))
            add(AppNavTab("Messages", R.drawable.ic_chat, "Chats", showNotificationDot = hasUnreadChats))
            add(AppNavTab("Profile", R.drawable.ic_person, "Profile"))
            add(AppNavTab("Settings", R.drawable.ic_settings, "Settings"))
            if (showAdmin) add(AppNavTab("Admin", R.drawable.ic_admin_panel_settings, "Admin"))
        }
    }
    val haptic = LocalHapticFeedback.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(DockTop, DockBottom)))
            .drawBehind {
                drawLine(
                    color = Emerald.copy(alpha = 0.20f),
                    start = androidx.compose.ui.geometry.Offset(0f, 0f),
                    end = androidx.compose.ui.geometry.Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .navigationBarsPadding()
            .padding(start = 3.dp, end = 3.dp, top = 7.dp, bottom = 7.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            tabs.forEach { tab ->
                DockItem(
                    tab = tab,
                    selected = tab.key == selectedTab,
                    onClick = {
                        if (tab.key != selectedTab) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onTabSelected(tab.key)
                    }
                )
            }
        }
    }
}

@Composable
private fun RowScope.DockItem(
    tab: AppNavTab,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lift by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "tabSelection"
    )
    val press by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(100),
        label = "tabPress"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) Emerald else InactiveTint,
        animationSpec = tween(220),
        label = "tabIconTint"
    )
    val labelTint by animateColorAsState(
        targetValue = if (selected) Color.White else InactiveTint,
        animationSpec = tween(220),
        label = "tabLabelTint"
    )

    Box(
        modifier = Modifier
            .weight(1f)
            .height(57.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                brush = Brush.verticalGradient(
                    if (selected) {
                        listOf(Color(0x4034D399), Color(0x0D34D399))
                    } else {
                        listOf(Color.Transparent, Color.Transparent)
                    }
                )
            )
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                scaleX = press
                scaleY = press
            }
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    painter = painterResource(id = tab.icon),
                    contentDescription = tab.label,
                    tint = iconTint,
                    modifier = Modifier
                        .size(19.dp)
                        .graphicsLayer {
                            val scale = 1f + (0.08f * lift)
                            scaleX = scale
                            scaleY = scale
                        }
                )
                if (tab.showNotificationDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 3.dp, y = (-3).dp)
                            .size(11.dp)
                            .background(Emerald, CircleShape)
                            .border(2.dp, DockBottom, CircleShape)
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = tab.label,
                color = labelTint,
                fontFamily = PlusJakartaSans,
                fontSize = 9.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
            Spacer(Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .size(width = 16.dp, height = 3.dp)
                    .clip(CircleShape)
                    .background(if (selected) Emerald else Color.Transparent)
                    .graphicsLayer { alpha = if (selected) 1f else 0f }
            )
        }
    }
}

@Preview(showBackground = true, name = "Emerald Bottom Navigation")
@Composable
private fun AppBottomNavigationBarPreview() {
    TeddyAppTheme(darkMode = false) {
        AppBottomNavigationBar(selectedTab = "Home", onTabSelected = {}, showAdmin = true)
    }
}

@Preview(showBackground = true, name = "Emerald Bottom Navigation Dark")
@Composable
private fun AppBottomNavigationBarDarkPreview() {
    TeddyAppTheme(darkMode = true) {
        AppBottomNavigationBar(selectedTab = "Messages", onTabSelected = {}, showAdmin = true)
    }
}
