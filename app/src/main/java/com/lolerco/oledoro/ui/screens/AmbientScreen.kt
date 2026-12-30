package com.lolerco.oledoro.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lolerco.oledoro.R
import com.lolerco.oledoro.data.DailyStudyStats
import com.lolerco.oledoro.data.GruvboxColor
import com.lolerco.oledoro.data.SessionLog
import com.lolerco.oledoro.ui.components.SessionLogSheet
import com.lolerco.oledoro.domain.TimerPhase
import com.lolerco.oledoro.domain.TimerState
import com.lolerco.oledoro.domain.TimerStatus
import com.lolerco.oledoro.ui.ambient.AmbientModeEffect
import com.lolerco.oledoro.ui.ambient.burnInShift
import com.lolerco.oledoro.ui.ambient.rememberBurnInShift
import com.lolerco.oledoro.ui.components.ControlsRow
import com.lolerco.oledoro.ui.components.NextPhasePreview
import com.lolerco.oledoro.ui.components.SettingsDialog
import com.lolerco.oledoro.ui.components.StudyStatsSheet
import com.lolerco.oledoro.ui.components.TimerDisplay
import com.lolerco.oledoro.ui.theme.AmbientCoolGray
import com.lolerco.oledoro.ui.theme.AmbientDimGray
import com.lolerco.oledoro.ui.theme.JetBrainsMono
import com.lolerco.oledoro.ui.theme.OledBlack
import com.lolerco.oledoro.ui.theme.OvertimeRed
import com.lolerco.oledoro.ui.utils.HapticHelper

