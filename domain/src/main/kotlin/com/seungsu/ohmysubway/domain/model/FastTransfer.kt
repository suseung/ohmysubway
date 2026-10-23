package com.seungsu.ohmysubway.domain.model

/**
 * 국토교통부 '철도역 빠른 환승 정보' 한 행.
 * [line] 노선의 [station] 에서 [terminal] 방향 열차를 타고 도착했을 때, [toLine] 의
 * [afterStation] 방향으로 갈아타려면 [car] 번째 칸 [door] 번 문에서 내리는 게 가장 가깝다.
 *
 * 역명은 원본 표기 그대로다(병기 포함). 비교할 때는 `stationDisplayName` 으로 맞춘다.
 * [terminal] 이 빈 값이면 원본이 열차 방향을 적지 않은 행이다(서울교통공사 1호선 일부).
 * [origin] 은 갈아탄 열차의 방면 종점(환승기점역). 보통 [afterStation] 과 같은 방향 정보지만
 * 같은 이후 역에 기점만 달라 칸이 갈리는 행이 있다(보문 6호선→우이신설선).
 */
data class FastTransferEntry(
    val line: String,
    val station: String,
    val terminal: String,
    val toLine: String,
    val afterStation: String,
    val origin: String,
    val car: Int,
    val door: Int,
)

data class CarDoor(val car: Int, val door: Int) : Comparable<CarDoor> {
    override fun compareTo(other: CarDoor) = compareValuesBy(this, other, { it.car }, { it.door })

    /** "5-1" — 5번째 칸 1번 문 */
    override fun toString() = "$car-$door"
}

/**
 * 환승역에서 어디로 내리면 되는지.
 *
 * @param carDoors 내릴 위치. 둘이면 하나로 못 좁힌 경우다. 비어 있으면 칸 정보를 모른다.
 * @param directionKnown false 면 [carDoors] 중 어느 쪽인지 모른다 — 화면에서 확정처럼 보이게 하지 않는다.
 *   칸·문이 정확히 하나일 때만 true 다.
 */
data class TransferGuide(
    val station: String,
    val toLineName: String,
    val carDoors: List<CarDoor>,
    val directionKnown: Boolean,
)
