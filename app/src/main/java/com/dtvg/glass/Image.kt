package com.dtvg.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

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
            androidx.compose.material3.Text(label.take(1), color = androidx.compose.ui.graphics.Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        } else {
            // Build the request once per URL: creating a fresh ImageRequest in every
            // recomposition made Coil see a different model and re-decode the same cover,
            // which was the steady jank after opening the app.
            AsyncImage(
                model = cleaned,
                contentDescription = label,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
