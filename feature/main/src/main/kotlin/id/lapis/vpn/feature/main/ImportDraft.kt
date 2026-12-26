package id.lapis.vpn.feature.main

/**
 * Draft teks impor dari layar 03 (Clipboard / Pilih file) ke layar 04.
 * Satu kali konsumsi: layar 04 mengambil isi lalu mengosongkannya.
 */
object ImportDraft {
    var text: String = ""

    fun consume(): String {
        val value = text
        text = ""
        return value
    }
}
