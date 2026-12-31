package com.gatherpoint.mvp.feature.party

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.DirectionsTransit
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.LocalTaxi
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.gatherpoint.mvp.core.network.GeoCandidate
import com.gatherpoint.mvp.core.network.GeoSearchRequest
import com.gatherpoint.mvp.core.network.HardAvoidTag
import com.gatherpoint.mvp.core.network.ParticipantItem
import com.gatherpoint.mvp.core.network.ParticipantSource
import com.gatherpoint.mvp.core.network.ParticipantUpsertRequest
import com.gatherpoint.mvp.core.network.PreferCategory
import com.gatherpoint.mvp.core.network.TravelMode
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPressed
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.CustomAvoidNotesStore
import com.gatherpoint.mvp.core.ui.DEFAULT_ORGANIZER_NICKNAME
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.isValidGcj02Coord
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.GpInputField
import com.gatherpoint.mvp.core.ui.GpSheetActionBar
import com.gatherpoint.mvp.core.ui.GpSheetHeader
import com.gatherpoint.mvp.core.ui.MapPickerDialog
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.RadiusDialog
import com.gatherpoint.mvp.core.ui.RadiusSheet
import com.gatherpoint.mvp.core.ui.RadiusTag
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.WarmOutlineVariant
import com.gatherpoint.mvp.core.ui.WarmStone
import com.gatherpoint.mvp.core.ui.tabularNums
import com.gatherpoint.mvp.di.AppContainer
import kotlinx.coroutines.launch

private val BUDGET_PRESETS = listOf(80, 120, 150, 200, 300)

private val DINING_PREFER_CATEGORIES = listOf(
    PreferCategory.HOTPOT,
    PreferCategory.BBQ,
    PreferCategory.SICHUAN_HUNAN,
    PreferCategory.CANTON_ZHEJIANG,
    PreferCategory.REGIONAL_CN,
    PreferCategory.BUFFET,
    PreferCategory.JAPANESE_KOREAN,
    PreferCategory.WESTERN,
)

