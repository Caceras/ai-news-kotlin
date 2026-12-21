package com.caceras.aibrief

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import com.caceras.aibrief.ui.components.rememberRadio
import com.caceras.aibrief.ui.components.FloatingRadio
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.caceras.aibrief.data.NewsArticle
import com.caceras.aibrief.data.NewsCategory
import com.caceras.aibrief.data.StorySearch
import com.caceras.aibrief.ui.components.ArticleImageCache
import com.caceras.aibrief.ui.components.ArticleReader
import com.caceras.aibrief.ui.components.rememberLinkOpener
import com.caceras.aibrief.ui.components.LocalReadStories
import com.caceras.aibrief.ui.components.LeadStory
import com.caceras.aibrief.ui.components.RowCard
import com.caceras.aibrief.ui.components.Rule
import com.caceras.aibrief.ui.components.SectionRibbon
import com.caceras.aibrief.ui.components.spokenAs
import com.caceras.aibrief.ui.theme.AiBriefTheme
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.BriefShapes
import com.caceras.aibrief.ui.theme.Measure
import com.caceras.aibrief.ui.theme.Motion
import com.caceras.aibrief.ui.theme.Space
import com.caceras.aibrief.update.UpdateBanner
import com.caceras.aibrief.update.UpdateState
import com.caceras.aibrief.update.UpdateViewModel
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SUPPORT_EMAIL = "rikicaceras@gmail.com"
private const val PRIVACY_URL = "https://github.com/Caceras/ai-news-kotlin/blob/main/PRIVACY.md"
private const val CONTACT_URL = "https://github.com/Caceras/ai-news-kotlin/blob/main/CONTACT.md"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Launch disk reads in parallel with edge-to-edge and Compose setup.
        val news = viewModels<NewsViewModel> { NewsViewModel.Factory }.value
        enableEdgeToEdge()
        setContent {
            AiBriefTheme {
                val updateViewModel: UpdateViewModel = viewModel()
                AiBriefApp(news, updateViewModel)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        ArticleImageCache.onTrimMemory(level)
    }
}

/**
 * The current time, ticking once a minute while the app is in front and
 * stopping in the background.
 */
@Composable
private fun rememberNow(): Instant {
    val lifecycleOwner = LocalLifecycleOwner.current
    val now by produceState(Instant.now(), lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = Instant.now()
                delay(60_000)
            }
        }
    }
    return now
}

