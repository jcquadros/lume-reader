package com.jullie.lume

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.jullie.lume.data.BookType
import com.jullie.lume.data.Library
import com.jullie.lume.ui.EpubReaderScreen
import com.jullie.lume.ui.LibraryScreen
import com.jullie.lume.ui.LumeTheme
import com.jullie.lume.ui.PdfReaderScreen
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val incoming = MutableStateFlow<android.net.Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Library.init(this)
        handle(intent)
        setContent {
            LumeTheme {
                var openId by rememberSaveable { mutableStateOf<String?>(null) }
                LaunchedEffect(Unit) {
                    incoming.collect { uri ->
                        if (uri != null) {
                            incoming.value = null
                            Library.import(uri, persist = true)?.let { openId = it.id }
                        }
                    }
                }
                AnimatedContent(openId, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "nav") { id ->
                    val book = id?.let { Library.get(it) }
                    when {
                        book == null -> LibraryScreen(onOpen = { openId = it.id })
                        book.type == BookType.EPUB -> EpubReaderScreen(book.id, onBack = { openId = null })
                        else -> PdfReaderScreen(book.id, onBack = { openId = null })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        if (i?.action == Intent.ACTION_VIEW) i.data?.let { incoming.value = it }
    }
}
