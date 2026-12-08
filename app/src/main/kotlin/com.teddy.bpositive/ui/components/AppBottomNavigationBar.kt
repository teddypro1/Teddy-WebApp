package com.teddy.bpositive.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teddy.bpositive.R
import com.teddy.bpositive.ui.theme.TeddyAppTheme

@Composable
fun AppBottomNavigationBar(
    selectedTab: String,
    onTabSelected: (String) -> Unit,
    showAdmin: Boolean = false
) {
    NavigationBar(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp
    ) {
        (listOf(
            Triple("Home", R.drawable.ic_home, "Home"),
            Triple("Trash", R.drawable.ic_delete, "Trash"),
            Triple("Inbox", R.drawable.ic_inbox, "Inbox"),
            Triple("Messages", R.drawable.ic_chat, "Chats"),
            Triple("Profile", 0, "Profile"),
            Triple("Settings", R.drawable.ic_settings, "Settings")
        ) + if (showAdmin) listOf(Triple("Admin", R.drawable.ic_admin_panel_settings, "Admin")) else emptyList())
            .forEach { (tab, iconRes, label) ->
                NavigationBarItem(
                    selected = selectedTab == tab,
                    onClick = { onTabSelected(tab) },
                    icon = {
                        if (tab == "Profile") {
                            // Keep the existing profile placeholder unchanged.
                            Text("●", fontSize = 20.sp)
                        } else {
                            Icon(
                                painter = painterResource(id = iconRes),
                                contentDescription = label
                            )
                        }
                    },
                    label = { Text(label, maxLines = 1) },
                    alwaysShowLabel = true
                )
            }
    }
}

@Preview(showBackground = true, name = "Bottom Navigation")
@Composable
private fun AppBottomNavigationBarPreview() {
    TeddyAppTheme(darkMode = false) {
        AppBottomNavigationBar(selectedTab = "Home", onTabSelected = {}, showAdmin = true)
    }
}
