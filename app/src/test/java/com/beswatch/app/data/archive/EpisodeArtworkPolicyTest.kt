package com.beswatch.app.data.archive

import com.beswatch.app.data.stremio.*
import org.junit.Assert.*
import org.junit.Test

internal object EpisodeArtworkFixtures {
    val addon = StremioAddon("https://provider.fixture.test", "fixture", "Fixture", "1",
        listOf("series"), listOf("catalog", "meta"), listOf("raw:"))
    val catalog = StremioCatalogDefinition("catalog", "series", "Catalog")
    val manifest = StremioManifest("fixture", "Fixture", "1", addon.types, addon.resources, addon.idPrefixes,
        listOf(StremioResource("catalog"), StremioResource("meta")), listOf(catalog))

    fun video(id: String = "raw:video/ +:%", url: String? = "https://new-cdn.fixture.test/frame?sig=a%2Bb+z&x=1") =
        StremioMetaVideo(id, "Display only", 99, 82, null, null, url)

    fun meta(videos: List<StremioMetaVideo>, id: String = "raw:member/ +:%") =
        StremioMeta(id, "series", "Not an identity", videos = videos)

    fun policy(
        meta: StremioMeta, generation: Int = 1, values: Map<String, String> = emptyMap(),
        addon: StremioAddon = this.addon, current: () -> Boolean = { true },
    ) = requireNotNull(EpisodeArtworkPolicy.bind(addon, manifest, catalog, values, meta, generation,
        ProviderAuthorizationInvalidation.generation(addon.url), current))
}

class EpisodeArtworkPolicyTest {
    @Test fun dynamicPublicCdnHasNoManualRegistrationAndExactRawIdentitySeparatesKeys() {
        val video = EpisodeArtworkFixtures.video()
        val meta = EpisodeArtworkFixtures.meta(listOf(video))
        val first = EpisodeArtworkFixtures.policy(meta).request(video)!!
        assertEquals(video.thumbnail, first.url)
        assertTrue(first.admitted())
        val second = video.copy(thumbnail = "https://another-public.fixture.test/frame?Signature=destination%2Bvalue")
        assertNotEquals(first.cacheKey, EpisodeArtworkFixtures.policy(meta.copy(videos = listOf(second))).request(second)!!.cacheKey)
        val other = meta.copy(id = meta.id.replace("+", "%2B"))
        assertNotEquals(first.cacheKey, EpisodeArtworkFixtures.policy(other).request(video)!!.cacheKey)
        val raw = video.copy(id = video.id!!.replace("+", "%2B"))
        assertNotEquals(first.cacheKey, EpisodeArtworkFixtures.policy(meta.copy(videos = listOf(raw))).request(raw)!!.cacheKey)
        assertFalse(first.toString().contains("sig="))
    }

    @Test fun foreignObjectDuplicateRawIdMissingIdAndMissingUrlArePlaceholderOnly() {
        val video = EpisodeArtworkFixtures.video()
        val policy = EpisodeArtworkFixtures.policy(EpisodeArtworkFixtures.meta(listOf(video)))
        assertNull(policy.request(video.copy()))
        assertNull(EpisodeArtworkFixtures.policy(EpisodeArtworkFixtures.meta(listOf(video, video.copy()))).request(video))
        for (bad in listOf(video.copy(id = null), video.copy(id = ""), video.copy(thumbnail = null))) {
            assertNull(EpisodeArtworkFixtures.policy(EpisodeArtworkFixtures.meta(listOf(bad))).request(bad))
        }
    }

    @Test fun admissionAndChangeAndRevertInvalidationCannotReviveOldRequest() {
        var current = true
        val v = EpisodeArtworkFixtures.video()
        val p = EpisodeArtworkFixtures.policy(EpisodeArtworkFixtures.meta(listOf(v)), current = { current })
        val r = p.request(v)!!
        current = false
        assertFalse(r.admitted())
        assertNull(p.request(v))
        current = true
        ProviderAuthorizationInvalidation.invalidate(setOf(EpisodeArtworkFixtures.addon.url))
        assertFalse(r.admitted())
        assertNull(p.request(v))
    }

    @Test fun configurationProviderAndMetadataGenerationAreCacheProvenance() {
        val v = EpisodeArtworkFixtures.video()
        val m = EpisodeArtworkFixtures.meta(listOf(v))
        val first = EpisodeArtworkFixtures.policy(m).request(v)!!.cacheKey
        assertNotEquals(first, EpisodeArtworkFixtures.policy(m, generation = 2).request(v)!!.cacheKey)
        assertNotEquals(first, EpisodeArtworkFixtures.policy(m, values = mapOf("api-key" to "synthetic")).request(v)!!.cacheKey)
        assertNotEquals(first, EpisodeArtworkFixtures.policy(m,
            addon = EpisodeArtworkFixtures.addon.copy(url = "https://other-provider.fixture.test")).request(v)!!.cacheKey)
        assertFalse(first.contains("synthetic"))
    }

    @Test fun disabledForeignManifestCatalogAndNonCurrentBindingFailClosed() {
        val a = EpisodeArtworkFixtures.addon
        val m = EpisodeArtworkFixtures.manifest
        val c = EpisodeArtworkFixtures.catalog
        val meta = EpisodeArtworkFixtures.meta(listOf(EpisodeArtworkFixtures.video()))
        fun bind(addon: StremioAddon = a, manifest: StremioManifest = m,
                 catalog: StremioCatalogDefinition = c, current: () -> Boolean = { true }) =
            EpisodeArtworkPolicy.bind(addon, manifest, catalog, emptyMap(), meta, 1,
                ProviderAuthorizationInvalidation.generation(a.url), current)
        assertNull(bind(addon = a.copy(enabled = false)))
        assertNull(bind(manifest = m.copy(id = "foreign")))
        assertNull(bind(manifest = m.copy(resources = listOf("catalog"))))
        assertNull(bind(catalog = c.copy(id = "foreign")))
        assertNull(bind(current = { false }))
    }

    @Test fun strictUrlAuthorityAndSignedQueryAreValidatedWithoutRewriting() {
        val signed = "https://dynamic.fixture.test:8443/path%2Fframe?Signature=a%2Bb+z&Expires=123&x=%2f"
        assertEquals(signed, EpisodeArtworkPolicy.publicUrl(signed).toString())
        for (bad in listOf(
            "", "http://cdn.fixture.test/x", "//cdn.fixture.test/x", "file:///x",
            "https://user:secret@cdn.fixture.test/x", "https://cdn.fixture.test:/x",
            "https://cdn.fixture.test:0/x", "https://cdn.fixture.test:65536/x",
            "https://cdn.fixture.test./x", "https://cdn.fixture.test/x#frag",
            "https://cdn.fixture.test\\@local/x", "https://cdn.fixture.test/%zz",
            "https://cdn.fixture.test/a/../b", "https://cdn.fixture.test/%2e%2e/b",
            "https://127.1/x", "https://0177.0.0.1/x", "https://2130706433/x",
            "https://[fe80::1%25eth0]/x", "https://[::ffff:7f00:1]/x",
            "https://localhost/x", "https://service.local/x", "https://host.internal/x",
            " https://cdn.fixture.test/x", "https://cdn.fixture.test/x\n",
        )) assertNull(bad, EpisodeArtworkPolicy.publicUrl(bad))
    }
}
