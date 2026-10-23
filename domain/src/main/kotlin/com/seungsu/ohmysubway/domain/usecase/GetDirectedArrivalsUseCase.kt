package com.seungsu.ohmysubway.domain.usecase

import com.seungsu.ohmysubway.domain.di.IoDispatcher
import com.seungsu.ohmysubway.domain.model.DirectedArrival
import com.seungsu.ohmysubway.domain.model.DirectedArrivals
import com.seungsu.ohmysubway.domain.model.SubwayLine
import com.seungsu.ohmysubway.domain.model.TransferGuide
import com.seungsu.ohmysubway.domain.repository.ArrivalRepository
import com.seungsu.ohmysubway.domain.repository.FastTransferRepository
import com.seungsu.ohmysubway.domain.repository.SubwayLineRepository
import com.seungsu.ohmysubway.domain.util.DirectionResolver
import com.seungsu.ohmysubway.domain.util.FastTransferResolver
import com.seungsu.ohmysubway.domain.util.TransferPlan
import com.seungsu.ohmysubway.domain.util.TransferPlanner
import kotlinx.coroutines.CoroutineDispatcher
import javax.inject.Inject

class GetDirectedArrivalsUseCase @Inject constructor(
    private val subwayLineRepository: SubwayLineRepository,
    private val arrivalRepository: ArrivalRepository,
    private val fastTransferRepository: FastTransferRepository,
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
        val transfer = if (direct.isEmpty()) chooseTransfer(lines, params) else null
        val directions = if (transfer != null) listOf(transfer.first.fromLeg) else direct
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
            transfer = transfer?.second,
        )
    }

    /** 비기는 환승 후보가 여럿이면 내릴 칸·문이 가장 잘 정해지는 쪽을 고른다. */
    private suspend fun chooseTransfer(lines: List<SubwayLine>, params: Params): Pair<TransferPlan, TransferGuide>? {
        val plans = TransferPlanner.plans(lines, params.startStation, params.destinationStation)
        if (plans.isEmpty()) return null
        // 칸·문 데이터를 못 읽어도 "어디서 환승"은 알려준다.
        val entries = runCatching { fastTransferRepository.getEntries() }.getOrDefault(emptyList())
        return FastTransferResolver.chooseBest(entries, lines, plans)
    }
}
