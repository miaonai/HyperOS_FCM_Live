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
internal fun HomePage(model: Manager, apps: () -> Unit, diagnostics: () -> Unit, update: () -> Unit) {
    val framework = model.module.framework
    val status = framework.status
    val policy = model.module.policy
    val installed = model.catalog.apps
    val count = remember(installed, policy) {
        if (policy != null && installed != null) installed.count(policy::enabled) else null
    }
    Page(stringResource(R.string.app_name)) {
        item {
            val colors = MiuixTheme.colorScheme
            Card(group) {
                Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(
                    listOf(colors.tertiaryContainer, colors.surfaceContainer)
                )).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(remember(status) {
                        (if (status == Activation.Active) MiuixIcons.Symbol.SecurityStatus
                        else MiuixIcons.Symbol.Info).toImageVector()
                    }, null, Modifier.size(36.dp), tint = colors.primary)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(stringResource(status.title), style = MiuixTheme.textStyles.title3)
                        Text(stringResource(status.hint), Modifier.padding(top = 3.dp),
                            style = MiuixTheme.textStyles.footnote1, color = colors.onSurfaceVariantSummary)
                    }
                }
                Spacer(Modifier.height(4.dp))
                InfoLine(R.string.module_version, version())
                InfoLine(R.string.api, framework.api?.toString())
                Spacer(Modifier.height(4.dp))
            }
        }
        item {
            Card(group) {
                ArrowPreference(
                    title = stringResource(R.string.enabled_apps),
                    startAction = { Glyph(remember { MiuixIcons.Symbol.GridView.toImageVector() }) },
                    endActions = {
                        Text(count?.toString() ?: "—", style = MiuixTheme.textStyles.title3,
                            color = MiuixTheme.colorScheme.primary)
                    },
                    onClick = apps,
                )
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
                OverlayDropdownPreference(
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
                OverlayDropdownPreference(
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
                Modifier.fillMaxWidth().background(Brush.verticalGradient(
                    listOf(colors.surface, colors.tertiaryContainer, colors.surface)
                )).padding(vertical = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(92.dp).clip(RoundedCornerShape(23.dp))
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
