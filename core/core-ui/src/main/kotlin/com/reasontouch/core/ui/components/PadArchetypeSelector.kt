package com.reasontouch.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reasontouch.core.data.PadArchetype
import com.reasontouch.core.ui.theme.ReasonTouchTheme

@Composable
fun PadArchetypeSelector(
    selectedArchetype: PadArchetype,
    onArchetypeSelected: (PadArchetype) -> Unit,
    modifier: Modifier = Modifier
) {
    val skin = ReasonTouchTheme.skin

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "PAD ARCHETYPE",
            color = skin.textSecondary,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.5.sp
        )

        val archetypes = PadArchetype.entries.toList()
        archetypes.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { archetype ->
                    val isSelected = archetype == selectedArchetype
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(skin.cornerRadiusSmall))
                            .background(if (isSelected) skin.accent.copy(alpha = 0.2f) else skin.panelAlt)
                            .border(1.5.dp, if (isSelected) skin.accent else skin.border, RoundedCornerShape(skin.cornerRadiusSmall))
                            .clickable { onArchetypeSelected(archetype) }
                            .padding(horizontal = skin.paddingMedium, vertical = 8.dp)
                    ) {
                        Column {
                            Text(
                                text = archetype.displayName,
                                color = if (isSelected) skin.accent else skin.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = archetype.description,
                                color = skin.textSecondary,
                                fontSize = 9.sp,
                                maxLines = 2,
                                lineHeight = 11.sp
                            )
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1E1E24)
@Composable
fun PadArchetypeSelectorPreview() {
    ReasonTouchTheme {
        Box(modifier = Modifier.padding(16.dp).width(360.dp)) {
            PadArchetypeSelector(
                selectedArchetype = PadArchetype.HARMONIC_PULSE,
                onArchetypeSelected = {}
            )
        }
    }
}
