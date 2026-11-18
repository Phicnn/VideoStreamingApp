package com.beswatch.app.data.playability

import android.content.Context
import com.beswatch.app.data.catalog.SourceRegistryStore

/**
 * Process-scoped Home catalogue evidence.
 *
 * The coordinator owns the [PlayabilityStore] and the [PlayabilityEvidenceStore], so keeping them
 * here (application process lifetime) means an activity recreated for a configuration change reuses
 * fresh records instead of probing the whole shelf again, while a fresh process hydrates the
 * persisted evidence exactly once. Tests still inject their own coordinator through the activity
 * factory, so this object never runs under tests.
 */
object CataloguePlayability {
    private var appContext: Context? = null
    private var instance: PlayabilityCoordinator? = null

    fun coordinator(context: Context): PlayabilityCoordinator {
        val application = context.applicationContext
        synchronized(this) {
            instance?.let { if (appContext === application) return it }
            val persister = PlayabilityEvidenceStore(application) {
                SourceRegistryStore(application).enabledSources()
            }
            val store = PlayabilityStore(onDirty = { persister.markDirty() })
            persister.attach(store)
            return PlayabilityCoordinator(
                verifier = DefaultPlayabilityVerifier(budget = ProbeBudget.CATALOGUE),
                store = store,
                persister = persister
            ).also {
                instance = it
                appContext = application
            }
        }
    }
}
