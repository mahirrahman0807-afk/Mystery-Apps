package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

enum class PdfPageSize(val displayName: String) {
    A4_PORTRAIT("A4 (Portrait)"),
    A4_LANDSCAPE("A4 (Landscape)"),
    FIT_IMAGE("Fit to Image Size")
}

enum class PdfImageScale(val displayName: String) {
    FIT_CENTER("Fit Center (Aspect Ratio)"),
    STRETCH("Stretch (Fill Page)")
}

enum class PdfMargin(val displayName: String, val points: Float) {
    NONE("No Margin", 0f),
    SMALL("Small Margin (15pt)", 15f),
    MEDIUM("Medium Margin (30pt)", 30f),
    LARGE("Large Margin (45pt)", 45f)
}

enum class PdfCompressQuality(val displayName: String, val maxDimension: Int, val jpegQuality: Int) {
    HIGH("High / Sharp (100% Quality)", 3000, 100),
    MEDIUM("Medium / Faster (75% Quality)", 1800, 75),
    LOW("Low / Small Size (50% Quality)", 1000, 50)
}

data class PdfConversionOptions(
    val pageSize: PdfPageSize = PdfPageSize.FIT_IMAGE,
    val imageScale: PdfImageScale = PdfImageScale.FIT_CENTER,
    val margin: PdfMargin = PdfMargin.NONE,
    val compressQuality: PdfCompressQuality = PdfCompressQuality.MEDIUM
)

object PdfConverter {

