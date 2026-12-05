package com.example.domain

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.InputStream

object FileNumberImporter {

  fun extractTextFromUri(context: Context, uri: Uri): String? {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri)?.lowercase().orEmpty()
    val pathHint = uri.toString().lowercase()
    val isPdf = mime.contains("pdf") || pathHint.endsWith(".pdf")

    return resolver.openInputStream(uri)?.use { stream ->
      if (isPdf) {
        extractPdfText(context, stream)
      } else {
        stream.bufferedReader().use { it.readText() }
      }
    }
  }

  private fun extractPdfText(context: Context, inputStream: InputStream): String {
    PDFBoxResourceLoader.init(context.applicationContext)
    return PDDocument.load(inputStream).use { document ->
      PDFTextStripper().getText(document)
    }
  }
}
