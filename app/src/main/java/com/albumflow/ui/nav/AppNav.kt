package com.albumflow.ui.nav

import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.albumflow.AppGraph
import com.albumflow.R
import com.albumflow.data.db.RootEntity
import com.albumflow.ui.albums.AlbumsScreen
import com.albumflow.ui.chapters.ChaptersScreen
import com.albumflow.ui.favorites.FavoritesScreen
import com.albumflow.ui.preview.PreviewScreen
import com.albumflow.ui.reader.ReaderScreen
import com.albumflow.ui.roots.RootScreen
import com.albumflow.ui.roots.RootsScreen
import com.albumflow.ui.theme.CoverTokens
import com.albumflow.ui.trash.TrashScreen
import kotlinx.coroutines.flow.collectLatest

object Routes {
    const val HOME = "home"
    const val CHAPTERS = "chapters/{albumId}"
    const val PREVIEW = "preview/{chapterId}"
    const val READER = "reader/{chapterId}/{startIndex}"
    const val TRASH = "trash"
    const val ROOTS = "roots"

    fun chapters(albumId: String): String = "chapters/${Uri.encode(albumId)}"
    fun preview(chapterId: String): String = "preview/${Uri.encode(chapterId)}"
    fun reader(chapterId: String, startIndex: Int): String =
        "reader/${Uri.encode(chapterId)}/$startIndex"
}

@Composable
fun AppNav() {
    val roots by produceState<List<RootEntity>?>(initialValue = null) {
        AppGraph.repository.observeRoots().collectLatest { value = it }
    }

    when {
        roots == null -> LoadingScreen()
        roots.isNullOrEmpty() -> RootScreen()
        else -> MainNavHost()
    }
}

@Composable
private fun MainNavHost() {
    val navController = rememberNavController()
    var pendingFilterTagId by rememberSaveable { mutableStateOf<Long?>(null) }

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = {
            slideInHorizontally(tween(220)) { it / 6 } + fadeIn(tween(200))
        },
        exitTransition = {
            fadeOut(tween(160))
        },
        popEnterTransition = {
            slideInHorizontally(tween(220)) { -it / 8 } + fadeIn(tween(180))
        },
        popExitTransition = {
            slideOutHorizontally(tween(200)) { it / 6 } + fadeOut(tween(160))
        }
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                pendingFilterTagId = pendingFilterTagId,
                onConsumeFilterTag = { pendingFilterTagId = null },
                onOpenAlbum = { albumId ->
                    navController.navigate(Routes.chapters(albumId))
                },
                onOpenTrash = { navController.navigate(Routes.TRASH) },
                onOpenRoots = { navController.navigate(Routes.ROOTS) }
            )
        }

        composable(Routes.ROOTS) {
            RootsScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.TRASH) {
            TrashScreen(onBack = { navController.popBackStack() })
        }

        composable(
            route = Routes.CHAPTERS,
            arguments = listOf(navArgument("albumId") { type = NavType.StringType })
        ) { entry ->
            val albumId = Uri.decode(entry.arguments?.getString("albumId").orEmpty())
            val albumName by produceState(initialValue = "") {
                value = AppGraph.repository.album(albumId)?.name.orEmpty()
            }
            ChaptersScreen(
                albumId = albumId,
                albumName = albumName,
                onBack = { navController.popBackStack() },
                onOpenPreview = { chapterId -> navController.navigate(Routes.preview(chapterId)) },
                onOpenReader = { chapterId, index ->
                    navController.navigate(Routes.reader(chapterId, index))
                },
                onFilterByTag = { tagId ->
                    pendingFilterTagId = tagId
                    navController.popBackStack(Routes.HOME, inclusive = false)
                }
            )
        }

        composable(
            route = Routes.PREVIEW,
            arguments = listOf(navArgument("chapterId") { type = NavType.StringType })
        ) { entry ->
            val chapterId = Uri.decode(entry.arguments?.getString("chapterId") ?: "")
            PreviewScreen(
                chapterId = chapterId,
                onBack = { navController.popBackStack() },
                onOpenReader = { index ->
                    navController.navigate(Routes.reader(chapterId, index))
                }
            )
        }

        composable(
            route = Routes.READER,
            arguments = listOf(
                navArgument("chapterId") { type = NavType.StringType },
                navArgument("startIndex") { type = NavType.IntType }
            ),
            enterTransition = { fadeIn(tween(220)) },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(180)) },
            popExitTransition = { fadeOut(tween(180)) }
        ) { entry ->
            val chapterId = Uri.decode(entry.arguments?.getString("chapterId") ?: "")
            val startIndex = entry.arguments?.getInt("startIndex") ?: -1
            ReaderScreen(
                chapterId = chapterId,
                startIndex = startIndex,
                onBack = { navController.popBackStack() },
                onOpenNextChapter = { nextId ->
                    navController.navigate(Routes.reader(nextId, -1)) {
                        popUpTo(Routes.READER) { inclusive = true }
                    }
                }
            )
        }
    }
}