@Composable
fun AmbientScreen(
    state: TimerState,
    themeColor: GruvboxColor,
    breakColor: GruvboxColor = GruvboxColor.AQUA,
    negativeColor: GruvboxColor = GruvboxColor.RED,
    isDimmingActive: Boolean,
    dimPercentage: Int,
    focusMinutes: Int = 25,
    shortBreakMinutes: Int = 5,
    longBreakMinutes: Int = 15,
    longBreakInterval: Int = 4,
    autoBrightenOnFinish: Boolean = true,
    statsUpdateTrigger: Long = 0L,
    dailyStatsProvider: () -> List<DailyStudyStats> = { emptyList() },
    sessionLogsProvider: () -> List<SessionLog> = { emptyList() },
    highlightedLogIdProvider: () -> String? = { null },
    onEditSessionLog: (String, Long) -> Unit = { _, _ -> },
    onDeleteSessionLog: (String) -> Unit = {},
    hasNotificationPermission: Boolean = true,
    onRequestNotificationPermission: () -> Unit = {},
    onToggleDimming: () -> Unit,
    onThemeColorChange: (GruvboxColor) -> Unit,
    onBreakColorChange: (GruvboxColor) -> Unit = {},
    onNegativeColorChange: (GruvboxColor) -> Unit = {},
    onDimPercentageChange: (Int) -> Unit,
    onFocusMinutesChange: (Int) -> Unit = {},
    onShortBreakMinutesChange: (Int) -> Unit = {},
    onLongBreakMinutesChange: (Int) -> Unit = {},
    onLongBreakIntervalChange: (Int) -> Unit = {},
    onAutoBrightenOnFinishChange: (Boolean) -> Unit = {},
    onStart: () -> Unit,
    onPause: () -> Unit,
    onFastForward: () -> Unit = {},
    onSkip: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    enableBurnInShift: Boolean = true
) {
    // Settings, Study Stats, and Session Log visibility states
    val context = LocalContext.current
    var settingsDialogVisible by remember { mutableStateOf(false) }
    var statsSheetVisible by remember { mutableStateOf(false) }
    var logSheetVisible by remember { mutableStateOf(false) }

    // Window management: dynamic screenBrightness based on lightbulb toggle and slider.
    // Lights up automatically when the stats or log drawer is opened, and resumes previous dimness when closed.
    AmbientModeEffect(
        dimmingEnabled = isDimmingActive && !statsSheetVisible && !logSheetVisible,
        dimPercentage = dimPercentage
    )

    // Anti-burn-in displacement offset
    val burnInOffset by rememberBurnInShift(enabled = enableBurnInShift)

    val isOvertime = state.isOvertime || state.status == TimerStatus.OVERTIME
    val isBreak = state.phase == TimerPhase.SHORT_BREAK || state.phase == TimerPhase.LONG_BREAK
    val clockColor = when {
        isOvertime -> negativeColor.color
        isBreak -> breakColor.color
        else -> themeColor.color
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        // Top Action Bar (Lightbulb + Session Logs below it, Brand Title & Gear Settings)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier.align(Alignment.TopStart),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Lightbulb button: toggles total dimming (reversed logic: bright = illuminated, dim = unlit)
                IconButton(
                    onClick = {
                        HapticHelper.performClick(context)
                        onToggleDimming()
                    }
                ) {
                    if (!isDimmingActive) {
                        Icon(
                            imageVector = Icons.Filled.Lightbulb,
                            contentDescription = "Bright Screen (Illuminated)",
                            tint = themeColor.color,
                            modifier = Modifier.size(28.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Lightbulb,
                            contentDescription = "Dim Screen (Unlit)",
                            tint = AmbientCoolGray,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Log History button below the lightbulb
                IconButton(
                    onClick = {
                        HapticHelper.performClick(context)
                        logSheetVisible = true
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = "Session Logs",
                        tint = AmbientCoolGray,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .height(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "oledoro",
                    color = AmbientCoolGray,
                    fontFamily = JetBrainsMono,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp
                )
            }

            // Gear button: opens SettingsDialog
            IconButton(
                modifier = Modifier.align(Alignment.TopEnd),
                onClick = {
                    HapticHelper.performClick(context)
                    settingsDialogVisible = true
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = AmbientCoolGray,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        // 1. Center Timer Display: strictly centered in the Box!
        // Never shifts or jumps when action controls appear/disappear.
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .burnInShift(burnInOffset)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Phase label (e.g. FOCUS, SHORT BREAK, or OVERTIME)
            val phaseText = if (isOvertime) {
                "OVERTIME • ${state.phase.displayName.uppercase()}"
            } else {
                state.phase.displayName.uppercase()
            }

            Text(
                text = phaseText,
                color = AmbientCoolGray,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                letterSpacing = 2.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Large JetBrains Mono countdown / overtime digits
            TimerDisplay(
                remainingMs = state.remainingMs,
                isOvertime = isOvertime,
                color = clockColor
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Next Phase Preview (e.g. "NEXT: 5 MIN BREAK")
            NextPhasePreview(
                previewText = state.nextPhasePreview,
                color = AmbientCoolGray
            )
        }

        // 2. Action Controls: Positioned below the timer block (always visible)
        // Decoupled from the Timer Column so the timer NEVER shifts.
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .burnInShift(burnInOffset)
                .offset(y = 150.dp)
        ) {
            ControlsRow(
                status = state.status,
                onStart = onStart,
                onPause = onPause,
                onFastForward = onFastForward,
                onSkip = onSkip,
                onReset = onReset,
                tint = AmbientCoolGray
            )
        }

        // Bottom container for notification banner and stats box
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .burnInShift(burnInOffset)
                .padding(bottom = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Notification permission banner (positioned above the stats box)
            if (!hasNotificationPermission) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .background(
                            color = Color(0x33FABD2F),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = Color(0x66FABD2F),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            HapticHelper.performClick(context)
                            onRequestNotificationPermission()
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.notification_permission_banner),
                        color = Color(0xFFFABD2F),
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            // Total time counters at bottom inside an ascii-like box.
            // Only the upper handle/title region responds to upward swipe so Android's
            // bottom-edge home navigation gesture never accidentally triggers the stats sheet.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .border(1.dp, AmbientDimGray, RoundedCornerShape(4.dp))
                    .background(Color(0xFF0C0C0C), RoundedCornerShape(4.dp))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .pointerInput(Unit) {
                            var accumulatedDragY = 0f
                            detectVerticalDragGestures(
                                onDragStart = { accumulatedDragY = 0f },
                                onDragEnd = { accumulatedDragY = 0f },
                                onDragCancel = { accumulatedDragY = 0f },
                                onVerticalDrag = { change, dragAmount ->
                                    accumulatedDragY += dragAmount
                                    if (accumulatedDragY < -18f && !statsSheetVisible) {
                                        change.consume()
                                        HapticHelper.performClick(context)
                                        statsSheetVisible = true
                                    }
                                }
                            )
                        }
                        .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 6.dp)
                ) {
                    // Subtle slide-up affordance
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(2.dp)
                            .background(AmbientDimGray.copy(alpha = 0.7f), RoundedCornerShape(1.dp))
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = "[ your stats ]",
                        color = themeColor.color,
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
                ) {
                    Text(
                        text = "total focus time: ${formatTime(state.totalFocusTimeMs)}",
                        color = AmbientCoolGray,
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "total break time: ${formatTime(state.totalBreakTimeMs)}",
                        color = AmbientCoolGray,
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp
                    )
                }
            }
        }

        // Settings Dialog Modal
        if (settingsDialogVisible) {
            SettingsDialog(
                selectedThemeColor = themeColor,
                onThemeColorChange = onThemeColorChange,
                selectedBreakColor = breakColor,
                onBreakColorChange = onBreakColorChange,
                selectedNegativeColor = negativeColor,
                onNegativeColorChange = onNegativeColorChange,
                dimPercentage = dimPercentage,
                onDimPercentageChange = onDimPercentageChange,
                focusMinutes = focusMinutes,
                onFocusMinutesChange = onFocusMinutesChange,
                shortBreakMinutes = shortBreakMinutes,
                onShortBreakMinutesChange = onShortBreakMinutesChange,
                longBreakMinutes = longBreakMinutes,
                onLongBreakMinutesChange = onLongBreakMinutesChange,
                longBreakInterval = longBreakInterval,
                onLongBreakIntervalChange = onLongBreakIntervalChange,
                autoBrightenOnFinish = autoBrightenOnFinish,
                onAutoBrightenOnFinishChange = onAutoBrightenOnFinishChange,
                onDismiss = { settingsDialogVisible = false }
            )
        }

        // Back handler to dismiss stats sheet
        BackHandler(enabled = statsSheetVisible) {
            statsSheetVisible = false
        }

        // Scrim backdrop behind sheet
        AnimatedVisibility(
            visible = statsSheetVisible,
            enter = fadeIn(animationSpec = tween(durationMillis = 200)),
            exit = fadeOut(animationSpec = tween(durationMillis = 200))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        statsSheetVisible = false
                    }
            )
        }

        // Study Stats Sheet sliding from the bottom upwards
        AnimatedVisibility(
            visible = statsSheetVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(
                initialOffsetY = { fullHeight -> fullHeight },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
            exit = slideOutVertically(
                targetOffsetY = { fullHeight -> fullHeight },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.85f)
                    .padding(start = 12.dp, end = 12.dp, bottom = 16.dp)
            ) {
                val dailyStats = remember(statsUpdateTrigger) { dailyStatsProvider() }
                StudyStatsSheet(
                    dailyStats = dailyStats,
                    focusColor = themeColor.color,
                    breakColor = breakColor.color,
                    accentColor = themeColor.color,
                    onDismiss = { statsSheetVisible = false }
                )
            }
        }

        // Back handler to dismiss log history drawer
        BackHandler(enabled = logSheetVisible) {
            logSheetVisible = false
        }

        // Scrim backdrop behind left log drawer
        AnimatedVisibility(
            visible = logSheetVisible,
            enter = fadeIn(animationSpec = tween(durationMillis = 200)),
            exit = fadeOut(animationSpec = tween(durationMillis = 200))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        logSheetVisible = false
                    }
            )
        }

        // Session Log History Drawer sliding in from the left
        AnimatedVisibility(
            visible = logSheetVisible,
            modifier = Modifier.align(Alignment.CenterStart),
            enter = slideInHorizontally(
                initialOffsetX = { fullWidth -> -fullWidth },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
            exit = slideOutHorizontally(
                targetOffsetX = { fullWidth -> -fullWidth },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.84f)
                    .widthIn(max = 360.dp)
                    .fillMaxHeight()
                    .padding(start = 12.dp, top = 20.dp, bottom = 20.dp, end = 12.dp)
            ) {
                val logs = remember(statsUpdateTrigger) { sessionLogsProvider() }
                val highlightedLogId = remember(statsUpdateTrigger) { highlightedLogIdProvider() }
                SessionLogSheet(
                    logs = logs,
                    highlightedLogId = highlightedLogId,
                    focusColor = themeColor.color,
                    breakColor = breakColor.color,
                    accentColor = themeColor.color,
                    onEditLog = onEditSessionLog,
                    onDeleteLog = onDeleteSessionLog,
                    onDismiss = { logSheetVisible = false }
                )
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%d:%02d", minutes, seconds)
}
