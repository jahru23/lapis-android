package id.lapis.vpn.app

import android.content.Context
import id.lapis.vpn.data.LapisData
import id.lapis.vpn.model.ConnectionManager
import id.lapis.vpn.model.LapisDeps
import id.lapis.vpn.vpn.VpnController

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val data: LapisData = LapisData(appContext)
    val connection: ConnectionManager = VpnController(appContext, data.profiles, data.settings, data.logs)
    val deps: LapisDeps = LapisDeps(
        profiles = data.profiles,
        settings = data.settings,
        logs = data.logs,
        connection = connection,
        importer = data.importer,
    )
}
