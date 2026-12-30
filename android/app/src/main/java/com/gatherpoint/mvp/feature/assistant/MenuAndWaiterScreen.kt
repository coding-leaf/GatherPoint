package com.gatherpoint.mvp.feature.assistant

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestaurantMenu
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.network.EphemeralImageEncoder
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.MenuAnalyzeMode
import com.gatherpoint.mvp.core.network.MenuAnalyzeResponse
import com.gatherpoint.mvp.core.network.MenuBucket
import com.gatherpoint.mvp.core.network.MenuDishItem
import com.gatherpoint.mvp.core.network.WaiterCardSummary
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.CustomAvoidNotesStore
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.MissingPhotoPlaceholder
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WaiterAlert
import com.gatherpoint.mvp.core.ui.WaiterAlertBg
import com.gatherpoint.mvp.core.ui.WaiterBg
import com.gatherpoint.mvp.core.ui.WaiterFg
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.WarnBg
import com.gatherpoint.mvp.core.ui.WarnFg
import com.gatherpoint.mvp.core.ui.createCameraCaptureTarget
import com.gatherpoint.mvp.core.ui.decodeDownsampledPreviewBitmap
import com.gatherpoint.mvp.core.ui.encodeCapturedPhotoAndPurge
import com.gatherpoint.mvp.core.ui.purgeTempFile
import com.gatherpoint.mvp.core.ui.resolveDefaultMenuMode
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.IOException

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MenuScannerTab(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val customAvoidStore = remember(context) { CustomAvoidNotesStore(context) }
    val customAvoidNotes by customAvoidStore.notesFlow.collectAsState()
    val connectionRecoveryEpoch by container.connectionRecoveryEpoch.collectAsState()

    val activeSessionId by container.activeSessionId.collectAsState()
    var activeSession by remember { mutableStateOf<LocalSessionEntity?>(null) }
    var sessionGuestCount by remember { mutableStateOf<Int?>(null) }
    var sessionAvoidTags by remember { mutableStateOf<List<HardAvoidTag>>(emptyList()) }
    var isLoadingSession by remember { mutableStateOf(false) }
    var sessionLoadError by remember { mutableStateOf<String?>(null) }
    var sessionRetryKey by remember { mutableIntStateOf(0) }

    var hasManuallySelectedMode by rememberSaveable { mutableStateOf(false) }
    var modeName by rememberSaveable {
        mutableStateOf(resolveDefaultMenuMode(!activeSessionId.isNullOrBlank()).name)
    }
    val selectedMode = if (modeName == MenuAnalyzeMode.SOLO.name) MenuAnalyzeMode.SOLO else MenuAnalyzeMode.SESSION
    var soloAvoidTags by remember { mutableStateOf<Set<HardAvoidTag>>(emptySet()) }
    var customNoteInput by remember { mutableStateOf("") }
    var showCustomNoteInput by remember { mutableStateOf(false) }

    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }

    var selectedBucket by rememberSaveable { mutableStateOf(MenuBucket.AVOID) }
    var analysisResult by remember { mutableStateOf<MenuAnalyzeResponse?>(null) }
    var lastMenuBytes by remember { mutableStateOf<ByteArray?>(null) }
    var menuPreviewBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var analyzeError by remember { mutableStateOf<String?>(null) }
    var showWaiterCard by remember { mutableStateOf(false) }

    // Keep default mode aligned with active session availability until the user manually switches
    LaunchedEffect(activeSessionId, hasManuallySelectedMode) {
        if (!hasManuallySelectedMode) {
            modeName = resolveDefaultMenuMode(!activeSessionId.isNullOrBlank()).name
        }
    }

    // Load active session entity from local DB and fetch live guest/avoid summary explicitly
    LaunchedEffect(activeSessionId, sessionRetryKey, connectionRecoveryEpoch) {
        val sid = activeSessionId
        if (sid.isNullOrBlank()) {
            activeSession = null
            sessionGuestCount = null
            sessionAvoidTags = emptyList()
            sessionLoadError = null
            isLoadingSession = false
            return@LaunchedEffect
        }
        val local = withContext(Dispatchers.IO) {
            container.dao.getLocalSession(sid)
        }
        activeSession = local
        if (local == null) {
            sessionGuestCount = null
            sessionAvoidTags = emptyList()
            sessionLoadError = null
            isLoadingSession = false
            return@LaunchedEffect
        }
        isLoadingSession = true
        sessionLoadError = null
        runCatching {
            container.api.getSessionDetail(local.sessionId, local.organizerToken)
        }.onSuccess { detail ->
            val activeMembers = detail.participants.filter { it.isActive }
            sessionGuestCount = activeMembers.size.coerceAtLeast(1)
            sessionAvoidTags = activeMembers.flatMap { it.hardAvoidTags }.distinct()
            sessionLoadError = null
        }.onFailure { err ->
            sessionGuestCount = null
            sessionAvoidTags = emptyList()
            sessionLoadError = when (err) {
                is IOException -> "未能拉取当前聚会的忌口信息（网络不稳），请重试后再依赖识别结果"
                else -> "未能拉取当前聚会的忌口信息，请重试后再依赖识别结果"
            }
        }
        isLoadingSession = false
    }

    fun runMenuAnalysis(jpegBytes: ByteArray) {
        val sessionSnapshot = activeSession
        if (selectedMode == MenuAnalyzeMode.SESSION && sessionSnapshot == null) {
            Toast.makeText(context, "当前没有进行中的聚会，请先发起聚会或切到单人点菜", Toast.LENGTH_SHORT).show()
            return
        }
        if (selectedMode == MenuAnalyzeMode.SESSION && sessionLoadError != null) {
            Toast.makeText(context, "请先重试拉取聚会忌口，或切到单人点菜", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            isAnalyzing = true
            analyzeError = null
            runCatching {
                val deviceId = container.getOrEnsureDeviceId()
                val imagePart = EphemeralImageEncoder.toImageMultipartPart(jpegBytes)
                if (selectedMode == MenuAnalyzeMode.SESSION && sessionSnapshot != null) {
                    container.api.analyzeMenuPhoto(
                        deviceId = deviceId,
                        image = imagePart,
                        mode = EphemeralImageEncoder.toTextRequestBody(MenuAnalyzeMode.SESSION.name),
                        sessionId = EphemeralImageEncoder.toTextRequestBody(sessionSnapshot.sessionId),
                        guestCount = sessionGuestCount?.let {
                            EphemeralImageEncoder.toTextRequestBody(it.toString())
                        },
                        organizerToken = sessionSnapshot.organizerToken,
                    )
                } else {
                    val tagsJson = GatherPointJson.encodeToString(soloAvoidTags.toList())
                    container.api.analyzeMenuPhoto(
                        deviceId = deviceId,
                        image = imagePart,
                        mode = EphemeralImageEncoder.toTextRequestBody(MenuAnalyzeMode.SOLO.name),
                        hardAvoidTagsJson = EphemeralImageEncoder.toTextRequestBody(tagsJson),
                        guestCount = EphemeralImageEncoder.toTextRequestBody("1"),
                    )
                }
            }.onSuccess { response ->
                analysisResult = response
                lastMenuBytes = null
                // Auto-focus first non-empty bucket starting from warnings
                val avoidCount = response.dishes.count { it.bucket == MenuBucket.AVOID }
                val adjustCount = response.dishes.count { it.bucket == MenuBucket.ADJUST }
                selectedBucket = when {
                    avoidCount > 0 -> MenuBucket.AVOID
                    adjustCount > 0 -> MenuBucket.ADJUST
                    else -> MenuBucket.SAFE
                }
            }.onFailure { err ->
                analyzeError = when (err) {
                    is IOException -> "网络连接不稳，请重试"
                    else -> err.message?.takeIf { it.isNotBlank() && it.length < 40 }
                        ?: "菜单识别失败，请重试"
                }
            }
            isAnalyzing = false
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val file = pendingCameraFilePath?.let(::File)
        val uri = pendingCameraUriString?.let(Uri::parse)
        pendingCameraFilePath = null
        pendingCameraUriString = null

        if (!success || file == null || uri == null) {
            purgeTempFile(file)
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            isAnalyzing = true
            analyzeError = null
            runCatching {
                encodeCapturedPhotoAndPurge(context, file, uri)
            }.onSuccess { bytes ->
                lastMenuBytes = bytes
                menuPreviewBitmap = withContext(Dispatchers.Default) {
                    decodeDownsampledPreviewBitmap(bytes)
                }
                isAnalyzing = false
                runMenuAnalysis(bytes)
            }.onFailure { err ->
                isAnalyzing = false
                analyzeError = err.message?.takeIf { it.isNotBlank() } ?: "无法读取刚拍的菜单照片"
            }
        }
    }

    fun launchCameraCapture() {
        val (file, uri) = try {
            createCameraCaptureTarget(context)
        } catch (_: Exception) {
            Toast.makeText(context, "暂时无法准备拍照，请改从相册选图", Toast.LENGTH_SHORT).show()
            return
        }
        pendingCameraFilePath = file.absolutePath
        pendingCameraUriString = uri.toString()
        try {
            takePictureLauncher.launch(uri)
        } catch (_: ActivityNotFoundException) {
            pendingCameraFilePath = null
            pendingCameraUriString = null
            purgeTempFile(file)
            Toast.makeText(context, "未找到系统相机，请改从相册选图", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            pendingCameraFilePath = null
            pendingCameraUriString = null
            purgeTempFile(file)
            Toast.makeText(context, "无法打开相机，请改从相册选图", Toast.LENGTH_SHORT).show()
        }
    }

    val menuPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isAnalyzing = true
            analyzeError = null
            runCatching {
                withContext(Dispatchers.IO) {
                    EphemeralImageEncoder.encodeUriToJpegBytes(context.contentResolver, uri)
                }
            }.onSuccess { bytes ->
                lastMenuBytes = bytes
                menuPreviewBitmap = withContext(Dispatchers.Default) {
                    decodeDownsampledPreviewBitmap(bytes)
                }
                isAnalyzing = false
                runMenuAnalysis(bytes)
            }.onFailure { err ->
                isAnalyzing = false
                analyzeError = err.message?.takeIf { it.isNotBlank() } ?: "无法读取菜单图片"
            }
        }
    }

    // Build fallback waiter card from selected avoid tags + custom avoid notes so card works even before photo scan
    val effectiveWaiterCard: WaiterCardSummary? = remember(
        analysisResult,
        selectedMode,
        sessionGuestCount,
        sessionAvoidTags,
        soloAvoidTags,
        customAvoidNotes,
    ) {
        val base = analysisResult?.waiterCard
        if (base != null) {
            base.copy(hardAvoidLabels = (base.hardAvoidLabels + customAvoidNotes).distinct())
        } else {
            val tags = if (selectedMode == MenuAnalyzeMode.SESSION) sessionAvoidTags else soloAvoidTags.toList()
            val guestCount = if (selectedMode == MenuAnalyzeMode.SESSION) sessionGuestCount ?: 1 else 1
            val mergedLabels = (tags.map(::hardAvoidLabel) + customAvoidNotes).distinct()
            if (mergedLabels.isEmpty()) null else WaiterCardSummary(
                guestCount = guestCount,
                headline = "请留意以下忌口",
                hardAvoidLabels = mergedLabels,
                adjustNotes = emptyList(),
                avoidDishNames = emptyList(),
            )
        }
    }

    fun submitCustomNote() {
        val cleaned = customNoteInput.trim()
        if (cleaned.isEmpty()) return
        customAvoidStore.addNote(cleaned)
        customNoteInput = ""
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 6.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Lightweight mode switcher (avoids stacking two heavy capsule bars)
            item {
                MenuModeToggle(
                    selectedMode = selectedMode,
                    sessionLabel = activeSession?.let {
                        val count = sessionGuestCount
                        if (count != null) "当前 $count 人聚会" else "当前聚会"
                    } ?: "当前聚会",
                    onSelectMode = { mode ->
                        hasManuallySelectedMode = true
                        modeName = mode.name
                        analyzeError = null
                    },
                )
            }

            // Mode context card + upload button
            item {
                if (selectedMode == MenuAnalyzeMode.SESSION && activeSession == null) {
                    PorcelainCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MissingPhotoPlaceholder(
                                icon = Icons.Rounded.Groups,
                                size = 48.dp,
                                iconSize = 24.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "当前还没有进行中的聚会",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "发起聚会后会自动带入全员忌口，也可先用单人点菜。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        SecondaryActionButton(
                            text = "切到单人点菜",
                            onClick = {
                                hasManuallySelectedMode = true
                                modeName = MenuAnalyzeMode.SOLO.name
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    PorcelainCard {
                        if (selectedMode == MenuAnalyzeMode.SESSION && activeSession != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeSession!!.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = buildString {
                                            append(activeSession!!.city)
                                            sessionGuestCount?.let { append(" · $it 人") }
                                        },
                                        style = MaterialTheme.typography.bodySmall.tabularNums(),
                                        color = TextSecondary,
                                    )
                                }
                                if (isLoadingSession) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = BrandPrimary,
                                    )
                                } else if (sessionLoadError == null) {
                                    WarmPill(text = "自动带入忌口", tone = WarmPillTone.Brand)
                                }
                            }

                            if (!sessionLoadError.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = DangerBg,
                                    border = BorderStroke(1.dp, DangerFg.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            tint = DangerFg,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = sessionLoadError.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = DangerFg,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Surface(
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 36.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable(role = Role.Button) { sessionRetryKey++ },
                                            shape = RoundedCornerShape(8.dp),
                                            color = BgSurface,
                                        ) {
                                            Text(
                                                text = "重试",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = DangerFg,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            )
                                        }
                                    }
                                }
                            } else if (sessionAvoidTags.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    sessionAvoidTags.forEach { tag ->
                                        WarmPill(
                                            text = hardAvoidLabel(tag),
                                            tone = WarmPillTone.Danger,
                                        )
                                    }
                                }
                            } else if (!isLoadingSession) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "当前聚会暂无预设忌口，可在下方补充备注",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                )
                            }
                        } else {
                            // Standalone SOLO mode with optional 6 hard-avoid chip selector
                            Text(
                                text = "常见忌口（可选）",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                HardAvoidTag.entries.forEach { tag ->
                                    val selected = tag in soloAvoidTags
                                    GpChoiceChip(
                                        text = hardAvoidLabel(tag),
                                        selected = selected,
                                        onClick = {
                                            soloAvoidTags = if (selected) {
                                                soloAvoidTags - tag
                                            } else {
                                                soloAvoidTags + tag
                                            }
                                        },
                                        cornerRadius = 999.dp,
                                    )
                                }
                            }
                        }

                        // Shared custom dietary avoid notes (synced with Tab 2)
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "自定义忌口备注",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                            )
                            Text(
                                text = if (showCustomNoteInput) "收起" else "+ 添加备注",
                                style = MaterialTheme.typography.labelMedium,
                                color = BrandPrimary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) {
                                        showCustomNoteInput = !showCustomNoteInput
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "仅显示在服务员大字卡，AI 筛菜按上方 6 项标准忌口执行",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                        if (customAvoidNotes.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                customAvoidNotes.forEach { note ->
                                    GpChoiceChip(
                                        text = "$note ×",
                                        selected = true,
                                        selectedContainerColor = DangerBg,
                                        selectedBorderColor = DangerFg.copy(alpha = 0.5f),
                                        selectedContentColor = DangerFg,
                                        onClick = { customAvoidStore.removeNote(note) },
                                        minHeight = 36.dp,
                                        cornerRadius = 999.dp,
                                    )
                                }
                            }
                        }
                        if (showCustomNoteInput) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                GpInputField(
                                    value = customNoteInput,
                                    onValueChange = { customNoteInput = it },
                                    placeholder = "如：不吃香菜、花生过敏",
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { submitCustomNote() }),
                                    modifier = Modifier.weight(1f),
                                )
                                SecondaryActionButton(
                                    text = "添加",
                                    enabled = customNoteInput.isNotBlank(),
                                    leadingIcon = Icons.Rounded.Add,
                                    onClick = ::submitCustomNote,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (menuPreviewBitmap != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Image(
                                    bitmap = menuPreviewBitmap!!,
                                    contentDescription = "已选菜单预览",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isAnalyzing) "正在识别菜单…" else "已载入 1 张菜单",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                    )
                                    Text(
                                        text = "照片仅用于本次识别，不会保存",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMuted,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PrimaryActionButton(
                                text = when {
                                    isAnalyzing -> "识别中…"
                                    analysisResult != null -> "重拍识别"
                                    else -> "拍照识别"
                                },
                                enabled = !isAnalyzing,
                                leadingIcon = Icons.Rounded.CameraAlt,
                                onClick = ::launchCameraCapture,
                                modifier = Modifier.weight(1f),
                            )
                            SecondaryActionButton(
                                text = "从相册选图",
                                enabled = !isAnalyzing,
                                leadingIcon = Icons.Rounded.PhotoLibrary,
                                onClick = {
                                    menuPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (isAnalyzing) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = BrandPrimary,
                                )
                                Text(
                                    text = "正在逐道核对菜品与忌口…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }
            }

            // Inline error with retry
            if (!analyzeError.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = DangerBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = DangerFg,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = analyzeError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = DangerFg,
                                modifier = Modifier.weight(1f),
                            )
                            val retryBytes = lastMenuBytes
                            if (retryBytes != null) {
                                Surface(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 40.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button) { runMenuAnalysis(retryBytes) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = BgSurface,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            tint = DangerFg,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = "重试",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = DangerFg,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Honest partial read / fallback banner + 3-bucket filter + dish cards
            val result = analysisResult
            if (result != null) {
                if (result.degradations.isNotEmpty()) {
                    item {
                        WarmPill(
                            text = "部分菜品未能完整看清，价格与辣度建议下单时核实",
                            tone = WarmPillTone.Warn,
                        )
                    }
                }

                val avoidDishes = result.dishes.filter { it.bucket == MenuBucket.AVOID }
                val adjustDishes = result.dishes.filter { it.bucket == MenuBucket.ADJUST }
                val safeDishes = result.dishes.filter { it.bucket == MenuBucket.SAFE }

                item {
                    BucketFilterBar(
                        selected = selectedBucket,
                        avoidCount = avoidDishes.size,
                        adjustCount = adjustDishes.size,
                        safeCount = safeDishes.size,
                        onSelect = { selectedBucket = it },
                    )
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = WarnBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = WarnFg,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "识别结果仅供参考，重度食物过敏请务必当面与店员确认",
                                style = MaterialTheme.typography.bodySmall,
                                color = WarnFg,
                            )
                        }
                    }
                }

                val displayedDishes = when (selectedBucket) {
                    MenuBucket.AVOID -> avoidDishes
                    MenuBucket.ADJUST -> adjustDishes
                    MenuBucket.SAFE -> safeDishes
                }

                if (displayedDishes.isEmpty()) {
                    item {
                        PorcelainCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestaurantMenu,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "这一栏暂无菜品",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                } else {
                    items(displayedDishes) { dish ->
                        MenuDishCard(dish = dish)
                    }
                }
            }
        }

        // Sticky bottom CTA with soft canvas gradient fade
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to BgCanvas.copy(alpha = 0f),
                        0.32f to BgCanvas,
                        1f to BgCanvas,
                    ),
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PrimaryActionButton(
                text = "全屏大字 · 服务员忌口卡",
                leadingIcon = Icons.Rounded.Visibility,
                enabled = effectiveWaiterCard != null,
                onClick = { showWaiterCard = true },
                modifier = Modifier.fillMaxWidth(),
            )
            if (effectiveWaiterCard == null) {
                Text(
                    text = "先选择或添加忌口，或拍菜单后即可生成大字卡",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (showWaiterCard && effectiveWaiterCard != null) {
        WaiterDietaryCardDialog(
            card = effectiveWaiterCard,
            onDismiss = { showWaiterCard = false },
        )
    }
}

@Composable
private fun MenuModeToggle(
    selectedMode: MenuAnalyzeMode,
    sessionLabel: String,
    onSelectMode: (MenuAnalyzeMode) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GpChoiceChip(
            text = sessionLabel,
            selected = selectedMode == MenuAnalyzeMode.SESSION,
            onClick = { onSelectMode(MenuAnalyzeMode.SESSION) },
            minHeight = 36.dp,
            cornerRadius = 999.dp,
        )
        GpChoiceChip(
            text = "单人点菜",
            selected = selectedMode == MenuAnalyzeMode.SOLO,
            onClick = { onSelectMode(MenuAnalyzeMode.SOLO) },
            minHeight = 36.dp,
            cornerRadius = 999.dp,
        )
    }
}

@Composable
private fun BucketFilterBar(
    selected: MenuBucket,
    avoidCount: Int,
    adjustCount: Int,
    safeCount: Int,
    onSelect: (MenuBucket) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BucketTabChip(
            label = "忌口避雷",
            count = avoidCount,
            selected = selected == MenuBucket.AVOID,
            activeBg = DangerBg,
            activeFg = DangerFg,
            onClick = { onSelect(MenuBucket.AVOID) },
            modifier = Modifier.weight(1f),
        )
        BucketTabChip(
            label = "提醒微调",
            count = adjustCount,
            selected = selected == MenuBucket.ADJUST,
            activeBg = WarnBg,
            activeFg = WarnFg,
            onClick = { onSelect(MenuBucket.ADJUST) },
            modifier = Modifier.weight(1f),
        )
        BucketTabChip(
            label = "放心推荐",
            count = safeCount,
            selected = selected == MenuBucket.SAFE,
            activeBg = SafeBg,
            activeFg = SafeFg,
            onClick = { onSelect(MenuBucket.SAFE) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BucketTabChip(
    label: String,
    count: Int,
    selected: Boolean,
    activeBg: Color,
    activeFg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Tab, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) activeBg else BgSurface,
        border = if (selected) BorderStroke(1.5.dp, activeFg) else null,
        shadowElevation = if (selected) 0.dp else 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) activeFg else TextPrimary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = "$count 道",
                style = MaterialTheme.typography.labelMedium.tabularNums(),
                color = if (selected) activeFg else TextMuted,
            )
        }
    }
}

