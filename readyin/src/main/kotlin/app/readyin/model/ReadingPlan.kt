package app.readyin.model

enum class Kind { WORD, SECTION, IMAGE, RULE }

/**
 * One step of the reading: a word flashed on screen, or a card that stops the flow
 * (chapter/section title, picture, scene break).
 */
class Token(
    val kind: Kind,
    val text: String,
    /** Index of the first token of the sentence this token belongs to. */
    val sentenceStart: Int,
    /** Index into [ReadingPlan.sections] of the section containing this token. */
    val section: Int,
    val page: Int,
    /** Extra time, as a fraction of a base word duration, added after punctuation, long words, ... */
    val weight: Float = 0f,
    /** Index of the pivot letter within [text] (words only). */
    val pivot: Int = 0,
    val ref: String? = null,
    val level: Int = 0,
    val lines: List<String> = emptyList(),
    /** First word of a paragraph (the page view starts a new paragraph here). */
    val newParagraph: Boolean = false,
)

data class SectionInfo(val title: String, val level: Int, val tokenIndex: Int, val page: Int)

class ReadingPlan(
    val title: String,
    val author: String,
    val tokens: List<Token>,
    val sections: List<SectionInfo>,
    val pageCount: Int,
    val realPages: Boolean,
    /** wordsBefore[i] = number of WORD tokens strictly before token i; size = tokens.size + 1. */
    val wordsBefore: IntArray,
    val weightBefore: FloatArray,
) {
    val wordCount: Int get() = wordsBefore[tokens.size]
    val lastIndex: Int get() = tokens.lastIndex

    /** Index of the first token of page [p] (1-based); `pageStart(pageCount + 1)` is the token count. */
    fun pageStart(p: Int): Int = pageStarts[p.coerceIn(1, pageCount + 1)]

    private val pageStarts: IntArray by lazy {
        val starts = IntArray(pageCount + 2)
        var i = 0
        for (p in 1..pageCount + 1) {
            while (i < tokens.size && tokens[i].page < p) i++
            starts[p] = i
        }
        starts
    }

    /** Last token of the sentence containing [i]. */
    fun sentenceEnd(i: Int): Int {
        val s = tokens[i].sentenceStart
        var j = i
        while (j + 1 < tokens.size && tokens[j + 1].sentenceStart == s) j++
        return j
    }

    fun isSentenceStart(i: Int) = tokens[i].sentenceStart == i

    /** The first token of the next sentence after [i], or null at the end. */
    fun nextSentence(i: Int): Int? {
        var j = i + 1
        while (j < tokens.size) {
            if (tokens[j].sentenceStart == j) return j
            j++
        }
        return null
    }

    /** Start of the current sentence, or of the previous one when already at a start. */
    fun previousSentence(i: Int): Int {
        val s = tokens[i].sentenceStart
        return if (s < i || i == 0) s else tokens[i - 1].sentenceStart
    }

    /** Text of the sentence around [i], and the offsets of the current word inside it. */
    fun sentenceText(i: Int): SentenceText? {
        val t = tokens[i]
        if (t.kind != Kind.WORD) return null
        val sb = StringBuilder()
        var from = 0
        var to = 0
        var j = t.sentenceStart
        while (j < tokens.size && tokens[j].kind == Kind.WORD && tokens[j].sentenceStart == t.sentenceStart) {
            if (sb.isNotEmpty()) sb.append(' ')
            if (j == i) from = sb.length
            sb.append(tokens[j].text)
            if (j == i) to = sb.length
            j++
        }
        return SentenceText(sb.toString(), from, to)
    }

    /** Context around a word: up to [before] words before and [after] words after. */
    fun excerpt(i: Int, before: Int = 18, after: Int = 30): SentenceText {
        var start = i
        var n = 0
        while (start > 0 && n < before && tokens[start - 1].kind == Kind.WORD) { start--; n++ }
        val sb = StringBuilder()
        var from = 0
        var to = 0
        var j = start
        n = 0
        while (j < tokens.size && tokens[j].kind == Kind.WORD && n <= before + after) {
            if (sb.isNotEmpty()) sb.append(' ')
            if (j == i) from = sb.length
            sb.append(tokens[j].text)
            if (j == i) to = sb.length
            j++; n++
        }
        return SentenceText(sb.toString(), from, to)
    }

    fun sectionAt(i: Int): SectionInfo? = sections.getOrNull(tokens[i].section)

    fun pageAt(i: Int): Int = tokens[i].page

    fun progress(i: Int): Float = if (tokens.size <= 1) 0f else i.toFloat() / (tokens.size - 1)

    fun wordsLeft(i: Int): Int = wordCount - wordsBefore[i]

    /** Rough reading time left, in seconds, at [wpm] with pacing strength [pacing]. */
    fun secondsLeft(i: Int, wpm: Int, pacing: Float): Int {
        val weights = weightBefore[tokens.size] - weightBefore[i]
        return ((wordsLeft(i) + weights * pacing) * 60f / wpm.coerceAtLeast(1)).toInt()
    }

    companion object {
        const val WORDS_PER_PAGE = 250
    }
}

data class SentenceText(val text: String, val from: Int, val to: Int)
