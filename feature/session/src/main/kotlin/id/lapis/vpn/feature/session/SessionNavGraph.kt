package id.lapis.vpn.feature.session

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.Routes

/**
 * STUB sementara — diganti layar 08–14 oleh Workstream D.
 * Dipanggil di dalam blok `NavHost { ... }`.
 */
fun NavGraphBuilder.SessionNavGraph(navController: NavHostController, deps: LapisDeps) {
    composable(Routes.IMPOR_SSH) { Placeholder("Impor SSH") }
    composable(Routes.TERHUBUNG) { Placeholder("Terhubung") }
    composable(Routes.LOG) { Placeholder("Log Koneksi") }
    composable(Routes.PROFIL) { Placeholder("Profil") }
    composable(Routes.PENGATURAN) { Placeholder("Pengaturan") }
    composable(Routes.PROXY_OPSI) { Placeholder("Proxy & Opsi Tunnel") }
    composable(Routes.UDPGW) { Placeholder("UDPGW") }
}

@Composable
private fun Placeholder(title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(title) }
}
