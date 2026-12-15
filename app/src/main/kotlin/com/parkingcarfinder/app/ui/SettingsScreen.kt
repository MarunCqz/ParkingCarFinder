package com.parkingcarfinder.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CarCrash
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.parkingcarfinder.app.ParkingUiState
import com.parkingcarfinder.app.ReminderNotifications
import com.parkingcarfinder.app.data.ParkingRules
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: ParkingUiState,
    storageBytes: Long,
    saving: Boolean,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState,
    onSetRetention: (Int, (Result<Unit>) -> Unit) -> Unit,
    onCleanup: ((Result<Int>) -> Unit) -> Unit,
    onLoadDemo: ((Result<String>) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var lifecycleTick by remember { mutableIntStateOf(0) }
    val notificationsAllowed = remember(lifecycleTick) { ReminderNotifications.canPost(context) }

    fun message(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) lifecycleTick += 1
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        lifecycleTick += 1
        if (granted) {
            ReminderNotifications.ensureChannel(context)
            val sent = ReminderNotifications.showSimulatedDisconnect(context)
            message(if (sent) "已发送模拟提醒，滑下通知栏或稍等片刻查看" else "通知仍被系统关闭，请到系统设置中开启")
        } else {
            message("没有通知权限，仍可完整使用手动记录")
        }
    }

    fun simulateReminder() {
        if (!ReminderNotifications.canPost(context)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                ReminderNotifications.ensureChannel(context)
                message("请在系统设置中允许泊记发送通知")
            }
            return
        }
        ReminderNotifications.ensureChannel(context)
        val sent = ReminderNotifications.showSimulatedDisconnect(context)
        message(if (sent) "已发送模拟提醒，点击通知会打开记录页" else "通知被系统关闭，请检查通知设置")
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(Paper),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("我的", style = MaterialTheme.typography.headlineLarge, color = Ink)
            Text(
                "车辆、提醒、保存期限与本地数据",
                style = MaterialTheme.typography.bodyMedium,
                color = Muted,
            )
        }
        item {
            OutlinedInfoCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Ink),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.DirectionsCar, null, tint = SignalYellow)
                        }
                        Spacer(Modifier.width(13.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("我的车", style = MaterialTheme.typography.titleLarge, color = Ink)
                            Text(
                                "演示车辆 · 尚未绑定真实车载蓝牙",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                            )
                        }
                        StatusPill(text = "单车辆", background = Mist)
                    }
                    Spacer(Modifier.height(15.dp))
                    Text(
                        "真实版本会优先选择已配对车辆，并按设备标识匹配；不会把耳机、手表等设备当作停车信号。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                }
            }
        }
        item {
            OutlinedInfoCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (notificationsAllowed) Pine.copy(alpha = 0.5f) else SignalYellow.copy(alpha = 0.75f),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(if (notificationsAllowed) PineSoft else SignalYellowSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (notificationsAllowed) {
                                    Icons.Rounded.NotificationsActive
                                } else {
                                    Icons.Rounded.Bluetooth
                                },
                                contentDescription = null,
                                tint = if (notificationsAllowed) Pine else Ink,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("停车提醒 · 演示模式", style = MaterialTheme.typography.titleMedium, color = Ink)
                            Text(
                                if (notificationsAllowed) "通知可用，可模拟一次蓝牙断开" else "尚未获得系统通知权限",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                            )
                        }
                    }
                    Spacer(Modifier.height(15.dp))
                    Button(
                        onClick = { simulateReminder() },
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(17.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SignalYellow,
                            contentColor = Ink,
                        ),
                    ) {
                        Icon(
                            if (notificationsAllowed) Icons.Rounded.NotificationsActive else Icons.Rounded.Schedule,
                            null,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (notificationsAllowed) "模拟蓝牙断开并通知" else "允许通知并体验提醒",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "这是界面与点击流程演示，不会读取真实蓝牙连接。点击通知后应打开“记录车位”页。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                }
            }
        }
        item {
            OutlinedInfoCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, null, tint = Pine, modifier = Modifier.size(23.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("新记录默认保留", style = MaterialTheme.typography.titleMedium, color = Ink)
                            Text("修改只影响之后保存的记录", style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                    }
                    Spacer(Modifier.height(13.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        ParkingRules.retentionOptions.forEach { days ->
                            FilterChip(
                                selected = state.retentionDays == days,
                                onClick = {
                                    onSetRetention(days) { result ->
                                        result.onSuccess { message("之后的新记录默认保留 $days 天") }
                                        result.onFailure { message(it.message ?: "保存设置失败") }
                                    }
                                },
                                label = { Text("$days 天", fontWeight = FontWeight.Bold) },
                                leadingIcon = if (state.retentionDays == days) {
                                    {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SignalYellow,
                                    selectedLabelColor = Ink,
                                    selectedLeadingIconColor = Ink,
                                ),
                                shape = RoundedCornerShape(14.dp),
                            )
                        }
                    }
                    Text(
                        "编辑内容不会重置到期时间；长期停车可在记录详情中单独延期。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                }
            }
        }
        item {
            OutlinedInfoCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(SkySoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Storage, null, tint = Ink)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("本地存储", style = MaterialTheme.typography.titleMedium, color = Ink)
                            Text(
                                "${state.records.size} 条记录 · 照片共 ${formatBytes(storageBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        OutlinedButton(
                            onClick = {
                                onCleanup { result ->
                                    result.onSuccess { removed ->
                                        message(if (removed > 0) "已清理 $removed 条到期记录" else "没有需要清理的到期记录")
                                    }
                                    result.onFailure { message(it.message ?: "清理失败，请稍后重试") }
                                }
                            },
                            enabled = !saving,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(15.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            Icon(Icons.Rounded.CleaningServices, null, tint = Ink, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("立即检查", color = Ink)
                        }
                        OutlinedButton(
                            onClick = {
                                onLoadDemo { result ->
                                    result.onSuccess { message("演示记录已放到首页") }
                                    result.onFailure { message(it.message ?: "载入演示失败") }
                                }
                            },
                            enabled = !saving,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(15.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, null, tint = Ink, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("演示数据", color = Ink)
                        }
                    }
                }
            }
        }
        item {
            OutlinedInfoCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
                    InfoRow(
                        Icons.Rounded.Lock,
                        "只存在这台手机里",
                        "照片和备注存放在应用私有目录；本演示版没有联网权限，也关闭了系统云备份。",
                    )
                    InfoRow(
                        Icons.Rounded.CloudOff,
                        "卸载会删除本地记录",
                        "需要留存时，请在照片详情中导出到相册。相册副本不受应用到期清理影响。",
                    )
                }
            }
        }
        item {
            Text(
                text = "泊记 · 最小演示版 0.4.0\n第一张照片即可离线识别并保存，第二、三步可按需补充或直接跳过。",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
            )
        }
    }
}
