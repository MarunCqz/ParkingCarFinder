package com.parkingcarfinder.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.runtime.mutableStateOf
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
import com.parkingcarfinder.app.bluetooth.BluetoothReminderEngine
import com.parkingcarfinder.app.bluetooth.PairedVehicle
import com.parkingcarfinder.app.bluetooth.VehicleBluetooth
import com.parkingcarfinder.app.data.FrequentPlaceKind
import com.parkingcarfinder.app.data.ParkingLocation
import com.parkingcarfinder.app.data.ParkingRules
import com.parkingcarfinder.app.location.ParkingLocationProvider
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager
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
    onSelectVehicle: (String, String, (Result<Unit>) -> Unit) -> Unit,
    onClearVehicle: ((Result<Unit>) -> Unit) -> Unit,
    onSaveFrequentPlace: (FrequentPlaceKind, ParkingLocation, (Result<Unit>) -> Unit) -> Unit,
    onClearFrequentPlace: (FrequentPlaceKind, (Result<Unit>) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    var lifecycleTick by remember { mutableIntStateOf(0) }
    val notificationsAllowed = remember(lifecycleTick) { ReminderNotifications.canPost(context) }
    val bluetoothPermission = remember(lifecycleTick) { VehicleBluetooth.hasConnectPermission(context) }
    val bluetoothEnabled = remember(lifecycleTick) { VehicleBluetooth.isEnabled(context) }
    val pairedDevices = remember(lifecycleTick) { VehicleBluetooth.pairedDevices(context) }
    val backgroundLocationAllowed = remember(lifecycleTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }
    var pendingPlace by remember { mutableStateOf<FrequentPlaceKind?>(null) }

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

    fun runSimulatedReminder() {
        if (!ReminderNotifications.canPost(context)) {
            message("请先允许通知权限")
            return
        }
        scope.launch {
            val result = BluetoothReminderEngine.simulate(context)
            message(result.message)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        lifecycleTick += 1
        if (granted) {
            ReminderNotifications.ensureChannel(context)
            runSimulatedReminder()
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
        runSimulatedReminder()
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        lifecycleTick += 1
        message(if (granted) "已读取系统配对列表，请选择你的车机" else "需要蓝牙权限才能读取已配对车辆")
    }

    fun savePlaceNow(kind: FrequentPlaceKind) {
        message("正在获取当前位置并保存${kind.label}…")
        scope.launch {
            ParkingLocationProvider.currentLocation(context)
                .onSuccess { location ->
                    onSaveFrequentPlace(kind, location) { result ->
                        result.onSuccess { message("已保存${kind.label}位置，1 公里内将跳过自动提醒") }
                        result.onFailure { message("保存${kind.label}位置失败") }
                    }
                }
                .onFailure { error ->
                    message(error.message ?: "暂时没有定位结果，请稍后重试")
                }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        lifecycleTick += 1
        val kind = pendingPlace
        pendingPlace = null
        val allowed = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (allowed && kind != null) savePlaceNow(kind)
    }

    fun savePlaceAtCurrentLocation(kind: FrequentPlaceKind) {
        if (!ParkingLocationProvider.hasPermission(context)) {
            pendingPlace = kind
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        } else {
            savePlaceNow(kind)
        }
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
            val hasSavedPlace = state.home != null || state.company != null
            OutlinedInfoCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (hasSavedPlace) Pine.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(PineSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Place, null, tint = Pine)
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("家和公司免提醒", style = MaterialTheme.typography.titleMedium, color = Ink)
                            Text(
                                "断开蓝牙时只取一次位置；1 公里内跳过自动通知",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        listOf(
                            FrequentPlaceKind.HOME to state.home,
                            FrequentPlaceKind.COMPANY to state.company,
                        ).forEach { (kind, saved) ->
                            OutlinedButton(
                                onClick = { savePlaceAtCurrentLocation(kind) },
                                enabled = !saving,
                                modifier = Modifier.weight(1f).height(64.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (saved != null) PineSoft else Color.Transparent,
                                    contentColor = Ink,
                                ),
                                contentPadding = PaddingValues(horizontal = 6.dp),
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("${kind.label} · ${if (saved == null) "设为当前位置" else "已保存"}", fontWeight = FontWeight.Bold)
                                    Text(
                                        if (saved == null) "点击获取坐标" else "点此更新位置",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Muted,
                                    )
                                }
                            }
                        }
                    }
                    if (hasSavedPlace) {
                        Spacer(Modifier.height(7.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (state.home != null) {
                                TextButton(
                                    onClick = {
                                        onClearFrequentPlace(FrequentPlaceKind.HOME) { result ->
                                            result.onSuccess { message("已移除家的免提醒位置") }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("清除家", color = Danger)
                                }
                            }
                            if (state.company != null) {
                                TextButton(
                                    onClick = {
                                        onClearFrequentPlace(FrequentPlaceKind.COMPANY) { result ->
                                            result.onSuccess { message("已移除公司的免提醒位置") }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("清除公司", color = Danger)
                                }
                            }
                        }
                        Spacer(Modifier.height(7.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(15.dp))
                                .background(if (backgroundLocationAllowed) PineSoft else SignalYellowSoft)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                if (backgroundLocationAllowed) {
                                    "后台定位权限已开启。平时不定位，只有车机断开事件发生时才读取一次位置。"
                                } else {
                                    "坐标已保存，但还缺少“始终允许定位”。未开启时，后台断开事件无法检查家和公司，会按正常提醒发送。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSoft,
                            )
                        }
                        if (!backgroundLocationAllowed) {
                            Spacer(Modifier.height(9.dp))
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:${context.packageName}"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(intent)
                                    message("请在权限 → 位置信息中选择“始终允许”，返回后会自动刷新")
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(15.dp),
                            ) {
                                Text("打开系统设置开启“始终允许定位”", color = Ink)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "不会持续轮询 GPS，也不记录移动轨迹。没有新定位、权限被拒绝或超过 10 分钟的结果都不会用于抑制，防漏提醒仍会正常发送。",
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
                                .size(54.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Ink),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Place, null, tint = SignalYellow)
                        }
                        Spacer(Modifier.width(13.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("我的车", style = MaterialTheme.typography.titleLarge, color = Ink)
                            Text(
                                if (state.vehicleAddress == null) {
                                    "尚未选择已配对的车载蓝牙"
                                } else {
                                    "${state.vehicleName.orEmpty()} · ${state.vehicleAddress}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                            )
                        }
                        StatusPill(
                            text = if (state.vehicleAddress == null) "未绑定" else "已绑定",
                            background = if (state.vehicleAddress == null) Mist else PineSoft,
                            foreground = if (state.vehicleAddress == null) Ink else Pine,
                        )
                    }
                    Spacer(Modifier.height(15.dp))
                    Text(
                        "先在手机系统蓝牙里与车机配对，再回到这里选择。APP 按蓝牙地址精确匹配，只处理这辆车机的连接和断开。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                    )
                    Spacer(Modifier.height(14.dp))
                    if (!bluetoothPermission) {
                        Button(
                            onClick = {
                                bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalYellow,
                                contentColor = Ink,
                            ),
                        ) {
                            Text("允许读取已配对蓝牙设备", fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(9.dp))
                    } else {
                        if (!bluetoothEnabled) {
                            StatusPill(text = "手机蓝牙当前未开启", background = DangerSoft, foreground = Danger)
                            Spacer(Modifier.height(10.dp))
                        }
                        if (pairedDevices.isEmpty()) {
                            Text(
                                "系统没有返回已配对设备，请先到系统蓝牙设置完成配对后刷新。",
                                style = MaterialTheme.typography.bodySmall,
                                color = Muted,
                            )
                            Spacer(Modifier.height(10.dp))
                        } else {
                            Text(
                                "选择已配对车机",
                                style = MaterialTheme.typography.labelLarge,
                                color = InkSoft,
                            )
                            Spacer(Modifier.height(8.dp))
                            pairedDevices.forEach { device ->
                                val selected = device.address.equals(state.vehicleAddress, ignoreCase = true)
                                OutlinedButton(
                                    onClick = {
                                        onSelectVehicle(device.address, device.name) { result ->
                                            result.onSuccess {
                                                message("已绑定 ${device.name}，将监听这辆车机的断开事件")
                                            }
                                            result.onFailure { message("保存车机绑定失败") }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp),
                                    shape = RoundedCornerShape(15.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (selected) SignalYellowSoft else Color.Transparent,
                                        contentColor = Ink,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                                ) {
                                    if (selected) {
                                        Icon(Icons.Rounded.CheckCircle, null, tint = Pine, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(device.name, fontWeight = FontWeight.Bold)
                                        Text(
                                            device.address,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Muted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        OutlinedButton(
                            onClick = {
                                lifecycleTick += 1
                                message("已刷新配对列表")
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(15.dp),
                            contentPadding = PaddingValues(horizontal = 5.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, null, tint = Ink, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("刷新", color = Ink)
                        }
                        OutlinedButton(
                            onClick = { VehicleBluetooth.openSystemBluetoothSettings(context) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(15.dp),
                            contentPadding = PaddingValues(horizontal = 5.dp),
                        ) {
                            Text("系统蓝牙设置", color = Ink)
                        }
                    }
                    if (state.vehicleAddress != null) {
                        TextButton(
                            onClick = {
                                onClearVehicle { result ->
                                    result.onSuccess { message("已解除车机绑定") }
                                    result.onFailure { message("解除绑定失败") }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("解除当前车机绑定", color = Danger)
                        }
                    }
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
                                    Icons.Rounded.Notifications
                                } else {
                                    Icons.Rounded.Info
                                },
                                contentDescription = null,
                                tint = if (notificationsAllowed) Pine else Ink,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("停车提醒 · 真机测试", style = MaterialTheme.typography.titleMedium, color = Ink)
                            Text(
                                when {
                                    !notificationsAllowed -> "尚未获得系统通知权限"
                                    state.vehicleAddress == null -> "通知可用；绑定车机后将自动监听真实断开"
                                    else -> "已绑定 ${state.vehicleName.orEmpty()}，断开后将自动通知"
                                },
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
                            if (notificationsAllowed) Icons.Rounded.Notifications else Icons.Rounded.DateRange,
                            null,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (notificationsAllowed) "模拟断开并测试通知" else "允许通知并体验提醒",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "绑定车机后由系统蓝牙事件触发，不需要让 APP 一直停在前台。模拟按钮只用于确认通知和点击跳转正常。",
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
                        Icon(Icons.Rounded.DateRange, null, tint = Pine, modifier = Modifier.size(23.dp))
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
                            Icon(Icons.Rounded.List, null, tint = Ink)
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
                            Icon(Icons.Rounded.Delete, null, tint = Ink, modifier = Modifier.size(18.dp))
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
                        "照片、备注和停车坐标存于应用私有目录；本 APP 没有联网权限，也关闭了系统云备份。",
                    )
                    InfoRow(
                        Icons.Rounded.Place,
                        "地图找车由你主动触发",
                        "只有点击高德地图找车时，才把该条记录的坐标交给高德官方地图链接或已安装的高德 APP。",
                    )
                    InfoRow(
                        Icons.Rounded.Lock,
                        "卸载会删除本地记录",
                        "需要留存时，请在照片详情中导出到相册。相册副本不受应用到期清理影响。",
                    )
                }
            }
        }
        item {
            Text(
                text = "泊记 · 0.8.0 预生产测试版 RC1\n支持真实车机蓝牙选择、断开提醒，以及可选的家和公司免提醒。",
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
            )
        }
    }
}
