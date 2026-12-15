package com.parkingcarfinder.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.parkingcarfinder.app.ParkingUiState
import com.parkingcarfinder.app.data.ParkingRecord
import com.parkingcarfinder.app.data.ParkingRules
import com.parkingcarfinder.app.data.ParkingStatus

@Composable
fun HistoryScreen(
    state: ParkingUiState,
    modifier: Modifier = Modifier,
    onOpenRecord: (String) -> Unit,
    onLoadDemo: () -> Unit,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().background(Paper),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 18.dp,
            bottom = 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text("停车记录", style = MaterialTheme.typography.headlineLarge, color = Ink)
                    Text(
                        "旧记录会保留照片，新记录不会覆盖它们。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Muted,
                    )
                }
                StatusPill(text = "${state.records.size} 条", background = SkySoft)
            }
        }
        item {
            OutlinedInfoCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    Icon(Icons.Rounded.Schedule, null, tint = Pine, modifier = Modifier.size(22.dp))
                    Column {
                        Text(
                            "到期后先停止展示，再清理本地文件",
                            style = MaterialTheme.typography.labelLarge,
                            color = Ink,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "系统省电策略可能让文件清理稍有延迟；记录到期后不会再出现在列表或首页。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                        )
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
                        icon = Icons.Rounded.Inventory2,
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
                        Icon(Icons.Rounded.AutoAwesome, null)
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
                    onClick = { onOpenRecord(record.id) },
                )
            }
        }
    }
}

@Composable
private fun HistoryCard(
    record: ParkingRecord,
    now: Long,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val photo = record.coverPhoto
            if (photo != null) {
                StoredPhoto(
                    path = photo.filePath,
                    contentDescription = "${record.title} 缩略图",
                    modifier = Modifier
                        .size(width = 112.dp, height = 106.dp)
                        .clip(RoundedCornerShape(18.dp)),
                    maxDimension = 420,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 112.dp, height = 106.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(SkySoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.DirectionsCar,
                        null,
                        tint = Ink,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }
            Spacer(Modifier.size(14.dp))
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
                    Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
                }
                Spacer(Modifier.height(11.dp))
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
