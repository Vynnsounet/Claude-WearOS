package app.readyin.parse

import app.readyin.model.Block

/** Derives reader levels (0 = chapter, 1 = section) for headings that only carry a raw rank. */
object HeadingLeveler {
    fun apply(blocks: List<Block>): List<Block> {
        val ranked = blocks.filterIsInstance<Block.Section>().filter { it.rank > 0 }
        if (ranked.isEmpty()) return blocks
        val hasExplicit = blocks.any { it is Block.Section && it.rank == 0 }
        val topRank = if (hasExplicit) 0 else {
            val counts = ranked.groupingBy { it.rank }.eachCount().toSortedMap()
            val first = counts.keys.first()
            // A lone top heading is the book title: chapters are then the next rank down.
            if (counts[first] == 1 && counts.size > 1) counts.keys.drop(1).first() else first
        }
        return blocks.map { b ->
            if (b is Block.Section && b.rank > 0) b.copy(level = if (b.rank <= topRank) 0 else 1, rank = 0) else b
        }
    }
}
