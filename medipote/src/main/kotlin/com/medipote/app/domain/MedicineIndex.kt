package com.medipote.app.domain

import java.io.BufferedInputStream
import java.io.InputStream
import java.text.Normalizer
import java.util.zip.GZIPInputStream

/** One medicine on sale in France: its official name (« DOLIPRANE 500 mg, comprimé ») and its active substances. */
data class MedicineEntry(val denomination: String, val substances: List<String>)

/**
 * Every medicine on sale in France (about 12 000, from the Base de données publique des médicaments), searched by name or by molecule.
 * It lives in the app: nothing is sent anywhere. It complements the built-in guide, which has the details of the common ones.
 */
class MedicineIndex(private val entries: List<MedicineEntry>) {
    val size: Int get() = entries.size

    private class Folded(val name: String, val substances: String)

    private val folded = entries.map { Folded(fold(it.denomination), fold(it.substances.joinToString(" "))) }

    /** The medicines whose name or substances contain every word of [query], names that start with it first. */
    fun search(query: String, limit: Int = 40): List<MedicineEntry> {
        val words = fold(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty() || words.sumOf { it.length } < 3) return emptyList()
        val hits = ArrayList<Pair<Int, Int>>() // rank, index
        for (i in entries.indices) {
            val f = folded[i]
            if (!words.all { f.name.contains(it) || f.substances.contains(it) }) continue
            val rank = when {
                f.name.startsWith(words[0]) -> 0
                f.name.contains(" " + words[0]) -> 1
                f.name.contains(words[0]) -> 2
                else -> 3
            }
            hits += rank to i
        }
        return hits.sortedWith(compareBy({ it.first }, { entries[it.second].denomination })).take(limit).map { entries[it.second] }
    }

    fun count(query: String): Int = search(query, Int.MAX_VALUE).size

    companion object {
        fun fold(text: String): String =
            Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

        fun parse(input: InputStream): MedicineIndex {
            val buffered = BufferedInputStream(input).also { it.mark(2) }
            val gzip = buffered.read() == 0x1f && buffered.read() == 0x8b
            buffered.reset()
            val list = ArrayList<MedicineEntry>(12_500)
            (if (gzip) GZIPInputStream(buffered) else buffered).bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.filter { it.isNotBlank() && !it.startsWith("#") }.forEach { line ->
                    val tab = line.indexOf('\t')
                    if (tab > 0) list += MedicineEntry(line.substring(0, tab), line.substring(tab + 1).split(';').filter { it.isNotBlank() })
                }
            }
            return MedicineIndex(list)
        }
    }
}

object MedicineIndexStore {
    @Volatile private var cached: MedicineIndex? = null

    fun get(context: android.content.Context): MedicineIndex = cached ?: synchronized(this) {
        cached ?: context.applicationContext.assets.open("meds.dat").use(MedicineIndex::parse).also { cached = it }
    }
}
