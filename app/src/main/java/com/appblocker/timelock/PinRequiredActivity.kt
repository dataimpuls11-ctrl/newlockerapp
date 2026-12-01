package com.appblocker.timelock

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class PinRequiredActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PACKAGE = "extra_package"
        const val EXTRA_MODE = "extra_mode"
        // Mode: app was opened while blocked -> show PIN to dismiss
        const val MODE_OPEN_BLOCK = "open_block"
        // Mode: trying to uninstall blocked app
        const val MODE_UNINSTALL = "uninstall"
        // Mode: trying to uninstall our own app (AppBlocker)
        const val MODE_SELF_UNINSTALL = "self_uninstall"
    }

    private var targetPackage = ""
    private var mode = MODE_OPEN_BLOCK

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Show over lock screen
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        targetPackage = intent.getStringExtra(EXTRA_PACKAGE) ?: ""
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_OPEN_BLOCK

        setContentView(R.layout.activity_pin_required)

        val appLabel = getAppLabel(targetPackage)
        val tvMsg = findViewById<TextView>(R.id.tvPinAppName)

        tvMsg.text = when (mode) {
            MODE_OPEN_BLOCK ->
                "\"$appLabel\" is blocked.\nEnter PIN to open — or go back."
            MODE_UNINSTALL ->
                "\"$appLabel\" is blocked.\nEnter PIN to uninstall."
            MODE_SELF_UNINSTALL ->
                "App Blocker is PIN-locked.\nEnter PIN to uninstall."
            else -> "Enter PIN to continue."
        }

        val etPin = findViewById<EditText>(R.id.etPin)
        val tvError = findViewById<TextView>(R.id.tvPinError)
        val btnConfirm = findViewById<Button>(R.id.btnPinConfirm)
        val btnBack = findViewById<Button>(R.id.btnPinBack)

        // Show back button only in open_block mode (user can go home)
        btnBack.visibility = if (mode == MODE_OPEN_BLOCK) View.VISIBLE else View.GONE

        btnBack.setOnClickListener { finish() }

        btnConfirm.setOnClickListener {
            val entered = etPin.text.toString().trim()
            val correct = BlockRepository.getOrCreatePin(this)
            if (entered == correct) {
                tvError.visibility = View.GONE
                when (mode) {
                    MODE_OPEN_BLOCK -> {
                        // PIN correct — allow app to open by finishing (not pushing home)
                        finish()
                    }
                    MODE_UNINSTALL, MODE_SELF_UNINSTALL -> {
                        val pkg = if (mode == MODE_SELF_UNINSTALL) packageName else targetPackage
                        val uri = Uri.fromParts("package", pkg, null)
                        startActivity(
                            Intent(Intent.ACTION_DELETE, uri)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        finish()
                    }
                }
            } else {
                tvError.visibility = View.VISIBLE
                etPin.text.clear()
            }
        }
    }

    // Back disabled in uninstall modes
    override fun onBackPressed() {
        if (mode == MODE_OPEN_BLOCK) finish()
        // else: blocked
    }

    private fun getAppLabel(pkg: String): String {
        if (pkg.isEmpty()) return "App Blocker"
        return try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (e: Exception) { pkg }
    }
}
