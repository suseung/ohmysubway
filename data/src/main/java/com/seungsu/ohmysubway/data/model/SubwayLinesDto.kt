package com.seungsu.ohmysubway.data.model

import kotlinx.serialization.Serializable

@Serializable
data class SubwayLinesDto(
    val lines: List<SubwayLineDto> = emptyList(),
)

@Serializable
data class SubwayLineDto(
    val subwayId: String,
    val name: String,
    val routes: List<SubwayRouteDto> = emptyList(),
)

@Serializable
data class SubwayRouteDto(
    val name: String,
    val circular: Boolean = false,
    val stations: List<String> = emptyList(),
)

/** `fast_transfer.json` — tools/gen_fast_transfer.py 가 만든다. 행 = [노선, 역, 종착역, 환승선, 환승이후역, 환승기점역, 칸, 문] */
@Serializable
data class FastTransferDto(
    val entries: List<List<kotlinx.serialization.json.JsonPrimitive>> = emptyList(),
)
