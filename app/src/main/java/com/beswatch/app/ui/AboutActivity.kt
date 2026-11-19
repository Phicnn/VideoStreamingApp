package com.beswatch.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import com.beswatch.app.BuildConfig
import com.beswatch.app.R
import com.beswatch.app.databinding.ActivityAboutBinding

class AboutActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)
        for (heading in listOf(binding.aboutTitle, binding.aboutAppName, binding.aboutSources)) {
            ViewCompat.setAccessibilityHeading(heading, true)
        }
        binding.aboutVersion.text = getString(R.string.settings_version, BuildConfig.VERSION_NAME)
        binding.aboutBack.setOnClickListener { finish() }
        binding.aboutTmdbWebsite.setOnClickListener { openTmdbWebsite() }
        if (savedInstanceState == null) binding.aboutBack.requestFocus()
    }

    private fun openTmdbWebsite() {
        val website = Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.tmdb_website)))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        try {
            startActivity(website)
        } catch (_: ActivityNotFoundException) {
            showBrowserUnavailable()
        } catch (_: SecurityException) {
            showBrowserUnavailable()
        }
    }

    private fun showBrowserUnavailable() {
        Toast.makeText(this, R.string.settings_no_browser, Toast.LENGTH_SHORT).show()
    }
}
