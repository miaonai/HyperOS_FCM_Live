package io.github.howard20181.hyperos.fcmlive

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.preference.*
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
private fun version() = stringResource(R.string.version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)

@Composable
private fun Glyph(vector: ImageVector) {
    Icon(vector, null, Modifier.padding(end = 4.dp).size(24.dp), tint = MiuixTheme.colorScheme.primary)
}

@Composable
private fun InfoLine(label: Int, value: String?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f), style = MiuixTheme.textStyles.body1)
        Text(value ?: "—", Modifier.weight(1.35f), style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary, textAlign = TextAlign.End)
    }
}

@Composable
private fun ModuleCard(status: Activation) {
    val colors = MiuixTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val active = status == Activation.Active
    val pending = status == Activation.Connected
    val tint = when {
        active -> if (dark) Color(0xFF53DE91) else Color(0xFF19B86F)
        pending -> colors.primary
        else -> colors.error
    }
    val background = when {
        active -> if (dark) Color(0xFF15392A) else Color(0xFFDEF8E9)
        pending -> colors.tertiaryContainer
        else -> if (dark) Color(0xFF3A1C21) else Color(0xFFFDEBEC)
    }
    Card(group, colors = CardDefaults.defaultColors(color = background)) {
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.BottomEnd) {
                Icon(remember(active) {
                    (if (active) MiuixIcons.Symbol.SecurityStatus else MiuixIcons.Symbol.Info).toImageVector()
                }, null, Modifier.offset(x = 30.dp, y = 34.dp).requiredSize(146.dp),
                    tint = tint.copy(alpha = 0.32f))
            }
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text(stringResource(status.title), style = MiuixTheme.textStyles.title3, fontWeight = FontWeight.SemiBold)
                Text(stringResource(status.hint), Modifier.padding(top = 4.dp, end = 62.dp),
                    style = MiuixTheme.textStyles.body2, color = colors.onSurface.copy(alpha = 0.75f))
                Spacer(Modifier.height(30.dp))
                Text(stringResource(R.string.module_version) + "  " + version(),
                    style = MiuixTheme.textStyles.body2, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun Metric(modifier: Modifier, title: Int, value: String?, action: (() -> Unit)? = null) {
    Card(modifier.fillMaxHeight(), insideMargin = PaddingValues(16.dp),
        onClick = action, showIndication = action != null,
        pressFeedbackType = if (action == null) PressFeedbackType.None else PressFeedbackType.Tilt) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(title), Modifier.weight(1f), style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontWeight = FontWeight.Medium)
            if (action != null) Icon(remember { MiuixIcons.Symbol.ChevronForward.toImageVector() }, null,
                Modifier.size(16.dp), tint = MiuixTheme.colorScheme.onSurfaceVariantActions)
        }
        Text(value ?: "—", Modifier.padding(top = 4.dp), style = MiuixTheme.textStyles.title2,
            fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun HomePage(model: Manager, apps: () -> Unit, diagnostics: () -> Unit, update: () -> Unit) {
    val framework = model.module.framework
    val status = framework.status
    val policy = model.module.policy
    val installed = model.catalog.apps
    val count = remember(installed, policy) {
        if (policy != null && installed != null) installed.count(policy::enabled) else null
    }
    Page(stringResource(R.string.app_name)) {
        item { ModuleCard(status) }
        item {
            Row(group.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Metric(Modifier.weight(1f), R.string.enabled_apps, count?.toString(), apps)
                Metric(Modifier.weight(1f), R.string.api, framework.api?.toString())
            }
        }
        item {
            SmallTitle(stringResource(R.string.device))
            Card(group, insideMargin = PaddingValues(vertical = 6.dp)) {
                InfoLine(R.string.model, Build.MODEL)
                InfoLine(R.string.os, model.os ?: stringResource(R.string.unknown))
                InfoLine(R.string.android_version, "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                InfoLine(R.string.framework, framework.name)
            }
        }
        item {
            Card(group) {
                ArrowPreference(
                    title = stringResource(R.string.diagnostics),
                    startAction = { Glyph(remember { MiuixIcons.Symbol.Notifications.toImageVector() }) },
                    onClick = diagnostics,
                )
                UpdateRow(model, update)
            }
        }
    }
}

@Composable
private fun UpdateRow(model: Manager, onClick: () -> Unit) {
    val updates = model.updates
    val release = updates.release
    val title = when (updates.step) {
        Step.Check -> R.string.update
        Step.Checking -> R.string.checking
        Step.Current -> if ((release?.code ?: 0) < BuildConfig.VERSION_CODE) R.string.newer else R.string.current
        Step.Download -> R.string.download
        Step.Downloading -> R.string.downloading
        Step.Install -> R.string.install
        Step.Verifying -> R.string.verifying
        Step.Failed -> R.string.update_failed
    }
    val channel = stringResource(model.ui.channel.label)
    ArrowPreference(
        title = if (updates.step == Step.Downloading) stringResource(title, updates.percent) else stringResource(title),
        summary = if (release == null || updates.step in listOf(Step.Checking, Step.Failed)) channel
            else stringResource(R.string.version_channel, channel, release.version, release.code),
        startAction = {
            if (updates.busy) InfiniteProgressIndicator(Modifier.padding(end = 4.dp), size = 24.dp)
            else Glyph(remember(updates.step) {
                (if (updates.step == Step.Download) MiuixIcons.Symbol.Download else MiuixIcons.Symbol.Update).toImageVector()
            })
        },
        onClick = onClick, enabled = !updates.busy,
    )
}

@Composable
internal fun SettingsPage(model: Manager) {
    val config = model.ui
    val module = model.module
    val policy = module.policy
    Page(stringResource(R.string.settings)) {
        item {
            SmallTitle(stringResource(R.string.appearance))
            Card(group) {
                GlassDropdownPreference(
                    backdrop = LocalPageBackdrop.current,
                    title = stringResource(R.string.theme),
                    items = listOf(stringResource(R.string.system), stringResource(R.string.light), stringResource(R.string.dark)),
                    selectedIndex = config.mode, onSelectedIndexChange = { model.configure(config.copy(mode = it)) },
                )
                SwitchPreference(
                    title = stringResource(R.string.predictive), summary = stringResource(R.string.predictive_hint),
                    checked = config.predictive, onCheckedChange = { model.configure(config.copy(predictive = it)) },
                )
            }
        }
        item {
            SmallTitle(stringResource(R.string.policy))
            Card(group) {
                if (policy == null) PolicyNotice(module)
                SwitchPreference(
                    title = stringResource(R.string.auto_fcm), summary = stringResource(R.string.auto_hint),
                    checked = policy?.auto == true, enabled = policy != null, onCheckedChange = module::automatic,
                )
                SwitchPreference(
                    title = stringResource(R.string.remove_gms), summary = stringResource(R.string.gms_hint),
                    checked = policy?.removeGms == true, enabled = policy != null, onCheckedChange = module::removeGms,
                )
            }
        }
        item {
            SmallTitle(stringResource(R.string.updates))
            Card(group) {
                SwitchPreference(
                    title = stringResource(R.string.auto_check), summary = stringResource(R.string.auto_check_hint),
                    checked = config.autoUpdate, onCheckedChange = { model.configure(config.copy(autoUpdate = it)) },
                )
                GlassDropdownPreference(
                    backdrop = LocalPageBackdrop.current,
                    title = stringResource(R.string.channel),
                    items = UpdateChannel.entries.map { stringResource(it.label) },
                    selectedIndex = config.channel.ordinal, enabled = !model.updates.busy,
                    onSelectedIndexChange = { model.configure(config.copy(channel = UpdateChannel.entries[it])) },
                )
            }
        }
    }
}

@Composable
internal fun PolicyNotice(module: ModuleStore) {
    when {
        module.readError -> ArrowPreference(title = stringResource(R.string.read_failed),
            summary = stringResource(R.string.retry), onClick = module::refresh)
        module.framework.status == Activation.Offline -> BasicComponent(
            title = stringResource(R.string.offline), summary = stringResource(R.string.service_unavailable))
        else -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            InfiniteProgressIndicator()
        }
    }
}

@Composable
internal fun AboutPage(source: () -> Unit, license: () -> Unit, credits: () -> Unit) {
    Page(stringResource(R.string.about)) {
        item {
            val colors = MiuixTheme.colorScheme
            Column(
                Modifier.fillMaxWidth().drawBehind {
                    val radius = size.height * 0.55f
                    // Soft colours from the launcher artwork, faded at the edges.
                    listOf(Color(0xFF46B8FF), Color(0xFF9C79FC), Color(0xFFFF858A)).forEachIndexed { i, color ->
                        val center = Offset(size.width * (0.30f + 0.20f * i), size.height * (if (i == 1) 0.54f else 0.4f))
                        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent),
                            center, radius), radius, center)
                    }
                }.padding(vertical = 44.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(100.dp).clip(RoundedCornerShape(25.dp))
                    .background(androidx.compose.ui.res.colorResource(R.color.icon_background))) {
                    Image(painterResource(R.drawable.ic_launcher_artwork), null, Modifier.fillMaxSize().scale(1.5f))
                }
                Text(stringResource(R.string.app_name), Modifier.padding(top = 16.dp), style = MiuixTheme.textStyles.title2)
                Text(version(), Modifier.padding(top = 4.dp), style = MiuixTheme.textStyles.body2,
                    color = colors.onSurfaceVariantSummary)
            }
        }
        item {
            Card(group) {
                ArrowPreference(title = stringResource(R.string.source), onClick = source,
                    startAction = { Glyph(remember { MiuixIcons.Symbol.Link.toImageVector() }) })
                ArrowPreference(title = stringResource(R.string.license), onClick = license,
                    startAction = { Glyph(remember { MiuixIcons.Symbol.Document.toImageVector() }) },
                    endActions = { Text("GPLv3", color = MiuixTheme.colorScheme.onSurfaceVariantSummary) })
                ArrowPreference(title = stringResource(R.string.credits), onClick = credits,
                    startAction = { Glyph(remember { MiuixIcons.Symbol.Info.toImageVector() }) })
            }
        }
    }
}

