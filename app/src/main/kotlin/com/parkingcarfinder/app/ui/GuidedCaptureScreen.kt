package com.parkingcarfinder.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview as ComposePreview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.parkingcarfinder.app.data.GuidedCaptureRules
import com.parkingcarfinder.app.data.GuidedCaptureResult
import com.parkingcarfinder.app.data.ParkingTextCandidate
import com.parkingcarfinder.app.data.ParkingTextParser
import com.parkingcarfinder.app.data.ParkingLocation
import com.parkingcarfinder.app.location.ParkingLocationProvider
import com.parkingcarfinder.app.media.PhotoFiles
import com.parkingcarfinder.app.ocr.OfflineOcrEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private data class GuidedStage(
    val title: String,
    val badge: String,
    val hint: String,
    val example: String,
    val icon: ImageVector,
    val optional: Boolean,
)

private val guidedStages = listOf(
    GuidedStage(
        title = "先拍车位序号",
        badge = "第 1 步 · 必拍",
        hint = "把白线内的车位编号放在取景框中央，确保字母、数字和连字符完整清晰。",
        example = "例如：C-128",
        icon = Icons.Rounded.Place,
        optional = false,
    ),
    GuidedStage(
        title = "再拍分区标识",
        badge = "第 2 步 · 可选",
        hint = "寻找墙面、柱子或地面上的区域字母与颜色。拍到就能多一条找车线索。",
        example = "例如：黄色 C 区",
        icon = Icons.Rounded.LocationOn,
        optional = true,
    ),
    GuidedStage(
        title = "最后拍方向提示",
        badge = "第 3 步 · 可选",
        hint = "拍楼层导览图、电梯厅入口，或带箭头的地图与方向牌，回来看一眼就知道往哪走。",
        example = "例如：3 号电梯厅 →",
        icon = Icons.Rounded.Place,
        optional = true,
    ),
)

private enum class CaptureLocationState {
    REQUESTING_PERMISSION,
    LOCATING,
    LOCATED,
    PERMISSION_DENIED,
    UNAVAILABLE,
}

