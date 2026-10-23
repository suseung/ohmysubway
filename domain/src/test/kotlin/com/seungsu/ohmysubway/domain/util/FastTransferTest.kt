package com.seungsu.ohmysubway.domain.util

import com.seungsu.ohmysubway.domain.model.CarDoor
import com.seungsu.ohmysubway.domain.model.FastTransferEntry
import com.seungsu.ohmysubway.domain.model.SubwayLine
import com.seungsu.ohmysubway.domain.model.SubwayRoute
import com.seungsu.ohmysubway.domain.model.TransferGuide
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 앱에 실제로 들어가는 자산(노선·빠른 환승 JSON)으로 환승 경로와 칸·문 선택을 검증한다. */
class FastTransferTest {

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

    private val entries: List<FastTransferEntry> = Json.parseToJsonElement(File(assets, "fast_transfer.json").readText())
        .jsonObject.getValue("entries").jsonArray.map { row ->
            val c = row.jsonArray
            FastTransferEntry(
                line = c[0].jsonPrimitive.content, station = c[1].jsonPrimitive.content,
                terminal = c[2].jsonPrimitive.content, toLine = c[3].jsonPrimitive.content,
                afterStation = c[4].jsonPrimitive.content, origin = c[5].jsonPrimitive.content,
                car = c[6].jsonPrimitive.int, door = c[7].jsonPrimitive.int,
            )
        }

    /** 앱(GetDirectedArrivalsUseCase)과 같은 순서: 비기는 후보 중 칸·문이 가장 잘 정해지는 쪽 */
    private fun guide(start: String, dest: String): TransferGuide? =
        FastTransferResolver.chooseBest(entries, lines, TransferPlanner.plans(lines, start, dest))?.second

    @Test
    fun 직통으로_이어지는_두_역은_직통_방향이_먼저_잡힌다() {
        // 유스케이스는 직통 방향을 먼저 보고, 없을 때만 환승 경로를 찾는다.
        assertTrue(DirectionResolver.resolve(lines, "영등포", "구로").isNotEmpty())
        // 노선이 달라 직통이 없는 역은 환승 경로가 있다.
        assertTrue(DirectionResolver.resolve(lines, "영등포", "문래").isEmpty())
        assertNotNull(TransferPlanner.plan(lines, "영등포", "문래"))
    }

    @Test
    fun 신도림_1호선에서_인천_신창_쪽으로_가면_6_2() {
        val plan = TransferPlanner.plan(lines, "영등포", "문래")!!
        assertEquals("신도림", plan.station)
        assertEquals("1호선", plan.fromLeg.lineName)
        assertEquals("2호선", plan.toLeg.lineName)
        assertEquals(listOf(CarDoor(6, 2)), guide("영등포", "문래")!!.carDoors)
    }

    @Test
    fun 신도림_1호선에서_소요산_쪽으로_가면_5_1() {
        val g = guide("구로", "문래")!!
        assertEquals("신도림", g.station)
        assertEquals(listOf(CarDoor(5, 1)), g.carDoors)
        assertTrue(g.directionKnown)
    }

    @Test
    fun 사당은_갈아탄_뒤_방향에_따라_칸이_갈린다() {
        // 4호선 남태령 → 사당(당고개 방향) → 2호선 낙성대 / 방배
        assertEquals(listOf(CarDoor(4, 2)), guide("남태령", "낙성대")!!.carDoors)
        assertEquals(listOf(CarDoor(10, 4)), guide("남태령", "방배")!!.carDoors)
    }

    @Test
    fun 원본이_방향을_안_적은_시청은_두_값을_모두_돌려주고_확정이라_하지_않는다() {
        val g = guide("종각", "을지로입구")!!
        assertEquals("시청", g.station)
        assertEquals(listOf(CarDoor(1, 1), CarDoor(10, 4)), g.carDoors)
        assertEquals(false, g.directionKnown)
    }

    @Test
    fun 지선_열차는_종착역이_환승역인_행을_쓴다() {
        // 2호선 신정지선 도림천 → 신도림(지선 종점) → 1호선 구로
        val g = guide("도림천", "구로")!!
        assertEquals("신도림", g.station)
        assertEquals(listOf(CarDoor(4, 1)), g.carDoors)
    }

    @Test
    fun 환승이_두_번_필요하면_경로가_없다() {
        // 우이신설선 → (신설동) 1호선 → (청량리) 경춘선: 한 번 갈아타서는 닿지 않는다
        assertTrue(DirectionResolver.resolve(lines, "북한산우이", "춘천").isEmpty())
        assertNull(TransferPlanner.plan(lines, "북한산우이", "춘천"))
    }

