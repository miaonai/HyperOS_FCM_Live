package io.github.howard20181.hyperos.fcmlive

import android.graphics.Bitmap
import android.graphics.Canvas
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ServiceInfo
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.HookedTarget
import org.mockito.Mockito
import org.robolectric.Shadows.shadowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
// Bitmap Canvas cannot draw MIUIX RuntimeShader masks. Exercise its software
// fallback for snapshots and the modern API separately for navigation.
@Config(sdk = [32], qualifiers = "zh-rCN-w412dp-h892dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ManagerUiTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun capture(name: String) {
        ui.waitForIdle()
        ui.runOnIdle {
            val view = ui.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val directory = File("build/reports/ui").apply { mkdirs() }
            File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }

    // MIUIX retains the previous route offscreen during nested navigation.
    private fun backFromDetail() {
        ui.onAllNodesWithContentDescription("返回").onLast().assertIsDisplayed().performClick()
    }

    @Test fun navigateAndReadLicenses() {
        ui.onNodeWithText("版本：${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})").assertIsDisplayed()
        capture("home")
        ui.onNodeWithText("已启用应用").assertHasNoClickAction()
        ui.onNodeWithText("应用").performClick()
        ui.onNodeWithContentDescription("显示与排序").assertIsDisplayed()
        capture("apps")
        ui.onNodeWithContentDescription("搜索").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("abc")
        capture("search")
        ui.onNodeWithContentDescription("取消").performClick()
        ui.onNode(hasSetTextAction()).assertDoesNotExist()
        ui.onNodeWithContentDescription("显示与排序").performClick()
        capture("sort-menu")
        ui.onNodeWithText("显示 FCM 图标").assertDoesNotExist()
        ui.onNodeWithText("安装时间").assertIsDisplayed().performClick()
        ui.onNodeWithText("设置").performClick()
        ui.onNodeWithText("更新通道").performScrollTo().assertIsDisplayed()
        capture("settings")
        ui.onNodeWithText("悬浮底栏").performClick()
        capture("fixed-bar")
        ui.onNodeWithText("悬浮底栏").performClick()
        ui.onNodeWithText("更新通道").performClick()
        capture("channels")
        ui.onNodeWithText("稳定版").performClick()
        ui.onNodeWithText("稳定版").assertIsDisplayed()
        ui.onNodeWithText("关于").performClick()
        ui.onNodeWithText("查看源代码").assertIsDisplayed()
        ui.onAllNodesWithText("关于").assertCountEquals(1)
        capture("about")
        ui.onNodeWithText("第三方许可证与致谢").performClick()
        ui.onNodeWithText("第三方许可证").assertIsDisplayed()
        ui.onNodeWithText("第三方项目").assertIsDisplayed()
        capture("credits")
        ui.onNodeWithText("贡献者").performClick()
        ui.onNodeWithText("MiaoNai").assertIsDisplayed()
        ui.onNodeWithText("@E3N-glotm").assertIsDisplayed()
        capture("contributors")
        ui.onNodeWithText("@miaonai").performClick()
        ui.runOnIdle {
            org.junit.Assert.assertEquals("https://github.com/miaonai", shadowOf(ui.activity).nextStartedActivity.dataString)
        }
        backFromDetail()
        ui.onNodeWithText("MIUIX").performClick()
        ui.runOnIdle {
            org.junit.Assert.assertEquals("https://github.com/compose-miuix-ui/miuix",
                shadowOf(ui.activity).nextStartedActivity.dataString)
        }
        ui.onAllNodesWithText("Apache License 2.0").onFirst().performClick()
        ui.waitUntil(5_000) {
            ui.onAllNodesWithText("Version 2.0, January 2004", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        capture("apache")
        backFromDetail()
        ui.onAllNodesWithText("MIT License").onFirst().performClick()
        ui.waitUntil(5_000) {
            ui.onAllNodesWithText("Jordon de Hoog", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        backFromDetail()
        backFromDetail()
        ui.onNodeWithText("GNU GPL v3").assertIsDisplayed()
        ui.onNodeWithText("开源协议").performClick()
        ui.waitUntil(5_000) {
            ui.onAllNodesWithText("GNU GENERAL PUBLIC LICENSE", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        capture("gpl")
    }

    @Test
    fun homeAndAboutSlideThroughBothIntermediatePages() {
        ui.waitForIdle()
        val apps = ui.onNodeWithContentDescription("显示与排序")
        val settings = ui.onNodeWithText("自动放行 FCM 应用")
        val home = ui.onNodeWithText("已启用应用")
        val about = ui.onNodeWithText("查看源代码")
        fun checkSlide(tab: String, from: SemanticsNodeInteraction, first: SemanticsNodeInteraction,
                       second: SemanticsNodeInteraction, to: SemanticsNodeInteraction) {
            ui.mainClock.autoAdvance = false
            try {
                ui.onNodeWithText(tab).performClick()
                ui.mainClock.advanceTimeBy(64)
                from.assertIsDisplayed()
                capture("slide-$tab-start")
                ui.mainClock.advanceTimeBy(112)
                first.assertExists()
                capture("slide-$tab-first")
                ui.mainClock.advanceTimeBy(96)
                second.assertExists()
                capture("slide-$tab-second")
            } finally {
                ui.mainClock.autoAdvance = true
            }
            to.assertIsDisplayed()
        }
        checkSlide("关于", home, apps, settings, about)
        checkSlide("主页", about, settings, apps, home)
    }

    @Test
    fun manageDetectedSystemApp() {
        val app = ui.activity.application as ManagerApplication
        val service = Mockito.mock(XposedService::class.java)
        val prefs = app.getSharedPreferences("test-policy", Context.MODE_PRIVATE)
        Mockito.`when`(service.getRemotePreferences(Prefs.GROUP_CONFIG)).thenReturn(prefs)
        Mockito.`when`(service.apiVersion).thenReturn(102)
        val targets = listOf("system_server", "com.miui.powerkeeper").map { process ->
            Mockito.mock(HookedTarget::class.java).also {
                Mockito.`when`(it.processName).thenReturn(process)
                Mockito.`when`(it.state).thenReturn(HookedTarget.State.UP_TO_DATE)
            }
        }
        Mockito.`when`(service.runningTargets).thenReturn(targets)
        Mockito.`when`(service.frameworkVersion).thenReturn("1.10.2")
        Mockito.`when`(service.frameworkVersionCode).thenReturn(7972L)
        val id = "org.example.mail"
        ui.runOnIdle {
            shadowOf(app.packageManager).installPackage(PackageInfo().apply pkg@{
                packageName = id
                applicationInfo = ApplicationInfo().apply {
                    packageName = id
                    nonLocalizedLabel = "Example Mail"
                    flags = ApplicationInfo.FLAG_SYSTEM
                }
                services = arrayOf(ServiceInfo().apply {
                    packageName = id
                    name = "com.google.firebase.messaging.FirebaseMessagingService"
                    applicationInfo = this@pkg.applicationInfo
                })
            })
            app.manager.module.onServiceBind(service)
            app.manager.catalog.reload(force = true)
        }
        ui.onNodeWithText("已启用应用").assertHasNoClickAction()
        ui.onNodeWithText("应用").performClick()
        ui.waitUntil(10_000) { ui.onAllNodesWithText(id).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(id).performClick()
        ui.waitUntil(5_000) { id in Prefs.readAllowlist(prefs) }
        ui.onNodeWithText("FCM").assertDoesNotExist()
        capture("apps-selected")
        ui.onNodeWithContentDescription("显示与排序").performClick()
        ui.onNodeWithText("显示包名").performClick()
        ui.onNodeWithText(id).assertDoesNotExist()
        ui.onNodeWithText("Example Mail").assertIsDisplayed()
        ui.onNodeWithText("主页").performClick()
        ui.onNodeWithText("已激活").assertIsDisplayed()
        ui.onNodeWithText("API 102").assertIsDisplayed()
        ui.onNodeWithText("1.10.2 (7972)").assertIsDisplayed()
        capture("home-active")
    }

    @Test
    @Config(sdk = [35])
    fun navigateWithShaderSupport() {
        ui.onNodeWithText("版本：${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})").assertIsDisplayed()
        ui.onNodeWithText("设置").performClick()
        ui.onNodeWithText("自动放行 FCM 应用").assertIsDisplayed()
        ui.onNodeWithText("关于").performClick()
        ui.onNodeWithText("查看源代码").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [32], qualifiers = "zh-rCN-w360dp-h760dp-night-mdpi")
    fun darkHome() {
        ui.onNodeWithText("版本：${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})").assertIsDisplayed()
        capture("home-dark")
        ui.onNodeWithText("关于").performClick()
        ui.onNodeWithText("查看源代码").assertIsDisplayed()
        capture("about-dark")
    }
}
