package com.gatherpoint.mvp.feature.footprint

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.database.PartyFootprintEntity
import com.gatherpoint.mvp.core.ui.BgSubtle
import com.gatherpoint.mvp.core.ui.BgSurface
import com.gatherpoint.mvp.core.ui.BorderHairline
import com.gatherpoint.mvp.core.ui.BrandPrimary
import com.gatherpoint.mvp.core.ui.BrandTint
import com.gatherpoint.mvp.core.ui.DangerBg
import com.gatherpoint.mvp.core.ui.DangerFg
import com.gatherpoint.mvp.core.ui.GatherPointThemeTokens
import com.gatherpoint.mvp.core.ui.GpChoiceChip
import com.gatherpoint.mvp.core.ui.HeroActionButton
import com.gatherpoint.mvp.core.ui.InkPrimary
import com.gatherpoint.mvp.core.ui.MissingPhotoPlaceholder
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.ui.PorcelainCard
import com.gatherpoint.mvp.core.ui.RadiusControl
import com.gatherpoint.mvp.core.ui.ReceiptDashedDivider
import com.gatherpoint.mvp.core.ui.SafeBg
import com.gatherpoint.mvp.core.ui.SafeFg
import com.gatherpoint.mvp.core.ui.SecondaryActionButton
import com.gatherpoint.mvp.core.ui.TextMuted
import com.gatherpoint.mvp.core.ui.TextPrimary
import com.gatherpoint.mvp.core.ui.TextSecondary
import com.gatherpoint.mvp.core.ui.monoTabularNums
import com.gatherpoint.mvp.core.ui.tabularNums

internal fun formatMerchantArchiveCollapsedSummary(summary: MerchantListSummary): String {
    return "想去 ${summary.wishlistCount} · 常去 ${summary.whitelistCount} · 避雷 ${summary.blacklistCount}"
}

