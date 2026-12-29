package com.example.playmark.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.playmark.ui.theme.*

/**
 * The small picture of a video. While it is being loaded (or if it cannot be had) a dark box with
 * a small play sign is shown. [load] gives the picture: see ThumbnailStore.
 */
@Composable
fun VideoThumbnail(videoId: String, load: suspend (String) -> ImageBitmap?) {
    val image by produceState<ImageBitmap?>(initialValue = null, videoId) { value = load(videoId) }
    Box(
        Modifier.size(width = 64.dp, height = 36.dp).clip(RoundedCornerShape(Corner.small)).background(Surface),
        contentAlignment = Alignment.Center,
    ) {
        val picture = image
        if (picture == null) {
            Text("▶", style = MetadataStyle, color = TextDim)
        } else {
            // The description is empty on purpose: the title next to it says what the video is.
            Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}
