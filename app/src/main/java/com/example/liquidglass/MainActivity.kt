package com.example.liquidglass

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.liquidglass.backdrop.backdrops.layerBackdrop
import com.example.liquidglass.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch

private val Background = Brush.verticalGradient(
    0f to Color(0xFF0C0B12),
    1f to Color(0xFF08080B),
)

private data class Anime(
    val title: String,
    val eps: String,
    val genre: String,
    val colors: List<Color>,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                AnimeHome()
            }
        }
    }
}

@Composable
private fun AnimeHome() {
    val backdrop = rememberLayerBackdrop()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }

    val collapsed by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 80
        }
    }

    val tabs = remember {
        listOf(
            GlassTab("Beranda", Icons.Filled.Home),
            GlassTab("Jadwal", Icons.Filled.DateRange),
            GlassTab("Profil", Icons.Filled.Person),
        )
    }
    val nowPlaying = remember {
        NowPlaying(
            title = "Jujutsu Kaisen",
            subtitle = "Eps 5 · 12:34 / 24:00",
            progress = 0.52f,
            thumbnail = listOf(Color(0xFF2A2D6E), Color(0xFF7C4DFF)),
        )
    }

    Box(Modifier.fillMaxSize()) {
        // Everything the glass samples, recorded once.
        Box(
            Modifier
                .fillMaxSize()
                .background(Background)
                .layerBackdrop(backdrop)
        ) {
            ColorBlobs()
            AnimeList(listState, query)
        }

        LiquidGlassChrome(
            backdrop = backdrop,
            tabs = tabs,
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it },
            collapsed = collapsed,
            onExpandRequest = { scope.launch { listState.animateScrollToItem(0) } },
            onSearchQuery = { query = it },
            nowPlaying = nowPlaying,
            tabMenu = { index, tab ->
                // Long-press shortcuts per tab. Each item does something real
                // (jump back to that tab), so the demo shows the gesture paying off
                // instead of opening a dead menu.
                val go: () -> Unit = { selectedTab = index }
                when (index) {
                    0 -> listOf(
                        GlassMenuSection(
                            header = tab.label,
                            items = listOf(
                                GlassMenuItem("Lanjutkan menonton", Icons.Filled.PlayArrow, onClick = go),
                                GlassMenuItem("Daftar tontonan", Icons.Filled.List, onClick = go),
                                GlassMenuItem("Favorit", Icons.Filled.Star, onClick = go),
                            ),
                        ),
                    )
                    1 -> listOf(
                        GlassMenuSection(
                            header = tab.label,
                            items = listOf(
                                GlassMenuItem("Tandai sudah ditonton", Icons.Filled.Check, onClick = go),
                                GlassMenuItem("Atur pengingat", Icons.Filled.Notifications, onClick = go),
                                GlassMenuItem("Segarkan jadwal", Icons.Filled.Refresh, onClick = go),
                            ),
                        ),
                    )
                    else -> listOf(
                        GlassMenuSection(
                            header = tab.label,
                            items = listOf(
                                GlassMenuItem("Bagikan profil", Icons.Filled.Share, onClick = go),
                                GlassMenuItem("Pengaturan", Icons.Filled.Settings, onClick = go),
                            ),
                        ),
                        GlassMenuSection(
                            items = listOf(
                                GlassMenuItem("Hapus unduhan", Icons.Filled.Delete, destructive = true, onClick = go),
                                GlassMenuItem("Keluar", Icons.Filled.ExitToApp, destructive = true, onClick = go),
                            ),
                        ),
                    )
                }
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun ColorBlobs() {
    Canvas(Modifier.fillMaxSize()) {
        val blobs = listOf(
            Triple(Offset(size.width * 0.12f, size.height * 0.10f), size.minDimension * 0.6f, Color(0xFF3A5BFF)),
            Triple(Offset(size.width * 1.0f, size.height * 0.30f), size.minDimension * 0.55f, Color(0xFFFF2E7E)),
            Triple(Offset(size.width * 0.5f, size.height * 0.72f), size.minDimension * 0.75f, Color(0xFF00C2B2)),
        )
        blobs.forEach { (center, radius, color) ->
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.30f), Color.Transparent),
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
private fun AnimeList(listState: LazyListState, query: String) {
    val continueWatching = remember {
        listOf(
            Anime("Solo Leveling", "Eps 12", "Action", listOf(Color(0xFF1B2A6B), Color(0xFF6D4AFF))),
            Anime("Frieren", "Eps 8", "Fantasy", listOf(Color(0xFF0E4D45), Color(0xFF3ED6A8))),
            Anime("Blue Lock", "Eps 20", "Sports", listOf(Color(0xFF0B3C5D), Color(0xFF1E88E5))),
            Anime("Oshi no Ko", "Eps 3", "Drama", listOf(Color(0xFF5A1240), Color(0xFFE0457B))),
        )
    }
    val latest = remember {
        listOf(
            Anime("Kaiju No. 8", "Eps 9", "Action", listOf(Color(0xFF3B1E12), Color(0xFFE07B39))),
            Anime("Dandadan", "Eps 6", "Comedy", listOf(Color(0xFF4A2A6B), Color(0xFFB06DFF))),
            Anime("Wind Breaker", "Eps 11", "Action", listOf(Color(0xFF123A5A), Color(0xFF37A6E0))),
            Anime("Apothecary Diaries", "Eps 15", "Mystery", listOf(Color(0xFF4A3B12), Color(0xFFE0B84A))),
            Anime("Jujutsu Kaisen", "Eps 5", "Action", listOf(Color(0xFF2A2D6E), Color(0xFF7C4DFF))),
        )
    }

    val all = continueWatching + latest
    val results = if (query.isBlank()) {
        null
    } else {
        all.filter {
            it.title.contains(query, ignoreCase = true) || it.genre.contains(query, ignoreCase = true)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(top = 22.dp, bottom = 220.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "ANIGLASS",
                        color = GlassAccent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 3.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    Icon(
                        Icons.Filled.Settings,
                        "Pengaturan",
                        tint = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text(
                    "Nonton Sekarang",
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "TEMAN NONTON ANIME MALAM INI",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.5.sp,
                )
            }
        }

        if (results != null) {
            item {
                SectionTitle(
                    if (results.isEmpty()) "Tidak ada hasil untuk \"$query\"" else "Hasil untuk \"$query\"",
                    Modifier.padding(horizontal = 20.dp),
                )
            }
            items(results.size) { index ->
                EpisodeRow(results[index], Modifier.padding(horizontal = 20.dp))
            }
        } else {
            item {
                SectionTitle("Lanjut Nonton", Modifier.padding(horizontal = 20.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(continueWatching.size) { index ->
                        PosterCard(continueWatching[index])
                    }
                }
            }

            item { SectionTitle("Update Terbaru", Modifier.padding(horizontal = 20.dp)) }

            items(latest.size) { index ->
                EpisodeRow(latest[index], Modifier.padding(horizontal = 20.dp))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = GlassAccent,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(bottom = 10.dp),
    )
}

@Composable
private fun PosterCard(anime: Anime) {
    Box(
        Modifier
            .size(width = 138.dp, height = 190.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(anime.colors))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(22.dp)),
    ) {
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(76.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
        ) {
            Text(anime.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(anime.eps, color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(Color.Black.copy(alpha = 0.35f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(anime.genre, color = Color.White, fontSize = 10.sp)
        }
    }
}

@Composable
private fun EpisodeRow(anime: Anime, modifier: Modifier = Modifier) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(96.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
            .padding(12.dp)
            .then(modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 62.dp, height = 72.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(anime.colors)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, null, tint = Color.White.copy(alpha = 0.9f))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(anime.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(
                "${anime.eps} · ${anime.genre}",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(Color.White.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, null, tint = Color.White)
        }
    }
}
