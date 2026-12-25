package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.PoemMood

@Composable
fun MoodPill(
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    prefix: String? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(accentColor.copy(alpha = 0.14f))
            .border(0.75.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(5.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Text(
            text = if (prefix != null) "$prefix $label" else label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun PoemMoodBadge(
    moodName: String,
    modifier: Modifier = Modifier,
    prefix: String? = null,
) {
    val mood = PoemMood.fromNameOrDefault(moodName)
    MoodPill(
        label = mood.label,
        accentColor = mood.color,
        prefix = prefix,
        modifier = modifier,
    )
}
