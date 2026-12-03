package app.readyin.model

import java.io.Closeable

/** A structural piece of a document, produced by the format parsers. */
sealed interface Block {
    /**
     * A heading. [level] 0 is a chapter (long pause), 1 is a sub-section (short pause).
     * [rank] is the raw heading rank (h1..h6) when the parser could not decide the level itself;
     * [app.readyin.parse.HeadingLeveler] then derives the level.
     * [lines] is what the title card shows; [title] is the short name used by the sidebar.
     */
    data class Section(val level: Int, val title: String, val lines: List<String> = listOf(title), val rank: Int = 0) : Block

    data class Para(val text: String, val page: Int? = null) : Block

    /** An image; [ref] is resolved by the book's [ImageSource]. */
    data class Img(val ref: String, val alt: String = "", val page: Int? = null) : Block

    /** A scene break (`<hr>`, `* * *`). */
    data object Rule : Block
}

/** Gives access to the pictures a book refers to. */
interface ImageSource : Closeable {
    fun read(ref: String): ByteArray?
    override fun close() {}
}

class ParsedBook(
    val title: String,
    val author: String = "",
    val blocks: List<Block>,
    val coverRef: String? = null,
    val images: ImageSource? = null,
)

/** Raised for files that cannot be turned into readable text. */
class UnsupportedBookException(message: String, cause: Throwable? = null) : Exception(message, cause)
