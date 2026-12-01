package com.appblocker.timelock

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class BlockedOverlayActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PACKAGE = "extra_package"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Show over lock screen
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        setContentView(R.layout.activity_blocked_overlay)

        val pkg = intent.getStringExtra(EXTRA_PACKAGE) ?: ""
        val label = getAppLabel(pkg)

        findViewById<TextView>(R.id.tvOverlayAppName).text = "\"$label\" is blocked right now"

        // Go Home button — dismiss and go home
        findViewById<Button>(R.id.btnGoHome).setOnClickListener {
            finish()
        }
    }

    // Back button disabled — user must press Go to Home
    override fun onBackPressed() { }

    private fun getAppLabel(pkg: String): String {
        return try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (e: Exception) { pkg }
    }
}
