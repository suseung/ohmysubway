package com.seungsu.ohmysubway.domain.util

import com.seungsu.ohmysubway.domain.model.SubwayLine
import com.seungsu.ohmysubway.domain.model.SubwayRoute
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 앱에 실제로 들어가는 노선 자산(subway_lines.json)으로 환승 1회 경로 찾기를 검증한다. */
class TransferPlannerTest {

    private val assets = File("../data/src/main/assets")

    private val lines: List<SubwayLine> = Json.parseToJsonElement(File(assets, "subway_lines.json").readText())
        .jsonObject.getValue("lines").jsonArray.map { line ->
            val obj = line.jsonObject
            SubwayLine(
                subwayId = obj.getValue("subwayId").jsonPrimitive.content,
                name = obj.getValue("name").jsonPrimitive.content,
                routes = obj.getValue("routes").jsonArray.map { route ->
                    val r = route.jsonObject
                    SubwayRoute(
                        name = r.getValue("name").jsonPrimitive.content,
                        circular = r["circular"]?.jsonPrimitive?.content == "true",
                        stations = r.getValue("stations").jsonArray.map { it.jsonPrimitive.content },
                    )
                },
            )
        }

    @Test
    fun 직통으로_이어지는_두_역은_직통_방향이_먼저_잡힌다() {
        // 유스케이스는 직통 방향을 먼저 보고, 없을 때만 환승 경로를 찾는다.
        assertTrue(DirectionResolver.resolve(lines, "영등포", "구로").isNotEmpty())
        // 노선이 달라 직통이 없는 역은 환승 경로가 있다.
        assertTrue(DirectionResolver.resolve(lines, "영등포", "문래").isEmpty())
        assertNotNull(TransferPlanner.plan(lines, "영등포", "문래"))
    }

    @Test
    fun 영등포에서_문래는_신도림에서_2호선으로_갈아탄다() {
        val plan = TransferPlanner.plan(lines, "영등포", "문래")!!
        assertEquals("신도림", plan.station)
        assertEquals("1호선", plan.fromLeg.lineName)
        assertEquals("2호선", plan.toLeg.lineName)
    }

    @Test
    fun 사당에서_4호선에서_2호선으로_갈아탄다() {
        val plan = TransferPlanner.plan(lines, "남태령", "낙성대")!!
        assertEquals("사당", plan.station)
        assertEquals("4호선", plan.fromLeg.lineName)
        assertEquals("2호선", plan.toLeg.lineName)
    }

    @Test
    fun 환승이_두_번_필요하면_경로가_없다() {
        // 우이신설선 → (신설동) 1호선 → (청량리) 경춘선: 한 번 갈아타서는 닿지 않는다
        assertTrue(DirectionResolver.resolve(lines, "북한산우이", "춘천").isEmpty())
        assertNull(TransferPlanner.plan(lines, "북한산우이", "춘천"))
    }

    @Test
    fun 서울역_공항철도_환승을_찾는다() {
        val plan = TransferPlanner.plan(lines, "시청", "공덕")!!
        assertEquals("서울", plan.station.stationDisplayName)
        assertEquals("공항철도", plan.toLeg.lineName)
    }

    @Test
    fun 이름만_같은_다른_역은_환승역으로_잡지_않는다() {
        // 5호선 양평(영등포구) ≠ 경의중앙선 양평(양평군), 2호선 신촌 ≠ 경의중앙선 신촌
        val viaYangpyeong = TransferPlanner.plans(lines, "여의도", "용문")
        assertTrue(viaYangpyeong.isNotEmpty())
        assertTrue(viaYangpyeong.none { it.station == "양평" })
        assertTrue(TransferPlanner.plans(lines, "이대", "홍대입구").none { it.station == "신촌" && it.toLeg.lineName == "경의중앙선" })
    }

    @Test
    fun 모든_환승_구간에_가짜_환승역이_없다() {
        val stations = lines.flatMap { l -> l.routes.flatMap { it.stations } }.distinct()
        var checked = 0
        for ((i, a) in stations.withIndex()) {
            for ((j, b) in stations.withIndex()) {
                if (a == b || (i * 31 + j) % SWEEP_STRIDE != 0) continue
                if (DirectionResolver.resolve(lines, a, b).isNotEmpty()) continue
                val plans = TransferPlanner.plans(lines, a, b)
                if (plans.isEmpty()) continue
                checked++
                assertTrue(
                    "$a → $b: 가짜 환승역",
                    plans.none { setOf(it.fromLeg.lineName, it.toLeg.lineName) == setOf("5호선", "경의중앙선") && it.station == "양평" },
                )
                assertTrue("$a → $b: 갈아타는 노선이 같다", plans.all { it.fromLeg.subwayId != it.toLeg.subwayId })
            }
        }
        assertTrue("검사한 구간이 충분히 많아야 한다: $checked", checked > 1000)
    }

    private companion object {
        const val SWEEP_STRIDE = 53
    }
}
