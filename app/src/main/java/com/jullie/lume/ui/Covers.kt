package com.jullie.lume.ui

import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jullie.lume.data.Book
import com.jullie.lume.data.Library
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val coverCache = object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

private val palettes = listOf(
    listOf(Color(0xFFC4553B), Color(0xFF8E2F1F)),
    listOf(Color(0xFF4F7A57), Color(0xFF2B4A32)),
    listOf(Color(0xFF3E5C88), Color(0xFF1F3250)),
    listOf(Color(0xFF8A5A9E), Color(0xFF4E2D5E)),
    listOf(Color(0xFFD08F3A), Color(0xFF8A5214)),
    listOf(Color(0xFF2F7D82), Color(0xFF184A4E)),
    listOf(Color(0xFF6E5D52), Color(0xFF3A2F28)),
)

@Composable
fun BookCover(book: Book, modifier: Modifier = Modifier, corner: Dp = 10.dp, elevation: Dp = 6.dp) {
    val path = book.coverPath
    val img by produceState<ImageBitmap?>(initialValue = path?.let { coverCache.get(it) }, path) {
        if (path != null && value == null) {
            value = withContext(Dispatchers.IO) {
                Library.decodeSampled(File(path), 360)?.asImageBitmap()?.also { coverCache.put(path, it) }
            }
        }
    }
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .shadow(elevation, shape, clip = false)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        val bmp = img
        if (bmp != null) {
            Image(bmp, contentDescription = book.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            val p = palettes[(book.title.hashCode() and 0x7fffffff) % palettes.size]
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(p))) {
                // lombada
                Box(Modifier.fillMaxSize().padding(start = 6.dp).width(2.dp).background(Color.White.copy(alpha = 0.15f)))
                Column(Modifier.fillMaxSize().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f))
                    Text(
                        book.title,
                        color = Color.White,
                        fontFamily = Serif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(Modifier.padding(vertical = 8.dp).width(24.dp).height(1.dp).background(Color.White.copy(alpha = 0.6f)))
                    if (book.author.isNotBlank()) Text(
                        book.author, color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Box(Modifier.weight(1f))
                }
            }
        }
        // selo do tipo
        Text(
            book.type.name,
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 5.dp, vertical = 2.dp)
        )
        if (book.progress > 0.005f) {
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp)
                    .background(Color.Black.copy(alpha = 0.35f))
            ) {
                Box(Modifier.fillMaxWidth(book.progress.coerceIn(0f, 1f)).height(4.dp).background(MaterialTheme.colorScheme.primary))
            }
        }
    }
}