private enum class NavTab(val label: String) { HOME("News"), MODELS("Models") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiBriefApp(viewModel: NewsViewModel, updateViewModel: UpdateViewModel) {
    val edition by viewModel.uiState.collectAsStateWithLifecycle()
    // Report the first frame with the edition so Android vitals can
    // measure time to full display.
    ReportDrawnWhen { !edition.isLoading }
    // Restore the reader, its font scale and the saved list in one frame. A
    // transient empty list would also consume a restored LazyListState.
    if (edition.isLoading) {
        Box(Modifier.fillMaxSize().background(Brief.colors.paper), contentAlignment = Alignment.Center) {
            val slow by produceState(false) {
                delay(Motion.pageMillis.toLong())
                value = true
            }
            if (slow) LoadingIndicator()
        }
        return
    }
    // Let the first edition reach the renderer before starting background
    // directory indexing, network refreshes or the direct-install check.
    LaunchedEffect(viewModel) {
        withFrameNanos { }
        if (viewModel.onEditionDrawn()) updateViewModel.checkForUpdate()
    }
    // Breaking news loses its flag a day after it broke, on every screen.
    val now = rememberNow()
    val hour = now.epochSecond / 3600
    val state = edition.copy(
        articles = remember(edition.articles, hour) { edition.articles.map { it.asOf(now) } },
        savedArticles = remember(edition.savedArticles, hour) { edition.savedArticles.map { it.asOf(now) } },
    )
    val updates = updateViewModel.state.collectAsStateWithLifecycle()
    val hasUpdate by remember(updates) { derivedStateOf { updates.value !is UpdateState.Idle } }
    var currentTab by rememberSaveable { mutableStateOf(NavTab.HOME) }
    var selectedArticleId by rememberSaveable { mutableStateOf<String?>(null) }
    // Stories opened from inside a story (series parts), so Back returns to
    // the part the reader came from before it returns to the front page.
    var readerTrail by rememberSaveable(stateSaver = ReaderTrail.Saver) { mutableStateOf(ReaderTrail()) }
    // Where to land in the story Back returns to; consumed when it opens.
    var returnTo by remember { mutableStateOf<TrailStop?>(null) }
    // A back swipe in progress over the open story, and where the story was
    // left when the swipe completed, so it fades out from there.
    var backProgress by remember { mutableFloatStateOf(0f) }
    var backEdge by remember { mutableIntStateOf(0) }
    var exitProgress by remember { mutableFloatStateOf(0f) }
    var searchShown by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // The open story stays on screen when it leaves both lists, such as
    // removing a saved story the current edition no longer carries, so the
    // reader can save it again instead of being thrown back to the feed.
    var lastShownArticle by remember { mutableStateOf<NewsArticle?>(null) }
    val playlist = remember(state.articles, state.savedArticles) {
        (state.articles + state.savedArticles).distinctBy { it.id }
    }
    val listedArticle = playlist.firstOrNull { it.id == selectedArticleId }
    val selectedArticle = listedArticle ?: lastShownArticle?.takeIf { it.id == selectedArticleId }
    SideEffect { if (listedArticle != null) lastShownArticle = listedArticle }
    LaunchedEffect(selectedArticle?.id) { selectedArticle?.let(viewModel::markRead) }
    val pagerState = rememberPagerState(initialPage = currentTab.ordinal,
        pageCount = { NavTab.entries.size })
    val scope = rememberCoroutineScope()
    val homeListState = rememberLazyListState()
    // A background edition can change both the lead and which rows have
    // thumbnails. Keep the current edition under the finger until the top
    // is reached. Explicit refresh and search always use the newest copy.
    val browsing by remember(homeListState) {
        derivedStateOf { homeListState.canScrollBackward || homeListState.isScrollInProgress }
    }
    var displayed by remember { mutableStateOf(state.articles) }
    val feed = feedForViewport(displayed, state.articles, browsing, searchShown)
    SideEffect { displayed = feed }
    val modelsListState = rememberLazyListState()
    // Once both pages have been visited, reuse the two visible windows of
    // rows. Never pay for the second tab on a news-only cold start.
    var keepBoth by remember { mutableStateOf(false) }
    val radio = rememberRadio()
    var menu by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val keyboard = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val keyboardVisible by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    val context = LocalContext.current
    val openLink = rememberLinkOpener()

    fun selectTab(tab: NavTab) {
        keyboard?.hide()
        searchShown = false
        query = ""
        // Tapping the tab you are on returns to its top, like every Android app;
        // on Latest it also fetches the newest edition.
        if (tab == currentTab) {
            val list = when (tab) {
                NavTab.HOME -> homeListState
                NavTab.MODELS -> modelsListState
            }
            if (list.canScrollBackward) scope.launch { list.animateScrollToItem(0) }
            if (tab == NavTab.HOME) {
                viewModel.refresh(userRequested = true)
                updateViewModel.checkForUpdate()
            }
        }
        currentTab = tab
        if (pagerState.settledPage != tab.ordinal || pagerState.isScrollInProgress) {
            scope.launch { pagerState.animateScrollToPage(tab.ordinal, animationSpec = tween(Motion.tabMillis)) }
        }
    }

