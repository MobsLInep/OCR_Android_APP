package com.example.androidocr

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.barteksc.pdfviewer.listener.OnLoadCompleteListener
import com.github.barteksc.pdfviewer.listener.OnPageChangeListener
import com.github.barteksc.pdfviewer.scroll.DefaultScrollHandle
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import java.io.File

/**
 * Main UI Screen (Compose) for PDF OCR.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel
) {
    val context = LocalContext.current

    // State from ViewModel
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val ocrResult by viewModel.ocrResult.collectAsStateWithLifecycle()
    val currentPage by viewModel.currentPage.collectAsStateWithLifecycle()
    val totalPages by viewModel.totalPages.collectAsStateWithLifecycle()
    val ocrProgress by viewModel.ocrProgress.collectAsStateWithLifecycle()

    // PDF URI from picker
    var pdfUri by remember { mutableStateOf<Uri?>(null) }

    // PDF viewer using Accompanist PDF renderer (simple approach)
    var pdfBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Document picker launch
    val pickPdf = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            pdfUri = it
            // Load PDF pages
            viewModel.loadPdf(it.toString())
            // Reset result
            viewModel.ocrResult.value = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Android OCR") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { pickPdf.launch(arrayOf("application/pdf")) },
                containerColor = MaterialTheme.colorScheme.secondary
            ) {
                Text("Open PDF", color = Color.White)
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            // 1) PDF Viewer - use Image for rendered page (or custom PDF viewer)
            // We'll use a simple Image with zoom gestures for current page
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Gray.copy(alpha = 0.2f))
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (pdfBitmap != null) {
                    ZoomableImage(bitmap = pdfBitmap!!)
                } else {
                    Text("Open a PDF to begin", color = Color.Gray)
                }
            }

            // 2) Progress / Processing indicator
            if (uiState.isProcessing) {
                LinearProgressIndicator(
                    progress = { ocrProgress },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            // 3) Extracted text area
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Extracted Text",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    val text = (ocrResult as? OcrResult.Success)?.text
                        ?: (ocrResult as? OcrResult.Error)?.message
                        ?: "No text extracted yet."

                    Text(
                        text = text,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    )
                }
            }

            // 4) Action buttons (copy/share)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                OutlinedButton(
                    onClick = {
                        val txt = (ocrResult as? OcrResult.Success)?.text
                        if (!txt.isNullOrEmpty()) {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("OCR", txt))
                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy")
                    Spacer(Modifier.width(4.dp))
                    Text("Copy")
                }

                OutlinedButton(
                    onClick = {
                        val txt = (ocrResult as? OcrResult.Success)?.text
                        if (!txt.isNullOrEmpty()) {
                            val sendIntent = Intent().apply {
                                action = Intent.ACTION_SEND
                                putExtra(Intent.EXTRA_TEXT, txt)
                                type = "text/plain"
                            }
                            val shareIntent = Intent.createChooser(sendIntent, "Share OCR text")
                            context.startActivity(shareIntent)
                        }
                    }
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Share")
                    Spacer(Modifier.width(4.dp))
                    Text("Share")
                }
            }
        }
    }
}

/**
 * Simple zoomable image using pointer gestures.
 */
@Composable
fun ZoomableImage(bitmap: Bitmap) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = "PDF Page",
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer(
                scaleX = scale,
                scaleY = scale,
                translationX = offsetX,
                translationY = offsetY
            )
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    offsetX += pan.x
                    offsetY += pan.y
                }
            }
    )
}