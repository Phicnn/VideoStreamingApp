package com.beswatch.app.ui

import android.view.View
import com.beswatch.app.R
import com.beswatch.app.ui.catalog.SourceSearchActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivitySourceSearchTest {
    @Test fun sourcesScreenKeepsAnExplicitSourceSearchEntryPoint() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val button = activity.findViewById<View>(R.id.urlSearchSources)
        assertNotNull(button)
        button.performClick()
        assertEquals(SourceSearchActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
        controller.pause().stop().destroy()
    }
}
