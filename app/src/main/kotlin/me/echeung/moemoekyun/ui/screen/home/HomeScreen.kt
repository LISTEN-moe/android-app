package me.echeung.moemoekyun.ui.screen.home

import android.content.ComponentName
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.collections.immutable.ImmutableList
import me.echeung.moemoekyun.R
import me.echeung.moemoekyun.domain.songs.model.DomainSong
import me.echeung.moemoekyun.service.PlaybackService
import me.echeung.moemoekyun.ui.common.BackgroundBox
import me.echeung.moemoekyun.ui.common.CastButton
import me.echeung.moemoekyun.ui.common.rememberToolbarScrollBehavior
import me.echeung.moemoekyun.ui.common.toolbarColors
import me.echeung.moemoekyun.ui.util.plus

@Composable
fun HomeScreen(
    onNavigateSearch: () -> Unit,
    onNavigateRankings: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateAbout: () -> Unit,
    onNavigateLogin: () -> Unit,
    onNavigateRegister: () -> Unit,
    onShowHistory: (ImmutableList<DomainSong>, String?) -> Unit,
    screenModel: HomeScreenModel = hiltViewModel(),
) {
    val toolbarScrollBehavior = rememberToolbarScrollBehavior()
    val context = LocalContext.current

    val state by screenModel.state.collectAsStateWithLifecycle()

    val radioState by screenModel.radioState.collectAsStateWithLifecycle()
    val isAuthenticated = state.user != null

    val historyState by screenModel.historyState.collectAsStateWithLifecycle()

    val visualizerState by screenModel.visualizerState.collectAsStateWithLifecycle()
    val isVisualizerEnabled by screenModel.isVisualizerEnabled.collectAsStateWithLifecycle()

    LaunchedEffect(historyState) {
        val current = historyState
        if (current is HistoryState.Loaded) {
            onShowHistory(current.songs, "https://listen.moe/music/history")
            screenModel.resetHistoryState()
        }
    }

    val player by produceState<MediaController?>(null) {
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))

        // Build the MediaController asynchronously
        val controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()

        // Set up a listener to handle the controller when it's ready
        controllerFuture.addListener(
            { value = controllerFuture.get() },
            MoreExecutors.directExecutor(),
        )
    }

    PlayerScaffold(
        radioState = radioState,
        mediaController = player,
        accentColor = state.accentColor,
        visualizerState = visualizerState,
        isVisualizerEnabled = isVisualizerEnabled,
        onSetVisualizerActive = screenModel::setVisualizerActive,
        initialExpanded = screenModel.initialPlayerExpanded,
        onExpandedChange = screenModel::setPlayerExpanded,
        onClickStation = screenModel::toggleLibrary,
        onClickHistory = {
            screenModel.loadHistory()
        },
        toggleFavorite = screenModel::toggleFavorite.takeIf { isAuthenticated },
        content = { playerPadding ->
            Scaffold(
                modifier = Modifier.nestedScroll(toolbarScrollBehavior.nestedScrollConnection),
                topBar = {
                    HomeToolbar(
                        scrollBehavior = toolbarScrollBehavior,
                        isAuthenticated = isAuthenticated,
                        onNavigateSearch = onNavigateSearch,
                        onNavigateRankings = onNavigateRankings,
                        onNavigateAbout = onNavigateAbout,
                        onNavigateSettings = onNavigateSettings,
                    )
                },
            ) { scaffoldPadding ->
                BackgroundBox(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val contentPadding = scaffoldPadding + playerPadding
                    when {
                        isAuthenticated -> AuthedHomeContent(
                            user = state.user!!,
                            onClickLogOut = screenModel::logout,
                            favorites = state.filteredFavorites,
                            query = state.searchQuery,
                            onQueryChange = screenModel::search,
                            sortType = state.sortType,
                            onSortBy = screenModel::sortBy,
                            sortDescending = state.sortDescending,
                            onSortDescending = screenModel::sortDescending,
                            requestRandomSong = screenModel::requestRandomSong,
                            onShowSongs = { songs -> onShowHistory(songs, null) },
                            contentPadding = contentPadding,
                        )

                        state.isLoadingUser -> LoadingHomeContent(
                            contentPadding = contentPadding,
                        )

                        else -> UnauthedHomeContent(
                            onNavigateLogin = onNavigateLogin,
                            onNavigateRegister = onNavigateRegister,
                            contentPadding = contentPadding,
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun HomeToolbar(
    scrollBehavior: TopAppBarScrollBehavior,
    isAuthenticated: Boolean,
    onNavigateSearch: () -> Unit,
    onNavigateRankings: () -> Unit,
    onNavigateAbout: () -> Unit,
    onNavigateSettings: () -> Unit,
) {
    TopAppBar(
        title = {},
        navigationIcon = {
            if (isAuthenticated) {
                Row {
                    IconButton(onClick = onNavigateSearch) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = stringResource(R.string.search),
                        )
                    }

                    IconButton(onClick = onNavigateRankings) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.TrendingUp,
                            contentDescription = stringResource(R.string.rankings_title),
                        )
                    }
                }
            }
        },
        actions = {
            CastButton()
            IconButton(onClick = onNavigateAbout) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.about),
                )
            }
            IconButton(onClick = onNavigateSettings) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.settings),
                )
            }
        },
        colors = toolbarColors(isTransparent = true),
        scrollBehavior = scrollBehavior,
    )
}