private val AFTER_PREFER_CATEGORIES = listOf(
    PreferCategory.COFFEE_TEA_DESSERT,
    PreferCategory.BOARD_GAME,
    PreferCategory.KTV,
    PreferCategory.CINEMA,
    PreferCategory.ARCADE_CAFE,
    PreferCategory.BILLIARDS,
    PreferCategory.LOUNGE_BAR,
    PreferCategory.MUSEUM_PARK,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun MemberEditorSheet(
    container: AppContainer,
    city: String,
    existing: ParticipantItem?,
    isSelfMode: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (ParticipantUpsertRequest) -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val customAvoidStore = remember(context) { CustomAvoidNotesStore(context) }
    val customAvoidNotes by customAvoidStore.notesFlow.collectAsState()

    var nickname by remember(existing?.id) { mutableStateOf(existing?.nickname.orEmpty()) }
    var originName by remember(existing?.id) { mutableStateOf(existing?.originName.orEmpty()) }
    var originAddress by remember(existing?.id) { mutableStateOf("") }
    val hasValidInitialOrigin = existing != null &&
        existing.originName.isNotBlank() &&
        isValidGcj02Coord(existing.originGcj02Lat, existing.originGcj02Lng)
    var originLat by remember(existing?.id) {
        mutableStateOf(if (hasValidInitialOrigin) existing?.originGcj02Lat else null)
    }
    var originLng by remember(existing?.id) {
        mutableStateOf(if (hasValidInitialOrigin) existing?.originGcj02Lng else null)
    }
    var travelMode by remember(existing?.id) { mutableStateOf(existing?.travelMode ?: TravelMode.TRANSIT) }

    val initialBudget = existing?.budgetMax ?: 150
    var budgetText by remember(existing?.id) { mutableStateOf(initialBudget.toString()) }
    var useCustomBudget by remember(existing?.id) { mutableStateOf(initialBudget !in BUDGET_PRESETS) }

    val selectedAvoids = remember(existing?.id) {
        mutableStateListOf<HardAvoidTag>().apply {
            addAll(existing?.hardAvoidTags.orEmpty())
        }
    }
    val selectedPrefers = remember(existing?.id) {
        mutableStateListOf<PreferCategory>().apply {
            addAll(existing?.preferCategories.orEmpty())
        }
    }

    var customAvoidInput by remember { mutableStateOf("") }
    var showCustomAvoidInput by remember { mutableStateOf(false) }

    var showGeoSearch by remember { mutableStateOf(false) }
    var showMapPicker by remember { mutableStateOf(false) }

    val parsedBudget = budgetText.toIntOrNull()
    val isBudgetValid = !useCustomBudget || (parsedBudget != null && parsedBudget in 10..5000)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = BgSurface,
        shape = RoundedCornerShape(topStart = RadiusSheet, topEnd = RadiusSheet),
        dragHandle = { BottomSheetDefaults.DragHandle(color = WarmOutlineVariant) },
        modifier = Modifier.statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            GpSheetHeader(
                title = when {
                    isSelfMode -> "我的出行资料"
                    existing == null -> "添加同伴"
                    else -> "编辑同伴"
                },
                subtitle = if (isSelfMode) {
                    "同伴在网页里会看到你的昵称，改一次后永久记住"
                } else {
                    "出发地、预算和忌口都会用于挑选对大家都公平的去处"
                },
                onDismiss = onDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // 1. 昵称
                GpInputField(
                    value = nickname,
                    onValueChange = { nickname = it.take(16) },
                    label = "昵称",
                    placeholder = if (isSelfMode) {
                        "建议填你的微信常用昵称（默认：$DEFAULT_ORGANIZER_NICKNAME）"
                    } else {
                        "例如：阿杰、小敏"
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )

                // 2. 出发地（支持搜索 + 地图选点）
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "出发地",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
                    Surface(
                        shape = RoundedCornerShape(RadiusControl),
                        color = if (originName.isNotBlank()) BrandTint.copy(alpha = 0.55f) else BgSubtle,
                        border = BorderStroke(
                            1.dp,
                            if (originName.isNotBlank()) BrandPrimary.copy(alpha = 0.45f) else BorderHairline,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(RadiusControl))
                            .clickable { showGeoSearch = true },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = if (originName.isNotBlank()) BrandPrimary else TextMuted,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = originName.ifBlank { "未选择出发地（点此搜索地铁站/小区）" },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (originName.isBlank()) TextMuted else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (originAddress.isNotBlank()) {
                                    Text(
                                        text = originAddress,
                                        style = MaterialTheme.typography.bodySmall,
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GpChoiceChip(
                            text = "搜地点",
                            selected = false,
                            leadingIcon = Icons.Outlined.Search,
                            onClick = { showGeoSearch = true },
                            modifier = Modifier.weight(1f),
                            minHeight = 42.dp,
                        )
                        GpChoiceChip(
                            text = "地图选点指定",
                            selected = false,
                            leadingIcon = Icons.Outlined.Map,
                            onClick = { showMapPicker = true },
                            modifier = Modifier.weight(1f),
                            minHeight = 42.dp,
                        )
                    }
                }

                // 3. 出行方式（补全步行，4 项等宽带图标）
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "出行方式",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            TravelMode.TRANSIT to Icons.Outlined.DirectionsTransit,
                            TravelMode.TAXI to Icons.Outlined.LocalTaxi,
                            TravelMode.DRIVING to Icons.Outlined.DirectionsCar,
                            TravelMode.WALKING to Icons.Outlined.DirectionsWalk,
                        ).forEach { (mode, icon) ->
                            TravelModeTile(
                                label = travelModeShortLabel(mode),
                                icon = icon,
                                selected = travelMode == mode,
                                onClick = { travelMode = mode },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 4. 人均预算上限（2 行 3 列整齐排列无截断，自定义平滑展开）
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "人均预算上限",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary,
                    )
                    val presetChunks = (BUDGET_PRESETS.map { it to "¥$it" } + (null to "自定义")).chunked(3)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        presetChunks.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowItems.forEach { (amount, label) ->
                                    val selected = if (amount == null) {
                                        useCustomBudget
                                    } else {
                                        !useCustomBudget && budgetText == amount.toString()
                                    }
                                    GpChoiceChip(
                                        text = label,
                                        selected = selected,
                                        onClick = {
                                            if (amount == null) {
                                                useCustomBudget = true
                                            } else {
                                                useCustomBudget = false
                                                budgetText = amount.toString()
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        minHeight = 42.dp,
                                    )
                                }
                            }
                        }
                    }
                    AnimatedVisibility(visible = useCustomBudget) {
                        GpInputField(
                            value = budgetText,
                            onValueChange = { budgetText = it.filter(Char::isDigit).take(4) },
                            placeholder = "输入 10–5000 之间的金额（元）",
                            isError = budgetText.isNotBlank() && !isBudgetValid,
                            errorText = if (budgetText.isNotBlank() && !isBudgetValid) {
                                "请输入 10 到 5000 元之间的整数"
                            } else null,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done,
                            ),
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }

                // 5. 饮食忌口（FlowRow 无裂缝 + 自定义忌口备注同步 Tab 3 大字卡）
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "饮食忌口",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                        )
                        Text(
                            text = "可多选",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HardAvoidTag.entries.forEach { tag ->
                            val checked = selectedAvoids.contains(tag)
                            GpChoiceChip(
                                text = hardAvoidLabel(tag),
                                selected = checked,
                                onClick = {
                                    if (checked) selectedAvoids.remove(tag) else selectedAvoids.add(tag)
                                },
                                selectedContainerColor = GatherPointThemeTokens.extendedColors.dangerBg,
                                selectedBorderColor = GatherPointThemeTokens.extendedColors.dangerFg,
                                selectedContentColor = GatherPointThemeTokens.extendedColors.dangerFg,
                            )
                        }
                        GpChoiceChip(
                            text = if (showCustomAvoidInput) "收起备注" else "+ 自定义忌口",
                            selected = showCustomAvoidInput,
                            onClick = { showCustomAvoidInput = !showCustomAvoidInput },
                        )
                    }

                    AnimatedVisibility(visible = showCustomAvoidInput) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            GpInputField(
                                value = customAvoidInput,
                                onValueChange = { customAvoidInput = it.take(18) },
                                placeholder = "如：不吃香菜、花生过敏",
                                showClearButton = false,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        val clean = customAvoidInput.trim()
                                        if (clean.isNotEmpty()) {
                                            customAvoidStore.addNote(clean)
                                            customAvoidInput = ""
                                        }
                                    },
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                shape = RoundedCornerShape(RadiusControl),
                                color = BrandPrimary,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(RadiusControl))
                                    .clickable {
                                        val clean = customAvoidInput.trim()
                                        if (clean.isNotEmpty()) {
                                            customAvoidStore.addNote(clean)
                                            customAvoidInput = ""
                                        }
                                    },
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "添加",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }

                    if (customAvoidNotes.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "已存忌口备注（同步至到店服务员大字卡，点 × 删除）",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                customAvoidNotes.forEach { note ->
                                    Surface(
                                        shape = RoundedCornerShape(RadiusTag),
                                        color = GatherPointThemeTokens.extendedColors.dangerBg,
                                        border = BorderStroke(
                                            1.dp,
                                            GatherPointThemeTokens.extendedColors.dangerFg.copy(alpha = 0.35f),
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(RadiusTag))
                                            .clickable { customAvoidStore.removeNote(note) },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = note,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = GatherPointThemeTokens.extendedColors.dangerFg,
                                            )
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "删除$note",
                                                tint = GatherPointThemeTokens.extendedColors.dangerFg,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = WarmStone.copy(alpha = 0.45f))

                // 6. 想吃什么 / 饭后想去（开放后端已支持的 16 项 PreferCategory）
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "想吃什么 / 饭后想去",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                        )
                        Text(
                            text = if (selectedPrefers.isEmpty()) "选填，影响推荐排序" else "已选 ${selectedPrefers.size} 项",
                            style = MaterialTheme.typography.labelSmall.tabularNums(),
                            color = if (selectedPrefers.isEmpty()) TextMuted else BrandPrimary,
                        )
                    }

                    Text(
                        text = "正餐菜系",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DINING_PREFER_CATEGORIES.forEach { cat ->
                            val checked = selectedPrefers.contains(cat)
                            GpChoiceChip(
                                text = preferCategoryLabel(cat),
                                selected = checked,
                                onClick = {
                                    if (checked) selectedPrefers.remove(cat) else selectedPrefers.add(cat)
                                },
                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
                                minHeight = 36.dp,
                            )
                        }
                    }

                    Text(
                        text = "饭后去处",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AFTER_PREFER_CATEGORIES.forEach { cat ->
                            val checked = selectedPrefers.contains(cat)
                            GpChoiceChip(
                                text = preferCategoryLabel(cat),
                                selected = checked,
                                onClick = {
                                    if (checked) selectedPrefers.remove(cat) else selectedPrefers.add(cat)
                                },
                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
                                minHeight = 36.dp,
                            )
                        }
                    }
                }
            }

            GpSheetActionBar(
                secondaryText = "取消",
                onSecondaryClick = onDismiss,
                primaryText = when {
                    isSelfMode -> "保存我的资料"
                    existing == null -> "保存同伴"
                    else -> "保存修改"
                },
                onPrimaryClick = {
                    val cleanName = if (isSelfMode) {
                        nickname.trim().ifBlank { DEFAULT_ORGANIZER_NICKNAME }
                    } else {
                        nickname.trim()
                    }
                    val lat = originLat
                    val lng = originLng
                    val budget = parsedBudget
                    when {
                        cleanName.isBlank() -> {
                            Toast.makeText(context, "请先填写昵称", Toast.LENGTH_SHORT).show()
                        }
                        lat == null || lng == null || originName.isBlank() -> {
                            Toast.makeText(context, "请搜索或通过地图选定出发地", Toast.LENGTH_SHORT).show()
                        }
                        budget == null || budget !in 10..5000 -> {
                            Toast.makeText(context, "预算请填写 10–5000 元", Toast.LENGTH_SHORT).show()
                        }
                        else -> {
                            val pendingNote = customAvoidInput.trim()
                            if (pendingNote.isNotEmpty()) {
                                customAvoidStore.addNote(pendingNote)
                                customAvoidInput = ""
                            }
                            onSave(
                                ParticipantUpsertRequest(
                                    nickname = cleanName,
                                    originName = originName,
                                    originGcj02Lat = lat,
                                    originGcj02Lng = lng,
                                    travelMode = travelMode,
                                    budgetMax = budget,
                                    hardAvoidTags = selectedAvoids.toList(),
                                    preferCategories = selectedPrefers.toList(),
                                    isActive = existing?.isActive ?: true,
                                    source = existing?.source ?: ParticipantSource.MANUAL,
                                ),
                            )
                        }
                    }
                },
            )
        }
    }

    if (showGeoSearch) {
        LandmarkSearchDialog(
            container = container,
            city = city,
            initialKeyword = originName,
            onDismiss = { showGeoSearch = false },
            onSelect = { candidate ->
                originName = candidate.name
                originAddress = listOf(candidate.district, candidate.address)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                originLat = candidate.gcj02Lat
                originLng = candidate.gcj02Lng
                showGeoSearch = false
            },
        )
    }

    if (showMapPicker) {
        MapPickerDialog(
            city = city,
            initialLat = originLat,
            initialLng = originLng,
            title = "选择出发地",
            onDismiss = { showMapPicker = false },
            onConfirm = { candidate ->
                originName = candidate.name
                originAddress = listOf(candidate.district, candidate.address)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                originLat = candidate.gcj02Lat
                originLng = candidate.gcj02Lng
                showMapPicker = false
            },
        )
    }
}

