/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.ui.navigation

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.constants.SpotifyConnectedKey
import moe.rukamori.archivetune.constants.SpotifySpDcKey
import moe.rukamori.archivetune.constants.UseSpotifyHomeKey
import moe.rukamori.archivetune.musicrecognition.MusicRecognitionRoute
import moe.rukamori.archivetune.ui.screens.Screens
import moe.rukamori.archivetune.ui.screens.account.AccountScreen
import moe.rukamori.archivetune.ui.screens.audiobooks.AudiobooksScreen
import moe.rukamori.archivetune.ui.screens.browse.BrowseScreen
import moe.rukamori.archivetune.ui.screens.charts.ChartsScreen
import moe.rukamori.archivetune.ui.screens.history.HistoryScreen
import moe.rukamori.archivetune.ui.screens.home.HomeScreen
import moe.rukamori.archivetune.ui.screens.library.LibraryScreen
import moe.rukamori.archivetune.ui.screens.library.LocalSongScreen
import moe.rukamori.archivetune.ui.screens.moodandgenres.MoodAndGenresScreen
import moe.rukamori.archivetune.ui.screens.musicrecognition.MusicRecognitionScreen
import moe.rukamori.archivetune.ui.screens.newrelease.NewReleaseScreen
import moe.rukamori.archivetune.ui.screens.news.NewsScreen
import moe.rukamori.archivetune.ui.screens.news.ViewNewsScreen
import moe.rukamori.archivetune.ui.screens.podcasts.PodcastsScreen
import moe.rukamori.archivetune.ui.screens.radio.LiveRadioScreen
import moe.rukamori.archivetune.ui.screens.recap.RecapRoute
import moe.rukamori.archivetune.ui.screens.search.OnlineSearchResult
import moe.rukamori.archivetune.ui.screens.search.OnlineSearchResultArgument
import moe.rukamori.archivetune.ui.screens.search.OnlineSearchResultRoute
import moe.rukamori.archivetune.ui.screens.search.SearchScreen
import moe.rukamori.archivetune.ui.screens.spotifyhome.SpotifyHomeScreen
import moe.rukamori.archivetune.ui.screens.stats.route.StatsScreen
import moe.rukamori.archivetune.ui.screens.subsonic.SubsonicScreen
import moe.rukamori.archivetune.ui.screens.yearinmusic.YearInMusicScreen
import moe.rukamori.archivetune.data.finish_lyric.FinishLyricScreen
import moe.rukamori.archivetune.ui.state.UpdateState
import moe.rukamori.archivetune.utils.rememberPreference


@OptIn(ExperimentalMaterial3Api::class)
fun NavGraphBuilder.navigationBuilder(
    navController: NavHostController,
    scrollBehavior: TopAppBarScrollBehavior,
    updateState: UpdateState,
    disableAnimations: Boolean = false,
    homeScrollConnection: NestedScrollConnection? = null,
    searchScrollConnection: NestedScrollConnection? = null,
) {
    yumaComposable(Screens.Home.route) {
        val useSpotify by rememberPreference(UseSpotifyHomeKey, defaultValue = false)
        val spotifyConnected by rememberPreference(SpotifyConnectedKey, defaultValue = false)
        val spDc by rememberPreference(SpotifySpDcKey, defaultValue = "")
        if (useSpotify && (spotifyConnected || spDc.isNotBlank())) {
            SpotifyHomeScreen(navController, headerScrollConnection = homeScrollConnection)
        } else {
            HomeScreen(navController, headerScrollConnection = homeScrollConnection)
        }
    }

    yumaComposable(Screens.Library.route) {
        LibraryScreen(navController, scrollBehavior = scrollBehavior)
    }
    yumaComposable(Screens.Search.route) {
        SearchScreen(
            navController = navController,
            onSearchClick = {
                navController.currentBackStackEntry
                    ?.savedStateHandle
                    ?.set("openSearch", true)
            },
            headerScrollConnection = searchScrollConnection,
        )
    }
    yumaComposable("local_songs") {
        LocalSongScreen(navController)
    }
    yumaComposable("smart_playlists") {
        moe.rukamori.archivetune.ui.screens.smartplaylists.SmartPlaylistsScreen(navController)
    }
    yumaComposable("history") {
        HistoryScreen(navController)
    }
    yumaComposable("stats") {
        StatsScreen(navController)
    }
    yumaComposable("news") {
        NewsScreen(navController)
    }
    yumaComposable(
        route = "view_news/{newsId}",
        arguments =
            listOf(
                navArgument("newsId") { type = NavType.StringType },
            ),
    ) {
        ViewNewsScreen(navController)
    }
    yumaComposable(
        route = "year_in_music?year={year}",
        arguments =
            listOf(
                navArgument("year") {
                    type = NavType.IntType
                    defaultValue = -1
                },
            ),
    ) { backStackEntry ->
        val selectedYear = backStackEntry.arguments?.getInt("year")?.takeIf { it > 0 }
        YearInMusicScreen(
            navController = navController,
            initialYear = selectedYear,
        )
    }
    yumaComposable(
        route = "recap?year={year}",
        arguments =
            listOf(
                navArgument("year") {
                    type = NavType.IntType
                    defaultValue = -1
                },
            ),
    ) { backStackEntry ->
        val selectedYear = backStackEntry.arguments?.getInt("year")?.takeIf { it > 0 }
        RecapRoute(
            navController = navController,
            initialYear = selectedYear,
        )
    }
    yumaComposable("finish_lyric") {
        FinishLyricScreen()
    }
    yumaComposable(MusicRecognitionRoute) {
        MusicRecognitionScreen(navController)
    }
    yumaComposable("recognize") {
        val playerConnection = moe.rukamori.archivetune.ui.main.LocalPlayerConnection.current ?: return@yumaComposable
        moe.rukamori.archivetune.ui.screens.recognize.RecognizeScreen(
            onBack = navController::navigateUp,
            playerConnection = playerConnection,
        )
    }
    yumaComposable(Screens.MoodAndGenres.route) {
        MoodAndGenresScreen(navController)
    }
    yumaComposable("account") {
        AccountScreen(navController, scrollBehavior)
    }
    yumaComposable("new_release") {
        NewReleaseScreen(navController, scrollBehavior)
    }
    yumaComposable("charts_screen") {
        ChartsScreen(navController)
    }
    yumaComposable("live_radio") {
        LiveRadioScreen(navController)
    }
    yumaComposable("podcasts") {
        PodcastsScreen(navController)
    }
    yumaComposable("audiobooks") {
        AudiobooksScreen(navController)
    }
    yumaComposable("subsonic") {
        SubsonicScreen(navController)
    }
    yumaComposable(
        route = "browse/{browseId}?params={params}",
        arguments =
            listOf(
                navArgument("browseId") {
                    type = NavType.StringType
                },
                navArgument("params") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) {
        BrowseScreen(
            navController,
            scrollBehavior,
            it.arguments?.getString("browseId"),
        )
    }
    yumaComposable(
        route = OnlineSearchResultRoute,
        arguments =
            listOf(
                navArgument(OnlineSearchResultArgument) {
                    type = NavType.StringType
                },
            ),
    ) {
        OnlineSearchResult(navController)
    }

    mediaNavigationRoutes(navController, scrollBehavior)
    settingsNavigationRoutes(navController, updateState)
}




