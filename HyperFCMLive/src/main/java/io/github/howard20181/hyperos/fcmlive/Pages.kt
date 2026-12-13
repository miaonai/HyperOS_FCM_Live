package io.github.howard20181.hyperos.fcmlive

import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.geometry.Offset
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.utils.overScrollVertical
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.translate
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.currentStateAsState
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
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp)) {
        Text(stringResource(label), style = MiuixTheme.textStyles.main, fontWeight = FontWeight.Medium)
        Text(value ?: "—", Modifier.padding(top = 3.dp), style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable
private fun ModuleCard(framework: Framework, modifier: Modifier) {
    val colors = MiuixTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val status = framework.status
    val tint = when (status) {
        Activation.Active -> if (dark) Color(0xFF53DE91) else Color(0xFF19B86F)
        Activation.Checking -> colors.onSurfaceVariantActions
        Activation.Connected -> colors.primary
        else -> colors.error
    }
    val background = when (status) {
        Activation.Active -> if (dark) Color(0xFF15392A) else Color(0xFFDEF8E9)
        Activation.Checking -> colors.surfaceContainer
        Activation.Connected -> colors.tertiaryContainer
        else -> if (dark) Color(0xFF3A1C21) else Color(0xFFFDEBEC)
    }
    Card(modifier, colors = CardDefaults.defaultColors(color = background)) {
        Box(Modifier.fillMaxSize()) {
            val watermark = tint.copy(alpha = 0.28f)
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.BottomEnd) {
                if (status == Activation.Active) {
                    Spacer(Modifier.offset(20.dp, 22.dp).size(92.dp).drawWithCache {
                        val side = size.minDimension
                        val stroke = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        val tick = Path().apply {
                            moveTo(side * 0.28f, side * 0.50f)
                            lineTo(side * 0.44f, side * 0.66f)
                            lineTo(side * 0.72f, side * 0.34f)
                        }
                        onDrawBehind {
                            drawCircle(watermark, radius = (side - stroke.width) / 2, style = stroke)
                            drawPath(tick, watermark, style = stroke)
                        }
                    })
                } else {
                    Icon(remember { MiuixIcons.Symbol.Info.toImageVector() }, null,
                        Modifier.offset(30.dp, 32.dp).requiredSize(112.dp), tint = watermark)
                }
            }
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(stringResource(status.title), style = MiuixTheme.textStyles.title3, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.module_version, version()), Modifier.padding(top = 5.dp),
                    style = MiuixTheme.textStyles.body2, color = colors.onSurface.copy(alpha = 0.75f))
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.api, framework.api?.toString() ?: "—"),
                    style = MiuixTheme.textStyles.body2, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
internal fun HomePage(model: Manager, diagnostics: () -> Unit, update: () -> Unit) {
    val framework = model.module.framework
    val policy = model.module.policy
    val installed = model.catalog.apps
    val count = remember(installed, policy) {
        if (policy != null && installed != null) installed.count { it.fcm && policy.enabled(it) } else null
    }
    Page(stringResource(R.string.app_name)) {
        item {
            Row(group.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ModuleCard(framework, Modifier.weight(1.1f).fillMaxHeight())
                Card(Modifier.weight(0.9f).fillMaxHeight()) {
                    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.enabled_apps), style = MiuixTheme.textStyles.headline2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        Text(count?.toString() ?: "—", style = MiuixTheme.textStyles.title1,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        item {
            SmallTitle(stringResource(R.string.device))
            Card(group, insideMargin = PaddingValues(vertical = 6.dp)) {
                InfoLine(R.string.model, model.device)
                InfoLine(R.string.os, model.os ?: stringResource(R.string.unknown))
                InfoLine(R.string.android_version, "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                InfoLine(R.string.framework, framework.version)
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
                    title = stringResource(R.string.floating_bar),
                    checked = config.floatingBar, onCheckedChange = { model.configure(config.copy(floatingBar = it)) },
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
internal fun AboutPage(active: Boolean, source: () -> Unit, license: () -> Unit, credits: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val scroll = rememberScrollState()
    val bottom = LocalBarPadding.current.calculateBottomPadding()
    Box(Modifier.fillMaxSize().background(colors.surface), contentAlignment = Alignment.TopCenter) {
        AboutBackground(active)
        BoxWithConstraints(
            Modifier.widthIn(max = 840.dp).fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(bottom = bottom),
        ) {
            val viewport = maxHeight
            Column(
                Modifier.fillMaxWidth().overScrollVertical().verticalScroll(scroll, overscrollEffect = null)
                    .heightIn(min = viewport),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height((viewport * 0.19f).coerceIn(36.dp, 168.dp)))
                Box(Modifier.size(96.dp).clip(RoundedCornerShape(24.dp))
                    .background(androidx.compose.ui.res.colorResource(R.color.icon_background))) {
                    Image(painterResource(R.drawable.ic_launcher_artwork), null, Modifier.fillMaxSize().scale(1.5f))
                }
                Text(stringResource(R.string.app_name), Modifier.padding(top = 18.dp, start = 16.dp, end = 16.dp),
                    style = MiuixTheme.textStyles.title1, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(version(), Modifier.padding(top = 6.dp), style = MiuixTheme.textStyles.body2,
                    color = colors.onSurfaceVariantSummary)
                Spacer(Modifier.height(36.dp))
                Spacer(Modifier.weight(1f))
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
}

// Four soft colour fields fade into the surface. Cache the brushes and move
// their origins in the draw phase, without recomposing the header or list.
@Composable
private fun AboutBackground(active: Boolean) {
    val surface = MiuixTheme.colorScheme.surface
    val dark = surface.luminance() < 0.5f
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val motion = if (active && lifecycle == Lifecycle.State.RESUMED) {
        rememberInfiniteTransition(label = "About").animateFloat(
            initialValue = 0f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(8500, easing = EaseInOut), RepeatMode.Reverse),
            label = "Colour drift",
        )
    } else null
    // The moving circles extend past the page while its neighbours are visible.
    Spacer(Modifier.fillMaxSize().clipToBounds().drawWithCache {
        val width = size.width
        val height = size.height
        val radius = minOf(width * 1.15f, height * 0.68f)
        val palette = if (dark) listOf(Color(0xFF242A98), Color(0xFF693276), Color(0xFF2157A4), Color(0xFF39267A))
            else listOf(Color(0xFFFFBFD9), Color(0xFFFFE0EB), Color(0xFFA3ACFF), Color(0xFFA7D4FF))
        val brushes = palette.map {
            Brush.radialGradient(listOf(it, it.copy(alpha = 0f)), center = Offset.Zero, radius = radius)
        }
        val fade = Brush.verticalGradient(
            0f to surface.copy(alpha = 0.06f), 0.28f to surface.copy(alpha = 0.18f),
            0.72f to surface, 1f to surface,
        )
        onDrawBehind {
            val drift = motion?.value ?: 0f
            fun glow(i: Int, x: Float, y: Float) {
                translate(width * x, height * y) {
                    drawCircle(brushes[i], radius, Offset.Zero, alpha = if (dark) 0.64f else 0.94f)
                }
            }
            glow(0, 0.10f + 0.33f * drift, 0.04f)
            glow(1, 0.88f, 0.09f + 0.29f * drift)
            glow(2, 0.04f + 0.35f * drift, 0.43f - 0.14f * drift)
            glow(3, 0.96f - 0.18f * drift, 0.44f - 0.43f * drift)
            drawRect(fade)
        }
    })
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
