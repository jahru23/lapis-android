package id.lapis.vpn.feature.main

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.model.Routes

/**
 * Graph layar 01–07. Dipanggil di dalam blok `NavHost { ... }` milik :app.
 */
fun NavGraphBuilder.MainNavGraph(navController: NavHostController, deps: LapisDeps) {
    composable(Routes.BERANDA) {
        HomeScreen(navController, deps)
    }
    composable(Routes.SERVER) {
        ServerScreen(navController, deps)
    }
    composable(Routes.IMPOR) {
        ImportScreen(navController, deps)
    }
    composable(Routes.IMPOR_XRAY) {
        ImportXrayScreen(navController, deps)
    }
    composable(
        route = Routes.TINJAU_XRAY,
        arguments = listOf(
            navArgument("profileId") { type = NavType.StringType },
        ),
    ) { entry ->
        val profileId = entry.arguments?.getString("profileId").orEmpty()
        ReviewXrayScreen(navController, deps, profileId)
    }
    composable(
        route = Routes.EDIT_XRAY,
        arguments = listOf(
            navArgument("profileId") { type = NavType.StringType },
            navArgument("part") {
                type = NavType.StringType
                defaultValue = XrayFormLogic.PART_DASAR
            },
        ),
    ) { entry ->
        val profileId = entry.arguments?.getString("profileId").orEmpty()
        val part = entry.arguments?.getString("part") ?: XrayFormLogic.PART_DASAR
        EditXrayScreen(navController, deps, profileId, part)
    }
}
