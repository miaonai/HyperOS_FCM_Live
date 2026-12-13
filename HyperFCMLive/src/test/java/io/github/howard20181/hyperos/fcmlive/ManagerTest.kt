package io.github.howard20181.hyperos.fcmlive

import android.content.Context
import android.content.Intent
import io.github.libxposed.service.HookedTarget.State
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ManagerTest {
    private val a = AppItem("com.z", "Alpha", true, 30, 31)
    private val b = AppItem("com.a", "Beta", true, 20, 42)
    private val c = AppItem("com.hidden", "Notes", false, 10, 50)
    private val installed = listOf(c, a, b)

    @Test fun defaultListAndSearch() {
        val policy = Policy(setOf(c.id))
        assertEquals(listOf(a, b), installed.visible("", policy))
        assertEquals(listOf(c), installed.visible("HIDDEN", policy))
        assertEquals(listOf(a), installed.visible("alpha", policy))
        assertTrue(installed.visible("missing", policy).isEmpty())
        assertEquals(listOf(c, a, b), installed.visible("com.", policy))
    }

    @Test fun allSortOrdersAndReverseKeepEnabledAppsFirst() {
        val expected = listOf(listOf(a, b, c), listOf(b, c, a), listOf(a, b, c), listOf(c, b, a))
        Sort.entries.forEachIndexed { index, sort ->
            val ordered = installed.ordered(sort, false, Locale.US)
            assertEquals(expected[index], ordered)
            assertEquals(ordered.reversed(), installed.ordered(sort, true, Locale.US))
            assertEquals(listOf(b, a), ordered.visible("", Policy(setOf(b.id))))
        }
    }

    @Test fun automaticPolicyDoesNotOverwriteManualChoices() {
        val manual = Policy(setOf(b.id), removeGms = true)
        val auto = manual.copy(auto = true)
        assertTrue(auto.enabled(a))
        assertEquals(auto, auto.toggle(a))
        assertEquals(manual, auto.copy(auto = false))
        assertFalse(manual.enabled(a))
        assertTrue(manual.toggle(a).removeGms)
    }

    @Test fun activationRequiresBothTargetsAndCurrentCode() {
        val system = mapOf("system_server" to State.UP_TO_DATE)
        assertEquals(Activation.Inactive, activation(emptyMap()))
        assertEquals(Activation.Partial, activation(system))
        assertEquals(Activation.Restart, activation(system + ("com.miui.powerkeeper" to State.STALE)))
        assertEquals(Activation.Active, activation(system + ("com.miui.powerkeeper" to State.UP_TO_DATE)))
    }

    @Test fun defaultsAndSavedSettings() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("ui-test", Context.MODE_PRIVATE)
        assertEquals(Appearance(), Appearance.load(prefs))
        val selected = Appearance(2, false, true, false, false, true, Sort.Updated, UpdateChannel.Stable)
        selected.save(prefs)
        assertEquals(selected, Appearance.load(prefs))
        prefs.edit().putInt("theme", 99).putString("sort", "old").apply()
        assertEquals(Sort.Name, Appearance.load(prefs).sort)
        assertEquals(2, Appearance.load(prefs).mode)
    }

    private fun release(tag: String, vararg codes: Int): String {
        val assets = JSONArray()
        for (code in codes) {
            val name = "HyperFCMLive-2.0.0.$code-release.apk"
            assets.put(JSONObject().put("state", "uploaded").put("name", name).put("size", 1024)
                .put("browser_download_url", "$SOURCE/releases/download/$tag/$name")
                .put("digest", "sha256:" + "a".repeat(64)))
        }
        return JSONObject().put("tag_name", tag).put("prerelease", tag == "nightly")
            .put("draft", false).put("assets", assets).toString()
    }

    @Test fun channelsPickHighestBuildAndNeverCross() {
        val beta = release("nightly", 80, 100, 99)
        val stable = release("v2.0.0", 78)
        assertEquals(100L, latest(beta, UpdateChannel.Beta).code)
        assertEquals("2.0.0", latest(stable, UpdateChannel.Stable).version)
        assertThrows(IllegalArgumentException::class.java) { latest(beta, UpdateChannel.Stable) }
        assertThrows(IllegalArgumentException::class.java) { latest(stable, UpdateChannel.Beta) }
    }

    @Test fun malformedOrUntrustedAssetsAreRejected() {
        val beta = release("nightly", 85)
        for (bad in listOf(beta.replace("github.com", "untrusted.invalid"),
            beta.replace("sha256:", "md5:"), beta.replace("1024", "999999999"))) {
            assertThrows(IllegalArgumentException::class.java) { latest(bad, UpdateChannel.Beta) }
        }
    }

    @Test fun replacementCleansOnlyUpdateCache() {
        val context = RuntimeEnvironment.getApplication()
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        val unrelated = File(context.cacheDir, "other").apply { writeText("test") }
        val apk = File(directory, "update.apk").apply { writeText("apk") }
        val partial = File(directory, "download.part").apply { writeText("partial") }
        UpdateCleanup().onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertFalse(apk.exists())
        assertFalse(partial.exists())
        assertTrue(unrelated.exists())
    }
}
