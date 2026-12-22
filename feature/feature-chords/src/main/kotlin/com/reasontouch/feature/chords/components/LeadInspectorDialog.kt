package com.reasontouch.feature.chords.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reasontouch.core.composition.SectionType
import com.reasontouch.core.playback.GrooveModifierState
import com.reasontouch.core.playback.InspectorState
import com.reasontouch.core.ui.components.InspectorControlPanel
import com.reasontouch.core.ui.theme.ReasonTouchTheme
import com.reasontouch.feature.chords.LeadPresets

@Composable
fun LeadInspectorDialog(
    barIndex: Int,
    inspectorState: InspectorState,
    initialSectionType: SectionType? = null,
    onApplySection: ((SectionType?) -> Unit)? = null,
    onTranspose: (Int) -> Unit,
    onGrooveChange: (GrooveModifierState) -> Unit,
    onAddBar: (() -> Unit)? = null,
    onApplyPreset: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val skin = ReasonTouchTheme.skin
    var selectedPresetKey by remember(barIndex) { mutableStateOf(LeadPresets.all.keys.first()) }
    var draftSectionType by remember(initialSectionType) { mutableStateOf(initialSectionType) }
    var hasEditedParams by remember(barIndex) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC111115))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(380.dp)
                .heightIn(max = 600.dp)
                .clip(RoundedCornerShape(skin.cornerRadiusMedium))
                .background(skin.panel)
                .border(1.dp, skin.border, RoundedCornerShape(skin.cornerRadiusMedium))
                .clickable(enabled = false) {}
                .padding(skin.paddingLarge)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LEAD INSPECTOR — BAR ${barIndex + 1}",
                    color = skin.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "✕",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(skin.paddingMedium))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                InspectorControlPanel(
                    inspectorState = inspectorState,
                    onTransposeChange = { delta ->
                        hasEditedParams = true
                        onTranspose(delta)
                    },
                    onGrooveChange = { newGroove ->
                        hasEditedParams = true
                        onGrooveChange(newGroove)
                    },
                    onAddBar = onAddBar,
                    currentSectionType = draftSectionType,
                    onSectionSelected = { newType: SectionType? -> draftSectionType = newType }
                )

                Spacer(Modifier.height(skin.paddingMedium))
                Text(
                    text = "SELECT LEAD MELODY PRESET",
                    color = skin.textSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.5.sp
                )
                Spacer(Modifier.height(4.dp))

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LeadPresets.all.entries.toList().forEach { (key, preset) ->
                        val isSelected = selectedPresetKey == key
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(skin.cornerRadiusSmall))
                                .background(if (isSelected) skin.accent.copy(alpha = 0.2f) else skin.panelAlt)
                                .border(1.5.dp, if (isSelected) skin.accent else skin.border, RoundedCornerShape(skin.cornerRadiusSmall))
                                .clickable {
                                    selectedPresetKey = key
                                    hasEditedParams = true
                                }
                                .padding(horizontal = skin.paddingMedium, vertical = 8.dp)
                        ) {
                            Column {
                                Text(text = preset.name, color = skin.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(text = preset.description, color = skin.textSecondary, fontSize = 9.sp)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(skin.paddingMedium))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(skin.panelAlt, RoundedCornerShape(skin.cornerRadiusSmall))
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "CANCEL", color = skin.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(skin.accent, RoundedCornerShape(skin.cornerRadiusSmall))
                        .clickable {
                            onApplySection?.invoke(draftSectionType)
                            if (hasEditedParams) {
                                onApplyPreset(selectedPresetKey)
                            }
                            onDismiss()
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "APPLY", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
