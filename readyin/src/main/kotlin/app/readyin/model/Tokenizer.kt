package app.readyin.model

/** Turns the blocks of a parsed book into the flat list of steps the reader plays. */
object Tokenizer {
    private val SPACE = Regex("\\s+")
    private val DASH_SPLIT = Regex("(?<=[—–])(?=[\\p{L}\\p{N}])")
    private const val CLOSERS = "\"'»”’)]}›"
    private val ABBREVIATIONS = setOf(
        "mr", "mrs", "ms", "dr", "prof", "st", "vs", "etc", "jr", "sr", "cf", "fig", "no", "pp",
        "m", "mme", "mlle", "mm", "me", "pr", "ex", "env", "approx", "inc", "ltd", "co", "e.g", "i.e",
    )

    fun build(book: ParsedBook): ReadingPlan {
        val blocks = Normalizer.normalize(book)
        val realPages = blocks.any { it is Block.Para && it.page != null }

        val tokens = ArrayList<Token>(blocks.size * 40)
        val sections = ArrayList<SectionInfo>()
        var wordsSoFar = 0
        var currentPage = 1
        var maxPage = 1
        var sentenceStart = 0

        fun pageFor(blockPage: Int?): Int {
            if (realPages) {
                if (blockPage != null) currentPage = blockPage
            } else {
                currentPage = wordsSoFar / ReadingPlan.WORDS_PER_PAGE + 1
            }
            if (currentPage > maxPage) maxPage = currentPage
            return currentPage
        }

        for (block in blocks) {
            when (block) {
                is Block.Section -> {
                    val idx = tokens.size
                    val page = pageFor(null)
                    sections.add(SectionInfo(block.title, block.level, idx, page))
                    tokens.add(Token(Kind.SECTION, block.lines.joinToString("\n"), idx, sections.lastIndex, page,
                        level = block.level, lines = block.lines))
                    sentenceStart = idx + 1
                }
                is Block.Img -> {
                    val idx = tokens.size
                    tokens.add(Token(Kind.IMAGE, block.alt, idx, sections.lastIndex.coerceAtLeast(0), pageFor(block.page), ref = block.ref))
                    sentenceStart = idx + 1
                }
                Block.Rule -> {
                    val idx = tokens.size
                    tokens.add(Token(Kind.RULE, "* * *", idx, sections.lastIndex.coerceAtLeast(0), pageFor(null)))
                    sentenceStart = idx + 1
                }
                is Block.Para -> {
                    val words = splitWords(block.text)
                    for ((n, w) in words.withIndex()) {
                        val idx = tokens.size
                        val lastOfParagraph = n == words.lastIndex
                        val endsSentence = lastOfParagraph || endsSentence(w)
                        val page = pageFor(block.page)
                        tokens.add(
                            Token(
                                Kind.WORD, w, sentenceStart, sections.lastIndex.coerceAtLeast(0), page,
                                weight = weight(w, lastOfParagraph), pivot = pivot(w), newParagraph = n == 0,
                            ),
                        )
                        wordsSoFar++
                        if (endsSentence) sentenceStart = idx + 1
                    }
                }
            }
        }

        val wordsBefore = IntArray(tokens.size + 1)
        val weightBefore = FloatArray(tokens.size + 1)
        for (i in tokens.indices) {
            val isWord = tokens[i].kind == Kind.WORD
            wordsBefore[i + 1] = wordsBefore[i] + if (isWord) 1 else 0
            weightBefore[i + 1] = weightBefore[i] + if (isWord) tokens[i].weight else 0f
        }
        return ReadingPlan(book.title, book.author, tokens, sections, maxPage, realPages, wordsBefore, weightBefore)
    }

    /** Splits a paragraph into the strings flashed one at a time. */
    fun splitWords(text: String): List<String> {
        val raw = ArrayList<String>()
        for (chunk in text.trim().split(SPACE)) {
            if (chunk.isEmpty()) continue
            for (piece in chunk.split(DASH_SPLIT)) breakLong(piece, raw)
        }
        // Lone punctuation ("—", "*", "»") sticks to the previous word instead of flashing alone.
        val out = ArrayList<String>(raw.size)
        for (w in raw) {
            if (w.none { it.isLetterOrDigit() } && out.isNotEmpty()) out[out.lastIndex] = out.last() + w
            else out.add(w)
        }
        return out
    }

    private fun breakLong(piece: String, out: MutableList<String>) {
        if (piece.length <= 18) { out.add(piece); return }
        var rest = piece
        // Prefer splitting long compounds and URLs at hyphens/slashes, otherwise hard-wrap.
        while (rest.length > 18) {
            val cut = rest.take(18).lastIndexOfAny(charArrayOf('-', '/', '_', '.')).takeIf { it >= 4 }
            if (cut != null) {
                out.add(rest.substring(0, cut + 1)); rest = rest.substring(cut + 1)
            } else {
                out.add(rest.substring(0, 12) + "-"); rest = rest.substring(12)
            }
        }
        if (rest.isNotEmpty()) out.add(rest)
    }

    /** The letter the eye should lock on: roughly a third into the word, skipping punctuation. */
    fun pivot(word: String): Int {
        val lead = word.indexOfFirst { it.isLetterOrDigit() }
        if (lead < 0) return 0
        val trail = word.length - 1 - word.indexOfLast { it.isLetterOrDigit() }
        val core = word.length - lead - trail
        val offset = when {
            core <= 1 -> 0
            core <= 5 -> 1
            core <= 9 -> 2
            core <= 13 -> 3
            else -> 4
        }
        var p = (lead + offset).coerceAtMost(word.length - 1)
        while (p < word.length - 1 && !word[p].isLetterOrDigit()) p++
        while (p > 0 && !word[p].isLetterOrDigit()) p--
        return p
    }

    private fun stripClosers(w: String): String = w.trimEnd { it in CLOSERS }

    fun endsSentence(word: String): Boolean {
        val s = stripClosers(word)
        if (s.isEmpty()) return false
        return when (s.last()) {
            '!', '?', '…' -> true
            '.' -> {
                if (s.endsWith("...")) return true
                val core = s.trimEnd('.').trimStart { !it.isLetterOrDigit() }
                when {
                    core.length == 1 && core[0].isLetter() && core[0].isUpperCase() -> false // initials
                    core.lowercase() in ABBREVIATIONS -> false
                    core.isNotEmpty() && core.all { it.isDigit() } -> core.length >= 3 // "3." is a list marker
                    else -> true
                }
            }
            else -> false
        }
    }

    fun weight(word: String, endOfParagraph: Boolean): Float {
        var w = 0f
        val letters = word.count { it.isLetterOrDigit() }
        if (letters >= 7) w += minOf(0.5f, 0.06f * (letters - 6))
        if (word.any { it.isDigit() }) w += 0.2f
        val s = stripClosers(word)
        if (s.isNotEmpty()) {
            w += when (s.last()) {
                ',' -> 0.5f
                ';', ':', '—', '–' -> 0.8f
                '!', '?', '…' -> 1.2f
                '.' -> if (endsSentence(word)) 1.2f else 0.2f
                else -> 0f
            }
        }
        if (endOfParagraph) w += 0.8f
        return w
    }
}
