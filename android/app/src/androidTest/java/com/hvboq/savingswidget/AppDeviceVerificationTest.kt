package com.hvboq.savingswidget

import android.app.Presentation
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hvboq.savingswidget.data.SavingsRepository
import com.hvboq.savingswidget.model.Savings
import com.hvboq.savingswidget.ui.SavingsEditScreen
import com.hvboq.savingswidget.ui.SavingsFilter
import com.hvboq.savingswidget.ui.SavingsListScreen
import com.hvboq.savingswidget.ui.SavingsPortfolio
import com.hvboq.savingswidget.ui.SavingsSort
import com.hvboq.savingswidget.ui.SavingsTheme
import com.hvboq.savingswidget.widget.SavingsPortfolioWidgetReceiver
import com.hvboq.savingswidget.widget.SavingsWidgetReceiver
import com.hvboq.savingswidget.widget.WidgetUpdater
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 실제 기기(잠금 화면 해제 없이 오프스크린 포함)에서 매니페스트·저장소·위젯 갱신·Compose 렌더링을 검증한다.
 * 앱 화면 스냅샷은 위젯 스냅샷(files/snapshots)과 분리된 files/app-snapshots에 저장한다.
 */
@RunWith(AndroidJUnit4::class)
class AppDeviceVerificationTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val today = LocalDate.of(2026, 12, 6)

    private val maxAmountSavings = Savings(
        id = "max-amount",
        name = "초대형 장기 적금 13자리 테스트",
        startDate = LocalDate.of(2026, 1, 10),
        maturityDate = LocalDate.of(2027, 1, 10),
        currentAmount = 9_000_000_000_000L,
        currentAmountDate = today,
        monthlyAmount = 500_000_000L,
        finalAmount = 9_999_999_999_999L,
        interestRate = 3.125,
    )

    private val activeSavings = Savings(
        id = "emergency-fund",
        name = "비상금 적금",
        startDate = LocalDate.of(2026, 6, 15),
        maturityDate = LocalDate.of(2027, 6, 15),
        currentAmount = 3_000_000L,
        currentAmountDate = today,
        monthlyAmount = 500_000L,
        finalAmount = 6_123_660L,
        interestRate = 4.5,
    )

    private val maturedSavings = Savings(
        id = "travel-done",
        name = "여행 만기 적금",
        startDate = LocalDate.of(2025, 11, 1),
        maturityDate = LocalDate.of(2026, 11, 1),
        currentAmount = 1_200_000L,
        currentAmountDate = LocalDate.of(2026, 11, 1),
        monthlyAmount = 100_000L,
        finalAmount = 1_225_000L,
        interestRate = 4.0,
    )

    @Test
    fun manifestDeepLinksAndWidgetReceivers_areRegistered() {
        val pm = context.packageManager
        val pkg = context.packageName
        val mainActivityName = MainActivity::class.java.name

        for (uri in listOf(
            "savingswidget://add",
            "savingswidget://savings/id%2F1",
            "savingswidget://portfolio",
        )) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(pkg)
            val resolved = resolveActivityCompat(pm, intent)
            assertNotNull("딥링크 $uri 를 처리할 액티비티가 없습니다.", resolved)
            assertEquals(pkg, resolved!!.activityInfo.packageName)
            assertEquals(mainActivityName, resolved.activityInfo.name)
            assertEquals(
                "MainActivity는 singleTop이어야 합니다.",
                ActivityInfo.LAUNCH_SINGLE_TOP,
                resolved.activityInfo.launchMode,
            )
        }

        val singleReceiverName = SavingsWidgetReceiver::class.java.name
        val singleActions = listOf(
            Intent.ACTION_TIME_CHANGED, // "android.intent.action.TIME_SET"
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AppWidgetManager.ACTION_APPWIDGET_UPDATE,
        )
        for (action in singleActions) {
            val receivers = queryBroadcastReceiversCompat(pm, Intent(action).setPackage(pkg))
            assertTrue(
                "SavingsWidgetReceiver에 $action 등록이 없습니다.",
                receivers.any { it.activityInfo.name == singleReceiverName },
            )
        }

        val portfolioReceiverName = SavingsPortfolioWidgetReceiver::class.java.name
        val portfolioReceivers = queryBroadcastReceiversCompat(
            pm,
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setPackage(pkg),
        )
        assertTrue(
            "SavingsPortfolioWidgetReceiver에 APPWIDGET_UPDATE 등록이 없습니다.",
            portfolioReceivers.any { it.activityInfo.name == portfolioReceiverName },
        )
        assertNotNull(
            pm.getReceiverInfo(ComponentName(pkg, portfolioReceiverName), 0),
        )
    }

    @Test
    fun dataStoreCrudSortingAndWidgetUpdaterRefresh_succeedOnDevice() = runBlocking {
        val repo = SavingsRepository(context)
        clearRepository(repo)
        try {
            repo.upsert(activeSavings)
            repo.upsert(maxAmountSavings)
            repo.upsert(maturedSavings)

            val saved = repo.getAll()
            assertEquals(3, saved.size)
            val reloadedMax = saved.first { it.id == maxAmountSavings.id }
            assertEquals(9_999_999_999_999L, reloadedMax.finalAmount)
            assertEquals(3.125, reloadedMax.interestRate, 1e-9)

            val portfolio = SavingsPortfolio(saved, today)
            assertEquals(2, portfolio.activeCount)
            assertEquals(1, portfolio.maturedCount)
            assertEquals(
                listOf(activeSavings.id, maxAmountSavings.id, maturedSavings.id),
                portfolio.visibleEntries(SavingsFilter.All, SavingsSort.Default).map { it.savings.id },
            )
            assertEquals(
                listOf(maxAmountSavings.id, activeSavings.id, maturedSavings.id),
                portfolio.visibleEntries(SavingsFilter.All, SavingsSort.AmountHigh).map { it.savings.id },
            )
            assertEquals(
                listOf(maxAmountSavings.id, activeSavings.id, maturedSavings.id),
                portfolio.visibleEntries(SavingsFilter.All, SavingsSort.MaturitySoon).map { it.savings.id },
            )
            assertEquals(
                listOf(maturedSavings.id, maxAmountSavings.id, activeSavings.id),
                portfolio.visibleEntries(SavingsFilter.All, SavingsSort.ProgressHigh).map { it.savings.id },
            )
            assertEquals(
                listOf(maturedSavings.id),
                portfolio.visibleEntries(SavingsFilter.Matured, SavingsSort.Default).map { it.savings.id },
            )

            WidgetUpdater.refresh(context)

            repo.delete(activeSavings.id)
            val afterDelete = repo.getAll()
            assertEquals(2, afterDelete.size)
            assertTrue(afterDelete.none { it.id == activeSavings.id })

            WidgetUpdater.refresh(context)
        } finally {
            clearRepository(repo)
        }
    }

    @Test
    fun renderAppScreensOffscreenAtDeviceMetrics() {
        val dm = context.resources.displayMetrics
        val width = dm.widthPixels
        val height = dm.heightPixels
        val densityDpi = dm.densityDpi
        val expectedFontScale = context.resources.configuration.fontScale

        val outDir = File(context.filesDir, "app-snapshots").apply {
            deleteRecursively()
            mkdirs()
        }

        val filledItems = listOf(maxAmountSavings, activeSavings, maturedSavings)

        for (night in listOf(false, true)) {
            val themeSuffix = if (night) "dark" else "light"

            captureOffscreen(
                outFile = File(outDir, "01-list-empty-$themeSuffix.png"),
                width = width,
                height = height,
                densityDpi = densityDpi,
                expectedFontScale = expectedFontScale,
                night = night,
            ) {
                SavingsListScreen(
                    items = emptyList(),
                    today = today,
                    canPinWidget = true,
                    onAdd = {},
                    onEdit = {},
                    onDelete = {},
                    onPinWidget = {},
                )
            }

            captureOffscreen(
                outFile = File(outDir, "02-list-filled-$themeSuffix.png"),
                width = width,
                height = height,
                densityDpi = densityDpi,
                expectedFontScale = expectedFontScale,
                night = night,
            ) {
                SavingsListScreen(
                    items = filledItems,
                    today = today,
                    canPinWidget = true,
                    onAdd = {},
                    onEdit = {},
                    onDelete = {},
                    onPinWidget = {},
                )
            }

            captureOffscreen(
                outFile = File(outDir, "03-edit-top-small-$themeSuffix.png"),
                width = width,
                height = height,
                densityDpi = densityDpi,
                expectedFontScale = expectedFontScale,
                night = night,
            ) {
                SavingsEditScreen(
                    initial = activeSavings,
                    today = today,
                    onSave = {},
                    onDelete = {},
                    onBack = {},
                )
            }

            captureOffscreen(
                outFile = File(outDir, "04-edit-top-row-$themeSuffix.png"),
                width = width,
                height = height,
                densityDpi = densityDpi,
                expectedFontScale = expectedFontScale,
                night = night,
                interaction = { root ->
                    // 3단 세그먼트 컨트롤('한 줄' / '소형' / '와이드')의 첫 번째 세그먼트를 탭한다.
                    val density = root.resources.displayMetrics.density
                    val horizontalPadding = 20f * density
                    val segWidth = (root.width - horizontalPadding * 2f) / 3f
                    val tapX = horizontalPadding + segWidth * 0.5f
                    val tapY = (48f + 12f + 24f + 10f + 26f) * density
                    dispatchTap(root, tapX, tapY)
                },
            ) {
                SavingsEditScreen(
                    initial = activeSavings,
                    today = today,
                    onSave = {},
                    onDelete = {},
                    onBack = {},
                )
            }

            captureOffscreen(
                outFile = File(outDir, "05-edit-top-wide-$themeSuffix.png"),
                width = width,
                height = height,
                densityDpi = densityDpi,
                expectedFontScale = expectedFontScale,
                night = night,
                interaction = { root ->
                    val density = root.resources.displayMetrics.density
                    val horizontalPadding = 20f * density
                    val segWidth = (root.width - horizontalPadding * 2f) / 3f
                    val tapX = horizontalPadding + segWidth * 2.5f
                    val tapY = (48f + 12f + 24f + 10f + 26f) * density
                    dispatchTap(root, tapX, tapY)
                },
            ) {
                SavingsEditScreen(
                    initial = activeSavings,
                    today = today,
                    onSave = {},
                    onDelete = {},
                    onBack = {},
                )
            }

            captureOffscreen(
                outFile = File(outDir, "06-edit-bottom-milestones-$themeSuffix.png"),
                width = width,
                height = height,
                densityDpi = densityDpi,
                expectedFontScale = expectedFontScale,
                night = night,
                interaction = { root ->
                    repeat(3) {
                        dispatchVerticalSwipe(
                            target = root,
                            x = root.width * 0.5f,
                            startY = root.height * 0.82f,
                            endY = root.height * 0.14f,
                        )
                    }
                },
            ) {
                SavingsEditScreen(
                    initial = activeSavings,
                    today = today,
                    onSave = {},
                    onDelete = {},
                    onBack = {},
                )
            }
        }
    }

    private fun captureOffscreen(
        outFile: File,
        width: Int,
        height: Int,
        densityDpi: Int,
        expectedFontScale: Float,
        night: Boolean,
        interaction: ((View) -> Unit)? = null,
        content: @Composable () -> Unit,
    ) {
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        val virtualDisplay = displayManager.createVirtualDisplay(
            "SavingsAppVerify-${outFile.nameWithoutExtension}",
            width,
            height,
            densityDpi,
            imageReader.surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
        )

        var presentation: Presentation? = null
        var owner: OffscreenTreeOwner? = null
        var measuredFontScale = -1f
        lateinit var bitmap: Bitmap

        try {
            val themedContext = context.withDisplayAndTheme(night, expectedFontScale, densityDpi)
            instrumentation.runOnMainSync {
                val treeOwner = OffscreenTreeOwner().also {
                    it.performRestore()
                    it.moveTo(Lifecycle.State.CREATED)
                }
                owner = treeOwner

                val pres = Presentation(themedContext, virtualDisplay.display, android.R.style.Theme_NoTitleBar_Fullscreen)
                presentation = pres

                val composeView = ComposeView(themedContext).apply {
                    setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setContent {
                        measuredFontScale = LocalDensity.current.fontScale
                        SavingsTheme(darkTheme = night) {
                            content()
                        }
                    }
                }

                val root = FrameLayout(themedContext).apply {
                    layoutParams = ViewGroup.LayoutParams(width, height)
                    addView(composeView)
                }

                pres.window?.decorView?.let { decor ->
                    decor.setViewTreeLifecycleOwner(treeOwner)
                    decor.setViewTreeSavedStateRegistryOwner(treeOwner)
                    decor.setViewTreeViewModelStoreOwner(treeOwner)
                    decor.setViewTreeOnBackPressedDispatcherOwner(treeOwner)
                }
                root.setViewTreeLifecycleOwner(treeOwner)
                root.setViewTreeSavedStateRegistryOwner(treeOwner)
                root.setViewTreeViewModelStoreOwner(treeOwner)
                root.setViewTreeOnBackPressedDispatcherOwner(treeOwner)

                pres.setContentView(root)
                pres.window?.setLayout(width, height)
                pres.show()
                treeOwner.moveTo(Lifecycle.State.RESUMED)
            }

            waitForFrames(3)

            if (interaction != null) {
                instrumentation.runOnMainSync {
                    presentation?.window?.decorView?.let(interaction)
                }
                waitForFrames(8)
            }

            instrumentation.runOnMainSync {
                val decor = requireNotNull(presentation?.window?.decorView)
                if (decor.width != width || decor.height != height) {
                    decor.measure(
                        View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
                    )
                    decor.layout(0, 0, width, height)
                }
                bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                decor.draw(canvas)
            }

            assertEquals(
                "실기기 fontScale($expectedFontScale)이 Compose 렌더링에 유지되어야 합니다.",
                expectedFontScale,
                measuredFontScale,
                0.01f,
            )
            outFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertTrue("${outFile.name} is empty", outFile.length() > 0)
        } finally {
            instrumentation.runOnMainSync {
                owner?.moveTo(Lifecycle.State.DESTROYED)
                presentation?.dismiss()
                owner?.viewModelStore?.clear()
            }
            virtualDisplay.release()
            imageReader.close()
        }
    }

    private fun waitForFrames(frames: Int) {
        repeat(frames) {
            val latch = CountDownLatch(1)
            instrumentation.runOnMainSync {
                android.view.Choreographer.getInstance().postFrameCallback {
                    latch.countDown()
                }
            }
            latch.await(2, TimeUnit.SECONDS)
        }
        Thread.sleep(150)
    }

    private fun dispatchTap(target: View, x: Float, y: Float) {
        val downTime = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(downTime, downTime + 40L, MotionEvent.ACTION_UP, x, y, 0)
        try {
            target.dispatchTouchEvent(down)
            target.dispatchTouchEvent(up)
        } finally {
            down.recycle()
            up.recycle()
        }
    }

    private fun dispatchVerticalSwipe(target: View, x: Float, startY: Float, endY: Float) {
        val downTime = SystemClock.uptimeMillis()
        val steps = 14
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, startY, 0)
        target.dispatchTouchEvent(down)
        down.recycle()

        for (step in 1..steps) {
            val t = step.toFloat() / steps
            val y = startY + (endY - startY) * t
            val move = MotionEvent.obtain(downTime, downTime + step * 16L, MotionEvent.ACTION_MOVE, x, y, 0)
            target.dispatchTouchEvent(move)
            move.recycle()
        }

        val up = MotionEvent.obtain(downTime, downTime + (steps + 1) * 16L, MotionEvent.ACTION_UP, x, endY, 0)
        target.dispatchTouchEvent(up)
        up.recycle()
    }

    private fun Context.withDisplayAndTheme(night: Boolean, fontScale: Float, densityDpi: Int): Context {
        val config = Configuration(resources.configuration)
        val mode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode
        config.fontScale = fontScale
        config.densityDpi = densityDpi
        return createConfigurationContext(config)
    }

    private suspend fun clearRepository(repo: SavingsRepository) {
        for (item in repo.getAll()) {
            repo.delete(item.id)
        }
        assertTrue(repo.getAll().isEmpty())
    }

    private fun resolveActivityCompat(pm: PackageManager, intent: Intent) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(intent, 0)
        }

    private fun queryBroadcastReceiversCompat(pm: PackageManager, intent: Intent) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryBroadcastReceivers(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryBroadcastReceivers(intent, 0)
        }

    private class OffscreenTreeOwner :
        LifecycleOwner,
        SavedStateRegistryOwner,
        ViewModelStoreOwner,
        OnBackPressedDispatcherOwner {

        private val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateController = SavedStateRegistryController.create(this)
        private val store = ViewModelStore()
        private val backDispatcher = OnBackPressedDispatcher()

        override val lifecycle: Lifecycle get() = lifecycleRegistry
        override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
        override val viewModelStore: ViewModelStore get() = store
        override val onBackPressedDispatcher: OnBackPressedDispatcher get() = backDispatcher

        fun performRestore() {
            savedStateController.performRestore(null)
        }

        fun moveTo(state: Lifecycle.State) {
            lifecycleRegistry.currentState = state
        }
    }
}
