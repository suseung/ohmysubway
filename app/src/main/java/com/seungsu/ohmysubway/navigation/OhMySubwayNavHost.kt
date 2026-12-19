package com.seungsu.ohmysubway.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.seungsu.ohmysubway.core.navigation.Screen
import com.suseung.designsystem.theme.SsTheme
import com.seungsu.ohmysubway.guide.GuideScreen
import com.seungsu.ohmysubway.home.HomeScreen
import com.seungsu.ohmysubway.home.settings.SettingsScreen
import com.seungsu.ohmysubway.home.settings.VersionCheckScreen

private const val TRANSITION_MS = 280

@Composable
fun OhMySubwayNavHost(
    navController: NavHostController = rememberNavController()
) {
    val spec = tween<IntOffset>(TRANSITION_MS)
    NavHost(
        navController = navController,
        startDestination = Screen.Home,
        // 전환 중 화면 사이로 윈도우 배경이 비쳐 번쩍이지 않도록 앱 배경을 깔아둔다.
        modifier = Modifier
            .fillMaxSize()
            .background(SsTheme.colors.background.defaultBase),
        // 계층 이동은 가로 슬라이드. 페이드를 쓰지 않아 두 화면 모두 불투명하게 유지된다.
        enterTransition = { slideInHorizontally(spec) { it } },
        exitTransition = { slideOutHorizontally(spec) { -it / 4 } },
        popEnterTransition = { slideInHorizontally(spec) { -it / 4 } },
        popExitTransition = { slideOutHorizontally(spec) { it } }
    ) {
        composable<Screen.Home> { entry ->
            HomeScreen(
                onGuideClick = { navController.navigateFrom(entry, Screen.Guide) },
                onSettingsClick = { navController.navigateFrom(entry, Screen.Settings) },
            )
        }
        composable<Screen.Guide> { entry ->
            GuideScreen(onBackClick = { navController.popFrom(entry) })
        }
        composable<Screen.Settings> { entry ->
            SettingsScreen(
                onBack = { navController.popFrom(entry) },
                onNavigateToVersionCheck = { navController.navigateFrom(entry, it) },
            )
        }
        composable<Screen.VersionCheck> { entry ->
            VersionCheckScreen(onBack = { navController.popFrom(entry) })
        }
    }
}

/*
 * 여러 번 눌러도 한 번만 이동한다.
 * 목록·버튼을 빠르게 두 번 누르면 두 탭이 모두 navigate 를 불러 같은 화면이 두 장 쌓이고, 뒤로가기를 연타하면 두 화면이 빠졌다.
 * 이동을 부른 화면(entry)이 아직 맨 위일 때만 이동한다. navigate·popBackStack 은 백스택을 즉시 바꾸므로 뒤따르는 탭은 무시된다.
 * (RESUMED 로 가르지 않는 이유: 저장 완료처럼 앱이 뒤에 있을 때 오는 이동까지 막히기 때문)
 */
private fun NavController.isOnTop(entry: NavBackStackEntry): Boolean =
    currentBackStackEntry?.id == entry.id

private fun NavController.navigateFrom(entry: NavBackStackEntry, route: Any) {
    if (isOnTop(entry)) navigate(route)
}

private fun NavController.popFrom(entry: NavBackStackEntry) {
    if (isOnTop(entry)) popBackStack()
}
