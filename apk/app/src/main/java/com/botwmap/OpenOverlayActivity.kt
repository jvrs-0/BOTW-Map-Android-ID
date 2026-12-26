package com.botwmap

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast

/** Pintu untuk aplikasi lain (Recomp): menyalakan overlay lalu langsung menutup diri. */
class OpenOverlayActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Nyalakan overlay sekali dari BOTW Map untuk memberi izin", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            try {
                val i = Intent(this, OverlayService::class.java)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
            } catch (e: Exception) {
                Toast.makeText(this, "Overlay gagal dimulai: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
        finish()
    }
}