    val onNews by rememberUpdatedState(selectedArticle == null && currentTab == NavTab.HOME)
    LaunchedEffect(onNews) {
        if (!onNews) snackbar.currentSnackbarData?.takeIf {
            it.visuals.message == NewsViewModel.OFFLINE_NOTICE
        }?.dismiss()
    }
    LaunchedEffect(Unit) {
        viewModel.notices.collect { message ->
            if (!onNews && message == NewsViewModel.OFFLINE_NOTICE) return@collect
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }
    // A story restored after the app was reclaimed, or dropped by a newer
    // edition, must not reopen later out of nowhere once the device copy loads.
    LaunchedEffect(selectedArticle) {
        if (selectedArticle == null) {
            selectedArticleId = null
            readerTrail = ReaderTrail()
        }
    }
    LaunchedEffect(pagerState.settledPage) {
        currentTab = NavTab.entries[pagerState.settledPage]
        if (currentTab == NavTab.MODELS) keepBoth = true
        if (currentTab != NavTab.HOME) { searchShown = false; query = ""; keyboard?.hide() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshIfStale()
        (updates.value as? UpdateState.NeedsPermission)?.let { updateViewModel.retryInstall(it.apk) }
    }
    fun openFromFeed(article: NewsArticle) {
        readerTrail = ReaderTrail()
        returnTo = null
        lastShownArticle = article
        selectedArticleId = article.id
    }
    // Saves or removes a story and says so; a removal can be undone, putting
    // the story back where it was on the shelf.
    fun toggleSaved(article: NewsArticle) {
        val shelfIndex = state.savedArticles.indexOfFirst { it.id == article.id }
        viewModel.toggleSaved(article)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (shelfIndex < 0) {
                snackbar.showSnackbar("Saved for offline reading",
                    duration = SnackbarDuration.Short)
            } else if (snackbar.showSnackbar("Removed from your reading list",
                    actionLabel = "Undo", duration = SnackbarDuration.Short) ==
                SnackbarResult.ActionPerformed) {
                viewModel.restoreSaved(article, shelfIndex)
            }
        }
    }
    // Clearing the read list is one tap, so it can be undone like removing a saved story.
    fun clearReadHistory() {
        val forgotten = viewModel.clearReadHistory()
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (snackbar.showSnackbar("Reading history cleared", actionLabel = "Undo",
                    duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                viewModel.restoreReadHistory(forgotten)
            }
        }
    }
    fun closeReader(fromProgress: Float = 0f) {
        exitProgress = fromProgress
        backProgress = 0f
        val (stop, rest) = readerTrail.pop()
        returnTo = stop
        readerTrail = rest
        selectedArticleId = stop?.id
    }

    // The open story shrinks and slides with a back swipe, previewing that
    // Back leaves it; letting go closes it, cancelling springs it back.
    PredictiveBackHandler(enabled = selectedArticle != null) { swipe ->
        var last = 0f
        try {
            swipe.collect { event ->
                backEdge = event.swipeEdge
                last = event.progress
                backProgress = last
            }
            closeReader(fromProgress = last)
        } catch (e: CancellationException) {
            backProgress = 0f
            throw e
        }
    }
    BackHandler(enabled = selectedArticle == null && (searchShown || currentTab != NavTab.HOME)) {
        when {
            searchShown -> { searchShown = false; query = ""; keyboard?.hide() }
            else -> selectTab(NavTab.HOME)
        }
    }

    val c = Brief.colors
    // The masthead colour runs up under the status bar and the tab bar's colour
    // down under the navigation bar; content respects system bars, cutouts and
    // the keyboard.
    val bottomInset = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)
    Box(Modifier.fillMaxSize().background(c.paper)
        .padding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top).asPaddingValues())) {
        Box(Modifier.fillMaxSize()
            .padding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal).asPaddingValues())) {
            val panel = if (radio.id != null && !keyboardVisible) 86.dp else 0.dp
            // Keep News mounted behind the reader, without repainting it
            // under an opaque article. A predictive swipe reveals it again.
            val reader = updateTransition(selectedArticle, label = "reader")
            // With the tab bar hidden for the keyboard, the list stops above the keyboard.
            Column(Modifier.fillMaxSize()
                .then(if (selectedArticle == null) Modifier else Modifier.clearAndSetSemantics {})
                .drawWithContent {
                    if (reader.currentState == null || reader.targetState == null || backProgress > 0f) drawContent()
                }
                .then(if (keyboardVisible) Modifier.windowInsetsPadding(bottomInset)
                else Modifier)) {
                CompositionLocalProvider(LocalReadStories provides state.readIds) {
                    HorizontalPager(state = pagerState, modifier = Modifier.weight(1f),
                        beyondViewportPageCount = if (keepBoth) 1 else 0) { page ->
                        when (NavTab.entries[page]) {
                            NavTab.HOME -> Column(Modifier.fillMaxSize()) {
                                Masthead(
                                    more = { menu = true },
                                    hasUpdate = hasUpdate,
                                    onHome = { selectTab(NavTab.HOME) },
                                    onSearch = {
                                        searchShown = !searchShown
                                        query = ""
                                        if (searchShown) viewModel.selectCategory(NewsCategory.ALL)
                                        else keyboard?.hide()
                                        homeListState.requestScrollToItem(0)
                                    },
                                )
                                FeedScreen(state.copy(articles = feed), homeListState,
                                    searchShown, query,
                                    onQueryChange = {
                                        if (it != query) homeListState.requestScrollToItem(0)
                                        query = it
                                    },
                                    onCloseSearch = {
                                        query = ""; searchShown = false; keyboard?.hide()
                                        homeListState.requestScrollToItem(0)
                                    },
                                    onOpenArticle = { keyboard?.hide(); openFromFeed(it) },
                                    panel = panel,
                                    onRefresh = {
                                        viewModel.refresh(userRequested = true)
                                        updateViewModel.checkForUpdate()
                                    })
                            }
                            NavTab.MODELS -> {
                                val index by viewModel.models.collectAsStateWithLifecycle()
                                ModelsScreen(index, modelsListState, openLink, panel,
                                    active = currentTab == NavTab.MODELS && selectedArticle == null)
                            }
                        }
                    }
                }
                if (!keyboardVisible) BottomNavigation(currentTab, bottomInset, ::selectTab)
            }
            reader.AnimatedContent(modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    // Both surfaces are full size. Avoid animating an empty
                    // screen and running a second spring after the fade.
                    val enter = if (targetState == null) EnterTransition.None else fadeIn(tween(Motion.pageMillis))
                    val exit = if (initialState == null) ExitTransition.None else fadeOut(tween(Motion.pageMillis))
                    (enter togetherWith exit).using(null)
                },
                // A refreshed copy of the open story updates in place, keeping the reader's place.
                contentKey = { it?.id }) { article ->
                if (article != null) {
                    // The story leaving keeps the shape the swipe left it in while it fades.
                    val shift = with(LocalDensity.current) { Motion.backPreviewShift.toPx() }
                    val start = returnTo?.takeIf { it.id == article.id }
                    val readerListState = rememberLazyListState(start?.index ?: 0, start?.offset ?: 0)
                    Box(Modifier.fillMaxSize().windowInsetsPadding(bottomInset)
                        // Hit-test the entire reader so blank space never passes taps to News.
                        .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                        .graphicsLayer {
                            val preview = if (article.id == selectedArticleId) backProgress else exitProgress
                            val scale = BackPreview.scale(preview)
                            scaleX = scale
                            scaleY = scale
                            translationX = BackPreview.direction(backEdge) * shift * preview.coerceIn(0f, 1f)
                            if (preview > 0f) {
                                shape = BriefShapes.card
                                clip = true
                            }
                    }) {
                        ArticleReader(article, state.savedArticles.any { it.id == article.id },
                            radio = radio,
                            onToggleSaved = { toggleSaved(article) },
                            onShare = { context.shareArticle(article) },
                            onOpenSource = { openLink(article.url) },
                            onReportError = { context.reportError(article) },
                            onBack = { closeReader() },
                            listState = readerListState,
                            textSize = state.readerTextSize,
                            onCycleTextSize = viewModel::cycleReaderTextSize,
                            seriesParts = article.series?.let { series ->
                                (state.articles + state.savedArticles).filter { it.series?.id == series.id }
                                    .distinctBy { it.id }.sortedBy { it.series?.part }
                            }.orEmpty(),
                            upNext = remember(article, state.articles, readerTrail, state.readIds) {
                                UpNext.after(article, state.articles, readerTrail.stops.map { it.id }.toSet(), state.readIds)
                            },
                            onOpenArticle = { next ->
                                if (next.id != article.id) {
                                    readerTrail = readerTrail.push(TrailStop(article.id,
                                        readerListState.firstVisibleItemIndex,
                                        readerListState.firstVisibleItemScrollOffset))
                                    returnTo = null
                                    selectedArticleId = next.id
                                }
                            })
                    }
                }
            }
            if (!keyboardVisible && radio.id != null) {
                val playerBottom by animateDpAsState(
                    if (selectedArticle == null) Measure.aboveTabs else Space.s,
                    tween(Motion.pageMillis), label = "playerBottom")
                FloatingRadio(radio,
                    Modifier.align(Alignment.BottomCenter).windowInsetsPadding(bottomInset)
                        .padding(horizontal = Space.m)
                        .offset { IntOffset(0, -playerBottom.roundToPx()) },
                    playlist, ::openFromFeed)
            }
            if (menu) ModalBottomSheet(onDismissRequest = { menu = false }, containerColor = c.card) {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
                    if (hasUpdate) item("update") {
                        UpdateBanner(updates.value, updateViewModel::downloadAndInstall,
                            updateViewModel::requestInstallPermission, updateViewModel::dismiss,
                            Modifier.padding(horizontal = Space.gutter))
                    }
                    item {
                        SectionRibbon("Saved")
                        if (state.savedArticles.isEmpty()) Text("Bookmark a story to read it here offline.",
                            style = Brief.type.deck, color = c.inkMuted,
                            modifier = Modifier.padding(horizontal = Space.l, vertical = Space.m))
                    }
                    items(state.savedArticles, key = { it.id }) { saved ->
                        SavedRow(saved, { menu = false; openFromFeed(saved) }, { toggleSaved(saved) })
                    }
                    item {
                        Spacer(Modifier.height(Space.m))
                        Text("AI Brief · ${BuildConfig.VERSION_NAME}", style = Brief.type.button,
                            color = c.ink, modifier = Modifier.padding(horizontal = Space.l))
                        Text("Automated briefs link to their sources. English narration by Kokoro.",
                            style = Brief.type.meta, color = c.inkMuted, modifier = Modifier.padding(horizontal = Space.l, vertical = Space.s))
                        Row(Modifier.padding(horizontal = Space.s)) {
                            TextButton(onClick = { openLink(PRIVACY_URL) }) { Text("Privacy", color = c.ink) }
                            TextButton(onClick = { openLink(CONTACT_URL) }) { Text("Contact", color = c.ink) }
                        }
                        if (state.readIds.isNotEmpty()) TextButton(
                            onClick = { menu = false; clearReadHistory() }, modifier = Modifier.padding(horizontal = Space.s)
                        ) { Text("Clear reading history", color = c.ink) }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(bottomInset)
                .padding(start = Space.gutter, end = Space.gutter,
                    bottom = panel + if (selectedArticle == null && !keyboardVisible) 64.dp else Space.gutter))
        }
    }
}

