package com.parkingcarfinder.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Signpost
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.parkingcarfinder.app.data.GuidedCaptureRules
import com.parkingcarfinder.app.media.PhotoFiles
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
        icon = Icons.Rounded.ConfirmationNumber,
        optional = false,
    ),
    GuidedStage(
        title = "再拍分区标识",
        badge = "第 2 步 · 可选",
        hint = "寻找墙面、柱子或地面上的区域字母与颜色。拍到就能多一条找车线索。",
        example = "例如：黄色 C 区",
        icon = Icons.Rounded.Signpost,
        optional = true,
    ),
    GuidedStage(
        title = "最后拍方向提示",
        badge = "第 3 步 · 可选",
        hint = "拍楼层导览图、电梯厅入口，或带箭头的地图与方向牌，回来看一眼就知道往哪走。",
        example = "例如：3 号电梯厅 →",
        icon = Icons.Rounded.Map,
        optional = true,
    ),
)

@Composable
fun GuidedCaptureScreen(
    workspace: File,
    maxNewPhotos: Int,
    onCancel: () -> Unit,
    onComplete: (List<String>) -> Unit,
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
        handedOff = true
        val result = accepted.toSortedMap().values.toList()
        reviewPath = null
        onComplete(result)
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
        advanceOrFinish()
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

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        cameraDenied = !granted
        cameraUnavailable = false
        cameraReady = false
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

    BackHandler { cancelAndDiscard() }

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
                IconButton(onClick = { cancelAndDiscard() }) {
                    Icon(Icons.Rounded.Close, contentDescription = "退出引导拍摄", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "引导拍摄",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                    )
                    Text(
                        text = "按提示拍三张，第一张车位序号必须完成",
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
                        CameraReadingOverlay(stage = stage)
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
                            Icon(Icons.Rounded.Replay, null)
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
                        TextButton(
                            onClick = { skipStage() },
                            modifier = Modifier.height(42.dp),
                        ) {
                            Text("不用这张，跳过这一阶段", color = Color.White.copy(alpha = 0.72f))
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
                                    Icon(Icons.Rounded.PhotoLibrary, null, tint = Color.White)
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
                            TextButton(
                                onClick = { skipStage() },
                                modifier = Modifier.height(50.dp),
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("跳过", color = Color.White, fontWeight = FontWeight.Bold)
                                    Text("可选", style = MaterialTheme.typography.labelSmall, color = SignalYellow)
                                }
                            }
                        } else {
                            Icon(
                                Icons.Rounded.ConfirmationNumber,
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
}

@Composable
private fun CameraReadingOverlay(stage: GuidedStage) {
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
                    Icon(Icons.Rounded.PhotoLibrary, null, modifier = Modifier.size(19.dp))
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