@Composable
fun GuidedCaptureScreen(
    workspace: File,
    maxNewPhotos: Int,
    onCancel: () -> Unit,
    onComplete: (GuidedCaptureResult) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val capacity = GuidedCaptureRules.capacity(maxNewPhotos)
    var stageIndex by remember { mutableIntStateOf(0) }
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var cameraDenied by remember { mutableStateOf(false) }
    var cameraUnavailable by remember { mutableStateOf(false) }
    var cameraReady by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var reviewPath by remember { mutableStateOf<String?>(null) }
    var captureRequest by remember { mutableIntStateOf(0) }
    var handedOff by remember { mutableStateOf(false) }
    var ocrBusy by remember { mutableStateOf(false) }
    var ocrCandidates by remember { mutableStateOf<List<ParkingTextCandidate>>(emptyList()) }
    var ocrConfidence by remember { mutableIntStateOf(0) }
    var ocrMessage by remember { mutableStateOf<String?>(null) }
    var recognizedSpot by remember { mutableStateOf<String?>(null) }
    var showSupplementPrompt by remember { mutableStateOf(false) }
    var captureLocation by remember { mutableStateOf<ParkingLocation?>(null) }
    var locationState by remember {
        mutableStateOf(
            if (ParkingLocationProvider.hasPermission(context)) {
                CaptureLocationState.LOCATING
            } else {
                CaptureLocationState.REQUESTING_PERMISSION
            },
        )
    }
    val accepted = remember { mutableStateMapOf<Int, String>() }
    val createdFiles = remember { mutableListOf<File>() }
    val stage = guidedStages[stageIndex]

    fun discardFile(path: String?) {
        if (path != null) {
            File(path).delete()
            createdFiles.removeAll { it.absolutePath == path }
        }
    }

    fun discardAll() {
        createdFiles.forEach { it.delete() }
        createdFiles.clear()
        accepted.clear()
        reviewPath = null
        importing = false
        capturing = false
    }

    fun finish() {
        val pendingReview = reviewPath
        if (pendingReview != null && accepted[stageIndex] != pendingReview) {
            discardFile(pendingReview)
        }
        showSupplementPrompt = false
        handedOff = true
        val result = accepted.toSortedMap().values.toList()
        reviewPath = null
        onComplete(
            GuidedCaptureResult(
                photoPaths = result,
                recognizedSpot = recognizedSpot.takeIf { accepted.containsKey(0) },
                location = captureLocation,
            ),
        )
    }

    fun advanceOrFinish() {
        reviewPath = null
        val nextStage = GuidedCaptureRules.nextStage(stageIndex, capacity)
        if (nextStage != null) {
            stageIndex = nextStage
            cameraReady = false
            captureRequest = 0
        } else {
            finish()
        }
    }

    fun acceptReview() {
        val path = reviewPath ?: return
        accepted[stageIndex] = path
        if (GuidedCaptureRules.shouldAskForOptionalSupplement(stageIndex, capacity)) {
            showSupplementPrompt = true
        } else {
            advanceOrFinish()
        }
    }

    fun skipStage() {
        if (!GuidedCaptureRules.canSkip(stageIndex, capacity)) return
        discardFile(reviewPath)
        advanceOrFinish()
    }

    fun cancelAndDiscard() {
        discardAll()
        onCancel()
    }

    fun handleBack() {
        if (stageIndex == 0 && reviewPath != null && !accepted.containsKey(0)) {
            accepted[0] = requireNotNull(reviewPath)
        }
        if (
            GuidedCaptureRules.shouldSaveOnExit(
                firstStageAccepted = accepted.containsKey(0),
                pendingFirstStageReview = stageIndex == 0 && reviewPath != null,
            )
        ) {
            finish()
        } else {
            cancelAndDiscard()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        cameraDenied = !granted
        cameraUnavailable = false
        cameraReady = false
    }

    fun requestDeviceLocation() {
        locationState = CaptureLocationState.LOCATING
        scope.launch {
            ParkingLocationProvider.currentLocation(context)
                .onSuccess { location ->
                    captureLocation = location
                    locationState = CaptureLocationState.LOCATED
                }
                .onFailure {
                    locationState = CaptureLocationState.UNAVAILABLE
                }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            requestDeviceLocation()
        } else {
            locationState = CaptureLocationState.PERMISSION_DENIED
        }
    }

    LaunchedEffect(Unit) {
        if (ParkingLocationProvider.hasPermission(context)) {
            requestDeviceLocation()
        } else {
            locationState = CaptureLocationState.REQUESTING_PERMISSION
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { PhotoFiles.importUri(context, uri, workspace) }
            }
            importing = false
            result.onSuccess { file ->
                createdFiles += file
                reviewPath = file.absolutePath
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (!handedOff) {
                createdFiles.forEach { it.delete() }
            }
        }
    }

    LaunchedEffect(stageIndex, reviewPath) {
        val path = reviewPath
        if (stageIndex != 0 || path == null) {
            ocrBusy = false
            ocrCandidates = emptyList()
            ocrConfidence = 0
            ocrMessage = null
            return@LaunchedEffect
        }
        ocrBusy = true
        ocrCandidates = emptyList()
        ocrConfidence = 0
        ocrMessage = null
        recognizedSpot = null
        val outcome = OfflineOcrEngine.recognize(context, path)
        outcome.onSuccess { reading ->
            val candidates = ParkingTextParser.candidates(reading.rawText, limit = 3)
            ocrConfidence = reading.confidence
            if (candidates.isEmpty()) {
                ocrMessage = if (reading.confidence < 20) {
                    "编号不够清晰，没有找到完整车位文字"
                } else {
                    "画面里没有找到完整的车位编号"
                }
            } else {
                ocrCandidates = candidates
                recognizedSpot = candidates.first().text
            }
        }.onFailure { error ->
            Log.e("GuidedCapture", "Offline OCR failed", error)
            ocrMessage = "离线识别暂时不可用，可以重拍或在保存后手动填写车位号"
        }
        ocrBusy = false
    }

    BackHandler { handleBack() }

    val locationStatusText = when (locationState) {
        CaptureLocationState.REQUESTING_PERMISSION -> "正在请求定位权限，拒绝也不影响拍摄"
        CaptureLocationState.LOCATING -> "正在自动获取当前停车位置…"
        CaptureLocationState.LOCATED -> {
            val accuracy = captureLocation?.accuracyMeters?.toInt()?.coerceAtLeast(1) ?: 1
            "已自动定位 ±${accuracy}m · 第一张拍好即可保存"
        }
        CaptureLocationState.PERMISSION_DENIED -> "未开启定位 · 照片和 OCR 仍可正常使用"
        CaptureLocationState.UNAVAILABLE -> "暂时未定位成功 · 可稍后在记录中查看"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0C1622))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 18.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { handleBack() }) {
                    Icon(Icons.Rounded.Close, contentDescription = "退出引导拍摄", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "引导拍摄",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                    )
                    Text(
                        text = locationStatusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }
                Text(
                    text = "${stageIndex + 1} / 3",
                    style = MaterialTheme.typography.titleMedium,
                    color = SignalYellow,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                guidedStages.forEachIndexed { index, item ->
                    val done = accepted.containsKey(index)
                    val active = index == stageIndex
                    val available = index < capacity
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(
                                when {
                                    active -> SignalYellow
                                    done -> Pine
                                    else -> Color.White.copy(alpha = if (available) 0.10f else 0.04f)
                                },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (done) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                        } else {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) Ink else Color.White.copy(alpha = if (available) 0.78f else 0.28f),
                            )
                        }
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = when (index) {
                                0 -> "序号"
                                1 -> "分区"
                                else -> "方向"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                active -> Ink
                                done -> Color.White
                                else -> Color.White.copy(alpha = if (available) 0.78f else 0.28f)
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            val review = reviewPath
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color(0xFF192838))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(30.dp)),
            ) {
                when {
                    review != null -> {
                        StoredPhoto(
                            path = review,
                            contentDescription = "${stage.title}预览",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            maxDimension = 1800,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.68f), Color.Transparent),
                                    ),
                                ),
                        )
                        StatusPill(
                            text = "${stage.badge} · 检查是否清晰",
                            background = SignalYellow,
                            icon = Icons.Rounded.CheckCircle,
                            modifier = Modifier.align(Alignment.TopStart).padding(15.dp),
                        )
                        if (stageIndex == 0) {
                            SpotRecognitionCard(
                                busy = ocrBusy,
                                candidates = ocrCandidates,
                                confidence = ocrConfidence,
                                message = ocrMessage,
                                selected = recognizedSpot,
                                onSelect = { recognizedSpot = it },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(13.dp),
                            )
                        }
                    }
                    hasCameraPermission && !cameraUnavailable -> {
                        CameraLivePreview(
                            workspace = workspace,
                            stageIndex = stageIndex,
                            captureRequest = captureRequest,
                            onReady = { cameraReady = true },
                            onCapturingChanged = { capturing = it },
                            onCaptured = { file ->
                                createdFiles += file
                                capturing = false
                                reviewPath = file.absolutePath
                            },
                            onError = {
                                capturing = false
                                cameraReady = false
                                cameraUnavailable = true
                            },
                        )
                        CameraReadingOverlay(stage = stage, stageIndex = stageIndex)
                    }
                    else -> {
                        PermissionGuidePanel(
                            stage = stage,
                            denied = cameraDenied || cameraUnavailable,
                            onEnableCamera = {
                                cameraDenied = false
                                cameraUnavailable = false
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            onChooseFromAlbum = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            importing = importing,
                        )
                    }
                }
                if (review != null && stage.optional) {
                    Text(
                        text = "这张不是必须的，拍得不清楚也可以直接跳过",
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(14.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                    )
                }
                if (review == null && hasCameraPermission && !cameraUnavailable) {
                    if (!cameraReady || capturing) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 18.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.68f))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (capturing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = SignalYellow,
                                )
                                Spacer(Modifier.width(7.dp))
                            }
                            Text(
                                text = if (capturing) "正在保存照片…" else "正在打开相机…",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            if (review != null) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                discardFile(reviewPath)
                                reviewPath = null
                                cameraReady = false
                                captureRequest = 0
                            },
                            modifier = Modifier.weight(1f).height(54.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        ) {
                            Icon(Icons.Rounded.Refresh, null)
                            Spacer(Modifier.width(7.dp))
                            Text("重拍 / 重选")
                        }
                        Button(
                            onClick = { acceptReview() },
                            modifier = Modifier.weight(1f).height(54.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SignalYellow,
                                contentColor = Ink,
                            ),
                        ) {
                            Icon(Icons.Rounded.Check, null)
                            Spacer(Modifier.width(7.dp))
                            Text("使用这张", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (stage.optional) {
                        OutlinedButton(
                            onClick = { skipStage() },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(2.dp, SignalYellow),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalYellow),
                        ) {
                            Icon(Icons.Rounded.Close, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("跳过这个可选阶段", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            onClick = {
                                if (!importing) {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                }
                            },
                            enabled = !importing,
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.size(54.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (importing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = SignalYellow,
                                    )
                                } else {
                                    Icon(Icons.Rounded.List, null, tint = Color.White)
                                }
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text("从相册选", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
                    }

                    Surface(
                        onClick = {
                            if (hasCameraPermission && cameraReady && !capturing && !importing) {
                                capturing = true
                                captureRequest += 1
                            }
                        },
                        enabled = hasCameraPermission && cameraReady && !capturing && !importing,
                        shape = CircleShape,
                        color = if (hasCameraPermission && cameraReady && !capturing && !importing) {
                            SignalYellow
                        } else {
                            Color.White.copy(alpha = 0.14f)
                        },
                        modifier = Modifier
                            .size(82.dp)
                            .border(4.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (capturing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 3.dp,
                                    color = Ink,
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (hasCameraPermission && cameraReady) SignalYellow else Color.White.copy(alpha = 0.20f),
                                        ),
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier.width(74.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (stage.optional) {
                            SkipStageButton(onClick = { skipStage() })
                        } else {
                            Icon(
                                Icons.Rounded.Place,
                                contentDescription = null,
                                tint = SignalYellow,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "必拍",
                                color = SignalYellow,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSupplementPrompt) {
        SupplementPromptDialog(
            onDirectSave = {
                showSupplementPrompt = false
                finish()
            },
            onContinue = {
                showSupplementPrompt = false
                advanceOrFinish()
            },
        )
    }
}

@Composable
private fun SupplementPromptDialog(
    onDirectSave: () -> Unit,
    onContinue: () -> Unit,
) {
    Dialog(onDismissRequest = {}) {
        SupplementPromptCard(
            onDirectSave = onDirectSave,
            onContinue = onContinue,
        )
    }
}

@Composable
private fun SupplementPromptCard(
    onDirectSave: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(30.dp),
        color = CardWhite,
        shadowElevation = 18.dp,
    ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(SignalYellow),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = Ink,
                        modifier = Modifier.size(38.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "车位序号已经拍好了",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Ink,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "分区、地图和电梯方向都不是必须的。现在还需要继续补充吗？",
                    style = MaterialTheme.typography.bodyLarge,
                    color = InkSoft,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = onDirectSave,
                    modifier = Modifier.fillMaxWidth().height(58.dp),
                    shape = RoundedCornerShape(19.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalYellow,
                        contentColor = Ink,
                    ),
                ) {
                    Icon(Icons.Rounded.Check, null)
                    Spacer(Modifier.width(8.dp))
                    Text("不用补充，直接保存", fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.height(11.dp))
                OutlinedButton(
                    onClick = onContinue,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(19.dp),
                    border = BorderStroke(1.5.dp, Ink),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink),
                ) {
                    Text("继续拍分区和方向", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(13.dp))
                Text(
                    text = "直接保存后，仍可在记录详情里编辑文字或补拍照片。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                    textAlign = TextAlign.Center,
                )
            }
    }
}

@Composable
private fun SkipStageButton(onClick: () -> Unit) {
    Column(
        modifier = Modifier.width(74.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = SignalYellow.copy(alpha = 0.16f),
            contentColor = SignalYellow,
            border = BorderStroke(2.5.dp, SignalYellow),
            modifier = Modifier.size(68.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "跳过",
                    color = SignalYellow,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = "可选阶段",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.75f),
        )
    }
}

@Composable
private fun SpotRecognitionCard(
    busy: Boolean,
    candidates: List<ParkingTextCandidate>,
    confidence: Int,
    message: String?,
    selected: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xF20D1824))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        when {
            busy -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = SignalYellow,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "正在离线识别车位文字…",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                        Text(
                            text = "模型已经装在手机里，不会上传照片",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.66f),
                        )
                    }
                }
            }
            candidates.isNotEmpty() -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "离线识别到车位文字",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                    StatusPill(
                        text = "本地置信度 ${confidence.coerceIn(0, 100)}%",
                        background = Pine,
                        foreground = Color.White,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    candidates.forEach { candidate ->
                        val active = candidate.text == selected
                        Surface(
                            onClick = { onSelect(candidate.text) },
                            shape = RoundedCornerShape(13.dp),
                            color = if (active) SignalYellow else Color.White.copy(alpha = 0.12f),
                            contentColor = if (active) Ink else Color.White,
                        ) {
                            Text(
                                text = candidate.text,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(9.dp))
                Text(
                    text = "已选中第一项，可点选其他结果；进入表单后仍可修改。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }
            else -> {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = null,
                        tint = SignalYellow,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "没有识别到完整车位编号",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = message ?: "可以重拍得更近、更正，也可以继续使用这张并在表单里手动填写。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraReadingOverlay(
    stage: GuidedStage,
    stageIndex: Int,
) {
    if (stageIndex == 0) {
        ParkingBayReadingOverlay(stage)
        return
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent),
                    ),
                ),
        )
        Column(
            modifier = Modifier.align(Alignment.TopStart).padding(15.dp),
        ) {
            StatusPill(
                text = stage.badge,
                background = if (stage.optional) Color.White.copy(alpha = 0.88f) else SignalYellow,
                icon = stage.icon,
            )
        }
        FinderCorners(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 38.dp, end = 38.dp, top = 92.dp, bottom = 152.dp),
            color = SignalYellow,
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(13.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xE60D1824))
                .border(1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(22.dp))
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(stage.icon, null, tint = SignalYellow, modifier = Modifier.size(23.dp))
                Spacer(Modifier.width(9.dp))
                Text(
                    text = stage.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stage.hint,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.80f),
            )
            Spacer(Modifier.height(9.dp))
            StatusPill(
                text = stage.example,
                background = SignalYellow.copy(alpha = 0.95f),
                foreground = Ink,
            )
        }
    }
}

