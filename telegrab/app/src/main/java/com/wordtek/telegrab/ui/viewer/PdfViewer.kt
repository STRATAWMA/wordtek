package com.wordtek.telegrab.ui.viewer

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.wordtek.telegrab.ui.common.EmptyState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Renders a PDF with the platform's own [PdfRenderer] — no third-party parser.
 *
 * [PdfRenderer] allows only one open page at a time per document, so every
 * render goes through a mutex; pages are rendered lazily as they scroll into
 * view rather than all at once, which keeps a 500-page file usable.
 */
@Composable
fun PdfViewer(file: File, modifier: Modifier = Modifier) {
    val session = remember(file.absolutePath) { runCatching { PdfSession(file) }.getOrNull() }

    DisposableEffect(session) {
        onDispose { session?.close() }
    }

    if (session == null || session.pageCount == 0) {
        EmptyState(
            icon = Icons.Default.ErrorOutline,
            title = "PDF tidak bisa dibuka",
            description = "Berkas mungkin rusak atau dilindungi password.",
            modifier = modifier,
        )
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF2B2B2B)),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp),
    ) {
        items((0 until session.pageCount).toList()) { index ->
            PdfPage(session = session, index = index)
        }
    }
}

@Composable
private fun PdfPage(session: PdfSession, index: Int) {
    val bitmap by produceState<Bitmap?>(initialValue = null, session, index) {
        value = withContext(Dispatchers.IO) { session.render(index) }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val current = bitmap
        if (current == null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .background(Color(0xFF3A3A3A)),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
        } else {
            Image(
                bitmap = current.asImageBitmap(),
                contentDescription = "Halaman ${index + 1}",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White),
            )
            Text(
                text = "${index + 1}/${session.pageCount}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
            )
        }
    }
}

/** Owns the file descriptor and serialises page rendering. */
private class PdfSession(file: File) {
    private val descriptor: ParcelFileDescriptor =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(descriptor)
    private val mutex = Mutex()

    val pageCount: Int get() = renderer.pageCount

    suspend fun render(index: Int, targetWidth: Int = 1240): Bitmap? = mutex.withLock {
        runCatching {
            renderer.openPage(index).use { page ->
                val scale = targetWidth.toFloat() / page.width
                val bitmap = Bitmap.createBitmap(
                    targetWidth,
                    (page.height * scale).toInt().coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888,
                )
                // PdfRenderer draws transparent where the page is blank; fill first.
                bitmap.eraseColor(android.graphics.Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }.getOrNull()
    }

    fun close() {
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
    }
}
