package com.gamevault.app

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

data class AppItem(val pkg: String, val label: String, val isGame: Boolean)

/** ভল্টের তথ্য ফোনের ভেতরেই SharedPreferences-এ জমা থাকে। */
class GameStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("vault", Context.MODE_PRIVATE)

    fun games(): Set<String> = (sp.getStringSet("games", emptySet()) ?: emptySet()).toSet()

    fun setGames(s: Set<String>) {
        sp.edit().putStringSet("games", s.toSet()).apply()
    }

    fun remove(pkg: String) {
        setGames(games() - pkg)
        sp.edit().remove("t_$pkg").apply()
    }

    fun lastPlayed(pkg: String): Long = sp.getLong("t_$pkg", 0L)

    fun markPlayed(pkg: String) {
        sp.edit().putLong("t_$pkg", System.currentTimeMillis()).apply()
    }

    /** Packages the Hub has already looked at. A game is auto-added only the first time it is seen,
     *  so a game the user removes from the vault never comes back by itself. */
    fun seen(): Set<String> = (sp.getStringSet("seen", null) ?: emptySet()).toSet()

    fun setSeen(s: Set<String>) {
        sp.edit().putStringSet("seen", s.toSet()).apply()
    }

    fun pickerOffered(): Boolean = sp.getBoolean("picker_offered", false)

    fun markPickerOffered() {
        sp.edit().putBoolean("picker_offered", true).apply()
    }
}

object Apps {
    private val gamePrefixes = listOf(
        "com.dts.freefire", "com.garena.", "com.tencent.ig", "com.tencent.tmgp", "com.pubg.",
        "com.activision.", "com.mobile.legends", "com.moonton.", "com.roblox.", "com.mojang.",
        "com.kiloo.", "com.supercell.", "com.king.", "com.miHoYo.", "com.HoYoverse.", "com.epicgames.",
        "com.ea.", "com.gameloft.", "com.rovio.", "com.halfbrick.", "com.imangi.", "com.innersloth.",
        "com.nianticlabs.", "com.nexon.", "com.netmarble.", "com.lilithgame.", "com.zynga.",
        "com.playrix.", "com.outfit7.", "com.miniclip.", "com.ubisoft.", "com.vng.", "com.netease.",
        "com.proximabeta.", "com.levelinfinite.", "com.criticalforceentertainment.", "com.axlebolt.",
        "com.mtsstudio.", "com.carxtech.", "com.fungames.", "com.voodoo.", "com.ketchapp."
    )
    private val engineLibs = listOf(
        "libunity.so", "libUE4.so", "libUnreal.so", "libcocos2dcpp.so", "libcocos.so",
        "libgodot_android.so", "libgdx.so", "libmonogame.so", "libSDL2.so"
    )

    /** Instant list for the vault (no full app scan), so games show on the very first frame. */
    fun fromPackages(ctx: Context, pkgs: Set<String>): List<AppItem> {
        val pm = ctx.packageManager
        return pkgs.mapNotNull { pkg ->
            try {
                AppItem(pkg, pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(), true)
            } catch (e: Exception) {
                null
            }
        }.sortedBy { it.label.lowercase() }
    }

    /** Google's "Game" tag is missing on many games, so a few more signs are checked too. */
    @Suppress("DEPRECATION")
    fun looksLikeGame(ai: ApplicationInfo): Boolean {
        if (ai.category == ApplicationInfo.CATEGORY_GAME) return true
        if ((ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0) return true
        val pkg = ai.packageName
        if (gamePrefixes.any { pkg.startsWith(it, ignoreCase = true) }) return true
        return try {
            val names = java.io.File(ai.nativeLibraryDir ?: return false).list() ?: return false
            names.any { it in engineLibs }
        } catch (e: Exception) {
            false
        }
    }

    fun launchable(ctx: Context): List<AppItem> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { ri ->
                val ai = ri.activityInfo.applicationInfo
                AppItem(
                    pkg = ai.packageName,
                    label = ri.loadLabel(pm).toString(),
                    isGame = looksLikeGame(ai)
                )
            }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }

    fun launch(ctx: Context, store: GameStore, pkg: String): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(i)
            store.markPlayed(pkg)
            true
        } catch (e: Exception) {
            false
        }
    }
}

/** আইকন ছোট (128px) করে মেমোরিতে রাখা হয়, যাতে ২ জিবি RAM-এর ফোনেও হালকা চলে। */
object IconCache {
    private val cache = LruCache<String, ImageBitmap>(100)

    fun peek(pkg: String): ImageBitmap? = cache.get(pkg)

    fun load(ctx: Context, pkg: String): ImageBitmap? {
        cache.get(pkg)?.let { return it }
        return try {
            val d = ctx.packageManager.getApplicationIcon(pkg)
            val bmp = d.toBitmap(128, 128).asImageBitmap()
            cache.put(pkg, bmp)
            bmp
        } catch (e: Exception) {
            null
        }
    }
}

/** গেম চালানোর আগে ব্যাকগ্রাউন্ড অ্যাপ বন্ধ করে আসলেই কতটা RAM খালি হলো তা মাপে। */
object Booster {
    private fun availMb(ctx: Context): Long {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        return mi.availMem / (1024L * 1024L)
    }

    fun clean(ctx: Context, keepPkg: String): Long {
        return try {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val before = availMb(ctx)
            ctx.packageManager.getInstalledApplications(0).forEach { ai ->
                val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                if (!isSystem && ai.packageName != keepPkg && ai.packageName != ctx.packageName) {
                    am.killBackgroundProcesses(ai.packageName)
                }
            }
            Thread.sleep(500)
            (availMb(ctx) - before).coerceAtLeast(0L)
        } catch (e: Exception) {
            0L
        }
    }
}
