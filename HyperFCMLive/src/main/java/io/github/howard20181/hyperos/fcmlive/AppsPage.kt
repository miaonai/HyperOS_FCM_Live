package io.github.howard20181.hyperos.fcmlive

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.*
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun AppsPage(model: Manager, active: Boolean) {
    val module = model.module
    val policy = module.policy
    val source = model.catalog.apps
    val ui = model.ui
    val locale = LocalConfiguration.current.locales[0]
    val sorted by produceState<List<AppItem>?>(null, source, ui.sort, ui.reverse, locale) {
        value = withContext(Dispatchers.Default) { source?.ordered(ui.sort, ui.reverse, locale) }
    }
    val list = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val rows = remember(sorted, policy, query) { policy?.let { sorted?.visible(query, it) } }
    val keyboard = LocalSoftwareKeyboardController.current
    var selecting by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    fun close() {
        keyboard?.hide()
        expanded = false
        query = ""
    }
    BackHandler(active && expanded && !confirming, ::close)
    LaunchedEffect(active) { if (!active && expanded) keyboard?.hide() }
    Page(
        title = stringResource(R.string.apps),
        state = list,
        actions = {
            AnimatedVisibility(
                visible = expanded, modifier = Modifier.weight(1f, fill = false),
                enter = expandHorizontally(expandFrom = Alignment.End),
                exit = shrinkHorizontally(shrinkTowards = Alignment.End),
            ) {
                InputField(
                    query = query, onQueryChange = { query = it; list.requestScrollToItem(0) },
                    onSearch = { keyboard?.hide() }, label = stringResource(R.string.search),
                    expanded = expanded && active, onExpandedChange = {},
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp),
                    leadingIcon = { Icon(rememberSymbolPainter(MiuixIcons.Symbol.Search), null, Modifier.size(20.dp)) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = ""; list.requestScrollToItem(0) }) {
                            Icon(rememberSymbolPainter(MiuixIcons.Symbol.SearchBoxClear),
                                stringResource(R.string.clear_search), Modifier.size(20.dp))
                        }
                    },
                )
            }
            IconButton(onClick = { if (expanded) close() else expanded = true }) {
                Icon(rememberSymbolPainter(if (expanded) MiuixIcons.Symbol.Close1 else MiuixIcons.Symbol.Search),
                    stringResource(if (expanded) R.string.cancel else R.string.search), Modifier.size(24.dp))
            }
            SortMenu(model, rows != null) {
                selecting = it
                confirming = true
            }
        },
    ) {
        if (model.catalog.failed) item {
            Card(group) {
                ArrowPreference(title = stringResource(R.string.load_failed), summary = stringResource(R.string.retry),
                    onClick = { model.catalog.reload(force = true) })
            }
        }
        when {
            policy == null -> item { Card(group) { PolicyNotice(module) } }
            rows == null -> if (!model.catalog.failed) item {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    InfiniteProgressIndicator()
                }
            }
            rows.isEmpty() -> item {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(if (query.isBlank()) R.string.no_apps else R.string.no_match))
                }
            }
            else -> {
                if (policy.auto) item(key = "auto") {
                    Text(stringResource(R.string.managed), Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp),
                        style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
                items(rows, key = { it.id }, contentType = { "app" }) { app ->
                    val checked = policy.enabled(app)
                    Card(group.zIndex(if (checked) 1f else 0f).animateItem()) {
                        SwitchPreference(
                            title = app.label, summary = if (ui.packageName) app.id else null,
                            checked = checked, enabled = !(policy.auto && app.fcm),
                            onCheckedChange = { module.toggle(app) },
                            startAction = { AppIcon(model.catalog, app) },
                            endActions = {
                                if (ui.badge && app.fcm) {
                                    val colors = MiuixTheme.colorScheme
                                    Text(stringResource(R.string.fcm),
                                        Modifier.background(colors.tertiaryContainer, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        color = colors.onTertiaryContainer, style = MiuixTheme.textStyles.footnote2)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
    val title = if (selecting) R.string.select_all else R.string.clear_all
    val count = remember(source) { source?.count { it.fcm } ?: 0 }
    OverlayDialog(
        show = confirming, enableWindowDim = false, largeScreen = false,
        title = stringResource(title), onDismissRequest = { confirming = false },
        summary = if (selecting) stringResource(R.string.confirm_select, count) else stringResource(R.string.confirm_clear),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            TextButton(stringResource(R.string.cancel), { confirming = false }, Modifier.weight(1f))
            TextButton(stringResource(R.string.confirm), {
                if (selecting) module.selectAll(source.orEmpty()) else module.clear()
                confirming = false
            }, Modifier.weight(1f), enabled = policy != null, colors = ButtonDefaults.textButtonColorsPrimary())
        }
    }
}

@Composable
private fun AppIcon(catalog: AppCatalog, app: AppItem) {
    val px = with(LocalDensity.current) { 40.dp.roundToPx() }
    val icon by produceState<Bitmap?>(null, app.id, app.updated, px) { value = catalog.icon(app, px) }
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(MiuixTheme.colorScheme.surfaceContainerHigh)) {
        icon?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
    }
}

@Composable
private fun SortMenu(model: Manager, ready: Boolean, confirm: (Boolean) -> Unit) {
    val ui = model.ui
    val entries = listOf(
        DropdownEntry(listOf(
            DropdownItem(text = stringResource(R.string.show_fcm), selected = ui.badge,
                onClick = { model.configure(ui.copy(badge = !ui.badge)) }),
            DropdownItem(text = stringResource(R.string.show_package), selected = ui.packageName,
                onClick = { model.configure(ui.copy(packageName = !ui.packageName)) }),
        )),
        DropdownEntry(listOf(DropdownItem(text = stringResource(R.string.reverse), selected = ui.reverse,
            onClick = { model.configure(ui.copy(reverse = !ui.reverse)) }))),
        DropdownEntry(Sort.entries.map { sort ->
            DropdownItem(text = stringResource(sort.label), selected = ui.sort == sort,
                onClick = { model.configure(ui.copy(sort = sort)) })
        }),
        DropdownEntry(listOf(
            DropdownItem(text = stringResource(R.string.select_all), enabled = ready, onClick = { confirm(true) }),
            DropdownItem(text = stringResource(R.string.clear_all), enabled = ready, onClick = { confirm(false) }),
        )),
    )
    OverlayIconDropdownMenu(entries = entries, collapseOnSelection = true) {
        Icon(rememberSymbolPainter(MiuixIcons.Symbol.Sort1), stringResource(R.string.sort), Modifier.size(24.dp))
    }
}
