package com.kronometro.musik.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kronometro.musik.MusikApplication
import com.kronometro.musik.R
import com.kronometro.musik.data.remote.ApiConfig

@Composable
fun SongArtwork(
    urlPortada: String?,
    tienePortada: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    val resolvedUrl = if (tienePortada) ApiConfig.resolveUrl(urlPortada) else null

    if (resolvedUrl == null) {
        Image(
            painter = painterResource(id = R.drawable.ic_default_cover),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape)
        )
    } else {
        val context = LocalContext.current
        val app = context.applicationContext as MusikApplication
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(resolvedUrl)
                .crossfade(true)
                .build(),
            imageLoader = app.container.networkModule.imageLoader,
            contentDescription = null,
            placeholder = painterResource(id = R.drawable.ic_default_cover),
            error = painterResource(id = R.drawable.ic_default_cover),
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape)
        )
    }
}
