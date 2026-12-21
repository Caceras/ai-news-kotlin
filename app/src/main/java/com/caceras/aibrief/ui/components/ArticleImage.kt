package com.caceras.aibrief.ui.components

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.caceras.aibrief.ui.theme.Motion
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Shape
import com.caceras.aibrief.BuildConfig
import com.caceras.aibrief.data.SingleFlight
import com.caceras.aibrief.ui.theme.Brief
import com.caceras.aibrief.ui.theme.BriefShapes
import java.io.File
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * The pixel size a picture is decoded for: the box it fills, rounded up to a
 * [SIZE_STEP] so slightly different cards share one decoded copy.
 */
data class DecodeSize(val width: Int, val height: Int) {
    /** True when a picture decoded for this size is sharp enough for [other]. */
    fun covers(other: DecodeSize): Boolean = width >= other.width && height >= other.height

    companion object {
        /** Pictures are published at most 1600 px wide, so nothing is ever decoded larger. */
        const val MAX = 1600
        const val SIZE_STEP = 128

        /** The size to decode for a box of [box] pixels, or null before the box has been measured. */
        fun forBox(box: IntSize): DecodeSize? {
            if (box.width <= 0 || box.height <= 0) return null
            fun step(px: Int) = (((px + SIZE_STEP - 1) / SIZE_STEP) * SIZE_STEP).coerceAtMost(MAX)
            return DecodeSize(step(box.width), step(box.height))
        }

        /**
         * The width to decode a [sourceWidth] x [sourceHeight] picture at so it
         * still fills [size] when cropped, never larger than the source.
         */
        fun targetWidth(sourceWidth: Int, sourceHeight: Int, size: DecodeSize): Int {
            // Whole-number maths, rounding up, so the picture never ends a pixel short of the box.
            val forHeight = (size.height.toLong() * sourceWidth + sourceHeight - 1) / sourceHeight
            return maxOf(size.width.toLong(), forHeight).coerceAtMost(sourceWidth.toLong()).toInt()
        }
    }
}

/** A decoded picture and the size it was decoded for. */
class DecodedImage(val bitmap: Bitmap, val size: DecodeSize)

/**
 * Zero-layout-shift image loader with two-tier memory & disk caching and crossfade animation.
 *
 * The disk keeps the downloaded file; memory keeps it decoded only as large as
 * the box showing it. A 1600 px cover drawn as a row thumbnail takes about a
 * fifteenth of the memory it would at full size, so many more pictures stay
 * decoded and scrolling back never waits on the disk.
 */
object ArticleImageCache {
    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt().coerceAtLeast(1024 * 4)
    private val memoryCache = object : LruCache<String, DecodedImage>(maxMemoryKb) {
        override fun sizeOf(key: String, image: DecodedImage): Int {
            return (image.bitmap.byteCount / 1024).coerceAtLeast(1)
        }
    }

    /**
     * Downloads in progress. A cover on a card and the same cover in the story
     * just opened, or a picture used twice on the front page, is fetched once.
     */
    private val downloads = SingleFlight<String, ByteArray?>(CoroutineScope(SupervisorJob() + Dispatchers.IO))

