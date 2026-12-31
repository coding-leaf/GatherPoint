package com.gatherpoint.mvp.feature.party

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBackIosNew
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.imageLoader
import coil.request.ImageRequest
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.MarkerOptions
import com.gatherpoint.mvp.core.database.ConfirmedPlanSnapshotEntity
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.network.AfterPartyCandidate
import com.gatherpoint.mvp.core.network.AfterPartyRequest
import com.gatherpoint.mvp.core.network.CheckinItem
import com.gatherpoint.mvp.core.network.CheckinStatus
import com.gatherpoint.mvp.core.network.CheckinUpsertRequest
import com.gatherpoint.mvp.core.network.GatherPointJson
import com.gatherpoint.mvp.core.network.IndoorFlag
import com.gatherpoint.mvp.core.network.PlansResultBundle
import com.gatherpoint.mvp.core.network.PublicMemberCommute
import com.gatherpoint.mvp.core.network.PublicPoiCard
import com.gatherpoint.mvp.core.network.SessionDetailResponse
import com.gatherpoint.mvp.core.network.SessionStatus
import com.gatherpoint.mvp.core.network.UpdateSessionRequest
import com.gatherpoint.mvp.core.ui.BgCanvas
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.GpMemberTag
import com.gatherpoint.mvp.core.ui.HeroActionButton
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.RadiusCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusDialog
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.ReceiptBarcode
import com.gatherpoint.mvp.core.ui.ReceiptCard
import com.gatherpoint.mvp.core.ui.ReceiptDashedDivider
import com.gatherpoint.mvp.core.ui.ReceiptLedgerBox
import com.gatherpoint.mvp.core.ui.ReceiptLedgerRow
import com.gatherpoint.mvp.core.ui.ReceiptStampBadge
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.computeReceiptBarcodeBars
import com.gatherpoint.mvp.core.ui.computeSawtoothCount
import com.gatherpoint.mvp.core.ui.computeSawtoothVertices
import com.gatherpoint.mvp.core.ui.monoTabularNums
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.core.widget.refreshGatherPointWidgets
import com.gatherpoint.mvp.core.work.computeStaggeredDeparturePlan
import com.gatherpoint.mvp.core.work.resolveEscortCheckinNickname
import com.gatherpoint.mvp.core.work.scheduleEscortReminder
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID

