package com.seungsu.ohmysubway

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.seungsu.ohmysubway.widget.ArrivalWidgetData
import com.seungsu.ohmysubway.widget.ArrivalWidgetReceiver
import com.seungsu.ohmysubway.widget.ArrivalWidgetUpdater
import com.seungsu.ohmysubway.widget.WidgetAppearance
import com.seungsu.ohmysubway.widget.WidgetArrivalItem
import com.seungsu.ohmysubway.widget.config.ArrivalWidgetConfigActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 이미 놓인 위젯을 다시 설정(길게 눌러 설정)할 때: 기존 값이 미리 채워지고, 저장해도 받아둔 도착정보가 남는다.
 * 런처의 길게 누르기 대신 같은 인텐트(EXTRA_APPWIDGET_ID)로 설정 화면을 직접 연다.
 */
@RunWith(AndroidJUnit4::class)
class WidgetReconfigureUiTest {

    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var device: UiDevice
    private lateinit var host: AppWidgetHost
    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    @Before
    fun setUp() = runBlocking {
        device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        host = AppWidgetHost(context, HOST_ID)
        appWidgetId = host.allocateAppWidgetId()
        assertTrue(
            "위젯 바인딩 실패 — appwidget grantbind 필요",
            AppWidgetManager.getInstance(context)
                .bindAppWidgetIdIfAllowed(appWidgetId, ComponentName(context, ArrivalWidgetReceiver::class.java)),
        )
        // 네트워크 없이 "이미 설정돼 도착정보를 받아둔" 위젯을 만든다(방금 받은 것으로 해서 저장 후 다시 조회하지 않게).
        val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
        updateAppWidgetState(context, glanceId) { prefs ->
            prefs[ArrivalWidgetData.PREF_KEY] = EXISTING.copy(updatedAtMillis = System.currentTimeMillis()).encode()
        }
        Unit
    }

    @After
    fun tearDown() {
        if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) host.deleteAppWidgetId(appWidgetId)
    }

    @Test
    fun 다시_설정하면_기존_값이_채워지고_저장해도_도착정보가_남는다() {
        context.startActivity(
            Intent(context, ArrivalWidgetConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        assertTrue("설정 화면이 떠야 한다", device.wait(Until.hasObject(By.text("지하철 위젯 설정")), TIMEOUT_MS))

        // 미리 채워진 값: 역 두 개와 내릴 자리
        assertTrue("시작역이 채워져야 한다", device.wait(Until.hasObject(By.text("영등포")), TIMEOUT_MS))
        assertTrue("도착역이 채워져야 한다", device.hasObject(By.text("문래")))
        val spotField = device.wait(Until.findObject(By.text("7-3")), TIMEOUT_MS)
        assertNotNull("내릴 자리가 채워져야 한다", spotField)
        assertTrue("환승 안내도 다시 보여야 한다", device.wait(Until.hasObject(By.textContains("신도림에서 2호선")), TIMEOUT_MS))

        spotField.text = "4-1"
        device.waitForIdle()
        StationPickerRobot(device).screenshot("widget_reconfigure.png")
        device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 1f)
        device.waitForIdle()
        // 다시 설정에서는 "위젯 추가" 가 아니라 "저장"
        val save = device.wait(Until.findObject(By.text("저장")), TIMEOUT_MS)
        assertNotNull("저장 버튼을 찾아야 한다", save)
        assertTrue("위젯 추가 버튼은 없어야 한다", !device.hasObject(By.text("위젯 추가")))
        save.click()

        val saved = awaitSpot("4-1")
        assertEquals("4-1", saved.preferredSpot)
        assertEquals("영등포", saved.startStation)
        assertEquals("문래", saved.destinationStation)
        assertEquals(EXISTING.appearance, saved.appearance)
        assertEquals("받아둔 도착정보가 남아야 한다", EXISTING.arrivals, saved.arrivals)
        assertEquals("환승 안내가 남아야 한다", "신도림 2호선 환승", saved.transfer?.summary())
    }

    private fun awaitSpot(spot: String): ArrivalWidgetData = runBlocking {
        val glanceId = GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId)
        var last = ArrivalWidgetData()
        repeat(POLL_ATTEMPTS) {
            last = ArrivalWidgetUpdater.readData(context, glanceId)
            if (last.preferredSpot == spot) return@runBlocking last
            delay(POLL_INTERVAL_MS)
        }
        last
    }

    companion object {
        private const val HOST_ID = 2049
        private const val TIMEOUT_MS = 5_000L
        private const val POLL_ATTEMPTS = 20
        private const val POLL_INTERVAL_MS = 500L

        private val EXISTING = ArrivalWidgetData(
            startStation = "영등포",
            destinationStation = "문래",
            arrivals = listOf(WidgetArrivalItem(lineName = "1호선", message = "3분 후", terminalStation = "구로")),
            transfer = com.seungsu.ohmysubway.widget.WidgetTransfer(station = "신도림", toLineName = "2호선"),
            appearance = WidgetAppearance(backgroundArgb = 0xFF00A84D.toInt(), backgroundAlpha = 0.6f),
            preferredSpot = "7-3",
        )
    }
}
