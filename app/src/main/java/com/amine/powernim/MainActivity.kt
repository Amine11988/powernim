package com.amine.powernim

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.media.audiofx.Equalizer
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay

data class AudioTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val durationMs: Long
)

class MainActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private var equalizer: Equalizer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val exoPlayer = ExoPlayer.Builder(this).build().apply {
            addListener(object : Player.Listener {
                override fun onAudioSessionIdChanged(audioSessionId: Int) {
                    setupEqualizer(audioSessionId)
                }
            })
        }
        player = exoPlayer
        setupEqualizer(exoPlayer.audioSessionId)

        setContent {
            PowernimApp(exoPlayer = exoPlayer, equalizer = equalizer)
        }
    }

    private fun setupEqualizer(sessionId: Int) {
        if (sessionId == 0) return
        try {
            equalizer?.release()
            equalizer = Equalizer(0, sessionId).apply { enabled = true }
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        equalizer?.release()
        equalizer = null
        player?.release()
        player = null
        super.onDestroy()
    }
}

@Composable
fun PowernimApp(exoPlayer: ExoPlayer, equalizer: Equalizer?) {
    val context = LocalContext.current
    var tracks by remember { mutableStateOf<List<AudioTrack>>(emptyList()) }
    var currentIndex by remember { mutableStateOf(-1) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var showEq by remember { mutableStateOf(false) }

    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) tracks = loadAudioTracks(context)
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            tracks = loadAudioTracks(context)
        } else {
            launcher.launch(permission)
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            isPlaying = exoPlayer.isPlaying
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(500)
        }
    }

    fun playTrack(index: Int) {
        if (index !in tracks.indices) return
        currentIndex = index
        val track = tracks[index]
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, track.id)
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
        exoPlayer.play()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1015))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("powernim", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = { showEq = !showEq }) {
                Text(if (showEq) "Tracks" else "EQ", color = Color(0xFF8C7AE6))
            }
        }

        if (!hasPermission) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Button(onClick = { launcher.launch(permission) }) {
                    Text("Grant Audio Permission")
                }
            }
        } else if (showEq && equalizer != null) {
            EqualizerPanel(equalizer = equalizer, modifier = Modifier.weight(1f))
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                itemsIndexed(tracks) { idx, track ->
                    val selected = idx == currentIndex
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (selected) Color(0xFF1D2030) else Color.Transparent)
                            .clickable { playTrack(idx) }
                            .padding(vertical = 10.dp, horizontal = 8.dp)
                    ) {
                        Text(
                            text = track.title,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.artist,
                            color = Color(0xFF9AA0B4),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        val currentTrack = tracks.getOrNull(currentIndex)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF161924))
                .padding(12.dp)
        ) {
            Text(
                text = currentTrack?.title ?: "No track selected",
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Slider(
                value = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f,
                onValueChange = { frac ->
                    if (durationMs > 0) exoPlayer.seekTo((frac * durationMs).toLong())
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { if (currentIndex > 0) playTrack(currentIndex - 1) }) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Prev", tint = Color.White)
                }
                FilledIconButton(
                    onClick = {
                        if (exoPlayer.isPlaying) exoPlayer.pause()
                        else if (currentIndex >= 0) exoPlayer.play()
                        else if (tracks.isNotEmpty()) playTrack(0)
                    },
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play/Pause"
                    )
                }
                IconButton(onClick = { if (currentIndex + 1 < tracks.size) playTrack(currentIndex + 1) }) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White)
                }
            }
        }
    }
}

@Composable
fun EqualizerPanel(equalizer: Equalizer, modifier: Modifier = Modifier) {
    val bands = remember { (0 until equalizer.numberOfBands).toList() }
    val range = remember { equalizer.bandLevelRange }
    val minLevel = range[0].toFloat()
    val maxLevel = range[1].toFloat()

    Column(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text("Equalizer", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        bands.forEach { band ->
            val freqKhz = equalizer.getCenterFreq(band.toShort()) / 1000
            var level by remember(band) {
            mutableFloatStateOf(equalizer.getBandLevel(band.toShort()).toFloat())
            }
            Text("$freqKhz Hz", color = Color(0xFFB8BDD0), style = MaterialTheme.typography.bodySmall)
            Slider(
                value = level,
                valueRange = minLevel..maxLevel,
                onValueChange = { newVal ->
                    level = newVal
                    try {
                        equalizer.setBandLevel(band.toShort(), newVal.toInt().toShort())
                    } catch (_: Exception) {
                    }
                }
            )
        }
    }
}

private fun loadAudioTracks(context: android.content.Context): List<AudioTrack> {
    val result = mutableListOf<AudioTrack>()
    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.DURATION
    )
    val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        projection,
        selection,
        null,
        "${MediaStore.Audio.Media.TITLE} ASC"
    )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        while (cursor.moveToNext()) {
            result.add(
                AudioTrack(
                    id = cursor.getLong(idCol),
                    title = cursor.getString(titleCol) ?: "Unknown",
                    artist = cursor.getString(artistCol) ?: "Unknown",
                    durationMs = cursor.getLong(durCol)
                )
            )
        }
    }
    return result
}
