package com.cinecut.app

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.media.MediaMetadataRetriever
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.RgbAdjustment
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class VideoSegment(
    val id: String = UUID.randomUUID().toString(),
    val startMs: Long,
    val endMs: Long
)

enum class CinematicFilter(
    val title: String,
    val contrast: Float,
    val saturation: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val overlayColor: Long = 0x00000000
) {
    NORMAL("Original", 0f, 1.0f, 1.0f, 1.0f, 1.0f, 0x00000000),
    TEAL_ORANGE("Teal & Orange", 0.25f, 1.3f, 1.15f, 1.0f, 0.85f, 0x22008080),
    MOODY_DARK("Moody Dark", 0.4f, 0.65f, 0.88f, 0.92f, 1.08f, 0x33050B14),
    INDUSTRIAL_BW("Industrial B&W", 0.45f, 0.0f, 1.0f, 1.0f, 1.0f, 0x15111111),
    FILM_NOIR("Film Noir", 0.7f, 0.0f, 1.05f, 1.05f, 1.05f, 0x35000000),
    VINTAGE_90S("Vintage 90s", 0.15f, 0.8f, 1.15f, 1.05f, 0.82f, 0x258B5A2B),
    GOLDEN_HOUR("Golden Hour", 0.2f, 1.35f, 1.25f, 1.08f, 0.75f, 0x28FFA500),
    CYBERPUNK("Cyberpunk", 0.35f, 1.5f, 1.2f, 0.85f, 1.35f, 0x28FF00AA),
    BLADE_RUNNER("Blade Runner", 0.3f, 1.2f, 1.25f, 0.95f, 0.7f, 0x28D2691E),
    MATRIX("Matrix Green", 0.35f, 0.9f, 0.75f, 1.25f, 0.85f, 0x2800FF41),
    BLEACH_BYPASS("Bleach Bypass", 0.55f, 0.45f, 0.95f, 1.0f, 1.02f, 0x22444444),
    KODAK_PORTRA("Kodak Portra", 0.1f, 1.15f, 1.12f, 1.04f, 0.92f, 0x18FFE4C4),
    FUJI_VELVIA("Fuji Velvia", 0.3f, 1.55f, 1.08f, 1.08f, 1.08f, 0x15003366),
    NORDIC_COLD("Nordic Cold", 0.2f, 0.75f, 0.82f, 0.98f, 1.25f, 0x284682B4),
    DESERT_HEAT("Desert Heat", 0.25f, 1.1f, 1.28f, 1.02f, 0.72f, 0x25CD853F),
    MIDNIGHT_BLUE("Midnight Blue", 0.3f, 0.8f, 0.75f, 0.88f, 1.3f, 0x30191970),
    PASTEL_DREAM("Pastel Dream", -0.1f, 0.85f, 1.08f, 1.05f, 1.12f, 0x22FFB6C1),
    EMERALD_FOREST("Emerald Forest", 0.25f, 1.15f, 0.85f, 1.18f, 0.92f, 0x22006400),
    CRIMSON_MOOD("Crimson Mood", 0.3f, 1.2f, 1.32f, 0.82f, 0.85f, 0x258B0000),
    SEPIA_CLASSIC("Sepia Classic", 0.15f, 0.25f, 1.2f, 1.0f, 0.7f, 0x30704214),
    SUMMER_VIBE("Summer Vibe", 0.15f, 1.35f, 1.18f, 1.12f, 0.9f, 0x18FFD700),
    CONCRETE_SAGE("Concrete Sage", 0.2f, 0.6f, 0.92f, 1.06f, 0.98f, 0x22708090)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val darkColors = darkColorScheme(
                primary = Color(0xFF5D8BF4),
                onPrimary = Color.White,
                background = Color(0xFF0A0A0C),
                onBackground = Color.White,
                surface = Color(0xFF1A1A20),
                onSurface = Color.White,
                surfaceVariant = Color(0xFF282832),
                onSurfaceVariant = Color(0xFFE0E0E6)
            )
            MaterialTheme(colorScheme = darkColors) {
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
    val scope = rememberCoroutineScope()

    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var segments by remember { mutableStateOf<List<VideoSegment>>(emptyList()) }
    var selectedSegmentIndex by remember { mutableIntStateOf(0) }
    var selectedFilter by remember { mutableStateOf(CinematicFilter.NORMAL) }
    var isLetterbox by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var splitDurationInput by remember { mutableStateOf("10") }

    val exoPlayer = remember { ExoPlayer.Builder(context).build() }

    val pickVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        uri?.let {
            videoUri = it
            segments = emptyList()
            selectedSegmentIndex = 0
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0C))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "CINECUT",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 18.sp,
                letterSpacing = 2.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { pickVideoLauncher.launch("video/*") },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2D2D38),
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    enabled = videoUri != null && !isExporting && segments.isNotEmpty(),
                    onClick = {
                        val seg = segments.getOrNull(selectedSegmentIndex) ?: return@Button
                        val uri = videoUri ?: return@Button
                        isExporting = true
                        exportSegment(context, uri, seg, selectedFilter) { _, msg ->
                            isExporting = false
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF5D8BF4),
                        contentColor = Color.White,
                        disabledContainerColor = Color(0xFF2B3448),
                        disabledContentColor = Color(0xFF9AA4B2)
                    )
                ) {
                    Text(
                        if (isExporting) "Rendering..." else "Export",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Video Preview Box + Real-Time Filter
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
                    Icon(
                        Icons.Default.MovieCreation,
                        contentDescription = null,
                        tint = Color(0xFFB0B0BA),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Tap Import untuk memilih video", color = Color(0xFFE0E0E6), fontSize = 14.sp)
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                        }
                    },
                    update = { playerView ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val satMatrix = ColorMatrix().apply { setSaturation(selectedFilter.saturation) }
                            val c = 1f + selectedFilter.contrast
                            val t = (1f - c) * 128f
                            val colorMatrix = ColorMatrix(
                                floatArrayOf(
                                    selectedFilter.r * c, 0f, 0f, 0f, t,
                                    0f, selectedFilter.g * c, 0f, 0f, t,
                                    0f, 0f, selectedFilter.b * c, 0f, t,
                                    0f, 0f, 0f, 1f, 0f
                                )
                            )
                            satMatrix.postConcat(colorMatrix)
                            playerView.setRenderEffect(
                                if (selectedFilter == CinematicFilter.NORMAL) null
                                else RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(satMatrix))
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                if (selectedFilter != CinematicFilter.NORMAL && selectedFilter.overlayColor != 0x00000000L) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(selectedFilter.overlayColor))
                    )
                }

                if (isLetterbox) {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                        Box(modifier = Modifier.fillMaxWidth().height(38.dp).background(Color.Black))
                        Box(modifier = Modifier.fillMaxWidth().height(38.dp).background(Color.Black))
                    }
                }
            }
        }

        // Kontrol Editor
        if (videoUri != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() }) {
                            Icon(
                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text(
                            "${currentPositionMs / 1000}s / ${totalDurationMs / 1000}s",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = isLetterbox,
                            onClick = { isLetterbox = !isLetterbox },
                            label = {
                                Text(
                                    "2.39:1",
                                    color = if (isLetterbox) Color.Black else Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color(0xFF282832),
                                selectedContainerColor = Color(0xFFFFFFFF)
                            )
                        )

                        Button(
                            onClick = {
                                val uri = videoUri ?: return@Button
                                val timeUs = currentPositionMs * 1000L
                                scope.launch {
                                    val saved = captureFrameToGallery(context, uri, timeUs)
                                    Toast.makeText(
                                        context,
                                        if (saved) "Screenshot tersimpan di Galeri (Pictures/CineCut)!" else "Gagal mengambil screenshot",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF3E2D5C),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = "Screenshot", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Foto", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }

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
                                    Toast.makeText(context, "Di-Split menjadi ${segments.size} part!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2D2D38),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.ContentCut, contentDescription = "Split", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Split", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Input Durasi Custom (mendukung desimal hingga 0.1 detik)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1A1A20))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Bagi per (detik):", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    OutlinedTextField(
                        value = splitDurationInput,
                        onValueChange = { input ->
                            val cleaned = input.replace(',', '.')
                            if (cleaned.matches(Regex("^\\d*\\.?\\d*$")) && cleaned.length <= 7) {
                                splitDurationInput = cleaned
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        placeholder = { Text("cth: 1.5", color = Color(0xFF8E8E9E), fontSize = 12.sp) },
                        modifier = Modifier.width(88.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF5D8BF4),
                            unfocusedBorderColor = Color(0xFF555566),
                            cursorColor = Color.White
                        ),
                        textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    )
                    Button(
                        onClick = {
                            val sec = splitDurationInput.replace(',', '.').toDoubleOrNull() ?: 0.0
                            val chunkMs = (sec * 1000.0).toLong()
                            if (chunkMs >= 100L && totalDurationMs > 0) {
                                val list = mutableListOf<VideoSegment>()
                                var start = 0L
                                while (start < totalDurationMs) {
                                    val end = minOf(start + chunkMs, totalDurationMs)
                                    list.add(VideoSegment(startMs = start, endMs = end))
                                    start = end
                                }
                                segments = list
                                selectedSegmentIndex = 0
                                Toast.makeText(
                                    context,
                                    "Berhasil dibagi jadi ${list.size} part @ ${sec}d!",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(context, "Minimal durasi 0.1 detik", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF1F4E3D),
                            contentColor = Color(0xFF6EE7B7)
                        )
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Bagi Auto", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Timeline Multi-Part Clips
                Text(
                    "Timeline Klip (${segments.size} bagian)",
                    color = Color(0xFFE0E0E6),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    itemsIndexed(segments) { index, seg ->
                        val isSelected = index == selectedSegmentIndex
                        Box(
                            modifier = Modifier
                                .width(114.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) Color(0xFF28427B) else Color(0xFF22222A))
                                .border(
                                    2.dp,
                                    if (isSelected) Color(0xFF7CA3FF) else Color(0xFF3E3E4C),
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    selectedSegmentIndex = index
                                    exoPlayer.seekTo(seg.startMs)
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Column {
                                Text(
                                    "Part ${index + 1}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    "${String.format("%.1f", seg.startMs / 1000.0)}s - ${String.format("%.1f", seg.endMs / 1000.0)}s",
                                    color = Color(0xFFD6D6E0),
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }

                // 22 Filter Cinematic
                Text(
                    "Filter Cinematic (${CinematicFilter.entries.size} preset) • Aktif: ${selectedFilter.title}",
                    color = Color(0xFFE0E0E6),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CinematicFilter.entries) { filter ->
                        val isSelected = selectedFilter == filter
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedFilter = filter },
                            label = {
                                Text(
                                    filter.title,
                                    color = if (isSelected) Color.Black else Color.White,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color(0xFF25252F),
                                selectedContainerColor = Color(0xFF6EE7B7)
                            )
                        )
                    }
                }
            }
        }
    }
}

private suspend fun captureFrameToGallery(
    context: android.content.Context,
    uri: Uri,
    timeUs: Long
): Boolean = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        val bitmap: Bitmap = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
            ?: return@withContext false

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "cinecut_snap_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/CineCut")
            }
        }
        val destUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return@withContext false
        context.contentResolver.openOutputStream(destUri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
        }
        true
    } catch (e: Exception) {
        false
    } finally {
        retriever.release()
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
        // Gunakan matriks warna 4x4 yang IDENTIK dengan preview di layar
        val satMatrix = ColorMatrix().apply { setSaturation(filter.saturation) }
        val c = 1f + filter.contrast
        val t = (1f - c) * 0.5f // Skala 0..1 untuk OpenGL shader
        val tintMatrix = ColorMatrix(
            floatArrayOf(
                filter.r * c, 0f, 0f, 0f, t,
                0f, filter.g * c, 0f, 0f, t,
                0f, 0f, filter.b * c, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )
        )
        satMatrix.postConcat(tintMatrix)
        val m = satMatrix.array

        // Konversi ColorMatrix (row-major 4x5) ke OpenGL Matrix 4x4 (column-major)
        val glMatrix = floatArrayOf(
            m[0],  m[5],  m[10], m[15],
            m[1],  m[6],  m[11], m[16],
            m[2],  m[7],  m[12], m[17],
            m[4] / 255f, m[9] / 255f, m[14] / 255f, 1f
        )

        videoEffects.add(androidx.media3.effect.RgbMatrix { _, _ -> glMatrix })
    }

    val editedItem = EditedMediaItem.Builder(mediaItem)
        .setEffects(Effects(emptyList(), videoEffects))
        .build()

    val transformer = Transformer.Builder(context)
        .addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                val saved = saveVideoToGallery(context, outFile)
                onDone(saved, if (saved) "Tersimpan di Galeri/Movies/CineCut!" else "Gagal menyimpan ke galeri")
            }

            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                onDone(false, "Export gagal: ${exportException.message}")
            }
        })
        .build()

    transformer.start(editedItem, outFile.absolutePath)
}
private fun saveVideoToGallery(context: android.content.Context, file: File): Boolean {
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
