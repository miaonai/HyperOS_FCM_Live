package io.github.howard20181.hyperos.fcmlive

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.res.stringResource

@Serializable
internal enum class ProjectLicense(val title: String, val asset: String) {
    Apache("Apache License 2.0", "miuix-Apache-2.0.txt"),
    Mit("MIT License", "MaterialKolor-MIT.txt"),
    Gpl("GNU GPL v3", "LICENSE"),
}

internal enum class BlockStyle { Heading, Section, Paragraph, Clause }
internal data class LicenseBlock(val text: String, val style: BlockStyle)

private val paragraphBreak = Regex("""\n(?:[ \t]*\n)+""")
private val sectionStart = Regex("""^\d{1,2}\. [^.]+[.]""")
private val clauseStart = Regex("""^\(?[a-z]\) """)
private val whitespace = Regex("""\s+""")

// Fixed-width line breaks in the original files are not paragraph boundaries.
// Only the presentation changes. The original documents remain in assets.
internal fun licenseBlocks(source: String): List<LicenseBlock> = buildList {
    val paragraphs = source.replace("\r\n", "\n").replace('\r', '\n').trim().split(paragraphBreak)
    paragraphs.forEachIndexed { index, raw ->
        val lines = raw.trim().lines().map { it.trim() }
        val text = lines.joinToString(" ").replace(whitespace, " ")
        val section = sectionStart.find(text)
        when {
            text.isEmpty() -> Unit
            index == 0 -> add(LicenseBlock(lines.joinToString("\n"), BlockStyle.Heading))
            section != null -> {
                add(LicenseBlock(section.value, BlockStyle.Section))
                val body = text.substring(section.value.length).trim()
                if (body.isNotEmpty()) add(LicenseBlock(body, BlockStyle.Paragraph))
            }
            text == "Preamble" || text.startsWith("TERMS AND CONDITIONS") ||
                text == "END OF TERMS AND CONDITIONS" || text.startsWith("APPENDIX:") ||
                text == "How to Apply These Terms to Your New Programs" ->
                add(LicenseBlock(text, BlockStyle.Section))
            clauseStart.containsMatchIn(text) -> add(LicenseBlock(text, BlockStyle.Clause))
            lines.size > 1 && (lines.first().startsWith("Copyright") || lines.first().startsWith('<')) -> {
                add(LicenseBlock(lines.first(), BlockStyle.Paragraph))
                add(LicenseBlock(lines.drop(1).joinToString(" "), BlockStyle.Paragraph))
            }
            else -> add(LicenseBlock(text, BlockStyle.Paragraph))
        }
    }
}

@Composable
internal fun LicensePage(document: ProjectLicense, back: () -> Unit) {
    val context = LocalContext.current
    val blocks by produceState<List<LicenseBlock>?>(null, document) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(document.asset).bufferedReader().use { licenseBlocks(it.readText()) }
            }.getOrDefault(emptyList())
        }
    }
    Page(document.title, back) {
        val content = blocks
        when {
            content == null -> item { InfiniteProgressIndicator(Modifier.padding(24.dp)) }
            content.isEmpty() -> item { BasicComponent(title = stringResource(R.string.read_failed_file)) }
            else -> items(content, contentType = { it.style }) { block ->
                val heading = block.style == BlockStyle.Heading
                val section = block.style == BlockStyle.Section
                val typography = MiuixTheme.textStyles
                Text(
                    text = block.text,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
                        .padding(start = if (block.style == BlockStyle.Clause) 14.dp else 0.dp,
                            top = if (section) 16.dp else 6.dp, bottom = 6.dp),
                    style = if (section) typography.title4 else typography.body1,
                    fontWeight = if (heading || section) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = if (heading) TextAlign.Center else TextAlign.Start,
                )
            }
        }
    }
}
