package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

object SyllabusFileReader {

    private const val MAX_SINGLE_FILE_BYTES = 8 * 1024 * 1024 // 8 MB safe inline threshold
    private const val MAX_IMAGE_DIM = 1400

    suspend fun readAttachment(context: Context, uri: Uri): SyllabusAttachmentInput? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        val name = queryDisplayName(context, uri) ?: "syllabus_file"

        when {
            mimeType == "application/pdf" || name.endsWith(".pdf", ignoreCase = true) -> {
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
                if (bytes.size > MAX_SINGLE_FILE_BYTES) {
                    SyllabusAttachmentInput(
                        displayName = name,
                        mimeType = "application/pdf",
                        extractedText = "File '$name' exceeded 8MB inline size limit (${bytes.size / 1024}KB); please split into smaller PDFs or upload key syllabus pages."
                    )
                } else {
                    SyllabusAttachmentInput(
                        displayName = name,
                        mimeType = "application/pdf",
                        pdfBytes = bytes
                    )
                }
            }

            mimeType.startsWith("image/") -> {
                val bitmap = decodeScaledBitmap(context, uri) ?: return@withContext null
                SyllabusAttachmentInput(
                    displayName = name,
                    mimeType = mimeType,
                    bitmap = bitmap
                )
            }

            mimeType.startsWith("text/") || name.endsWith(".txt", ignoreCase = true) || name.endsWith(".md", ignoreCase = true) || name.endsWith(".csv", ignoreCase = true) -> {
                val text = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }?.take(40_000)
                    ?: return@withContext null
                SyllabusAttachmentInput(
                    displayName = name,
                    mimeType = "text/plain",
                    extractedText = text
                )
            }

            else -> {
                // Attempt UTF-8 text read for generic document types
                val raw = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }?.take(25_000)
                if (!raw.isNullOrBlank()) {
                    SyllabusAttachmentInput(
                        displayName = name,
                        mimeType = mimeType,
                        extractedText = raw
                    )
                } else {
                    null
                }
            }
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > MAX_IMAGE_DIM || bounds.outHeight / sampleSize > MAX_IMAGE_DIM) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            // Re-compress slightly if huge to keep payload lean
            val stream = ByteArrayOutputStream()
            rawBitmap.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            val compressedBytes = stream.toByteArray()
            BitmapFactory.decodeByteArray(compressedBytes, 0, compressedBytes.size)
        } catch (_: Exception) {
            null
        }
    }
}