    // Adjacent models often use the same logo. Share the actual bitmap
    // decode as well as the download, including when reading APK assets.
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val decodes = SingleFlight<String, DecodedImage?>(
        CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(3)))

    /** The size each picture was most recently decoded at, so the first frame can find it. */
    private val latestSize = ConcurrentHashMap<String, DecodeSize>()

    private fun memoryKey(url: String, size: DecodeSize) = "${size.width}x${size.height} $url"

    /**
     * The picture most recently decoded for [url], if it is still in memory.
     * Read during composition, before the box is measured, so a story scrolled
     * back into view, or opened from the feed, draws its picture in the first
     * frame instead of flashing the placeholder.
     */
    fun cached(url: String): DecodedImage? {
        if (url.isBlank()) return null
        val size = latestSize[url] ?: return null
        return memoryCache.get(memoryKey(url, size))
    }

    private fun keep(url: String, image: DecodedImage) {
        // Schedule the texture upload before the first frame that needs it.
        image.bitmap.prepareToDraw()
        memoryCache.put(memoryKey(url, image.size), image)
        latestSize[url] = image.size
    }

    /**
     * Gives decoded pictures back when Android asks. Each cover can hold
     * several megabytes, and a backgrounded app that keeps them is among the
     * first the system kills. Disk copies stay, so pictures return quickly.
     */
    fun onTrimMemory(level: Int) {
        val target = trimTarget(level, memoryCache.maxSize()) ?: return
        memoryCache.trimToSize(target)
        if (target == 0) latestSize.clear()
    }

    /** The memory cache size to shrink to for a trim [level], or null to keep it. */
    internal fun trimTarget(level: Int, maxSize: Int): Int? = when {
        level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> 0
        level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> maxSize / 2
        else -> null
    }

    /** Loads [url] decoded for a box of [size]. */
    suspend fun load(context: Context, url: String, size: DecodeSize): DecodedImage? {
        val app = context.applicationContext
        return decodes.run(memoryKey(url, size)) { decode(app, url, size) }
    }

    private suspend fun decode(context: Context, url: String, size: DecodeSize): DecodedImage? {
        if (url.isBlank()) return null

        // 1. Check memory cache (instant 0ms return)
        memoryCache.get(memoryKey(url, size))?.let { return it }

        bundledResourceId(url)?.let { id ->
            return runCatching { decodeResourceSafely(context, id, size) }.getOrNull()
                ?.let { DecodedImage(it, size).also { image -> keep(url, image) } }
        }
        if (!url.startsWith("http")) return null

        // The APK carries published covers under their immutable filenames.
        val prefix = EDITION_MEDIA
        if (url.startsWith(prefix)) {
            val name = url.removePrefix(prefix)
            if (name.matches(Regex("""(logos/)?[a-zA-Z0-9_-]+[.](webp|png|jpg)"""))) {
                runCatching { context.assets.open("covers/$name").use { decodeBytesSafely(it.readBytes(), size) } }
                    .getOrNull()?.let { bitmap ->
                        return DecodedImage(bitmap, size).also { keep(url, it) }
                    }
            }
        }

        // 2. Check disk cache
        val diskCacheDir = File(context.cacheDir, "article_images").apply { if (!exists()) mkdirs() }
        val diskKey = hashKey(url)
        val diskFile = File(diskCacheDir, diskKey)

        if (diskFile.exists() && diskFile.length() in 1..MAX_IMAGE_BYTES) {
            val decoded = runCatching { decodeFileSafely(diskFile, size) }.getOrNull()
            if (decoded != null) {
                diskFile.setLastModified(System.currentTimeMillis())
                val image = DecodedImage(decoded, size)
                keep(url, image)
                return image
            } else {
                runCatching { diskFile.delete() }
            }
        }

        // 3. Network fetch, shared with any other box waiting for the same picture
        return runCatching {
            val bytes = downloads.run(url) {
                download(url)?.also { storeOnDisk(diskCacheDir, diskFile, it) }
            } ?: return@runCatching null
            val bitmap = decodeBytesSafely(bytes, size) ?: return@runCatching null

            val image = DecodedImage(bitmap, size)
            keep(url, image)
            image
        }.getOrNull()
    }

    /**
     * Reads at most [MAX_IMAGE_BYTES] from [url]. The connection is released on
     * every path, including oversized responses and read errors, so scrolling a
     * feed of failing images never leaks sockets.
     */
    private fun download(url: String): ByteArray? {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 7_000
            connection.readTimeout = 7_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "AI-Brief-Android/${BuildConfig.VERSION_NAME}")
            if (connection.responseCode !in 200..299) return null
            if (connection.contentLengthLong > MAX_IMAGE_BYTES) return null

            return connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_IMAGE_BYTES) return null
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Writes through a temporary file and renames it into place, so a process
     * killed mid-write never leaves a truncated image that would later decode
     * as a half-grey picture. Then evicts the least recently used images.
     */
    private fun storeOnDisk(dir: File, target: File, bytes: ByteArray) {
        runCatching {
            val temp = File.createTempFile(target.name, ".part", dir)
            try {
                FileOutputStream(temp).use { it.write(bytes) }
                if (!temp.renameTo(target)) return@runCatching
            } finally {
                if (temp.exists()) temp.delete()
            }
            trimDiskCache(dir, MAX_DISK_CACHE_BYTES)
        }
    }

    /** Keeps the image cache under [maxBytes], deleting the least recently used files first. */
    internal fun trimDiskCache(dir: File, maxBytes: Long) {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return
        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= maxBytes) break
            val size = file.length()
            if (file.delete()) total -= size
        }
    }

    private fun decodeBytesSafely(bytes: ByteArray, size: DecodeSize): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val options = decodeOptions(bounds, size) ?: return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    /**
     * Decodes a bundled illustration at the size it is shown. Read through a
     * raw stream so Android's density scaling never enlarges it first.
     */
    private fun decodeResourceSafely(context: Context, id: Int, size: DecodeSize): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.resources.openRawResource(id).use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = decodeOptions(bounds, size) ?: return null
        return context.resources.openRawResource(id).use { BitmapFactory.decodeStream(it, null, options) }
    }

    private fun decodeFileSafely(file: File, size: DecodeSize): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val options = decodeOptions(bounds, size) ?: return null
        return BitmapFactory.decodeFile(file.absolutePath, options)
    }

    /**
     * Shrinks by whole powers of two while decoding, which is cheap, then
     * scales the rest of the way so the bitmap is just large enough to fill
     * the box without looking soft.
     */
    private fun decodeOptions(bounds: BitmapFactory.Options, size: DecodeSize): BitmapFactory.Options? {
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return null
        // Never larger than the publishing limit on either side, even for an oversized source.
        val longestAllowed = (width.toLong() * DecodeSize.MAX / maxOf(width, height)).toInt()
        val target = minOf(DecodeSize.targetWidth(width, height, size), longestAllowed).coerceAtLeast(1)
        val sample = sampleSize(width, target)
        val sampled = width / sample
        return BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
            if (sampled > target) {
                inScaled = true
                inDensity = sampled
                inTargetDensity = target
            }
        }
    }

    /** The largest power of two that keeps a [width] picture at least [target] wide. */
    internal fun sampleSize(width: Int, target: Int): Int {
        var sample = 1
        while (width / (sample * 2) >= target) sample *= 2
        return sample
    }

    private const val MAX_IMAGE_BYTES = 12L * 1024L * 1024L
    private const val MAX_DISK_CACHE_BYTES = 48L * 1024L * 1024L

    private fun hashKey(url: String): String {
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            val hash = digest.digest(url.toByteArray())
            hash.joinToString("") { "%02x".format(it) }
        }.getOrDefault(url.hashCode().toString())
    }
}

