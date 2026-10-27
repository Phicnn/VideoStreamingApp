package com.yourname.app.ui.catalog

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import com.yourname.app.R
import com.yourname.app.data.catalog.LocalDemoCatalogRepository
import com.yourname.app.databinding.ActivityCatalogDetailsBinding

class CatalogDetailsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityCatalogDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setAccessibilityHeading(binding.catalogDetailTitle, true)
        binding.catalogBack.setOnClickListener { finish() }
        val item = intent.getStringExtra(EXTRA_ITEM_ID)?.let { LocalDemoCatalogRepository().findById(it) }
        binding.catalogDetailContent.visibility = if (item == null) View.GONE else View.VISIBLE
        binding.catalogUnavailable.visibility = if (item == null) View.VISIBLE else View.GONE
        if (item != null) {
            binding.catalogDetailTitle.text = item.title
            binding.catalogDetailMetadata.text = getString(
                R.string.catalog_detail_metadata, getString(item.type.labelResource()), item.year, item.genre
            )
            binding.catalogDetailLength.text = item.durationMinutes?.let {
                resources.getQuantityString(R.plurals.catalog_duration, it, it)
            } ?: item.seasonCount?.let { resources.getQuantityString(R.plurals.catalog_seasons, it, it) }
            binding.catalogDetailSummary.text = item.summary
            binding.catalogDetailArtwork.setImageResource(item.type.artworkResource())
        }
        if (savedInstanceState == null) binding.catalogBack.requestFocus()
    }

    companion object {
        const val EXTRA_ITEM_ID = "com.yourname.app.catalog.ITEM_ID"

        fun intent(context: Context, itemId: String) = Intent(context, CatalogDetailsActivity::class.java)
            .putExtra(EXTRA_ITEM_ID, itemId)
    }
}
