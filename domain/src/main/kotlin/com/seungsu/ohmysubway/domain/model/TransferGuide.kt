package com.seungsu.ohmysubway.domain.model

/** 환승 1회가 필요할 때 어디서([station]) 무슨 노선([toLineName])으로 갈아타는지. */
data class TransferGuide(
    val station: String,
    val toLineName: String,
)