@Composable
private fun ParkingBayReadingOverlay(stage: GuidedStage) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val left = size.width * OfflineOcrEngine.ROI_LEFT
            val top = size.height * OfflineOcrEngine.ROI_TOP
            val right = size.width * OfflineOcrEngine.ROI_RIGHT
            val bottom = size.height * OfflineOcrEngine.ROI_BOTTOM
            val shade = Color(0xFF07101A).copy(alpha = 0.46f)

            // Darken everything outside the actual OCR band so users see exactly what is read.
            drawRect(shade, topLeft = Offset(0f, 0f), size = androidx.compose.ui.geometry.Size(size.width, top))
            drawRect(
                shade,
                topLeft = Offset(0f, bottom),
                size = androidx.compose.ui.geometry.Size(size.width, size.height - bottom),
            )
            drawRect(shade, topLeft = Offset(0f, top), size = androidx.compose.ui.geometry.Size(left, bottom - top))
            drawRect(shade, topLeft = Offset(right, top), size = androidx.compose.ui.geometry.Size(size.width - right, bottom - top))

            // A dashed front-car silhouette mirrors the sketched guidance.
            val car = Path().apply {
                moveTo(size.width * 0.31f, size.height * 0.285f)
                lineTo(size.width * 0.69f, size.height * 0.285f)
                cubicTo(
                    size.width * 0.74f,
                    size.height * 0.285f,
                    size.width * 0.77f,
                    size.height * 0.33f,
                    size.width * 0.785f,
                    size.height * 0.39f,
                )
                lineTo(size.width * 0.805f, size.height * 0.58f)
                cubicTo(
                    size.width * 0.81f,
                    size.height * 0.635f,
                    size.width * 0.78f,
                    size.height * 0.655f,
                    size.width * 0.74f,
                    size.height * 0.655f,
                )
                lineTo(size.width * 0.26f, size.height * 0.655f)
                cubicTo(
                    size.width * 0.22f,
                    size.height * 0.655f,
                    size.width * 0.19f,
                    size.height * 0.635f,
                    size.width * 0.195f,
                    size.height * 0.58f,
                )
                lineTo(size.width * 0.215f, size.height * 0.39f)
                cubicTo(
                    size.width * 0.23f,
                    size.height * 0.33f,
                    size.width * 0.26f,
                    size.height * 0.285f,
                    size.width * 0.31f,
                    size.height * 0.285f,
                )
                close()
            }
            drawPath(car, SignalYellow.copy(alpha = 0.08f))
            drawPath(
                path = car,
                color = SignalYellow.copy(alpha = 0.92f),
                style = Stroke(
                    width = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(18.dp.toPx(), 11.dp.toPx())),
                ),
            )
            drawLine(
                color = SignalYellow.copy(alpha = 0.58f),
                start = Offset(size.width * 0.335f, size.height * 0.345f),
                end = Offset(size.width * 0.665f, size.height * 0.345f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = SignalYellow.copy(alpha = 0.72f),
                start = Offset(size.width * 0.235f, size.height * 0.555f),
                end = Offset(size.width * 0.29f, size.height * 0.555f),
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = SignalYellow.copy(alpha = 0.72f),
                start = Offset(size.width * 0.71f, size.height * 0.555f),
                end = Offset(size.width * 0.765f, size.height * 0.555f),
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round,
            )

            // This is the exact normalized crop sent to the PP-OCR recognizer.
            drawRoundRect(
                color = SignalYellow.copy(alpha = 0.13f),
                topLeft = Offset(left, top),
                size = androidx.compose.ui.geometry.Size(right - left, bottom - top),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(18.dp.toPx()),
            )
            drawRoundRect(
                color = SignalYellow,
                topLeft = Offset(left, top),
                size = androidx.compose.ui.geometry.Size(right - left, bottom - top),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(18.dp.toPx()),
                style = Stroke(width = 3.dp.toPx()),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp, start = 26.dp, end = 26.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xE60D1824))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                .padding(horizontal = 15.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StatusPill(text = stage.badge, background = SignalYellow, icon = stage.icon)
            Spacer(Modifier.height(7.dp))
            Text(
                text = "把地面车位号完整放进下方黄色框；拍到多行文字时只识别最下面一行",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
        }

        StatusPill(
            text = "地面车位号放在这里 · ${stage.example}",
            background = SignalYellow,
            foreground = Ink,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = maxHeight * 0.325f),
        )
    }
}

