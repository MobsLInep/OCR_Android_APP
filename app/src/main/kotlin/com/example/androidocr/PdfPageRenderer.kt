package com.example.androidocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfRenderer
import java.io.File

/**
 * Renders PDF pages to Bitmaps using Android's PdfRenderer API at 150 DPI.
 * Handles memory cleanup and page selection.
 */
class PdfPageRenderer(private val context: Context) {

    private val pdfRenderer: PdfRenderer = initPdfRenderer(context)
    private var currentPage = 0

    private fun initPdfRenderer(context: Context): PdfRenderer {
        // Initialize PdfRenderer from assets or internal storage
        val pdfFile = File("ocr.pdf") // Should be provided from UI
        if (!pdfFile.exists()) {
            throw IllegalStateException("PDF file not found")
        }
        return PdfRenderer.open(pdfFile)
    }

    /**
     * Renders specified page to Bitmap (150 DPI).
     * Returns null if memory error or invalid page.
     */
    fun renderPage(page: Int): Bitmap? {
        currentPage = if (page >= 0) page else currentPage
        return try {
            val bitmap = Bitmap.createBitmap(pdfRenderer.pageWidth(currentPage),
                pdfRenderer.pageHeight(currentPage),
                Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            pdfRenderer.drawPage(currentPage, canvas)
            bitmap
        } catch (e: Exception) {
            e.printStackTrace()
            null // Handle error in UI
        }
    }

    fun close() {
        pdfRenderer.close()
    }
}