@Composable
private fun Masthead(more: () -> Unit, hasUpdate: Boolean, onHome: () -> Unit, onSearch: () -> Unit) {
    val c = Brief.colors
    Row(Modifier.fillMaxWidth().background(c.paper).padding(horizontal = Space.s, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = more) {
            Box {
                Icon(Icons.Outlined.MoreHoriz,
                    if (hasUpdate) "Saved and settings, app update" else "Saved and settings", tint = c.ink)
                if (hasUpdate) Box(Modifier.align(Alignment.TopEnd).size(Space.s)
                    .background(c.breakingInk, BriefShapes.pill))
            }
        }
        Text("AI Brief", style = Brief.type.wordmark, color = c.ink, textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                .clickable(role = Role.Button, onClickLabel = "Go to latest stories", onClick = onHome))
        IconButton(onClick = onSearch) {
            Icon(Icons.Outlined.Search, "Search articles", tint = c.ink)
        }
    }
}

@Composable
private fun BottomNavigation(
    activeTab: NavTab,
    bottomInset: WindowInsets = WindowInsets(0),
    onSelect: (NavTab) -> Unit,
) {
    val c = Brief.colors
    // The bar's colour continues under the system navigation bar; the tabs sit above it.
    Column(Modifier.background(c.card).windowInsetsPadding(bottomInset)) {
        Rule()
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            NavTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Column(Modifier.weight(1f).heightIn(min = 56.dp)
                    .selectable(selected, role = Role.Tab) { onSelect(tab) }
                    .padding(vertical = Space.s), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Text(tab.label, style = Brief.type.button, color = if (selected) c.ink else c.inkMuted)
                    Spacer(Modifier.height(Space.xs))
                    Box(Modifier.width(Space.l).height(Space.xxs).background(if (selected) c.ink else c.card))
                }
            }
        }
    }
}

