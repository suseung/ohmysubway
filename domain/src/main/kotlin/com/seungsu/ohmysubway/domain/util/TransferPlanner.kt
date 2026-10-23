package com.seungsu.ohmysubway.domain.util

import com.seungsu.ohmysubway.domain.model.SubwayLine
import com.seungsu.ohmysubway.domain.model.SubwayRoute

/**
 * 환승 1회 경로.
 *
 * @param fromLeg 시작역 → 환승역 구간 (첫 번째 노선, 타는 방향)
 * @param toLeg 환승역 → 도착역 구간 (두 번째 노선, 갈아탄 뒤 가는 방향)
 */
data class TransferPlan(
    val fromLeg: LineDirection,
    val toLeg: LineDirection,
) {
    /** 환승역 (노선 데이터의 역명 표기) */
    val station: String get() = fromLeg.route.stations[fromLeg.destIndex]
}

/**
 * 같은 노선으로 이어지지 않는 두 역 사이의 환승 1회 경로를 찾는다.
 *
 * 환승역 후보가 여럿이면 정차 역 수 합이 가장 적은 쪽을 고른다. 환승 걸음 시간은 반영하지 않는다.
 * 환승 2회 이상은 다루지 않는다 — 그런 경로는 null.
 */
object TransferPlanner {

    fun plan(lines: List<SubwayLine>, start: String, dest: String): TransferPlan? {
        var best: Candidate? = null

        for (first in lines) for (firstRoute in first.routes) {
            val startIndex = firstRoute.stations.indexOf(start)
            if (startIndex < 0) continue
            for (second in lines) {
                if (second.subwayId == first.subwayId) continue
                for (secondRoute in second.routes) {
                    val destIndex = secondRoute.stations.indexOf(dest)
                    if (destIndex < 0) continue
                    for (transfer in firstRoute.stations) {
                        if (transfer == start || transfer == dest) continue
                        val transferInSecond = secondRoute.stations.indexOf(transfer)
                        if (transferInSecond < 0) continue

                        val cost = stops(firstRoute, startIndex, firstRoute.stations.indexOf(transfer)) +
                            stops(secondRoute, transferInSecond, destIndex)
                        if (cost < (best?.cost ?: Int.MAX_VALUE)) {
                            best = Candidate(cost, first, firstRoute, second, secondRoute, transfer)
                        }
                    }
                }
            }
        }

        val found = best ?: return null
        val fromLeg = leg(found.first, found.firstRoute, start, found.transfer) ?: return null
        val toLeg = leg(found.second, found.secondRoute, found.transfer, dest) ?: return null
        return TransferPlan(fromLeg, toLeg)
    }

    private class Candidate(
        val cost: Int,
        val first: SubwayLine,
        val firstRoute: SubwayRoute,
        val second: SubwayLine,
        val secondRoute: SubwayRoute,
        val transfer: String,
    )

    private fun leg(line: SubwayLine, route: SubwayRoute, from: String, to: String): LineDirection? =
        DirectionResolver.resolve(listOf(SubwayLine(line.subwayId, line.name, listOf(route))), from, to)
            .firstOrNull()

    /** 두 역 사이 정차 역 수. 순환선은 짧은 호 기준. */
    private fun stops(route: SubwayRoute, from: Int, to: Int): Int {
        val gap = kotlin.math.abs(to - from)
        return if (route.circular) minOf(gap, route.stations.size - gap) else gap
    }
}
