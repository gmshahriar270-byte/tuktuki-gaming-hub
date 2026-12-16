package com.gamevault.app

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Screen { HOME, VAULT, DRAWER }

private val HBg1 = Color(0xFF0E0824)
private val HBg2 = Color(0xFF1B0F3F)
private val HAccent = Color(0xFF8B5CFF)
private val HCyan = Color(0xFF00E5FF)
private val HMagenta = Color(0xFFFF34BE)
private const val HUB_TITLE = "ᴛᴜᴋᴛᴜᴋɪ ɢᴀᴍɪɴɢ ʜᴜʙ"

/**
 * Root of the app. The Hub acts as the phone's Home screen.
 * Apps stored in the vault are removed from the app drawer, so they are only reachable inside the vault.
 */
@Composable
fun Root(store: GameStore, tick: Int, screen: Screen, onScreen: (Screen) -> Unit) {
    val ctx = LocalContext.current
    var all by remember { mutableStateOf(emptyList<AppItem>()) }
    var dockAll by remember { mutableStateOf(emptyList<AppItem>()) }
    var vault by remember { mutableStateOf(store.games()) }
    var isDefault by remember { mutableStateOf(true) }
    var recheck by remember { mutableIntStateOf(0) }

    LaunchedEffect(tick, recheck) {
        isDefault = Apps.isDefaultHome(ctx)
        val (list, dock) = withContext(Dispatchers.IO) { Apps.launchable(ctx) to Apps.dock(ctx) }
        all = list
        dockAll = dock
        if (!store.isInitialized()) {
            // First run: add the games already on the phone, once.
            val auto = list.filter { it.isGame }.map { it.pkg }.toSet()
            if (auto.isNotEmpty()) {
                store.setGames(store.games() + auto)
            }
            store.markInitialized()
        }
        vault = store.games()
    }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        recheck++
    }
    fun requestHome() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                val rm = ctx.getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                    roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
                    return
                }
            }
            ctx.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (e: Exception) {
            Toast.makeText(ctx, "Open Settings > Apps > Default apps > Home app", Toast.LENGTH_LONG).show()
        }
    }

    val dock = remember(dockAll, vault) { dockAll.filter { it.pkg !in vault } }
    val visibleApps = remember(all, vault) { all.filter { it.pkg !in vault } }

    fun open(item: AppItem) {
        if (!Apps.launch(ctx, store, item.pkg)) {
            Toast.makeText(ctx, "Could not open this app", Toast.LENGTH_SHORT).show()
        }
    }

    when (screen) {
        Screen.HOME -> HomeScreen(
            vaultCount = all.count { it.pkg in vault },
            dock = dock,
            isDefault = isDefault,
            onSetDefault = { requestHome() },
            onOpenVault = { onScreen(Screen.VAULT) },
            onOpenDrawer = { onScreen(Screen.DRAWER) },
            onLaunch = { open(it) }
        )

        Screen.VAULT -> VaultScreen(
            store = store,
            tick = tick,
            all = all,
            vault = vault,
            onVaultChange = { vault = it },
            onBack = { onScreen(Screen.HOME) }
        )

        Screen.DRAWER -> DrawerScreen(
            apps = visibleApps,
            onBack = { onScreen(Screen.HOME) },
            onLaunch = { open(it) },
            onMoveToVault = {
                store.setGames(store.games() + it.pkg)
                vault = store.games()
            }
        )
    }
}

