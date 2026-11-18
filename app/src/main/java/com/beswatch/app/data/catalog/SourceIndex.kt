package com.beswatch.app.data.catalog

/**
 * Process-scoped index of which registered sources currently expose a given title.
 *
 * The catalogue renders each verified row with its owning source, so the details screen can answer
 * "how many sources carry this film?" without loading every catalogue again. Entries only reflect what
 * has actually been rendered in this process; an empty answer is honest, not a claim of absence.
 */
object SourceIndex {
    private val byTitle = LinkedHashMap<String, LinkedHashMap<String, String>>()

    fun remember(source: HomeSource, title: String) {
        val key = normalize(title)
        if (key.isEmpty()) return
        byTitle.getOrPut(key) { LinkedHashMap() }[source.key] = source.label
    }

    fun sources(title: String): List<String> =
        byTitle[normalize(title)]?.values?.toList().orEmpty()

    fun clear() = byTitle.clear()

    /** Turkish-aware, punctuation-insensitive key so the same film matches across sources. */
    internal fun normalize(title: String): String = title
        .replace('\u0130', 'i').replace('\u0131', 'i')
        .lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
}
