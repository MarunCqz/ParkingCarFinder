package com.parkingcarfinder.app

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.parkingcarfinder.app.ui.HomeScreen
import com.parkingcarfinder.app.ui.HistoryScreen
import com.parkingcarfinder.app.ui.LoadingScreen
import com.parkingcarfinder.app.ui.Muted
import com.parkingcarfinder.app.ui.Paper
import com.parkingcarfinder.app.ui.PhotoViewerScreen
import com.parkingcarfinder.app.ui.RecordDetailScreen
import com.parkingcarfinder.app.ui.RecordFormScreen
import com.parkingcarfinder.app.ui.SettingsScreen
import com.parkingcarfinder.app.ui.SignalYellow
import com.parkingcarfinder.app.location.AmapNavigator
import com.parkingcarfinder.app.location.ParkingLocationProvider
import kotlinx.coroutines.launch

private enum class RootTab(val label: String, val icon: ImageVector) {
    HOME("找车", Icons.Rounded.Home),
    HISTORY("记录", Icons.Rounded.List),
    SETTINGS("我的", Icons.Rounded.Person),
}

private sealed interface Destination {
    data object Root : Destination
    data class Detail(val recordId: String) : Destination
    data class Form(
        val recordId: String? = null,
        val startGuided: Boolean = false,
    ) : Destination
    data class Photo(val recordId: String, val index: Int) : Destination
}

