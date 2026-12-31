package com.gatherpoint.mvp.feature.footprint

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.view.MotionEvent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.SubcomposeAsyncImage
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.MapView
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.LatLngBounds
import com.amap.api.maps.model.MarkerOptions
import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.database.PartyFootprintEntity
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.HeroAccent
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.ReceiptCard
import com.gatherpoint.mvp.core.ui.ReceiptLedgerBox
import com.gatherpoint.mvp.core.ui.ReceiptLedgerRow
import com.gatherpoint.mvp.core.ui.ReceiptStampBadge
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.tabularNums
import kotlin.math.roundToInt

internal val RatingOptions: List<Triple<String, String, WarmPillTone>> = listOf(
    Triple("RECOMMEND", "值得二刷", WarmPillTone.Safe),
    Triple("NORMAL", "中规中矩", WarmPillTone.Subtle),
    Triple("AVOID", "踩雷避坑", WarmPillTone.Danger),
)

internal val MerchantVerdictOptions: List<Triple<String, String, WarmPillTone>> = listOf(
    Triple(VERDICT_WISHLIST, "想去", WarmPillTone.Brand),
    Triple(VERDICT_WHITELIST, "常去", WarmPillTone.Safe),
    Triple(VERDICT_BLACKLIST, "避雷", WarmPillTone.Danger),
)

@Composable
internal fun warmFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = BgSurface,
    unfocusedContainerColor = BgSubtle,
    focusedBorderColor = InkPrimary,
    unfocusedBorderColor = BorderHairline,
)