// Pull-to-refresh is still marked experimental in Material 3 1.3.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedScreen(
    state: NewsUiState,
    listState: LazyListState,
    searchShown: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onOpenArticle: (NewsArticle) -> Unit,
    panel: androidx.compose.ui.unit.Dp,
    onRefresh: () -> Unit,
) {
    val c = Brief.colors
    val focus = remember { FocusRequester() }
    // The spinner under the finger shows only for a refresh the reader pulled
    // for; the launch and resume refreshes stay silent.
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(state.isRefreshing, pulled) { if (!state.isRefreshing) pulled = false }
    val pullState = rememberPullToRefreshState()
    val keyboard = LocalSoftwareKeyboardController.current
    // "Updated 5 min ago" never goes stale on screen.
    val now = rememberNow()
    // Refiltered only when the edition, topic or query changes, not on every
    // recomposition such as the refresh indicator toggling.
    val articles = if (query.isBlank()) state.articles else {
        val matches by produceState(state.articles, state.articles, query) {
            value = withContext(Dispatchers.Default) { StorySearch.filter(state.articles, query) }
        }
        matches
    }
    val layout = remember(articles, now.epochSecond / 3600) { FeedLayout.compose(articles, now) }
    // Returning from a result should restore the list without reopening the keyboard.
    LaunchedEffect(searchShown) { if (searchShown && query.isEmpty()) focus.requestFocus() }

    Column(Modifier.fillMaxSize().wrapContentWidth().widthIn(max = Measure.page)) {
        if (searchShown) {
            OutlinedTextField(query, onQueryChange,
                placeholder = { Text("Search stories, writers or topics", style = Brief.type.deck) },
                leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(20.dp)) },
                // With words typed, the cross clears them and keeps the keyboard up for
                // another try; on an empty field it closes search.
                trailingIcon = { IconButton(onClick = {
                    if (query.isEmpty()) onCloseSearch() else { onQueryChange(""); focus.requestFocus() }
                }) {
                    Icon(Icons.Outlined.Close, if (query.isEmpty()) "Close search" else "Clear search",
                        Modifier.size(20.dp))
                } },
                singleLine = true, shape = BriefShapes.button,
                // Results filter as the reader types, so the keyboard's search key just puts it away.
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                textStyle = Brief.type.deck,
                modifier = Modifier.fillMaxWidth().background(c.card)
                    .padding(horizontal = Space.gutter, vertical = Space.m)
                    .focusRequester(focus),
            )
        }
        val pullRefreshing = pulled && state.isRefreshing
        // Search filters the stories already on screen, so there is nothing to pull for.
        Box(Modifier.weight(1f).pullToRefresh(pullRefreshing, pullState, enabled = !searchShown) {
            pulled = true
            onRefresh()
        }) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = Space.xl + panel)) {
                if (searchShown) {
                    item("results-label") {
                        Text("${articles.size} ${if (articles.size == 1) "story" else "stories"}" +
                            if (query.isBlank()) " in AI Brief" else " found",
                            style = Brief.type.meta, color = c.inkMuted,
                            // TalkBack announces the new count as the reader types.
                            modifier = Modifier.padding(horizontal = Space.gutter, vertical = Space.s)
                                .semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    items(articles, key = { "result-${it.id}" }) { article ->
                        RowCard(article) { onOpenArticle(article) }
                    }
                } else {
                    layout.lead?.let { story ->
                        item("lead", contentType = "lead") {
                            LeadStory(story) { onOpenArticle(story) }
                        }
                    }
                    if (layout.latest.isNotEmpty()) item("latest", contentType = "section") {
                        Row(Modifier.fillMaxWidth().padding(start = Space.l, end = Space.l, top = Space.xl, bottom = Space.xs),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("Latest", style = Brief.type.headlineSmall, color = c.ink,
                                modifier = Modifier.semantics { heading() })
                            if (state.freshness != com.caceras.aibrief.data.FeedFreshness.LIVE) {
                                Text(editionLabel(state.freshness, state.lastUpdated, now),
                                    modifier = Modifier.weight(1f).padding(start = Space.s), textAlign = TextAlign.End,
                                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    style = Brief.type.meta, color = c.inkMuted)
                            }
                        }
                    }
                    itemsIndexed(layout.latest, key = { _, item -> "story-${item.id}" },
                        contentType = { index, _ -> if (index < 2) "illustrated" else "headline" }) { index, story ->
                        RowCard(story, thumbnail = index < 2) { onOpenArticle(story) }
                    }
                }
                if (articles.isEmpty()) {
                    item("empty") {
                        val copy = emptyFeedCopy(query, NewsCategory.ALL)
                        Column(Modifier.fillMaxWidth().padding(horizontal = Space.xl, vertical = Space.section)) {
                            Text(copy.title, style = Brief.type.headline, color = c.ink)
                            Spacer(Modifier.height(Space.m))
                            Text(copy.hint, style = Brief.type.deck, color = c.inkMuted)
                        }
                    }
                }
            }
            PullToRefreshDefaults.Indicator(state = pullState, isRefreshing = pullRefreshing,
                modifier = Modifier.align(Alignment.TopCenter), containerColor = c.card, color = c.accent)
        }
    }
}