@Composable
fun ParkingApp(
    openComposerSignal: Boolean,
    onComposerSignalConsumed: () -> Unit,
    viewModel: ParkingViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val storageBytes by viewModel.storageBytes.collectAsStateWithLifecycle()
    val rootSnackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(RootTab.HOME) }
    var destination by remember { mutableStateOf<Destination>(Destination.Root) }
    var mapPermissionRecordId by remember { mutableStateOf<String?>(null) }

    fun rootMessage(text: String) {
        scope.launch { rootSnackbar.showSnackbar(text) }
    }

    fun mapLabel(record: com.parkingcarfinder.app.data.ParkingRecord): String =
        if (record.title == "未填写位置") "我的停车位置" else "${record.title} 停车位置"

    fun openLocationInAmap(label: String, location: com.parkingcarfinder.app.data.ParkingLocation) {
        AmapNavigator.open(context, location, label).onFailure { error ->
            Toast.makeText(context, error.message ?: "无法打开高德地图", Toast.LENGTH_LONG).show()
        }
    }

    fun locateAndOpenMap(recordId: String) {
        val record = state.record(recordId) ?: return
        val label = mapLabel(record)
        Toast.makeText(context, "正在获取新的停车位置…", Toast.LENGTH_SHORT).show()
        scope.launch {
            ParkingLocationProvider.currentLocation(context)
                .onSuccess { location ->
                    viewModel.updateRecordLocation(recordId, location) { saved ->
                        saved.onSuccess { openLocationInAmap(label, location) }
                        saved.onFailure {
                            Toast.makeText(context, "定位成功，但保存坐标失败，请重试", Toast.LENGTH_LONG).show()
                        }
                    }
                }
                .onFailure { error ->
                    Toast.makeText(
                        context,
                        error.message ?: "暂时没有新的定位结果，请稍后重试",
                        Toast.LENGTH_LONG,
                    ).show()
                }
        }
    }

    val mapLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val recordId = mapPermissionRecordId
        mapPermissionRecordId = null
        val allowed = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (recordId != null && allowed) {
            locateAndOpenMap(recordId)
        } else {
            Toast.makeText(context, "需要定位权限才能查找停车位置", Toast.LENGTH_LONG).show()
        }
    }

    fun locateFromMap(record: com.parkingcarfinder.app.data.ParkingRecord) {
        val location = record.location
        if (location != null) {
            openLocationInAmap(mapLabel(record), location)
        } else if (ParkingLocationProvider.hasPermission(context)) {
            locateAndOpenMap(record.id)
        } else {
            mapPermissionRecordId = record.id
            mapLocationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    LaunchedEffect(openComposerSignal) {
        if (openComposerSignal) {
            destination = Destination.Form()
            tab = RootTab.HOME
            onComposerSignalConsumed()
        }
    }

    BackHandler(enabled = destination !is Destination.Root) {
        destination = when (val current = destination) {
            is Destination.Photo -> Destination.Detail(current.recordId)
            is Destination.Form -> current.recordId?.let(Destination::Detail) ?: Destination.Root
            is Destination.Detail -> Destination.Root
            Destination.Root -> Destination.Root
        }
    }

    when {
        state.loading -> LoadingScreen()
        state.fatalError != null -> {
            Box(
                modifier = Modifier.fillMaxSize().background(Paper),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("本地数据暂时无法打开", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                    Text(state.fatalError.orEmpty(), color = Muted)
                    Button(onClick = { viewModel.refreshStorage() }) { Text("重试") }
                }
            }
        }
        destination == Destination.Root -> {
            Scaffold(
                containerColor = Paper,
                snackbarHost = { SnackbarHost(rootSnackbar) },
                bottomBar = {
                    NavigationBar(containerColor = Color(0xFFFFFEFB), tonalElevation = 0.dp) {
                        RootTab.entries.forEach { item ->
                            NavigationBarItem(
                                selected = tab == item,
                                onClick = { tab = item },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color(0xFF17283B),
                                    selectedTextColor = Color(0xFF17283B),
                                    indicatorColor = SignalYellow,
                                    unselectedIconColor = Muted,
                                    unselectedTextColor = Muted,
                                ),
                            )
                        }
                    }
                },
            ) { padding ->
                when (tab) {
                    RootTab.HOME -> HomeScreen(
                        state = state,
                        modifier = Modifier.padding(padding),
                        onOpenRecord = { destination = Destination.Detail(it) },
                        onNewRecord = { destination = Destination.Form() },
                        onQuickCapture = { destination = Destination.Form(startGuided = true) },
                        onMarkFound = { id ->
                            viewModel.markFound(id) { result ->
                                result.onSuccess { rootMessage("已标记找到车，照片仍按原期限保留") }
                                result.onFailure { rootMessage(it.message ?: "操作失败") }
                            }
                        },
                        onLoadDemo = {
                            viewModel.loadDemoRecord { result ->
                                result.onSuccess { rootMessage("演示记录已载入当前车位") }
                                result.onFailure { rootMessage(it.message ?: "载入演示失败") }
                            }
                        },
                        onOpenMap = { id -> state.record(id)?.let(::locateFromMap) },
                    )
                    RootTab.HISTORY -> HistoryScreen(
                        state = state,
                        modifier = Modifier.padding(padding),
                        deleting = saving,
                        onOpenRecord = { destination = Destination.Detail(it) },
                        onLoadDemo = {
                            viewModel.loadDemoRecord { result ->
                                result.onSuccess {
                                    tab = RootTab.HOME
                                    rootMessage("演示记录已载入当前车位")
                                }
                                result.onFailure { rootMessage(it.message ?: "载入演示失败") }
                            }
                        },
                        onDeleteRecords = { ids, callback ->
                            viewModel.deleteRecords(ids, callback)
                        },
                        onMessage = { rootMessage(it) },
                    )
                    RootTab.SETTINGS -> SettingsScreen(
                        state = state,
                        storageBytes = storageBytes,
                        saving = saving,
                        modifier = Modifier.padding(padding),
                        snackbar = rootSnackbar,
                        onSetRetention = { days, callback -> viewModel.setRetentionDays(days, callback) },
                        onCleanup = { callback -> viewModel.cleanupNow(callback) },
                        onLoadDemo = { callback -> viewModel.loadDemoRecord(callback) },
                        onSelectVehicle = { address, name, callback ->
                            viewModel.selectVehicle(address, name, callback)
                        },
                        onClearVehicle = { callback -> viewModel.clearVehicle(callback) },
                        onSaveFrequentPlace = { kind, location, callback ->
                            viewModel.saveFrequentPlace(kind, location, callback)
                        },
                        onClearFrequentPlace = { kind, callback ->
                            viewModel.clearFrequentPlace(kind, callback)
                        },
                    )
                }
            }
        }
        destination is Destination.Form -> {
            val form = destination as Destination.Form
            val initial = form.recordId?.let(state::record)
            RecordFormScreen(
                initial = initial,
                saving = saving,
                startGuided = form.startGuided,
                onBack = {
                    destination = form.recordId?.let(Destination::Detail) ?: Destination.Root
                },
                onCreate = { draft, callback -> viewModel.createRecord(draft, callback) },
                onUpdate = { draft, callback -> viewModel.updateRecord(draft, callback) },
                onSaved = { id -> destination = Destination.Detail(id) },
            )
        }
        destination is Destination.Detail -> {
            val detail = destination as Destination.Detail
            val record = state.record(detail.recordId)
            if (record == null) {
                LaunchedEffect(detail.recordId) { destination = Destination.Root }
                LoadingScreen()
            } else {
                RecordDetailScreen(
                    record = record,
                    now = state.now,
                    saving = saving,
                    onBack = { destination = Destination.Root },
                    onEdit = { destination = Destination.Form(record.id) },
                    onOpenPhoto = { index ->
                        if (record.photos.isNotEmpty()) destination = Destination.Photo(record.id, index)
                    },
                    onMarkFound = { callback -> viewModel.markFound(record.id, callback) },
                    onExtend = { days, callback -> viewModel.extendRecord(record.id, days, callback) },
                    onDelete = { callback -> viewModel.deleteRecord(record.id, callback) },
                    onExport = { path, callback -> viewModel.exportPhoto(path, callback) },
                    onMarkedFound = {
                        destination = Destination.Root
                        tab = RootTab.HOME
                        rootMessage("已找到车，照片仍保留在原到期日")
                    },
                    onOpenMap = { locateFromMap(record) },
                )
            }
        }
        destination is Destination.Photo -> {
            val photoDestination = destination as Destination.Photo
            val record = state.record(photoDestination.recordId)
            if (record == null || record.photos.isEmpty()) {
                LaunchedEffect(record) { destination = Destination.Root }
                LoadingScreen()
            } else {
                PhotoViewerScreen(
                    record = record,
                    startIndex = photoDestination.index,
                    onClose = { destination = Destination.Detail(record.id) },
                    onExport = { path, callback -> viewModel.exportPhoto(path, callback) },
                )
            }
        }
    }
}
