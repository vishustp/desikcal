package com.desikcal.app.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

@Singleton
class ImageCompressor @Inject constructor(
    @ApplicationContext private val context: Context
) {

    suspend fun compress(uri: Uri): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            openInputStream(uri).use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }

            val sampleSize = calculateInSampleSize(
                width = boundsOptions.outWidth,
                height = boundsOptions.outHeight,
                maxDimension = MAX_DIMENSION
            )

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }
            val decoded = openInputStream(uri).use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: error("Could not decode image from URI.")

            val orientation = openInputStream(uri).use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }

            processAndCompress(decoded, orientation)
        }
    }

    suspend fun compressFile(file: File): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeFile(file.absolutePath, boundsOptions)

            val sampleSize = calculateInSampleSize(
                width = boundsOptions.outWidth,
                height = boundsOptions.outHeight,
                maxDimension = MAX_DIMENSION
            )

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
                ?: error("Could not decode image from file.")

            val orientation = ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )

            processAndCompress(decoded, orientation)
        }
    }

    private fun processAndCompress(source: Bitmap, exifOrientation: Int): ByteArray {
        val rotated = applyExifOrientation(source, exifOrientation)
        if (rotated !== source) {
            source.recycle()
        }

        val (targetWidth, targetHeight) = calculateScaledDimensions(
            width = rotated.width,
            height = rotated.height,
            maxDimension = MAX_DIMENSION
        )

        val scaled = if (targetWidth != rotated.width || targetHeight != rotated.height) {
            Bitmap.createScaledBitmap(rotated, targetWidth, targetHeight, true).also {
                if (it !== rotated) rotated.recycle()
            }
        } else {
            rotated
        }

        return try {
            ByteArrayOutputStream().use { output ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
                output.toByteArray()
            }
        } finally {
            scaled.recycle()
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }

        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun openInputStream(uri: Uri): InputStream =
        context.contentResolver.openInputStream(uri)
            ?: error("Unable to open input stream for URI: $uri")

    companion object {
        const val MAX_DIMENSION = 1024
        const val JPEG_QUALITY = 80

        fun calculateInSampleSize(
            width: Int,
            height: Int,
            maxDimension: Int = MAX_DIMENSION
        ): Int {
            var inSampleSize = 1
            val longestEdge = max(width, height)
            if (longestEdge > maxDimension) {
                while ((longestEdge / (inSampleSize * 2)) >= maxDimension) {
                    inSampleSize *= 2
                }
            }
            return inSampleSize
        }

        fun calculateScaledDimensions(
            width: Int,
            height: Int,
            maxDimension: Int = MAX_DIMENSION
        ): Pair<Int, Int> {
            val longestEdge = max(width, height)
            if (longestEdge <= maxDimension || width <= 0 || height <= 0) {
                return width to height
            }
            val scale = maxDimension.toFloat() / longestEdge.toFloat()
            val scaledWidth = (width * scale).roundToInt().coerceAtLeast(1)
            val scaledHeight = (height * scale).roundToInt().coerceAtLeast(1)
            return scaledWidth to scaledHeight
        }
    }
}
