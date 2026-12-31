package com.gatherpoint.mvp.feature.footprint

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.LocalTaxi
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Subway
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.SquadProfileEntity
import com.gatherpoint.mvp.core.location.LocationHelper
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.CityPickerSheet
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.GpSheetActionBar
import com.gatherpoint.mvp.core.ui.GpSheetHeader
import com.gatherpoint.mvp.core.ui.MapPickerDialog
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
import com.gatherpoint.mvp.feature.party.LandmarkSearchDialog

private fun travelModeIcon(code: String): ImageVector = when (code) {
    "TAXI" -> Icons.Outlined.LocalTaxi
    "DRIVING" -> Icons.Outlined.DirectionsCar
    "WALKING" -> Icons.Outlined.DirectionsWalk
    else -> Icons.Outlined.Subway
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SquadEditorSheet(
    container: AppContainer,
    defaultCity: String,
    initialSquad: SquadProfileEntity?,
    onDismiss: () -> Unit,
    onSave: (String, List<SquadMemberProfile>) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var squadName by remember(initialSquad) { mutableStateOf(initialSquad?.squadName.orEmpty()) }
    var members by remember(initialSquad) {
        mutableStateOf(
            initialSquad?.let { decodeSquadMembers(it.membersJson) } ?: emptyList(),
        )
    }
    var editorCity by remember(initialSquad, defaultCity) {
        mutableStateOf(
            LocationHelper.ensureCitySuffix(
                resolveSquadSessionCity(
                    members = initialSquad?.let { decodeSquadMembers(it.membersJson) } ?: emptyList(),
                    fallbackCity = defaultCity,
                ),
            ),
        )
    }
    var editingMemberIndex by remember(initialSquad) { mutableStateOf<Int?>(null) }
    var draftNickname by remember { mutableStateOf("") }
    var draftOriginName by remember { mutableStateOf("") }
    var draftOriginLat by remember { mutableStateOf<Double?>(null) }
    var draftOriginLng by remember { mutableStateOf<Double?>(null) }
    var draftOriginCity by remember { mutableStateOf<String?>(null) }
    var draftTravelMode by remember { mutableStateOf("TRANSIT") }
    var draftBudget by remember { mutableStateOf("120") }
    var draftAvoids by remember { mutableStateOf(setOf<String>()) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showLandmarkSearchDialog by remember { mutableStateOf(false) }
    var showMapPickerDialog by remember { mutableStateOf(false) }
    var showCityPicker by remember { mutableStateOf(false) }

    val normalizedEditorCity = LocationHelper.ensureCitySuffix(
        editorCity.trim().ifBlank { defaultCity.trim().ifBlank { "杭州市" } },
    )
    val draftHasValidCoords = isValidCoordinatePair(draftOriginLat, draftOriginLng) &&
        draftOriginName.isNotBlank()

    fun clearMemberDraft() {
        editingMemberIndex = null
        draftNickname = ""
        draftOriginName = ""
        draftOriginLat = null
        draftOriginLng = null
        draftOriginCity = null
        draftTravelMode = "TRANSIT"
        draftBudget = "120"
        draftAvoids = emptySet()
        errorText = null
    }

    fun startEditMember(index: Int, member: SquadMemberProfile) {
        editingMemberIndex = index
        draftNickname = member.nickname
        draftOriginName = member.originName
        draftOriginLat = member.originLat
        draftOriginLng = member.originLng
        draftOriginCity = member.originCity
        draftTravelMode = member.travelMode
        draftBudget = member.budgetMax.toString()
        draftAvoids = member.hardAvoids.toSet()
        errorText = null
    }

    fun buildDraftMember(): SquadMemberProfile {
        val parsedBudget = draftBudget.toIntOrNull()?.coerceIn(10, 5000) ?: 120
        val existingActive = editingMemberIndex?.let { members.getOrNull(it)?.isActive } ?: true
        return SquadMemberProfile(
            nickname = draftNickname.trim(),
            originName = draftOriginName.trim(),
            originLat = requireNotNull(draftOriginLat),
            originLng = requireNotNull(draftOriginLng),
            originCity = draftOriginCity?.takeIf { it.isNotBlank() } ?: normalizedEditorCity,
            travelMode = draftTravelMode,
            budgetMax = parsedBudget,
            hardAvoids = draftAvoids.toList(),
            isActive = existingActive,
        )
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
                title = if (initialSquad == null) "新建常聚搭子" else "编辑常聚搭子",
                subtitle = "保存成员出发地、方式与忌口，下次一键发起",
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
                    value = squadName,
                    onValueChange = {
                        squadName = it
                        errorText = null
                    },
                    label = "搭子名称",
                    placeholder = "如：周五老友局",
                    singleLine = true,
                )

                GpInputField(
                    value = normalizedEditorCity,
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

                if (members.isNotEmpty()) {
                    Text(
                        text = "已加入成员（${members.size} 人）",
                        style = MaterialTheme.typography.labelLarge.tabularNums(),
                        color = TextPrimary,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        members.forEachIndexed { idx, member ->
                            val memberHasCoords = isValidCoordinatePair(member.originLat, member.originLng)
                            val isBeingEdited = editingMemberIndex == idx
                            Surface(
                                shape = RoundedCornerShape(RadiusControl),
                                color = if (isBeingEdited) BrandTint else BgSubtle,
                                border = BorderStroke(1.dp, if (isBeingEdited) BrandPrimary else BorderHairline),
                                shadowElevation = 0.dp,
                                tonalElevation = 0.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = listOfNotNull(
                                                member.nickname,
                                                member.originName.takeIf { it.isNotBlank() } ?: "未确认出发地",
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val modeText = TravelModeOptions.firstOrNull { it.first == member.travelMode }?.second ?: "地铁公交"
                                        val avoidsText = member.hardAvoids.mapNotNull { code ->
                                            HardAvoidOptions.firstOrNull { it.first == code }?.second
                                        }.joinToString("、")
                                        Text(
                                            text = listOfNotNull(
                                                modeText,
                                                "预算 ¥${member.budgetMax}",
                                                avoidsText.takeIf { it.isNotBlank() },
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.labelMedium.tabularNums(),
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (!memberHasCoords) {
                                            Text(
                                                text = "缺少真实坐标，点右侧编辑补充",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = DangerFg,
                                            )
                                        }
                                    }
                                    Row {
                                        IconButton(
                                            onClick = { startEditMember(idx, member) },
                                            modifier = Modifier.size(44.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Edit,
                                                contentDescription = "编辑成员",
                                                tint = if (isBeingEdited) BrandPrimary else TextSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                members = members.toMutableList().apply { removeAt(idx) }
                                                when {
                                                    editingMemberIndex == idx -> clearMemberDraft()
                                                    editingMemberIndex != null && idx < editingMemberIndex!! -> {
                                                        editingMemberIndex = editingMemberIndex!! - 1
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(44.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "删除成员",
                                                tint = TextMuted,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = GatherPointThemeTokens.extendedColors.dividerSubtle)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (editingMemberIndex != null) "编辑成员" else "添加成员",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (editingMemberIndex != null) BrandPrimary else TextPrimary,
                    )
                    if (editingMemberIndex != null) {
                        TextButton(
                            onClick = ::clearMemberDraft,
                            modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                        ) {
                            Text("取消编辑", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GpInputField(
                        value = draftNickname,
                        onValueChange = {
                            draftNickname = it
                            errorText = null
                        },
                        label = "昵称",
                        placeholder = "如：阿哲",
                        singleLine = true,
                        modifier = Modifier.weight(1.4f),
                    )
                    GpInputField(
                        value = draftBudget,
                        onValueChange = { draftBudget = it.filter(Char::isDigit).take(4) },
                        label = "预算（元）",
                        placeholder = "10–5000",
                        singleLine = true,
                        showClearButton = false,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                Surface(
                    shape = RoundedCornerShape(RadiusControl),
                    color = if (draftHasValidCoords) SafeBg else BgSubtle,
                    border = BorderStroke(1.dp, if (draftHasValidCoords) SafeFg.copy(alpha = 0.35f) else BorderHairline),
                    shadowElevation = 0.dp,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (draftHasValidCoords) draftOriginName else "出发地未确认",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (draftHasValidCoords) {
                                    draftOriginCity?.takeIf { it.isNotBlank() } ?: normalizedEditorCity
                                } else {
                                    "请通过下方搜地标或地图选点指定"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (draftHasValidCoords) SafeFg else TextSecondary,
                            )
                        }
                        if (draftHasValidCoords) {
                            WarmPill(
                                text = "已选定",
                                tone = WarmPillTone.Safe,
                                leadingIcon = Icons.Outlined.CheckCircle,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryActionButton(
                        text = "搜索地标",
                        onClick = { showLandmarkSearchDialog = true },
                        leadingIcon = Icons.Outlined.Search,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryActionButton(
                        text = "地图选点",
                        onClick = { showMapPickerDialog = true },
                        leadingIcon = Icons.Outlined.MyLocation,
                        modifier = Modifier.weight(1f),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "出行方式",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TravelModeOptions.forEach { (code, label) ->
                            GpChoiceChip(
                                text = label,
                                selected = draftTravelMode == code,
                                leadingIcon = travelModeIcon(code),
                                onClick = { draftTravelMode = code },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 9.dp),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "饮食忌口",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HardAvoidOptions.forEach { (code, label) ->
                            val picked = code in draftAvoids
                            GpChoiceChip(
                                text = label,
                                selected = picked,
                                onClick = {
                                    draftAvoids = if (picked) draftAvoids - code else draftAvoids + code
                                },
                                selectedContainerColor = DangerBg,
                                selectedBorderColor = DangerFg,
                                selectedContentColor = DangerFg,
                            )
                        }
                    }
                }

                SecondaryActionButton(
                    text = if (editingMemberIndex != null) "保存这位成员" else "加入这位成员",
                    leadingIcon = if (editingMemberIndex != null) Icons.Outlined.Check else Icons.Outlined.Add,
                    onClick = {
                        val editIdx = editingMemberIndex
                        if (editIdx == null && members.size >= 8) {
                            errorText = "每组搭子最多 8 人"
                            return@SecondaryActionButton
                        }
                        val validationError = validateSquadMemberDraft(
                            nickname = draftNickname,
                            originName = draftOriginName,
                            originLat = draftOriginLat,
                            originLng = draftOriginLng,
                        )
                        if (validationError != null) {
                            errorText = validationError
                            return@SecondaryActionButton
                        }
                        val updatedMember = buildDraftMember()
                        members = if (editIdx != null && editIdx in members.indices) {
                            members.toMutableList().apply { set(editIdx, updatedMember) }
                        } else {
                            members + updatedMember
                        }
                        clearMemberDraft()
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            GpSheetActionBar(
                primaryText = "保存搭子",
                onPrimaryClick = {
                    if (squadName.isBlank()) {
                        errorText = "请先填写搭子名称"
                        return@GpSheetActionBar
                    }
                    val hasPendingDraft = draftNickname.isNotBlank() ||
                        draftOriginName.isNotBlank() ||
                        draftOriginLat != null ||
                        draftOriginLng != null
                    val finalMembers = if (hasPendingDraft) {
                        val editIdx = editingMemberIndex
                        if (editIdx == null && members.size >= 8) {
                            errorText = "每组搭子最多 8 人"
                            return@GpSheetActionBar
                        }
                        val validationError = validateSquadMemberDraft(
                            nickname = draftNickname,
                            originName = draftOriginName,
                            originLat = draftOriginLat,
                            originLng = draftOriginLng,
                        )
                        if (validationError != null) {
                            errorText = validationError
                            return@GpSheetActionBar
                        }
                        val updatedMember = buildDraftMember()
                        if (editIdx != null && editIdx in members.indices) {
                            members.toMutableList().apply { set(editIdx, updatedMember) }
                        } else {
                            members + updatedMember
                        }
                    } else {
                        members
                    }
                    if (finalMembers.isEmpty()) {
                        errorText = "请至少添加 1 位成员"
                        return@GpSheetActionBar
                    }
                    val invalidExisting = finalMembers.firstOrNull { member ->
                        validateSquadMemberDraft(
                            nickname = member.nickname,
                            originName = member.originName,
                            originLat = member.originLat,
                            originLng = member.originLng,
                        ) != null
                    }
                    if (invalidExisting != null) {
                        errorText = "成员「${invalidExisting.nickname}」缺少真实坐标，请点编辑补充"
                        return@GpSheetActionBar
                    }
                    onSave(squadName, finalMembers)
                },
                secondaryText = "取消",
                onSecondaryClick = onDismiss,
                topContent = errorText?.let { err ->
                    {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerFg,
                        )
                    }
                },
            )
        }
    }

    if (showCityPicker) {
        CityPickerSheet(
            currentCity = normalizedEditorCity,
            onSelectCity = { picked ->
                editorCity = LocationHelper.ensureCitySuffix(picked)
                errorText = null
                showCityPicker = false
            },
            onDismiss = { showCityPicker = false },
            title = "选择城市",
        )
    }

    if (showLandmarkSearchDialog) {
        LandmarkSearchDialog(
            container = container,
            city = normalizedEditorCity,
            initialKeyword = draftOriginName,
            onDismiss = { showLandmarkSearchDialog = false },
            onSelect = { cand ->
                draftOriginName = cand.name
                draftOriginLat = cand.gcj02Lat
                draftOriginLng = cand.gcj02Lng
                draftOriginCity = normalizedEditorCity
                errorText = null
                showLandmarkSearchDialog = false
            },
        )
    }

    if (showMapPickerDialog) {
        MapPickerDialog(
            city = normalizedEditorCity,
            initialLat = draftOriginLat,
            initialLng = draftOriginLng,
            title = "地图选点（$normalizedEditorCity）",
            onDismiss = { showMapPickerDialog = false },
            onConfirm = { cand ->
                draftOriginName = cand.name
                draftOriginLat = cand.gcj02Lat
                draftOriginLng = cand.gcj02Lng
                draftOriginCity = normalizedEditorCity
                errorText = null
                showMapPickerDialog = false
            },
        )
    }
}
