package app.readyin.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.readyin.AppViewModel
import app.readyin.OpenState
import app.readyin.R
import app.readyin.data.BookEntry
import app.readyin.model.Tokenizer
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(vm: AppViewModel) {
    val books by vm.books.collectAsState()
    val scanning by vm.scanning.collectAsState()
    val folder by vm.folderName.collectAsState()
    val open by vm.openState.collectAsState()
    val settings by vm.settings.collectAsState()
    var showSettings by rememberSaveable { mutableStateOf(false) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(vm::setFolder) }
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.addBooks(it) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Wordmark() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    IconButton(vm::refresh) { Icon(Icons.Rounded.Refresh, stringResource(R.string.refresh)) }
                    IconButton({ pickFolder.launch(null) }) { Icon(Icons.Rounded.FolderOpen, stringResource(R.string.change_folder)) }
                    IconButton({ showSettings = true }) { Icon(Icons.Rounded.Tune, stringResource(R.string.settings)) }
                },
            )
        },
        floatingActionButton = {
            if (books.isNotEmpty()) ExtendedFloatingActionButton(
                onClick = { pickFiles.launch(arrayOf("*/*")) },
                icon = { Icon(Icons.Rounded.Add, null) }, text = { Text(stringResource(R.string.add_book)) },
                containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (books.isEmpty()) {
                EmptyState(scanning, onFolder = { pickFolder.launch(null) }, onAdd = { pickFiles.launch(arrayOf("*/*")) })
            } else {
                BookGrid(vm, books, folder)
            }
            if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter), color = MaterialTheme.colorScheme.primary, trackColor = Color.Transparent)
        }
    }

    when (val o = open) {
        is OpenState.Loading -> AlertDialog(
            onDismissRequest = {}, confirmButton = {},
            title = { Text(stringResource(R.string.opening, o.title), maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = { Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } },
        )
        is OpenState.Failed -> AlertDialog(
            onDismissRequest = vm::dismissError,
            confirmButton = { TextButton(vm::dismissError) { Text(stringResource(R.string.ok)) } },
            title = { Text(stringResource(R.string.open_failed)) },
            text = { Text(listOf(o.title, o.message).filter { it.isNotBlank() }.joinToString("\n")) },
        )
        OpenState.Idle -> Unit
    }
    if (showSettings) SettingsSheet(vm) { showSettings = false }
}

@Composable
fun Wordmark() {
    val primary = MaterialTheme.colorScheme.primary
    Text(
        buildAnnotatedString {
            append("read"); withStyle(SpanStyle(color = primary)) { append("y") }; append("in'")
        },
        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Serif),
    )
}

@Composable
private fun EmptyState(scanning: Boolean, onFolder: () -> Unit, onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        WordCanvas("readyin'", Tokenizer.pivot("readyin'"), MaterialTheme.colorScheme.primary, FontFamily.Serif, 40f, true, Modifier.fillMaxWidth().height(150.dp))
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.empty_body), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onFolder) { Icon(Icons.Rounded.FolderOpen, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.choose_folder)) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onAdd) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.add_book)) }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.app_folder_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun BookGrid(vm: AppViewModel, books: List<BookEntry>, folder: String?) {
    val resume = books.firstOrNull { it.lastRead > 0 && it.progress < 0.995f }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (resume != null) item(span = { GridItemSpan(maxLineSpan) }) { ResumeCard(resume) { vm.open(resume) } }
        if (folder != null) item(span = { GridItemSpan(maxLineSpan) }) {
            Text(stringResource(R.string.folder_hint, folder), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(books, key = { it.id }) { BookCard(vm, it) }
    }
}

@Composable
private fun ResumeCard(book: BookEntry, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(book, Modifier.width(72.dp).aspectRatio(0.68f))
        Column(Modifier.padding(start = 16.dp).weight(1f)) {
            Text(stringResource(R.string.section_reading).uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, letterSpacing = 1.4.sp)
            Text(book.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (book.author.isNotBlank()) Text(book.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { book.progress }, Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                color = MaterialTheme.colorScheme.primary, trackColor = LocalReaderColors.current.guide, gapSize = 0.dp, drawStopIndicator = {},
            )
            Text(stringResource(R.string.percent_read, (book.progress * 100).roundToInt()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookCard(vm: AppViewModel, book: BookEntry) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = { vm.open(book) }, onLongClick = { menu = true })) {
        Box {
            Cover(book, Modifier.fillMaxWidth().aspectRatio(0.68f))
            Text(
                book.ext.uppercase(), style = MaterialTheme.typography.labelSmall, color = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text(stringResource(R.string.remove_progress)) }, { menu = false; vm.resetProgress(book) })
                if (book.uri.scheme == "file") DropdownMenuItem({ Text(stringResource(R.string.delete_file)) }, { menu = false; vm.deleteFile(book) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            when {
                book.progress >= 0.995f -> stringResource(R.string.finished)
                book.lastRead > 0 -> stringResource(R.string.percent_read, (book.progress * 100).roundToInt())
                book.author.isNotBlank() -> book.author
                else -> stringResource(R.string.not_started)
            },
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (book.progress > 0f && book.progress < 0.995f) {
            LinearProgressIndicator(
                progress = { book.progress }, Modifier.padding(top = 6.dp).fillMaxWidth().height(3.dp).clip(CircleShape),
                color = MaterialTheme.colorScheme.primary, trackColor = LocalReaderColors.current.guide, gapSize = 0.dp, drawStopIndicator = {},
            )
        }
    }
}

private val coverTints = listOf(0xFF8C3B3B, 0xFF3B5E8C, 0xFF3F7A5A, 0xFF7A5C2E, 0xFF5B4A8C, 0xFF2F6F73, 0xFF8C4A6E, 0xFF4F5D75)

/** The EPUB cover when there is one, otherwise a typographic placeholder. */
@Composable
private fun Cover(book: BookEntry, modifier: Modifier) {
    val bitmap = remember(book.cover?.path, book.cover?.lastModified()) {
        book.cover?.let { runCatching { android.graphics.BitmapFactory.decodeFile(it.path)?.asImageBitmap() }.getOrNull() }
    }
    val shape = RoundedCornerShape(10.dp)
    if (bitmap != null) {
        Image(bitmap, null, modifier.clip(shape), contentScale = ContentScale.Crop)
    } else {
        val tint = Color(coverTints[(book.id.hashCode() and 0x7fffffff) % coverTints.size])
        Box(modifier.clip(shape).background(tint), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(10.dp)) {
                Text(
                    book.title.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "r", color = Color.White.copy(alpha = 0.92f),
                    fontSize = 44.sp, fontFamily = FontFamily.Serif,
                )
                Box(Modifier.width(24.dp).height(2.dp).background(Color.White.copy(alpha = 0.6f)))
            }
        }
    }
}
