package com.dtvg.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest

/**
 * Stable disk-cache key for a cover/avatar URL. Several platforms append
 * changing query parameters (timestamps, resize tokens) to the same image;
 * keying on the full URL made every refresh miss the disk cache and
 * re-download. The request itself still uses the full URL.
 */
internal fun imageDiskCacheKey(url: String): String = url.substringBefore('?')

/** Remote cover/avatar with local gradient fallback (same fallback idea as upstream NetworkImage + gradient thumb). */
@Composable
fun RemoteImage(
    url: String?,
    fallbackKey: String,
    label: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val cleaned = url?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") || it.startsWith("//") }
        ?.let { if (it.startsWith("//")) "https:$it" else it }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        CoverGradient(fallbackKey, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.01f)))
        if (cleaned == null) {
            // Fallback initial follows the active style's type scale; white on the
            // gradient cover is a legibility colour, kept in both styles.
            if (LocalMiuixStyle.current) {
                top.yukonga.miuix.kmp.basic.Text(
                    label.take(1),
                    color = androidx.compose.ui.graphics.Color.White,
                    style = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.headline1,
                )
            } else {
                androidx.compose.material3.Text(
                    label.take(1),
                    color = androidx.compose.ui.graphics.Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        } else {
            // One stable request per URL, with explicit memory + disk cache
            // policies and a disk key that matches AppState's prefetch, so a
            // prefetched cover/avatar is reused instead of downloaded again.
            // No explicit size: AsyncImage resolves the decode size from the
            // layout constraints, so small avatars do not decode cover-sized
            // bitmaps and covers do not decode the full original.
            val context = LocalContext.current
            val request = remember(cleaned, context) {
                ImageRequest.Builder(context)
                    .data(cleaned)
                    .diskCacheKey(imageDiskCacheKey(cleaned))
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .networkCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = label,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
