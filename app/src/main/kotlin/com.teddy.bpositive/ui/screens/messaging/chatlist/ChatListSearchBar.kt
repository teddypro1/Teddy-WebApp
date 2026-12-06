package com.teddy.bpositive.ui.screens.messaging.chatlist

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import com.teddy.bpositive.ui.theme.TeddyAppTheme
import com.teddy.bpositive.ui.screens.messaging.chat.ChatHeaderBackButton

/** Opens the dedicated conversation-search screen when tapped. */
@Composable
fun ChatListSearchBar(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    query: String? = null,
    onQueryChange: ((String) -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    onBack: (() -> Unit)? = null
) {
    val noRippleInteractionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 9.dp)
            .height(46.dp)
            .background(Color(0xFFF5F4F2), RoundedCornerShape(percent = 50))
            .then(
                if (query == null) Modifier.clickable(
                    interactionSource = noRippleInteractionSource,
                    indication = null,
                    onClick = onClick
                ) else Modifier
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(
                start = if (onBack == null) 14.dp else 5.dp,
                end = 16.dp
            ),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                ChatHeaderBackButton(
                    onClick = onBack,
                    modifier = Modifier.size(40.dp)
                )
            } else {
                Canvas(modifier = Modifier.size(22.dp)) {
                    val strokeWidth = 2.dp.toPx()
                    val lensRadius = 5.9.dp.toPx()
                    val lensCenter = Offset(size.width * 0.43f, size.height * 0.42f)
                    drawCircle(
                        color = Color(0xFF62686D),
                        radius = lensRadius,
                        center = lensCenter,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidth)
                    )
                    drawLine(
                        color = Color(0xFF62686D),
                        start = Offset(lensCenter.x + lensRadius * 0.72f, lensCenter.y + lensRadius * 0.72f),
                        end = Offset(size.width * 0.88f, size.height * 0.88f),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round
                    )
                }
            }
            if (query != null && onQueryChange != null) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.weight(1f).padding(start = 6.dp, end = 4.dp)
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = Color(0xFF202124), fontSize = 17.sp
                    ),
                    cursorBrush = SolidColor(Color(0xFF62686D)),
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) Text(
                                text = "Ask Meta AI or Search",
                                color = Color(0xFF62686D),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = 0.sp,
                                maxLines = 1
                            )
                            innerTextField()
                        }
                    }
                )
            } else {
                Text(
                    text = "Ask Meta AI or Search",
                    modifier = Modifier.padding(start = 6.dp),
                    color = Color(0xFF62686D),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Preview(
    name = "Chat List Search Bar - Screenshot Proportion",
    showBackground = true,
    backgroundColor = 0xFFFFFFFF,
    widthDp = 360,
    heightDp = 800
)
@Composable
private fun ChatListSearchBarPreview() {
    TeddyAppTheme(darkMode = false) {
        Column(
            modifier = Modifier.fillMaxSize().background(Color.White).padding(top = 24.dp)
        ) {
            ChatListHeader()
            ChatListSearchBar(onClick = {})
        }
    }
}