@Composable
private fun HomeScreen(
    pendingFilterTagId: Long?,
    onConsumeFilterTag: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenTrash: () -> Unit,
    onOpenRoots: () -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var dockVisible by remember { mutableStateOf(true) }

    LaunchedEffect(pendingFilterTagId) {
        if (pendingFilterTagId != null) {
            tab = 0
            dockVisible = true
        }
    }

    LaunchedEffect(tab) {
        dockVisible = true
    }

    val tabStates = rememberSaveableStateHolder()

    Box(modifier = Modifier.fillMaxSize()) {
        Crossfade(
            targetState = tab,
            animationSpec = tween(durationMillis = 180),
            label = "homeTabCrossfade"
        ) { currentTab ->
            tabStates.SaveableStateProvider(currentTab) {
                if (currentTab == 0) {
                    AlbumsScreen(
                        pendingFilterTagId = pendingFilterTagId,
                        onConsumeFilterTag = onConsumeFilterTag,
                        onOpenAlbum = onOpenAlbum,
                        onOpenTrash = onOpenTrash,
                        onOpenRoots = onOpenRoots,
                        onDockVisibleChange = { dockVisible = it }
                    )
                } else {
                    FavoritesScreen(
                        onOpenAlbum = onOpenAlbum,
                        onDockVisibleChange = { dockVisible = it }
                    )
                }
            }
        }

        FloatingHomeDock(
            selectedTab = tab,
            visible = dockVisible,
            onSelectTab = { tab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 14.dp)
        )
    }
}

/**
 * 居中悬浮药丸 Dock（高 56dp，无描边，暖阴影 12dp；随列表下滑下沉隐藏，上滑出现）。
 */
@Composable
private fun FloatingHomeDock(
    selectedTab: Int,
    visible: Boolean,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val hiddenOffset by animateDpAsState(
        targetValue = if (visible) 0.dp else 96.dp,
        animationSpec = tween(durationMillis = 200),
        label = "dockTranslationY"
    )
    val density = LocalDensity.current

    Surface(
        modifier = modifier
            .graphicsLayer {
                translationY = with(density) { hiddenOffset.toPx() }
            }
            .height(56.dp)
            .shadow(
                elevation = 12.dp,
                shape = CircleShape,
                ambientColor = CoverTokens.WarmShadowColor,
                spotColor = CoverTokens.WarmShadowColor
            ),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockTabItem(
                label = stringResource(R.string.tab_albums),
                iconRes = R.drawable.ic_shelf,
                selected = selectedTab == 0,
                onClick = { onSelectTab(0) }
            )
            DockTabItem(
                label = stringResource(R.string.tab_favorites),
                iconRes = R.drawable.ic_bookmark,
                selected = selectedTab == 1,
                onClick = { onSelectTab(1) }
            )
        }
    }
}

@Composable
private fun DockTabItem(
    label: String,
    iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(durationMillis = 150),
        label = "dockBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 150),
        label = "dockContent"
    )

    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor
        )
    }
}

@Composable
private fun LoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            strokeWidth = 2.5.dp,
            color = MaterialTheme.colorScheme.tertiary
        )
    }
}