    @Test
    fun 데이터에_없는_환승역은_null() {
        // 원본에 없는 (노선, 역, 환승선) 조합은 칸을 지어내지 않는다
        val plan = TransferPlanner.plan(lines, "영등포", "문래")!!
        assertNull(FastTransferResolver.resolve(emptyList(), lines, plan))
    }

    @Test
    fun 서울역은_원본의_서울역과_노선데이터의_서울이_이어진다() {
        // 원본은 '서울역', 노선 데이터(API)는 '서울' — 이름이 안 맞으면 칸 정보가 통째로 빠진다
        val g = guide("시청", "공덕")!!
        assertEquals("서울", g.station)
        assertEquals("공항철도", g.toLineName)
        assertTrue("서울역 칸·문이 있어야 한다", g.carDoors.isNotEmpty())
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
    fun 정차역수가_같은_후보는_칸이_정해지는_쪽을_고른다() {
        // 소요산 → 문래: 시청(방향 모름 1-1 또는 10-4)과 신도림(6-2)이 비긴다
        val plans = TransferPlanner.plans(lines, "소요산", "문래")
        assertTrue("비기는 후보가 여럿이어야 이 테스트가 의미 있다", plans.size > 1)
        val g = guide("소요산", "문래")!!
        assertEquals("신도림", g.station)
        assertEquals(listOf(CarDoor(6, 2)), g.carDoors)
    }

    @Test
    fun 같은_이후역에도_칸이_갈리면_갈아탄_열차의_방면으로_좁힌다() {
        // 6호선 보문 → 우이신설선: 원본에 같은 이후 역(성신여대입구)이 기점(북한산우이/신설동)별로 3-4 / 5-4
        val g = guide("석계", "성신여대입구")!!
        assertEquals("보문", g.station)
        assertEquals(listOf(CarDoor(3, 4)), g.carDoors)
        assertTrue(g.directionKnown)
    }

    @Test
    fun 칸이_둘_이상_남으면_확정이라고_하지_않는다() {
        // 건대입구의 2호선 종착역(시청/충정로)은 순환선에서 같은 방향으로 읽혀 어느 쪽 칸인지 모른다
        val g = guide("잠실", "어린이대공원(세종대)")!!
        assertEquals("건대입구", g.station)
        assertEquals(listOf(CarDoor(3, 2), CarDoor(7, 3)), g.carDoors)
        assertEquals(false, g.directionKnown)
    }

    @Test
    fun 비기는_후보_중_방향이_모호한_역보다_정해지는_역을_고른다() {
        // 왕십리 → 어린이대공원(세종대): 건대입구(3-2 또는 7-3)와 군자(8-4)가 비긴다
        val g = guide("왕십리", "어린이대공원(세종대)")!!
        assertEquals("군자", g.station)
        assertEquals(listOf(CarDoor(8, 4)), g.carDoors)
    }

    @Test
    fun 모든_환승_구간에서_안내_규칙이_지켜진다() {
        // 확정(directionKnown)은 칸·문이 정확히 하나일 때만, 후보는 둘까지, 이름만 같은 가짜 환승역은 없다
        val stations = lines.flatMap { l -> l.routes.flatMap { it.stations } }.distinct()
        var checked = 0
        for ((i, a) in stations.withIndex()) {
            for ((j, b) in stations.withIndex()) {
                if (a == b || (i * 31 + j) % SWEEP_STRIDE != 0) continue
                if (DirectionResolver.resolve(lines, a, b).isNotEmpty()) continue
                val plans = TransferPlanner.plans(lines, a, b)
                assertTrue("$a → $b: 가짜 환승역", plans.none { it.station == "양평" && it.toLeg.lineName != it.fromLeg.lineName && setOf(it.fromLeg.lineName, it.toLeg.lineName) == setOf("5호선", "경의중앙선") })
                val g = guide(a, b) ?: continue
                checked++
                assertTrue("$a → $b: 칸 후보가 너무 많다 ${g.carDoors}", g.carDoors.size <= 2)
                assertEquals("$a → $b: 확정 표시 ${g.carDoors}", g.carDoors.size == 1, g.directionKnown)
            }
        }
        assertTrue("검사한 구간이 충분히 많아야 한다: $checked", checked > 1000)
    }

    private companion object {
        const val SWEEP_STRIDE = 53
    }
}
