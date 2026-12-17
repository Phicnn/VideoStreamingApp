package com.beswatch.app.data.playback

import android.content.Context
import com.beswatch.app.data.stremio.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import com.beswatch.app.data.catalog.AndroidAtomicRenameShadow
import java.io.Closeable
import java.io.File

/** Real store/repository invalidation adapters; stop is a contract callback, not decoded playback. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [AndroidAtomicRenameShadow::class])
class ScopedInvalidationIntegrationTest {
    private val namespace = "https://lifecycle.fixture.test"
    private val addon = StremioAddon(namespace, "fixture", "Fixture", "1",
        listOf("anime"), listOf("stream", "catalog", "meta"), emptyList())
    private val catalog = StremioCatalogDefinition("catalog", "anime", "Fixture")
    private val profile = AuthorizedProviderProfile("profile", "provider", namespace, "fixture",
        "rights", "issuer", setOf("media.fixture.test"))
    private val source get() = AuthoritySource(addon, StremioManifest(
        addon.id, addon.name, addon.version, addon.types, addon.resources, addon.idPrefixes,
        addon.resources.map { StremioResource(it) }, listOf(catalog),
    ), catalog, emptyMap(), "instance", "profile", 1)
    private lateinit var store: StremioAddonStore
    private val watches = mutableListOf<ScopedSessionLifecycle>()
    private var stops = 0

    @Before fun setup() {
        PlaybackHostRegistry.clear()
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("lifecycle-fixture", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        store = StremioAddonStore(prefs)
        assertTrue(store.addOrReplace(addon))
    }
    @After fun cleanup() { watches.forEach { it.close() }; PlaybackHostRegistry.clear() }

    private fun active() {
        val lease = ScopedAuthorityLease("lease", "nonce",
            AnimeEpisodeIdentity(namespace, "anime", "meta", "video"),
            "revision", "digest", namespace, setOf("media.fixture.test"), expiresAtMillis = 11_000)
        assertTrue(PlaybackHostRegistry.registerScope(lease, 10_000) { 100 })
        watches += ScopedSessionLifecycle(
            requireNotNull(PlaybackHostRegistry.scopeState(lease.id, lease.ownerNonce, 10_000)),
            { 10_000 }, { stops++ }, { _, _ -> Closeable {} },
        )
    }

    @Test fun consentWithdrawalThroughActualStoreStopsMatchingLease() {
        val file = File(RuntimeEnvironment.getApplication().cacheDir, "consent-fixture.json")
        val consent = ProviderAuthorizationStore(file)
        assertTrue(consent.saveConsent(ProviderConsentRecord(
            "instance", "profile", "scope", "rights", 1, 1, 20_000, "proof",
        )))
        assertNotNull(consent.activeConsent("instance", "profile", 10_000))
        ProviderAuthorizationInvalidation.bind("instance", "profile", namespace)
        active()
        assertTrue(consent.revoke("instance", "profile", 10_000))
        assertEquals(1, stops)
    }

    @Test fun sourceRemovalThroughAnotherStoreInstanceStopsActiveLease() {
        active()
        val other = StremioAddonStore(RuntimeEnvironment.getApplication()
            .getSharedPreferences("lifecycle-fixture", Context.MODE_PRIVATE))
        assertTrue(other.remove(namespace))
        assertEquals(1, stops)
    }

    @Test fun sourceReplacementStopsAndRevertingDoesNotReviveOldLease() {
        active()
        assertTrue(store.addOrReplace(addon.copy(version = "2")))
        assertEquals(1, stops)
        assertTrue(store.addOrReplace(addon))
        assertNull(PlaybackHostRegistry.scopedLease("lease", "nonce", 10_000))
        assertEquals(1, stops)
    }

    @Test fun sourceDisableStopsActiveLease() {
        active()
        assertTrue(store.setEnabled(namespace, false))
        assertEquals(1, stops)
    }

    @Test fun observedConfigurationRevisionChangeStopsActiveLease() {
        val before = requireNotNull(CanonicalProviderSnapshot.create(source, profile))
        assertTrue(ProviderAuthorizationInvalidation.observe(before))
        active()
        val after = requireNotNull(CanonicalProviderSnapshot.create(source.copy(configurationGeneration = 2), profile))
        assertFalse(ProviderAuthorizationInvalidation.observe(after))
        assertEquals(1, stops)
    }

    @Test fun observedCanonicalSnapshotChangeStopsActiveLease() {
        val before = requireNotNull(CanonicalProviderSnapshot.create(source, profile))
        assertTrue(ProviderAuthorizationInvalidation.observe(before))
        active()
        val after = requireNotNull(CanonicalProviderSnapshot.create(
            source.copy(configurationValues = mapOf("region" to "new")), profile))
        assertFalse(ProviderAuthorizationInvalidation.observe(after))
        assertEquals(1, stops)
    }

    @Test fun activeAndRevokedAuthorityNeverCreatesPersistentTransientState() {
        val context = RuntimeEnvironment.getApplication()
        fun files() = context.noBackupFilesDir.walkTopDown().filter { it.isFile }
            .associate { it.relativeTo(context.noBackupFilesDir).path to it.readBytes().toList() }
        val before = files()
        val prefs = context.getSharedPreferences("lifecycle-fixture", Context.MODE_PRIVATE).all.toMap()
        active()
        PlaybackHostRegistry.revokeScope("lease", "nonce", 10_000)
        assertEquals(1, stops)
        assertEquals(before, files())
        assertEquals(prefs, context.getSharedPreferences("lifecycle-fixture", Context.MODE_PRIVATE).all)
    }
}
