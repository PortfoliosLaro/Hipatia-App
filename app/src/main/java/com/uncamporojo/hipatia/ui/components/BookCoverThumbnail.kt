package com.uncamporojo.hipatia.ui.components

import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.data.local.LocalBookStorageManager
import com.uncamporojo.hipatia.data.network.HipatiaHttpClient
import com.uncamporojo.hipatia.domain.library.LibrarySanitizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private object CoverBitmapCache {
    private const val FAILURE_COOLDOWN_MS = 60_000L
    private val cache = LruCache<String, ImageBitmap>(120)
    private val failedTimestamps = mutableMapOf<String, Long>()

    @Synchronized
    fun get(url: String): ImageBitmap? = cache.get(url)

    @Synchronized
    fun put(url: String, bitmap: ImageBitmap) {
        failedTimestamps.remove(url)
        cache.put(url, bitmap)
    }

    @Synchronized
    fun isInCooldown(url: String): Boolean {
        val failedAt = failedTimestamps[url] ?: return false
        if (System.currentTimeMillis() - failedAt >= FAILURE_COOLDOWN_MS) {
            failedTimestamps.remove(url)
            return false
        }
        return true
    }

    @Synchronized
    fun markFailed(url: String) {
        failedTimestamps[url] = System.currentTimeMillis()
    }
}

/**
 * Portada de libro con carga asíncrona anónima (sin cookies ni credenciales), caché LRU en memoria
 * y respaldo estético de papiro cuando la librería fantasma no incluye miniatura.
 */
@Composable
fun BookCoverThumbnail(
    coverUrl: String?,
    title: String,
    pages: Int,
    fileSizeLabel: String,
    modifier: Modifier = Modifier,
    showFullPagesSuffix: Boolean = false
) {
    val normalizedUrl = coverUrl?.trim()?.let { raw ->
        if (raw.startsWith("http://", ignoreCase = true)) {
            "https://" + raw.substring(7)
        } else {
            raw
        }
    }
    val cleanUrl = normalizedUrl?.takeIf { LibrarySanitizer.isSafeHttpsUrl(it) }
    var loadedBitmap by remember(cleanUrl) {
        mutableStateOf(cleanUrl?.let { CoverBitmapCache.get(it) })
    }

    LaunchedEffect(cleanUrl) {
        if (cleanUrl == null || loadedBitmap != null || CoverBitmapCache.isInCooldown(cleanUrl)) {
            return@LaunchedEffect
        }
        val fetched = withContext(Dispatchers.IO) {
            fetchAnonymousCoverBitmap(cleanUrl)
        }
        if (fetched != null) {
            CoverBitmapCache.put(cleanUrl, fetched)
            loadedBitmap = fetched
        } else {
            CoverBitmapCache.markFailed(cleanUrl)
        }
    }

    val badgeLabel = when {
        pages > 0 && showFullPagesSuffix -> "$pages págs."
        pages > 0 -> "${pages}p"
        fileSizeLabel.isNotBlank() -> fileSizeLabel
        else -> "Ed. Digital"
    }

    val shape = MaterialTheme.shapes.extraSmall
    val chipShape = MaterialTheme.shapes.extraSmall
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        ),
        modifier = modifier
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val bitmap = loadedBitmap
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Portada de $title",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shape)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = chipShape,
                        color = Color.Black.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = chipShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

private const val MAX_COVER_BYTES = 2 * 1024 * 1024 // 2 MB
private const val MAX_COVER_DIM_PX = 768

private fun fetchAnonymousCoverBitmap(url: String): ImageBitmap? {
    if (!LibrarySanitizer.isSafeHttpsUrl(url)) return null
    return try {
        HipatiaHttpClient.executeBinaryStream(
            url = url,
            connectTimeoutMs = 8_000,
            readTimeoutMs = 10_000,
            extraHeaders = mapOf(
                "Accept" to "image/avif,image/webp,image/apng,image/*,*/*;q=0.8"
            )
        ).use { response ->
            if (!response.isSuccessful) return null
            val body = response.body ?: return null
            val out = ByteArrayOutputStream()
            body.byteStream().use { input ->
                val buffer = ByteArray(8192)
                var total = 0
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    total += read
                    if (total > MAX_COVER_BYTES) return null
                    out.write(buffer, 0, read)
                }
            }
            val bytes = out.toByteArray()
            if (bytes.size < 256) return null
            val decoded = LocalBookStorageManager.decodeSampledBitmapFromBytes(
                bytes = bytes,
                maxDimPx = MAX_COVER_DIM_PX
            ) ?: return null
            // Ignorar miniaturas de 1x1 px vacías de algunos espejos
            if (decoded.width <= 4 || decoded.height <= 4) {
                decoded.recycle()
                return null
            }
            decoded.asImageBitmap()
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        null
    }
}