@Composable
private fun TravelModeTile(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (selected) BrandTint else BgSubtle
    val border = if (selected) {
        BorderStroke(1.5.dp, BrandPrimary)
    } else {
        BorderStroke(1.dp, BorderHairline)
    }
    val fgColor = if (selected) BrandPressed else TextSecondary

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 62.dp)
            .clip(RoundedCornerShape(RadiusControl))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(RadiusControl),
        color = bgColor,
        border = border,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) BrandPressed else TextPrimary,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun LandmarkSearchDialog(
    container: AppContainer,
    city: String,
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
        if (kw.isBlank() || isSearching) return
        scope.launch {
            isSearching = true
            errorMsg = null
            try {
                val deviceId = container.getOrEnsureDeviceId()
                val resp = container.api.searchGeoLandmarks(
                    request = GeoSearchRequest(city = city, keyword = kw),
                    deviceId = deviceId,
                )
                results = resp.candidates
                if (results.isEmpty()) errorMsg = "没找到匹配地点，换个关键词或用地图选点"
            } catch (e: Exception) {
                errorMsg = readablePartyError(e, "地点搜索暂不可用")
            } finally {
                isSearching = false
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(RadiusDialog),
            color = BgSurface,
            border = BorderStroke(1.dp, BorderHairline),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "搜索出发地（$city）",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GpInputField(
                        value = keyword,
                        onValueChange = { keyword = it },
                        placeholder = "地铁站、商圈或小区",
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(RadiusControl),
                        color = if (isSearching) BgSubtle else BrandPrimary,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(RadiusControl))
                            .clickable(enabled = !isSearching, onClick = ::runSearch),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "搜索",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSearching) TextMuted else Color.White,
                            )
                        }
                    }
                }

                if (isSearching) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = BrandPrimary, modifier = Modifier.size(24.dp))
                    }
                }
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = GatherPointThemeTokens.extendedColors.warnFg,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    results.take(8).forEach { cand ->
                        Surface(
                            shape = RoundedCornerShape(RadiusControl),
                            color = BgSubtle,
                            border = BorderStroke(1.dp, BorderHairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(RadiusControl))
                                .clickable { onSelect(cand) },
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = cand.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subtitle = listOf(cand.district, cand.address)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .defaultMinSize(minHeight = 44.dp),
                ) {
                    Text("关闭", color = TextSecondary)
                }
            }
        }
    }
}

