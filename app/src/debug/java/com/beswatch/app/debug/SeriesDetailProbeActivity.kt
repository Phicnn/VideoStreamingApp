package com.beswatch.app.debug

import android.app.Activity
import android.os.Bundle
import com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivity

/** Debug-only launcher for a normal TMDb series detail screen; excluded from Release. */
class SeriesDetailProbeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra("seriesId", 230424)
        startActivity(TmdbSeriesDetailsActivity.intent(this, id))
        finish()
    }
}
