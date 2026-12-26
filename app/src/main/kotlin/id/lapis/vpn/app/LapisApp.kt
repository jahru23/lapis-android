package id.lapis.vpn.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import id.lapis.vpn.designsystem.LapisBottomNav
import id.lapis.vpn.designsystem.LapisColors
import id.lapis.vpn.designsystem.LapisTab
import id.lapis.vpn.feature.main.MainNavGraph
import id.lapis.vpn.feature.session.SessionNavGraph
import id.lapis.vpn.model.Routes

@Composable
fun LapisApp(container: AppContainer) {
    LaunchedEffect(Unit) { container.data.seedIfNeeded() }

    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val activeTab = when (route) {
        Routes.BERANDA -> LapisTab.BERANDA
        Routes.SERVER -> LapisTab.SERVER
        Routes.IMPOR -> LapisTab.IMPOR
        Routes.LOG -> LapisTab.LOG
        Routes.PROFIL -> LapisTab.PROFIL
        else -> null
    }

    Box(modifier = Modifier.fillMaxSize().background(LapisColors.bg)) {
        NavHost(
            navController = navController,
            startDestination = Routes.BERANDA,
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
        ) {
            MainNavGraph(navController, container.deps)
            SessionNavGraph(navController, container.deps)
        }
        if (activeTab != null) {
            LapisBottomNav(
                active = activeTab,
                onSelect = { tab ->
                    navController.navigate(tab.route) {
                        popUpTo(Routes.BERANDA) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 10.dp),
            )
        }
    }
}
