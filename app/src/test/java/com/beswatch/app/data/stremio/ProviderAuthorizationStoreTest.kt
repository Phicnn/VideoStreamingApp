package com.beswatch.app.data.stremio

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.Collections
import android.util.AtomicFile
import com.beswatch.app.data.catalog.AndroidAtomicRenameShadow
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implements
import org.robolectric.annotation.Implementation

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [AndroidAtomicRenameShadow::class])
class ProviderAuthorizationStoreTest {
    private lateinit var f: AuthorizationFixture
    @Before fun setup() { f = AuthorizationFixture() }

    @Test fun missingStoreHasNoConsent() {
        assertNull(f.consents.activeConsent(f.instance, f.profile.profileId, f.now))
        assertFalse(f.file.exists())
    }

    @Test fun versionedMetadataRoundTripsWithoutPersistingAuthority() {
        val record = f.record()
        assertTrue(f.consents.saveConsent(record))
        assertEquals(record, ProviderAuthorizationStore(f.file).activeConsent(f.instance, f.profile.profileId, f.now))
        val root = JSONObject(f.file.readText())
        assertEquals(1, root.getInt("version"))
        assertEquals(1, root.getJSONArray("records").length())
        listOf("nonce", "lease", "credential", "https:", "search").forEach { assertFalse(f.file.readText().contains(it)) }
    }

    @Test fun defaultStoreLivesOutsideBackupWithoutManifestChange() {
        val context = RuntimeEnvironment.getApplication()
        val file = File(context.noBackupFilesDir, "provider_authorization_v1.json")
        assertFalse(file.exists())
        assertTrue(ProviderAuthorizationStore(context).saveConsent(f.record()))
        assertTrue(file.isFile)
        assertEquals(f.record(), ProviderAuthorizationStore(context).activeConsent(f.instance, f.profile.profileId, f.now))
    }

    @Test fun revokedConsentNeverReadsAsActiveAfterReopenOrOldRecordReplay() {
        val original = f.record()
        assertTrue(f.consents.saveConsent(original))
        assertTrue(f.consents.revoke(f.instance, f.profile.profileId, f.now))
        val reopened = ProviderAuthorizationStore(f.file)
        assertNull(reopened.activeConsent(f.instance, f.profile.profileId, f.now + 1))
        assertFalse(reopened.saveConsent(original))
        assertTrue(reopened.revoke(f.instance, f.profile.profileId, f.now + 2))
        assertNull(reopened.activeConsent(f.instance, f.profile.profileId, f.now + 3))
    }

    @Test fun explicitNewerConsentIsRequiredAfterRevocation() {
        f.consent()
        assertTrue(f.consents.revoke(f.instance, f.profile.profileId, f.now))
        assertFalse(f.consents.saveConsent(f.record().copy(consentedAtMillis = f.now)))
        assertTrue(f.consents.saveConsent(f.record().copy(consentedAtMillis = f.now + 1)))
        assertNotNull(f.consents.activeConsent(f.instance, f.profile.profileId, f.now + 1))
    }

    @Test fun expiryAndFutureConsentFailClosedAtExactBoundaries() {
        val record = f.record()
        assertTrue(f.consents.saveConsent(record))
        assertNull(f.consents.activeConsent(f.instance, f.profile.profileId, record.consentedAtMillis - 1))
        assertNotNull(f.consents.activeConsent(f.instance, f.profile.profileId, record.consentedAtMillis))
        assertNotNull(f.consents.activeConsent(f.instance, f.profile.profileId, record.expiresAtMillis - 1))
        assertNull(f.consents.activeConsent(f.instance, f.profile.profileId, record.expiresAtMillis))
    }

    @Test fun corruptPartialUnknownVersionAndWrongTypesFailClosedWithoutRepair() {
        f.consent()
        val valid = f.file.readText()
        val root = JSONObject(valid)
        val partial = JSONObject(valid).also { it.getJSONArray("records").getJSONObject(0).remove("rightsReference") }
        val wrongType = JSONObject(valid).also {
            it.getJSONArray("records").getJSONObject(0).put("configurationGeneration", "1")
        }
        listOf(
            "{invalid", "[]", "{}", """{"version":1,"records":[{}]}""",
            JSONObject(valid).put("version", 2).toString(), partial.toString(), wrongType.toString(),
            root.put("lease", "forbidden").toString(),
        ).forEach { document ->
            f.file.writeText(document)
            assertNull(f.consents.activeConsent(f.instance, f.profile.profileId, f.now))
            assertFalse(f.consents.saveConsent(f.record()))
            assertFalse(f.consents.revoke(f.instance, f.profile.profileId, f.now))
            assertEquals(document, f.file.readText())
        }
    }

    @Test fun duplicateOrPartlyCorruptRecordsRejectEntireDocument() {
        f.consent()
        val root = JSONObject(f.file.readText())
        val item = root.getJSONArray("records").getJSONObject(0)
        listOf(JSONArray().put(item).put(item), JSONArray().put(item).put(JSONObject())).forEach {
            f.file.writeText(JSONObject().put("version", 1).put("records", it).toString())
            assertNull(f.consents.activeConsent(f.instance, f.profile.profileId, f.now))
        }
    }

