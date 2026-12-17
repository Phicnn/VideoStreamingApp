package com.beswatch.app.data.stremio

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import com.beswatch.app.data.catalog.AndroidAtomicRenameShadow
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [AndroidAtomicRenameShadow::class])
class CanonicalProviderSnapshotTest {
    private lateinit var f: AuthorizationFixture
    @Before fun setup() { f = AuthorizationFixture() }

    @Test fun collectionOrderAndDuplicatesDoNotChangeSnapshot() {
        val extras = listOf(
            StremioCatalogExtra("genre", listOf("B", "A", "A")),
            StremioCatalogExtra("search"),
        )
        val catalog = f.catalog.copy(extras = extras)
        val source = f.source.copy(
            catalog = catalog, manifest = f.manifest.copy(catalogs = listOf(catalog)),
            configurationValues = linkedMapOf("genre" to "A", "search" to "value"),
        )
        val reorderedCatalog = catalog.copy(extras = listOf(
            extras[1], extras[0].copy(options = listOf("A", "B")), extras[1],
        ))
        val reordered = source.copy(
            addon = f.addon.copy(resources = f.addon.resources.reversed() + "stream", types = listOf("anime", "anime")),
            manifest = source.manifest.copy(
                resources = f.manifest.resources.reversed() + "meta",
                resourceScopes = f.manifest.resourceScopes.reversed() + f.manifest.resourceScopes.first(),
                catalogs = listOf(reorderedCatalog, reorderedCatalog),
            ),
            catalog = reorderedCatalog, configurationValues = linkedMapOf("search" to "value", "genre" to "A"),
        )
        assertNotNull(CanonicalProviderSnapshot.create(source, f.profile))
        assertEquals(CanonicalProviderSnapshot.create(source, f.profile), CanonicalProviderSnapshot.create(reordered, f.profile))
    }

    @Test fun inheritedAndExplicitEffectiveResourceRulesAreEquivalent() {
        val explicit = f.source.copy(manifest = f.manifest.copy(
            resourceScopes = f.manifest.resourceScopes.map {
                it.copy(types = f.manifest.manifestTypes, idPrefixes = f.manifest.manifestIdPrefixes)
            },
        ))
        assertEquals(f.snapshot(), CanonicalProviderSnapshot.create(explicit, f.profile))
    }

    @Test fun inheritedPrefixesAndTypesAreBoundAndNullDoesNotFlattenToEmpty() {
        val baseline = f.snapshot()
        listOf(
            f.manifest.copy(manifestTypes = listOf("movie")),
            f.manifest.copy(manifestIdPrefixes = listOf("foreign:")),
            f.manifest.copy(resourceScopes = f.manifest.resourceScopes.map { it.copy(types = emptyList()) }),
            f.manifest.copy(resourceScopes = f.manifest.resourceScopes.map { it.copy(idPrefixes = emptyList()) }),
        ).forEach {
            val changed = CanonicalProviderSnapshot.create(f.source.copy(manifest = it), f.profile)
            assertNotNull(changed)
            assertNotEquals(baseline, changed)
        }
    }

    @Test fun resourceCollectionBoundariesAndLabelsCannotCollide() {
        val first = f.source.copy(manifest = f.manifest.copy(
            resourceScopes = listOf(StremioResource("stream", listOf("anime"), listOf("provider:"))),
        ))
        val second = f.source.copy(manifest = f.manifest.copy(
            resourceScopes = listOf(StremioResource("stream", listOf("anime", "provider:"), emptyList())),
        ))
        assertNotEquals(CanonicalProviderSnapshot.create(first, f.profile), CanonicalProviderSnapshot.create(second, f.profile))
    }

    @Test fun configurationEncodingIsLengthPrefixedNotDelimiterConcatenation() {
        val maps = listOf(
            mapOf("a" to "b|c", "d" to "é"),
            mapOf("a" to "b", "c|d" to "é"),
            mapOf("a" to "b|c", "d" to "e"),
            mapOf("a" to "", "b" to "c"),
        )
        val snapshots = maps.map {
            CanonicalProviderSnapshot.create(f.source.copy(configurationValues = it), f.profile)!!
        }
        assertEquals(maps.size, snapshots.map { it.configurationValueDigest }.toSet().size)
        assertEquals(snapshots.first(), CanonicalProviderSnapshot.create(f.source.copy(configurationValues = maps.first()), f.profile))
    }

