package id.lapis.vpn.app

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        container.connection.onVpnPermissionResult(result.resultCode == Activity.RESULT_OK)
    }

    val needsPermission by container.connection.needsVpnPermission.collectAsStateWithLifecycle()
    LaunchedEffect(needsPermission) {
        if (needsPermission) {
            val intent = VpnService.prepare(context)
            if (intent != null) {
                permissionLauncher.launch(intent)
            } else {
                container.connection.onVpnPermissionResult(true)
            }
        }
    }

    LaunchedEffect(Unit) {
        // Seed demo hanya di build debug; release mulai tanpa profil palsu.
        container.data.seedIfNeeded(demo = container.debuggable)
        val settings = container.data.settings.settings.value
        if (settings.autoConnect && VpnService.prepare(context) == null) {
            container.connection.connect()
        }
    }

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
