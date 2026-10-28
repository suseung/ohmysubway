package com.seungsu.ohmysubway.widget

import android.content.Context
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.seungsu.ohmysubway.common.util.formatRemaining
import com.seungsu.ohmysubway.domain.util.stationDisplayName
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ArrivalAppWidget : GlanceAppWidget() {

    override val stateDefinition = PreferencesGlanceStateDefinition

    /** 위젯 크기에 맞춰 표시량을 조절하기 위해 실제 크기를 받는다. */
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = currentState<Preferences>()
            val data = remember(prefs) { ArrivalWidgetData.decode(prefs[ArrivalWidgetData.PREF_KEY]) }
            WidgetContent(data)
        }
    }
}

@Composable
private fun WidgetContent(data: ArrivalWidgetData) {
    val size = LocalSize.current
    val now = System.currentTimeMillis()
    val colors = data.appearance.resolveColors()
    val compact = size.height < COMPACT_HEIGHT
    val showTerminal = size.width >= TERMINAL_MIN_WIDTH
    val showUpdatedAt = size.width >= TIMESTAMP_MIN_WIDTH && !compact
    // 높이가 낮은 위젯(compact)은 도착 한 줄이 우선이다 — 환승·자리 줄까지 넣으면 도착 줄이 밀려난다.
    val guideLine = if (data.configured && !compact) guideLineText(data) else null
    val maxRows = when {
        compact -> 1
        // 환승·자리 줄이 있으면 머리글이 두 줄이라 도착 줄이 들어갈 자리가 한 줄 이상 줄어든다.
        // 실측(에뮬레이터 렌더): 위 여백·머리글·환승 줄·아래 여백이 약 70dp, 도착 한 줄이 약 22dp.
        guideLine != null ->
            ((size.height.value - TRANSFER_CHROME_HEIGHT_DP) / TRANSFER_ROW_HEIGHT_DP).toInt().coerceIn(1, MAX_WIDGET_ROWS)
        else ->
            ((size.height.value - HEADER_HEIGHT_DP) / ROW_HEIGHT_DP).toInt().coerceIn(1, MAX_WIDGET_ROWS)
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(colors.background)
            .cornerRadius(16.dp)
            .clickable(actionRunCallback<RefreshArrivalAction>())
            .padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 10.dp),
    ) {
        HeaderRow(
            data = data,
            colors = colors,
            compact = compact,
            showUpdatedAt = showUpdatedAt,
            stale = data.errorMessage != null,
        )
        if (guideLine != null) GuideRow(guideLine, colors, compact)
        if (!compact) Spacer(GlanceModifier.height(6.dp))

        when {
            !data.configured -> InfoText("역을 설정해주세요", colors.secondaryText, compact)
            // loading 플래그만 보면 절전모드에서 조회가 잘렸을 때 영원히 "불러오는 중"이 된다.
            // 시간까지 따져서 오래된 loading은 그냥 없는 것으로 본다.
            data.isRefreshing(now) -> InfoText("불러오는 중…", colors.secondaryText, compact)
            // 새로고침에 실패해도 얼마 전에 받아둔 도착정보가 있으면 비우지 않고 그대로 보여준다
            data.hasUsableArrivals(now) -> data.arrivals.take(maxRows).forEachIndexed { index, item ->
                if (index > 0) Spacer(GlanceModifier.height(2.dp))
                ArrivalRow(
                    item = item,
                    colors = colors,
                    compact = compact,
                    showTerminal = showTerminal,
                )
            }
            data.errorMessage != null -> InfoText(data.errorMessage, colors.secondaryText, compact)
            data.arrivals.isEmpty() -> InfoText("눌러서 새로고침", colors.secondaryText, compact)
            else -> data.arrivals.take(maxRows).forEachIndexed { index, item ->
                if (index > 0) Spacer(GlanceModifier.height(2.dp))
                ArrivalRow(
                    item = item,
                    colors = colors,
                    compact = compact,
                    showTerminal = showTerminal,
                )
            }
        }
    }
}

/**
 * 머리글 아래 안내 한 줄: 환승역과 사용자가 적어 둔 내릴 자리.
 * 직통이면 "🚪 7-3", 환승이면 "신도림 2호선 환승 · 7-3". 둘 다 없으면 null(줄을 안 그린다).
 */
private fun guideLineText(data: ArrivalWidgetData): String? {
    val spot = data.preferredSpot.trim()
    val transfer = data.transfer?.summary()
    return when {
        transfer != null && spot.isNotEmpty() -> "$transfer · $spot"
        transfer != null -> transfer
        spot.isNotEmpty() -> "🚪 $spot"
        else -> null
    }
}

/** 환승·내릴 자리 안내 한 줄. 강조색으로 눈에 띄게 한다. */
@Composable
private fun GuideRow(
    text: String,
    colors: ResolvedWidgetColors,
    compact: Boolean,
) {
    Text(
        text = text,
        style = TextStyle(
            color = androidx.glance.unit.ColorProvider(colors.accent),
            fontSize = if (compact) 11.sp else 12.sp,
            fontWeight = FontWeight.Bold,
        ),
        maxLines = 1,
        modifier = GlanceModifier.fillMaxWidth(),
    )
}

