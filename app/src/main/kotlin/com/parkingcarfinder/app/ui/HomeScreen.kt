package com.parkingcarfinder.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.parkingcarfinder.app.ParkingUiState
import com.parkingcarfinder.app.data.ParkingRecord
import com.parkingcarfinder.app.data.ParkingRules

@Composable
fun HomeScreen(
    state: ParkingUiState,
    modifier: Modifier = Modifier,
    onOpenRecord: (String) -> Unit,
    onNewRecord: () -> Unit,
    onQuickCapture: () -> Unit,
    onMarkFound: (String) -> Unit,
    onLoadDemo: () -> Unit,
    onOpenMap: (String) -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Paper)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "泊记",
                    style = MaterialTheme.typography.headlineLarge,
                    color = Ink,
                )
                Text(
                    text = "停好车，记住它。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                )
            }
            StatusPill(
                text = "离线演示版",
                background = SkySoft,
                icon = Icons.Rounded.Star,
            )
        }
        Spacer(Modifier.height(22.dp))
        OutlinedInfoCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SignalYellowSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Info, null, tint = Ink)
                }
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "自动提醒正在等待真机验证",
                        style = MaterialTheme.typography.labelLarge,
                        color = Ink,
                    )
                    Text(
                        text = "可在「我的」里体验模拟断开发送通知",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                }
                Icon(Icons.Rounded.KeyboardArrowRight, null, tint = Muted)
            }
        }
        Spacer(Modifier.height(24.dp))

        val current = state.currentRecord
        if (current == null) {
            NoCurrentRecord(
                onNewRecord = onNewRecord,
                onQuickCapture = onQuickCapture,
                onLoadDemo = onLoadDemo,
            )
        } else {
            SectionLabel(text = "当前车位", trailing = "点击照片直接拍摄")
            Spacer(Modifier.height(12.dp))
            CurrentParkingCard(
                record = current,
                now = state.now,
                onClick = { onOpenRecord(current.id) },
                onQuickCapture = onQuickCapture,
                onMarkFound = { onMarkFound(current.id) },
                onOpenMap = { onOpenMap(current.id) },
                onNewRecord = onNewRecord,
            )
        }
        Spacer(Modifier.height(24.dp))
        PhotoTipCard()
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun NoCurrentRecord(
    onNewRecord: () -> Unit,
    onQuickCapture: () -> Unit,
    onLoadDemo: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onQuickCapture)
                .padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            EmptyState(
                icon = Icons.Rounded.Place,
                title = "还没有当前车位",
                body = "点这里拍下第一张车位序号，再跟随提示补充分区和方向。",
            )
            StatusPill(
                text = "点击主卡片直接开始引导拍摄",
                background = SignalYellow,
                icon = Icons.Rounded.AddCircle,
            )
        }
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 22.dp)) {
            Button(
                onClick = onNewRecord,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SignalYellow, contentColor = Ink),
            ) {
                Icon(Icons.Rounded.AddCircle, null)
                Spacer(Modifier.size(8.dp))
                Text("记录新车位", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onLoadDemo,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Text("载入演示记录", color = Ink)
            }
        }
    }
}

@Composable
private fun CurrentParkingCard(
    record: ParkingRecord,
    now: Long,
    onClick: () -> Unit,
    onQuickCapture: () -> Unit,
    onMarkFound: () -> Unit,
    onOpenMap: () -> Unit,
    onNewRecord: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(30.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    ) {
        val cover = record.coverPhoto
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(238.dp)
                .padding(8.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onQuickCapture),
        ) {
            if (cover != null) {
                StoredPhoto(
                    path = cover.filePath,
                    contentDescription = "当前车位封面照片",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    maxDimension = 1400,
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().background(Ink),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Place, null, tint = SignalYellow, modifier = Modifier.size(76.dp))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (record.isDemo) {
                    StatusPill(text = "演示记录", background = SignalYellow, icon = Icons.Rounded.Star)
                } else {
                    StatusPill(
                        text = "${record.photos.size} 张照片",
                        background = Color.Black.copy(alpha = 0.58f),
                        foreground = Color.White,
                        icon = Icons.Rounded.AddCircle,
                    )
                }
                StatusPill(
                    text = ParkingRules.remainingLabel(record.expiresAt, now),
                    background = Color.Black.copy(alpha = 0.62f),
                    foreground = Color.White,
                    icon = Icons.Rounded.DateRange,
                )
            }
            StatusPill(
                text = "点击拍一张新车位",
                background = SignalYellow,
                foreground = Ink,
                icon = Icons.Rounded.AddCircle,
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
            )
        }
        Column(
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(start = 22.dp, end = 22.dp, bottom = 22.dp, top = 12.dp),
        ) {
            Text(
                text = record.title,
                style = MaterialTheme.typography.headlineLarge,
                color = Ink,
            )
            if (record.nearby.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = record.nearby,
                    style = MaterialTheme.typography.bodyLarge,
                    color = InkSoft,
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.DateRange, null, tint = Muted, modifier = Modifier.size(17.dp))
                Text(
                    text = "停放于 ${formatDateTime(record.createdAt)} · 到期后自动隐藏",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                )
            }
            Spacer(Modifier.height(12.dp))
            val remainingFraction = (
                ParkingRules.remainingMillis(record.expiresAt, now).toFloat() /
                    ParkingRules.remainingMillis(record.expiresAt, record.createdAt)
                        .coerceAtLeast(1L).toFloat()
                ).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { remainingFraction },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                color = SignalYellow,
                trackColor = Mist,
            )
            Spacer(Modifier.height(20.dp))
            OutlinedButton(
                onClick = onOpenMap,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, Pine),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Pine),
            ) {
                Icon(Icons.Rounded.Place, null)
                Spacer(Modifier.size(8.dp))
                Text(
                    if (record.location != null) "用高德地图找车" else "定位停车点并用高德找车",
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onMarkFound,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SignalYellow, contentColor = Ink),
            ) {
                Icon(Icons.Rounded.CheckCircle, null)
                Spacer(Modifier.size(8.dp))
                Text("我已找到车", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onNewRecord,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(Icons.Rounded.AddCircle, null, tint = Ink)
                Spacer(Modifier.size(8.dp))
                Text("记录新车位", color = Ink)
            }
        }
    }
}

@Composable
private fun PhotoTipCard() {
    OutlinedInfoCard(modifier = Modifier.fillMaxWidth(), borderColor = SignalYellow.copy(alpha = 0.65f)) {
        Column {
            Text(
                text = "回头找车，至少拍清一样",
                style = MaterialTheme.typography.titleMedium,
                color = Ink,
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PhotoTip(
                    modifier = Modifier.weight(1f),
                    index = "01",
                    icon = Icons.Rounded.AddCircle,
                    title = "车位号",
                    body = "数字要完整",
                )
                PhotoTip(
                    modifier = Modifier.weight(1f),
                    index = "02",
                    icon = Icons.Rounded.Place,
                    title = "区域标识",
                    body = "颜色和字母",
                )
                PhotoTip(
                    modifier = Modifier.weight(1f),
                    index = "03",
                    icon = Icons.Rounded.CheckCircle,
                    title = "附近地标",
                    body = "电梯与入口",
                )
            }
        }
    }
}

@Composable
private fun PhotoTip(
    modifier: Modifier,
    index: String,
    icon: ImageVector,
    title: String,
    body: String,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Paper)
            .padding(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(icon, null, tint = Pine, modifier = Modifier.size(19.dp))
            Text(index, style = MaterialTheme.typography.labelSmall, color = Muted)
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, color = Ink)
        Text(body, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1)
    }
}
