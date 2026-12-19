package com.collection.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream

/** Prépare une photo pour la base partagée : bien orientée, réduite et compressée (≈ 150 Ko). */
object PhotoTools {
    private const val MAX_BYTES = 600_000 // une entrée Firestore est limitée à 1 Mo

    private const val MAX_DOWNLOAD = 15_000_000

    /**
     * Image choisie dans Google Images (adresse web, ou vignette intégrée « data:…;base64 »),
     * copiée dans un fichier temporaire pour passer ensuite par [compress]. Null si illisible.
     */
    fun fetch(context: Context, url: String): Uri? = runCatching {
        val bytes = when {
            url.startsWith("data:image/") && url.contains(";base64,") ->
                android.util.Base64.decode(url.substringAfter(";base64,"), android.util.Base64.DEFAULT)
            url.startsWith("https://") || url.startsWith("http://") -> {
                val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) CollectionApp")
                }
                if (conn.responseCode != java.net.HttpURLConnection.HTTP_OK) return null
                conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > MAX_DOWNLOAD) return null // pas une simple couverture
                    }
                    out.toByteArray()
                }
            }
            else -> return null // file:, content:, javascript:… : refusés
        }
        val file = java.io.File(context.cacheDir, "photos/picked").apply { parentFile!!.mkdirs(); writeBytes(bytes) }
        Uri.fromFile(file)
    }.getOrNull()

    /** [maxSide] : 1000 px pour une photo d'exemplaire, moins pour une couverture (affichée en petit). */
    fun compress(context: Context, uri: Uri, maxSide: Int = 1000): ByteArray? {
        val MAX_SIDE = maxSide
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // En mode « dimensions seulement », decodeStream renvoie toujours null : on lit outWidth/outHeight.
        val stream = cr.openInputStream(uri) ?: return null
        stream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        // Décodage à une taille proche de la taille finale, pour ne pas saturer la mémoire.
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        var bmp = cr.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null

        val rotation = cr.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f

        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(bmp.width, bmp.height))
        if (rotation != 0f || scale < 1f) {
            val m = Matrix().apply { postScale(scale, scale); postRotate(rotation) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }

        for (quality in intArrayOf(75, 60, 45)) {
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= MAX_BYTES) return out.toByteArray()
        }
        return null
    }
}
