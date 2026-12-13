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

    @Test fun navigateAndReadLicenses() {
        ui.onNodeWithText("模块版本  ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})").assertIsDisplayed()
        capture("home")
        ui.onNodeWithText("已启用应用").performClick()
        ui.onNodeWithContentDescription("显示与排序").assertIsDisplayed()
        capture("apps")
        ui.onNodeWithContentDescription("搜索").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("abc")
        ui.onNodeWithContentDescription("取消").performClick()
        ui.onNodeWithContentDescription("显示与排序").performClick()
        capture("sort-menu")
        ui.onNodeWithText("安装时间").assertIsDisplayed().performClick()
        ui.onNodeWithText("设置").performClick()
        ui.onNodeWithText("更新通道").performScrollTo().assertIsDisplayed()
        capture("settings")
        ui.onNodeWithText("更新通道").performClick()
        capture("channels")
        ui.onNodeWithText("稳定版").performClick()
        ui.onNodeWithText("稳定版").assertIsDisplayed()
        ui.onNodeWithText("关于").performClick()
        ui.onNodeWithText("查看源代码").assertIsDisplayed()
        capture("about")
        ui.onNodeWithText("第三方许可证与致谢").performClick()
        ui.onNodeWithText("Apache License 2.0").assertIsDisplayed()
        ui.onNodeWithContentDescription("返回").performClick()
        ui.onNodeWithText("开源协议").performClick()
        ui.waitUntil(5_000) {
            ui.onAllNodesWithText("GNU GENERAL PUBLIC LICENSE", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun manageDetectedSystemApp() {
        val app = ui.activity.application as ManagerApplication
        val service = Mockito.mock(XposedService::class.java)
        val prefs = app.getSharedPreferences("test-policy", Context.MODE_PRIVATE)
        Mockito.`when`(service.getRemotePreferences(Prefs.GROUP_CONFIG)).thenReturn(prefs)
        Mockito.`when`(service.apiVersion).thenReturn(101)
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
        ui.onNodeWithText("已启用应用").performClick()
        ui.waitUntil(10_000) { ui.onAllNodesWithText(id).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(id).performClick()
        ui.waitUntil(5_000) { id in Prefs.readAllowlist(prefs) }
        capture("apps-selected")
        ui.onNodeWithContentDescription("显示与排序").performClick()
        ui.onNodeWithText("显示包名").performClick()
        ui.onNodeWithText(id).assertDoesNotExist()
        ui.onNodeWithText("Example Mail").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35])
    fun navigateWithShaderSupport() {
        ui.onNodeWithText("模块版本  ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})").assertIsDisplayed()
        ui.onNodeWithText("设置").performClick()
        ui.onNodeWithText("自动放行 FCM 应用").assertIsDisplayed()
        ui.onNodeWithText("关于").performClick()
        ui.onNodeWithText("查看源代码").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [32], qualifiers = "zh-rCN-w360dp-h760dp-night-mdpi")
    fun darkHome() {
        ui.onNodeWithText("模块版本  ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})").assertIsDisplayed()
        capture("home-dark")
    }
}
