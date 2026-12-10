package com.onetap.screenshot

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.onetap.screenshot.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.switchFloating.isChecked = OneTapAccessibilityService.getFloatingPreference(this)
        binding.switchFloating.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked && !Settings.canDrawOverlays(this)) {
                binding.switchFloating.isChecked = false
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                return@setOnCheckedChangeListener
            }
            OneTapAccessibilityService.setFloatingPreference(this, isChecked)
        }

        binding.btnCapture.setOnClickListener {
            if (!isAccessibilityEnabled() || !OneTapAccessibilityService.isServiceRunning()) {
                Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            startService(Intent(this, OneTapAccessibilityService::class.java).apply {
                action = OneTapAccessibilityService.ACTION_CAPTURE_NOW
            })
        }
    }

    override fun onResume() {
        super.onResume()
        updatePermissionStatus()
        if (binding.switchFloating.isChecked && !Settings.canDrawOverlays(this)) {
            binding.switchFloating.isChecked = false
            OneTapAccessibilityService.setFloatingPreference(this, false)
        } else if (binding.switchFloating.isChecked) {
            OneTapAccessibilityService.setFloatingPreference(this, true)
        }
    }

    private fun updatePermissionStatus() {
        val enabled = isAccessibilityEnabled() && OneTapAccessibilityService.isServiceRunning()
        binding.tvStatus.text = if (enabled) getString(R.string.status_enabled) else getString(R.string.status_disabled)
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expectedService = "$packageName/${OneTapAccessibilityService::class.java.canonicalName}"
        val enabledSetting = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledSetting)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expectedService, ignoreCase = true)) {
                return true
            }
        }
        return false
    }
}
