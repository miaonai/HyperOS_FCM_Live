package io.github.howard20181.hyperos.fcmlive

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.blur.*
import top.yukonga.miuix.kmp.glass.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.material.GlassDefaults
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
    @Serializable data object Contributors : Route
    @Serializable data class License(val document: ProjectLicense) : Route
}

private enum class Tab(val title: Int) {
    Home(R.string.home), Apps(R.string.apps), Settings(R.string.settings), About(R.string.about),
}

internal val LocalBarPadding = compositionLocalOf { PaddingValues() }
internal val LocalPageBackdrop = compositionLocalOf<LayerBackdrop?> { null }

@Composable
private fun scene(): LayerBackdrop? =
    if (Build.VERSION.SDK_INT >= 33 && isRuntimeShaderSupported()) {
        rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
    } else null

private fun Modifier.recordScene(layer: LayerBackdrop?): Modifier =
    if (layer != null && Build.VERSION.SDK_INT >= 33) layerBackdrop(layer) else this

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
        entry<Route.Credits> {
            CreditsPage(::back, { push(Route.Contributors) }, { push(Route.License(it)) }, open)
        }
        entry<Route.Contributors> { ContributorsPage(::back, open) }
        entry<Route.License> { LicensePage(it.document, ::back) }
    }
    BackHandler(!predictive && stack.size > 1, ::back)
}

// animateScrollToPage can pre-jump on long trips. Animate the entire distance
// in one scroll session so a new tap or drag can take over mid-page.
private suspend fun PagerState.slideTo(target: Int) {
    scroll {
        updateTargetPage(target)
        val start = currentPage + currentPageOffsetFraction
        val duration = if (abs(target - start) > 2f) 400 else 300
        animate(start, target.toFloat(), animationSpec = tween(duration, easing = EaseInOut)) { page, _ ->
            val stride = layoutInfo.pageSize + layoutInfo.pageSpacing
            scrollBy((page - currentPage - currentPageOffsetFraction) * stride)
        }
    }
}

@Composable
private fun Shell(model: Manager, open: (External) -> Unit, update: () -> Unit, push: (Route) -> Unit) {
    val pager = rememberPagerState { Tab.entries.size }
    val scope = rememberCoroutineScope()
    var requested by remember { mutableStateOf<Int?>(null) }
    var navigation by remember { mutableStateOf<Job?>(null) }
    val current = requested ?: pager.currentPage
    fun select(tab: Tab) {
        if (tab.ordinal == current && !pager.isScrollInProgress) return
        navigation?.cancel()
        requested = tab.ordinal
        navigation = scope.launch(start = CoroutineStart.LAZY) {
            try {
                pager.slideTo(tab.ordinal)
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
    val scene = scene()
    val tabs = Tab.entries.mapIndexed { index, tab ->
        GlassNavigationItem(icons[index], stringResource(tab.title))
    }
    val context = LocalContext.current
    LaunchedEffect(model, context) {
        for (id in model.module.messages) snackbar.showSnackbar(context.getString(id))
    }
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        snackbarHost = { SnackbarHost(state = snackbar) },
        bottomBar = {
            if (!model.ui.floatingBar) {
                NavigationBar {
                    Tab.entries.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = index == current, onClick = { select(tab) },
                            icon = icons[index], label = stringResource(tab.title),
                        )
                    }
                }
            } else {
                val safe = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                Box(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    contentAlignment = Alignment.BottomCenter) {
                    GlassNavigationBar(
                        items = tabs, selectedIndex = current, onSelect = { select(Tab.entries[it]) },
                        backdrop = scene, defaultWindowInsetsPadding = false,
                        style = GlassDefaults.style(MiuixTheme.colorScheme.surface.luminance() < 0.5f),
                        modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth()
                            .padding(horizontal = 24.dp).padding(top = 20.dp, bottom = maxOf(24.dp, safe + 8.dp)),
                    )
                }
            }
        },
    ) { insets ->
        CompositionLocalProvider(LocalBarPadding provides insets, LocalPageBackdrop provides scene) {
            HorizontalPager(
                state = pager, overscrollEffect = null,
                modifier = Modifier.fillMaxSize().recordScene(scene).background(MiuixTheme.colorScheme.surface),
            ) { index ->
                when (Tab.entries[index]) {
                    Tab.Home -> HomePage(model, { open(External.Diagnostics) }, update)
                    Tab.Apps -> AppsPage(model, index == current)
                    Tab.Settings -> SettingsPage(model)
                    Tab.About -> AboutPage(
                        index == current,
                        { open(External.GitHub(REPO)) }, { push(Route.License(ProjectLicense.Gpl)) }, { push(Route.Credits) },
                    )
                }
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
    overlay: @Composable BoxScope.(LayerBackdrop?) -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val behavior = MiuixScrollBehavior()
    val surface = MiuixTheme.colorScheme.surface
    val backdrop = scene()
    val bar = LocalBarPadding.current
    val direction = LocalLayoutDirection.current
    val scrolled by remember(state) { derivedStateOf { state.canScrollBackward } }
    BoxWithConstraints(Modifier.fillMaxSize().background(surface), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 840.dp || (maxWidth >= 600.dp && maxHeight < maxWidth * 1.2f)
        Scaffold(
            modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
            topBar = {
                GlassTopAppBar(
                    title = title, expandable = !wide, isContentScrolled = scrolled,
                    backdrop = backdrop, progressiveBlur = true, scrollBehavior = behavior,
                    style = GlassDefaults.style(surface.luminance() < 0.5f),
                    navigationIcon = {
                        if (back != null) GlassIconButton(onClick = back) {
                            Icon(rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                                stringResource(R.string.back), Modifier.size(28.dp))
                        }
                    },
                    actions = actions,
                )
            },
        ) { insets ->
            LazyColumn(
                state = state, overscrollEffect = null,
                contentPadding = PaddingValues(
                    start = insets.calculateStartPadding(direction), end = insets.calculateEndPadding(direction),
                    top = insets.calculateTopPadding() + 12.dp,
                    bottom = maxOf(bar.calculateBottomPadding(), insets.calculateBottomPadding() + 16.dp),
                ),
                modifier = Modifier.fillMaxSize().recordScene(backdrop)
                    .background(surface)
                    .scrollEndHaptic()
                    .overScrollVertical(onOffsetChanged = { behavior.state.overscrollOffset = it })
                    .nestedScroll(behavior.nestedScrollConnection),
            ) {
                content()
            }
        }
        overlay(backdrop)
    }
}

internal val group = Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp).fillMaxWidth()