private fun travelModeShortLabel(mode: TravelMode): String = when (mode) {
    TravelMode.TRANSIT -> "地铁公交"
    TravelMode.TAXI -> "打车"
    TravelMode.DRIVING -> "自驾"
    TravelMode.WALKING -> "步行"
}

internal fun preferCategoryLabel(category: PreferCategory): String = when (category) {
    PreferCategory.HOTPOT -> "火锅"
    PreferCategory.BBQ -> "烧烤"
    PreferCategory.SICHUAN_HUNAN -> "川湘菜"
    PreferCategory.CANTON_ZHEJIANG -> "粤浙菜"
    PreferCategory.REGIONAL_CN -> "地方菜"
    PreferCategory.BUFFET -> "自助餐"
    PreferCategory.JAPANESE_KOREAN -> "日韩料理"
    PreferCategory.WESTERN -> "西餐"
    PreferCategory.KTV -> "KTV"
    PreferCategory.BOARD_GAME -> "桌游"
    PreferCategory.BILLIARDS -> "台球"
    PreferCategory.ARCADE_CAFE -> "电玩网咖"
    PreferCategory.CINEMA -> "电影"
    PreferCategory.COFFEE_TEA_DESSERT -> "咖啡甜品"
    PreferCategory.LOUNGE_BAR -> "清吧"
    PreferCategory.MUSEUM_PARK -> "逛展公园"
}
