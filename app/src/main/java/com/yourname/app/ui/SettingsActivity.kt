package com.yourname.app.ui

import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import com.yourname.app.R
import com.yourname.app.databinding.ActivitySettingsBinding

/** Static app information; opening settings performs no provider or metadata requests. */
class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        for (heading in listOf(binding.settingsTitle, binding.settingsAbout, binding.settingsSources)) {
            ViewCompat.setAccessibilityHeading(heading, true)
        }
        binding.settingsBack.setOnClickListener { finish() }
        binding.settingsTmdbWebsite.setOnClickListener {
            val website = Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.tmdb_website)))
            try { startActivity(website) } catch (_: ActivityNotFoundException) { /* No browser installed. */ }
        }
        binding.settingsBack.requestFocus()
    }
}