    @Test fun snapshotRetainsNoMutableInputOrRawConfigurationSecret() {
        val types = mutableListOf("anime")
        val prefixes = mutableListOf("provider:")
        val options = mutableListOf("one")
        val extras = mutableListOf(StremioCatalogExtra("search", options))
        val catalog = f.catalog.copy(extras = extras)
        val resources = mutableListOf(StremioResource("stream", types, prefixes))
        val values = mutableMapOf("search" to "PRIVATE-CONFIGURATION-SECRET")
        val source = f.source.copy(
            catalog = catalog, configurationValues = values,
            manifest = f.manifest.copy(resourceScopes = resources, catalogs = listOf(catalog)),
        )
        val snapshot = CanonicalProviderSnapshot.create(source, f.profile)!!
        val hash = snapshot.hashCode()
        val description = snapshot.toString()
        types.add("movie"); prefixes.clear(); options.add("two"); extras.clear(); resources.clear(); values.clear()
        assertEquals(hash, snapshot.hashCode())
        assertEquals(description, snapshot.toString())
        assertFalse(snapshot.toString().contains("PRIVATE-CONFIGURATION-SECRET"))
        assertFalse(snapshot.matches(source))
    }

    @Test fun mismatchedManifestIdentityOrVersionAndSubstitutedProfileFailClosed() {
        assertNull(CanonicalProviderSnapshot.create(f.source.copy(manifest = f.manifest.copy(id = "foreign")), f.profile))
        assertNull(CanonicalProviderSnapshot.create(f.source.copy(manifest = f.manifest.copy(version = "2")), f.profile))
        val foreign = AuthorizedProviderProfile(
            f.profile.profileId, "foreign-provider", "https://foreign.fixture.test", f.addon.id,
            "rights-v1", "issuer", setOf("media.fixture.test"),
        )
        assertNull(CanonicalProviderSnapshot.create(f.source, foreign))
    }

    @Test fun sameNamespaceDifferentReviewedProviderOrRightsPolicyChangesRevision() {
        val foreignIdentity = AuthorizedProviderProfile(
            f.profile.profileId, "different-reviewed-provider", f.addon.url, f.addon.id,
            "rights-v1", f.profile.issuerId, f.profile.mediaHosts, f.profile.redirectHosts,
        )
        assertNotEquals(f.snapshot(), CanonicalProviderSnapshot.create(f.source, foreignIdentity))
        val newRights = AuthorizedProviderProfile(
            f.profile.profileId, f.profile.providerId, f.addon.url, f.addon.id,
            "rights-v2", f.profile.issuerId, f.profile.mediaHosts, f.profile.redirectHosts,
        )
        assertNotEquals(f.snapshot(), CanonicalProviderSnapshot.create(f.source, newRights))
    }

    @Test fun missingCatalogAndConflictingCatalogDefinitionsFailClosed() {
        assertNull(CanonicalProviderSnapshot.create(f.source.copy(catalog = f.catalog.copy(id = "foreign")), f.profile))
        val conflicting = f.catalog.copy(extras = listOf(StremioCatalogExtra("secret", isRequired = true)))
        assertNull(CanonicalProviderSnapshot.create(f.source.copy(
            manifest = f.manifest.copy(catalogs = listOf(f.catalog, conflicting)),
        ), f.profile))
    }

    @Test fun generationAndSelectedCatalogExtrasAreBound() {
        assertNotEquals(f.snapshot(), CanonicalProviderSnapshot.create(f.source.copy(configurationGeneration = 2), f.profile))
        val catalog = f.catalog.copy(extras = listOf(StremioCatalogExtra("search", isRequired = true)))
        assertNotEquals(f.snapshot(), CanonicalProviderSnapshot.create(f.source.copy(
            catalog = catalog, manifest = f.manifest.copy(catalogs = listOf(catalog)),
        ), f.profile))
    }

    @Test fun profileDefensivelyCopiesHostPolicy() {
        val hosts = mutableSetOf("media.fixture.test")
        val profile = f.profile(hosts)
        val snapshot = CanonicalProviderSnapshot.create(f.source, profile)
        hosts.add("unreviewed.fixture.test")
        assertEquals(setOf("media.fixture.test"), profile.mediaHosts)
        assertEquals(snapshot, CanonicalProviderSnapshot.create(f.source, profile))
        assertTrue(runCatching { (profile.mediaHosts as MutableSet<String>).clear() }.isFailure)
    }

    @Test fun oversizedConfigurationFailsClosedWithoutLeakingValues() {
        assertNull(CanonicalProviderSnapshot.create(f.source.copy(configurationValues = mapOf("search" to "x".repeat(70_000))), f.profile))
    }
}
