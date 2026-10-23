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
                afterStation = c[4].jsonPrimitive.content, car = c[5].jsonPrimitive.int, door = c[6].jsonPrimitive.int,
            )
        }

    private fun guide(start: String, dest: String): TransferGuide? {
        val plan = TransferPlanner.plan(lines, start, dest) ?: return null
        return FastTransferResolver.resolve(entries, lines, plan)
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
}
