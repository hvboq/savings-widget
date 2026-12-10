package com.hvboq.savingswidget

import android.content.Context
import android.content.Intent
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
import com.hvboq.savingswidget.widget.SavingsPortfolioWidgetContent
import com.hvboq.savingswidget.widget.SavingsWidgetContent
import com.hvboq.savingswidget.widget.SavingsWidgetTheme
import com.hvboq.savingswidget.widget.portfolioDeepLinkUri
import com.hvboq.savingswidget.widget.savingsDeepLinkUri
import com.hvboq.savingswidget.widget.widgetDeepLinkIntent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
    private val secondSample = Savings(
        id = "home",
        name = "우리 집 마련",
        startDate = LocalDate.of(2026, 7, 1),
        maturityDate = LocalDate.of(2027, 7, 1),
        currentAmount = 3_000_000,
        currentAmountDate = LocalDate.of(2026, 12, 4),
        monthlyAmount = 500_000,
        finalAmount = 6_100_000,
        interestRate = 3.8,
    )
    private val maturedSample = Savings(
        id = "trip",
        name = "여행 적금",
        startDate = LocalDate.of(2025, 11, 1),
        maturityDate = LocalDate.of(2026, 11, 1),
        currentAmount = 1_200_000,
        currentAmountDate = LocalDate.of(2026, 11, 1),
        monthlyAmount = 100_000,
        finalAmount = 1_225_000,
        interestRate = 4.0,
    )
    private val today = LocalDate.of(2026, 12, 4)

    private sealed interface Case {
        val name: String
        val size: DpSize
        val today: LocalDate

        data class Single(
            override val name: String,
            override val size: DpSize,
            val savings: Savings?,
            override val today: LocalDate,
        ) : Case

        data class Portfolio(
            override val name: String,
            override val size: DpSize,
            val items: List<Savings>,
            override val today: LocalDate,
        ) : Case
    }

    /** 저장소 대신 고정 데이터를 그리는 테스트용 위젯 */
    private class FixedWidget(private val case: Case) : GlanceAppWidget() {
        override val sizeMode: SizeMode = SizeMode.Exact

        override suspend fun provideGlance(context: Context, id: GlanceId) {
            val fontScale = context.resources.configuration.fontScale
            provideContent {
                SavingsWidgetTheme {
                    when (case) {
                        is Case.Single -> SavingsWidgetContent(case.savings, case.today, fontScale = fontScale)
                        is Case.Portfolio -> SavingsPortfolioWidgetContent(case.items, case.today, fontScale = fontScale)
                    }
                }
            }
        }
    }

    @Test
    fun captureWidgetSnapshots() = runBlocking {
        val portfolioItems = listOf(sample, secondSample, maturedSample)
        val cases = listOf(
            Case.Single("small", DpSize(170.dp, 170.dp), sample, today),
            Case.Single("wide", DpSize(340.dp, 170.dp), sample, today),
            Case.Single("row", DpSize(260.dp, 70.dp), sample, today),
            Case.Single("matured", DpSize(170.dp, 170.dp), sample, LocalDate.of(2027, 1, 10)),
            Case.Single("empty", DpSize(170.dp, 170.dp), null, today),
            Case.Portfolio("portfolio-small", DpSize(170.dp, 170.dp), portfolioItems, today),
            Case.Portfolio("portfolio-wide", DpSize(340.dp, 170.dp), portfolioItems, today),
            Case.Portfolio("portfolio-row", DpSize(260.dp, 70.dp), portfolioItems, today),
            Case.Portfolio("portfolio-matured", DpSize(170.dp, 170.dp), listOf(maturedSample), today),
            Case.Portfolio("portfolio-empty", DpSize(170.dp, 170.dp), emptyList(), today),
        )
        val outDir = File(context.filesDir, "snapshots").apply {
            deleteRecursively()
            mkdirs()
        }

        for (night in listOf(false, true)) {
            val themed = context.withNightMode(night)
            for (case in cases) {
                val views = FixedWidget(case).compose(themed, size = case.size)
                val bitmap = render(themed, views, case.size, night)
                val file = File(outDir, "${case.name}-${if (night) "dark" else "light"}.png")
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                assertTrue("${file.name} is empty", file.length() > 0)
            }
        }
    }

    @Test
    fun deepLinkIntents_buildExpectedActionsFlagsAndEncodedUris() {
        val expectedFlags = Intent.FLAG_ACTIVITY_NEW_TASK or
            Intent.FLAG_ACTIVITY_CLEAR_TOP or
            Intent.FLAG_ACTIVITY_SINGLE_TOP

        val emptyIntent = widgetDeepLinkIntent(context, savingsDeepLinkUri(null))
        assertEquals(Intent.ACTION_VIEW, emptyIntent.action)
        assertEquals("savingswidget://add", emptyIntent.dataString)
        assertEquals(MainActivity::class.java.name, emptyIntent.component?.className)
        assertEquals(expectedFlags, emptyIntent.flags)

        val savingsIntent = widgetDeepLinkIntent(context, savingsDeepLinkUri("적금/1? #"))
        assertEquals(Intent.ACTION_VIEW, savingsIntent.action)
        assertTrue(savingsIntent.dataString!!.startsWith("savingswidget://savings/"))
        assertTrue(savingsIntent.dataString!!.contains("%2F"))
        assertEquals(MainActivity::class.java.name, savingsIntent.component?.className)
        assertEquals(expectedFlags, savingsIntent.flags)

        val portfolioIntent = widgetDeepLinkIntent(context, portfolioDeepLinkUri(isEmpty = false))
        assertEquals("savingswidget://portfolio", portfolioIntent.dataString)
        val portfolioEmptyIntent = widgetDeepLinkIntent(context, portfolioDeepLinkUri(isEmpty = true))
        assertEquals("savingswidget://add", portfolioEmptyIntent.dataString)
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
        val radius = 22 * density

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
            canvas.drawColor(if (night) Color.BLACK else Color.rgb(242, 242, 247))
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
