package app.readyin.model

/** Cleans up the raw block list from a parser: merges stacked headings, adds the opening card. */
object Normalizer {
    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    fun normalize(book: ParsedBook): List<Block> {
        val out = ArrayList<Block>(book.blocks.size + 1)
        for (b in book.blocks) {
            when (b) {
                is Block.Para -> if (b.text.isNotBlank()) out.add(b)
                is Block.Section -> {
                    val title = b.title.trim()
                    val lines = b.lines.map { it.trim() }.filter { it.isNotEmpty() }
                    if (title.isEmpty() && lines.isEmpty()) continue
                    val section = b.copy(title = title.ifEmpty { lines.first() }, lines = lines.ifEmpty { listOf(title) })
                    val prev = out.lastOrNull()
                    if (prev is Block.Section) out[out.lastIndex] = merge(prev, section) else out.add(section)
                }
                Block.Rule -> if (out.lastOrNull() !is Block.Rule && out.lastOrNull() != null) out.add(b)
                is Block.Img -> out.add(b)
            }
        }
        while (out.lastOrNull() is Block.Rule) out.removeAt(out.lastIndex)
        if (out.firstOrNull() !is Block.Section) {
            val lines = listOfNotNull(book.title.takeIf { it.isNotBlank() }, book.author.takeIf { it.isNotBlank() })
            if (lines.isNotEmpty()) out.add(0, Block.Section(0, book.title.ifBlank { lines.first() }, lines))
        }
        return out
    }

    /** A heading that follows a heading (typically "Chapter 3" + "The Storm") becomes one card. */
    private fun merge(a: Block.Section, b: Block.Section): Block.Section {
        val lines = a.lines.toMutableList()
        for (line in b.lines) {
            val n = norm(line)
            if (n.isEmpty()) continue
            val same = lines.indexOfFirst { norm(it) == n }
            if (same >= 0) continue
            val inside = lines.indexOfFirst { norm(it).isNotEmpty() && n.contains(norm(it)) }
            if (inside >= 0) lines[inside] = line else lines.add(line)
        }
        return Block.Section(minOf(a.level, b.level), a.title, lines)
    }
}