@Composable
private fun HeaderRow(
    data: ArrivalWidgetData,
    colors: ResolvedWidgetColors,
    compact: Boolean,
    showUpdatedAt: Boolean,
    stale: Boolean,
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (data.configured) {
                "${data.startStation.stationDisplayName}→${data.destinationStation.stationDisplayName}"
            } else {
                "지하철 도착정보"
            },
            style = TextStyle(
                color = androidx.glance.unit.ColorProvider(colors.primaryText),
                fontSize = if (compact) 12.sp else 14.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        if (showUpdatedAt && data.updatedAtMillis > 0) {
            Text(
                // 새로고침이 실패해 예전 정보를 보여주는 중이면 시각 앞에 표시를 남긴다
                text = if (stale) "!${formatTime(data.updatedAtMillis)}" else formatTime(data.updatedAtMillis),
                style = TextStyle(
                    color = androidx.glance.unit.ColorProvider(colors.secondaryText),
                    fontSize = 10.sp,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ArrivalRow(
    item: WidgetArrivalItem,
    colors: ResolvedWidgetColors,
    compact: Boolean,
    showTerminal: Boolean,
) {
    val fontSize = if (compact) 13.sp else 14.sp
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = item.lineName,
            style = TextStyle(
                color = androidx.glance.unit.ColorProvider(colors.accent),
                fontSize = if (compact) 11.sp else 12.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
        Spacer(GlanceModifier.width(5.dp))
        CountdownOrMessage(
            item = item,
            colors = colors,
            fontSize = fontSize,
            modifier = GlanceModifier.defaultWeight(),
        )
        if (showTerminal) {
            Spacer(GlanceModifier.width(5.dp))
            Text(
                text = "${item.terminalStation.stationDisplayName}행",
                style = TextStyle(
                    color = androidx.glance.unit.ColorProvider(colors.secondaryText),
                    fontSize = 10.sp,
                ),
                maxLines = 1,
            )
        }
    }
}

/**
 * 초 단위 정보가 있으면 Chronometer로 스스로 줄어드는 카운트다운을,
 * 없으면(경의중앙·공항철도 등) 서버 문구를 그대로 보여준다.
 *
 * 카운트다운은 도착 시각까지 흐른다. 도착 시각을 지난 열차는 "0초"로 보여준다 —
 * Chronometer는 값으로 멈추지 못해 그냥 두면 음수로 흐르기 때문이다.
 */
@Composable
private fun CountdownOrMessage(
    item: WidgetArrivalItem,
    colors: ResolvedWidgetColors,
    fontSize: TextUnit,
    modifier: GlanceModifier,
) {
    val context = LocalContext.current
    val arrivalAt = item.arrivalAtMillis
    val textStyle = TextStyle(
        color = androidx.glance.unit.ColorProvider(colors.primaryText),
        fontSize = fontSize,
        fontWeight = FontWeight.Medium,
    )

    if (arrivalAt == null) {
        Text(text = item.message, style = textStyle, maxLines = 1, modifier = modifier)
        return
    }

    val now = System.currentTimeMillis()
    if (now >= arrivalAt) {
        Text(text = formatRemaining(0), style = textStyle, maxLines = 1, modifier = modifier)
        return
    }

    val remoteViews = RemoteViews(context.packageName, R.layout.widget_countdown).apply {
        setChronometer(
            R.id.widget_countdown,
            SystemClock.elapsedRealtime() + (arrivalAt - now),
            "%s 후",
            true,
        )
        setChronometerCountDown(R.id.widget_countdown, true)
        setTextColor(R.id.widget_countdown, colors.primaryText.toArgb())
        setTextViewTextSize(R.id.widget_countdown, TypedValue.COMPLEX_UNIT_SP, fontSize.value)
    }
    AndroidRemoteViews(remoteViews = remoteViews, modifier = modifier)
}

@Composable
private fun InfoText(message: String, color: androidx.compose.ui.graphics.Color, compact: Boolean) {
    Text(
        text = message,
        style = TextStyle(
            color = androidx.glance.unit.ColorProvider(color),
            fontSize = if (compact) 11.sp else 13.sp,
        ),
        maxLines = if (compact) 1 else 2,
    )
}

private fun formatTime(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.KOREA).format(Date(millis))

private const val MAX_WIDGET_ROWS = 4
private const val HEADER_HEIGHT_DP = 30f
private const val ROW_HEIGHT_DP = 20f
private const val TRANSFER_CHROME_HEIGHT_DP = 70f
private const val TRANSFER_ROW_HEIGHT_DP = 22f
private val COMPACT_HEIGHT = 80.dp
private val TERMINAL_MIN_WIDTH = 210.dp
private val TIMESTAMP_MIN_WIDTH = 150.dp