@Composable
private fun FinderCorners(
    modifier: Modifier,
    color: Color,
) {
    Canvas(modifier = modifier) {
        val length = size.minDimension * 0.14f
        val stroke = 5.dp.toPx()
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(color, Offset(x, y), Offset(x + dx * length, y), stroke, StrokeCap.Round)
            drawLine(color, Offset(x, y), Offset(x, y + dy * length), stroke, StrokeCap.Round)
        }
        corner(0f, 0f, 1f, 1f)
        corner(size.width, 0f, -1f, 1f)
        corner(0f, size.height, 1f, -1f)
        corner(size.width, size.height, -1f, -1f)
        drawRoundRect(
            color = color.copy(alpha = 0.5f),
            topLeft = Offset(size.width * 0.08f, size.height * 0.08f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.84f, size.height * 0.84f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(22.dp.toPx()),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

@Composable
private fun PermissionGuidePanel(
    stage: GuidedStage,
    denied: Boolean,
    onEnableCamera: () -> Unit,
    onChooseFromAlbum: () -> Unit,
    importing: Boolean,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .weight(0.72f)
                .border(2.dp, SignalYellow.copy(alpha = 0.75f), RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(SignalYellow),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(stage.icon, null, tint = Ink, modifier = Modifier.size(38.dp))
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = stage.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(9.dp))
                Text(
                    text = stage.hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.76f),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(14.dp))
                StatusPill(text = stage.example, background = SignalYellow, foreground = Ink)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = if (denied) {
                "相机权限未开启，你仍然可以从相册选一张，或跳过可选阶段。"
            } else {
                "相机还没有开启。启用后会出现实时取景框，也可以直接使用相册；照片只留在本机。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.68f),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onEnableCamera,
                modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(17.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SignalYellow, contentColor = Ink),
            ) {
                Text("启用相机", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onChooseFromAlbum,
                enabled = !importing,
                modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(17.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            ) {
                if (importing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.List, null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("相册选图")
                }
            }
        }
    }
}

@Composable
private fun CameraLivePreview(
    workspace: File,
    stageIndex: Int,
    captureRequest: Int,
    onReady: () -> Unit,
    onCapturingChanged: (Boolean) -> Unit,
    onCaptured: (File) -> Unit,
    onError: (Throwable) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    LaunchedEffect(lifecycleOwner) {
        try {
            val provider = context.awaitCameraProvider()
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()
            provider.unbindAll()
            provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                capture,
            )
            cameraProvider = provider
            imageCapture = capture
            onReady()
        } catch (error: Throwable) {
            onError(error)
        }
    }

    LaunchedEffect(captureRequest) {
        if (captureRequest <= 0) return@LaunchedEffect
        val capture = imageCapture
        if (capture == null) {
            onCapturingChanged(false)
            onError(IllegalStateException("相机尚未准备好"))
            return@LaunchedEffect
        }
        val target = File(workspace, "guided_${stageIndex + 1}_${UUID.randomUUID()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(target).build()
        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    onCaptured(target)
                }

                override fun onError(exception: ImageCaptureException) {
                    target.delete()
                    onCapturingChanged(false)
                    onError(exception)
                }
            },
        )
    }

    DisposableEffect(lifecycleOwner) {
        onDispose { cameraProvider?.unbindAll() }
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize(),
    )
}

