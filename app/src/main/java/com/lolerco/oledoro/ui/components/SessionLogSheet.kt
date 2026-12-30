package com.lolerco.oledoro.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.lolerco.oledoro.data.SessionLog
import com.lolerco.oledoro.data.SessionLogStatus
import com.lolerco.oledoro.domain.TimerPhase
import com.lolerco.oledoro.ui.theme.AmbientCoolGray
import com.lolerco.oledoro.ui.theme.AmbientDimGray
import com.lolerco.oledoro.ui.theme.JetBrainsMono
import com.lolerco.oledoro.ui.theme.OledBlack
import com.lolerco.oledoro.ui.theme.OvertimeRed
import com.lolerco.oledoro.ui.utils.HapticHelper
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val logTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

private fun formatLogDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}

private fun formatLogTimestamp(log: SessionLog, todayStr: String): String {
    val timeStr = try {
        Instant.ofEpochMilli(log.startedAtMs)
            .atZone(ZoneId.systemDefault())
            .toLocalTime()
            .format(logTimeFormatter)
    } catch (_: Exception) {
        "--:--"
    }
    val dateLabel = if (log.date == todayStr) "today" else log.date
    return "$timeStr · $dateLabel"
}

@Composable
fun SessionLogSheet(
    logs: List<SessionLog>,
    highlightedLogId: String?,
    focusColor: Color,
    breakColor: Color,
    accentColor: Color = focusColor,
    onEditLog: (logId: String, newDurationMs: Long) -> Unit,
    onDeleteLog: (logId: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var editingLogId by remember { mutableStateOf<String?>(null) }
    val editingLog = logs.find { it.id == editingLogId }
    val todayStr = remember(logs.size) { LocalDate.now().toString() }

    Card(
        modifier = modifier
            .fillMaxHeight()
            .pointerInput(Unit) {
                var dragX = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragX = 0f },
                    onDragEnd = { dragX = 0f },
                    onDragCancel = { dragX = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        dragX += dragAmount
                        if (dragX < -25f) {
                            change.consume()
                            onDismiss()
                        }
                    }
                )
            },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = OledBlack),
        border = BorderStroke(1.dp, AmbientDimGray)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SESSION LOGS",
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = accentColor,
                        letterSpacing = 2.sp
                    )
                    Text(
                        text = "tap entry to edit duration",
                        fontFamily = JetBrainsMono,
                        fontSize = 10.sp,
                        color = AmbientCoolGray
                    )
                }
                IconButton(
                    onClick = {
                        HapticHelper.performClick(context)
                        onDismiss()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = AmbientCoolGray
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (logs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFF0A0A0A), RoundedCornerShape(10.dp))
                        .border(1.dp, Color(0xFF1F1F1F), RoundedCornerShape(10.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "no sessions logged yet.\nstart, pause, or skip a session to log it.",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = AmbientCoolGray,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(logs, key = { it.id }) { log ->
                        val isHighlighted = log.id == highlightedLogId
                        val phaseColor = if (log.phase == TimerPhase.FOCUS) focusColor else breakColor
                        SessionLogItemCard(
                            log = log,
                            isHighlighted = isHighlighted,
                            phaseColor = phaseColor,
                            todayStr = todayStr,
                            onClick = {
                                HapticHelper.performClick(context)
                                editingLogId = log.id
                            }
                        )
                    }
                }
            }
        }
    }

    if (editingLog != null) {
        val phaseColor = if (editingLog.phase == TimerPhase.FOCUS) focusColor else breakColor
        EditSessionLogDialog(
            log = editingLog,
            accentColor = phaseColor,
            todayStr = todayStr,
            onSave = { newDurationMs ->
                onEditLog(editingLog.id, newDurationMs)
                editingLogId = null
            },
            onDelete = {
                onDeleteLog(editingLog.id)
                editingLogId = null
            },
            onDismiss = { editingLogId = null }
        )
    }
}

