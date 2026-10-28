package com.seungsu.ohmysubway

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.view.View
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.seungsu.ohmysubway.widget.ArrivalWidgetReceiver
import com.seungsu.ohmysubway.widget.ArrivalWidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 위젯을 여러 크기로 비트맵에 그려 PNG 로 남긴다 — 홈 화면에 올리지 않고 눈으로 확인하기 위한 도구.
 * 런처 위젯 고정 창은 런처·API 마다 달라 자동화가 자주 막히고, `am instrument` 는 앱 프로세스를
 * 다시 시작해 손으로 띄운 설정 화면을 닫아버린다. 이 방법은 둘 다 피한다.
 *
 * 결과: `/sdcard/Android/data/com.seungsu.ohmysubway/files/widget_<구간>_<크기>.png`
 * 구간 지정: `-e start 영등포 -e dest 문래 [-e spot 7-3]` (없으면 아래 기본: 환승 / 직통, 각각 내릴 자리 없음·있음)
 */
@RunWith(AndroidJUnit4::class)
class WidgetRenderCaptureTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun 위젯을_크기별로_그려_파일로_남긴다() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val cases = if (args.getString("start") != null && args.getString("dest") != null) {
            listOf(Case("custom", args.getString("start")!!, args.getString("dest")!!, args.getString("spot") ?: ""))
        } else {
            listOf(
                Case("transfer", "영등포", "문래"),
                Case("transfer_spot", "영등포", "문래", "7-3"),
                Case("direct", "강남", "성수"),
                Case("direct_spot", "강남", "성수", "계단 앞 4-1"),
            )
        }
        // narrow = 2×1 최소 폭(160dp)
        val sizes = listOf(
            "2x1" to (250 to 110),
            "narrow" to (160 to 110),
            "wide" to (320 to 150),
            "compact" to (250 to 70),
        )

        for ((name, start, dest, spot) in cases) {
            val host = AppWidgetHost(context, HOST_ID)
            val id = host.allocateAppWidgetId()
            AppWidgetManager.getInstance(context)
                .bindAppWidgetIdIfAllowed(id, ComponentName(context, ArrivalWidgetReceiver::class.java))
            ArrivalWidgetUpdater.configure(
                context,
                GlanceAppWidgetManager(context).getGlanceIdBy(id),
                start,
                dest,
                preferredSpot = spot,
            )
            delay(RENDER_SETTLE_MS)

            val info = AppWidgetManager.getInstance(context).getAppWidgetInfo(id)
            val density = context.resources.displayMetrics.density
            for ((sizeName, size) in sizes) {
                val (wDp, hDp) = size
                val w = (wDp * density).toInt()
                val h = (hDp * density).toInt()
                // 위젯 크기는 id 의 옵션이고, 바뀌면 위젯이 비동기로 다시 그려진다. 뷰를 만들기 전에 옵션을
                // 바꾸고 기다리지 않으면 이전 크기의 그림이 이 크기 이름으로 저장된다.
                AppWidgetManager.getInstance(context).updateAppWidgetOptions(
                    id,
                    Bundle().apply {
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wDp)
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, wDp)
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, hDp)
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, hDp)
                    },
                )
                delay(RESIZE_SETTLE_MS)
                val view = host.createView(context, id, info)
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
                )
                view.layout(0, 0, w, h)
                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                Canvas(bitmap).also { it.drawColor(Color.parseColor("#DDDDDD")); view.draw(it) }
                File(context.getExternalFilesDir(null)!!, "widget_${name}_$sizeName.png")
                    .outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            host.deleteAppWidgetId(id)
        }
    }

    private data class Case(val name: String, val start: String, val dest: String, val spot: String = "")

    companion object {
        private const val HOST_ID = 3000
        private const val RENDER_SETTLE_MS = 2_500L
        private const val RESIZE_SETTLE_MS = 2_000L
    }
}