@Composable
internal fun FootprintHistoryContent(
    footprints: List<PartyFootprintEntity>,
    preferences: List<MerchantPreferenceEntity>,
    preferenceByPoiId: Map<String, MerchantPreferenceEntity>,
    localSessionById: Map<String, LocalSessionEntity>,
    serverBaseUrl: String,
    syncingFootprintId: String?,
    merchantSummary: MerchantListSummary,
    defaultCity: String,
    isOnline: Boolean,
    viewMode: Int,
    selectedVerdictFilter: String,
    onVerdictFilterChange: (String) -> Unit,
    onViewModeChange: (Int) -> Unit,
    onOpenManualFootprint: () -> Unit,
    onOpenAddPreference: (initialVerdict: String) -> Unit,
    onInvitePlaceToParty: (MerchantPreferenceEntity) -> Unit,
    onChangePreferenceVerdict: (MerchantPreferenceEntity, String) -> Unit,
    onJumpToPartyLobby: () -> Unit,
    onEditFootprint: (PartyFootprintEntity) -> Unit,
    onOpenRecap: (PartyFootprintEntity) -> Unit,
    onSyncSharedAlbum: (PartyFootprintEntity, LocalSessionEntity) -> Unit,
    onRemovePreference: (String) -> Unit,
    onTriggerDeveloperDialog: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Offline badge when device has no internet
        if (!isOnline) {
            item(key = "offline_banner") {
                val bannerShape = RoundedCornerShape(RadiusControl)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(bannerShape)
                        .background(BgSubtle)
                        .border(1.dp, BorderHairline, bannerShape)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "当前离线 · 展示已保存的聚会与足迹",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        // Compact 3-number summary strip
        item(key = "summary_strip") {
            PorcelainCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SummaryStatCell(
                        number = "${footprints.size}",
                        unit = "局",
                        label = "累计聚会",
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(GatherPointThemeTokens.extendedColors.dividerSubtle),
                    )
                    SummaryStatCell(
                        number = "${merchantSummary.wishlistCount + merchantSummary.whitelistCount}",
                        unit = "店",
                        label = "想去 / 常去",
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(GatherPointThemeTokens.extendedColors.dividerSubtle),
                    )
                    SummaryStatCell(
                        number = "${merchantSummary.blacklistCount}",
                        unit = "店",
                        label = "避雷",
                    )
                }
            }
        }

        if (footprints.isNotEmpty()) {
            item(key = "city_badge_strip") {
                CityBadgeStrip(footprints = footprints)
            }
        }

        // Single clean quick action row (no duplicate add buttons below)
        item(key = "quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HeroActionButton(
                    text = "记一笔足迹",
                    leadingIcon = Icons.Outlined.Add,
                    onClick = onOpenManualFootprint,
                    modifier = Modifier.weight(1f),
                )
                SecondaryActionButton(
                    text = "添加门店",
                    leadingIcon = Icons.Outlined.BookmarkAdd,
                    onClick = { onOpenAddPreference(selectedVerdictFilter) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Only show archive card when user has saved stores (collapsible by default to elevate hero ticket stub)
        if (preferences.isNotEmpty()) {
            item(key = "merchant_archive_card") {
                MerchantListArchiveCard(
                    preferences = preferences,
                    summary = merchantSummary,
                    selectedVerdict = selectedVerdictFilter,
                    onSelectVerdict = onVerdictFilterChange,
                    onInvitePlaceToParty = onInvitePlaceToParty,
                    onChangeVerdict = onChangePreferenceVerdict,
                    onRemove = onRemovePreference,
                )
            }
        }

        // Show 聚会手账 / 点亮地图 toggle only when footprints exist (or map is active)
        if (footprints.isNotEmpty() || viewMode == 1) {
            item(key = "view_mode_toggle") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ModeChip(
                        text = "聚会手账",
                        icon = Icons.Outlined.Book,
                        selected = viewMode == 0,
                        onClick = { onViewModeChange(0) },
                        modifier = Modifier.weight(1f),
                    )
                    ModeChip(
                        text = "点亮地图",
                        icon = Icons.Outlined.Map,
                        selected = viewMode == 1,
                        onClick = { onViewModeChange(1) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (viewMode == 1) {
            item(key = "footprint_map") {
                FootprintMapCard(
                    footprints = footprints,
                    defaultCity = defaultCity,
                    preferenceByPoiId = preferenceByPoiId,
                )
            }
        }

        if (viewMode == 0) {
            if (footprints.isEmpty()) {
                item(key = "cold_start_empty") {
                    PorcelainCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MissingPhotoPlaceholder(
                                icon = Icons.Outlined.LocationOn,
                                size = 48.dp,
                                iconSize = 22.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "暂无聚会手账",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "聚会完成后会自动归档到这里",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        SecondaryActionButton(
                            text = "去发起聚会",
                            onClick = onJumpToPartyLobby,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                items(
                    items = footprints,
                    key = { it.footprintId },
                ) { footprint ->
                    val linkedSession = footprint.sessionId?.let { localSessionById[it] }
                    FootprintJournalCard(
                        footprint = footprint,
                        preference = preferenceByPoiId[footprint.diningPoiId],
                        serverBaseUrl = serverBaseUrl,
                        canSyncSharedAlbum = linkedSession != null,
                        isSyncingSharedAlbum = syncingFootprintId == footprint.footprintId,
                        onEdit = { onEditFootprint(footprint) },
                        onOpenRecap = { onOpenRecap(footprint) },
                        onSyncSharedAlbum = {
                            if (linkedSession != null) {
                                onSyncSharedAlbum(footprint, linkedSession)
                            }
                        },
                    )
                }
            }
        }

        item(key = "hidden_version_footer") {
            HiddenVersionFooter(onTriggerDeveloperDialog = onTriggerDeveloperDialog)
        }
    }
}

@Composable
private fun SummaryStatCell(
    number: String,
    unit: String,
    label: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(min = 76.dp, max = 112.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.titleMedium.monoTabularNums(),
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                modifier = Modifier.padding(bottom = 1.dp),
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun ModeChip(
    text: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(RadiusControl)
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
        color = if (selected) BgSubtle else BgSurface,
        shape = shape,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) InkPrimary else BorderHairline,
        ),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) InkPrimary else TextSecondary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) InkPrimary else TextSecondary,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MerchantListArchiveCard(
    preferences: List<MerchantPreferenceEntity>,
    summary: MerchantListSummary,
    selectedVerdict: String,
    onSelectVerdict: (String) -> Unit,
    onInvitePlaceToParty: (MerchantPreferenceEntity) -> Unit,
    onChangeVerdict: (MerchantPreferenceEntity, String) -> Unit,
    onRemove: (String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val collapsedSummary = remember(summary) {
        formatMerchantArchiveCollapsedSummary(summary)
    }
    val filtered = remember(preferences, selectedVerdict) {
        preferences.filter { it.verdict.equals(selectedVerdict, ignoreCase = true) }
    }

    PorcelainCard(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(RadiusControl))
                .clickable(role = Role.Button) { expanded = !expanded }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "我的门店清单",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                )
                Text(
                    text = collapsedSummary,
                    style = MaterialTheme.typography.labelMedium.tabularNums(),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (expanded) "收起" else "展开",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                Icon(
                    imageVector = if (expanded) {
                        Icons.Outlined.KeyboardArrowUp
                    } else {
                        Icons.Outlined.KeyboardArrowDown
                    },
                    contentDescription = if (expanded) "收起门店清单" else "展开门店清单",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Spacer(modifier = Modifier.height(2.dp))
                ReceiptDashedDivider()
                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val filters = listOf(
                        Triple(VERDICT_WISHLIST, "想去 ${summary.wishlistCount}", Triple(BrandTint, BrandPrimary, BrandPrimary)),
                        Triple(VERDICT_WHITELIST, "常去 ${summary.whitelistCount}", Triple(SafeBg, SafeFg, SafeFg)),
                        Triple(VERDICT_BLACKLIST, "避雷 ${summary.blacklistCount}", Triple(DangerBg, DangerFg, DangerFg)),
                    )
                    filters.forEach { (code, label, colors) ->
                        val selected = selectedVerdict.equals(code, ignoreCase = true)
                        GpChoiceChip(
                            text = label,
                            selected = selected,
                            onClick = { onSelectVerdict(code) },
                            selectedContainerColor = colors.first,
                            selectedBorderColor = colors.second,
                            selectedContentColor = colors.third,
                            minHeight = 36.dp,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (filtered.isEmpty()) {
                    val emptyHint = when (selectedVerdict.uppercase()) {
                        VERDICT_WISHLIST -> "暂无想去门店"
                        VERDICT_WHITELIST -> "暂无常去门店"
                        else -> "暂无避雷门店"
                    }
                    Text(
                        text = emptyHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                } else {
                    filtered.forEachIndexed { idx, pref ->
                        if (idx > 0) {
                            HorizontalDivider(
                                color = GatherPointThemeTokens.extendedColors.dividerSubtle,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pref.poiName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    pref.note?.takeIf { it.isNotBlank() }?.let { note ->
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRemove(pref.poiId) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "移除门店",
                                        tint = TextMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                itemVerticalAlignment = Alignment.CenterVertically,
                            ) {
                                val hasCoords = pref.gcj02Lat != null &&
                                    pref.gcj02Lng != null &&
                                    pref.gcj02Lat.isFinite() &&
                                    pref.gcj02Lng.isFinite() &&
                                    (pref.gcj02Lat != 0.0 || pref.gcj02Lng != 0.0)
                                val actionShape = RoundedCornerShape(RadiusControl)
                                if (!pref.verdict.equals(VERDICT_BLACKLIST, ignoreCase = true) && hasCoords) {
                                    val navContext = LocalContext.current
                                    Surface(
                                        shape = actionShape,
                                        color = BgSurface,
                                        border = BorderStroke(1.dp, BorderHairline),
                                        shadowElevation = 0.dp,
                                        tonalElevation = 0.dp,
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 36.dp)
                                            .clip(actionShape)
                                            .clickable(role = Role.Button) {
                                                NativeHelpers.openAmapNavigation(
                                                    context = navContext,
                                                    navUri = null,
                                                    name = pref.poiName,
                                                    lat = pref.gcj02Lat,
                                                    lng = pref.gcj02Lng,
                                                )
                                            },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Navigation,
                                                contentDescription = null,
                                                tint = TextPrimary,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                text = "导航",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TextPrimary,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                }
                                if (!pref.verdict.equals(VERDICT_BLACKLIST, ignoreCase = true)) {
                                    Surface(
                                        shape = actionShape,
                                        color = BrandTint,
                                        border = BorderStroke(1.dp, BrandPrimary.copy(alpha = 0.35f)),
                                        shadowElevation = 0.dp,
                                        tonalElevation = 0.dp,
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 36.dp)
                                            .clip(actionShape)
                                            .clickable(role = Role.Button) { onInvitePlaceToParty(pref) },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Groups,
                                                contentDescription = null,
                                                tint = BrandPrimary,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Text(
                                                text = "约人去这",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = BrandPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                                MerchantVerdictOptions
                                    .filterNot { it.first.equals(pref.verdict, ignoreCase = true) }
                                    .forEach { (targetCode, _, _) ->
                                        val shortLabel = when (targetCode) {
                                            VERDICT_WISHLIST -> "转想去"
                                            VERDICT_WHITELIST -> "转常去"
                                            else -> "转避雷"
                                        }
                                        Surface(
                                            shape = actionShape,
                                            color = BgSurface,
                                            border = BorderStroke(1.dp, BorderHairline),
                                            shadowElevation = 0.dp,
                                            tonalElevation = 0.dp,
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 36.dp)
                                                .clip(actionShape)
                                                .clickable(role = Role.Button) {
                                                    onChangeVerdict(pref, targetCode)
                                                },
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = shortLabel,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = TextSecondary,
                                                )
                                            }
                                        }
                                    }
                            }
                        }
                    }
                }
            }
        }
    }
}