    @Test fun trailingInputDuplicateKeysAndMalformedUtf8FailClosed() {
        f.consent()
        val original = f.file.readText()
        listOf(
            original + "truncated-tail",
            original.replace("\"version\":1", "\"version\":2,\"version\":1"),
        ).forEach {
            f.file.writeText(it)
            assertNull(f.consents.activeConsent(f.instance, f.profile.profileId, f.now))
            assertFalse(f.consents.saveConsent(f.record()))
        }
        f.file.writeBytes(original.toByteArray() + byteArrayOf(0xC3.toByte()))
        assertNull(f.consents.activeConsent(f.instance, f.profile.profileId, f.now))
    }

    @Test fun oversizedStateIsRejectedAndPreserved() {
        val document = " ".repeat(65_537)
        f.file.writeText(document)
        assertNull(f.consents.activeConsent(f.instance, f.profile.profileId, f.now))
        assertFalse(f.consents.saveConsent(f.record()))
        assertEquals(document, f.file.readText())
    }

    @Test fun invalidSecretLikeFieldsAndInvalidTimesCannotBePersisted() {
        val record = f.record()
        listOf(
            record.copy(rightsReference = "https://secret.fixture/stream.mp4"),
            record.copy(scope = "Bearer token"), record.copy(policyRevision = ""),
            record.copy(configurationGeneration = -1), record.copy(consentedAtMillis = 0),
            record.copy(expiresAtMillis = record.consentedAtMillis), record.copy(revokedAtMillis = f.now),
        ).forEach { assertFalse(f.consents.saveConsent(it)) }
        assertFalse(f.file.exists())
    }

    @Test fun failedOrNoOpConsentMutationDoesNotInvalidateLease() {
        f.authorize()
        val accepted = f.resolve() as OwnerPermission.Accepted
        assertTrue(f.consents.saveConsent(f.record()))
        assertFalse(f.consents.revoke(f.instance, f.profile.profileId, f.now - 100))
        assertFalse(f.consents.saveConsent(f.record().copy(scope = "")))
        assertNotNull(f.evidence())
        assertNotNull(com.beswatch.app.data.playback.PlaybackHostRegistry.scopedLease(
            accepted.lease.id, accepted.lease.ownerNonce, f.now,
        ))
    }

    @Test fun concurrentStoreInstancesDoNotLoseConsentRecords() {
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val results = Collections.synchronizedList(mutableListOf<Boolean>())
        val threads = (0..1).map { index ->
            Thread {
                ready.countDown(); start.await()
                results.add(ProviderAuthorizationStore(f.file).saveConsent(f.record().copy(sourceInstanceId = "source-$index")))
            }
        }
        threads.forEach { it.start() }; ready.await(); start.countDown(); threads.forEach { it.join() }
        assertEquals(listOf(true, true), results)
        (0..1).forEach {
            assertNotNull(f.consents.activeConsent("source-$it", f.profile.profileId, f.now))
        }
    }

    @Test
    @Config(shadows = [RejectedConsentRenameShadow::class])
    fun silentlyFailedAtomicRenameCannotReportRevokeSuccessOrInvalidate() {
        val record = f.record()
        // Seed a valid prior record independently; only the subsequent atomic overwrite fails.
        val item = JSONObject()
            .put("sourceInstanceId", record.sourceInstanceId).put("profileId", record.profileId)
            .put("scope", record.scope).put("policyRevision", record.policyRevision)
            .put("configurationGeneration", record.configurationGeneration)
            .put("consentedAtMillis", record.consentedAtMillis).put("expiresAtMillis", record.expiresAtMillis)
            .put("rightsReference", record.rightsReference).put("revokedAtMillis", JSONObject.NULL)
        val original = JSONObject().put("version", 1).put("records", JSONArray().put(item)).toString()
        f.file.writeText(original)
        f.trust()
        val accepted = f.resolve() as OwnerPermission.Accepted
        val generation = ProviderAuthorizationInvalidation.generation(f.addon.url)
        assertFalse(f.consents.revoke(f.instance, f.profile.profileId, f.now))
        assertEquals(original, f.file.readText())
        assertEquals(generation, ProviderAuthorizationInvalidation.generation(f.addon.url))
        assertNotNull(f.evidence())
        assertNotNull(com.beswatch.app.data.playback.PlaybackHostRegistry.scopedLease(
            accepted.lease.id, accepted.lease.ownerNonce, f.now,
        ))
    }
}

/** Test-only syscall failure: AtomicFile.finishWrite itself does not propagate rename failure. */
@Implements(AtomicFile::class)
class RejectedConsentRenameShadow {
    companion object {
        @JvmStatic @Implementation
        fun rename(source: File, target: File) {
            check(source.exists() && target.exists())
            // Deliberately leave both files unchanged, just like an unsuccessful rename.
        }
    }
}
