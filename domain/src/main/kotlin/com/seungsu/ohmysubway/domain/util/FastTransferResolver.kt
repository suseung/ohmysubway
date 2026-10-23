package com.seungsu.ohmysubway.domain.util

import com.seungsu.ohmysubway.domain.model.CarDoor
import com.seungsu.ohmysubway.domain.model.FastTransferEntry
import com.seungsu.ohmysubway.domain.model.SubwayLine
import com.seungsu.ohmysubway.domain.model.SubwayRoute
import com.seungsu.ohmysubway.domain.model.TransferGuide

/**
 * [TransferPlan] 에 맞는 빠른 환승 칸·문을 [FastTransferEntry] 에서 고른다.
 *
 * 원본은 (내가 타고 온 열차의 종착역, 갈아탄 뒤 가는 방향) 두 가지로 행을 가른다.
 * 1. 종착역 → 우리 노선 데이터로 "환승역 다음에 어느 쪽으로 이어지는 열차인지" 방향을 맞춘다.
 * 2. 환승 이후 역 → 환승역에서 도착역 쪽으로 가는 바로 다음 역과 맞춘다.
 *
 * 확신할 수 없으면 null 이나 여러 값(directionKnown=false)으로 돌려준다. 틀린 칸을 하나로
 * 단정해서 알려주는 것보다 모른다고 하는 쪽이 낫다 — 사용자는 그 칸에 서서 열차를 기다린다.
 */
object FastTransferResolver {

    fun resolve(
        entries: List<FastTransferEntry>,
        lines: List<SubwayLine>,
        plan: TransferPlan,
    ): TransferGuide? {
        val station = plan.station.stationDisplayName
        val candidates = entries.filter {
            it.line == plan.fromLeg.lineName &&
                it.toLine == plan.toLeg.lineName &&
                it.station.stationDisplayName == station
        }
        if (candidates.isEmpty()) return null

        val directionNext = nextAfterTransfer(plan.fromLeg)
        val matched = candidates.filter {
            it.terminal.isNotBlank() && terminalMatches(it.terminal, plan.fromLeg, lines, directionNext)
        }
        // 원본이 열차 방향을 적지 않은 행은 어느 방향 열차에도 해당할 수 있다.
        val pool = matched.ifEmpty { candidates.filter { it.terminal.isBlank() } }
        if (pool.isEmpty()) return null

        val wantedAfter = plan.toLeg.expectedNextStation.stationDisplayName
        val exact = pool.filter { it.afterStation.stationDisplayName == wantedAfter }
        val chosen = exact.ifEmpty { pool }

        val carDoors = chosen.map { CarDoor(it.car, it.door) }.distinct().sorted()
        return TransferGuide(
            station = station,
            toLineName = plan.toLeg.lineName,
            carDoors = carDoors,
            directionKnown = carDoors.size == 1 || (matched.isNotEmpty() && exact.isNotEmpty()),
        )
    }

    /** 타고 온 방향을 그대로 이어갈 때 환승역 다음 역. 종점이면 null (열차가 여기서 끝난다). */
    private fun nextAfterTransfer(leg: LineDirection): String? {
        val stations = leg.route.stations
        val next = leg.destIndex + leg.step
        return when {
            leg.route.circular -> stations[(next + stations.size) % stations.size]
            next in stations.indices -> stations[next]
            else -> null
        }
    }

    private fun terminalMatches(
        terminal: String,
        leg: LineDirection,
        lines: List<SubwayLine>,
        directionNext: String?,
    ): Boolean {
        val transfer = leg.route.stations[leg.destIndex].stationDisplayName
        val terminalName = terminal.stationDisplayName
        // 종착역이 환승역 자신: 이 역에서 운행을 마치는 열차(지선 열차 등)
        if (terminalName == transfer) return directionNext == null
        if (directionNext == null) return false

        // 같은 노선의 어느 구간이든 환승역과 종착역을 모두 지나면, 그 구간에서 종착역 쪽 첫 역이
        // 우리가 이어가는 방향의 다음 역과 같은지 본다.
        return lines.filter { it.subwayId == leg.subwayId }.flatMap { it.routes }.any { route ->
            val transferIndex = route.stations.indexOfFirst { it.stationDisplayName == transfer }
            val terminalIndex = route.stations.indexOfFirst { it.stationDisplayName == terminalName }
            if (transferIndex < 0 || terminalIndex < 0) return@any false
            val step = sign(route, transferIndex, terminalIndex) ?: return@any false
            val size = route.stations.size
            val next = transferIndex + step
            val nextStation = if (route.circular) route.stations[(next + size) % size] else route.stations.getOrNull(next)
            nextStation?.stationDisplayName == directionNext.stationDisplayName
        }
    }

    /**
     * transfer → terminal 방향 부호. 순환선에서 두 호의 길이가 비슷하면(반대편 역) 어느 쪽인지
     * 데이터로 알 수 없으므로 null — 억지로 짧은 쪽을 고르지 않는다.
     */
    private fun sign(route: SubwayRoute, from: Int, to: Int): Int? {
        if (!route.circular) return if (to > from) 1 else -1
        val size = route.stations.size
        val forward = (to - from + size) % size
        val backward = size - forward
        return when {
            kotlin.math.abs(forward - backward) <= AMBIGUOUS_ARC_GAP -> null
            forward < backward -> 1
            else -> -1
        }
    }

    /** 순환선에서 두 호의 길이 차가 이 이하면 방향을 정하지 않는다. */
    private const val AMBIGUOUS_ARC_GAP = 4
}