@Composable
internal fun HiddenVersionFooter(
    onTriggerDeveloperDialog: () -> Unit,
) {
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "聚点 · v1.0",
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted,
            modifier = Modifier
                .clip(RoundedCornerShape(RadiusControl))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    val now = System.currentTimeMillis()
                    if (now - lastTapMs > 2000L) {
                        tapCount = 1
                    } else {
                        tapCount += 1
                    }
                    lastTapMs = now
                    if (tapCount >= 5) {
                        tapCount = 0
                        onTriggerDeveloperDialog()
                    }
                }
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FootprintJournalCard(
    footprint: PartyFootprintEntity,
    preference: MerchantPreferenceEntity?,
    serverBaseUrl: String,
    canSyncSharedAlbum: Boolean,
    isSyncingSharedAlbum: Boolean,
    onEdit: () -> Unit,
    onOpenRecap: () -> Unit,
    onSyncSharedAlbum: () -> Unit,
) {
    val context = LocalContext.current
    val summaryMap = remember(footprint.planSummaryJson) { decodeStringMap(footprint.planSummaryJson) }
    val participants = remember(footprint.participantsJson) { decodeStringList(footprint.participantsJson) }
    val attended = remember(footprint.attendedMembersJson) { decodeStringList(footprint.attendedMembersJson) }
    val photoUris = remember(footprint.photoUrisJson) { decodeStringList(footprint.photoUrisJson) }

    val planSummaryText = remember(footprint, summaryMap) {
        buildList {
            add(summaryMap["dining_name"]?.takeIf { it.isNotBlank() } ?: footprint.diningPoiName)
            val afterName = summaryMap["after_name"]?.takeIf { it.isNotBlank() } ?: footprint.afterPoiName
            if (!afterName.isNullOrBlank()) {
                add(afterName)
            }
        }.joinToString(" + ")
    }
    val timeText = remember(footprint.visitedAt) {
        NativeHelpers.formatIsoTimeShort(footprint.visitedAt).takeIf { it.isNotBlank() && it != "--" }.orEmpty()
    }
    val locationText = remember(footprint.city, footprint.hubName) {
        listOf(footprint.city, footprint.hubName)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
    }
    val peopleCount = if (attended.isNotEmpty()) attended.size else participants.size
    val peopleCountText = if (peopleCount > 0) "$peopleCount 人" else ""
    val actualCostText = footprint.actualCostPerPerson?.takeIf { it >= 0.0 }?.let { "¥${it.roundToInt()}" }.orEmpty()
    val budgetCostText = footprint.budgetPerPerson?.takeIf { it >= 0.0 }?.let { "¥${it.roundToInt()}" }.orEmpty()
    val hasLedgerRows = timeText.isNotBlank() ||
        locationText.isNotBlank() ||
        peopleCountText.isNotBlank() ||
        actualCostText.isNotBlank() ||
        budgetCostText.isNotBlank()

    val ratingDisplay = RatingOptions.firstOrNull { it.first == footprint.ratingLevel }
    val verdictCode = preference?.verdict?.uppercase()
    val stampSpec: Pair<String, Color> = when {
        ratingDisplay?.first == "RECOMMEND" -> "值得二刷" to SafeFg
        ratingDisplay?.first == "AVOID" -> "踩雷避坑" to DangerFg
        verdictCode == VERDICT_WHITELIST -> "常去门店" to SafeFg
        verdictCode == VERDICT_BLACKLIST -> "已避雷" to DangerFg
        verdictCode == VERDICT_WISHLIST -> "想去打卡" to HeroAccent
        ratingDisplay?.first == "NORMAL" -> "中规中矩" to TextSecondary
        else -> "已成行" to InkPrimary
    }
    val hasSecondaryVerdictPill = ratingDisplay != null &&
        verdictCode in setOf(VERDICT_WISHLIST, VERDICT_WHITELIST, VERDICT_BLACKLIST)
    val allPhotosSynced = photoUris.isNotEmpty() && photoUris.all { isSharedCloudPhotoUri(it) }
    val photoShape = RoundedCornerShape(RadiusControl)
    val stubBtnShape = RoundedCornerShape(RadiusControl)

    ReceiptCard(
        showTopTeeth = true,
        showBottomTeeth = true,
        tearLabel = "聚会备忘",
        contentPadding = PaddingValues(14.dp),
        stubContent = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (canSyncSharedAlbum && photoUris.isNotEmpty()) {
                    Surface(
                        shape = stubBtnShape,
                        color = if (allPhotosSynced) SafeBg else BgSurface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (allPhotosSynced) SafeFg.copy(alpha = 0.4f) else BorderHairline,
                        ),
                        shadowElevation = 0.dp,
                        tonalElevation = 0.dp,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clip(stubBtnShape)
                            .clickable(
                                enabled = !isSyncingSharedAlbum,
                                role = Role.Button,
                                onClick = {
                                    if (allPhotosSynced) {
                                        Toast.makeText(
                                            context,
                                            "合照已同步，同伴打开聚会链接即可查看",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        onSyncSharedAlbum()
                                    }
                                },
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            if (isSyncingSharedAlbum) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 1.8.dp,
                                    color = BrandPrimary,
                                )
                                Text(
                                    text = "同步中…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            } else {
                                Icon(
                                    imageVector = if (allPhotosSynced) Icons.Outlined.CloudDone else Icons.Outlined.CloudUpload,
                                    contentDescription = null,
                                    tint = if (allPhotosSynced) SafeFg else TextPrimary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (allPhotosSynced) "已同步云相册" else "同步共享相册",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (allPhotosSynced) SafeFg else TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
                Surface(
                    shape = stubBtnShape,
                    color = BgSurface,
                    border = BorderStroke(1.dp, BorderHairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(stubBtnShape)
                        .clickable(role = Role.Button, onClick = onOpenRecap),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = HeroAccent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "AI 复盘文案",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onEdit),
        ) {
            // Header: Title + plan summary + rubber stamp + edit button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = footprint.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = planSummaryText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = HeroAccent,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ReceiptStampBadge(
                        text = stampSpec.first,
                        tint = stampSpec.second,
                        rotationDegrees = -6f,
                    )
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "编辑手账",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Receipt ledger box (时间、地点、同行人数、实际花费)
            if (hasLedgerRows) {
                Spacer(modifier = Modifier.height(10.dp))
                ReceiptLedgerBox {
                    if (timeText.isNotBlank()) {
                        ReceiptLedgerRow(
                            label = "时间",
                            value = timeText,
                            isMonoValue = true,
                        )
                    }
                    if (locationText.isNotBlank()) {
                        ReceiptLedgerRow(
                            label = "地点",
                            value = locationText,
                            isMonoValue = false,
                        )
                    }
                    if (peopleCountText.isNotBlank()) {
                        ReceiptLedgerRow(
                            label = "同行人数",
                            value = peopleCountText,
                            isMonoValue = false,
                        )
                    }
                    if (actualCostText.isNotBlank()) {
                        ReceiptLedgerRow(
                            label = "实际花费/人",
                            value = actualCostText,
                            isMonoValue = true,
                            showTopDivider = budgetCostText.isNotBlank() || timeText.isNotBlank() || locationText.isNotBlank() || peopleCountText.isNotBlank(),
                        )
                    } else if (budgetCostText.isNotBlank()) {
                        ReceiptLedgerRow(
                            label = "预算人均",
                            value = budgetCostText,
                            isMonoValue = true,
                            showTopDivider = timeText.isNotBlank() || locationText.isNotBlank() || peopleCountText.isNotBlank(),
                        )
                    }
                }
            }

            if (participants.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "同行：${participants.joinToString("、")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Local sandbox photo strip (crisp 4.dp bordered tiles)
            if (photoUris.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    photoUris.forEach { rawUri ->
                        val resolvedPhoto = remember(rawUri, serverBaseUrl) {
                            resolveFootprintPhotoUrl(rawUri, serverBaseUrl)
                        }
                        val coilModel: Any = remember(resolvedPhoto) {
                            if (resolvedPhoto.startsWith("http://", true) || resolvedPhoto.startsWith("https://", true)) {
                                resolvedPhoto
                            } else {
                                Uri.parse(resolvedPhoto)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(photoShape)
                                .background(BgSubtle)
                                .border(1.dp, BorderHairline, photoShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            SubcomposeAsyncImage(
                                model = coilModel,
                                contentDescription = "本机聚会合照",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                error = {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(BgSubtle),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Image,
                                            contentDescription = "合照暂不可读",
                                            tint = TextMuted,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }

            if (hasSecondaryVerdictPill) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    when (verdictCode) {
                        VERDICT_WISHLIST -> WarmPill(
                            text = "想去",
                            tone = WarmPillTone.Brand,
                            leadingIcon = Icons.Outlined.Bookmark,
                        )
                        VERDICT_WHITELIST -> WarmPill(
                            text = "常去",
                            tone = WarmPillTone.Safe,
                            leadingIcon = Icons.Outlined.ThumbUp,
                        )
                        VERDICT_BLACKLIST -> WarmPill(
                            text = "避雷",
                            tone = WarmPillTone.Danger,
                            leadingIcon = Icons.Outlined.Block,
                        )
                    }
                }
            }

            val noteText = footprint.summaryNote?.trim().orEmpty()
            val highlight = summaryMap["highlight"]?.trim().orEmpty()
            val displayNote = noteText.ifBlank { highlight }
            if (displayNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = displayNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun FootprintMapCard(
    footprints: List<PartyFootprintEntity>,
    defaultCity: String,
    preferenceByPoiId: Map<String, MerchantPreferenceEntity>,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember { MapView(context) }

    val validFootprints = remember(footprints) {
        footprints.filter { it.diningGcj02Lat != 0.0 && it.diningGcj02Lng != 0.0 }
    }
    val emptyCenter = remember(defaultCity) {
        LocationHelper.cityCenterGcj02(defaultCity)
    }
    val goldMarkerBitmap = remember { createDotMarkerBitmap(0xFFD97706.toInt()) }
    val grayMarkerBitmap = remember { createDotMarkerBitmap(0xFF6B6560.toInt()) }

    DisposableEffect(lifecycleOwner, mapView) {
        mapView.onCreate(null)
        var destroyed = false
        val destroyOnce = {
            if (!destroyed) {
                destroyed = true
                mapView.onDestroy()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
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
            goldMarkerBitmap.recycle()
            grayMarkerBitmap.recycle()
        }
    }

    PorcelainCard(contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "已点亮 ${validFootprints.size} 处足迹",
                style = MaterialTheme.typography.titleSmall.tabularNums(),
                color = TextPrimary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LegendDot(color = Color(0xFFD97706), label = "常去 / 足迹")
                LegendDot(color = Color(0xFF6B6560), label = "避雷")
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        val mapShape = RoundedCornerShape(RadiusControl)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .clip(mapShape)
                .background(BgSubtle)
                .border(1.dp, BorderHairline, mapShape),
        ) {
            AndroidView(
                factory = {
                    mapView.apply {
                        setOnTouchListener { v, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                                    v.parent?.requestDisallowInterceptTouchEvent(true)
                                }
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                    v.parent?.requestDisallowInterceptTouchEvent(false)
                                }
                            }
                            false
                        }
                        map?.uiSettings?.apply {
                            isZoomControlsEnabled = false
                            isCompassEnabled = false
                            isScaleControlsEnabled = true
                        }
                    }
                },
                update = { view ->
                    val aMap = view.map ?: return@AndroidView
                    aMap.clear()
                    if (validFootprints.isEmpty()) {
                        aMap.moveCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(emptyCenter.first, emptyCenter.second),
                                11.5f,
                            ),
                        )
                    } else {
                        val boundsBuilder = LatLngBounds.builder()
                        validFootprints.forEach { fp ->
                            val latLng = LatLng(fp.diningGcj02Lat, fp.diningGcj02Lng)
                            val isBlack = preferenceByPoiId[fp.diningPoiId]
                                ?.verdict
                                ?.equals("BLACKLIST", ignoreCase = true) == true
                            aMap.addMarker(
                                MarkerOptions()
                                    .position(latLng)
                                    .title(fp.diningPoiName)
                                    .snippet(if (isBlack) "避雷名单 · ${fp.hubName}" else "${fp.hubName} · ${NativeHelpers.formatIsoTimeShort(fp.visitedAt)}")
                                    .icon(
                                        BitmapDescriptorFactory.fromBitmap(
                                            if (isBlack) grayMarkerBitmap else goldMarkerBitmap,
                                        ),
                                    ),
                            )
                            boundsBuilder.include(latLng)
                        }
                        if (validFootprints.size == 1) {
                            val single = validFootprints.first()
                            aMap.moveCamera(
                                CameraUpdateFactory.newLatLngZoom(
                                    LatLng(single.diningGcj02Lat, single.diningGcj02Lng),
                                    13.5f,
                                ),
                            )
                        } else {
                            runCatching {
                                aMap.moveCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 96))
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
        )
    }
}

private fun createDotMarkerBitmap(fillColor: Int): Bitmap {
    val size = 48
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val cx = size / 2f
    val cy = size / 2f
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.FILL
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 20f, borderPaint)
    canvas.drawCircle(cx, cy, 15f, fillPaint)
    return bitmap
}
