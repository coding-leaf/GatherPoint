package com.gatherpoint.mvp.core.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.gatherpoint.mvp.MainActivity
import com.gatherpoint.mvp.core.ui.MapNavigationHelper
import kotlinx.coroutines.CancellationException

private val WidgetCanvas = ColorProvider(Color(0xFFF6F4EF))
private val WidgetSurface = ColorProvider(Color(0xFFFFFFFF))
private val WidgetBrand = ColorProvider(Color(0xFFC2410C))
private val WidgetBrandTint = ColorProvider(Color(0xFFFFF1E8))
private val WidgetSubtle = ColorProvider(Color(0xFFEDE9E0))
private val WidgetTextPrimary = ColorProvider(Color(0xFF1C1917))
private val WidgetTextSecondary = ColorProvider(Color(0xFF57534E))
private val WidgetTextMuted = ColorProvider(Color(0xFF78716C))
private val WidgetWhite = ColorProvider(Color(0xFFFFFFFF))

/**
 * Event-driven dual-state 4x2 desktop widget for GatherPoint.
 * Strictly reads local Room snapshots (0 background polling, 0 external API calls).
 */
class GatherPointWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadWidgetSnapshotState(context)
        provideContent {
            WidgetContent(context = context, state = state)
        }
    }
}

class GatherPointWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GatherPointWidget()
}

class RefreshGatherPointWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        runCatching {
            GatherPointWidget().update(context, glanceId)
        }
    }
}

/**
 * Triggers an immediate event-driven widget refresh from local Room state.
 * Safe to invoke from any coroutine; failures never propagate to UI callers.
 */
suspend fun refreshGatherPointWidgets(context: Context) {
    try {
        GatherPointWidget().updateAll(context.applicationContext)
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        // Widget refresh is best-effort and must never crash foreground flows.
    }
}

@Composable
private fun WidgetContent(
    context: Context,
    state: GatherPointWidgetState,
) {
    when (state) {
        is GatherPointWidgetState.PartyEscort -> PartyEscortWidgetCard(context, state)
        is GatherPointWidgetState.DailyTravel -> DailyTravelWidgetCard(context, state)
        GatherPointWidgetState.Empty -> EmptyWidgetCard(context)
    }
}

@Composable
private fun PartyEscortWidgetCard(
    context: Context,
    state: GatherPointWidgetState.PartyEscort,
) {
    val openPartyIntent = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        putExtra("gp_shortcut_target", "party")
        putExtra("gp_shortcut_session_id", state.sessionId)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val navIntent = MapNavigationHelper.buildMapNavigationLaunchIntent(
        context = context,
        navUri = state.navUrl,
        name = state.diningName,
        lat = state.diningLat,
        lng = state.diningLng,
        forNewTask = true,
    ) ?: state.navUrl?.let { url ->
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetCanvas)
            .cornerRadius(20.dp)
            .padding(12.dp)
            .clickable(actionStartActivity(openPartyIntent)),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            Text(
                text = "待赴聚会 · ${state.targetClock}",
                style = TextStyle(
                    color = WidgetBrand,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
            )
            Text(
                text = "刷新",
                style = TextStyle(
                    color = WidgetTextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = GlanceModifier
                    .background(WidgetSubtle)
                    .cornerRadius(99.dp)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .clickable(actionRunCallback<RefreshGatherPointWidgetAction>()),
            )
        }

        Spacer(modifier = GlanceModifier.height(4.dp))

        Text(
            text = "建议 ${state.suggestedDepartClock} 前出发",
            style = TextStyle(
                color = WidgetTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )

        Spacer(modifier = GlanceModifier.height(2.dp))

        Text(
            text = "${state.diningName} · ${state.departHint}",
            style = TextStyle(
                color = WidgetTextSecondary,
                fontSize = 12.sp,
            ),
            maxLines = 1,
        )

        Spacer(modifier = GlanceModifier.height(8.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            Text(
                text = "看聚会",
                style = TextStyle(
                    color = WidgetBrand,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = GlanceModifier
                    .background(WidgetBrandTint)
                    .cornerRadius(99.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clickable(actionStartActivity(openPartyIntent)),
            )
            if (navIntent != null) {
                Spacer(modifier = GlanceModifier.width(8.dp))
                Text(
                    text = "一键导航",
                    style = TextStyle(
                        color = WidgetWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = GlanceModifier
                        .background(WidgetBrand)
                        .cornerRadius(99.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .clickable(actionStartActivity(navIntent)),
                )
            }
        }
    }
}

@Composable
private fun DailyTravelWidgetCard(
    context: Context,
    state: GatherPointWidgetState.DailyTravel,
) {
    val openTravelIntent = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        putExtra("gp_shortcut_target", "travel")
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openPartyIntent = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        putExtra("gp_shortcut_target", "party")
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetCanvas)
            .cornerRadius(20.dp)
            .padding(12.dp)
            .clickable(actionStartActivity(openTravelIntent)),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            Text(
                text = listOfNotNull(state.city, state.holidayBadge).joinToString(" · "),
                style = TextStyle(
                    color = WidgetTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
            )
            Text(
                text = "刷新",
                style = TextStyle(
                    color = WidgetTextMuted,
                    fontSize = 11.sp,
                ),
                modifier = GlanceModifier
                    .background(WidgetSubtle)
                    .cornerRadius(99.dp)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .clickable(actionRunCallback<RefreshGatherPointWidgetAction>()),
            )
        }

        Spacer(modifier = GlanceModifier.height(4.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            Text(
                text = state.tempText,
                style = TextStyle(
                    color = WidgetBrand,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = GlanceModifier.width(8.dp))
            Text(
                text = state.headline,
                style = TextStyle(
                    color = WidgetTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 2,
            )
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            Text(
                text = state.cachedAtLabel,
                style = TextStyle(
                    color = WidgetTextMuted,
                    fontSize = 11.sp,
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1,
            )
            Text(
                text = "约个局 ›",
                style = TextStyle(
                    color = WidgetBrand,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = GlanceModifier
                    .background(WidgetBrandTint)
                    .cornerRadius(99.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .clickable(actionStartActivity(openPartyIntent)),
            )
        }
    }
}

@Composable
private fun EmptyWidgetCard(context: Context) {
    val openAppIntent = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        putExtra("gp_shortcut_target", "travel")
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetSurface)
            .cornerRadius(20.dp)
            .padding(14.dp)
            .clickable(actionStartActivity(openAppIntent)),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Text(
            text = "聚点 · 赴约与出行",
            style = TextStyle(
                color = WidgetBrand,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
            text = "打开聚点查看今日出行天气，或发起一场公平小聚",
            style = TextStyle(
                color = WidgetTextSecondary,
                fontSize = 12.sp,
            ),
            maxLines = 2,
        )
    }
}
