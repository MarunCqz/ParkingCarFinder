package com.parkingcarfinder.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.parkingcarfinder.app.data.ParkingRecord
import com.parkingcarfinder.app.data.RecordDraft
import com.parkingcarfinder.app.data.GuidedCaptureResult
import com.parkingcarfinder.app.media.PhotoFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecordFormScreen(
    initial: ParkingRecord?,
    saving: Boolean,
    startGuided: Boolean = false,
    onBack: () -> Unit,
    onCreate: (RecordDraft, (Result<String>) -> Unit) -> Unit,
    onUpdate: (RecordDraft, (Result<String>) -> Unit) -> Unit,
    onSaved: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val initialPaths = remember(initial?.id) { initial?.photos?.map { it.filePath }.orEmpty() }
    val photoPaths = remember(initial?.id) { mutableStateListOf<String>().apply { addAll(initialPaths) } }
    var coverPath by remember(initial?.id) {
        mutableStateOf(initial?.coverPhoto?.filePath ?: initialPaths.firstOrNull())
    }
    var workspacePath by remember(initial?.id) {
        mutableStateOf(
            if (startGuided) PhotoFiles.createDraftWorkspace(context).absolutePath else null,
        )
    }
    val latestWorkspace by rememberUpdatedState(workspacePath)
    var importing by remember { mutableStateOf(false) }
    var showGuidedCapture by remember(initial?.id) { mutableStateOf(startGuided) }

    var floor by rememberSaveable(initial?.id) { mutableStateOf(initial?.floor.orEmpty()) }
    var zone by rememberSaveable(initial?.id) { mutableStateOf(initial?.zone.orEmpty()) }
    var space by rememberSaveable(initial?.id) { mutableStateOf(initial?.space.orEmpty()) }
    var nearby by rememberSaveable(initial?.id) { mutableStateOf(initial?.nearby.orEmpty()) }
    var spotFilledByOcr by remember(initial?.id) { mutableStateOf(false) }
    var capturedLocation by remember(initial?.id) { mutableStateOf(initial?.location) }

    fun ensureWorkspace(): File {
        val existing = workspacePath
        if (existing != null) return File(existing)
        return PhotoFiles.createDraftWorkspace(context).also { workspacePath = it.absolutePath }
    }

    fun showMessage(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }

    fun openGuidedCapture() {
        if (photoPaths.size >= 6) {
            showMessage("每条记录最多 6 张照片")
            return
        }
        ensureWorkspace()
        showGuidedCapture = true
    }

    DisposableEffect(Unit) {
        onDispose { PhotoFiles.cleanupWorkspace(latestWorkspace?.let(::File)) }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(6),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            val imported = withContext(Dispatchers.IO) {
                val workspace = ensureWorkspace()
                val available = 6 - photoPaths.size
                var failed = 0
                uris.take(available).mapNotNull { uri ->
                    runCatching { PhotoFiles.importUri(context, uri, workspace).absolutePath }
                        .onFailure { failed += 1 }
                        .getOrNull()
                }.also { if (failed > 0) Unit }
            }
            imported.forEach { photoPaths += it }
            if (coverPath == null) coverPath = imported.firstOrNull()
            if (imported.size < uris.size) showMessage("最多保留 6 张照片，其余未添加")
            importing = false
        }
    }

    fun removePhoto(path: String) {
        photoPaths.remove(path)
        if (path !in initialPaths) File(path).delete()
        if (coverPath == path) coverPath = photoPaths.firstOrNull()
    }

    val draft = RecordDraft(
        recordId = initial?.id,
        floor = floor,
        zone = zone,
        space = space,
        nearby = nearby,
        photoPaths = photoPaths.toList(),
        coverPath = coverPath,
        location = capturedLocation,
    )

    fun persistGuidedResult(result: GuidedCaptureResult) {
        val remaining = (6 - photoPaths.size).coerceAtLeast(0)
        val added = result.photoPaths.take(remaining)
        val finalPhotos = (photoPaths + added).take(6)
        val finalCover = coverPath ?: added.firstOrNull() ?: finalPhotos.firstOrNull()
        val recognizedSpot = result.recognizedSpot?.trim().orEmpty()
        val finalSpace = if (space.isBlank() && recognizedSpot.isNotBlank()) {
            recognizedSpot
        } else {
            space
        }
        photoPaths.clear()
        photoPaths.addAll(finalPhotos)
        coverPath = finalCover
        val finalLocation = result.location ?: capturedLocation
        capturedLocation = finalLocation
        if (space.isBlank() && recognizedSpot.isNotBlank()) {
            space = recognizedSpot
            spotFilledByOcr = true
        }
        showGuidedCapture = false

        val guidedDraft = RecordDraft(
            recordId = initial?.id,
            floor = floor,
            zone = zone,
            space = finalSpace,
            nearby = nearby,
            photoPaths = finalPhotos,
            coverPath = finalCover,
            location = finalLocation,
        )
        val callback: (Result<String>) -> Unit = { saveResult ->
            saveResult.onSuccess(onSaved)
            saveResult.onFailure { error ->
                showMessage(error.message ?: "自动保存失败，已保留照片，可点击下方按钮重试")
            }
        }
        if (initial == null) {
            onCreate(guidedDraft, callback)
        } else {
            onUpdate(guidedDraft, callback)
        }
    }

    if (showGuidedCapture) {
        val guidedWorkspace = File(requireNotNull(workspacePath))
        GuidedCaptureScreen(
            workspace = guidedWorkspace,
            maxNewPhotos = (6 - photoPaths.size).coerceAtLeast(1),
            onCancel = {
                showGuidedCapture = false
                if (initial == null && photoPaths.isEmpty()) {
                    onBack()
                }
            },
            onComplete = { result -> persistGuidedResult(result) },
        )
        return
    }

    Scaffold(
        containerColor = Paper,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (initial == null) "记录车位" else "编辑车位",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = if (initial == null) "拍一张就能先保存" else "可以补拍、重选封面或修改文字",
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
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Paper),
            )
        },
        bottomBar = {
            Surface(color = CardWhite, shadowElevation = 12.dp) {
                Button(
                    onClick = {
                        val callback: (Result<String>) -> Unit = { result ->
                            result.onSuccess(onSaved)
                            result.onFailure { showMessage(it.message ?: "保存失败，请重试") }
                        }
                        if (initial == null) onCreate(draft, callback) else onUpdate(draft, callback)
                    },
                    enabled = draft.isValid && !saving && !importing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .height(54.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SignalYellow,
                        contentColor = Ink,
                        disabledContainerColor = Mist,
                        disabledContentColor = Muted,
                    ),
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Ink,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(9.dp))
                        Text("正在保存…", fontWeight = FontWeight.Bold)
                    } else {
                        Text(if (initial == null) "保存当前车位" else "保存修改", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            OutlinedInfoCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = SignalYellow.copy(alpha = 0.72f),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Info, null, tint = PikeIconColor, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = "先拍车位号，再补一张区域或电梯入口。照片只保存在这台手机里。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSoft,
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
            SectionLabel(text = "现场照片", trailing = "${photoPaths.size}/6 · 最多选 6 张")
            Spacer(Modifier.height(11.dp))

            if (photoPaths.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(CardWhite)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                        .clickable { openGuidedCapture() }
                        .padding(vertical = 25.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(SignalYellowSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.AddCircle, null, tint = Ink, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("还没有照片", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Spacer(Modifier.height(3.dp))
                    Text("点这里，跟随提示拍摄车位序号、分区和方向", style = MaterialTheme.typography.bodySmall, color = Muted)
                    Spacer(Modifier.height(11.dp))
                    StatusPill(
                        text = "点击开始引导拍摄",
                        background = SignalYellow,
                        icon = Icons.Rounded.AddCircle,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    photoPaths.forEach { path ->
                        val selected = path == coverPath
                        Box(
                            modifier = Modifier
                                .size(width = 132.dp, height = 106.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) SignalYellow else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(18.dp),
                                )
                                .clip(RoundedCornerShape(18.dp))
                                .background(Mist)
                                .border(0.dp, Color.Transparent, RoundedCornerShape(18.dp)),
                        ) {
                            StoredPhoto(
                                path = path,
                                contentDescription = if (selected) "封面照片" else "现场照片",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(15.dp)),
                                maxDimension = 420,
                            )
                            if (selected) {
                                StatusPill(
                                    text = "封面",
                                    background = SignalYellow,
                                    icon = Icons.Rounded.Star,
                                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                                )
                            } else {
                                Text(
                                    text = "设为封面",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth()
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .padding(horizontal = 7.dp, vertical = 5.dp)
                                        .clickable { coverPath = path },
                                )
                            }
                            IconButton(
                                onClick = { removePhoto(path) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.62f)),
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "移除照片",
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                    if (photoPaths.size < 6) {
                        Box(
                            modifier = Modifier
                                .size(width = 74.dp, height = 106.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Mist.copy(alpha = 0.6f))
                                .clickable { openGuidedCapture() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.Add, null, tint = InkSoft)
                                Text("加一张", style = MaterialTheme.typography.labelSmall, color = Muted)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "点未设为封面的照片，可选择画面作为首页封面。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Muted,
                )
            }
            Spacer(Modifier.height(13.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { openGuidedCapture() },
                    enabled = photoPaths.size < 6 && !importing,
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Icon(Icons.Rounded.AddCircle, null, tint = Ink)
                    Spacer(Modifier.width(7.dp))
                    Text("引导拍摄", color = Ink)
                }
                OutlinedButton(
                    onClick = {
                        if (photoPaths.size >= 6) {
                            showMessage("每条记录最多 6 张照片")
                        } else {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        }
                    },
                    enabled = photoPaths.size < 6 && !importing,
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    if (importing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.List, null, tint = Ink)
                    }
                    Spacer(Modifier.width(7.dp))
                    Text("从相册选择", color = Ink)
                }
            }

            Spacer(Modifier.height(26.dp))
            SectionLabel(text = "位置文字", trailing = "选填，可与照片一起保存")
            Spacer(Modifier.height(10.dp))
            if (spotFilledByOcr) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(PineSoft)
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = null,
                        tint = Pine,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "已从第一张照片离线识别车位号",
                            style = MaterialTheme.typography.labelLarge,
                            color = Ink,
                        )
                        Text(
                            "已自动填入“$space”，如果有误可以直接修改。",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSoft,
                        )
                    }
                }
            }
            OutlinedInfoCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    OutlinedTextField(
                        value = floor,
                        onValueChange = { floor = it.take(16) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("楼层") },
                        placeholder = { Text("例如 B2") },
                        singleLine = true,
                        shape = RoundedCornerShape(15.dp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = zone,
                            onValueChange = { zone = it.take(20) },
                            modifier = Modifier.weight(1f),
                            label = { Text("区域") },
                            placeholder = { Text("例如 C 区") },
                            singleLine = true,
                            shape = RoundedCornerShape(15.dp),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        )
                        OutlinedTextField(
                            value = space,
                            onValueChange = { space = it.take(20) },
                            modifier = Modifier.weight(1f),
                            label = { Text("车位号") },
                            placeholder = { Text("例如 C-128") },
                            singleLine = true,
                            shape = RoundedCornerShape(15.dp),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                keyboardType = KeyboardType.Ascii,
                            ),
                        )
                    }
                    OutlinedTextField(
                        value = nearby,
                        onValueChange = { nearby = it.take(120) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("附近标识") },
                        placeholder = { Text("例如 3 号电梯厅旁，靠近蓝色立柱") },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(15.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (draft.isValid) {
                    "已满足保存条件。保存后会按你的默认期限自动隐藏并清理。"
                } else {
                    "至少添加一张照片，或填写任意一项位置文字。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (draft.isValid) Pine else Muted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(26.dp))
        }
    }
}

private val PikeIconColor = Color(0xFF9A6810)
