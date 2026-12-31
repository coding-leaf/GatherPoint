package com.gatherpoint.mvp.feature.footprint

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.database.PartyFootprintEntity
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.GeoSearchRequest
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.CityPickerSheet
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.GpSheetActionBar
import com.gatherpoint.mvp.core.ui.GpSheetHeader
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmPill
import com.gatherpoint.mvp.core.ui.WarmPillTone
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun EditFootprintSheet(
    footprint: PartyFootprintEntity,
    existingPreference: MerchantPreferenceEntity?,
    serverBaseUrl: String,
    onDismiss: () -> Unit,
    onSave: (
        attended: List<String>,
        actualCost: Double?,
        photoUris: List<String>,
        ratingLevel: String?,
        note: String?,
        verdict: String?,
    ) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val initialParticipants = remember(footprint.participantsJson) { decodeStringList(footprint.participantsJson) }
    val initialAttended = remember(footprint.attendedMembersJson) { decodeStringList(footprint.attendedMembersJson) }
    val initialPhotos = remember(footprint.photoUrisJson) { decodeStringList(footprint.photoUrisJson) }

    var allMembers by remember(footprint.footprintId) {
        mutableStateOf((initialParticipants + initialAttended).distinct())
    }
    var selectedAttended by remember(footprint.footprintId) {
        mutableStateOf(
            if (initialAttended.isNotEmpty()) initialAttended.toSet() else initialParticipants.toSet(),
        )
    }
    var newAttendeeName by remember { mutableStateOf("") }
    var actualCostText by remember(footprint.footprintId) {
        mutableStateOf(footprint.actualCostPerPerson?.roundToInt()?.toString().orEmpty())
    }
    var photoUris by remember(footprint.footprintId) { mutableStateOf(initialPhotos) }
    var selectedRating by remember(footprint.footprintId) { mutableStateOf(footprint.ratingLevel) }
    var noteText by remember(footprint.footprintId) { mutableStateOf(footprint.summaryNote.orEmpty()) }
    var selectedVerdict by remember(footprint.footprintId, existingPreference) {
        mutableStateOf(existingPreference?.verdict?.uppercase())
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val newStrings = uris.map { uri ->
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                uri.toString()
            }
            photoUris = (photoUris + newStrings).distinct()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgSurface,
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "编辑手账 · ${footprint.title}",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            // Local photos section
            Text(
                text = "合照（默认仅存本机，可手动同步至本局共享相册）",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            val editPhotoShape = RoundedCornerShape(RadiusControl)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(editPhotoShape)
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    color = BrandTint,
                    shape = editPhotoShape,
                    border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.35f)),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
                            contentDescription = "添加合照",
                            tint = BrandPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "加图",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrandPrimary,
                        )
                    }
                }

                photoUris.forEach { rawUri ->
                    val resolvedEditPhoto = remember(rawUri, serverBaseUrl) {
                        resolveFootprintPhotoUrl(rawUri, serverBaseUrl)
                    }
                    val editModel: Any = remember(resolvedEditPhoto) {
                        if (resolvedEditPhoto.startsWith("http://", true) || resolvedEditPhoto.startsWith("https://", true)) {
                            resolvedEditPhoto
                        } else {
                            Uri.parse(resolvedEditPhoto)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(editPhotoShape)
                            .background(BgSubtle)
                            .border(1.dp, BorderHairline, editPhotoShape),
                    ) {
                        AsyncImage(
                            model = editModel,
                            contentDescription = "本机合照",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(36.dp)
                                .clickable { photoUris = photoUris - rawUri },
                            contentAlignment = Alignment.TopEnd,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xB31C1917)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "移除照片",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Actual attendance
            Text(
                text = "实到成员（${selectedAttended.size} 人）",
                style = MaterialTheme.typography.labelLarge.tabularNums(),
                color = TextPrimary,
            )
            if (allMembers.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    allMembers.forEach { name ->
                        val checked = name in selectedAttended
                        FilterChip(
                            selected = checked,
                            onClick = { selectedAttended = if (checked) selectedAttended - name else selectedAttended + name },
                            label = { Text(name, style = MaterialTheme.typography.labelMedium) },
                            shape = RoundedCornerShape(RadiusControl),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SafeBg,
                                selectedLabelColor = SafeFg,
                                containerColor = BgSurface,
                                labelColor = TextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = checked,
                                borderColor = BorderHairline,
                                selectedBorderColor = SafeFg,
                                borderWidth = 1.dp,
                                selectedBorderWidth = 1.2.dp,
                            ),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = newAttendeeName,
                    onValueChange = { newAttendeeName = it },
                    placeholder = { Text("补录实到成员昵称") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusControl),
                    colors = warmFieldColors(),
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "添加",
                    onClick = {
                        val clean = newAttendeeName.trim()
                        if (clean.isNotEmpty()) {
                            allMembers = (allMembers + clean).distinct()
                            selectedAttended = selectedAttended + clean
                            newAttendeeName = ""
                        }
                    },
                )
            }

            // Actual cost per person
            OutlinedTextField(
                value = actualCostText,
                onValueChange = { input -> actualCostText = input.filter { it.isDigit() || it == '.' } },
                label = { Text("实付人均（元，可留空）") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(RadiusControl),
                colors = warmFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            // Rating level
            Text(text = "个人评价", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RatingOptions.forEach { (code, label, tone) ->
                    val isSelected = selectedRating == code
                    val (selectedBg, selectedFg) = when (tone) {
                        WarmPillTone.Safe -> SafeBg to SafeFg
                        WarmPillTone.Danger -> DangerBg to DangerFg
                        else -> BrandTint to BrandPrimary
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedRating = if (isSelected) null else code },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        shape = RoundedCornerShape(RadiusControl),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = selectedBg,
                            selectedLabelColor = selectedFg,
                            containerColor = BgSurface,
                            labelColor = TextSecondary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = BorderHairline,
                            selectedBorderColor = selectedFg,
                            borderWidth = 1.dp,
                            selectedBorderWidth = 1.2.dp,
                        ),
                    )
                }
            }

            // Local Wishlist / Red / Black list toggle
            if (footprint.diningPoiId.isNotBlank()) {
                Text(
                    text = "门店清单标记（${footprint.diningPoiName}）",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        Triple(VERDICT_WISHLIST, "想去", Icons.Outlined.Bookmark),
                        Triple(VERDICT_WHITELIST, "常去", Icons.Outlined.ThumbUp),
                        Triple(VERDICT_BLACKLIST, "避雷", Icons.Outlined.ThumbDown),
                    ).forEach { (verdictCode, label, icon) ->
                        val isSelected = selectedVerdict == verdictCode
                        val (selectedBg, selectedFg) = when (verdictCode) {
                            VERDICT_WHITELIST -> SafeBg to SafeFg
                            VERDICT_BLACKLIST -> DangerBg to DangerFg
                            else -> BrandTint to BrandPrimary
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedVerdict = if (isSelected) null else verdictCode },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            shape = RoundedCornerShape(RadiusControl),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = selectedBg,
                                selectedLabelColor = selectedFg,
                                selectedLeadingIconColor = selectedFg,
                                containerColor = BgSurface,
                                labelColor = TextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = BorderHairline,
                                selectedBorderColor = selectedFg,
                                borderWidth = 1.dp,
                                selectedBorderWidth = 1.2.dp,
                            ),
                        )
                    }
                }
            }

            // Personal notes
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("一句话备注（推荐菜、包厢体验或避坑点）") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(RadiusControl),
                colors = warmFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                PrimaryActionButton(
                    text = "保存手账",
                    onClick = {
                        onSave(
                            selectedAttended.toList(),
                            actualCostText.toDoubleOrNull(),
                            photoUris,
                            selectedRating,
                            noteText,
                            selectedVerdict,
                        )
                    },
                    modifier = Modifier.weight(1.4f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AddMerchantPreferenceSheet(
    container: AppContainer,
    defaultCity: String,
    initialVerdict: String,
    onDismiss: () -> Unit,
    onSave: (MerchantPreferenceEntity) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var city by remember(defaultCity) { mutableStateOf(LocationHelper.ensureCitySuffix(defaultCity)) }
    var keyword by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<GeoCandidate>>(emptyList()) }
    var selectedCandidate by remember { mutableStateOf<GeoCandidate?>(null) }
    var selectedVerdict by remember(initialVerdict) {
        mutableStateOf(
            when (initialVerdict.uppercase()) {
                VERDICT_WHITELIST -> VERDICT_WHITELIST
                VERDICT_BLACKLIST -> VERDICT_BLACKLIST
                else -> VERDICT_WISHLIST
            },
        )
    }
    var noteText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showCityPicker by remember { mutableStateOf(false) }

    val normalizedCity = LocationHelper.ensureCitySuffix(city.trim().ifBlank { defaultCity.trim().ifBlank { "杭州市" } })

    fun runSearch() {
        val kw = keyword.trim()
        if (kw.isBlank()) {
            errorText = "请先输入门店关键词"
            return
        }
        scope.launch {
            isSearching = true
            errorText = null
            selectedCandidate = null
            runCatching {
                val deviceId = container.getOrEnsureDeviceId()
                container.api.searchGeoLandmarks(
                    request = GeoSearchRequest(city = normalizedCity, keyword = kw),
                    deviceId = deviceId,
                )
            }.onSuccess { resp ->
                searchResults = resp.candidates
                if (resp.candidates.isEmpty()) {
                    errorText = "未找到匹配门店，换个关键词试试"
                }
            }.onFailure {
                errorText = "门店搜索暂不可用，请稍后重试"
            }
            isSearching = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgSurface,
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
        dragHandle = null,
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            GpSheetHeader(
                title = "添加门店",
                subtitle = "标记为想去、常去或避雷",
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GpInputField(
                    value = normalizedCity,
                    onValueChange = {},
                    label = "所在城市",
                    readOnly = true,
                    showClearButton = false,
                    leadingIcon = Icons.Outlined.LocationOn,
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = TextMuted,
                        )
                    },
                    onClick = { showCityPicker = true },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    GpInputField(
                        value = keyword,
                        onValueChange = {
                            keyword = it
                            errorText = null
                        },
                        label = "搜索门店",
                        placeholder = "输入店名或商圈关键词",
                        leadingIcon = Icons.Outlined.Search,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryActionButton(
                        text = if (isSearching) "搜索中" else "搜索",
                        enabled = !isSearching,
                        onClick = ::runSearch,
                    )
                }

                if (isSearching) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = BrandPrimary, modifier = Modifier.size(24.dp))
                    }
                }

                if (searchResults.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        searchResults.take(8).forEach { cand ->
                            val isPicked = selectedCandidate == cand
                            val resultShape = RoundedCornerShape(RadiusControl)
                            Surface(
                                shape = resultShape,
                                color = if (isPicked) SafeBg else BgSubtle,
                                border = BorderStroke(1.dp, if (isPicked) SafeFg else BorderHairline),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(resultShape)
                                    .clickable {
                                        selectedCandidate = cand
                                        errorText = null
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cand.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = listOf(cand.district, cand.address)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (isPicked) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = "已选中",
                                            tint = SafeFg,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                selectedCandidate?.let { picked ->
                    WarmPill(
                        text = "已选：${picked.name}",
                        tone = WarmPillTone.Safe,
                        leadingIcon = Icons.Outlined.CheckCircle,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "标记类型",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MerchantVerdictOptions.forEach { (code, label, tone) ->
                            val isSelected = selectedVerdict == code
                            val (selectedBg, selectedFg) = when (tone) {
                                WarmPillTone.Safe -> SafeBg to SafeFg
                                WarmPillTone.Danger -> DangerBg to DangerFg
                                else -> BrandTint to BrandPrimary
                            }
                            GpChoiceChip(
                                text = label,
                                selected = isSelected,
                                onClick = { selectedVerdict = code },
                                selectedContainerColor = selectedBg,
                                selectedBorderColor = selectedFg,
                                selectedContentColor = selectedFg,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                GpInputField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = "一句话备注（选填）",
                    placeholder = "推荐菜、环境或避坑点",
                    singleLine = true,
                )
            }

            GpSheetActionBar(
                primaryText = "保存",
                onPrimaryClick = {
                    val picked = selectedCandidate
                    if (picked == null || !isValidCoordinatePair(picked.gcj02Lat, picked.gcj02Lng)) {
                        errorText = "请先搜索并选中一家真实门店"
                        return@GpSheetActionBar
                    }
                    val poiId = picked.poiId?.trim()?.takeIf { it.isNotEmpty() }
                        ?: "manual_poi_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    onSave(
                        MerchantPreferenceEntity(
                            poiId = poiId,
                            poiName = picked.name.trim(),
                            categoryGroup = "DINING",
                            verdict = selectedVerdict,
                            note = noteText.trim().takeIf { it.isNotEmpty() },
                            updatedAt = OffsetDateTime.now().toString(),
                        ),
                    )
                },
                secondaryText = "取消",
                onSecondaryClick = onDismiss,
                topContent = errorText?.let { err ->
                    { Text(text = err, style = MaterialTheme.typography.bodySmall, color = DangerFg) }
                },
            )
        }
    }

    if (showCityPicker) {
        CityPickerSheet(
            currentCity = normalizedCity,
            onSelectCity = { picked ->
                city = LocationHelper.ensureCitySuffix(picked)
                selectedCandidate = null
                searchResults = emptyList()
                errorText = null
                showCityPicker = false
            },
            onDismiss = { showCityPicker = false },
            title = "选择城市",
        )
    }
}
