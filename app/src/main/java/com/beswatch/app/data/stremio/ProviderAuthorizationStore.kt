package com.beswatch.app.data.stremio

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Only non-secret intent metadata. Neither this record nor its rights reference is entitlement. */
data class ProviderConsentRecord(
    val sourceInstanceId: String,
    val profileId: String,
    val scope: String,
    val policyRevision: String,
    val configurationGeneration: Long,
    val consentedAtMillis: Long,
    val expiresAtMillis: Long,
    val rightsReference: String,
    val revokedAtMillis: Long? = null,
) {
    internal fun valid(): Boolean =
        listOf(sourceInstanceId, profileId, scope, policyRevision, rightsReference).all(::authorizationLabel) &&
            configurationGeneration >= 0 && consentedAtMillis > 0 &&
            expiresAtMillis > consentedAtMillis &&
            (revokedAtMillis == null || revokedAtMillis >= consentedAtMillis)

    fun activeAt(nowMillis: Long): Boolean =
        valid() && revokedAtMillis == null && nowMillis >= consentedAtMillis && nowMillis < expiresAtMillis
}

/** Bounded, atomic, non-backed-up consent store. Corruption is never repaired automatically. */
class ProviderAuthorizationStore internal constructor(file: File) {
    private val file = AtomicFile(file)

    constructor(context: Context) : this(
        File(context.applicationContext.noBackupFilesDir, "provider_authorization_v1.json"),
    )

    fun activeConsent(sourceInstanceId: String, profileId: String, nowMillis: Long): ProviderConsentRecord? =
        synchronized(ProviderAuthorizationInvalidation.lock) {
            readRecords()?.singleOrNull {
                it.sourceInstanceId == sourceInstanceId && it.profileId == profileId && it.activeAt(nowMillis)
            }
        }

    fun saveConsent(record: ProviderConsentRecord): Boolean = synchronized(ProviderAuthorizationInvalidation.lock) {
        if (!record.valid() || record.revokedAtMillis != null) return false
        val records = readRecords()?.toMutableList() ?: return false
        val old = records.singleOrNull {
            it.sourceInstanceId == record.sourceInstanceId && it.profileId == record.profileId
        }
        if (old == record) return true
        // A new explicit decision must be newer than the prior decision, including its revocation.
        if (old != null && record.consentedAtMillis <= (old.revokedAtMillis ?: old.consentedAtMillis)) return false
        records.remove(old)
        records.add(record)
        if (!writeRecords(records)) return false
        ProviderAuthorizationInvalidation.invalidateConsent(record.sourceInstanceId, record.profileId)
        true
    }

    fun revoke(sourceInstanceId: String, profileId: String, nowMillis: Long): Boolean =
        synchronized(ProviderAuthorizationInvalidation.lock) {
            val records = readRecords()?.toMutableList() ?: return false
            val index = records.indexOfFirst { it.sourceInstanceId == sourceInstanceId && it.profileId == profileId }
            if (index < 0) return false
            val old = records[index]
            if (old.revokedAtMillis != null) return true
            if (nowMillis < old.consentedAtMillis) return false
            records[index] = old.copy(revokedAtMillis = nowMillis)
            if (!writeRecords(records)) return false
            ProviderAuthorizationInvalidation.invalidateConsent(sourceInstanceId, profileId)
            true
        }

    private fun readRecords(): List<ProviderConsentRecord>? = runCatching {
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return@runCatching emptyList()
        val bytes = file.openRead().use { it.readBytesBounded() }
        val text = String(bytes, Charsets.UTF_8)
        require(text.toByteArray(Charsets.UTF_8).contentEquals(bytes))
        val root = JSONObject(text)
        // Accept only the compact encoding we write: rejects trailing input and duplicate keys,
        // which Android's deliberately lenient JSON parser would otherwise silently discard.
        require(root.toString() == text)
        require(root.keys().asSequence().toSet() == setOf("version", "records"))
        require(root.get("version") == 1)
        val array = root.getJSONArray("records")
        require(array.length() <= MAX_RECORDS)
        val records = (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            require(item.keys().asSequence().toSet() == FIELDS)
            fun text(key: String) = (item.get(key) as? String) ?: error("Invalid consent field")
            fun number(key: String): Long {
                val value = item.get(key)
                require(value is Int || value is Long)
                return (value as Number).toLong()
            }
            ProviderConsentRecord(
                text("sourceInstanceId"), text("profileId"), text("scope"), text("policyRevision"),
                number("configurationGeneration"), number("consentedAtMillis"), number("expiresAtMillis"),
                text("rightsReference"), if (item.isNull("revokedAtMillis")) null else number("revokedAtMillis"),
            ).also { require(it.valid()) }
        }
        require(records.distinctBy { it.sourceInstanceId to it.profileId }.size == records.size)
        records
    }.getOrNull()

    private fun java.io.InputStream.readBytesBounded(): ByteArray {
        val bytes = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            require(bytes.size() + count <= MAX_DOCUMENT)
            bytes.write(buffer, 0, count)
        }
        return bytes.toByteArray()
    }

    private fun writeRecords(records: List<ProviderConsentRecord>): Boolean {
        val bytes = runCatching {
            require(records.size <= MAX_RECORDS && records.all { it.valid() })
            val array = JSONArray()
            records.forEach {
                array.put(JSONObject()
                    .put("sourceInstanceId", it.sourceInstanceId).put("profileId", it.profileId)
                    .put("scope", it.scope).put("policyRevision", it.policyRevision)
                    .put("configurationGeneration", it.configurationGeneration)
                    .put("consentedAtMillis", it.consentedAtMillis).put("expiresAtMillis", it.expiresAtMillis)
                    .put("rightsReference", it.rightsReference)
                    .put("revokedAtMillis", it.revokedAtMillis ?: JSONObject.NULL))
            }
            JSONObject().put("version", 1).put("records", array).toString().toByteArray(Charsets.UTF_8)
                .also { require(it.size <= MAX_DOCUMENT) }
        }.getOrNull() ?: return false
        var stream: java.io.FileOutputStream? = null
        return try {
            stream = file.startWrite()
            stream.write(bytes)
            file.finishWrite(stream)
            // AtomicFile may log a failed rename without throwing. Never report a revocation as
            // durable (or invalidate authority) until the committed bytes have been verified.
            check(!File(file.baseFile.path + ".new").exists())
            check(file.baseFile.inputStream().use { it.readBytesBounded().contentEquals(bytes) })
            true
        } catch (_: Exception) {
            runCatching { file.failWrite(stream) }
            false
        }
    }

    private companion object {
        const val MAX_DOCUMENT = 64 * 1024
        const val MAX_RECORDS = 64
        val FIELDS = setOf(
            "sourceInstanceId", "profileId", "scope", "policyRevision", "configurationGeneration",
            "consentedAtMillis", "expiresAtMillis", "rightsReference", "revokedAtMillis",
        )
    }
}
