package com.yourname.app.ui.archive

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.lifecycle.lifecycleScope
import com.yourname.app.R
import com.yourname.app.data.archive.ArchiveAvailability
import com.yourname.app.data.archive.ArchiveDetails
import com.yourname.app.data.archive.ArchiveFailure
import com.yourname.app.data.archive.ArchiveRepository
import com.yourname.app.databinding.ActivityArchiveDetailsBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ArchiveDetailsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityArchiveDetailsBinding
    private val repository = ArchiveRepository()
    private var request: Job? = null
    private var generation = 0
    private var retryAt = 0L
    private val identifier: String get() = intent.getStringExtra(EXTRA_ARCHIVE_IDENTIFIER).orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityArchiveDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setAccessibilityHeading(binding.archiveDetailTitle, true)
        retryAt = savedInstanceState?.getLong("retryAt") ?: 0
        binding.archiveBack.setOnClickListener { finish() }
        binding.archiveRetry.setOnClickListener { load() }
        binding.archivePlay.setOnClickListener {
            binding.archivePlay.isEnabled = false
            startActivity(ArchivePlayerActivity.intent(this, identifier))
        }
        binding.archiveBack.requestFocus()
        load()
    }

    private fun load() {
        if (SystemClock.elapsedRealtime() < retryAt) {
            binding.archiveStatus.setText(R.string.archive_error_rate_limit)
            binding.archiveRetry.visibility = View.VISIBLE
            return
        }
        request?.cancel()
        val current = ++generation
        binding.archiveProgress.visibility = View.VISIBLE
        binding.archiveStatus.setText(R.string.archive_loading_details)
        binding.archiveDetailBody.visibility = View.GONE
        binding.archivePlay.visibility = View.GONE
        binding.archiveRetry.visibility = View.GONE
        request = lifecycleScope.launch {
            try {
                val details = repository.details(identifier)
                if (current != generation) return@launch
                showDetails(details)
            } catch (failure: ArchiveFailure) {
                if (current != generation) return@launch
                retryAt = SystemClock.elapsedRealtime() + (failure.retryAfterSeconds ?: 0) * 1000
                binding.archiveProgress.visibility = View.GONE
                binding.archiveStatus.text = archiveError(failure)
                binding.archiveRetry.visibility = View.VISIBLE
            }
        }
    }

    private fun showDetails(details: ArchiveDetails) {
        binding.archiveProgress.visibility = View.GONE
        binding.archiveDetailBody.visibility = View.VISIBLE
        binding.archiveDetailTitle.text = details.entry.title
        binding.archiveDetailDate.text = details.entry.date ?: getString(R.string.archive_date_unknown)
        binding.archiveDetailRuntime.text = details.runtime?.let { getString(R.string.archive_runtime, it) }
            ?: getString(R.string.archive_runtime_unknown)
        binding.archiveDetailSummary.text = details.summary ?: getString(R.string.archive_summary_unknown)
        binding.archiveDetailLicense.text = details.license?.let { getString(R.string.archive_license, it) }.orEmpty()
        binding.archiveDetailLicense.visibility = if (details.license == null) View.GONE else View.VISIBLE
        val available = details.availability == ArchiveAvailability.AVAILABLE
        binding.archivePlay.visibility = if (available) View.VISIBLE else View.GONE
        binding.archivePlay.isEnabled = available
        binding.archiveRetry.visibility = if (available) View.GONE else View.VISIBLE
        binding.archiveStatus.setText(when (details.availability) {
            ArchiveAvailability.AVAILABLE -> R.string.archive_mp4_available
            ArchiveAvailability.NO_MP4 -> R.string.archive_no_mp4
            ArchiveAvailability.RESTRICTED -> R.string.archive_restricted
            ArchiveAvailability.OUTSIDE_COLLECTION -> R.string.archive_outside_collection
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong("retryAt", retryAt)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        binding.archivePlay.isEnabled = binding.archivePlay.visibility == View.VISIBLE
    }

    override fun onDestroy() {
        generation++
        request?.cancel()
        super.onDestroy()
    }

    companion object {
        fun intent(context: Context, identifier: String) = Intent(context, ArchiveDetailsActivity::class.java)
            .putExtra(EXTRA_ARCHIVE_IDENTIFIER, identifier)
    }
}
