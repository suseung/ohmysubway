package com.seungsu.ohmysubway.domain.model

sealed interface DirectedArrivals {

    /** 시작역과 도착역이 같은 노선으로 이어져 있지 않음 */
    data object NotConnected : DirectedArrivals

    data class Success(
        val startStation: String,
        val destinationStation: String,
        val arrivals: List<DirectedArrival>,
        /**
         * 두 역이 한 노선으로 이어지지 않아 환승 1회가 필요한 경우의 환승 안내. 직통이면 null.
         * 이때 [arrivals] 는 시작역에서 환승역 방향으로 가는 열차다.
         */
        val transfer: TransferGuide? = null,
    ) : DirectedArrivals
}

data class DirectedArrival(
    val lineName: String,
    val arrival: Arrival,
)
