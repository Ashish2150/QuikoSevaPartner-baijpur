package com.quikoseva.quikosevapartner.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.quikoseva.quikosevapartner.core.common.AppException
import com.quikoseva.quikosevapartner.core.network.ApiOrigin
import com.quikoseva.quikosevapartner.core.network.PartnerApi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Turns a picked photo (a local `content://` URI) into a URL on the QuikoSeva server. */
interface ImageUploader {
    /** Returns [uri] unchanged when it already points at the server or the web; uploads local photos. */
    suspend fun ensureUploaded(uri: String): String
}

@Singleton
class ApiImageUploader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: PartnerApi,
) : ImageUploader {
    override suspend fun ensureUploaded(uri: String): String {
        if (uri.isBlank()) return uri
        if (uri.startsWith("https://") || uri.startsWith("http://") || uri.startsWith("/")) return ApiOrigin.resolve(uri)
        val bytes = withContext(Dispatchers.IO) { compress(Uri.parse(uri)) }
        val uploaded = request { api.uploadImage(bytes.toRequestBody("image/jpeg".toMediaType())) }
        return ApiOrigin.resolve(uploaded.url)
    }

    /** Downscales and re-encodes as JPEG so uploads stay small (the server accepts up to 5 MB). */
    private fun compress(uri: Uri): ByteArray {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds); Unit }
            ?: throw AppException.Validation("We could not read that photo.")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw AppException.Validation("Choose a valid photo.")
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_EDGE * 2) sample *= 2
        val bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw AppException.Validation("We could not read that photo.")
        val scale = MAX_EDGE.toFloat() / maxOf(bitmap.width, bitmap.height)
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true) else bitmap
        return ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
            out.toByteArray()
        }
    }

    private companion object {
        const val MAX_EDGE = 1600
    }
}
