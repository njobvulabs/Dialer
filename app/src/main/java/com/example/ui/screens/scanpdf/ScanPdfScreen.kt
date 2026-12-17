package com.example.ui.screens.scanpdf

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.ui.MainViewModel
import com.example.ui.components.AppIcons
import com.example.ui.components.FloatingTopBar
import com.example.ui.components.landscapeContentWidth
import com.example.util.PublicDownloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
fun ScanPdfScreen(viewModel: MainViewModel? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val useGlassmorphism = viewModel?.useGlassmorphism?.collectAsState()?.value ?: false
    var pages by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var exporting by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { selected -> if (selected.isNotEmpty()) pages = (pages + selected).distinct() }
    val activity = context as? Activity
    LaunchedEffect(Unit) {
        val intent = activity?.intent
        val uriStr = intent?.getStringExtra("scan_pdf_uri")
        if (!uriStr.isNullOrEmpty()) {
            try {
                val uri = Uri.parse(uriStr)
                pages = (pages + uri).distinct()
                intent.removeExtra("scan_pdf_uri")
            } catch (_: Exception) {}
        }
    }
    fun export() {
        if (pages.isEmpty()) {
            Toast.makeText(context, "Add photos first", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            exporting = true
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val (pdfBytes, skipped) = createPdf(context, pages)
                    if (skipped == pages.size) error("No readable photos")
                    val saved = PublicDownloads.saveBytes(context, "Scans", "scan_${System.currentTimeMillis()}.pdf", pdfBytes, "application/pdf")
                    saved.displayPath to skipped
                }
            }
            withContext(Dispatchers.Main) {
                exporting = false
                result.fold(onSuccess = { (path, skipped) ->
                    val suffix = if (skipped > 0) " ($skipped unreadable photo${if (skipped == 1) "" else "s"} skipped)" else ""
                    Toast.makeText(context, "Saved to $path$suffix", Toast.LENGTH_LONG).show()
                }, onFailure = { Toast.makeText(context, "PDF export failed: ${it.localizedMessage}", Toast.LENGTH_LONG).show() })
            }
        }
    }
    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { if (pages.isNotEmpty() && !exporting) export() },
                icon = { Icon(AppIcons.PictureAsPdf, null) },
                text = { Text("Create PDF") },
                expanded = pages.isNotEmpty() && !exporting
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize()) {
            FloatingTopBar(useGlass = useGlassmorphism) {
                Row {
                    Icon(AppIcons.DocumentScanner, null)
                    Spacer(Modifier.width(10.dp))
                    Text("Scan to PDF", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                }
            }
            Column(
                modifier = Modifier
                    .landscapeContentWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(onClick = { picker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) { Icon(AppIcons.PhotoLibrary, null); Spacer(Modifier.width(8.dp)); Text("Add photos") }
                Text("Select document photos. They are converted locally into a single PDF.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                if (exporting) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (pages.isEmpty()) Text("No photos added yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(pages) { uri ->
                            val bmp = remember(uri) { loadBitmap(context, uri, 512) }
                            Card(Modifier.width(160.dp).height(220.dp)) {
                                if (bmp != null) Image(bitmap = bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun loadBitmap(context: android.content.Context, uri: Uri, maxDimension: Int = 1600): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    if (longest <= 0) return null
    var sample = 1
    while (sample * 2 <= 16 && longest / (sample * 2) >= maxDimension) sample *= 2
    context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}.getOrNull()

private fun createPdf(context: android.content.Context, uris: List<Uri>): Pair<ByteArray, Int> {
    if (uris.isEmpty()) return ByteArray(0) to 0
    val document = PdfDocument()
    var skipped = 0
    try {
        uris.forEachIndexed { index, uri ->
            val bmp = loadBitmap(context, uri)
            if (bmp == null) {
                skipped++
                return@forEachIndexed
            }
            try {
                val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, index + 1).create()
                val page = document.startPage(pageInfo)
                page.canvas.drawBitmap(bmp, 0f, 0f, null)
                document.finishPage(page)
            } finally {
                bmp.recycle()
            }
        }
        val out = ByteArrayOutputStream()
        document.writeTo(out)
        return out.toByteArray() to skipped
    } finally {
        document.close()
    }
}