private const val EDITION_MEDIA = "https://raw.githubusercontent.com/Caceras/ai-news-kotlin/main/content/media/"
private const val BUNDLED_PREFIX = "bundled:"

/**
 * The address [AsyncArticleImage] loads a bundled drawable from. Topic
 * illustrations are 1200 px pictures; drawn with `painterResource` each card
 * decoded its own full-size copy on the main thread.
 */
fun bundledArt(resourceId: Int): String = "$BUNDLED_PREFIX$resourceId"

internal fun bundledResourceId(url: String): Int? =
    if (url.startsWith(BUNDLED_PREFIX)) url.removePrefix(BUNDLED_PREFIX).toIntOrNull() else null

@Composable
fun AsyncArticleImage(
    imageUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    aspectRatio: Float? = 16f / 9f,
    fallbackResource: Int? = null,
    shape: Shape = BriefShapes.none,
    /** Show the whole picture, such as a logo, instead of filling the box. */
    fit: Boolean = false,
    fixedSide: Dp? = null,
    placeholderIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    if (imageUrl.isNullOrBlank()) return

    val context = LocalContext.current
    var image by remember(imageUrl) { mutableStateOf(ArticleImageCache.cached(imageUrl)) }
    if (fixedSide != null) {
        // Model marks have a known slot. Cached marks need no measurement
        // callback, animation, extra layer or coroutine during a fling.
        val side = with(LocalDensity.current) { fixedSide.roundToPx() }
        val wanted = DecodeSize.forBox(IntSize(side, side)) ?: return
        if (image?.size?.covers(wanted) != true) {
            LaunchedEffect(imageUrl, wanted) {
                ArticleImageCache.load(context, imageUrl, wanted)?.let { image = it }
            }
        }
        if (image == null && placeholderIcon != null) {
            androidx.compose.material3.Icon(placeholderIcon, null, tint = com.caceras.aibrief.ui.theme.LightBrief.ink)
        }
        image?.bitmap?.let {
            Image(remember(it) { it.asImageBitmap() }, contentDescription, modifier,
                contentScale = if (fit) ContentScale.Fit else ContentScale.Crop)
        }
        return
    }
    var decodeSize by remember { mutableStateOf<DecodeSize?>(null) }
    var failed by remember(imageUrl) { mutableStateOf(false) }
    val bitmap = image?.bitmap

    // Waits for the box to be measured, then decodes for its size. A picture
    // already decoded at least that large is kept as it is.
    LaunchedEffect(imageUrl) {
        // Observing measurements here avoids recomposing every cached
        // thumbnail and logo after its first layout.
        snapshotFlow { decodeSize }.filterNotNull().collectLatest { wanted ->
            if (image?.size?.covers(wanted) == true) return@collectLatest
            val loaded = ArticleImageCache.load(context, imageUrl, wanted)
            if (loaded != null) image = loaded
            failed = loaded == null && image == null
        }
    }

    // Bundled covers are local. Draw them as soon as they are decoded,
    // without blending a full-screen layer over several startup frames.
    val fade = remember(imageUrl) { !fit && bitmap == null && !imageUrl.startsWith(BUNDLED_PREFIX) &&
        !imageUrl.startsWith(EDITION_MEDIA) }
    val opacity = if (fade) animateFloatAsState(
        targetValue = if (bitmap != null) 1f else 0f,
        animationSpec = tween(durationMillis = Motion.imageMillis, easing = FastOutSlowInEasing),
        label = "imageCrossfade",
    ) else null

    // The Box always reserves the exact aspect ratio to prevent ANY layout shift during loading
    Box(
        modifier = modifier
            .then(if (aspectRatio != null) Modifier.fillMaxWidth().aspectRatio(aspectRatio) else Modifier)
            .onSizeChanged { decodeSize = DecodeSize.forBox(it) }
            .clip(shape)
            .then(if (fit) Modifier else Modifier.background(Brief.colors.placeholder)),
    ) {
        // A topic picture is a fallback, never a temporary frame of a
        // different illustration while the actual cover is being decoded.
        if (fallbackResource != null && failed && bitmap == null) {
            AsyncArticleImage(bundledArt(fallbackResource), contentDescription, Modifier.fillMaxSize(),
                aspectRatio = null)
        }
        bitmap?.let {
            Image(
                bitmap = remember(it) { it.asImageBitmap() },
                contentDescription = contentDescription,
                contentScale = if (fit) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (opacity == null) Modifier else Modifier.graphicsLayer { alpha = opacity.value }),
            )
        }
    }
}