@Composable
private fun MenuDishCard(dish: MenuDishItem) {
    val (accentIcon, accentColor, noteBg) = when (dish.bucket) {
        MenuBucket.AVOID -> Triple(Icons.Rounded.Block, DangerFg, DangerBg)
        MenuBucket.ADJUST -> Triple(Icons.Rounded.Tune, WarnFg, WarnBg)
        MenuBucket.SAFE -> Triple(Icons.Rounded.CheckCircle, SafeFg, SafeBg)
    }
    val trimmedPrice = dish.priceDisplay.trim()
    val isPendingVerify = trimmedPrice.contains("待核实")
    val validPrice = trimmedPrice.takeIf {
        dish.priceYuan != null &&
            it.isNotBlank() &&
            !isPendingVerify &&
            !it.contains("待定") &&
            !it.contains("未知")
    }

    PorcelainCard(
        contentPadding = PaddingValues(14.dp),
    ) {
        // Row 1: Dish name + real price or honest "待核实" badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = accentIcon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = dish.dishName,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (validPrice != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = BrandTint,
                ) {
                    Text(
                        text = validPrice,
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        color = BrandPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            } else if (isPendingVerify) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = BgSubtle,
                ) {
                    Text(
                        text = trimmedPrice,
                        style = MaterialTheme.typography.labelMedium.tabularNums(),
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }

        // Foreign dish translation line (when present)
        if (!dish.translatedName.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "译：${dish.translatedName}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Row 2: Concise reason
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = dish.reason,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        // Optional waiter instruction note
        if (!dish.waiterInstruction.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(noteBg, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "提醒：${dish.waiterInstruction}",
                    style = MaterialTheme.typography.bodySmall,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Full-screen high-contrast Obsidian Waiter Dietary Card:
 * Locked to `#111111` background, `#FFFFFF` large `32.sp` bold dietary text,
 * `#EF4444` alert borders on `#2A1215` cards, auto-boosting screen brightness
 * to `0.9f` on open and strictly restoring original brightness in `onDispose`.
 */
@Composable
private fun WaiterDietaryCardDialog(
    card: WaiterCardSummary,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    DisposableEffect(Unit) {
        val activityWindow = context.findActivity()?.window
        val originalActivityBrightness = activityWindow?.attributes?.screenBrightness

        activityWindow?.let { w ->
            val attrs = w.attributes
            attrs.screenBrightness = 0.9f
            w.attributes = attrs
        }

        onDispose {
            activityWindow?.let { w ->
                if (originalActivityBrightness != null) {
                    val attrs = w.attributes
                    attrs.screenBrightness = originalActivityBrightness
                    w.attributes = attrs
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogView = LocalView.current
        DisposableEffect(dialogView) {
            val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
            val originalDialogBrightness = dialogWindow?.attributes?.screenBrightness
            dialogWindow?.let { w ->
                val attrs = w.attributes
                attrs.screenBrightness = 0.9f
                w.attributes = attrs
            }
            onDispose {
                dialogWindow?.let { w ->
                    if (originalDialogBrightness != null) {
                        val attrs = w.attributes
                        attrs.screenBrightness = originalDialogBrightness
                        w.attributes = attrs
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(WaiterBg)
                .padding(horizontal = 24.dp, vertical = 28.dp),
        ) {
            // Top bar: guest count + close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = WaiterAlertBg,
                    border = BorderStroke(1.5.dp, WaiterAlert),
                ) {
                    Text(
                        text = "${card.guestCount} 人用餐",
                        style = MaterialTheme.typography.titleMedium.tabularNums(),
                        color = WaiterFg,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color(0xFF262626), RoundedCornerShape(999.dp)),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭服务员忌口卡",
                        tint = WaiterFg,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = card.headline.ifBlank { "请特别注意忌口" },
                    fontSize = 32.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = WaiterFg,
                )

                // Hard avoid alert cards (#2A1215 fill + #EF4444 border)
                if (card.hardAvoidLabels.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        card.hardAvoidLabels.forEach { label ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = WaiterAlertBg,
                                border = BorderStroke(2.dp, WaiterAlert),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Block,
                                        contentDescription = null,
                                        tint = WaiterAlert,
                                        modifier = Modifier.size(30.dp),
                                    )
                                    Text(
                                        text = label,
                                        fontSize = 32.sp,
                                        lineHeight = 38.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = WaiterFg,
                                    )
                                }
                            }
                        }
                    }
                }

                // Dishes to avoid
                if (card.avoidDishNames.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = WaiterAlertBg,
                        border = BorderStroke(1.5.dp, WaiterAlert),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "请避开以下菜品",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = WaiterAlert,
                            )
                            Text(
                                text = card.avoidDishNames.joinToString("、"),
                                fontSize = 24.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Bold,
                                color = WaiterFg,
                            )
                        }
                    }
                }

                // Kitchen adjustment instructions
                if (card.adjustNotes.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF1F1F1F),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "请后厨协助调整",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFCD34D),
                            )
                            card.adjustNotes.forEach { note ->
                                Text(
                                    text = "• $note",
                                    fontSize = 22.sp,
                                    lineHeight = 30.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WaiterFg,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "以上识别仅供参考，重度过敏请务必向后厨人工复核",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFD4D4D8),
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Prominent close & restore brightness button
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onDismiss),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF262626),
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "关闭并返回",
                        style = MaterialTheme.typography.titleMedium,
                        color = WaiterFg,
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
