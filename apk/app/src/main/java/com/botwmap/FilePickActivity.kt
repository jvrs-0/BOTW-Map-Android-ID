package com.botwmap

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.webkit.WebChromeClient

/**
 * Activity transparan untuk pemilih file milik overlay (Muat Save): service tidak bisa membuka
 * pemilih file sendiri. Hasilnya diteruskan ke WebView overlay lewat OverlayService.deliverFile.
 */
class FilePickActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Dipulihkan sistem: pemilih sudah terbuka, tunggu hasilnya (jangan buka lagi)
        if (savedInstanceState != null) return
        val pick = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            // accept=".sav" bukan tipe MIME, jadi pakai */* supaya game_data.sav bisa dipilih
            type = "*/*"
        }
        try {
            startActivityForResult(Intent.createChooser(pick, "Pilih game_data.sav"), REQ)
        } catch (e: Exception) {
            OverlayService.deliverFile(null)
            finish()
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val r = if (resultCode == RESULT_OK && data != null)
            WebChromeClient.FileChooserParams.parseResult(resultCode, data) else null
        OverlayService.deliverFile(r)
        finish()
    }

    companion object {
        private const val REQ = 7702
    }
}