@Composable
private fun SessionLogItemCard(
    log: SessionLog,
    isHighlighted: Boolean,
    phaseColor: Color,
    todayStr: String,
    onClick: () -> Unit
) {
    val statusLabel = when (log.status) {
        SessionLogStatus.ACTIVE -> "ACTIVE"
        SessionLogStatus.PAUSED -> "PAUSED"
        SessionLogStatus.DONE -> when {
            isHighlighted -> "LAST"
            log.wasSkipped -> "SKIPPED"
            else -> "DONE"
        }
    }

    val borderColor = if (isHighlighted) phaseColor else Color(0xFF222222)
    val borderWidth = if (isHighlighted) 1.5.dp else 1.dp
    val bgColor = if (isHighlighted) phaseColor.copy(alpha = 0.12f) else Color(0xFF0C0C0C)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor, RoundedCornerShape(10.dp))
            .border(borderWidth, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isHighlighted) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(phaseColor, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = log.phase.displayName.uppercase(),
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = phaseColor,
                    letterSpacing = 1.sp
                )
            }

            Text(
                text = "[ $statusLabel ]",
                fontFamily = JetBrainsMono,
                fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Normal,
                fontSize = 10.sp,
                color = if (isHighlighted) phaseColor else AmbientCoolGray
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatLogTimestamp(log, todayStr),
                fontFamily = JetBrainsMono,
                fontSize = 10.sp,
                color = AmbientCoolGray
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatLogDuration(log.durationMs),
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color.White
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit duration",
                    tint = if (isHighlighted) phaseColor else AmbientCoolGray,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun EditSessionLogDialog(
    log: SessionLog,
    accentColor: Color,
    todayStr: String,
    onSave: (Long) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val initialTotalSeconds = (log.durationMs / 1000L).coerceAtLeast(0L)
    var minutes by remember(log.id) { mutableIntStateOf((initialTotalSeconds / 60L).toInt().coerceIn(0, 999)) }
    var seconds by remember(log.id) { mutableIntStateOf((initialTotalSeconds % 60L).toInt().coerceIn(0, 59)) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = OledBlack),
            border = BorderStroke(1.dp, AmbientDimGray)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "EDIT LOG",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = accentColor,
                            letterSpacing = 2.sp
                        )
                        Text(
                            text = "${log.phase.displayName.lowercase()} · ${formatLogTimestamp(log, todayStr)}",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            color = AmbientCoolGray
                        )
                    }
                    IconButton(
                        onClick = {
                            HapticHelper.performClick(context)
                            onDismiss()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = AmbientCoolGray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                NumberInputField(
                    label = "MINUTES",
                    value = minutes,
                    onValueChange = { minutes = it },
                    themeColor = accentColor,
                    minValue = 0,
                    maxValue = 999,
                    unit = "min",
                    context = context
                )

                Spacer(modifier = Modifier.height(12.dp))

                NumberInputField(
                    label = "SECONDS",
                    value = seconds,
                    onValueChange = { seconds = it },
                    themeColor = accentColor,
                    minValue = 0,
                    maxValue = 59,
                    unit = "sec",
                    context = context
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, OvertimeRed.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .clickable {
                                HapticHelper.performClick(context)
                                onDelete()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete log",
                            tint = OvertimeRed,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, AmbientDimGray, RoundedCornerShape(8.dp))
                                .clickable {
                                    HapticHelper.performClick(context)
                                    onDismiss()
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "CANCEL",
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = AmbientCoolGray
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(accentColor.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                                .border(1.dp, accentColor, RoundedCornerShape(8.dp))
                                .clickable {
                                    HapticHelper.performClick(context)
                                    val totalMs = (minutes.toLong() * 60L + seconds.toLong()) * 1000L
                                    onSave(totalMs)
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "SAVE",
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = accentColor
                            )
                        }
                    }
                }
            }
        }
    }
}
