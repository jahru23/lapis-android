package id.lapis.vpn.feature.main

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
 * STUB sementara — diganti layar 01–07 oleh Workstream C.
 * Dipanggil di dalam blok `NavHost { ... }`.
 */
fun NavGraphBuilder.MainNavGraph(navController: NavHostController, deps: LapisDeps) {
    composable(Routes.BERANDA) { Placeholder("Beranda") }
    composable(Routes.SERVER) { Placeholder("Server") }
    composable(Routes.IMPOR) { Placeholder("Impor") }
    composable(Routes.IMPOR_XRAY) { Placeholder("Impor Xray") }
    composable(Routes.TINJAU_XRAY) { Placeholder("Tinjau Xray") }
    composable(Routes.EDIT_XRAY) { Placeholder("Edit Xray") }
}

@Composable
private fun Placeholder(title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(title) }
}
