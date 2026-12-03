package app.readyin

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.readyin.data.BookEntry
import app.readyin.data.Bookmark
import app.readyin.data.Library
import app.readyin.data.Settings
import app.readyin.data.SettingsStore
import app.readyin.model.ImageSource
import app.readyin.model.Kind
import app.readyin.model.ReadingPlan
import app.readyin.reader.ReaderController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** An open book: its plan, the controller that plays it, and its bookmarks. */
class ReaderSession(
    val entry: BookEntry,
    val plan: ReadingPlan,
    val controller: ReaderController,
    val images: ImageSource?,
    val bookmarks: MutableStateFlow<List<Bookmark>>,
)

sealed interface OpenState {
    data object Idle : OpenState
    data class Loading(val title: String) : OpenState
    data class Failed(val title: String, val message: String) : OpenState
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    val library = Library(app)

    val settings: StateFlow<Settings> = store.settings

    private val _books = MutableStateFlow<List<BookEntry>>(emptyList())
    val books: StateFlow<List<BookEntry>> = _books.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val _folderName = MutableStateFlow(library.folderName())
    val folderName: StateFlow<String?> = _folderName.asStateFlow()

    private val _open = MutableStateFlow<OpenState>(OpenState.Idle)
    val openState: StateFlow<OpenState> = _open.asStateFlow()

    private val _session = MutableStateFlow<ReaderSession?>(null)
    val session: StateFlow<ReaderSession?> = _session.asStateFlow()

    init { refresh() }

    fun updateSettings(change: Settings.() -> Settings) = store.update(change)

    fun refresh() {
        if (_scanning.value) return
        viewModelScope.launch {
            _scanning.value = true
            try {
                val list = withContext(Dispatchers.IO) { library.scan() }
                _books.value = sorted(list)
                _folderName.value = library.folderName()
                // EPUB titles and covers are read in the background and swapped in afterwards.
                if (withContext(Dispatchers.IO) { library.enrich(list) }) {
                    _books.value = sorted(withContext(Dispatchers.IO) { library.scan() })
                }
            } finally { _scanning.value = false }
        }
    }

    private fun sorted(list: List<BookEntry>) =
        list.sortedWith(compareByDescending<BookEntry> { it.lastRead }.thenBy { it.title.lowercase() })

    fun setFolder(uri: Uri) { library.setFolder(uri); refresh() }

    fun addBooks(uris: List<Uri>, thenOpen: Boolean = false) {
        viewModelScope.launch {
            val added = withContext(Dispatchers.IO) { uris.mapNotNull { runCatching { library.import(it) }.getOrNull() } }
            if (added.isEmpty() && uris.isNotEmpty()) {
                _open.value = OpenState.Failed("", getApplication<Application>().getString(R.string.err_unsupported))
            }
            refresh()
            if (thenOpen) added.firstOrNull()?.let { open(it) }
        }
    }

    fun open(entry: BookEntry) {
        if (_open.value is OpenState.Loading) return
        _open.value = OpenState.Loading(entry.title)
        viewModelScope.launch {
            try {
                val (plan, book) = withContext(Dispatchers.IO) { library.plan(entry) }
                val bookmarks = MutableStateFlow(library.bookmarks(entry.id))
                val start = library.savedIndex(entry.id, plan.tokens.size)
                val controller = ReaderController(
                    plan, viewModelScope, start, { settings.value.toConfig() },
                    onSave = { idx ->
                        library.saveProgress(entry.id, idx, plan.tokens.size)
                        _books.update { l -> l.map { if (it.id == entry.id) it.copy(progress = plan.progress(idx), lastRead = System.currentTimeMillis()) else it } }
                    },
                )
                _session.value = ReaderSession(entry, plan, controller, book.images, bookmarks)
                _open.value = OpenState.Idle
            } catch (e: Throwable) {
                _open.value = OpenState.Failed(entry.title, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun close() {
        _session.value?.let { s ->
            s.controller.stop()
            runCatching { s.images?.close() }
        }
        _session.value = null
        _books.value = sorted(_books.value)
    }

    fun dismissError() { _open.value = OpenState.Idle }

    fun addBookmark() {
        val s = _session.value ?: return
        val i = s.controller.index
        val snippet = if (s.plan.tokens[i].kind == Kind.WORD) s.plan.excerpt(i, 6, 8).text else s.plan.tokens[i].text.replace('\n', ' ')
        val list = (s.bookmarks.value.filter { it.index != i } + Bookmark(i, snippet, System.currentTimeMillis())).sortedBy { it.index }
        s.bookmarks.value = list
        library.saveBookmarks(s.entry.id, list)
    }

    fun removeBookmark(b: Bookmark) {
        val s = _session.value ?: return
        val list = s.bookmarks.value - b
        s.bookmarks.value = list
        library.saveBookmarks(s.entry.id, list)
    }

    fun resetProgress(e: BookEntry) {
        library.forget(e)
        _books.update { l -> l.map { if (it.id == e.id) it.copy(progress = 0f, lastRead = 0L) else it } }
    }

    fun deleteFile(e: BookEntry) {
        viewModelScope.launch { withContext(Dispatchers.IO) { library.delete(e) }; refresh() }
    }

    override fun onCleared() { _session.value?.controller?.stop() }
}
