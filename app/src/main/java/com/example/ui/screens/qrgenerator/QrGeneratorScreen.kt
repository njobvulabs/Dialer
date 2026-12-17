package com.example.ui.screens.qrgenerator

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.FloatingTopBar
import com.example.util.QrCodeGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@Composable
fun QrGeneratorScreen(
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("") }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isGenerating by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    fun generate() {
        val text = inputText.trim()
        if (text.isBlank()) {
            status = "Enter text or a URL first"
            qrBitmap = null
            return
        }
        isGenerating = true
        status = null
        try {
            val matrix = QrCodeGenerator.generateMatrix(text)
            if (matrix == null) {
                qrBitmap = null
                status = "Text is too long for this QR generator"
            } else {
                qrBitmap = renderQrBitmap(matrix, cellSize = 16, quietZone = 2)
                status = null
            }
        } catch (_: Throwable) {
            qrBitmap = null
            status = "Could not generate QR code"
        } finally {
            isGenerating = false
        }
    }

    fun save() {
        val bitmap = qrBitmap ?: return
        if (isSaving) return
        isSaving = true
        scope.launch {
            val result = runCatching { saveQrBitmap(context, bitmap) }
            isSaving = false
            result.onSuccess { path ->
                status = "Saved to $path"
                Toast.makeText(context, "QR code saved", Toast.LENGTH_SHORT).show()
            }.onFailure {
                status = "Failed to save QR code"
                Toast.makeText(context, "Failed to save QR code", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        FloatingTopBar {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    "QR Generator",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "Create and save QR codes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Text or URL") },
                placeholder = { Text("Enter text or URL") },
                minLines = 2,
                maxLines = 5
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { generate() },
                    enabled = !isGenerating,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isGenerating) "Generating..." else "Generate")
                }
                OutlinedButton(
                    onClick = { save() },
                    enabled = qrBitmap != null && !isSaving,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isSaving) "Saving..." else "Save")
                }
            }

            status?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            qrBitmap?.let { bitmap ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(8.dp))
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Generated QR code",
                        modifier = Modifier.size(280.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Save stores the QR image in Pictures/NJ-Dialer/QR",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun renderQrBitmap(matrix: Array<BooleanArray>, cellSize: Int, quietZone: Int): Bitmap {
    val modules = matrix.size
    val total = (modules + quietZone * 2) * cellSize
    val bitmap = Bitmap.createBitmap(total, total, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)
    val paint = Paint().apply {
        color = Color.BLACK
        isAntiAlias = false
        style = Paint.Style.FILL
    }
    for (r in 0 until modules) {
        for (c in 0 until modules) {
            if (matrix[r][c]) {
                val left = (c + quietZone) * cellSize.toFloat()
                val top = (r + quietZone) * cellSize.toFloat()
                canvas.drawRect(left, top, left + cellSize, top + cellSize, paint)
            }
        }
    }
    return bitmap
}

private suspend fun saveQrBitmap(context: Context, bitmap: Bitmap): String = withContext(Dispatchers.IO) {
    val name = "QR_${System.currentTimeMillis()}.png"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NJ-Dialer/QR")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create media entry")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) error("Could not write image")
            } ?: error("Could not open output stream")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
        "Pictures/NJ-Dialer/QR"
    } else {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            "NJ-Dialer/QR"
        )
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, name)
        FileOutputStream(file).use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) error("Could not write image")
        }
        "Pictures/NJ-Dialer/QR"
    }
}
