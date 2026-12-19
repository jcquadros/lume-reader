package com.jullie.lume.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jullie.lume.data.Book
import com.jullie.lume.data.BookType
import com.jullie.lume.data.Library
import com.jullie.lume.data.ReadStatus
import kotlinx.coroutines.launch
import java.util.Calendar

private enum class SortBy(val label: String) {
    RECENT("Lidos recentemente"), ADDED("Adicionados recentemente"), TITLE("Título (A–Z)"),
    AUTHOR("Autor (A–Z)"), PROGRESS("Progresso")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(onOpen: (Book) -> Unit) {
    val books by Library.books.collectAsState()
    val collections by Library.collections.collectAsState()
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }

    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf("all") }
    var sort by rememberSaveable { mutableStateOf(SortBy.RECENT) }
    var sortMenu by remember { mutableStateOf(false) }
    var addSheet by remember { mutableStateOf(false) }
    var optionsFor by remember { mutableStateOf<String?>(null) }
    var newCollection by remember { mutableStateOf(false) }
    var manageCollection by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    fun runImport(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            var ok = 0
            uris.forEachIndexed { i, u ->
                importing = (i + 1) to uris.size
                if (Library.import(u) != null) ok++
            }
            importing = null
            snack.showSnackbar(
                if (ok == uris.size) "$ok ${if (ok == 1) "livro adicionado" else "livros adicionados"}"
                else "$ok de ${uris.size} adicionados (alguns falharam ou já estavam na estante)"
            )
        }
    }

    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { runImport(it) }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) scope.launch {
            importing = 0 to 0
            val found = Library.scanTree(tree)
            if (found.isEmpty()) { importing = null; snack.showSnackbar("Nenhum EPUB ou PDF nessa pasta") }
            else runImport(found)
        }
    }

    val filtered = remember(books, query, filter, sort) {
        var list = books.asSequence()
        list = when {
            filter == "reading" -> list.filter { it.status == ReadStatus.READING || (it.status == ReadStatus.NONE && it.progress in 0.005f..0.995f) }
            filter == "want" -> list.filter { it.status == ReadStatus.WANT }
            filter == "done" -> list.filter { it.status == ReadStatus.DONE }
            filter == "fav" -> list.filter { it.favorite }
            filter == "epub" -> list.filter { it.type == BookType.EPUB }
            filter == "pdf" -> list.filter { it.type == BookType.PDF }
            filter.startsWith("col:") -> { val c = filter.removePrefix("col:"); list.filter { c in it.collections } }
            else -> list
        }
        if (query.isNotBlank()) {
            val q = query.trim().lowercase()
            list = list.filter { it.title.lowercase().contains(q) || it.author.lowercase().contains(q) || it.fileName.lowercase().contains(q) }
        }
        when (sort) {
            SortBy.RECENT -> list.sortedWith(compareByDescending<Book> { it.lastOpened }.thenByDescending { it.addedAt })
            SortBy.ADDED -> list.sortedByDescending { it.addedAt }
            SortBy.TITLE -> list.sortedBy { it.title.lowercase() }
            SortBy.AUTHOR -> list.sortedBy { it.author.ifBlank { "\uFFFF" }.lowercase() }
            SortBy.PROGRESS -> list.sortedByDescending { it.progress }
        }.toList()
    }
    val continueReading = remember(books) {
        books.filter { it.lastOpened > 0 && it.progress < 0.995f && it.status != ReadStatus.DONE }
            .sortedByDescending { it.lastOpened }.take(10)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        floatingActionButton = {
            if (books.isNotEmpty()) ExtendedFloatingActionButton(
                onClick = { addSheet = true },
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text("Adicionar") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding())) {
            // ---------- cabeçalho ----------
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(greeting(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Sua estante", style = MaterialTheme.typography.headlineMedium)
                }
                IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                    Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, "Buscar")
                }
                Box {
                    IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Ordenar") }
                    DropdownMenu(sortMenu, onDismissRequest = { sortMenu = false }) {
                        SortBy.entries.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s.label) },
                                onClick = { sort = s; sortMenu = false },
                                trailingIcon = { if (s == sort) Icon(Icons.Rounded.Check, null) }
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(searching) {
                TextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text("Título, autor ou arquivo") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            importing?.let { (i, n) ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                    Text(if (n == 0) "Procurando livros na pasta…" else "Importando $i de $n…", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(4.dp))
                    if (n == 0) LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape))
                    else LinearProgressIndicator(progress = { i.toFloat() / n }, modifier = Modifier.fillMaxWidth().clip(CircleShape))
                }
            }

            if (books.isEmpty()) {
                EmptyState(onFiles = { pickFiles.launch(MIMES) }, onFolder = { pickFolder.launch(null) })
                return@Column
            }

            // ---------- filtros ----------
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 6.dp)
            ) {
                val base = listOf("all" to "Todos", "reading" to "Lendo", "want" to "Quero ler", "done" to "Lidos", "fav" to "Favoritos", "epub" to "EPUB", "pdf" to "PDF")
                items(base) { (k, label) -> Chip(label, filter == k) { filter = k } }
                items(collections) { c ->
                    Chip(c, filter == "col:$c", onLong = { manageCollection = c }) { filter = "col:$c" }
                }
                item {
                    FilterChip(
                        selected = false, onClick = { newCollection = true },
                        label = { Text("Coleção") },
                        leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) },
                        shape = CircleShape,
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(108.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (filter == "all" && query.isBlank() && continueReading.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        ContinueReading(continueReading, onOpen)
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "${filtered.size} ${if (filtered.size == 1) "livro" else "livros"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(filtered, key = { it.id }) { b ->
                    Column(
                        Modifier.combinedClickable(onClick = { onOpen(b) }, onLongClick = { optionsFor = b.id })
                    ) {
                        BookCover(b, Modifier.fillMaxWidth().aspectRatio(0.68f))
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text(b.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp)
                                val sub = when {
                                    b.progress >= 0.995f || b.status == ReadStatus.DONE -> "Lido ✓"
                                    b.progress > 0.005f -> "${(b.progress * 100).toInt()}%"
                                    b.author.isNotBlank() -> b.author
                                    else -> "Novo"
                                }
                                Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (b.favorite) Icon(Icons.Rounded.Favorite, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp).padding(top = 2.dp))
                        }
                    }
                }
                if (filtered.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "Nada por aqui ainda.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 40.dp)
                    )
                }
            }
        }
    }

    if (addSheet) ModalBottomSheet(onDismissRequest = { addSheet = false }) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("Adicionar à estante", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            SheetAction(Icons.Rounded.NoteAdd, "Escolher arquivos", "Selecione um ou vários EPUB e PDF") { addSheet = false; pickFiles.launch(MIMES) }
            SheetAction(Icons.Rounded.FolderOpen, "Importar uma pasta inteira", "Procura EPUB e PDF em todas as subpastas") { addSheet = false; pickFolder.launch(null) }
        }
    }

    optionsFor?.let { id ->
        val b = books.firstOrNull { it.id == id }
        if (b == null) optionsFor = null else BookOptionsSheet(b, collections, onOpen = { optionsFor = null; onOpen(b) }, onDismiss = { optionsFor = null })
    }

    if (newCollection) NameDialog("Nova coleção", "", onDismiss = { newCollection = false }) {
        Library.addCollection(it); newCollection = false
    }
    manageCollection?.let { c ->
        var rename by remember { mutableStateOf(false) }
        if (rename) NameDialog("Renomear coleção", c, onDismiss = { manageCollection = null }) {
            Library.renameCollection(c, it); if (filter == "col:$c") filter = "col:${it.trim()}"; manageCollection = null
        } else AlertDialog(
            onDismissRequest = { manageCollection = null },
            title = { Text(c) },
            text = { Text("Os livros continuam na estante, só a coleção é apagada.") },
            confirmButton = { TextButton(onClick = { rename = true }) { Text("Renomear") } },
            dismissButton = {
                TextButton(onClick = { Library.deleteCollection(c); if (filter == "col:$c") filter = "all"; manageCollection = null }) {
                    Text("Apagar", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }
}

val MIMES = arrayOf("application/epub+zip", "application/pdf", "application/octet-stream")

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Bom dia"
    in 12..17 -> "Boa tarde"
    else -> "Boa noite"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Chip(label: String, selected: Boolean, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.clip(CircleShape).combinedClickable(onClick = onClick, onLongClick = onLong)
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp))
    }
}

