package com.leemcut.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.leemcut.app.data.DeviceMediaItem
import com.leemcut.app.data.MediaRepository
import com.leemcut.app.ui.theme.LeemColors
import kotlinx.coroutines.launch
import java.util.Locale

fun requiredMediaPermissions(): Array<String> {
    val list = mutableListOf<String>()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        list.add(Manifest.permission.READ_MEDIA_VIDEO)
        list.add(Manifest.permission.READ_MEDIA_IMAGES)
        list.add(Manifest.permission.READ_MEDIA_AUDIO)
    } else {
        list.add(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    list.add(Manifest.permission.CAMERA)
    list.add(Manifest.permission.RECORD_AUDIO)
    return list.toTypedArray()
}

fun hasGalleryPermission(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED)
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }
}

@Composable
fun MediaPickerScreen(
    title: String = "Select Photos & Videos",
    onBack: () -> Unit,
    onConfirmSelection: (List<DeviceMediaItem>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mediaRepo = remember { MediaRepository(context) }

    var hasAccess by remember { mutableStateOf(hasGalleryPermission(context)) }
    var hasCamera by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var hasMic by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var filterMode by remember { mutableIntStateOf(0) } // 0=All, 1=Videos, 2=Photos
    var allMedia by remember { mutableStateOf<List<DeviceMediaItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    val selectedItems = remember { mutableStateListOf<DeviceMediaItem>() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasAccess = hasGalleryPermission(context)
        hasCamera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    val systemPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(20)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val picked = uris.mapIndexed { idx, uri ->
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val isVideo = mediaRepo.isVideoUri(uri)
                    val dur = if (isVideo) mediaRepo.readDurationMs(uri, 5000L) else 3000L
                    DeviceMediaItem(
                        id = System.currentTimeMillis() + idx,
                        uri = uri,
                        name = uri.lastPathSegment?.substringAfterLast('/') ?: if (isVideo) "Video ${idx + 1}" else "Photo ${idx + 1}",
                        isVideo = isVideo,
                        durationMs = dur,
                        dateAddedSec = System.currentTimeMillis() / 1000L
                    )
                }
                onConfirmSelection(picked)
            }
        }
    }

    // Request permissions immediately when gallery opens if not granted
    LaunchedEffect(Unit) {
        if (!hasAccess || !hasCamera || !hasMic) {
            permissionLauncher.launch(requiredMediaPermissions())
        }
    }

    LaunchedEffect(hasAccess) {
        if (hasAccess) {
            isLoading = true
            allMedia = mediaRepo.loadAllMedia()
            isLoading = false
        }
    }

    val filteredMedia = remember(allMedia, filterMode) {
        when (filterMode) {
            1 -> allMedia.filter { it.isVideo }
            2 -> allMedia.filter { !it.isVideo }
            else -> allMedia
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LeemColors.Background)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = LeemColors.TextPrimary)
                }
                Text(title, style = MaterialTheme.typography.titleLarge, color = LeemColors.TextPrimary)
            }
            TextButton(onClick = {
                systemPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            }) {
                Icon(Icons.Default.FolderOpen, null, tint = LeemColors.Mint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Browse", color = LeemColors.Mint, fontSize = 12.sp)
            }
        }

        // Permission status chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PermissionBadge(Icons.Default.Image, "Gallery", hasAccess) {
                permissionLauncher.launch(requiredMediaPermissions())
            }
            PermissionBadge(Icons.Default.CameraAlt, "Camera", hasCamera) {
                permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
            }
            PermissionBadge(Icons.Default.Mic, "Mic", hasMic) {
                permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            }
        }

        // Filter Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All" to 0, "Videos" to 1, "Photos" to 2).forEach { (label, mode) ->
                FilterChip(
                    selected = filterMode == mode,
                    onClick = { filterMode = mode },
                    label = { Text(label, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = LeemColors.Mint,
                        selectedLabelColor = Color(0xFF042219)
                    )
                )
            }
        }

        // Gallery Grid
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (!hasAccess) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.Videocam, null, tint = LeemColors.Mint, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Allow Gallery, Camera & Mic access to import your photos and videos.",
                        color = LeemColors.TextPrimary,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { permissionLauncher.launch(requiredMediaPermissions()) },
                        colors = ButtonDefaults.buttonColors(containerColor = LeemColors.Mint, contentColor = Color(0xFF042219))
                    ) {
                        Text("Allow Access", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = {
                        systemPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    }) {
                        Text("Or open System Gallery Picker", color = LeemColors.Sky)
                    }
                }
            } else if (isLoading) {
                Text(
                    "Loading gallery...",
                    color = LeemColors.TextMuted,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else if (filteredMedia.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("No media found in this folder.", color = LeemColors.TextMuted)
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            systemPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LeemColors.Mint, contentColor = Color(0xFF042219))
                    ) {
                        Text("Open System Picker", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredMedia, key = { "${it.isVideo}_${it.id}" }) { item ->
                        val orderIdx = selectedItems.indexOfFirst { it.id == item.id && it.isVideo == item.isVideo }
                        val isSelected = orderIdx >= 0
                        MediaGridTile(
                            item = item,
                            mediaRepo = mediaRepo,
                            selectionNumber = if (isSelected) orderIdx + 1 else null,
                            onToggle = {
                                if (selectedItems.any { it.id == item.id && it.isVideo == item.isVideo }) {
                                    selectedItems.removeAll { it.id == item.id && it.isVideo == item.isVideo }
                                } else {
                                    selectedItems.add(item)
                                }
                            }
                        )
                    }
                }
            }
        }

        // Bottom Confirm Bar
        Surface(color = LeemColors.Surface, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (selectedItems.isEmpty()) "Tap clips to select"
                    else "${selectedItems.size} selected",
                    color = LeemColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Button(
                    onClick = { onConfirmSelection(selectedItems.toList()) },
                    enabled = selectedItems.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LeemColors.Mint,
                        contentColor = Color(0xFF042219)
                    )
                ) {
                    Text(
                        text = if (selectedItems.isEmpty()) "Add" else "Add (${selectedItems.size})",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (granted) LeemColors.MintDim else LeemColors.SurfaceElevated,
        border = BorderStroke(1.dp, if (granted) LeemColors.Mint else LeemColors.Border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, null, tint = if (granted) LeemColors.Mint else LeemColors.Amber, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, fontSize = 10.sp, color = LeemColors.TextPrimary)
            if (granted) {
                Spacer(Modifier.width(3.dp))
                Icon(Icons.Default.Check, null, tint = LeemColors.Mint, modifier = Modifier.size(11.dp))
            }
        }
    }
}

