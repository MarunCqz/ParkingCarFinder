package com.parkingcarfinder.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.parkingcarfinder.app.ParkingUiState
import com.parkingcarfinder.app.data.ParkingRecord
import com.parkingcarfinder.app.data.ParkingRules
import com.parkingcarfinder.app.data.ParkingStatus

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(
    state: ParkingUiState,
    modifier: Modifier = Modifier,
    deleting: Boolean = false,
    onOpenRecord: (String) -> Unit,
    onLoadDemo: () -> Unit,
    onDeleteRecords: (Set<String>, (Result<List<String>>) -> Unit) -> Unit,
    onMessage: (String) -> Unit,
) {
    val selectedIds = remember { mutableStateListOf<String>() }
    var selectionMode by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val allSelected = state.records.isNotEmpty() && state.records.all { it.id in selectedIds }

    fun leaveSelection() {
        if (deleting) return
        selectedIds.clear()
        selectionMode = false
        showDeleteDialog = false
    }

    fun toggle(id: String) {
        if (deleting) return
        if (id in selectedIds) selectedIds.remove(id) else selectedIds.add(id)
    }

    fun enterSelection(id: String) {
        if (deleting) return
        selectionMode = true
        if (id !in selectedIds) selectedIds.add(id)
    }

    if (showDeleteDialog) {
        val count = selectedIds.size
        AlertDialog(
            onDismissRequest = { if (!deleting) showDeleteDialog = false },
            title = { Text("删除选中的 $count 条记录？") },
            text = {
                Text("这些记录的照片、文字和停车位置会一并从应用内删除，操作后无法恢复。已经导出到相册的副本不受影响。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        val ids = selectedIds.toSet()
                        onDeleteRecords(ids) { result ->
                            result.onSuccess { deleted ->
                                selectedIds.removeAll(deleted.toSet())
                                if (deleted.isEmpty()) {
                                    onMessage("删除失败，记录仍然保留，请稍后重试")
                                } else if (selectedIds.isEmpty()) {
                                    selectionMode = false
                                    onMessage("已删除 ${deleted.size} 条停车记录")
                                } else {
                                    onMessage("已删除 ${deleted.size} 条，另有 ${ids.size - deleted.size} 条未能删除")
                                }
                            }.onFailure {
                                onMessage("批量删除失败，记录仍然保留")
                            }
                        }
                    },
                    enabled = selectedIds.isNotEmpty() && !deleting,
                ) {
                    Text("全部删除", color = Danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                    enabled = !deleting,
                ) {
                    Text("取消")
                }
            },
        )
    }

    Box(modifier = modifier.fillMaxSize().background(Paper)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 18.dp,
                bottom = if (selectionMode) 108.dp else 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                if (selectionMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { leaveSelection() },
                            enabled = !deleting,
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "退出多选")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "已选择 ${selectedIds.size} 条",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Ink,
                            )
                            Text(
                                text = "点击任意记录可选中或取消",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                            )
                        }
                        TextButton(
                            onClick = {
                                if (allSelected) {
                                    selectedIds.clear()
                                } else {
                                    selectedIds.clear()
                                    selectedIds.addAll(state.records.map { it.id })
                                }
                            },
                            enabled = !deleting,
                        ) {
                            Text(
                                text = if (allSelected) "取消全选" else "全选",
                                color = Pine,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column {
                            Text("停车记录", style = MaterialTheme.typography.headlineLarge, color = Ink)
                            Text(
                                "长按一条记录，可多选并批量删除。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Muted,
                            )
                        }
                        StatusPill(text = "${state.records.size} 条", background = SkySoft)
                    }
                }
            }
            if (!selectionMode) {
                item {
                    OutlinedInfoCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                        ) {
                            Icon(Icons.Rounded.DateRange, null, tint = Pine, modifier = Modifier.size(22.dp))
                            Column {
                                Text(
                                    "到期后先停止展示，再清理本地文件",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Ink,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "系统省电策略可能让文件清理稍有延迟；到期后不会再出现在列表或首页。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Muted,
                                )
                            }
                        }
                    }
                }
            }
            if (state.records.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        colors = CardDefaults.cardColors(containerColor = CardWhite),
                    ) {
                        EmptyState(
                            icon = Icons.Rounded.List,
                            title = "还没有停车记录",
                            body = "记录第一处车位后，这里会按时间保存你的找车线索。",
                        )
                        Button(
                            onClick = onLoadDemo,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 20.dp, bottom = 22.dp)
                                .height(52.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalYellow,
                                contentColor = Ink,
                            ),
                        ) {
                            Icon(Icons.Rounded.Star, null)
                            Spacer(Modifier.size(8.dp))
                            Text("载入演示记录", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                items(state.records, key = { it.id }) { record ->
                    HistoryCard(
                        record = record,
                        now = state.now,
                        selectionMode = selectionMode,
                        selected = record.id in selectedIds,
                        enabled = !deleting,
                        onClick = {
                            if (selectionMode) toggle(record.id) else onOpenRecord(record.id)
                        },
                        onLongClick = {
                            if (selectionMode) toggle(record.id) else enterSelection(record.id)
                        },
                    )
                }
            }
        }

        if (selectionMode) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                shape = RoundedCornerShape(24.dp),
                color = Ink,
                shadowElevation = 12.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { leaveSelection() },
                        enabled = !deleting,
                    ) {
                        Text("取消", color = Color.White.copy(alpha = 0.78f))
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = { showDeleteDialog = true },
                        enabled = selectedIds.isNotEmpty() && !deleting,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalYellow,
                            contentColor = Ink,
                            disabledContainerColor = Color.White.copy(alpha = 0.16f),
                        ),
                    ) {
                        Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.size(7.dp))
                        Text(
                            if (selectedIds.isEmpty()) "删除" else "删除 ${selectedIds.size} 条",
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryCard(
    record: ParkingRecord,
    now: Long,
    selectionMode: Boolean,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) SignalYellowSoft else CardWhite,
        ),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                    enabled = enabled,
                    colors = CheckboxDefaults.colors(
                        checkedColor = Ink,
                        checkmarkColor = SignalYellow,
                        uncheckedColor = Muted,
                    ),
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
            val photo = record.coverPhoto
            if (photo != null) {
                StoredPhoto(
                    path = photo.filePath,
                    contentDescription = "${record.title} 缩略图",
                    modifier = Modifier
                        .size(width = 104.dp, height = 100.dp)
                        .clip(RoundedCornerShape(18.dp)),
                    maxDimension = 420,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 104.dp, height = 100.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(SkySoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Place,
                        null,
                        tint = Ink,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }
            Spacer(Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = record.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = formatDateTime(record.createdAt),
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                        )
                    }
                    if (!selectionMode) {
                        Icon(Icons.Rounded.KeyboardArrowRight, null, tint = Muted)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (record.status) {
                        ParkingStatus.CURRENT -> StatusPill(
                            text = "当前车位",
                            background = SignalYellowSoft,
                        )
                        ParkingStatus.FOUND -> StatusPill(
                            text = "已找到车",
                            background = PineSoft,
                            foreground = Pine,
                        )
                        ParkingStatus.HISTORY -> StatusPill(text = "历史记录", background = Mist)
                    }
                    if (record.isDemo) StatusPill(text = "演示", background = SkySoft)
                }
                Spacer(Modifier.height(7.dp))
                Text(
                    text = "${record.photos.size} 张照片 · ${ParkingRules.remainingLabel(record.expiresAt, now)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    maxLines = 1,
                )
            }
        }
    }
}
