package com.cinecut.app

import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.Saturation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import java.io.File
import java.util.UUID

data class VideoSegment(
    val id: String = UUID.randomUUID().toString(),
    val startMs: Long,
    val endMs: Long
)

enum class CinematicFilter(val title: String, val contrast: Float, val saturation: Float, val r: Float, val g: Float, val b: Float) {
    NORMAL("Original", 0f, 1f, 1f, 1f, 1f),
    TEAL_ORANGE("Cine Teal", 0.2f, 1.25f, 1.1f, 1.0f, 0.9f),
    MOODY("Moody Dark", 0.35f, 0.7f, 0.9f, 0.95f, 1.05f),
    MONO("Industrial B&W", 0.4f, 0f, 1f, 1f, 1f),
    VINTAGE("Vintage 90s", 0.1f, 0.85f, 1.12f, 1.04f, 0.85f)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Color(0xFF0E0E10), surface = Color(0xFF1A1A1F))) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    CineCutEditorScreen()
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun CineCutEditorScreen() {
    val context = LocalContext.current
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var segments by remember { mutableStateOf<List<VideoSegment>>(emptyList()) }
    var selectedSegmentIndex by remember { mutableIntStateOf(0) }
    var selectedFilter by remember { mutableStateOf(CinematicFilter.NORMAL) }
    var isLetterbox by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }

    val exoPlayer = remember { ExoPlayer.Builder(context).build() }

    val pickVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            videoUri = it
            exoPlayer.setMediaItem(MediaItem.fromUri(it))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            isPlaying = true
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            currentPositionMs = exoPlayer.currentPosition
            if (exoPlayer.duration > 0 && totalDurationMs != exoPlayer.duration) {
                totalDurationMs = exoPlayer.duration
                if (segments.isEmpty()) {
                    segments = listOf(VideoSegment(startMs = 0L, endMs = totalDurationMs))
                }
            }
            isPlaying = exoPlayer.isPlaying
            delay(100)
        }
    }

    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Header Bar
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("CINECUT", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp, letterSpacing = 2.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { pickVideoLauncher.launch("video/*") },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2C2C34))
                ) {
                    Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import")
                }
                Button(
                    enabled = videoUri != null && !isExporting && segments.isNotEmpty(),
                    onClick = {
                        val seg = segments.getOrNull(selectedSegmentIndex) ?: return@Button
                        val uri = videoUri ?: return@Button
                        isExporting = true
                        exportSegment(context, uri, seg, selectedFilter) { success, msg ->
                            isExporting = false
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5D8BF4))
                ) {
                    Text(if (isExporting) "Rendering..." else "Export")
                }
            }
        }

        // Video Preview Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (videoUri == null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.MovieCreation, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(8.dp))
                    Text("Tap Import untuk memilih video", color = Color.Gray)
                }
            } else {
                AndroidView(factory = { ctx -> PlayerView(ctx).apply { player = exoPlayer; useController = false } }, modifier = Modifier.fillMaxSize())
                if (isLetterbox) {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                        Box(modifier = Modifier.fillMaxWidth().height(36.dp).background(Color.Black))
                        Box(modifier = Modifier.fillMaxWidth().height(36.dp).background(Color.Black))
                    }
                }
            }
        }

        // Playback & Tool Controls
        if (videoUri != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() }) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
                Text("${currentPositionMs / 1000}s / ${totalDurationMs / 1000}s", color = Color.LightGray, fontSize = 12.sp)
                FilterChip(
                    selected = isLetterbox,
                    onClick = { isLetterbox = !isLetterbox },
                    label = { Text("2.39:1") }
                )
                Button(
                    onClick = {
                        val pos = currentPositionMs
                        val updated = segments.toMutableList()
                        val idx = updated.indexOfFirst { pos > it.startMs + 500 && pos < it.endMs - 500 }
                        if (idx != -1) {
                            val target = updated[idx]
                            updated.removeAt(idx)
                            updated.add(idx, VideoSegment(startMs = target.startMs, endMs = pos))
                            updated.add(idx + 1, VideoSegment(startMs = pos, endMs = target.endMs))
                            segments = updated
                            Toast.makeText(context, "Video di-Split menjadi ${segments.size} bagian!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2C2C34))
                ) {
                    Icon(Icons.Default.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Split")
                }
                Button(
                    onClick = {
                        if (totalDurationMs > 3000) {
                            val step = totalDurationMs / 3
                            segments = listOf(
                                VideoSegment(startMs = 0, endMs = step),
                                VideoSegment(startMs = step, endMs = step * 2),
                                VideoSegment(startMs = step * 2, endMs = totalDurationMs)
                            )
                            Toast.makeText(context, "AI Auto-Cut: dibagi 3 klip dinamis!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F3B2E))
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF6EE7B7), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("AI Cut", color = Color(0xFF6EE7B7))
                }
            }

            // Timeline Multi-Part Clips
            Text("Timeline Klip (${segments.size} bagian)", color = Color.Gray, fontSize = 12.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().height(54.dp)) {
                itemsIndexed(segments) { index, seg ->
                    val isSelected = index == selectedSegmentIndex
                    Box(
                        modifier = Modifier
                            .width(110.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) Color(0xFF2C3E66) else Color(0xFF232329))
                            .border(2.dp, if (isSelected) Color(0xFF5D8BF4) else Color.Transparent, RoundedCornerShape(8.dp))
                            .clickable {
                                selectedSegmentIndex = index
                                exoPlayer.seekTo(seg.startMs)
                            }
                            .padding(8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Column {
                            Text("Part ${index + 1}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text("${seg.startMs / 1000}s - ${seg.endMs / 1000}s", color = Color.LightGray, fontSize = 10.sp)
                        }
                    }
                }
            }

            // Cinematic Filters
            Text("Filter Cinematic", color = Color.Gray, fontSize = 12.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CinematicFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.title) }
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
private fun exportSegment(
    context: android.content.Context,
    uri: Uri,
    segment: VideoSegment,
    filter: CinematicFilter,
    onDone: (Boolean, String) -> Unit
) {
    val outFile = File(context.cacheDir, "cinecut_${System.currentTimeMillis()}.mp4")
    val clipping = MediaItem.ClippingConfiguration.Builder()
        .setStartPositionMs(segment.startMs)
        .setEndPositionMs(segment.endMs)
        .build()
    val mediaItem = MediaItem.Builder().setUri(uri).setClippingConfiguration(clipping).build()

    val videoEffects = mutableListOf<Effect>()
    if (filter != CinematicFilter.NORMAL) {
        videoEffects.add(Contrast(filter.contrast))
        videoEffects.add(RgbAdjustment.Builder().setRedScale(filter.r).setGreenScale(filter.g).setBlueScale(filter.b).build())
    }

    val editedItem = EditedMediaItem.Builder(mediaItem)
        .setEffects(Effects(emptyList(), videoEffects))
        .build()

    val transformer = Transformer.Builder(context)
        .addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                val saved = saveToGallery(context, outFile)
                onDone(saved, if (saved) "Tersimpan di Galeri/Movies!" else "Gagal menyimpan ke galeri")
            }

            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                onDone(false, "Export gagal: ${exportException.message}")
            }
        })
        .build()

    transformer.start(editedItem, outFile.absolutePath)
}

private fun saveToGallery(context: android.content.Context, file: File): Boolean {
    return try {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/CineCut")
            }
        }
        val destUri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        context.contentResolver.openOutputStream(destUri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        }
        file.delete()
        true
    } catch (e: Exception) {
        false
    }
}