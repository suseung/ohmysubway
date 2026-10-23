package com.seungsu.ohmysubway.widget.config

import com.suseung.core.mvi.MVIViewModel
import com.seungsu.ohmysubway.domain.model.StationSummary
import com.seungsu.ohmysubway.domain.repository.SubwayLineRepository
import com.seungsu.ohmysubway.domain.usecase.SearchStationsUseCase
import com.seungsu.ohmysubway.domain.util.DirectionResolver
import com.seungsu.ohmysubway.domain.util.TransferPlanner
import com.seungsu.ohmysubway.domain.util.stationDisplayName
import com.seungsu.ohmysubway.widget.MIN_ALPHA
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class WidgetConfigViewModel @Inject constructor(
    private val searchStations: SearchStationsUseCase,
    private val subwayLineRepository: SubwayLineRepository,
) : MVIViewModel<WidgetConfigIntent, WidgetConfigState, WidgetConfigEffect>() {

    override fun createInitialState() = WidgetConfigState()

    override suspend fun processIntent(intent: WidgetConfigIntent) {
        when (intent) {
            is WidgetConfigIntent.Load -> {
                setState {
                    copy(
                        startQuery = intent.data.startStation,
                        destQuery = intent.data.destinationStation,
                        selectedStart = intent.data.startStation.ifBlank { null },
                        selectedDest = intent.data.destinationStation.ifBlank { null },
                        appearance = intent.data.appearance,
                    )
                }
                validateConnection()
            }

            is WidgetConfigIntent.UpdateStartQuery -> {
                setState { copy(startQuery = intent.query, selectedStart = null, notConnected = false, transferHint = null) }
                val results = search(intent.query)
                setState { copy(startResults = results) }
            }

            is WidgetConfigIntent.UpdateDestQuery -> {
                setState { copy(destQuery = intent.query, selectedDest = null, notConnected = false, transferHint = null) }
                val results = search(intent.query)
                setState { copy(destResults = results) }
            }

            is WidgetConfigIntent.SelectStart -> {
                setState {
                    copy(startQuery = intent.station.name, selectedStart = intent.station.name, startResults = emptyList())
                }
                validateConnection()
            }

            is WidgetConfigIntent.SelectDest -> {
                setState {
                    copy(destQuery = intent.station.name, selectedDest = intent.station.name, destResults = emptyList())
                }
                validateConnection()
            }

            is WidgetConfigIntent.UpdateBackground -> setState {
                copy(appearance = appearance.copy(backgroundArgb = intent.argb))
            }

            is WidgetConfigIntent.UpdateBackgroundAlpha -> setState {
                copy(appearance = appearance.copy(backgroundAlpha = intent.alpha.coerceIn(MIN_ALPHA, 1f)))
            }

            WidgetConfigIntent.Save -> save()
        }
    }

    private suspend fun search(query: String): List<StationSummary> =
        if (query.isBlank()) emptyList() else searchStations(query)

    private suspend fun validateConnection() {
        val start = currentState { selectedStart } ?: return
        val dest = currentState { selectedDest } ?: return
        if (start == dest) return

        val lines = subwayLineRepository.getLines()
        val direct = DirectionResolver.resolve(lines, start, dest).isNotEmpty()
        // 직통이 없으면 환승 1회로 닿는지 본다. 닿으면 저장할 수 있고, 어디서 갈아타는지 알려준다.
        val plan = if (direct) null else TransferPlanner.plan(lines, start, dest)
        setState {
            copy(
                notConnected = !direct && plan == null,
                transferHint = plan?.let { "${it.station.stationDisplayName}에서 ${it.toLeg.lineName}(으)로 환승해요" },
            )
        }
    }

    private fun save() {
        val state = state.value
        val start = state.selectedStart ?: return
        val dest = state.selectedDest ?: return
        if (!state.canSave) return
        setEffect {
            WidgetConfigEffect.Complete(
                startStation = start,
                destinationStation = dest,
                appearance = state.appearance,
            )
        }
    }
}