/**
 * A saved story. Swiping it sideways removes it from the shelf (the snackbar
 * offers Undo); TalkBack users get the same as a "Remove from Saved" action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavedRow(article: NewsArticle, onOpen: () -> Unit, onRemove: () -> Unit) {
    val c = Brief.colors
    val swipe = rememberSwipeToDismissBoxState()
    LaunchedEffect(swipe.currentValue) {
        if (swipe.currentValue != SwipeToDismissBoxValue.Settled) onRemove()
    }
    SwipeToDismissBox(swipe,
        modifier = Modifier.semantics {
            customActions = listOf(CustomAccessibilityAction("Remove from Saved") { onRemove(); true })
        },
        backgroundContent = {
            val towardStart = swipe.dismissDirection == SwipeToDismissBoxValue.EndToStart
            Row(Modifier.fillMaxSize().background(c.masthead).padding(horizontal = Space.gutter),
                horizontalArrangement = if (towardStart) Arrangement.End else Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.BookmarkRemove, null, Modifier.size(22.dp), tint = c.onMasthead)
                Spacer(Modifier.width(Space.s))
                Text("Remove", style = Brief.type.meta, color = c.onMasthead)
            }
        }) {
        RowCard(article, onOpen)
    }
}

/** Shown for the moment it takes to read this device's copy of the edition. */
@Composable
private fun LoadingIndicator() {
    Box(Modifier.fillMaxWidth().padding(vertical = Space.section)
        .semantics { contentDescription = "Loading stories" }, contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp), color = Brief.colors.accent, strokeWidth = 2.dp)
    }
}

private fun Context.startOrExplain(intent: Intent, unavailable: String) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, unavailable, Toast.LENGTH_LONG).show()
    }
}

private fun Context.shareArticle(article: NewsArticle) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        // The share sheet previews the headline, and mail apps use it as the subject.
        putExtra(Intent.EXTRA_TITLE, article.title)
        putExtra(Intent.EXTRA_SUBJECT, article.title)
        putExtra(Intent.EXTRA_TEXT, shareText(article))
    }
    startOrExplain(Intent.createChooser(shareIntent, "Share article"), "No app is available for sharing.")
}

private fun Context.reportError(article: NewsArticle) {
    val email = correctionEmail(article, "${BuildConfig.VERSION_NAME} (build ${BuildConfig.BUILD_NUMBER})")
    val intent = Intent(Intent.ACTION_SENDTO, mailtoUri(SUPPORT_EMAIL, email.subject, email.body).toUri()).apply {
        putExtra(Intent.EXTRA_SUBJECT, email.subject)
        putExtra(Intent.EXTRA_TEXT, email.body)
    }
    startOrExplain(intent, "No email app is set up. Write to $SUPPORT_EMAIL.")
}
