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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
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
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.MapPickerDialog
import com.gatherpoint.mvp.core.ui.PrimaryActionButton
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusDialog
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
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ManualFootprintSheet(
    container: AppContainer,
    defaultCity: String,
    onDismiss: () -> Unit,
    onSave: (entity: PartyFootprintEntity, optionalVerdict: String?) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember { mutableStateOf("") }
    var city by remember(defaultCity) { mutableStateOf(defaultCity) }
    var venuePoiId by remember { mutableStateOf<String?>(null) }
    var venueName by remember { mutableStateOf("") }
    var hubName by remember { mutableStateOf<String?>(null) }
    var venueLat by remember { mutableStateOf<Double?>(null) }
    var venueLng by remember { mutableStateOf<Double?>(null) }
    var actualCostText by remember { mutableStateOf("") }
    var selectedRating by remember { mutableStateOf<String?>("RECOMMEND") }
    var selectedVerdict by remember { mutableStateOf<String?>(null) }
    var attendees by remember { mutableStateOf<List<String>>(emptyList()) }
    var newAttendeeName by remember { mutableStateOf("") }
    var photoUris by remember { mutableStateOf<List<String>>(emptyList()) }
    var noteText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showVenueSearchDialog by remember { mutableStateOf(false) }
    var showMapPickerDialog by remember { mutableStateOf(false) }
    var showCityPicker by remember { mutableStateOf(false) }

    val normalizedCity = LocationHelper.ensureCitySuffix(city.trim().ifBlank { defaultCity.trim().ifBlank { "杭州市" } })
    val hasValidCoords = isValidCoordinatePair(venueLat, venueLng) && venueName.isNotBlank()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val newStrings = uris.map { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "记一笔聚会足迹",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    errorText = null
                },
                label = { Text("聚会名称") },
                placeholder = { Text("如：周五火锅局") },
                singleLine = true,
                shape = RoundedCornerShape(RadiusControl),
                colors = warmFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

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

            Surface(
                shape = RoundedCornerShape(RadiusControl),
                color = if (hasValidCoords) SafeBg else BgSubtle,
                border = BorderStroke(1.dp, if (hasValidCoords) SafeFg.copy(alpha = 0.35f) else BorderHairline),
                shadowElevation = 0.dp,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (hasValidCoords) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = venueName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            WarmPill(
                                text = "已确认坐标",
                                tone = WarmPillTone.Safe,
                                leadingIcon = Icons.Outlined.CheckCircle,
                            )
                        }
                        Text(
                            text = listOfNotNull(
                                hubName?.takeIf { it.isNotBlank() && it != venueName },
                                String.format(Locale.US, "%.4f, %.4f", venueLat, venueLng),
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall.tabularNums(),
                            color = SafeFg,
                        )
                    } else {
                        Text(
                            text = "尚未确认真实门店",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "通过下方搜店或地图选点拿到真实坐标，保存后即可点亮地图",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SecondaryActionButton(
                    text = "搜索门店",
                    onClick = { showVenueSearchDialog = true },
                    leadingIcon = Icons.Outlined.Search,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                )
                SecondaryActionButton(
                    text = "地图选点",
                    onClick = { showMapPickerDialog = true },
                    leadingIcon = Icons.Outlined.MyLocation,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                )
            }

            OutlinedTextField(
                value = actualCostText,
                onValueChange = { input -> actualCostText = input.filter { it.isDigit() || it == '.' } },
                label = { Text("实付人均（元，选填）") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(RadiusControl),
                colors = warmFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            Text(text = "评价", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            ToneOptionChipRow(
                options = RatingOptions,
                selectedCode = selectedRating,
                onSelect = { selectedRating = it },
            )

            Text(text = "同步到我的门店清单（选填）", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            ToneOptionChipRow(
                options = MerchantVerdictOptions,
                selectedCode = selectedVerdict,
                onSelect = { selectedVerdict = it },
            )

            Text(
                text = "同行成员（选填）",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            if (attendees.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    attendees.forEach { name ->
                        FilterChip(
                            selected = true,
                            onClick = { attendees = attendees - name },
                            label = { Text("$name ×", style = MaterialTheme.typography.labelMedium) },
                            shape = RoundedCornerShape(RadiusControl),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SafeBg,
                                selectedLabelColor = SafeFg,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = true,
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
                    placeholder = { Text("输入同行朋友昵称") },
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
                            attendees = (attendees + clean).distinct()
                            newAttendeeName = ""
                        }
                    },
                )
            }

            Text(
                text = "合照（仅存本机，不会上传）",
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            val manualPhotoShape = RoundedCornerShape(RadiusControl)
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
                        .clip(manualPhotoShape)
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    color = BrandTint,
                    shape = manualPhotoShape,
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
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(manualPhotoShape)
                            .background(BgSubtle)
                            .border(1.dp, BorderHairline, manualPhotoShape),
                    ) {
                        AsyncImage(
                            model = Uri.parse(rawUri),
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

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("一句话备注（推荐菜、座位体验或避坑点）") },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(RadiusControl),
                colors = warmFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            errorText?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = DangerFg,
                )
            }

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
                    text = "保存足迹",
                    onClick = {
                        val validationErr = validateManualFootprintDraft(
                            title = title,
                            venueName = venueName,
                            lat = venueLat,
                            lng = venueLng,
                        )
                        if (validationErr != null) {
                            errorText = validationErr
                            return@PrimaryActionButton
                        }
                        val nowIso = OffsetDateTime.now().toString()
                        val entity = buildManualFootprintEntity(
                            title = title,
                            city = normalizedCity,
                            venuePoiId = venuePoiId,
                            venueName = venueName,
                            hubName = hubName,
                            lat = requireNotNull(venueLat),
                            lng = requireNotNull(venueLng),
                            visitedAtIso = nowIso,
                            participants = attendees,
                            actualCostPerPerson = actualCostText.toDoubleOrNull(),
                            photoUris = photoUris,
                            ratingLevel = selectedRating,
                            summaryNote = noteText,
                            nowIso = nowIso,
                        )
                        onSave(entity, selectedVerdict)
                    },
                    modifier = Modifier.weight(1.4f),
                )
            }
        }
    }

    if (showVenueSearchDialog) {
        PlaceSearchDialog(
            container = container,
            city = normalizedCity,
            dialogTitle = "搜索门店（$normalizedCity）",
            initialKeyword = venueName,
            onDismiss = { showVenueSearchDialog = false },
            onSelect = { cand ->
                venuePoiId = cand.poiId
                venueName = cand.name
                hubName = cand.district.ifBlank { cand.name }
                venueLat = cand.gcj02Lat
                venueLng = cand.gcj02Lng
                errorText = null
                showVenueSearchDialog = false
            },
        )
    }

    if (showCityPicker) {
        CityPickerSheet(
            currentCity = normalizedCity,
            onSelectCity = { picked ->
                city = LocationHelper.ensureCitySuffix(picked)
                errorText = null
                showCityPicker = false
            },
            onDismiss = { showCityPicker = false },
            title = "选择城市",
        )
    }

    if (showMapPickerDialog) {
        MapPickerDialog(
            city = normalizedCity,
            initialLat = venueLat,
            initialLng = venueLng,
            title = "地图选点（$normalizedCity）",
            onDismiss = { showMapPickerDialog = false },
            onConfirm = { cand ->
                venuePoiId = cand.poiId
                venueName = cand.name
                hubName = cand.district.ifBlank { cand.name }
                venueLat = cand.gcj02Lat
                venueLng = cand.gcj02Lng
                errorText = null
                showMapPickerDialog = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToneOptionChipRow(
    options: List<Triple<String, String, WarmPillTone>>,
    selectedCode: String?,
    onSelect: (String?) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { (code, label, tone) ->
            val isSelected = selectedCode == code
            val (selectedBg, selectedFg) = when (tone) {
                WarmPillTone.Safe -> SafeBg to SafeFg
                WarmPillTone.Danger -> DangerBg to DangerFg
                else -> BrandTint to BrandPrimary
            }
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(if (isSelected) null else code) },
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
}

@Composable
private fun PlaceSearchDialog(
    container: AppContainer,
    city: String,
    dialogTitle: String,
    initialKeyword: String,
    onDismiss: () -> Unit,
    onSelect: (GeoCandidate) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var keyword by remember { mutableStateOf(initialKeyword) }
    var results by remember { mutableStateOf<List<GeoCandidate>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun runSearch() {
        val kw = keyword.trim()
        if (kw.isBlank()) {
            errorMsg = "请先输入关键词"
            return
        }
        scope.launch {
            isSearching = true
            errorMsg = null
            runCatching {
                val deviceId = container.getOrEnsureDeviceId()
                container.api.searchGeoLandmarks(
                    request = GeoSearchRequest(city = city, keyword = kw),
                    deviceId = deviceId,
                )
            }.onSuccess { resp ->
                results = resp.candidates
                if (results.isEmpty()) errorMsg = "没找到匹配门店，换个关键词试试"
            }.onFailure {
                errorMsg = "地点搜索暂不可用，请稍后重试"
            }
            isSearching = false
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(RadiusDialog),
            color = BgSurface,
            border = BorderStroke(1.dp, BorderHairline),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(dialogTitle, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GpInputField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        placeholder = "输入店名、商圈或地标",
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = BrandPrimary, modifier = Modifier.size(24.dp))
                    }
                }

                errorMsg?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = DangerFg)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val dialogResultShape = RoundedCornerShape(RadiusControl)
                    results.forEach { cand ->
                        Surface(
                            shape = dialogResultShape,
                            color = BgSubtle,
                            border = BorderStroke(1.dp, BorderHairline),
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(dialogResultShape)
                                .clickable { onSelect(cand) },
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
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
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("关闭", color = TextSecondary)
                    }
                }
            }
        }
    }
}
