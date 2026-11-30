package com.streakforces.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.streakforces.app.ui.theme.habitColors

/** A habit's round icon: its emoji, or the first letter of its name, on its color. */
@Composable
fun HabitAvatar(name: String, emoji: String?, colorKey: String, modifier: Modifier = Modifier) {
    val colors = habitColors(colorKey)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(colors.container),
    ) {
        Text(
            text = emoji ?: name.take(1).uppercase(),
            fontSize = if (emoji != null) 22.sp else 18.sp,
            color = colors.main,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