@Composable
private fun ContinueReading(list: List<Book>, onOpen: (Book) -> Unit) {
    Column {
        Text("Continue lendo", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(list, key = { "c" + it.id }) { b ->
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.width(280.dp).clip(MaterialTheme.shapes.large).clickable { onOpen(b) }
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        BookCover(b, Modifier.width(62.dp).aspectRatio(0.68f), corner = 6.dp, elevation = 3.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(b.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (b.author.isNotBlank()) Text(b.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LinearProgressIndicator(
                                    progress = { b.progress }, modifier = Modifier.weight(1f).height(5.dp).clip(CircleShape),
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    drawStopIndicator = {},
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("${(b.progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun EmptyState(onFiles: () -> Unit, onFolder: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.size(112.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.AutoStories, null, Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary) }
        Spacer(Modifier.height(24.dp))
        Text("Sua estante está vazia", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Adicione seus EPUB e PDF. Os arquivos ficam onde estão, o Lume só organiza e guarda seu progresso.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))
        androidx.compose.material3.Button(onClick = onFiles, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Icon(Icons.Rounded.NoteAdd, null); Spacer(Modifier.width(8.dp)); Text("Escolher arquivos")
        }
        Spacer(Modifier.height(10.dp))
        androidx.compose.material3.OutlinedButton(onClick = onFolder, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Icon(Icons.Rounded.FolderOpen, null); Spacer(Modifier.width(8.dp)); Text("Importar uma pasta")
        }
    }
}

@Composable
private fun SheetAction(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title, fontWeight = FontWeight.SemiBold) },
        supportingContent = { Text(sub) },
        leadingContent = {
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            }
        },
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookOptionsSheet(b: Book, collections: List<String>, onOpen: () -> Unit, onDismiss: () -> Unit) {
    var edit by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var newCol by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                BookCover(b, Modifier.width(56.dp).aspectRatio(0.68f), corner = 6.dp, elevation = 2.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(b.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(b.author, b.type.name, if (b.totalPages > 0) "${b.totalPages} págs." else "").filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { Library.update(b.id) { it.copy(favorite = !it.favorite) } }) {
                    Icon(if (b.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorito", tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Status", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 24.dp))
            Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ReadStatus.WANT, ReadStatus.READING, ReadStatus.DONE).forEach { s ->
                    FilterChip(
                        selected = b.status == s,
                        onClick = { Library.update(b.id) { it.copy(status = if (it.status == s) ReadStatus.NONE else s) } },
                        label = { Text(s.label) },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Coleções", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { newCol = true }) { Icon(Icons.Rounded.CreateNewFolder, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Nova") }
            }
            if (collections.isEmpty()) Text(
                "Crie coleções para separar por assunto, faculdade, trabalho…",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
            collections.forEach { c ->
                val inIt = c in b.collections
                Row(
                    Modifier.fillMaxWidth().clickable {
                        Library.update(b.id) { it.copy(collections = if (inIt) it.collections - c else it.collections + c) }
                    }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = inIt, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                    Text(c)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SheetAction(Icons.Rounded.AutoStories, "Abrir", if (b.progress > 0.005f) "Continuar de ${(b.progress * 100).toInt()}%" else "Começar a ler", onOpen)
            SheetAction(Icons.Rounded.Edit, "Editar título e autor", b.fileName) { edit = true }
            SheetAction(Icons.Rounded.Delete, "Remover da estante", "O arquivo original não é apagado") { confirmDelete = true }
        }
    }
    if (newCol) NameDialog("Nova coleção", "", onDismiss = { newCol = false }) {
        val n = it.trim(); Library.addCollection(n)
        Library.update(b.id) { bk -> if (n in bk.collections) bk else bk.copy(collections = bk.collections + n) }
        newCol = false
    }
    if (edit) {
        var t by remember { mutableStateOf(b.title) }
        var a by remember { mutableStateOf(b.author) }
        AlertDialog(
            onDismissRequest = { edit = false },
            title = { Text("Editar informações") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(t, { t = it }, label = { Text("Título") })
                    OutlinedTextField(a, { a = it }, label = { Text("Autor") })
                }
            },
            confirmButton = { TextButton(onClick = { Library.update(b.id) { it.copy(title = t.trim().ifBlank { it.title }, author = a.trim()) }; edit = false }) { Text("Salvar") } },
            dismissButton = { TextButton(onClick = { edit = false }) { Text("Cancelar") } }
        )
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Remover “${b.title}”?") },
        text = { Text("Sai da estante junto com o progresso. O arquivo no celular continua lá.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDismiss(); Library.remove(b.id) }) { Text("Remover", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } }
    )
}

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var v by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(v, { v = it }, singleLine = true, label = { Text("Nome") }) },
        confirmButton = { TextButton(enabled = v.isNotBlank(), onClick = { onSave(v) }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
