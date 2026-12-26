package id.lapis.vpn.feature.session

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.Routes

/**
 * Layar 08–14. Dipanggil di dalam blok `NavHost { ... }`.
 * Status bar padding, bottom nav, dan izin VPN global ditangani `:app`.
 */
fun NavGraphBuilder.SessionNavGraph(navController: NavHostController, deps: LapisDeps) {
    composable(Routes.IMPOR_SSH) {
        ImporSshScreen(
            deps = deps,
            onBack = { navController.popBackStack() },
            onSaved = {
                navController.navigate(Routes.TERHUBUNG) {
                    popUpTo(Routes.BERANDA)
                    launchSingleTop = true
                }
            },
        )
    }
    composable(Routes.TERHUBUNG) {
        TerhubungScreen(
            deps = deps,
            onOpenLog = {
                navController.navigate(Routes.LOG) {
                    launchSingleTop = true
                }
            },
            onPickProfile = {
                navController.navigate(Routes.SERVER) {
                    launchSingleTop = true
                }
            },
            onDisconnected = {
                navController.navigate(Routes.BERANDA) {
                    popUpTo(Routes.BERANDA) { inclusive = true }
                    launchSingleTop = true
                }
            },
        )
    }
    composable(Routes.LOG) {
        LogScreen(
            deps = deps,
            onOpenUdpgw = { navController.navigate(Routes.UDPGW) },
        )
    }
    composable(Routes.PROFIL) {
        ProfilScreen(
            deps = deps,
            onOpenSettings = { navController.navigate(Routes.PENGATURAN) },
        )
    }
    composable(Routes.PENGATURAN) {
        PengaturanScreen(
            deps = deps,
            onBack = { navController.popBackStack() },
            onOpenProxyOpsi = { navController.navigate(Routes.PROXY_OPSI) },
            onOpenUdpgw = { navController.navigate(Routes.UDPGW) },
        )
    }
    composable(Routes.PROXY_OPSI) {
        ProxyOpsiScreen(
            deps = deps,
            onBack = { navController.popBackStack() },
        )
    }
    composable(Routes.UDPGW) {
        UdpgwScreen(
            deps = deps,
            onBack = { navController.popBackStack() },
        )
    }
}