@Composable
private fun MediaGridTile(
    item: DeviceMediaItem,
    mediaRepo: MediaRepository,
    selectionNumber: Int?,
    onToggle: () -> Unit
) {
    var thumb by remember(item.id, item.isVideo) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.id, item.isVideo) {
        thumb = mediaRepo.loadThumbnail(item)
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .background(LeemColors.SurfaceElevated)
            .border(
                width = if (selectionNumber != null) 2.5.dp else 0.dp,
                color = if (selectionNumber != null) LeemColors.Mint else Color.Transparent,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onToggle)
    ) {
        val bmp = thumb
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                if (item.isVideo) Icons.Default.Videocam else Icons.Default.Image,
                contentDescription = null,
                tint = LeemColors.TextMuted,
                modifier = Modifier.align(Alignment.Center).size(26.dp)
            )
        }

        // Video duration badge
        if (item.isVideo) {
            val sec = item.durationMs / 1000L
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(10.dp))
                    Text(
                        text = String.format(Locale.US, "%d:%02d", sec / 60, sec % 60),
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Selection number circle
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(if (selectionNumber != null) LeemColors.Mint else Color.Black.copy(alpha = 0.45f))
                .border(1.5.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selectionNumber != null) {
                Text(
                    text = selectionNumber.toString(),
                    color = Color(0xFF042219),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}