@Composable
internal fun CreditsPage(back: () -> Unit, license: () -> Unit) {
    Page(stringResource(R.string.credits), back) {
        item {
            SmallTitle(stringResource(R.string.contributors))
            Card(group) {
                BasicComponent(title = "Howard20181 · zuohl · miaonai\n793354162 · E3N-glotm")
                BasicComponent(title = stringResource(R.string.thanks), summary = stringResource(R.string.references))
            }
        }
        item {
            SmallTitle(stringResource(R.string.libraries))
            Card(group) {
                ArrowPreference(title = "Apache License 2.0",
                    summary = "MIUIX · AndroidX · Compose · Kotlin · kotlinx.coroutines · kotlinx.serialization · libxposed · MaterialKolor",
                    onClick = license)
            }
        }
    }
}

@Composable
internal fun LicensePage(apache: Boolean, back: () -> Unit) {
    val context = LocalContext.current
    val file = if (apache) "miuix-Apache-2.0.txt" else "LICENSE"
    val text by produceState<List<String>?>(null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(file).bufferedReader().use { it.readText() }
                    .replace("\r", "").split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }
            }.getOrDefault(emptyList())
        }
    }
    Page(if (apache) "Apache License 2.0" else "GPLv3", back) {
        val paragraphs = text
        when {
            paragraphs == null -> item { InfiniteProgressIndicator(Modifier.padding(24.dp)) }
            paragraphs.isEmpty() -> item { BasicComponent(title = stringResource(R.string.read_failed_file)) }
            else -> items(paragraphs, contentType = { "paragraph" }) {
                Text(it, Modifier.padding(horizontal = 24.dp, vertical = 6.dp), style = MiuixTheme.textStyles.body2)
            }
        }
    }
}
