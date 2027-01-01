package com.leemcut.app.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leemcut.app.assets.RemoteAssetCache
import com.leemcut.app.data.AssetCatalog
import com.leemcut.app.data.AssetCatalogItem
import com.leemcut.app.data.AssetCatalogRepository
import com.leemcut.app.data.AssetTypes
import com.leemcut.app.data.TemplateItem
import com.leemcut.app.data.toTemplateItem
import com.leemcut.app.ui.theme.LeemColors
import kotlinx.coroutines.launch

/**
 * PART 1 — Online templates & assets library.
 *
 * One section per asset type. Tap an item to download it (tiny progress circle), then it is
 * ready to use. Downloaded items work offline and can be deleted to free space. New items
 * added on the website appear here automatically after a refresh — no app update needed.
 */
@Composable
fun AssetsScreen(
    onBack: () -> Unit,
    onUseTemplate: (TemplateItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { AssetCatalogRepository(context) }
    val cache = remember { RemoteAssetCache(context) }

    var catalog by remember { mutableStateOf(repo.cachedCatalog()) }
    var isLoading by remember { mutableStateOf(catalog == null) }
    var isOffline by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }

    val progress = remember { mutableStateMapOf<String, Float>() }
    val downloaded = remember { mutableStateMapOf<String, Boolean>() }
    var cacheSizeKb by remember { mutableStateOf(cache.getTotalCacheSizeKb()) }

    fun syncDownloaded(items: List<AssetCatalogItem>) {
        items.forEach { downloaded[it.id] = cache.isCached(it.id) }
        cacheSizeKb = cache.getTotalCacheSizeKb()
    }

    LaunchedEffect(refreshKey) {
        val cached = repo.cachedCatalog()
        if (cached != null) catalog = cached
        isLoading = catalog == null
        val result = repo.refresh()
        result.onSuccess {
            catalog = it
            isOffline = false
            errorText = null
        }.onFailure {
            isOffline = true
            if (catalog == null) errorText = "Could not load the online library.\nCheck your internet and retry."
        }
        isLoading = false
        catalog?.let { syncDownloaded(it.items) }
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
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = LeemColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Online Library", style = MaterialTheme.typography.titleLarge, color = LeemColors.TextPrimary)
                Text(
                    text = "Templates, fonts, stickers, music & more",
                    fontSize = 11.sp,
                    color = LeemColors.TextMuted
                )
            }
            IconButton(onClick = { refreshKey++ }) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = LeemColors.Mint)
            }
        }

        // Status strip: offline notice + storage used
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isOffline) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.WifiOff, null, tint = LeemColors.Amber, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Offline — showing downloaded items", fontSize = 10.sp, color = LeemColors.Amber)
                }
            } else {
                Text(
                    "${catalog?.items?.size ?: 0} items available",
                    fontSize = 10.sp,
                    color = LeemColors.TextMuted
                )
            }
            Text("Storage: ${cacheSizeKb / 1024} MB", fontSize = 10.sp, color = LeemColors.TextMuted)
        }

        Spacer(Modifier.height(4.dp))

        when {
            isLoading && catalog == null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = LeemColors.Mint)
                        Spacer(Modifier.height(12.dp))
                        Text("Loading library...", color = LeemColors.TextMuted, fontSize = 12.sp)
                    }
                }
            }

            catalog == null || catalog!!.items.isEmpty() -> {
                EmptyState(
                    title = "Nothing available yet",
                    message = errorText ?: "The online library is empty right now. Tap refresh after adding items on the website.",
                    showRetry = true,
                    onRetry = { refreshKey++ }
                )
            }

            else -> {
                val items = catalog!!.items
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    AssetTypes.order.forEach { type ->
                        val sectionItems = items.filter { it.type == type }
                        if (sectionItems.isEmpty()) return@forEach
                        item(key = "hdr_$type") {
                            SectionHeader(AssetTypes.label(type), sectionItems.size)
                        }
                        item(key = "row_$type") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(sectionItems, key = { it.id }) { asset ->
                                    AssetCard(
                                        item = asset,
                                        isDownloaded = downloaded[asset.id] == true,
                                        progress = progress[asset.id],
                                        onTap = {
                                            if (downloaded[asset.id] == true) {
                                                if (asset.type == "template") {
                                                    val file = cache.getCachedFile(asset.id)
                                                    val recipe = file?.let { repo.decodeRecipe(it) }
                                                    val tpl = recipe?.toTemplateItem(asset, asset.name)
                                                    if (tpl != null) onUseTemplate(tpl)
                                                }
                                            } else {
                                                scope.launch {
                                                    progress[asset.id] = 0f
                                                    cache.downloadWithProgress(asset.id, asset.download) { p ->
                                                        progress[asset.id] = p
                                                    }.onSuccess {
                                                        downloaded[asset.id] = true
                                                        cacheSizeKb = cache.getTotalCacheSizeKb()
                                                    }
                                                    progress.remove(asset.id)
                                                }
                                            }
                                        },
                                        onDelete = {
                                            cache.delete(asset.id)
                                            downloaded[asset.id] = false
                                            cacheSizeKb = cache.getTotalCacheSizeKb()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(LeemColors.Mint)
        )
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = LeemColors.TextPrimary)
        Spacer(Modifier.width(6.dp))
        Text("$count", fontSize = 11.sp, color = LeemColors.TextMuted)
    }
}

@Composable
private fun AssetCard(
    item: AssetCatalogItem,
    isDownloaded: Boolean,
    progress: Float?,
    onTap: () -> Unit,
    onDelete: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cache = remember(context) { RemoteAssetCache(context) }

    val bitmap by androidx.compose.runtime.produceState<Bitmap?>(
        initialValue = null,
        key1 = item.id,
        key2 = item.thumb
    ) {
        if (item.thumb.isBlank()) {
            value = null
            return@produceState
        }
        value = cache.loadBitmap("thumb_${item.id}", item.thumb)
    }

    Surface(
        modifier = Modifier
            .width(126.dp)
            .clickable(onClick = onTap),
        shape = RoundedCornerShape(14.dp),
        color = LeemColors.Surface,
        border = BorderStroke(1.dp, if (isDownloaded) LeemColors.Mint.copy(alpha = 0.55f) else LeemColors.Border)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp)
                    .background(LeemColors.SurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    // Never a blank card: show a labelled placeholder while the thumb loads
                    Text(
                        text = item.name.take(2).uppercase(),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = LeemColors.TextMuted
                    )
                }

                // Top-right state indicator
                when {
                    progress != null -> {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.size(26.dp),
                                color = LeemColors.Mint,
                                strokeWidth = 2.5.dp
                            )
                        }
                    }

                    isDownloaded -> {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = "Ready",
                            tint = LeemColors.Mint,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(18.dp)
                        )
                    }

                    else -> {
                        Icon(
                            Icons.Default.CloudDownload,
                            contentDescription = "Download",
                            tint = Color.White,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(18.dp)
                        )
                    }
                }

                if (item.size > 0 && progress == null && !isDownloaded) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text("${item.size} KB", fontSize = 8.sp, color = Color.White)
                    }
                }
            }

            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                Text(
                    text = item.name,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LeemColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.nameUr.isNotBlank()) {
                    Text(
                        text = item.nameUr,
                        fontSize = 10.sp,
                        color = LeemColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(4.dp))
                if (isDownloaded) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Ready", fontSize = 10.sp, color = LeemColors.Mint, fontWeight = FontWeight.Bold)
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Delete",
                            tint = LeemColors.Rose,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable(onClick = onDelete)
                        )
                    }
                } else {
                    Text(
                        text = "Tap to download",
                        fontSize = 10.sp,
                        color = LeemColors.TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(
    title: String,
    message: String,
    showRetry: Boolean,
    onRetry: () -> Unit
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.CloudDownload, null, tint = LeemColors.TextMuted, modifier = Modifier.size(42.dp))
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = LeemColors.TextPrimary)
            Spacer(Modifier.height(6.dp))
            Text(
                message,
                fontSize = 12.sp,
                color = LeemColors.TextMuted,
                textAlign = TextAlign.Center
            )
            if (showRetry) {
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = LeemColors.Mint, contentColor = Color(0xFF042219))
                ) {
                    Text("Retry", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
