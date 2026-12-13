package io.github.howard20181.hyperos.fcmlive

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class LicenseTest {
    @Test fun reflowsHardBreaksWithoutMergingHeadingsAndClauses() {
        val blocks = licenseBlocks("Title\r\n  Version\r\n\r\n  1. First section. More\r\n  text.\r\n \r\n (a) Item\r\n one.")
        assertEquals(listOf(
            LicenseBlock("Title\nVersion", BlockStyle.Heading),
            LicenseBlock("1. First section.", BlockStyle.Section),
            LicenseBlock("More text.", BlockStyle.Paragraph),
            LicenseBlock("(a) Item one.", BlockStyle.Clause),
        ), blocks)
    }

    @Test fun allBundledLicensesRetainEveryWordInOrder() {
        val assets = RuntimeEnvironment.getApplication().assets
        val spaces = Regex("""\s+""")
        for (document in ProjectLicense.entries) {
            val raw = assets.open(document.asset).bufferedReader().use { it.readText() }
            val blocks = licenseBlocks(raw)
            assertTrue(blocks.size > 1)
            assertEquals(raw.trim().split(spaces), blocks.joinToString(" ") { it.text }.split(spaces))
            assertTrue(blocks.drop(1).none { '\n' in it.text })
        }
    }
}