private data class EscortDisplayData(
    val sessionId: String,
    val shareCode: String,
    val title: String,
    val city: String,
    val targetTime: String,
    val hubName: String,
    val weatherSummary: String?,
    val weatherIsRainy: Boolean,
    val diningName: String,
    val diningAddress: String,
    val diningCostDisplay: String,
    val diningOpenTimeDisplay: String,
    val diningLat: Double,
    val diningLng: Double,
    val hasDiningCoords: Boolean,
    val diningNavUri: String?,
    val diningPhotoUrl: String?,
    val afterName: String?,
    val afterAddress: String?,
    val afterCostDisplay: String?,
    val afterLat: Double?,
    val afterLng: Double?,
    val sameMallComplex: Boolean,
    val totalCostDisplay: String,
    val memberLines: List<String>,
    val isCompleted: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PartyEscortStage(
    container: AppContainer,
    isTabActive: Boolean = true,
    localSession: LocalSessionEntity,
    sessionDetail: SessionDetailResponse?,
    confirmedSnapshot: ConfirmedPlanSnapshotEntity?,
    plansBundle: PlansResultBundle?,
    merchantPreferences: List<MerchantPreferenceEntity>,
    onBackToPlans: (() -> Unit)?,
    onCheckinsUpdated: (List<CheckinItem>) -> Unit,
    onNavigateToMenuScanner: () -> Unit,
    onNavigateToFootprint: () -> Unit,
    onSessionCompleted: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val display = remember(localSession, sessionDetail, confirmedSnapshot, plansBundle) {
        buildEscortDisplayData(localSession, sessionDetail, confirmedSnapshot, plansBundle)
    }

    val snapshotCommutes = remember(confirmedSnapshot?.memberCommutesJson) {
        runCatching {
            val raw = confirmedSnapshot?.memberCommutesJson.orEmpty()
            if (raw.isBlank()) {
                emptyList()
            } else {
                GatherPointJson.decodeFromString<List<PublicMemberCommute>>(raw)
            }
        }.getOrDefault(emptyList())
    }

    val memberIdentityCandidates = remember(sessionDetail?.participants, snapshotCommutes) {
        val fromParticipants = sessionDetail?.participants.orEmpty()
            .map { it.nickname.trim() }
            .filter { it.isNotEmpty() }
        val fromCommutes = snapshotCommutes
            .map { it.nickname.trim() }
            .filter { it.isNotEmpty() }
        (fromParticipants + fromCommutes).distinct()
    }

    var myNickname by rememberSaveable(localSession.sessionId) {
        mutableStateOf(resolveEscortCheckinNickname(localSession.myNickname))
    }
    LaunchedEffect(localSession.sessionId, localSession.myNickname) {
        val persisted = localSession.myNickname?.trim()?.takeIf { it.isNotEmpty() }
        if (persisted != null && persisted != myNickname) {
            myNickname = persisted
        }
    }

    val staggeredPlan = remember(display.targetTime, snapshotCommutes, myNickname, display.title, display.diningName) {
        computeStaggeredDeparturePlan(
            targetTimeIso = display.targetTime,
            commutes = snapshotCommutes,
            myNickname = myNickname,
            title = display.title,
            diningName = display.diningName,
        )
    }
    var selectedCheckin by remember { mutableStateOf(CheckinStatus.NOT_STARTED) }
    var seatNote by remember { mutableStateOf("") }
    var isSavingCheckin by remember { mutableStateOf(false) }

    LaunchedEffect(sessionDetail?.checkins, myNickname) {
        val synced = resolveSyncedCheckinStatus(
            checkins = sessionDetail?.checkins.orEmpty(),
            preferredNickname = myNickname,
            fallback = selectedCheckin,
        )
        if (synced != selectedCheckin) {
            selectedCheckin = synced
        }
    }

    var isRenderingPoster by remember { mutableStateOf(false) }
    var showPushDialog by remember { mutableStateOf(false) }
    var showAfterPartySheet by remember { mutableStateOf(false) }
    var showCompleteDialog by remember { mutableStateOf(false) }
    var isCompleting by remember { mutableStateOf(false) }
    var reminderStatusText by rememberSaveable(display.sessionId) { mutableStateOf<String?>(null) }

    val triggerScheduleReminder: () -> Unit = {
        val timeShort = NativeHelpers.formatIsoTimeShort(display.targetTime)
        val title = listOf(timeShort, display.diningName).filter { it.isNotBlank() }.joinToString(" ")
        val subtitle = buildString {
            append(display.weatherSummary?.take(24) ?: "记得提前出发")
            if (seatNote.isNotBlank()) append("｜桌号：${seatNote.trim()}")
        }
        val schedule = scheduleEscortReminder(
            context = context,
            sessionId = display.sessionId,
            title = title,
            subtitle = subtitle,
            navUri = display.diningNavUri,
            targetTimeIso = display.targetTime,
            leadMinutes = staggeredPlan?.mySuggestedLeadMinutes ?: 35L,
        )
        if (schedule.fireImmediately) {
            val posted = NativeHelpers.showEscortReminderNotification(
                context = context,
                title = title,
                subtitle = subtitle,
                navUri = display.diningNavUri,
                sessionId = display.sessionId,
            )
            if (posted) {
                reminderStatusText = "已发送出发提醒"
                Toast.makeText(context, "已在通知栏发送赴约提醒", Toast.LENGTH_SHORT).show()
            } else {
                reminderStatusText = null
                Toast.makeText(context, "通知发送失败，请检查系统通知权限", Toast.LENGTH_SHORT).show()
            }
        } else {
            reminderStatusText = "已预约参考提醒：${schedule.scheduledLabel}（准点建议同步加入日历）"
            Toast.makeText(
                context,
                "已预约参考出发提醒（${schedule.scheduledLabel}），准点建议加入日历",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            triggerScheduleReminder()
        } else {
            Toast.makeText(context, "未开启通知权限，无法发送出发提醒", Toast.LENGTH_SHORT).show()
        }
    }

    val countdownText = remember(display.targetTime, display.isCompleted) {
        if (display.isCompleted) "聚会已结束" else formatCountdownLabel(display.targetTime)
    }

    val checkins = sessionDetail?.checkins.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Optional return to plans link
        if (onBackToPlans != null) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(RadiusControl))
                    .clickable(onClick = onBackToPlans)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Outlined.ArrowBackIosNew, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                Text("查看方案对比", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            }
        }

        // Signature thermal-receipt escort ticket card
        val orderNo = remember(display.shareCode, display.sessionId) {
            formatPosterOrderNo(display.shareCode, display.sessionId)
        }
        val barcodeSeed = remember(display.shareCode, display.sessionId) {
            resolvePosterBarcodeSeed(display.shareCode, display.sessionId)
        }
        val ext = GatherPointThemeTokens.extendedColors
        val hasCost = display.diningCostDisplay.isNotBlank() && !display.diningCostDisplay.contains("待定")
        val hasOpenTime = display.diningOpenTimeDisplay.isNotBlank() && !display.diningOpenTimeDisplay.contains("致电确认")
        val formattedTargetTime = remember(display.targetTime) {
            NativeHelpers.formatIsoTimeShort(display.targetTime)
        }

        ReceiptCard(
            showTopTeeth = true,
            showBottomTeeth = true,
            tearLabel = "凭单集合",
            stubContent = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EscortVenuePreviewMap(
                        isTabActive = isTabActive,
                        diningName = display.diningName,
                        diningLat = if (display.hasDiningCoords) display.diningLat else null,
                        diningLng = if (display.hasDiningCoords) display.diningLng else null,
                        afterName = display.afterName,
                        afterLat = display.afterLat,
                        afterLng = display.afterLng,
                        onQuickNavigate = {
                            NativeHelpers.openAmapNavigation(
                                context = context,
                                navUri = display.diningNavUri,
                                name = display.diningName,
                                lat = display.diningLat,
                                lng = display.diningLng,
                            )
                        },
                    )

                    HeroActionButton(
                        text = "一键高德导航",
                        leadingIcon = Icons.Outlined.Navigation,
                        onClick = {
                            NativeHelpers.openAmapNavigation(
                                context = context,
                                navUri = display.diningNavUri,
                                name = display.diningName,
                                lat = display.diningLat,
                                lng = display.diningLng,
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    ReceiptBarcode(
                        seed = barcodeSeed,
                        caption = orderNo,
                        barHeight = 26.dp,
                    )
                }
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "聚点 · 聚会确认单",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = orderNo,
                        style = MaterialTheme.typography.labelSmall.monoTabularNums(),
                        color = TextMuted,
                        maxLines = 1,
                    )
                }

                ReceiptDashedDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = display.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            WarmPill(
                                text = countdownText,
                                tone = if (display.isCompleted) WarmPillTone.Subtle else WarmPillTone.Brand,
                            )
                            if (display.sameMallComplex) {
                                WarmPill(
                                    text = "同栋不用淋雨",
                                    tone = WarmPillTone.Safe,
                                    leadingIcon = Icons.Outlined.Umbrella,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    ReceiptStampBadge(
                        text = if (display.isCompleted) "已结束" else "已定局",
                        tint = if (display.isCompleted) TextMuted else ext.safeFg,
                        rotationDegrees = -6f,
                    )
                }

                ReceiptLedgerBox {
                    ReceiptLedgerRow(
                        label = "正餐地点",
                        value = display.diningName,
                    )
                    ReceiptLedgerRow(
                        label = "详细地址",
                        value = display.diningAddress.ifBlank { "${display.city} · ${display.hubName}" },
                        showTopDivider = true,
                    )
                    ReceiptLedgerRow(
                        label = "约定时间",
                        value = formattedTargetTime,
                        isMonoValue = formattedTargetTime.none { it in '\u4e00'..'\u9fff' },
                        showTopDivider = true,
                    )
                    if (hasCost) {
                        ReceiptLedgerRow(
                            label = "人均参考",
                            value = display.diningCostDisplay,
                            isMonoValue = display.diningCostDisplay.none { it in '\u4e00'..'\u9fff' },
                            showTopDivider = true,
                        )
                    }
                    if (hasOpenTime) {
                        ReceiptLedgerRow(
                            label = "营业时间",
                            value = display.diningOpenTimeDisplay,
                            isMonoValue = display.diningOpenTimeDisplay.none { it in '\u4e00'..'\u9fff' },
                            showTopDivider = true,
                        )
                    }
                    if (!display.afterName.isNullOrBlank()) {
                        val afterValue = listOfNotNull(
                            display.afterName,
                            display.afterCostDisplay?.takeIf { it.isNotBlank() && !it.contains("待定") },
                        ).joinToString(" · ")
                        ReceiptLedgerRow(
                            label = "饭后续摊",
                            value = afterValue,
                            showTopDivider = true,
                        )
                    }
                    if (!display.weatherSummary.isNullOrBlank()) {
                        ReceiptLedgerRow(
                            label = "天气提示",
                            value = display.weatherSummary,
                            valueColor = if (display.weatherIsRainy) ext.warnFg else ext.safeFg,
                            showTopDivider = true,
                        )
                    }
                }
            }
        }

        // Mid card: 4-state light check-in toggles + 40-char table/seat note
        PorcelainCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("我的状态与桌号", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CheckinStatus.entries.forEach { state ->
                        val selected = selectedCheckin == state
                        Surface(
                            shape = RoundedCornerShape(RadiusControl),
                            color = if (selected) InkPrimary else BgCanvas,
                            border = BorderStroke(1.dp, if (selected) InkPrimary else BorderHairline),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp)
                                .clip(RoundedCornerShape(RadiusControl))
                                .clickable { selectedCheckin = state },
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = checkinLabel(state),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color.White else TextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                if (memberIdentityCandidates.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "点选本机对应的成员身份（用于通知栏快捷签到）",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            memberIdentityCandidates.forEach { candidate ->
                                GpChoiceChip(
                                    text = candidate,
                                    selected = myNickname.trim() == candidate,
                                    onClick = {
                                        myNickname = candidate
                                        scope.launch(Dispatchers.IO) {
                                            container.dao.updateLocalSessionMyNickname(
                                                sessionId = display.sessionId,
                                                myNickname = candidate,
                                                updatedAt = OffsetDateTime.now().toString(),
                                            )
                                            refreshGatherPointWidgets(context)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GpInputField(
                        value = myNickname,
                        onValueChange = { myNickname = it.take(16) },
                        label = "昵称",
                        placeholder = "团长",
                        singleLine = true,
                        showClearButton = false,
                        modifier = Modifier.weight(0.85f),
                    )
                    GpInputField(
                        value = seatNote,
                        onValueChange = { seatNote = it.take(40) },
                        label = "桌号备注（选填）",
                        placeholder = "如：4楼A18靠窗",
                        singleLine = true,
                        modifier = Modifier.weight(1.65f),
                    )
                }

                SecondaryActionButton(
                    text = if (isSavingCheckin) "更新中…" else "更新我的状态",
                    enabled = !isSavingCheckin,
                    onClick = {
                        val name = resolveEscortCheckinNickname(myNickname)
                        scope.launch {
                            isSavingCheckin = true
                            try {
                                withContext(Dispatchers.IO) {
                                    container.dao.updateLocalSessionMyNickname(
                                        sessionId = display.sessionId,
                                        myNickname = name,
                                        updatedAt = OffsetDateTime.now().toString(),
                                    )
                                    refreshGatherPointWidgets(context)
                                }
                                val res = container.api.upsertSessionCheckin(
                                    shareCode = display.shareCode,
                                    idempotencyKey = UUID.randomUUID().toString(),
                                    request = CheckinUpsertRequest(
                                        nickname = name,
                                        status = selectedCheckin,
                                        seatNote = seatNote.trim().ifBlank { null },
                                    ),
                                )
                                onCheckinsUpdated(res.checkins)
                                Toast.makeText(context, "状态已同步", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, readablePartyError(e, "当前离线，状态暂未同步"), Toast.LENGTH_SHORT).show()
                            } finally {
                                isSavingCheckin = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (checkins.isNotEmpty()) {
                    ReceiptDashedDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        checkins.forEach { item ->
                            val isSelf = item.nickname.trim() == myNickname.trim()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    GpMemberTag(
                                        text = item.nickname,
                                        isSelf = isSelf,
                                    )
                                    if (!item.seatNote.isNullOrBlank()) {
                                        Text(
                                            text = item.seatNote,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                                WarmPill(
                                    text = checkinLabel(item.status),
                                    tone = when (item.status) {
                                        CheckinStatus.ARRIVED -> WarmPillTone.Safe
                                        CheckinStatus.ARRIVING_SOON -> WarmPillTone.Warn
                                        CheckinStatus.ON_THE_WAY -> WarmPillTone.Brand
                                        CheckinStatus.NOT_STARTED -> WarmPillTone.Subtle
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (staggeredPlan != null && staggeredPlan.items.isNotEmpty()) {
            StaggeredDepartureCard(plan = staggeredPlan)
        }

        // 3-column icon-top toolbar: never crowds on narrow screens
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EscortQuickActionTile(
                label = if (isRenderingPoster) "生成中…" else "聚会海报",
                icon = Icons.Outlined.Image,
                enabled = !isRenderingPoster,
                onClick = {
                    scope.launch {
                        isRenderingPoster = true
                        try {
                            val posterFile = generateAndSavePoster(context, display, seatNote)
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                posterFile,
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "image/png"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "分享聚会海报"))
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Exception) {
                            Toast.makeText(context, "海报生成失败，请稍后重试", Toast.LENGTH_SHORT).show()
                        } finally {
                            isRenderingPoster = false
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            )
            EscortQuickActionTile(
                label = "加入日历",
                icon = Icons.Outlined.CalendarMonth,
                onClick = {
                    val millis = parseEpochMillisOrNow(display.targetTime)
                    NativeHelpers.openAddToCalendarIntent(
                        context = context,
                        title = "${display.title} · ${display.diningName}",
                        location = display.diningAddress.ifBlank { display.hubName },
                        startEpochMillis = millis,
                    )
                },
                modifier = Modifier.weight(1f),
            )
            EscortQuickActionTile(
                label = "发到群聊",
                icon = Icons.Outlined.Send,
                onClick = { showPushDialog = true },
                modifier = Modifier.weight(1f),
            )
        }

        // Optional departure reminder notification (WorkManager scheduling + runtime permission)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SecondaryActionButton(
                text = if (reminderStatusText != null) "重新预约出发提醒" else "开启出发提醒",
                leadingIcon = Icons.Outlined.NotificationsActive,
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!granted) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            return@SecondaryActionButton
                        }
                    }
                    triggerScheduleReminder()
                },
                modifier = Modifier.fillMaxWidth(),
            )
            reminderStatusText?.let { status ->
                WarmPill(
                    text = status,
                    tone = WarmPillTone.Safe,
                    leadingIcon = Icons.Outlined.NotificationsActive,
                )
            }
        }

        // Dual handoff cards: Menu Scanner & After-party 500m cached sheet
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PorcelainCard(
                modifier = Modifier.weight(1f),
                onClick = onNavigateToMenuScanner,
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.RestaurantMenu, contentDescription = null, tint = InkPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text("到店拍菜单", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("自动带入忌口", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = TextMuted)
                }
            }

            PorcelainCard(
                modifier = Modifier.weight(1f),
                onClick = { showAfterPartySheet = true },
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.SportsEsports, contentDescription = null, tint = GatherPointThemeTokens.extendedColors.safeFg)
                        Spacer(Modifier.height(6.dp))
                        Text("饭后加场去处", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text("500米内室内去处", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = TextMuted)
                }
            }
        }

        // Complete party & archive into Tab 4 Footprint
        if (!display.isCompleted) {
            PrimaryActionButton(
                text = if (isCompleting) "归档中…" else "结束聚会并归入足迹",
                leadingIcon = Icons.Outlined.CheckCircle,
                enabled = !isCompleting,
                onClick = { showCompleteDialog = true },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            SecondaryActionButton(
                text = "前往足迹查看回顾 ›",
                onClick = onNavigateToFootprint,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(16.dp))
    }

    // Group share / optional bot push dialog
    if (showPushDialog) {
        val summaryText = remember(display, seatNote) {
            buildConfirmedShareText(display, seatNote)
        }
        var botUrl by remember { mutableStateOf("") }
        var isSendingBot by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showPushDialog = false },
            containerColor = BgSurface,
            shape = RoundedCornerShape(RadiusDialog),
            title = { Text("发方案到群聊", style = MaterialTheme.typography.titleLarge, color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        color = BgCanvas,
                        shape = RoundedCornerShape(RadiusControl),
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = summaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    GpInputField(
                        value = botUrl,
                        onValueChange = { botUrl = it },
                        label = "群机器人链接（选填）",
                        placeholder = "https://...",
                        singleLine = true,
                    )
                    if (botUrl.trim().startsWith("http")) {
                        SecondaryActionButton(
                            text = if (isSendingBot) "发送中…" else "推给群机器人",
                            enabled = !isSendingBot,
                            onClick = {
                                scope.launch {
                                    isSendingBot = true
                                    try {
                                        val ok = postGroupBotMessage(container, botUrl.trim(), summaryText)
                                        Toast.makeText(
                                            context,
                                            if (ok) "已推送到群机器人" else "推送失败，请检查链接",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                        if (ok) showPushDialog = false
                                    } finally {
                                        isSendingBot = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                PrimaryActionButton(
                    text = "分享文字",
                    onClick = {
                        NativeHelpers.sharePlainText(context, summaryText, "分享方案到微信群")
                        showPushDialog = false
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { showPushDialog = false }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                    Text("关闭", color = TextSecondary)
                }
            },
        )
    }

    // After-party 500m cached bottom sheet
    if (showAfterPartySheet) {
        AfterPartyBottomSheet(
            container = container,
            sessionId = localSession.sessionId,
            organizerToken = localSession.organizerToken,
            weatherIsRainy = display.weatherIsRainy,
            merchantPreferences = merchantPreferences,
            onDismiss = { showAfterPartySheet = false },
        )
    }

    // Confirm completion & archive dialog
    if (showCompleteDialog) {
        AlertDialog(
            onDismissRequest = { showCompleteDialog = false },
            containerColor = BgSurface,
            shape = RoundedCornerShape(RadiusDialog),
            title = { Text("结束聚会并归入足迹？", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "结束后本次聚会将自动归档到「足迹」，你可以在那边补充合照、实际花销和点评。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            },
            confirmButton = {
                PrimaryActionButton(
                    text = "确认结束",
                    onClick = {
                        showCompleteDialog = false
                        scope.launch {
                            isCompleting = true
                            try {
                                runCatching {
                                    container.api.updateSession(
                                        sessionId = localSession.sessionId,
                                        organizerToken = localSession.organizerToken,
                                        request = UpdateSessionRequest(status = SessionStatus.COMPLETED.name),
                                    )
                                }
                                withContext(Dispatchers.IO) {
                                    container.dao.updateLocalSessionStatus(
                                        sessionId = localSession.sessionId,
                                        status = SessionStatus.COMPLETED.name,
                                        updatedAt = OffsetDateTime.now().toString(),
                                    )
                                }
                                container.autoArchiveCompletedSessions()
                                refreshGatherPointWidgets(context)
                                onSessionCompleted()
                                Toast.makeText(context, "已归入足迹", Toast.LENGTH_SHORT).show()
                                onNavigateToFootprint()
                            } finally {
                                isCompleting = false
                            }
                        }
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { showCompleteDialog = false }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                    Text("再等等", color = TextSecondary)
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AfterPartyBottomSheet(
    container: AppContainer,
    sessionId: String,
    organizerToken: String,
    weatherIsRainy: Boolean,
    merchantPreferences: List<MerchantPreferenceEntity>,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var candidates by remember { mutableStateOf<List<AfterPartyCandidate>>(emptyList()) }
    var anchorName by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    androidx.compose.runtime.LaunchedEffect(sessionId) {
        isLoading = true
        errorMsg = null
        try {
            val whitelist = merchantPreferences.filter { it.verdict == "WHITELIST" }.map { it.poiId }
            val blacklist = merchantPreferences.filter { it.verdict == "BLACKLIST" }.map { it.poiId }.toSet()
            val res = container.api.getAfterPartySuggestions(
                sessionId = sessionId,
                organizerToken = organizerToken,
                request = AfterPartyRequest(whitelist, blacklist.toList()),
            )
            anchorName = res.anchorDiningName
            // Apply client blacklist & rainy indoor priority filter
            val filtered = res.candidates.filter { it.poi.poiId !in blacklist }
            candidates = if (weatherIsRainy) {
                filtered.sortedByDescending {
                    (if (it.sameMallComplex) 10 else 0) +
                        (if (it.poi.indoorFlag == IndoorFlag.INDOOR || it.poi.indoorFlag == IndoorFlag.MALL_COMPLEX) 5 else 0)
                }
            } else {
                filtered
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            errorMsg = readablePartyError(e, "暂时拉取不到附近的饭后去处")
        } finally {
            isLoading = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgSurface,
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (anchorName.isNotBlank()) "「$anchorName」500米内去处" else "附近 500 米饭后去处",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
            if (weatherIsRainy) {
                WarmPill("已优先展示室内避雨去处", tone = WarmPillTone.Safe, leadingIcon = Icons.Outlined.Umbrella)
            }
            when {
                isLoading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BrandPrimary)
                }
                !errorMsg.isNullOrBlank() -> WarmPill(errorMsg!!, tone = WarmPillTone.Warn)
                candidates.isEmpty() -> Text("附近暂时没有合适的备选去处", color = TextSecondary)
                else -> {
                    candidates.forEach { cand ->
                        PorcelainCard(backgroundColor = BgCanvas) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PoiThumbnail56(cand.poi)
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(cand.poi.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (cand.sameMallComplex) {
                                            WarmPill("同栋不用淋雨", tone = WarmPillTone.Safe)
                                        }
                                        WarmPill(
                                            text = "步行约${(cand.walkSeconds / 60).coerceAtLeast(1)}分钟",
                                            tone = WarmPillTone.Subtle,
                                        )
                                    }
                                    val candMeta = listOf(
                                        cand.poi.costDisplay.takeIf { it.isNotBlank() && !it.contains("待定") },
                                        cand.poi.opentimeDisplay.takeIf { it.isNotBlank() && !it.contains("待定") && !it.contains("致电确认") },
                                    ).filterNotNull().joinToString(" · ")
                                    if (candMeta.isNotBlank()) {
                                        Text(
                                            text = candMeta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                SecondaryActionButton(
                                    text = "导航",
                                    onClick = {
                                        NativeHelpers.openAmapNavigation(
                                            context,
                                            cand.poi.amapNavUri,
                                            cand.poi.name,
                                            cand.poi.gcj02Lat,
                                            cand.poi.gcj02Lng,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun resolvePosterBarcodeSeed(shareCode: String, sessionId: String): String {
    val code = shareCode.trim()
    if (code.isNotEmpty()) return code
    val sid = sessionId.trim()
    if (sid.isNotEmpty()) return sid
    return "GP-PARTY"
}

internal fun formatPosterOrderNo(shareCode: String, sessionId: String): String {
    val seed = resolvePosterBarcodeSeed(shareCode, sessionId)
    val cleaned = seed.uppercase()
        .replace(Regex("[^A-Z0-9-]"), "")
        .trim('-')
        .ifEmpty { "GP-PARTY" }
        .take(8)
    return "NO.$cleaned"
}

internal fun computePosterCanvasHeight(
    hasAfterParty: Boolean,
    memberCount: Int,
    hasVenuePhoto: Boolean,
): Int {
    val baseHeight = 1108
    val photoHeight = if (hasVenuePhoto) 328 else 0
    val afterHeight = if (hasAfterParty) 140 else 0
    val membersHeight = memberCount.coerceAtLeast(1) * 48
    return baseHeight + photoHeight + afterHeight + membersHeight
}

private suspend fun generateAndSavePoster(
    context: Context,
    data: EscortDisplayData,
    seatNote: String,
): File {
    // Load venue photo offscreen with allowHardware(false) and 3s timeout; omitted cleanly on failure.
    val loadedPhoto: Bitmap? = data.diningPhotoUrl?.takeIf { it.isNotBlank() }?.let { url ->
        withTimeoutOrNull(3000L) {
            runCatching {
                val loader = context.imageLoader
                val req = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .size(960, 480)
                    .build()
                val result = loader.execute(req)
                (result.drawable as? BitmapDrawable)?.bitmap
            }.getOrNull()
        }
    }

    return withContext(Dispatchers.Default) {
        val width = 1080
        val hasAfter = !data.afterName.isNullOrBlank()
        val hasPhoto = loadedPhoto != null
        val height = computePosterCanvasHeight(
            hasAfterParty = hasAfter,
            memberCount = data.memberLines.size,
            hasVenuePhoto = hasPhoto,
        )
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Warm Hearth paper backdrop
        val canvasBgColor = 0xFFF6F4EF.toInt()
        val inkColor = 0xFF1C1917.toInt()
        val secondaryColor = 0xFF57534E.toInt()
        val mutedColor = 0xFF6B6560.toInt()
        val stoneColor = 0xFFD6CFC4.toInt()
        val safeColor = 0xFF146C4B.toInt()
        canvas.drawColor(canvasBgColor)

        val paperLeft = 48f
        val paperRight = width - 48f
        val paperWidth = paperRight - paperLeft
        val contentLeft = paperLeft + 48f
        val contentRight = paperRight - 48f
        val contentWidth = contentRight - contentLeft
        val outerTop = 56f
        val toothHeight = 16f
        val toothCount = computeSawtoothCount(paperWidth, 24f).coerceAtLeast(2)

        val paperBodyTop = outerTop + toothHeight
        val paperBodyBottom = height - 56f - toothHeight
        val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stoneColor
            style = Paint.Style.STROKE
            strokeWidth = 2f
            strokeJoin = Paint.Join.MITER
        }
        val dashedLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x551C1917
            style = Paint.Style.STROKE
            strokeWidth = 2f
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }

        // Paper body rectangle
        canvas.drawRect(paperLeft, paperBodyTop, paperRight, paperBodyBottom, paperPaint)

        // Sawtooth top & bottom edges using shared Slice 1 geometry helpers
        val topVertices = computeSawtoothVertices(paperWidth, toothHeight, toothCount, isTop = true)
        if (topVertices.isNotEmpty()) {
            val topFill = android.graphics.Path()
            val topStroke = android.graphics.Path()
            topVertices.forEachIndexed { idx, (vx, vy) ->
                val x = paperLeft + vx
                val y = outerTop + vy
                if (idx == 0) {
                    topFill.moveTo(x, y)
                    topStroke.moveTo(x, y)
                } else {
                    topFill.lineTo(x, y)
                    topStroke.lineTo(x, y)
                }
            }
            topFill.lineTo(paperRight, paperBodyTop + 1f)
            topFill.lineTo(paperLeft, paperBodyTop + 1f)
            topFill.close()
            canvas.drawPath(topFill, paperPaint)
            canvas.drawPath(topStroke, borderPaint)
        }

        val bottomVertices = computeSawtoothVertices(paperWidth, toothHeight, toothCount, isTop = false)
        if (bottomVertices.isNotEmpty()) {
            val bottomFill = android.graphics.Path()
            val bottomStroke = android.graphics.Path()
            bottomVertices.forEachIndexed { idx, (vx, vy) ->
                val x = paperLeft + vx
                val y = paperBodyBottom + vy
                if (idx == 0) {
                    bottomFill.moveTo(x, y)
                    bottomStroke.moveTo(x, y)
                } else {
                    bottomFill.lineTo(x, y)
                    bottomStroke.lineTo(x, y)
                }
            }
            bottomFill.lineTo(paperRight, paperBodyBottom - 1f)
            bottomFill.lineTo(paperLeft, paperBodyBottom - 1f)
            bottomFill.close()
            canvas.drawPath(bottomFill, paperPaint)
            canvas.drawPath(bottomStroke, borderPaint)
        }

        // Crisp left & right receipt side borders
        canvas.drawLine(paperLeft, paperBodyTop, paperLeft, paperBodyBottom, borderPaint)
        canvas.drawLine(paperRight, paperBodyTop, paperRight, paperBodyBottom, borderPaint)

        // Typography paints
        val mastheadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 26f
            letterSpacing = 0.08f
        }
        val orderNoText = formatPosterOrderNo(data.shareCode, data.sessionId)
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            typeface = Typeface.MONOSPACE
            textSize = 26f
            textAlign = Paint.Align.RIGHT
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 52f
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryColor
            textSize = 28f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryColor
            textSize = 26f
        }
        val valueBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 36f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 28f
        }
        val sectionTagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 26f
        }

        // Masthead
        var y = paperBodyTop + 36f
        canvas.drawText("聚点 · 聚会邀请单", contentLeft, y + 28f, mastheadPaint)
        canvas.drawText(orderNoText, contentRight, y + 28f, monoPaint)
        y += 44f
        y += 24f
        canvas.drawLine(contentLeft, y, contentRight, y, dashedLinePaint)
        y += 24f

        // Title + City/Time + tilted double-bordered rubber stamp
        val stampTint = if (data.isCompleted) mutedColor else safeColor
        val stampLabel = if (data.isCompleted) "已结束" else "已定局"
        canvas.drawText(data.title.take(14), contentLeft, y + 50f, titlePaint)
        canvas.drawText(
            "${data.city} · ${NativeHelpers.formatIsoTimeShort(data.targetTime)}",
            contentLeft,
            y + 98f,
            subtitlePaint,
        )

        canvas.save()
        canvas.translate(contentRight - 86f, y + 52f)
        canvas.rotate(-6f)
        val stampBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (stampTint and 0x00FFFFFF) or 0x16000000 }
        val stampOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampTint
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
        }
        val stampInner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (stampTint and 0x00FFFFFF) or 0xB0000000.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
        }
        val stampTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stampTint
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 28f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        val outerStampRect = RectF(-76f, -30f, 76f, 30f)
        val innerStampRect = RectF(-68f, -22f, 68f, 22f)
        canvas.drawRoundRect(outerStampRect, 6f, 6f, stampBg)
        canvas.drawRoundRect(outerStampRect, 6f, 6f, stampOuter)
        canvas.drawRoundRect(innerStampRect, 4f, 4f, stampInner)
        val stampFm = stampTextPaint.fontMetrics
        val stampBaseline = -(stampFm.ascent + stampFm.descent) * 0.5f
        canvas.drawText(stampLabel, 0f, stampBaseline, stampTextPaint)
        canvas.restore()

        y += 118f + 24f

        // Optional compact venue photo inset cropped crisply inside RadiusControl-style rounded rect
        if (loadedPhoto != null) {
            val photoRect = RectF(contentLeft, y, contentRight, y + 300f)
            val clipPath = android.graphics.Path().apply {
                addRoundRect(photoRect, 12f, 12f, android.graphics.Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clipPath)
            val scale = maxOf(
                photoRect.width() / loadedPhoto.width.toFloat(),
                photoRect.height() / loadedPhoto.height.toFloat(),
            )
            val dstW = loadedPhoto.width * scale
            val dstH = loadedPhoto.height * scale
            val dstLeft = photoRect.centerX() - dstW * 0.5f
            val dstTop = photoRect.centerY() - dstH * 0.5f
            canvas.drawBitmap(
                loadedPhoto,
                null,
                RectF(dstLeft, dstTop, dstLeft + dstW, dstTop + dstH),
                Paint(Paint.FILTER_BITMAP_FLAG),
            )
            canvas.restore()
            canvas.drawRoundRect(photoRect, 12f, 12f, borderPaint)
            y += 328f
        }

        // Dashed warm ledger box
        val memberCountSafe = data.memberLines.size.coerceAtLeast(1)
        val ledgerHeight = 354f + (if (hasAfter) 140f else 0f) + memberCountSafe * 48f
        val ledgerRect = RectF(contentLeft, y, contentRight, y + ledgerHeight)
        val ledgerFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = canvasBgColor }
        val ledgerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x551C1917
            style = Paint.Style.STROKE
            strokeWidth = 2f
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        canvas.drawRoundRect(ledgerRect, 12f, 12f, ledgerFill)
        canvas.drawRoundRect(ledgerRect, 12f, 12f, ledgerBorder)

        val lLeft = contentLeft + 30f
        val lRight = contentRight - 30f
        var ly = y + 28f

        canvas.drawText("正餐地点", lLeft, ly + 22f, labelPaint)
        canvas.drawText(data.diningName.take(18), lLeft, ly + 62f, valueBoldPaint)
        ly += 68f

        canvas.drawText(
            data.diningAddress.ifBlank { "${data.city} · ${data.hubName}" }.take(28),
            lLeft,
            ly + 36f,
            subtitlePaint,
        )
        ly += 54f

        val posterMeta = listOf(
            data.diningCostDisplay.takeIf { it.isNotBlank() && !it.contains("待定") },
            data.diningOpenTimeDisplay.takeIf { it.isNotBlank() && !it.contains("致电确认") },
        ).filterNotNull().joinToString(" · ")
        canvas.drawText(
            posterMeta.ifBlank { "商圈汇合 · 人均以现场为准" }.take(32),
            lLeft,
            ly + 36f,
            valuePaint,
        )
        val noteLine = when {
            seatNote.isNotBlank() -> "座位备注：${seatNote.trim().take(24)}"
            data.sameMallComplex -> "同栋直达，不用淋雨"
            else -> "记得按时出发，祝聚餐愉快"
        }
        canvas.drawText(
            noteLine,
            lLeft,
            ly + 82f,
            if (seatNote.isNotBlank()) sectionTagPaint else subtitlePaint,
        )
        ly += 104f

        if (hasAfter) {
            ly += 12f
            canvas.drawLine(lLeft, ly, lRight, ly, dashedLinePaint)
            ly += 24f
            canvas.drawText("饭后续摊", lLeft, ly + 20f, labelPaint)
            canvas.drawText(data.afterName.orEmpty().take(18), lLeft + 128f, ly + 20f, sectionTagPaint)
            val afterMeta = listOfNotNull(
                data.afterCostDisplay?.takeIf { it.isNotBlank() && !it.contains("待定") },
                data.afterAddress?.takeIf { it.isNotBlank() },
            ).joinToString(" · ").ifBlank { "正餐附近步行可达" }
            canvas.drawText(afterMeta.take(28), lLeft, ly + 66f, subtitlePaint)
            ly += 104f
        }

        ly += 14f
        canvas.drawLine(lLeft, ly, lRight, ly, dashedLinePaint)
        ly += 14f
        canvas.drawText("同行成员清单", lLeft, ly + 30f, sectionTagPaint)
        ly += 44f
        if (data.memberLines.isEmpty()) {
            canvas.drawText("全员高德导航，准时集合", lLeft, ly + 32f, subtitlePaint)
        } else {
            data.memberLines.forEach { line ->
                canvas.drawText("· ${line.take(30)}", lLeft, ly + 32f, subtitlePaint)
                ly += 48f
            }
        }

        y = ledgerRect.bottom + 28f

        // Perforated tear seam: semicircular notches matching backdrop + dashed rule + "凭单入席"
        val seamCy = y + 28f
        val notchRadius = 22f
        val bgNotchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = canvasBgColor }
        canvas.drawCircle(paperLeft, seamCy, notchRadius, bgNotchPaint)
        canvas.drawCircle(paperRight, seamCy, notchRadius, bgNotchPaint)
        canvas.drawArc(
            RectF(paperLeft - notchRadius, seamCy - notchRadius, paperLeft + notchRadius, seamCy + notchRadius),
            -90f,
            180f,
            false,
            borderPaint,
        )
        canvas.drawArc(
            RectF(paperRight - notchRadius, seamCy - notchRadius, paperRight + notchRadius, seamCy + notchRadius),
            90f,
            180f,
            false,
            borderPaint,
        )
        canvas.drawLine(
            paperLeft + notchRadius + 16f,
            seamCy,
            paperRight - notchRadius - 16f,
            seamCy,
            dashedLinePaint,
        )
        val tearTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 24f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.14f
        }
        val tearTextRect = RectF(width * 0.5f - 84f, seamCy - 18f, width * 0.5f + 84f, seamCy + 18f)
        canvas.drawRect(tearTextRect, paperPaint)
        val tearFm = tearTextPaint.fontMetrics
        canvas.drawText("凭单入席", width * 0.5f, seamCy - (tearFm.ascent + tearFm.descent) * 0.5f, tearTextPaint)
        y += 56f

        // Stub section: deterministic vector barcode + monospace order code + Chinese footer
        y += 24f
        val bars = computeReceiptBarcodeBars(resolvePosterBarcodeSeed(data.shareCode, data.sessionId))
        val totalUnits = bars.sumOf { it.first }.coerceAtLeast(1)
        val barcodeLeft = contentLeft + 24f
        val barcodeWidth = contentWidth - 48f
        val unitPx = barcodeWidth / totalUnits.toFloat()
        val barPaint = Paint().apply { color = inkColor }
        var cursor = 0
        for ((units, isBar) in bars) {
            val startX = barcodeLeft + cursor * unitPx
            val endX = barcodeLeft + (cursor + units) * unitPx
            if (isBar && endX > startX) {
                canvas.drawRect(startX, y, endX, y + 92f, barPaint)
            }
            cursor += units
        }
        y += 92f + 16f

        val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            typeface = Typeface.MONOSPACE
            textSize = 26f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.14f
        }
        canvas.drawText(orderNoText, width * 0.5f, y + 24f, captionPaint)
        y += 32f + 22f

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryColor
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("聚点 · 凭此邀请单准时赴约", width * 0.5f, y + 24f, footerPaint)

        val dir = File(context.filesDir, "posters").apply { mkdirs() }
        val file = File(dir, "party_${data.sessionId.take(16)}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
        }
        bitmap.recycle()
        file
    }
}

private suspend fun postGroupBotMessage(
    container: AppContainer,
    url: String,
    content: String,
): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val payload = JSONObject()
            .put("msgtype", "text")
            .put("text", JSONObject().put("content", content))
            .toString()
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        container.okHttpClient.newCall(req).execute().use { it.isSuccessful }
    }.getOrDefault(false)
}

private fun buildConfirmedShareText(data: EscortDisplayData, seatNote: String): String = buildString {
    appendLine("【聚点方案】${data.title}")
    appendLine("时间：${NativeHelpers.formatIsoTimeShort(data.targetTime)}")
    val costSuffix = data.diningCostDisplay
        .takeIf { it.isNotBlank() && !it.contains("待定") }
        ?.let { "（$it）" }
        .orEmpty()
    appendLine("正餐：${data.diningName}$costSuffix")
    if (data.diningAddress.isNotBlank()) appendLine("地址：${data.diningAddress}")
    if (!data.afterName.isNullOrBlank()) appendLine("饭后：${data.afterName}")
    if (seatNote.isNotBlank()) appendLine("桌号：${seatNote.trim()}")
    if (!data.weatherSummary.isNullOrBlank()) appendLine("天气：${data.weatherSummary}")
    append("高德地图搜店名或点导航即可直达！")
}

private fun buildEscortDisplayData(
    localSession: LocalSessionEntity,
    detail: SessionDetailResponse?,
    snapshot: ConfirmedPlanSnapshotEntity?,
    plansBundle: PlansResultBundle?,
): EscortDisplayData {
    val selectedPlanId = detail?.session?.selectedPlanId ?: snapshot?.planId
    val livePlan = plansBundle?.plans?.firstOrNull { it.planId == selectedPlanId }
        ?: plansBundle?.plans?.firstOrNull()

    val isCompleted = detail?.session?.status == SessionStatus.COMPLETED ||
        localSession.status == SessionStatus.COMPLETED.name

    if (livePlan != null) {
        val diningValid = isValidEscortCoord(livePlan.diningPoi.gcj02Lat, livePlan.diningPoi.gcj02Lng)
        val afterValid = livePlan.afterPoi != null &&
            isValidEscortCoord(livePlan.afterPoi.gcj02Lat, livePlan.afterPoi.gcj02Lng)
        return EscortDisplayData(
            sessionId = localSession.sessionId,
            shareCode = detail?.session?.shareCode ?: localSession.shareCode,
            title = detail?.session?.title ?: localSession.title,
            city = detail?.session?.city ?: localSession.city,
            targetTime = detail?.session?.targetTime ?: localSession.targetTime,
            hubName = livePlan.hubName,
            weatherSummary = plansBundle?.weatherSnapshot?.advice ?: detail?.weatherSnapshot?.advice,
            weatherIsRainy = plansBundle?.weatherSnapshot?.isRainyOrExtreme
                ?: detail?.weatherSnapshot?.isRainyOrExtreme ?: false,
            diningName = livePlan.diningPoi.name,
            diningAddress = livePlan.diningPoi.address,
            diningCostDisplay = livePlan.diningPoi.costDisplay.takeIf { it.isNotBlank() && !it.contains("待定") }.orEmpty(),
            diningOpenTimeDisplay = livePlan.diningPoi.opentimeDisplay.takeIf { it.isNotBlank() && !it.contains("致电确认") }.orEmpty(),
            diningLat = if (diningValid) livePlan.diningPoi.gcj02Lat else 0.0,
            diningLng = if (diningValid) livePlan.diningPoi.gcj02Lng else 0.0,
            hasDiningCoords = diningValid,
            diningNavUri = livePlan.diningPoi.amapNavUri,
            diningPhotoUrl = livePlan.diningPoi.photoUrls.firstOrNull(),
            afterName = livePlan.afterPoi?.name,
            afterAddress = livePlan.afterPoi?.address,
            afterCostDisplay = livePlan.afterPoi?.costDisplay,
            afterLat = if (afterValid) livePlan.afterPoi?.gcj02Lat else null,
            afterLng = if (afterValid) livePlan.afterPoi?.gcj02Lng else null,
            sameMallComplex = livePlan.sameMallComplex,
            totalCostDisplay = livePlan.totalCostDisplay,
            memberLines = livePlan.memberCommutes.map {
                "${it.nickname} · ${travelModeLabel(it.travelMode)}约${it.durationMinutes}分钟"
            },
            isCompleted = isCompleted,
        )
    }

    val snapDining = snapshot?.diningPoiJson?.let {
        runCatching { GatherPointJson.decodeFromString<PublicPoiCard>(it) }.getOrNull()
    }
    val snapAfter = snapshot?.afterPoiJson?.let {
        runCatching { GatherPointJson.decodeFromString<PublicPoiCard>(it) }.getOrNull()
    }
    val snapCommutes = snapshot?.memberCommutesJson?.let {
        runCatching { GatherPointJson.decodeFromString<List<PublicMemberCommute>>(it) }.getOrNull()
    }.orEmpty()

    val fallbackLat = when {
        isValidEscortCoord(snapDining?.gcj02Lat, snapDining?.gcj02Lng) -> snapDining?.gcj02Lat
        isValidEscortCoord(snapshot?.hubGcj02Lat, snapshot?.hubGcj02Lng) -> snapshot?.hubGcj02Lat
        else -> null
    }
    val fallbackLng = when {
        isValidEscortCoord(snapDining?.gcj02Lat, snapDining?.gcj02Lng) -> snapDining?.gcj02Lng
        isValidEscortCoord(snapshot?.hubGcj02Lat, snapshot?.hubGcj02Lng) -> snapshot?.hubGcj02Lng
        else -> null
    }
    val afterValid = isValidEscortCoord(snapAfter?.gcj02Lat, snapAfter?.gcj02Lng)

    return EscortDisplayData(
        sessionId = localSession.sessionId,
        shareCode = detail?.session?.shareCode ?: localSession.shareCode,
        title = snapshot?.title ?: detail?.session?.title ?: localSession.title,
        city = snapshot?.city ?: detail?.session?.city ?: localSession.city,
        targetTime = snapshot?.targetTime ?: detail?.session?.targetTime ?: localSession.targetTime,
        hubName = snapshot?.hubName.orEmpty(),
        weatherSummary = snapshot?.weatherSummary ?: detail?.weatherSnapshot?.advice,
        weatherIsRainy = snapshot?.weatherIsRainy ?: detail?.weatherSnapshot?.isRainyOrExtreme ?: false,
        diningName = snapDining?.name ?: snapshot?.hubName ?: localSession.title,
        diningAddress = snapDining?.address.orEmpty(),
        diningCostDisplay = snapDining?.costDisplay?.takeIf { it.isNotBlank() && !it.contains("待定") }.orEmpty(),
        diningOpenTimeDisplay = snapDining?.opentimeDisplay?.takeIf { it.isNotBlank() && !it.contains("致电确认") }.orEmpty(),
        diningLat = fallbackLat ?: 0.0,
        diningLng = fallbackLng ?: 0.0,
        hasDiningCoords = fallbackLat != null && fallbackLng != null,
        diningNavUri = snapDining?.amapNavUri,
        diningPhotoUrl = snapDining?.photoUrls?.firstOrNull(),
        afterName = snapAfter?.name,
        afterAddress = snapAfter?.address,
        afterCostDisplay = snapAfter?.costDisplay,
        afterLat = if (afterValid) snapAfter?.gcj02Lat else null,
        afterLng = if (afterValid) snapAfter?.gcj02Lng else null,
        sameMallComplex = snapshot?.sameMallComplex ?: false,
        totalCostDisplay = snapshot?.totalCostEstimate?.let { "人均约¥${it.toInt()}" }.orEmpty(),
        memberLines = snapCommutes.map {
            "${it.nickname} · ${travelModeLabel(it.travelMode)}约${it.durationMinutes}分钟"
        },
        isCompleted = isCompleted,
    )
}

private class EscortPreviewMapContainer(
    context: Context,
    val mapView: MapView,
) : FrameLayout(context) {
    init {
        addView(
            mapView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return super.dispatchTouchEvent(ev)
    }
}

@Composable
private fun EscortVenuePreviewMap(
    isTabActive: Boolean = true,
    diningName: String,
    diningLat: Double?,
    diningLng: Double?,
    afterName: String?,
    afterLat: Double?,
    afterLng: Double?,
    onQuickNavigate: () -> Unit,
) {
    val hasDining = isValidEscortCoord(diningLat, diningLng)
    if (!hasDining) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(RadiusControl))
                .background(BgSubtle)
                .border(1.dp, BorderHairline, RoundedCornerShape(RadiusControl))
                .clickable(onClick = onQuickNavigate),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocationOff,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = "暂未获取场馆坐标，点击下方按钮尝试导航",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hasAfter = isValidEscortCoord(afterLat, afterLng)

    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
        }
    }
    var aMapRef by remember { mutableStateOf<AMap?>(null) }
    val latestTabActive by rememberUpdatedState(isTabActive)

    LaunchedEffect(isTabActive, mapView) {
        if (isTabActive) {
            mapView.visibility = View.VISIBLE
            mapView.onResume()
        } else {
            mapView.onPause()
            mapView.visibility = View.GONE
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        var destroyed = false
        val destroyOnce = {
            if (!destroyed) {
                destroyed = true
                mapView.onDestroy()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (latestTabActive) {
                    mapView.visibility = View.VISIBLE
                    mapView.onResume()
                }
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_DESTROY -> destroyOnce()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!destroyed) {
                mapView.onPause()
            }
            destroyOnce()
        }
    }

    LaunchedEffect(aMapRef, diningLat, diningLng, diningName, afterLat, afterLng, afterName) {
        val aMap = aMapRef ?: return@LaunchedEffect
        val dLat = diningLat ?: return@LaunchedEffect
        val dLng = diningLng ?: return@LaunchedEffect

        aMap.clear()
        val diningPos = LatLng(dLat, dLng)
        aMap.addMarker(
            MarkerOptions()
                .position(diningPos)
                .title(diningName)
                .icon(BitmapDescriptorFactory.fromBitmap(createEscortPinBitmap("正餐", 0xFFC2410C.toInt())))
                .anchor(0.5f, 1.0f)
                .zIndex(10f),
        )

        val focusCamera = {
            if (hasAfter && afterLat != null && afterLng != null) {
                val afterPos = LatLng(afterLat, afterLng)
                runCatching {
                    val bounds = LatLngBounds.Builder()
                        .include(diningPos)
                        .include(afterPos)
                        .build()
                    aMap.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 96))
                }.onFailure {
                    aMap.moveCamera(CameraUpdateFactory.newLatLngZoom(diningPos, 14.5f))
                }
            } else {
                aMap.moveCamera(CameraUpdateFactory.newLatLngZoom(diningPos, 15.5f))
            }
        }

        if (hasAfter && afterLat != null && afterLng != null) {
            val afterPos = LatLng(afterLat, afterLng)
            aMap.addMarker(
                MarkerOptions()
                    .position(afterPos)
                    .title(afterName.orEmpty().ifBlank { "饭后" })
                    .icon(BitmapDescriptorFactory.fromBitmap(createEscortPinBitmap("饭后", 0xFF0F766E.toInt())))
                    .anchor(0.5f, 1.0f)
                    .zIndex(8f),
            )
        }

        aMap.setOnMapLoadedListener { focusCamera() }
        focusCamera()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(RadiusControl))
            .background(BgSubtle)
            .border(1.dp, BorderHairline, RoundedCornerShape(RadiusControl)),
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val container = EscortPreviewMapContainer(ctx, mapView)
                val aMap = mapView.map
                aMap.uiSettings?.apply {
                    isZoomControlsEnabled = false
                    isCompassEnabled = false
                    isScaleControlsEnabled = false
                }
                aMapRef = aMap
                container
            },
        )

        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .defaultMinSize(minHeight = 40.dp)
                .clip(RoundedCornerShape(RadiusControl))
                .clickable(onClick = onQuickNavigate),
            shape = RoundedCornerShape(RadiusControl),
            color = BgSurface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, BorderHairline),
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Navigation,
                    contentDescription = "高德导航",
                    tint = InkPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "导航",
                    style = MaterialTheme.typography.labelMedium,
                    color = InkPrimary,
                )
            }
        }
    }
}

private fun isValidEscortCoord(lat: Double?, lng: Double?): Boolean =
    lat != null &&
        lng != null &&
        lat.isFinite() &&
        lng.isFinite() &&
        (lat != 0.0 || lng != 0.0) &&
        lat in -90.0..90.0 &&
        lng in -180.0..180.0

private fun createEscortPinBitmap(label: String, colorInt: Int): Bitmap {
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 30f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val textWidth = textPaint.measureText(label)
    val pillW = (textWidth + 36f).toInt().coerceAtLeast(96)
    val pillH = 54
    val pointerH = 14
    val totalH = pillH + pointerH
    val bitmap = Bitmap.createBitmap(pillW, totalH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorInt }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    val rect = RectF(2f, 2f, pillW - 2f, pillH.toFloat())
    canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, bgPaint)
    canvas.drawRoundRect(rect, pillH / 2f, pillH / 2f, strokePaint)

    val path = android.graphics.Path().apply {
        moveTo(pillW / 2f - 10f, pillH - 2f)
        lineTo(pillW / 2f + 10f, pillH - 2f)
        lineTo(pillW / 2f, totalH.toFloat())
        close()
    }
    canvas.drawPath(path, bgPaint)

    val fm = textPaint.fontMetrics
    val baseline = (pillH + 2f) / 2f - (fm.ascent + fm.descent) / 2f
    canvas.drawText(label, pillW / 2f, baseline, textPaint)
    return bitmap
}

private fun checkinLabel(status: CheckinStatus): String = when (status) {
    CheckinStatus.NOT_STARTED -> "未出发"
    CheckinStatus.ON_THE_WAY -> "在路上"
    CheckinStatus.ARRIVING_SOON -> "5分钟到"
    CheckinStatus.ARRIVED -> "已落座"
}

private fun formatCountdownLabel(targetTimeIso: String): String {
    val target = parseEpochMillisOrNull(targetTimeIso) ?: return "即将出发"
    val diff = Duration.between(Instant.now(), Instant.ofEpochMilli(target))
    val mins = diff.toMinutes()
    return when {
        mins < -60 -> "聚会进行中"
        mins < 0 -> "已到约定时间"
        mins < 60 -> "距聚会 ${mins} 分钟"
        mins < 24 * 60 -> "距聚会 ${mins / 60} 小时 ${mins % 60} 分"
        else -> "距聚会 ${mins / (24 * 60)} 天"
    }
}

@Composable
private fun EscortQuickActionTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 64.dp)
            .clip(RoundedCornerShape(RadiusCard))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(RadiusCard),
        color = BgSurface,
        border = BorderStroke(1.dp, BorderHairline),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) InkPrimary else TextMuted,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (enabled) TextPrimary else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun parseEpochMillisOrNow(raw: String): Long =
    parseEpochMillisOrNull(raw) ?: System.currentTimeMillis() + 3600_000L

private fun parseEpochMillisOrNull(raw: String): Long? = runCatching {
    OffsetDateTime.parse(raw).toInstant().toEpochMilli()
}.getOrElse {
    runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
}
