package com.collection.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONObject

/**
 * Photos officielles (BCE) des faces nationales des 2 € courantes,
 * embarquées dans assets/coins avec leurs périodes dans assets/coin_designs.json.
 */
object CoinImages {
    private var designs: Map<String, List<Pair<Int, String>>>? = null
    // Cache limité (~32 Mo) : 600 photos décodées d'un coup satureraient la mémoire.
    private val cache = object : LruCache<String, ImageBitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    private fun designs(context: Context): Map<String, List<Pair<Int, String>>> {
        designs?.let { return it }
        val json = JSONObject(context.assets.open("coin_designs.json").bufferedReader().use { it.readText() })
        val map = json.keys().asSequence().associateWith { country ->
            val arr = json.getJSONArray(country)
            (0 until arr.length()).map { arr.getJSONObject(it).let { o -> o.getInt("from") to o.getString("file") } }
                .sortedBy { it.first }
        }
        designs = map
        return map
    }

    /** Fichier du dessin en vigueur pour ce pays cette année (le plus récent si [year] est nul). */
    fun file(context: Context, countryId: String, year: Int? = null): String? {
        val list = designs(context)[countryId] ?: return null
        if (year == null) return list.lastOrNull()?.second
        return list.lastOrNull { it.first <= year }?.second ?: list.firstOrNull()?.second
    }

    private var commFiles: Set<String>? = null

    /** Photo d'une commémorative (assets/comm/<id>.webp), ou null si la BCE n'en a pas. */
    fun commemoFile(context: Context, id: String): String? {
        val files = commFiles ?: (context.assets.list("comm")?.toSet() ?: emptySet()).also { commFiles = it }
        return "$id.webp".takeIf { it in files }?.let { "comm/$it" }
    }

    private var coverFiles: Set<String>? = null

    /** Couverture d'un livre (assets/covers/<id>.webp), ou null si on n'en a pas. */
    fun coverFile(context: Context, id: String): String? {
        val files = coverFiles ?: (context.assets.list("covers")?.toSet() ?: emptySet()).also { coverFiles = it }
        return "$id.webp".takeIf { it in files }?.let { "covers/$it" }
    }

    fun memory(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, bmp: ImageBitmap) { cache.put(key, bmp) }

    /** Couverture trouvée en ligne (Open Library, Google Books), gardée sur le téléphone après le 1er téléchargement. */
    suspend fun remoteCover(context: Context, url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = "web/$url"
        cache.get(key)?.let { return@withContext it }
        val name = java.security.MessageDigest.getInstance("SHA-1").digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val file = java.io.File(context.cacheDir, "covers/$name.jpg")
        if (!file.exists()) {
            val ok = runCatching {
                file.parentFile!!.mkdirs()
                val tmp = java.io.File(file.path + ".part")
                val conn = java.net.URL(url).openConnection().apply { connectTimeout = 15_000; readTimeout = 30_000 }
                conn.getInputStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
                tmp.renameTo(file)
            }.getOrDefault(false)
            if (!ok) return@withContext null
        }
        BitmapFactory.decodeFile(file.path)?.asImageBitmap()?.also { cache.put(key, it) }
    }

    fun bitmap(context: Context, file: String): ImageBitmap? {
        cache.get(file)?.let { return it }
        val bmp = runCatching {
            context.assets.open(file).use { BitmapFactory.decodeStream(it) }.asImageBitmap()
        }.getOrNull() ?: return null
        cache.put(file, bmp)
        return bmp
    }
}

private val grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * Vraie pièce : en couleur avec un liseré doré si elle est possédée,
 * en noir et blanc et estompée si elle manque. Repli sur la pièce dessinée si pas de photo.
 */
@Composable
fun CoinPhoto(countryId: String, year: Int?, owned: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val file = remember(countryId, year) { CoinImages.file(context, countryId, year) }
    CoinImage(file, owned, modifier)
}

/** Photo d'une pièce commémorative, ou pièce dessinée si elle n'existe pas encore sur le site de la BCE. */
@Composable
fun CommemoPhoto(id: String, owned: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val file = remember(id) { CoinImages.commemoFile(context, id) }
    CoinImage(file, owned, modifier)
}

