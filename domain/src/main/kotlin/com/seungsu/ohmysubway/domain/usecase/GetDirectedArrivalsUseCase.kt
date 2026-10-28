package com.seungsu.ohmysubway.domain.usecase

import com.seungsu.ohmysubway.domain.di.IoDispatcher
import com.seungsu.ohmysubway.domain.model.DirectedArrival
import com.seungsu.ohmysubway.domain.model.DirectedArrivals
import com.seungsu.ohmysubway.domain.model.TransferGuide
import com.seungsu.ohmysubway.domain.repository.ArrivalRepository
import com.seungsu.ohmysubway.domain.repository.SubwayLineRepository
import com.seungsu.ohmysubway.domain.util.DirectionResolver
import com.seungsu.ohmysubway.domain.util.TransferPlanner
import com.seungsu.ohmysubway.domain.util.stationDisplayName
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Inject

class GetDirectedArrivalsUseCase @Inject constructor(
    private val subwayLineRepository: SubwayLineRepository,
    private val arrivalRepository: ArrivalRepository,
    @IoDispatcher dispatcher: CoroutineDispatcher,
) : UseCase<GetDirectedArrivalsUseCase.Params, DirectedArrivals>(dispatcher) {

    data class Params(
        val startStation: String,
        val destinationStation: String,
    )

    override suspend fun execute(params: Params): DirectedArrivals {
        val lines = subwayLineRepository.getLines()
        val direct = DirectionResolver.resolve(lines, params.startStation, params.destinationStation)

        // 한 노선으로 안 이어지면 환승 1회 경로를 찾는다. 이때는 환승역 방향 열차를 보여준다.
        val transfer = if (direct.isEmpty()) TransferPlanner.plan(lines, params.startStation, params.destinationStation) else null
        val directions = if (transfer != null) listOf(transfer.fromLeg) else direct
        if (directions.isEmpty()) return DirectedArrivals.NotConnected

        val lineNameById = lines.associate { it.subwayId to it.name }
        val arrivals = arrivalRepository.getArrivals(params.startStation)
            .filter { arrival -> directions.any { DirectionResolver.matches(it, arrival) } }
            .sortedBy { it.secondsToArrival }
            .map { DirectedArrival(lineName = lineNameById[it.subwayId] ?: it.subwayId, arrival = it) }

        return DirectedArrivals.Success(
            startStation = params.startStation,
            destinationStation = params.destinationStation,
            arrivals = arrivals,
            transfer = transfer?.let { TransferGuide(it.station.stationDisplayName, it.toLeg.lineName) },
        )
    }
}
