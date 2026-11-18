package com.beswatch.app.data.library

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SeriesResumeStoreTest {
    @Test fun lastOpenedIdentityIsPerSeriesAndSurvivesNewInstance() {
        val context: Context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("series_resume_state", Context.MODE_PRIVATE).edit().clear().commit()
        val store = SeriesResumeStore(context)
        store.save(7, 2, 5)
        store.save(8, 0, 1)
        assertEquals(EpisodeRef(2, 5), SeriesResumeStore(context).last(7))
        assertEquals(EpisodeRef(0, 1), SeriesResumeStore(context).last(8))
        assertNull(SeriesResumeStore(context).last(9))
    }
}
