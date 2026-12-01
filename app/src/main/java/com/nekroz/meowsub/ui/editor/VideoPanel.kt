package com.nekroz.meowsub.ui.editor

import android.view.Surface
import androidx.compose.foundation.AndroidExternalSurface
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nekroz.meowsub.R

/**
 * The video beside the waveform, letterboxed on black. Its surface is handed out through
 * [onSurface] (null when it goes away); a tap plays or pauses.
 */
@Composable
fun VideoPanel(
    status: VideoStatus,
    onSurface: (Surface?) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.video_preview)
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        if (status is VideoStatus.Loading || status is VideoStatus.Ready) {
            // Present while loading too: the player can show its first frame as soon as it is ready.
            AndroidExternalSurface(
                if (status is VideoStatus.Ready) Modifier.aspectRatio(status.aspectRatio) else Modifier.fillMaxSize()
            ) {
                onSurface { surface, _, _ ->
                    onSurface(surface)
                    surface.onDestroyed { onSurface(null) }
                }
            }
        }
        when (status) {
            VideoStatus.Loading -> CircularProgressIndicator(Modifier.size(32.dp), color = Color.White)
            is VideoStatus.Failed -> Text(
                stringResource(R.string.video_failed, status.reason),
                modifier = Modifier.padding(8.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
            )
            else -> Unit
        }
        // On top of the surface view, which would otherwise take the touches.
        Box(
            Modifier
                .matchParentSize()
                .clickable(onClick = onTap)
                .semantics { contentDescription = description }
        )
    }
}