    @Suppress("DEPRECATION")
    private fun getRotationAngle(context: Context, uri: Uri): Int {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return 0
            val exifInterface = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                ExifInterface(inputStream)
            } else {
                return 0
            }
            val orientation = exifInterface.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            inputStream.close()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (e: Exception) {
            0
        }
    }

    private fun decodeBitmapFromUri(
        context: Context,
        uri: Uri,
        compressQuality: PdfCompressQuality
    ): Bitmap? {
        try {
            val contentResolver = context.contentResolver
            val inputStream = contentResolver.openInputStream(uri) ?: return null

            // 1. Decode bounds to prevent OOM
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeStream(inputStream, null, options)
            inputStream.close()

            val srcWidth = options.outWidth
            val srcHeight = options.outHeight
            if (srcWidth <= 0 || srcHeight <= 0) return null

            // 2. Compute inSampleSize
            var inSampleSize = 1
            while (srcWidth / inSampleSize > compressQuality.maxDimension || 
                   srcHeight / inSampleSize > compressQuality.maxDimension) {
                inSampleSize *= 2
            }

            // 3. Decode actually with downscaling
            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
            }
            val inputStreamDecode = contentResolver.openInputStream(uri) ?: return null
            var decodedBitmap = BitmapFactory.decodeStream(inputStreamDecode, null, decodeOptions) ?: return null
            inputStreamDecode.close()

            // 4. Adjust rotation
            val rotationAngle = getRotationAngle(context, uri)
            if (rotationAngle != 0) {
                val matrix = Matrix().apply {
                    postRotate(rotationAngle.toFloat())
                }
                val rotated = Bitmap.createBitmap(
                    decodedBitmap, 0, 0, decodedBitmap.width, decodedBitmap.height, matrix, true
                )
                if (rotated != decodedBitmap) {
                    decodedBitmap.recycle()
                }
                decodedBitmap = rotated
            }

            // 5. Compress JPG
            val byteArrayOutputStream = ByteArrayOutputStream()
            decodedBitmap.compress(Bitmap.CompressFormat.JPEG, compressQuality.jpegQuality, byteArrayOutputStream)
            val compressedBytes = byteArrayOutputStream.toByteArray()
            val finalBitmap = BitmapFactory.decodeByteArray(compressedBytes, 0, compressedBytes.size)
            
            // Clean up resources immediately
            decodedBitmap.recycle()
            
            return finalBitmap
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
    }

    /**
     * Converts a list of Image URIs to a local PDF file.
     * Triggers callback for progress updates.
     */
    suspend fun convertImagesToPdf(
        context: Context,
        imageUris: List<Uri>,
        outputFileName: String,
        options: PdfConversionOptions,
        onProgress: (currentIndex: Int, total: Int, statusText: String) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        if (imageUris.isEmpty()) return@withContext null

        val pdfDocument = PdfDocument()

        try {
            for (i in imageUris.indices) {
                val uri = imageUris[i]
                onProgress(i, imageUris.size, "Decoding image ${i + 1} of ${imageUris.size}...")

                val bitmap = decodeBitmapFromUri(context, uri, options.compressQuality)
                if (bitmap == null) {
                    onProgress(i, imageUris.size, "Error loading image ${i + 1}. Skipping...")
                    continue
                }

                // Page dimensions
                val pageRectWidth: Int
                val pageRectHeight: Int

                when (options.pageSize) {
                    PdfPageSize.A4_PORTRAIT -> {
                        pageRectWidth = 595 // A4 standard width in points
                        pageRectHeight = 842 // A4 standard height in points
                    }
                    PdfPageSize.A4_LANDSCAPE -> {
                        pageRectWidth = 842
                        pageRectHeight = 595
                    }
                    PdfPageSize.FIT_IMAGE -> {
                        pageRectWidth = bitmap.width
                        pageRectHeight = bitmap.height
                    }
                }

                val marginPts = options.margin.points
                val drawableWidth = pageRectWidth - (marginPts * 2)
                val drawableHeight = pageRectHeight - (marginPts * 2)

                val pageInfo = PdfDocument.PageInfo.Builder(pageRectWidth, pageRectHeight, i + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas

                // Draw configuration
                val destRect: RectF
                if (options.pageSize == PdfPageSize.FIT_IMAGE && options.margin == PdfMargin.NONE) {
                    // Full coverage, no calculations needed
                    destRect = RectF(0f, 0f, pageRectWidth.toFloat(), pageRectHeight.toFloat())
                } else if (options.imageScale == PdfImageScale.STRETCH) {
                    destRect = RectF(marginPts, marginPts, pageRectWidth - marginPts, pageRectHeight - marginPts)
                } else {
                    // FIT_CENTER (Aspect Ratio)
                    val srcAspectRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
                    val dstAspectRatio = drawableWidth / drawableHeight

                    if (srcAspectRatio > dstAspectRatio) {
                        val targetHeight = drawableWidth / srcAspectRatio
                        val top = marginPts + (drawableHeight - targetHeight) / 2f
                        destRect = RectF(marginPts, top, pageRectWidth - marginPts, top + targetHeight)
                    } else {
                        val targetWidth = drawableHeight * srcAspectRatio
                        val left = marginPts + (drawableWidth - targetWidth) / 2f
                        destRect = RectF(left, marginPts, left + targetWidth, pageRectHeight - marginPts)
                    }
                }

                canvas.drawBitmap(bitmap, null, destRect, null)
                pdfDocument.finishPage(page)

                // Recycle bitmap immediately to free native memory
                bitmap.recycle()
            }

            onProgress(imageUris.size, imageUris.size, "Saving PDF document...")

            // Ensure directory exists
            val documentsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
                ?: return@withContext null
            if (!documentsDir.exists()) {
                documentsDir.mkdirs()
            }

            // Create output file
            val sanitizedFileName = if (outputFileName.endsWith(".pdf", ignoreCase = true)) {
                outputFileName
            } else {
                "$outputFileName.pdf"
            }
            val outputFile = File(documentsDir, sanitizedFileName)
            
            FileOutputStream(outputFile).use { fos ->
                pdfDocument.writeTo(fos)
                fos.flush()
            }

            return@withContext outputFile
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext null
        } finally {
            pdfDocument.close()
        }
    }
}
