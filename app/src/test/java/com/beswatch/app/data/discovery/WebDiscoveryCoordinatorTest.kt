package com.beswatch.app.data.discovery

import com.beswatch.app.data.catalog.WebAutoSearch
import com.beswatch.app.data.catalog.WebPermission
import com.beswatch.app.data.catalog.WebReachability
import com.beswatch.app.data.catalog.WebSourceSupport
import com.beswatch.app.scraper.parseMovieDocument
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class WebDiscoveryCoordinatorTest {
    private val support = WebSourceSupport(
        adapterId = "fixture",
        reachability = WebReachability.REACHABLE,
        autoSearch = WebAutoSearch.SUPPORTED,
        permission = WebPermission.GRANTED,
    )

    private fun source(
        key: String,
        host: String = "search.fixture.test",
        support: WebSourceSupport = this.support,
    ) = WebDiscoverySource(key, "Web · $host", "https://$host/", support)

    private fun request(title: String = "Aile Planı", year: String = "2023") =
        DiscoveryRequest(title, null, year, "tt1234567")

    private fun adapter(
        hits: Map<String, DiscoveryHit?>,
        delayMillis: Long = 0,
        health: WebHealth = WebHealth.REACHABLE,
    ) = object : WebDiscoveryAdapter {
        override val id = "fixture"
        override fun allowedHosts(source: WebDiscoverySource) = setOf(
            "search.fixture.test", "one.fixture.test", "two.fixture.test",
            "three.fixture.test", "four.fixture.test", "five.fixture.test",
        )
        override suspend fun health(source: WebDiscoverySource): WebHealth = health
        override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit? {
            if (delayMillis > 0) delay(delayMillis)
            return hits[source.key]
        }
    }

    private fun hit(
        title: String = "Aile Planı",
        year: String = "2023",
        requested: String = "https://search.fixture.test/movie/aile",
        final: String = requested,
    ) = DiscoveryHit(title, null, year, "tt1234567", requested, final)

    private fun safeResolver(host: String): List<String> = listOf("93.184.216.34")

    private fun fixturePage(name: String): String =
        javaClass.getResourceAsStream("/scraper/$name")?.bufferedReader()?.use { it.readText() }
            ?: error("Missing fixture $name")

    @Test fun f1FixturePageIsAGenuinePageHitButNeverPlaybackProof() = runBlocking {
        val pageUrl = "https://www.fullhdfilmizlesene.now/film/aile-plani-the-family-plan/"
        val html = fixturePage("F1_aile_film_page.html")
        val fixtureAdapter = object : WebDiscoveryAdapter {
            override val id = "fixture"
            override fun allowedHosts(source: WebDiscoverySource) = setOf("www.fullhdfilmizlesene.now")
            override suspend fun health(source: WebDiscoverySource) = WebHealth.REACHABLE
            override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit? {
                val page = parseMovieDocument(Jsoup.parse(html, pageUrl))
                val title = page.title.orEmpty()
                val year = page.year.orEmpty()
                if (title.isBlank() || year.isBlank()) return null
                return DiscoveryHit(title, page.parsedTitle, year, null, pageUrl, pageUrl)
            }
        }
        val result = WebDiscoveryCoordinator(
            adapters = listOf(fixtureAdapter),
            hostResolver = ::safeResolver,
        ).discover(
            listOf(source("f1", "www.fullhdfilmizlesene.now")),
            request(title = "Aile Planı", year = "2023").copy(imdbId = null),
        ).single()
        assertEquals(WebDiscoveryStatus.FOUND, result.status)
        assertEquals(pageUrl, result.pageUrl)
    }

    @Test fun f3FragmentWithoutTitleOrYearIsNotTreatedAsAPageHit() = runBlocking {
        val pageUrl = "https://www.fullhdfilmizlesene.now/"
        val html = fixturePage("F3_tehlikeli_page_fragment.html")
        val fixtureAdapter = object : WebDiscoveryAdapter {
            override val id = "fixture"
            override fun allowedHosts(source: WebDiscoverySource) = setOf("www.fullhdfilmizlesene.now")
            override suspend fun health(source: WebDiscoverySource) = WebHealth.REACHABLE
            override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit? {
                val page = parseMovieDocument(Jsoup.parse(html, pageUrl))
                val title = page.title.orEmpty()
                val year = page.year.orEmpty()
                if (title.isBlank() || year.isBlank()) return null
                return DiscoveryHit(title, page.parsedTitle, year, null, pageUrl, pageUrl)
            }
        }
        val result = WebDiscoveryCoordinator(
            adapters = listOf(fixtureAdapter),
            hostResolver = ::safeResolver,
        ).discover(
            listOf(source("f3", "www.fullhdfilmizlesene.now")),
            request(title = "Tehlikeli", year = "2023").copy(imdbId = null),
        ).single()
        assertEquals(WebDiscoveryStatus.NOT_FOUND, result.status)
    }

    @Test fun multipleSourcesStreamFoundAndNotFoundWithoutBlockingEachOther() = runBlocking {
        val callbacks = mutableListOf<WebDiscoveryResult>()
        val sources = listOf(source("a"), source("b", "one.fixture.test"))
        val coordinator = WebDiscoveryCoordinator(
            adapters = listOf(adapter(mapOf("a" to hit(), "b" to null))),
            onResult = { callbacks += it },
            hostResolver = ::safeResolver,
        )
        val results = coordinator.discover(sources, request())
        assertEquals(listOf(WebDiscoveryStatus.FOUND, WebDiscoveryStatus.NOT_FOUND), results.map { it.status })
        val byKey = callbacks.associateBy { it.sourceKey }
        assertEquals(WebDiscoveryStatus.FOUND, byKey.getValue("a").status)
        assertEquals(WebDiscoveryStatus.NOT_FOUND, byKey.getValue("b").status)
    }

    @Test fun missingAdapterPermissionAndUnsupportedCapabilityNeverCallSearch() = runBlocking {
        var searches = 0
        val fake = object : WebDiscoveryAdapter {
            override val id = "fixture"
            override fun allowedHosts(source: WebDiscoverySource) = setOf("search.fixture.test")
            override suspend fun health(source: WebDiscoverySource) = WebHealth.REACHABLE
            override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit? {
                searches++
                return hit()
            }
        }
        val sources = listOf(
            source("no-adapter", support = WebSourceSupport.adapterless()),
            source("no-permission", support = support.copy(permission = WebPermission.DENIED)),
            source("no-auto", support = support.copy(autoSearch = WebAutoSearch.UNSUPPORTED)),
        )
        val results = WebDiscoveryCoordinator(
            adapters = listOf(fake),
            hostResolver = ::safeResolver,
        ).discover(sources, request())
        assertEquals(
            listOf(WebDiscoveryStatus.UNSUPPORTED, WebDiscoveryStatus.PERMISSION_DENIED, WebDiscoveryStatus.UNSUPPORTED),
            results.map { it.status },
        )
        assertEquals(0, searches)
    }

    @Test fun titleAndYearMismatchAreRejected() = runBlocking {
        val coordinator = WebDiscoveryCoordinator(
            adapters = listOf(adapter(mapOf(
                "wrong-title" to hit(title = "Başka Film"),
                "wrong-year" to hit(year = "2022"),
            ))),
            hostResolver = ::safeResolver,
        )
        val results = coordinator.discover(
            listOf(source("wrong-title"), source("wrong-year", "one.fixture.test")),
            request(),
        )
        assertTrue(results.all { it.status == WebDiscoveryStatus.NOT_FOUND })
    }

    @Test fun healthIsCheckedOnlyForUnknownReachability() = runBlocking {
        val healthCalls = AtomicInteger()
        val fake = object : WebDiscoveryAdapter {
            override val id = "fixture"
            override fun allowedHosts(source: WebDiscoverySource) = setOf("search.fixture.test")
            override suspend fun health(source: WebDiscoverySource): WebHealth {
                healthCalls.incrementAndGet()
                return WebHealth.REACHABLE
            }
            override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest) = hit()
        }
        WebDiscoveryCoordinator(
            adapters = listOf(fake),
            hostResolver = ::safeResolver,
        ).discover(
            listOf(source("unknown", support = support.copy(reachability = WebReachability.UNKNOWN))),
            request(),
        )
        assertEquals(1, healthCalls.get())
        WebDiscoveryCoordinator(
            adapters = listOf(fake),
            hostResolver = ::safeResolver,
        ).discover(listOf(source("known", support = support.copy(reachability = WebReachability.REACHABLE))), request())
        assertEquals(1, healthCalls.get())
    }

    @Test fun healthTimeoutBecomesAnErrorInsteadOfBreakingTheWholeDiscovery() = runBlocking {
        val fake = object : WebDiscoveryAdapter {
            override val id = "fixture"
            override fun allowedHosts(source: WebDiscoverySource) = setOf("search.fixture.test")
            override suspend fun health(source: WebDiscoverySource): WebHealth {
                delay(200)
                return WebHealth.REACHABLE
            }
            override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest) = hit()
        }
        val result = withTimeout(1_000) {
            WebDiscoveryCoordinator(
                adapters = listOf(fake),
                healthTimeoutMillis = 30,
                hostResolver = ::safeResolver,
            ).discover(
                listOf(source("health-timeout", support = support.copy(reachability = WebReachability.UNKNOWN))),
                request(),
            ).single()
        }
        assertEquals(WebDiscoveryStatus.ERROR, result.status)
    }

    @Test fun fourConcurrentAndOnePerHostAreEnforced() = runBlocking {
        val active = AtomicInteger()
        val maxActive = AtomicInteger()
        val perHost = ConcurrentHashMap<String, AtomicInteger>()
        val maxPerHost = AtomicInteger()
        val fake = object : WebDiscoveryAdapter {
            override val id = "fixture"
            override fun allowedHosts(source: WebDiscoverySource) = setOf(
                "search.fixture.test", "one.fixture.test", "two.fixture.test",
                "three.fixture.test", "four.fixture.test", "five.fixture.test",
            )
            override suspend fun health(source: WebDiscoverySource) = WebHealth.REACHABLE
            override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit? {
                val value = active.incrementAndGet()
                maxActive.accumulateAndGet(value) { current, next -> maxOf(current, next) }
                val host = source.url.substringAfter("https://").substringBefore('/')
                val hostActive = perHost.getOrPut(host) { AtomicInteger() }
                val hostValue = hostActive.incrementAndGet()
                maxPerHost.accumulateAndGet(hostValue) { current, next -> maxOf(current, next) }
                delay(40)
                hostActive.decrementAndGet()
                active.decrementAndGet()
                return hit(final = source.url + "film/aile")
            }
        }
        val sources = listOf(
            source("a", "search.fixture.test"), source("b", "search.fixture.test"),
            source("c", "one.fixture.test"), source("d", "two.fixture.test"),
            source("e", "three.fixture.test"), source("f", "four.fixture.test"),
        )
        WebDiscoveryCoordinator(
            adapters = listOf(fake),
            maxConcurrency = 4,
            hostResolver = ::safeResolver,
        ).discover(sources, request())
        assertTrue("global cap exceeded: ${maxActive.get()}", maxActive.get() <= 4)
        assertTrue("same-host cap exceeded: ${maxPerHost.get()}", maxPerHost.get() <= 1)
    }

    @Test fun globalDeadlineEndsSlowSourcesWithTimeout() = runBlocking {
        val results = withTimeout(2_000) {
            WebDiscoveryCoordinator(
                adapters = listOf(adapter(mapOf("slow" to hit()), delayMillis = 500)),
                deadlineMillis = 80,
                hostResolver = ::safeResolver,
            ).discover(listOf(source("slow")), request())
        }
        assertEquals(listOf(WebDiscoveryStatus.TIMEOUT), results.map { it.status })
    }

    @Test fun privateResolvedAddressIsRejected() = runBlocking {
        val result = WebDiscoveryCoordinator(
            adapters = listOf(adapter(mapOf("private" to hit(requested = "https://search.fixture.test/movie")))),
            hostResolver = { listOf("10.0.0.7") },
        ).discover(listOf(source("private")), request()).single()
        assertEquals(WebDiscoveryStatus.ERROR, result.status)
    }

    @Test fun wrongImdbIdIsRejectedWhenBothSidesProvideIt() = runBlocking {
        val wrong = hit().copy(imdbId = "tt9999999")
        val result = WebDiscoveryCoordinator(
            adapters = listOf(adapter(mapOf("wrong-imdb" to wrong))),
            hostResolver = ::safeResolver,
        ).discover(listOf(source("wrong-imdb")), request()).single()
        assertEquals(WebDiscoveryStatus.NOT_FOUND, result.status)
    }

    @Test fun unsafeHostAndRedirectAreRejectedWithoutPageFound() = runBlocking {
        val sources = listOf(
            source("unsafe-source", support = support.copy()),
            source("unsafe-redirect"),
        )
        val unsafeSource = sources[0].copy(url = "http://search.fixture.test/")
        val fake = adapter(mapOf(
            "unsafe-redirect" to hit(
                requested = "https://search.fixture.test/movie",
                final = "http://127.0.0.1/private",
            ),
        ))
        val results = WebDiscoveryCoordinator(
            adapters = listOf(fake),
            hostResolver = ::safeResolver,
        ).discover(listOf(unsafeSource, sources[1]), request())
        assertTrue(results.all { it.status == WebDiscoveryStatus.ERROR })
        assertFalse(results.any { it.status == WebDiscoveryStatus.FOUND })
    }

    @Test fun cancellationStopsInFlightSearches() = runBlocking {
        val started = AtomicInteger()
        val slow = object : WebDiscoveryAdapter {
            override val id = "fixture"
            override fun allowedHosts(source: WebDiscoverySource) = setOf("search.fixture.test")
            override suspend fun health(source: WebDiscoverySource) = WebHealth.REACHABLE
            override suspend fun search(source: WebDiscoverySource, request: DiscoveryRequest): DiscoveryHit? {
                started.incrementAndGet()
                delay(1_000)
                return hit()
            }
        }
        val job = launch {
            WebDiscoveryCoordinator(
                adapters = listOf(slow),
                hostResolver = ::safeResolver,
            ).discover(listOf(source("slow")), request())
        }
        delay(25)
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertEquals(1, started.get())
    }

    @Test fun sourceListIsBoundedToTen() = runBlocking {
        val sources = (1..12).map { source("s$it", if (it == 1) "search.fixture.test" else "h$it.fixture.test") }
        val results = WebDiscoveryCoordinator(
            adapters = emptyList(),
            hostResolver = ::safeResolver,
        ).discover(sources, request())
        assertEquals(10, results.size)
    }
}
