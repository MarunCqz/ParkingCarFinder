package com.parkingcarfinder.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.parkingcarfinder.app.data.ParkingRecord
import com.parkingcarfinder.app.data.ParkingRules
import com.parkingcarfinder.app.data.ParkingStatus
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordDetailScreen(
    record: ParkingRecord,
    now: Long,
    saving: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenPhoto: (Int) -> Unit,
    onMarkFound: ((Result<Unit>) -> Unit) -> Unit,
    onExtend: (Int, (Result<Unit>) -> Unit) -> Unit,
    onDelete: ((Result<Unit>) -> Unit) -> Unit,
    onExport: (String, (Result<String>) -> Unit) -> Unit,
    onMarkedFound: () -> Unit,
    onOpenMap: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var selectedPhoto by remember(record.id) { mutableIntStateOf(0) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val selected = record.photos.getOrNull(selectedPhoto) ?: record.photos.firstOrNull()

    fun message(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("删除这条停车记录？") },
            text = { Text("照片和文字会一起从应用内删除，操作后无法恢复。已经导出到相册的副本不受影响。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete { result ->
                            result.onSuccess { onBack() }
                            result.onFailure { message(it.message ?: "删除失败") }
                        }
                    },
                    enabled = !saving,
                ) {
                    Text("删除", color = Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("取消") }
            },
        )
    }

    Scaffold(
        containerColor = Paper,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = when (record.status) {
                                ParkingStatus.CURRENT -> "当前车位"
                                ParkingStatus.FOUND -> "已找到车"
                                ParkingStatus.HISTORY -> "历史记录"
                            },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "${formatDateTime(record.createdAt)} 保存",
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "编辑或补拍")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Paper),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(282.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .clickable(enabled = selected != null) { onOpenPhoto(selectedPhoto.coerceAtLeast(0)) },
            ) {
                if (selected != null) {
                    StoredPhoto(
                        path = selected.filePath,
                        contentDescription = "停车记录照片",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        maxDimension = 1600,
                    )
                    StatusPill(
                        text = "点击放大 · 可双指缩放",
                        background = Color.Black.copy(alpha = 0.62f),
                        foreground = Color.White,
                        icon = Icons.Rounded.AddCircle,
                        modifier = Modifier.align(Alignment.BottomStart).padding(13.dp),
                    )
                    if (record.isDemo) {
                        StatusPill(
                            text = "演示照片",
                            background = SignalYellow,
                            icon = Icons.Rounded.Star,
                            modifier = Modifier.align(Alignment.TopStart).padding(13.dp),
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize().background(SkySoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.List, null, tint = Ink, modifier = Modifier.size(52.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("这条记录只保存了文字位置", color = InkSoft)
                        }
                    }
                }
            }

            if (record.photos.size > 1) {
                Spacer(Modifier.height(11.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    record.photos.forEachIndexed { index, photo ->
                        StoredPhoto(
                            path = photo.filePath,
                            contentDescription = "第 ${index + 1} 张照片",
                            modifier = Modifier
                                .size(width = 76.dp, height = 64.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .then(
                                    if (index == selectedPhoto) {
                                        Modifier.background(SignalYellow).padding(3.dp)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedPhoto = index },
                            maxDimension = 360,
                        )
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(record.title, style = MaterialTheme.typography.headlineLarge, color = Ink)
                    if (record.nearby.isNotBlank()) {
                        Spacer(Modifier.height(5.dp))
                        Text(record.nearby, style = MaterialTheme.typography.bodyLarge, color = InkSoft)
                    }
                }
                if (record.isDemo) StatusPill(text = "演示", background = SignalYellow)
            }
            Spacer(Modifier.height(18.dp))

            OutlinedInfoCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
                    if (record.floor.isNotBlank()) {
                        InfoRow(Icons.Rounded.List, "楼层", record.floor)
                    }
                    if (record.zone.isNotBlank()) {
                        InfoRow(Icons.Rounded.LocationOn, "区域", record.zone)
                    }
                    if (record.space.isNotBlank()) {
                        InfoRow(Icons.Rounded.AddCircle, "车位号", record.space)
                    }
                    if (record.nearby.isNotBlank()) {
                        InfoRow(Icons.Rounded.LocationOn, "附近标识", record.nearby)
                    }
                    val location = record.location
                    if (location != null) {
                        InfoRow(
                            Icons.Rounded.LocationOn,
                            "停车位置",
                            "已自动定位，误差约 ±${location.accuracyMeters.toInt().coerceAtLeast(1)} 米",
                        )
                    } else {
                        InfoRow(
                            Icons.Rounded.LocationOn,
                            "停车位置",
                            "还没有保存坐标，可点击下方按钮重新定位",
                        )
                    }
                    if (record.floor.isBlank() && record.zone.isBlank() &&
                        record.space.isBlank() && record.nearby.isBlank()
                    ) {
                        Text("未填写文字位置", color = Muted)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))

            OutlinedInfoCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(SignalYellowSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.DateRange, null, tint = Ink)
                        }
                        Column {
                            Text("照片保留期限", style = MaterialTheme.typography.labelLarge, color = Ink)
                            Text(
                                "${formatDateTime(record.expiresAt)} 到期 · ${ParkingRules.remainingLabel(record.expiresAt, now)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "单条延期",
                        style = MaterialTheme.typography.labelLarge,
                        color = InkSoft,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 7, 30).forEach { days ->
                            OutlinedButton(
                                onClick = {
                                    onExtend(days) { result ->
                                        result.onSuccess { message("照片现在保留 $days 天") }
                                        result.onFailure { message(it.message ?: "延期失败") }
                                    }
                                },
                                enabled = !saving,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                            ) {
                                Text("$days 天", color = Ink)
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "延期从现在重新计算；到期后记录立即隐藏，文件随后清理。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                }
            }
            Spacer(Modifier.height(18.dp))

            Button(
                onClick = onOpenMap,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Pine,
                    contentColor = Color.White,
                ),
            ) {
                Icon(Icons.Rounded.LocationOn, null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (record.location != null) "在高德地图中找车" else "重新定位并在高德地图找车",
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(10.dp))

            if (selected != null) {
                OutlinedButton(
                    onClick = {
                        onExport(selected.filePath) { result ->
                            result.onSuccess { message(it) }
                            result.onFailure { message(it.message ?: "导出失败") }
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(17.dp),
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Ink)
                    Spacer(Modifier.width(8.dp))
                    Text("导出当前照片到相册", color = Ink)
                }
                Spacer(Modifier.height(10.dp))
            }
            OutlinedButton(
                onClick = onEdit,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(17.dp),
            ) {
                Icon(Icons.Rounded.Edit, null, tint = Ink)
                Spacer(Modifier.width(8.dp))
                Text("编辑文字 / 补拍照片", color = Ink)
            }
            if (record.status == ParkingStatus.CURRENT) {
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onMarkFound { result ->
                            result.onSuccess { onMarkedFound() }
                            result.onFailure { message(it.message ?: "操作失败") }
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalYellow,
                        contentColor = Ink,
                    ),
                ) {
                    Icon(Icons.Rounded.CheckCircle, null)
                    Spacer(Modifier.width(8.dp))
                    Text("我已找到车", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(10.dp))
            TextButton(
                onClick = { showDeleteDialog = true },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Rounded.Delete, null, tint = Danger, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                Text("删除这条记录", color = Danger)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun PhotoViewerScreen(
    record: ParkingRecord,
    startIndex: Int,
    onClose: () -> Unit,
    onExport: (String, (Result<String>) -> Unit) -> Unit,
) {
    var index by rememberSaveable(record.id) {
        mutableIntStateOf(startIndex.coerceIn(0, (record.photos.size - 1).coerceAtLeast(0)))
    }
    var scale by remember(index) { mutableFloatStateOf(1f) }
    var offsetX by remember(index) { mutableFloatStateOf(0f) }
    var offsetY by remember(index) { mutableFloatStateOf(0f) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(1f, 4.5f)
        scale = newScale
        if (newScale <= 1.01f) {
            offsetX = 0f
            offsetY = 0f
        } else {
            offsetX += panChange.x
            offsetY += panChange.y
        }
    }
    val photo = record.photos.getOrNull(index)

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0B1119))) {
        Column(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                    Text(
                        text = "${index + 1} / ${record.photos.size} · 双指缩放，拖动查看",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                    )
                }
                IconButton(
                    onClick = {
                        photo?.let { item ->
                            onExport(item.filePath) { result ->
                                result.onSuccess {
                                    scope.launch { snackbar.showSnackbar(it) }
                                }
                                result.onFailure {
                                    scope.launch { snackbar.showSnackbar(it.message ?: "导出失败") }
                                }
                            }
                        }
                    },
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "导出", tint = SignalYellow)
                }
            }
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                if (photo != null) {
                    StoredPhoto(
                        path = photo.filePath,
                        contentDescription = "放大的第 ${index + 1} 张照片",
                        contentScale = ContentScale.Fit,
                        maxDimension = 2400,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY,
                            )
                            .transformable(transformState),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        if (index > 0) index -= 1
                    },
                    enabled = index > 0,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "上一张",
                        tint = if (index > 0) Color.White else Color.White.copy(alpha = 0.25f),
                    )
                }
                Text(
                    text = if (scale > 1.05f) "${String.format(Locale.CHINA, "%.1f", scale)}×" else "原图查看",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                )
                IconButton(
                    onClick = {
                        if (index < record.photos.lastIndex) index += 1
                    },
                    enabled = index < record.photos.lastIndex,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "下一张",
                        tint = if (index < record.photos.lastIndex) Color.White else Color.White.copy(alpha = 0.25f),
                    )
                }
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
        )
    }
}
