package io.github.howard20181.hyperos.fcmlive

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.blur.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.nav.core.*
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Serializable
private sealed interface Route : NavKey {
    @Serializable data object Main : Route
    @Serializable data object Credits : Route
    @Serializable data class License(val apache: Boolean) : Route
}

private enum class Tab(val title: Int) {
    Home(R.string.home), Apps(R.string.apps), Settings(R.string.settings), About(R.string.about),
}

@Composable
internal fun ManagerUi(model: Manager, open: (External) -> Unit, update: () -> Unit) {
    val stack = rememberNavBackStack<Route>(Route.Main)
    fun push(route: Route) { if (route !in stack) stack.add(route) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    val predictive = model.ui.predictive
    NavDisplay(
        backStack = stack, onBack = ::back, modifier = Modifier.fillMaxSize(),
        transition = if (predictive) NavTransitions.MiuixDefault else NavTransitions.None,
    ) {
        entry<Route.Main> { Shell(model, open, update, ::push) }
        entry<Route.Credits> { CreditsPage(::back) { push(Route.License(true)) } }
        entry<Route.License> { LicensePage(it.apache, ::back) }
    }
    BackHandler(!predictive && stack.size > 1, ::back)
}

@Composable
private fun Shell(model: Manager, open: (External) -> Unit, update: () -> Unit, push: (Route) -> Unit) {
    val pager = rememberPagerState { Tab.entries.size }
    val scope = rememberCoroutineScope()
    var requested by remember { mutableStateOf<Int?>(null) }
    var navigation by remember { mutableStateOf<Job?>(null) }
    val current = requested ?: pager.currentPage
    fun select(tab: Tab) {
        navigation?.cancel()
        requested = tab.ordinal
        navigation = scope.launch(start = CoroutineStart.LAZY) {
            try {
                pager.scrollToPage(tab.ordinal)
            } finally {
                if (navigation === coroutineContext[Job]) requested = null
            }
        }
        navigation?.start()
    }
    val icons = remember {
        listOf(MiuixIcons.Symbol.HomeScreen, MiuixIcons.Symbol.GridView,
            MiuixIcons.Symbol.Settings, MiuixIcons.Symbol.Info).map { it.toImageVector() }
    }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    LaunchedEffect(model, context) {
        for (id in model.module.messages) snackbar.showSnackbar(context.getString(id))
    }
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        snackbarHost = { SnackbarHost(state = snackbar) },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = current == index, onClick = { select(tab) },
                        icon = icons[index], label = stringResource(tab.title),
                    )
                }
            }
        },
    ) { insets ->
        val clearance = PaddingValues(bottom = insets.calculateBottomPadding())
        HorizontalPager(
            state = pager, overscrollEffect = null,
            modifier = Modifier.fillMaxSize().padding(clearance).consumeWindowInsets(clearance),
        ) { index ->
            when (Tab.entries[index]) {
                Tab.Home -> HomePage(model, { select(Tab.Apps) }, { open(External.Diagnostics) }, update)
                Tab.Apps -> AppsPage(model, index == current)
                Tab.Settings -> SettingsPage(model)
                Tab.About -> AboutPage(
                    { open(External.Source) }, { push(Route.License(false)) }, { push(Route.Credits) },
                )
            }
        }
    }
}

@Composable
internal fun Page(
    title: String,
    back: (() -> Unit)? = null,
    state: LazyListState = rememberLazyListState(),
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val behavior = MiuixScrollBehavior()
    val surface = MiuixTheme.colorScheme.surface
    val backdrop = if (Build.VERSION.SDK_INT >= 33 && isRuntimeShaderSupported()) {
        rememberLayerBackdrop(backgroundColor = surface)
    } else null
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 840.dp || (maxWidth >= 600.dp && maxHeight < maxWidth * 1.2f)
        Scaffold(
            modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
            topBar = {
                Box {
                    if (backdrop != null && Build.VERSION.SDK_INT >= 33) {
                        Box(Modifier.matchParentSize().textureBlur(
                            backdrop = backdrop, shape = RectangleShape, blurRadius = 25f,
                            colors = BlurDefaults.blurColors(
                                blendColors = listOf(BlendColorEntry(color = surface.copy(alpha = 0.8f))),
                            ),
                        ))
                    }
                    TopAppBar(
                        title = title, expandable = !wide,
                        color = if (backdrop == null) surface else Color.Transparent,
                        scrollBehavior = behavior,
                        navigationIcon = {
                            if (back != null) IconButton(onClick = back) {
                                Icon(rememberSymbolPainter(MiuixIcons.Symbol.Back),
                                    stringResource(R.string.back), Modifier.size(24.dp))
                            }
                        },
                        actions = actions,
                    )
                }
            },
        ) { insets ->
            LazyColumn(
                state = state, contentPadding = insets, overscrollEffect = null,
                modifier = Modifier.fillMaxSize()
                    .then(if (backdrop != null && Build.VERSION.SDK_INT >= 33) Modifier.layerBackdrop(backdrop) else Modifier)
                    .background(surface)
                    .scrollEndHaptic()
                    .overScrollVertical(onOffsetChanged = { behavior.state.overscrollOffset = it })
                    .nestedScroll(behavior.nestedScrollConnection),
            ) {
                content()
                item(contentType = "bottom") { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

internal val group = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp).fillMaxWidth()
