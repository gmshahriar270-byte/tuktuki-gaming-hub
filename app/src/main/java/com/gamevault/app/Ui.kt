package com.gamevault.app

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Bg1 = Color(0xFF0E0824)
private val Bg2 = Color(0xFF1B0F3F)
private val Accent = Color(0xFF8B5CFF)
private val Card = Color(0x1AFFFFFF)

private const val APP_TITLE = "ᴛᴜᴋᴛᴜᴋɪ ɢᴀᴍɪɴɢ ʜᴜʙ"

@Composable
fun VaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            background = Bg1,
            surface = Bg2,
            onSurface = Color.White,
            onBackground = Color.White
        ),
        content = content
    )
}

@Composable
fun AppIcon(pkg: String, size: Dp) {
    val ctx = LocalContext.current
    var bmp by remember(pkg) { mutableStateOf(IconCache.peek(pkg)) }
    LaunchedEffect(pkg) {
        if (bmp == null) {
            bmp = withContext(Dispatchers.IO) { IconCache.load(ctx, pkg) }
        }
    }
    val b = bmp
    if (b != null) {
        Image(bitmap = b, contentDescription = null, modifier = Modifier.size(size))
    } else {
        Spacer(Modifier.size(size))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GameTile(item: AppItem, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppIcon(item.pkg, 56.dp)
        Spacer(Modifier.size(6.dp))
        Text(
            text = item.label,
            color = Color.White,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = Color(0xFFB9A6FF),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp, start = 4.dp)
    )
}

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit, hint: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        placeholder = { Text(hint, color = Color(0x99FFFFFF)) },
        shape = RoundedCornerShape(28.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Accent,
            unfocusedBorderColor = Color(0x33FFFFFF),
            focusedContainerColor = Card,
            unfocusedContainerColor = Card,
            cursorColor = Accent
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.clickableCompat(onClick: () -> Unit): Modifier =
    this.combinedClickable(onClick = onClick)

@Composable
fun MainScreen(store: GameStore, tick: Int) {
    val ctx = LocalContext.current
    var all by remember { mutableStateOf(Apps.fromPackages(ctx, store.games())) }
    var vault by remember { mutableStateOf(store.games()) }
    var loaded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var showPicker by remember { mutableStateOf(false) }
    var removeTarget by remember { mutableStateOf<AppItem?>(null) }
    var boosting by remember { mutableStateOf<AppItem?>(null) }

    LaunchedEffect(tick) {
        val list = withContext(Dispatchers.IO) { Apps.launchable(ctx) }
        all = list
        // Every time: games the Hub has not seen before go straight into the vault.
        val seen = store.seen()
        val fresh = list.filter { it.pkg !in seen }
        if (fresh.isNotEmpty()) {
            val auto = fresh.filter { it.isGame }.map { it.pkg }
            if (auto.isNotEmpty()) store.setGames(store.games() + auto)
            store.setSeen(seen + fresh.map { it.pkg })
        }
        vault = store.games()
        // Nothing detected at all: let the user pick once instead of showing an empty screen.
        if (vault.isEmpty() && list.isNotEmpty() && !store.pickerOffered()) {
            store.markPickerOffered()
            showPicker = true
        }
        loaded = true
    }

    val mine = remember(all, vault) { all.filter { it.pkg in vault } }
    val shown = remember(mine, query) {
        if (query.isBlank()) mine
        else mine.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }
    val recent = remember(mine, tick) {
        mine.filter { store.lastPlayed(it.pkg) > 0L }
            .sortedByDescending { store.lastPlayed(it.pkg) }
            .take(4)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Bg1, Bg2)))
    ) {
        // Wallpaper: the logo, always fitted to the screen width (never stretched or cropped), dimmed so games stay readable
        Image(
            painter = painterResource(R.drawable.logo_wallpaper),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            alpha = 0.30f,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center)
                .padding(horizontal = 8.dp)
        )
        Box(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
            Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(R.drawable.logo_mark),
                        contentDescription = null,
                        modifier = Modifier.size(width = 38.dp, height = 46.dp)
                    )
                    Spacer(Modifier.size(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            APP_TITLE,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${mine.size} games",
                            color = Color(0xFFB9A6FF),
                            fontSize = 13.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Accent)
                            .clickableCompat { showPicker = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (mine.isNotEmpty()) {
                    SearchBox(query, { query = it }, "Search games")
                }

                if (mine.isEmpty() && !loaded) {
                    // still loading: show nothing instead of flashing the empty screen
                    Box(Modifier.fillMaxWidth().weight(1f))
                } else if (mine.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Your vault is empty",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "Pick the games and apps you want to keep here.",
                            color = Color(0xCCFFFFFF),
                            textAlign = TextAlign.Center,
                            fontSize = 14.sp
                        )
                        Spacer(Modifier.size(18.dp))
                        Button(
                            onClick = { showPicker = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Accent)
                        ) { Text("Add games") }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        contentPadding = PaddingValues(bottom = 24.dp, top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    ) {
                        if (query.isBlank() && recent.isNotEmpty()) {
                            item(key = "h_recent", span = { GridItemSpan(maxLineSpan) }) {
                                SectionTitle("Recently played")
                            }
                            items(recent, key = { "r_" + it.pkg }) { g ->
                                GameTile(g, onClick = { boosting = g }, onLongClick = { removeTarget = g })
                            }
                            item(key = "h_all", span = { GridItemSpan(maxLineSpan) }) {
                                SectionTitle("All games")
                            }
                        }
                        items(shown, key = { "a_" + it.pkg }) { g ->
                            GameTile(g, onClick = { boosting = g }, onLongClick = { removeTarget = g })
                        }
                    }
                }

                // Developer credit: round photo + name
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(R.drawable.dev_photo),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(104.dp)
                            .clip(CircleShape)
                            .border(
                                2.5.dp,
                                Brush.linearGradient(listOf(Color(0xFFFF34BE), Accent, Color(0xFF00E5FF))),
                                CircleShape
                            )
                    )
                    Spacer(Modifier.size(10.dp))
                    Text(
                        "\uD83D\uDCBB \uD835\uDDD7\uD835\uDDF2\uD835\uDE03\uD835\uDDF2\uD835\uDDF9\uD835\uDDFC\uD835\uDDFD\uD835\uDDF2\uD835\uDDF1 \uD835\uDDEF\uD835\uDE06 \uD835\uDDDA \uD835\uDDE0 \uD835\uDDE6\uD835\uDDF5\uD835\uDDEE\uD835\uDDF5\uD835\uDDFF\uD835\uDDF6\uD835\uDDEE\uD835\uDDFF \uD83D\uDE80",
                        color = Color.White,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Boost animation, shown over everything (including the status bar area)
        boosting?.let { g ->
            BoostOverlay(g) { launch ->
                boosting = null
                if (launch && !Apps.launch(ctx, store, g.pkg)) {
                    Toast.makeText(ctx, "Could not open this game", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    removeTarget?.let { t ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            containerColor = Bg2,
            title = { Text(t.label, color = Color.White) },
            text = {
                Text(
                    "Remove from the vault? The game stays installed on your phone.",
                    color = Color(0xCCFFFFFF)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    store.remove(t.pkg)
                    vault = store.games()
                    removeTarget = null
                }) { Text("Remove", color = Color(0xFFFF6B8A)) }
            },
            dismissButton = {
                TextButton(onClick = { removeTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showPicker) {
        PickerDialog(
            apps = all,
            initial = vault,
            onDone = { sel ->
                store.setGames(sel)
                vault = store.games()
                showPicker = false
            },
            onCancel = { showPicker = false }
        )
    }
}

@Composable
fun PickerDialog(
    apps: List<AppItem>,
    initial: Set<String>,
    onDone: (Set<String>) -> Unit,
    onCancel: () -> Unit
) {
    var sel by remember { mutableStateOf(initial) }
    var q by remember { mutableStateOf("") }
    val sorted = remember(apps) {
        apps.sortedWith(compareByDescending<AppItem> { it.isGame }.thenBy { it.label.lowercase() })
    }
    val list = remember(sorted, q) {
        if (q.isBlank()) sorted else sorted.filter { it.label.contains(q.trim(), ignoreCase = true) }
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Bg1) {
            Column(modifier = Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Choose games",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onCancel) { Text("Cancel") }
                }
                SearchBox(q, { q = it }, "Search")
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = {
                        sel = sel + apps.filter { it.isGame }.map { it.pkg }
                    }) { Text("Select all games") }
                    TextButton(onClick = { sel = emptySet() }) { Text("Clear all") }
                }
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(list, key = { it.pkg }) { a ->
                        val checked = a.pkg in sel
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickableCompat {
                                    sel = if (checked) sel - a.pkg else sel + a.pkg
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIcon(a.pkg, 40.dp)
                            Spacer(Modifier.size(12.dp))
                            Text(
                                a.label,
                                color = Color.White,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    sel = if (checked) sel - a.pkg else sel + a.pkg
                                },
                                colors = CheckboxDefaults.colors(checkedColor = Accent)
                            )
                        }
                    }
                }
                Button(
                    onClick = { onDone(sel) },
                    colors = ButtonDefaults.buttonColors(containerColor = Accent),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                ) { Text("Done (${sel.size} selected)") }
            }
        }
    }
}
