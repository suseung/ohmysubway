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
 * 환승역 후보가 여럿이면 정차 역 수 합이 가장 적은 쪽이다(비기면 [plans] 가 모두 돌려준다).
 * 환승 걸음 시간은 반영하지 않는다.
 * 환승 2회 이상은 다루지 않는다 — 그런 경로는 null.
 */
object TransferPlanner {

    /**
     * 역 이름은 같지만 서로 다른 역이라 갈아탈 수 없는 쌍. 노선 데이터는 이름으로 환승역을 찾으므로
     * 여기서 걸러낸다. (노선 이름, 노선 이름 순서는 상관없다)
     */
    private val NOT_A_TRANSFER = setOf(
        Triple("양평", "5호선", "경의중앙선"), // 영등포구 양평과 양평군 양평 — 40km 떨어져 있다
        Triple("신촌", "2호선", "경의중앙선"), // 경의중앙선 신촌역은 2호선 신촌역과 따로 있는 역이다
    )

    private fun isRealTransfer(station: String, a: String, b: String): Boolean =
        Triple(station.stationDisplayName, a, b) !in NOT_A_TRANSFER &&
            Triple(station.stationDisplayName, b, a) !in NOT_A_TRANSFER

    fun plan(lines: List<SubwayLine>, start: String, dest: String): TransferPlan? =
        plans(lines, start, dest).firstOrNull()

    /**
     * 정차 역 수 합이 가장 적은 환승 경로들. 같은 값으로 비기는 후보가 여럿이면 모두 돌려준다 —
     * 어느 쪽이 나은지는 칸·문 정보가 있는지에 달려 있어 호출하는 쪽이 고른다.
     */
    fun plans(lines: List<SubwayLine>, start: String, dest: String): List<TransferPlan> {
        val best = ArrayList<Candidate>()
        var bestCost = Int.MAX_VALUE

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
                        if (!isRealTransfer(transfer, first.name, second.name)) continue
                        val transferInSecond = secondRoute.stations.indexOf(transfer)
                        if (transferInSecond < 0) continue

                        val cost = stops(firstRoute, startIndex, firstRoute.stations.indexOf(transfer)) +
                            stops(secondRoute, transferInSecond, destIndex)
                        if (cost < bestCost) {
                            best.clear()
                            bestCost = cost
                        }
                        if (cost == bestCost) {
                            best.add(Candidate(cost, first, firstRoute, second, secondRoute, transfer))
                        }
                    }
                }
            }
        }

        return best.mapNotNull { found ->
            val fromLeg = leg(found.first, found.firstRoute, start, found.transfer) ?: return@mapNotNull null
            val toLeg = leg(found.second, found.secondRoute, found.transfer, dest) ?: return@mapNotNull null
            TransferPlan(fromLeg, toLeg)
        }.distinctBy { it.station to it.toLeg.subwayId }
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