private suspend fun Context.awaitCameraProvider(): ProcessCameraProvider =
    suspendCancellableCoroutine { continuation ->
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener(
            {
                try {
                    continuation.resume(future.get())
                } catch (error: Throwable) {
                    continuation.resumeWithException(error)
                }
            },
            ContextCompat.getMainExecutor(this),
        )
    }

@ComposePreview(name = "OCR识别结果", widthDp = 390, heightDp = 240, showBackground = true)
@Composable
private fun SpotRecognitionCardPreview() {
    ParkingTheme {
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFF24394D)).padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            SpotRecognitionCard(
                busy = false,
                candidates = listOf(
                    ParkingTextCandidate("C-128", 141),
                    ParkingTextCandidate("B2", 103),
                    ParkingTextCandidate("128", 64),
                ),
                confidence = 91,
                message = null,
                selected = "C-128",
                onSelect = {},
            )
        }
    }
}

@ComposePreview(name = "拍完第一张后的补充选项", widthDp = 390, heightDp = 520, showBackground = true)
@Composable
private fun SupplementPromptPreview() {
    ParkingTheme {
        Box(
            modifier = Modifier.fillMaxSize().background(Paper).padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            SupplementPromptCard(
                onDirectSave = {},
                onContinue = {},
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@ComposePreview(name = "可选阶段大号跳过按钮", widthDp = 220, heightDp = 160, showBackground = true)
@Composable
private fun SkipStageButtonPreview() {
    ParkingTheme {
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFF0C1622)),
            contentAlignment = Alignment.Center,
        ) {
            SkipStageButton(onClick = {})
        }
    }
}

@ComposePreview(name = "车形取景与地面识别区", widthDp = 390, heightDp = 620, showBackground = true)
@Composable
private fun ParkingBayOverlayPreview() {
    ParkingTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF364650), Color(0xFF162931), Color(0xFF263B32)),
                    ),
                ),
        ) {
            ParkingBayReadingOverlay(guidedStages.first())
        }
    }
}