@Composable
fun HomeScreen(
    vaultCount: Int,
    dock: List<AppItem>,
    isDefault: Boolean,
    onSetDefault: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenDrawer: () -> Unit,
    onLaunch: (AppItem) -> Unit
) {
    val ctx = LocalContext.current
    BackHandler(enabled = true) { /* a home screen never closes */ }

    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            val ms = System.currentTimeMillis()
            value = ms
            delay(60_000L - ms % 60_000L + 50L)
        }
    }
    val is24 = remember { DateFormat.is24HourFormat(ctx) }
    val timeText = remember(now) {
        SimpleDateFormat(if (is24) "HH:mm" else "h:mm", Locale.ENGLISH).format(Date(now))
    }
    val ampm = remember(now) {
        if (is24) "" else SimpleDateFormat("a", Locale.ENGLISH).format(Date(now))
    }
    val dateText = remember(now) {
        SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH).format(Date(now))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(HBg1, HBg2)))
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total < -140f) onOpenDrawer() },
                    onDragCancel = { total = 0f }
                ) { _, dy -> total += dy }
            }
    ) {
        Column(
            modifier = Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(28.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(timeText, color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light)
                if (ampm.isNotEmpty()) {
                    Text(
                        ampm,
                        color = Color(0xCCFFFFFF),
                        fontSize = 18.sp,
                        modifier = Modifier.padding(start = 6.dp, bottom = 14.dp)
                    )
                }
            }
            Text(dateText, color = Color(0xFFB9A6FF), fontSize = 16.sp)

            Spacer(Modifier.height(26.dp))

            if (!isDefault) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0x22FFFFFF))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Make this your Home screen so vault apps stay hidden from your phone.",
                        color = Color.White,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onSetDefault,
                        colors = ButtonDefaults.buttonColors(containerColor = HAccent)
                    ) { Text("Set as Home app") }
                }
                Spacer(Modifier.height(18.dp))
            }

            // Vault card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0x40FF34BE), Color(0x408B5CFF), Color(0x4000E5FF))
                        )
                    )
                    .border(
                        1.5.dp,
                        Brush.linearGradient(listOf(HMagenta, HAccent, HCyan)),
                        RoundedCornerShape(28.dp)
                    )
                    .combinedClickableHome(onOpenVault)
                    .padding(vertical = 14.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(R.drawable.logo_full),
                        contentDescription = HUB_TITLE,
                        modifier = Modifier.size(250.dp)
                    )
                    Text(
                        "$vaultCount games and apps  \u2022  Tap to open",
                        color = Color(0xFFD9CCFF),
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Text(
                "Swipe up for all apps",
                color = Color(0x66FFFFFF),
                fontSize = 12.sp
            )
            Spacer(Modifier.height(10.dp))

            // Dock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(30.dp))
                    .background(Color(0x1FFFFFFF))
                    .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(30.dp))
                    .padding(vertical = 12.dp, horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                dock.take(4).forEach { app ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .combinedClickableHome { onLaunch(app) }
                            .padding(6.dp)
                    ) { AppIcon(app.pkg, 50.dp) }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .combinedClickableHome(onOpenDrawer)
                        .padding(6.dp)
                        .size(50.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.size(30.dp)) {
                        val step = size.width / 3f
                        for (r in 0..2) for (c in 0..2) {
                            drawCircle(
                                Color.White,
                                radius = step * 0.2f,
                                center = Offset(step * (c + 0.5f), step * (r + 0.5f))
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableHome(onClick: () -> Unit): Modifier =
    this.combinedClickable(onClick = onClick)

@Composable
fun DrawerScreen(
    apps: List<AppItem>,
    onBack: () -> Unit,
    onLaunch: (AppItem) -> Unit,
    onMoveToVault: (AppItem) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var target by remember { mutableStateOf<AppItem?>(null) }
    BackHandler(enabled = true) { onBack() }

    val shown = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(HBg1, HBg2)))
    ) {
        Column(modifier = Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .combinedClickableHome(onBack),
                    contentAlignment = Alignment.Center
                ) { Text("‹", color = Color.White, fontSize = 32.sp) }
                Spacer(Modifier.size(8.dp))
                Column {
                    Text("All apps", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "${apps.size} apps  •  Hold an app to move it to the vault",
                        color = Color(0xFFB9A6FF),
                        fontSize = 12.sp
                    )
                }
            }
            SearchBox(query, { query = it }, "Search apps")
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(bottom = 24.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(shown, key = { it.pkg }) { a ->
                    GameTile(a, onClick = { onLaunch(a) }, onLongClick = { target = a })
                }
            }
        }
    }

    target?.let { t ->
        AlertDialog(
            onDismissRequest = { target = null },
            containerColor = HBg2,
            title = { Text(t.label, color = Color.White) },
            text = {
                Text(
                    "Move to the vault? It will disappear from this list and open only inside the Hub.",
                    color = Color(0xCCFFFFFF)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onMoveToVault(t)
                    target = null
                }) { Text("Move to vault", color = HCyan) }
            },
            dismissButton = {
                TextButton(onClick = { target = null }) { Text("Cancel") }
            }
        )
    }
}
