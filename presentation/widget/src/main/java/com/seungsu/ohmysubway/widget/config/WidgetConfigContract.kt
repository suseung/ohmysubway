package com.seungsu.ohmysubway.widget.config

import com.suseung.core.mvi.ViewEffect
import com.suseung.core.mvi.ViewIntent
import com.suseung.core.mvi.ViewState
import com.seungsu.ohmysubway.domain.model.StationSummary
import com.seungsu.ohmysubway.widget.WidgetAppearance

sealed interface WidgetConfigIntent : ViewIntent {
    /** 이미 설정된 위젯을 다시 설정할 때 기존 값을 불러온다. */
    data class Load(val data: WidgetConfigInitialData) : WidgetConfigIntent
    data class UpdateStartQuery(val query: String) : WidgetConfigIntent
    data class UpdateDestQuery(val query: String) : WidgetConfigIntent
    data class SelectStart(val station: StationSummary) : WidgetConfigIntent
    data class SelectDest(val station: StationSummary) : WidgetConfigIntent
    data class UpdateBackground(val argb: Int) : WidgetConfigIntent
    data class UpdateBackgroundAlpha(val alpha: Float) : WidgetConfigIntent
    data class UpdatePreferredSpot(val spot: String) : WidgetConfigIntent
    data object Save : WidgetConfigIntent
}

data class WidgetConfigInitialData(
    val startStation: String,
    val destinationStation: String,
    val appearance: WidgetAppearance,
    val preferredSpot: String = "",
)

data class WidgetConfigState(
    val startQuery: String = "",
    val destQuery: String = "",
    val startResults: List<StationSummary> = emptyList(),
    val destResults: List<StationSummary> = emptyList(),
    val selectedStart: String? = null,
    val selectedDest: String? = null,
    val notConnected: Boolean = false,
    /** 한 노선으로 안 이어지지만 환승 1회로 닿을 때의 안내 (예: "신도림에서 2호선으로 환승") */
    val transferHint: String? = null,
    /** 환승역과 갈아탈 노선 — 미리보기에서 위젯과 같은 "신도림 2호선 환승" 문구를 만든다. */
    val transferStation: Pair<String, String>? = null,
    val appearance: WidgetAppearance = WidgetAppearance(),
    /** 위젯에 함께 보여줄 내릴 자리(선택). 예: "7-3", "계단 앞 4-1" */
    val preferredSpot: String = "",
    /** 이미 놓인 위젯을 다시 설정하는 중인지(길게 눌러 설정). 버튼 문구가 "저장"이 된다. */
    val reconfiguring: Boolean = false,
) : ViewState {
    val canSave: Boolean
        get() = selectedStart != null &&
            selectedDest != null &&
            selectedStart != selectedDest &&
            !notConnected
}

sealed interface WidgetConfigEffect : ViewEffect {
    data class Complete(
        val startStation: String,
        val destinationStation: String,
        val appearance: WidgetAppearance,
        val preferredSpot: String,
    ) : WidgetConfigEffect
}
