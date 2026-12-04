package com.hvboq.savingswidget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.widget.SavingsWidgetContent
import com.hvboq.savingswidget.widget.SavingsWidgetTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * 위젯을 실제 RemoteViews로 만들어 앱 내부 저장소(files/snapshots)에 PNG로 저장한다.
 * CI(scripts/widget-snapshots.sh)가 이 파일들을 꺼내 아티팩트로 올린다.
 */
@RunWith(AndroidJUnit4::class)
class WidgetSnapshotTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private val sample = Savings(
        id = "sample",
        name = "청년 적금",
        startDate = LocalDate.of(2026, 1, 10),
        maturityDate = LocalDate.of(2027, 1, 10),
        currentAmount = 11_000_000,
        currentAmountDate = LocalDate.of(2026, 12, 4),
        monthlyAmount = 1_000_000,
        finalAmount = 12_300_000,
        interestRate = 4.5,
    )
    private val today = LocalDate.of(2026, 12, 4)

    private data class Case(val name: String, val size: DpSize, val savings: Savings?, val today: LocalDate)

    /** 저장소 대신 고정 데이터를 그리는 테스트용 위젯 */
    private class FixedWidget(private val savings: Savings?, private val today: LocalDate) : GlanceAppWidget() {
        override val sizeMode: SizeMode = SizeMode.Exact

        override suspend fun provideGlance(context: Context, id: GlanceId) {
            provideContent {
                SavingsWidgetTheme { SavingsWidgetContent(savings, today) }
            }
        }
    }

    @Test
    fun captureWidgetSnapshots() = runBlocking {
        val cases = listOf(
            Case("small", DpSize(170.dp, 170.dp), sample, today),
            Case("wide", DpSize(340.dp, 170.dp), sample, today),
            Case("row", DpSize(260.dp, 70.dp), sample, today),
            Case("matured", DpSize(170.dp, 170.dp), sample, LocalDate.of(2027, 1, 10)),
            Case("empty", DpSize(170.dp, 170.dp), null, today),
        )
        val outDir = File(context.filesDir, "snapshots").apply {
            deleteRecursively()
            mkdirs()
        }

        for (night in listOf(false, true)) {
            val themed = context.withNightMode(night)
            for (case in cases) {
                val views = FixedWidget(case.savings, case.today).compose(themed, size = case.size)
                val bitmap = render(themed, views, case.size, night)
                val file = File(outDir, "${case.name}-${if (night) "dark" else "light"}.png")
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                assertTrue("${file.name} is empty", file.length() > 0)
            }
        }
    }

    private fun Context.withNightMode(night: Boolean): Context {
        val config = Configuration(resources.configuration)
        val mode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
        return createConfigurationContext(config)
    }

    /** 홈 화면처럼 배경 위에 둥근 모서리로 잘라 그린다. */
    private fun render(context: Context, views: RemoteViews, size: DpSize, night: Boolean): Bitmap {
        val density = context.resources.displayMetrics.density
        val width = (size.width.value * density).roundToInt()
        val height = (size.height.value * density).roundToInt()
        val margin = (16 * density).roundToInt()
        val radius = 20 * density

        lateinit var bitmap: Bitmap
        instrumentation.runOnMainSync {
            val view = views.apply(context, FrameLayout(context))
            view.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, width, height)

            bitmap = Bitmap.createBitmap(width + margin * 2, height + margin * 2, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(if (night) Color.rgb(32, 33, 36) else Color.rgb(214, 220, 228))
            canvas.translate(margin.toFloat(), margin.toFloat())
            canvas.clipPath(
                Path().apply {
                    addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, Path.Direction.CW)
                },
            )
            view.draw(canvas)
        }
        return bitmap
    }
}