/**
 * Animation légère d'un élément coché : passage progressif du gris à la couleur (0 -> 1)
 * et petit rebond, uniquement au moment où on le coche (pas en faisant défiler).
 */
@Composable
fun rememberOwnedAnim(owned: Boolean): Pair<Float, Float> {
    val progress by animateFloatAsState(if (owned) 1f else 0f, tween(260), label = "possede")
    val pop = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(owned) }
    LaunchedEffect(owned) {
        if (owned && !previous) {
            pop.snapTo(0.82f)
            pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
        }
        previous = owned
    }
    return progress to pop.value
}

private fun saturation(p: Float): ColorFilter? =
    if (p >= 0.999f) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(p) })

@Composable
private fun CoinImage(file: String?, owned: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val bitmap = remember(file) { file?.let { CoinImages.bitmap(context, it) } }
    val (p, pop) = rememberOwnedAnim(owned)
    val popModifier = Modifier.graphicsLayer { scaleX = pop; scaleY = pop }
    if (bitmap == null) {
        Coin(owned, modifier.then(popModifier))
        return
    }
    val l = lib
    Box(modifier.then(popModifier)) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            colorFilter = saturation(p),
            modifier = Modifier
                .fillMaxSize()
                .then(if (p > 0.5f) Modifier.shadow(6.dp, CircleShape) else Modifier)
                .clip(CircleShape)
                // Les photos ont un fond blanc autour de la pièce : on rogne légèrement.
                .scale(1.04f)
                .alpha(0.38f + 0.62f * p),
        )
        if (p > 0f) {
            Box(Modifier.fillMaxSize().border(2.dp, l.goldBright.copy(alpha = p), CircleShape))
        }
    }
}

/**
 * Couverture d'un livre : en couleur avec un filet doré s'il est possédé,
 * en noir et blanc estompé sinon. Repli sur le petit dos de livre s'il n'y a pas de couverture.
 */
@Composable
fun BookCover(
    id: String,
    owned: Boolean,
    spine: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    coverUrl: String? = null,
    customStamp: Long? = null,
    loadCustom: suspend () -> ImageBitmap? = { null },
) {
    val context = LocalContext.current
    // Priorité : couverture choisie à la main > couverture embarquée > Open Library.
    val asset = remember(id) { CoinImages.coverFile(context, id)?.let { CoinImages.bitmap(context, it) } }
    var bitmap by remember(id, coverUrl, customStamp) {
        mutableStateOf(customStamp?.let { CoinImages.memory("custom/$id/$it") } ?: asset)
    }
    LaunchedEffect(id, coverUrl, customStamp) {
        if (customStamp != null) {
            val key = "custom/$id/$customStamp"
            if (CoinImages.memory(key) != null) return@LaunchedEffect
            loadCustom()?.let { CoinImages.put(key, it); bitmap = it; return@LaunchedEffect }
        }
        if (bitmap == null && !coverUrl.isNullOrBlank()) bitmap = CoinImages.remoteCover(context, coverUrl)
    }
    val shown = bitmap
    val (p, pop) = rememberOwnedAnim(owned)
    val popModifier = Modifier.graphicsLayer { scaleX = pop; scaleY = pop }
    if (shown == null) {
        Box(modifier.then(popModifier), contentAlignment = androidx.compose.ui.Alignment.Center) { SpineIcon(owned, spine) }
        return
    }
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(3.dp)
    Image(
        bitmap = shown,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        colorFilter = saturation(p),
        modifier = modifier
            .then(popModifier)
            .then(if (p > 0.5f) Modifier.shadow(4.dp, shape) else Modifier)
            .clip(shape)
            .then(if (p > 0f) Modifier.border(1.5.dp, lib.goldBright.copy(alpha = p), shape) else Modifier)
            .alpha(0.45f + 0.55f * p),
    )
}

/** Zone tactile rectangulaire autour d'une couverture qui se coche d'un appui. */
@Composable
fun CoverToggle(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(width = 52.dp, height = 68.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) { content() }
}
