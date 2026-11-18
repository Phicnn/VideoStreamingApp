package com.beswatch.app.data.web

import com.beswatch.app.data.catalog.ContentCategory

object SiteSourceEligibility {
    fun forCategory(
        sites: List<SiteSource>,
        category: ContentCategory,
        max: Int = 10,
    ): List<SiteSource> = sites.filter { it.enabled && category in it.contentCategories }.take(max)
}
