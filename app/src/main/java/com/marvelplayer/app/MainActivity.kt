package com.marvelplayer.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.content.ComponentName
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.ui.PlayerView

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFE23636),
                    background = Color(0xFF0B0B0F),
                    surface = Color(0xFF14141B),
                    onPrimary = Color.White,
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MarvelplayerScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarvelplayerScreen() {
    val context = LocalContext.current
    val activity = context as Activity
    val repo = remember { MediaRepository(context) }

    var mediaList by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var currentPlaying by remember { mutableStateOf<MediaItem?>(null) }

    val scope = rememberCoroutineScope()
    fun reload() {
        scope.launch {
            mediaList = withContext(Dispatchers.IO) { repo.loadAllMedia() }
        }
    }
    var pendingDelete by remember { mutableStateOf<MediaItem?>(null) }
    var retryDelete by remember { mutableStateOf<MediaItem?>(null) }

    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        } else {
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }
    }

    fun hasPermissions(): Boolean = requiredPermissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    var granted by remember { mutableStateOf(hasPermissions()) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        granted = result.values.all { it }
        if (granted) reload()
    }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        val again = retryDelete
        retryDelete = null
        if (res.resultCode == Activity.RESULT_OK) {
            // Android 10 da ruxsatdan keyin qayta oʻchirish kerak
            if (again != null) deleteDirectly(context, again.uri)
            reload()
        }
    }

    LaunchedEffect(granted) {
        if (granted) {
            reload()
        } else {
            permLauncher.launch(requiredPermissions)
        }
    }

    val filtered = remember(mediaList, selectedTab) {
        when (selectedTab) {
            1 -> mediaList.filter { it.kind == MediaKind.VIDEO }
            2 -> mediaList.filter { it.kind == MediaKind.AUDIO }
            else -> mediaList
        }
    }

    if (currentPlaying != null) {
        PlayerOverlay(
            items = if (currentPlaying!!.kind == MediaKind.AUDIO) {
                filtered.filter { it.kind == MediaKind.AUDIO }
            } else {
                listOf(currentPlaying!!)
            },
            item = currentPlaying!!,
            onClose = { currentPlaying = null }
        )
        return
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Oʻchirilsinmi?") },
            text = { Text(target.title) },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    val req = deleteDirectly(context, target.uri)
                    if (req != null) {
                        retryDelete = target
                        deleteLauncher.launch(req)
                    } else {
                        reload()
                    }
                }) { Text("Oʻchirish") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Bekor qilish") }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Marvelplayer",
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE23636)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF14141B)
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            val tabs = listOf("Barchasi", "Videolar", "MP3")
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color(0xFF14141B),
                contentColor = Color(0xFFE23636)
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title) }
                    )
                }
            }

            if (!granted) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Button(onClick = { permLauncher.launch(requiredPermissions) }) {
                        Text("Fayllarga ruxsat berish")
                    }
                }
            } else if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Media fayllar topilmadi")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { "${it.kind}_${it.id}" }) { item ->
                        MediaRow(
                            item = item,
                            onPlay = { currentPlaying = item },
                            onDelete = {
                                val req = buildDeleteRequest(activity, listOf(item.uri))
                                if (req != null) deleteLauncher.launch(req) else pendingDelete = item
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MediaRow(
    item: MediaItem,
    onPlay: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlay() },
        colors = CardDefaults.cardColors(containerColor = Color(0xFF14141B))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (item.kind == MediaKind.VIDEO) Icons.Default.VideoFile else Icons.Default.MusicNote,
                contentDescription = null,
                tint = Color(0xFFE23636),
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = formatSize(item.sizeBytes) + " • " + formatDuration(item.durationMs),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
            }
            IconButton(onClick = onPlay) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Ijro", tint = Color.White)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "O'chirish", tint = Color(0xFFE23636))
            }
        }
    }
}

@Composable
fun PlayerOverlay(
    items: List<MediaItem>,
    item: MediaItem,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var controller by remember { mutableStateOf<MediaController?>(null) }

    DisposableEffect(item.uri) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            if (!future.isCancelled) {
                val player = future.get()
                val list = items.map {
                    ExoMediaItem.Builder()
                        .setMediaId(it.uri.toString())
                        .setUri(it.uri)
                        .setMediaMetadata(
                            androidx.media3.common.MediaMetadata.Builder().setTitle(it.title).build()
                        )
                        .build()
                }
                val start = items.indexOfFirst { it.uri == item.uri }.coerceAtLeast(0)
                player.setMediaItems(list, start, 0L)
                player.prepare()
                player.play()
                controller = player
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            controller?.stop()
            controller?.clearMediaItems()
            controller = null
            MediaController.releaseFuture(future)
        }
    }

    // Video fonda oʻynab qolmasin, musiqa esa davom etadi
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && item.kind == MediaKind.VIDEO) controller?.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = true
                    controllerShowTimeoutMs = 0
                }
            },
            update = { it.player = controller },
            modifier = Modifier.fillMaxSize()
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
        ) {
            Icon(Icons.Default.Close, contentDescription = "Yopish", tint = Color.White)
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%d:%02d".format(min, sec)
}

private fun formatSize(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) "%.1f MB".format(mb) else "${bytes / 1024} KB"
}
