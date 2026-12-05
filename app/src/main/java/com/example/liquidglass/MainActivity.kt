package com.example.liquidglass

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.liquidglass.backdrop.backdrops.layerBackdrop
import com.example.liquidglass.backdrop.backdrops.rememberLayerBackdrop
import com.example.liquidglass.backdrop.catalog.components.LiquidBottomTab
import com.example.liquidglass.backdrop.catalog.components.LiquidBottomTabs
import com.example.liquidglass.backdrop.drawBackdrop
import com.example.liquidglass.backdrop.effects.blur
import com.example.liquidglass.backdrop.effects.lens
import com.example.liquidglass.backdrop.effects.vibrancy

private val Background = Brush.verticalGradient(
    0f to Color(0xFF090B1A),
    0.45f to Color(0xFF1A1038),
    1f to Color(0xFF3B0F45),
)

private data class DemoAlbum(
    val title: String,
    val artist: String,
    val colors: List<Color>,
)

private class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                LiquidGlassScreen()
            }
        }
    }
}

@Composable
private fun LiquidGlassScreen() {
    // One recording of everything behind the chrome; every glass surface samples it.
    val backdrop = rememberLayerBackdrop()
    var selectedTab by remember { mutableIntStateOf(0) }

    Box(Modifier.fillMaxSize()) {
        // ---- Content behind the glass (recorded by layerBackdrop) ----
        Box(
            Modifier
                .fillMaxSize()
                .background(Background)
                .layerBackdrop(backdrop)
        ) {
            ColorBlobs()
            AlbumList()
        }

        // ---- Floating chrome ----
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MiniPlayerGlass(backdrop)
            BottomNavGlass(
                backdrop = backdrop,
                selectedTab = selectedTab,
                onSelect = { selectedTab = it },
            )
        }
    }
}

/** Soft colour blobs so the refraction/lens has something to bend. */
@Composable
private fun ColorBlobs() {
    Canvas(Modifier.fillMaxSize()) {
        val blobs = listOf(
            Triple(Offset(size.width * 0.15f, size.height * 0.12f), size.minDimension * 0.55f, Color(0xFF4F6BFF)),
            Triple(Offset(size.width * 0.95f, size.height * 0.28f), size.minDimension * 0.5f, Color(0xFFFF3D81)),
            Triple(Offset(size.width * 0.5f, size.height * 0.75f), size.minDimension * 0.7f, Color(0xFF00D1C1)),
        )
        blobs.forEach { (center, radius, color) ->
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.55f), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }
    }
}

@Composable
private fun AlbumList() {
    val albums = remember {
        listOf(
            DemoAlbum("Midnight Drive", "Neon Coast", listOf(Color(0xFF2A2D6E), Color(0xFF7C4DFF))),
            DemoAlbum("Solar Fields", "Aurora", listOf(Color(0xFFB71C4A), Color(0xFFFF7A45))),
            DemoAlbum("Deep Current", "Tide", listOf(Color(0xFF0B4F6C), Color(0xFF01BAEF))),
            DemoAlbum("Paper Planes", "Lumen", listOf(Color(0xFF3E1F47), Color(0xFFE45A8B))),
            DemoAlbum("Glass Garden", "Verdant", listOf(Color(0xFF14532D), Color(0xFF4ADE80))),
            DemoAlbum("Afterglow", "Ember", listOf(Color(0xFF7C2D12), Color(0xFFFBBF24))),
        )
    }

    LazyColumn(
        Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 20.dp, end = 20.dp, top = 24.dp, bottom = 260.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(Modifier.padding(bottom = 6.dp)) {
                Text(
                    "Liquid Glass",
                    color = Color.White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Bottom bar gaya Convx / Kyant backdrop",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 14.sp,
                )
            }
        }
        items(albums.size) { index ->
            AlbumCard(albums[index])
        }
    }
}

@Composable
private fun AlbumCard(album: DemoAlbum) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(112.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(album.colors))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, null, tint = Color.White)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(album.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(album.artist, color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
        }
    }
}

/** Small glass pill above the bar, same material as the nav bar. */
@Composable
private fun MiniPlayerGlass(backdrop: com.example.liquidglass.backdrop.Backdrop) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(62.dp)
            .clip(RoundedCornerShape(percent = 50))
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RoundedCornerShape(percent = 50) },
                effects = {
                    vibrancy()
                    blur(18f.dp.toPx())
                    lens(20f.dp.toPx(), 20f.dp.toPx())
                },
                onDrawSurface = { drawRect(Color(0x2E000000)) },
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF7C4DFF), Color(0xFF00D1C1))))
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Midnight Drive", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Neon Coast", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        }
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(Color.White.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, null, tint = Color.White)
        }
    }
}

private data class Tab(val label: String, val icon: ImageVector)

@Composable
private fun BottomNavGlass(
    backdrop: com.example.liquidglass.backdrop.Backdrop,
    selectedTab: Int,
    onSelect: (Int) -> Unit,
) {
    val tabs = remember {
        listOf(
            Tab("Beranda", Icons.Filled.Home),
            Tab("Cari", Icons.Filled.Search),
            Tab("Favorit", Icons.Filled.Favorite),
            Tab("Profil", Icons.Filled.Person),
        )
    }

    LiquidBottomTabs(
        selectedTabIndex = { selectedTab },
        onTabSelected = { onSelect(it) },
        backdrop = backdrop,
        tabsCount = tabs.size,
        modifier = Modifier.fillMaxWidth(),
        containerColor = Color(0x33000000),
        height = 74.dp,
    ) {
        tabs.forEachIndexed { index, tab ->
            LiquidBottomTab(onClick = { onSelect(index) }) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = Color.White.copy(alpha = 0.92f),
                )
                Text(
                    text = tab.label,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Preview
@Composable
private fun PreviewScreen() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        LiquidGlassScreen()
    }
}
