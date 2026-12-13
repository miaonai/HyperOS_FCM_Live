package io.github.howard20181.hyperos.fcmlive

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w412dp-h892dp-mdpi")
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
        ui.onNodeWithText("模块版本").assertIsDisplayed()
        capture("home")
        ui.onNodeWithText("已启用应用").performClick()
        ui.onNodeWithContentDescription("显示与排序").assertIsDisplayed()
        capture("apps")
        ui.onNodeWithContentDescription("搜索").performClick()
        ui.onNode(hasSetTextAction()).performTextInput("abc")
        ui.onNodeWithContentDescription("取消").performClick()
        ui.onNodeWithContentDescription("显示与排序").performClick()
        ui.onNodeWithText("安装时间").assertIsDisplayed().performClick()
        ui.onNodeWithText("设置").performClick()
        ui.onNodeWithText("更新通道").assertIsDisplayed()
        capture("settings")
        ui.onNodeWithText("更新通道").performClick()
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
    @Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h760dp-night-mdpi")
    fun darkHome() {
        ui.onNodeWithText("模块版本").assertIsDisplayed()
        capture("home-dark")
    }
}
