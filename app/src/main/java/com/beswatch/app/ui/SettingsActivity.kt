package com.beswatch.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import com.beswatch.app.databinding.ActivitySettingsBinding

/** Static app information; opening settings performs no provider or metadata requests. */
class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private var aboutOpen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setAccessibilityHeading(binding.settingsTitle, true)
        binding.settingsBack.setOnClickListener { finish() }
        aboutOpen = savedInstanceState?.getBoolean(ABOUT_OPEN) == true
        binding.settingsAbout.setOnClickListener {
            if (!aboutOpen) {
                aboutOpen = true
                startActivity(Intent(this, AboutActivity::class.java))
            }
        }
        if (savedInstanceState == null) binding.settingsBack.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        if (aboutOpen) {
            aboutOpen = false
            if (!binding.settingsAbout.isInTouchMode) binding.settingsAbout.requestFocus()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(ABOUT_OPEN, aboutOpen)
        super.onSaveInstanceState(outState)
    }

    private companion object {
        const val ABOUT_OPEN = "settings.aboutOpen"
    }
}
