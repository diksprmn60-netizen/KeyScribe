package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.KeyboardSettings
import com.example.data.SettingsRepository
import com.example.data.SwipeGestureAction
import com.example.data.SwipeGestureDirection
import com.example.data.SwipeGestureSensitivity
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun TypingSwipeGesturesSubPage(
    settings: KeyboardSettings,
    settingsRepository: SettingsRepository,
    scope: CoroutineScope,
) {
    val colors = MaterialTheme.colorScheme
    var pickingDirection by remember { mutableStateOf<SwipeGestureDirection?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(
            title = stringResource(R.string.sub_typing_gestures_title),
            icon = Icons.Filled.Gesture,
        ) {
            ToggleRow(
                title = stringResource(R.string.gestures_master_title),
                subtitle = stringResource(R.string.gestures_master_subtitle),
                checked = settings.swipeGesturesEnabled,
                onCheckedChange = { scope.launch { settingsRepository.setSwipeGesturesEnabled(it) } },
            )
            ToggleRow(
                title = stringResource(R.string.gestures_backspace_word_title),
                subtitle = stringResource(R.string.gestures_backspace_word_subtitle),
                checked = settings.backspaceSwipeDeleteWord,
                onCheckedChange = { scope.launch { settingsRepository.setBackspaceSwipeDeleteWord(it) } },
            )
            Text(
                text = stringResource(R.string.gestures_sensitivity_label),
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                color = colors.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SwipeGestureSensitivity.entries.forEach { level ->
                    val selected = settings.swipeGestureSensitivity == level
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) colors.primary else colors.background)
                            .border(
                                1.dp,
                                if (selected) colors.primary else colors.outlineVariant,
                                RoundedCornerShape(10.dp),
                            )
                            .clickable(enabled = settings.swipeGesturesEnabled) {
                                scope.launch { settingsRepository.setSwipeGestureSensitivity(level) }
                            }
                            .alpha(if (settings.swipeGesturesEnabled) 1f else 0.5f)
                            .testTag("swipe_sensitivity_${level.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = level.label,
                                fontFamily = DisplayFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) colors.onPrimary else colors.onSurface,
                            )
                            Text(
                                text = "${level.triggerDistanceDp.toInt()}dp",
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = if (selected) colors.onPrimary.copy(alpha = 0.85f) else colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        SectionCard(
            title = stringResource(R.string.gestures_directions_title),
            icon = Icons.Filled.TouchApp,
        ) {
            SwipeGestureDirection.entries.forEach { dir ->
                val currentAction = settings.actionForDirection(dir)
                DirectionActionRow(
                    direction = dir,
                    action = currentAction,
                    enabled = settings.swipeGesturesEnabled,
                    onClick = { pickingDirection = dir },
                )
            }
            Text(
                text = "Spacebar horizontal cursor scrubbing and two-finger fast typing remain uninterrupted.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { scope.launch { settingsRepository.resetSwipeGestures() } },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("swipe_gestures_reset"),
            ) {
                Icon(
                    imageVector = Icons.Filled.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(stringResource(R.string.gestures_reset_defaults))
            }
        }
    }

    val activeDir = pickingDirection
    if (activeDir != null) {
        val selectedAction = settings.actionForDirection(activeDir)
        AlertDialog(
            onDismissRequest = { pickingDirection = null },
            title = {
                Text(
                    text = "${activeDir.label} · ${stringResource(R.string.gestures_picker_title)}",
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SwipeGestureAction.entries.forEach { action ->
                        val isSelected = action == selectedAction
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isSelected) colors.primaryContainer else colors.surfaceVariant.copy(alpha = 0.5f)
                                )
                                .border(
                                    width = if (isSelected) 1.2.dp else 0.8.dp,
                                    color = if (isSelected) colors.primary else colors.outlineVariant,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    scope.launch {
                                        settingsRepository.setSwipeGestureAction(activeDir, action)
                                    }
                                    pickingDirection = null
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("swipe_gesture_action_${action.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = action.label,
                                    fontFamily = DisplayFontFamily,
                                    fontSize = 14.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    color = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                                )
                                Text(
                                    text = action.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) colors.onPrimaryContainer.copy(alpha = 0.85f) else colors.onSurfaceVariant,
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = colors.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { pickingDirection = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Close")
                }
            },
        )
    }
}

@Composable
private fun DirectionActionRow(
    direction: SwipeGestureDirection,
    action: SwipeGestureAction,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isAssigned = action != SwipeGestureAction.NONE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isAssigned) colors.primaryContainer.copy(alpha = 0.45f) else colors.background)
            .border(
                width = 1.dp,
                color = if (isAssigned) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("swipe_gesture_row_${direction.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isAssigned) colors.primary else colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = directionIcon(direction),
                contentDescription = direction.label,
                tint = if (isAssigned) colors.onPrimary else colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = direction.label,
                fontFamily = DisplayFontFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
            )
            Text(
                text = action.label,
                fontFamily = MonoFontFamily,
                fontSize = 11.sp,
                fontWeight = if (isAssigned) FontWeight.Bold else FontWeight.Normal,
                color = if (isAssigned) colors.primary else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Change ${direction.label} action",
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

private fun directionIcon(direction: SwipeGestureDirection): ImageVector = when (direction) {
    SwipeGestureDirection.LEFT -> Icons.AutoMirrored.Filled.KeyboardArrowLeft
    SwipeGestureDirection.RIGHT -> Icons.AutoMirrored.Filled.KeyboardArrowRight
    SwipeGestureDirection.UP -> Icons.Filled.KeyboardArrowUp
    SwipeGestureDirection.DOWN -> Icons.Filled.KeyboardArrowDown
}

private fun KeyboardSettings.actionForDirection(direction: SwipeGestureDirection): SwipeGestureAction =
    when (direction) {
        SwipeGestureDirection.LEFT -> swipeLeftAction
        SwipeGestureDirection.RIGHT -> swipeRightAction
        SwipeGestureDirection.UP -> swipeUpAction
        SwipeGestureDirection.DOWN -> swipeDownAction
    }
