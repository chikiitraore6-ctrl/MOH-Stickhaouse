package com.example.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.MohCrimson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MAX_STICKER_SEC = 9.5f
private const val MIN_STICKER_SEC = 1f

fun formatSeconds(sec: Float): String {
    val total = sec.roundToInt().coerceAtLeast(0)
    return String.format(java.util.Locale.US, "%d:%02d", total / 60, total % 60)
}

/** Two handles on the video timeline: the sticker is the part between them (at most 9.5 s). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrimRangeSlider(
    totalSec: Float,
    startSec: Float,
    durationSec: Float,
    onChange: (startSec: Float, durationSec: Float) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = totalSec.coerceAtLeast(MIN_STICKER_SEC)
    val endSec = startSec + durationSec
    RangeSlider(
        value = startSec.coerceIn(0f, total)..endSec.coerceIn(0f, total),
        onValueChange = { range ->
            val startMoved = abs(range.start - startSec) > abs(range.endInclusive - endSec)
            var ns = range.start
            var ne = range.endInclusive
            if (ne - ns > MAX_STICKER_SEC) {
                if (startMoved) ne = ns + MAX_STICKER_SEC else ns = ne - MAX_STICKER_SEC
            }
            if (ne - ns < MIN_STICKER_SEC) {
                if (startMoved) ns = ne - MIN_STICKER_SEC else ne = ns + MIN_STICKER_SEC
            }
            ns = ns.coerceIn(0f, total)
            ne = ne.coerceIn(0f, total)
            onChange(ns, (ne - ns).coerceAtLeast(MIN_STICKER_SEC))
        },
        valueRange = 0f..total,
        onValueChangeFinished = onFinished,
        colors = SliderDefaults.colors(
            thumbColor = MohCrimson,
            activeTrackColor = MohCrimson,
        ),
        modifier = modifier,
    )
}

/** Shown right after a video is picked: choose which part (and how long) becomes the sticker. */
@Composable
fun VideoTrimDialog(
    uri: Uri,
    durationMs: Long,
    onConfirm: (startSec: Float, durationSec: Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val totalSec = (durationMs / 1000f).coerceAtLeast(MIN_STICKER_SEC)
    var start by remember { mutableStateOf(0f) }
    var duration by remember { mutableStateOf(minOf(MAX_STICKER_SEC, totalSec)) }
    var committedStart by remember { mutableStateOf(0f) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    val retriever = remember {
        MediaMetadataRetriever().also { r -> runCatching { r.setDataSource(context, uri) } }
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { retriever.release() } }
    }
    LaunchedEffect(committedStart) {
        preview = withContext(Dispatchers.IO) {
            runCatching {
                retriever.getFrameAtTime(
                    (committedStart * 1_000_000f).toLong(),
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                )
            }.getOrNull()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.video_trim_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    preview?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                        )
                    }
                }
                Text(
                    text = stringResource(
                        R.string.video_trim_summary,
                        formatSeconds(start),
                        formatSeconds(start + duration),
                        duration.roundToInt(),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                TrimRangeSlider(
                    totalSec = totalSec,
                    startSec = start,
                    durationSec = duration,
                    onChange = { s, d ->
                        start = s
                        duration = d
                    },
                    onFinished = { committedStart = start },
                )
                Text(
                    text = stringResource(R.string.video_trim_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(start, duration) }) {
                Text(stringResource(R.string.video_trim_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.video_trim_cancel))
            }
        },
    )
}
