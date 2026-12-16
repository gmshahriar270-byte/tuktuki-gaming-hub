package com.gamevault.app

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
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

    /** প্রথমবার খুললে গেমগুলো নিজে থেকে যোগ হবে — একবারই। */
    fun isInitialized(): Boolean = sp.getBoolean("init", false)

    fun markInitialized() {
        sp.edit().putBoolean("init", true).apply()
    }
}

object Apps {
    fun launchable(ctx: Context): List<AppItem> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { ri ->
                val ai = ri.activityInfo.applicationInfo
                AppItem(
                    pkg = ai.packageName,
                    label = ri.loadLabel(pm).toString(),
                    isGame = ai.category == ApplicationInfo.CATEGORY_GAME
                )
            }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
    }

    /** Phone, Messages, Camera and Browser apps for the home dock. */
    fun dock(ctx: Context): List<AppItem> {
        val pm = ctx.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            Intent("android.media.action.STILL_IMAGE_CAMERA"),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER)
        )
        return intents.mapNotNull { i ->
            try {
                val ri = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)
                val pkg = ri?.activityInfo?.packageName?.takeIf { it != "android" }
                    ?: pm.queryIntentActivities(i, 0).firstOrNull()?.activityInfo?.packageName
                    ?: return@mapNotNull null
                if (pkg == ctx.packageName || pm.getLaunchIntentForPackage(pkg) == null) return@mapNotNull null
                val label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                AppItem(pkg, label, false)
            } catch (e: Exception) {
                null
            }
        }.distinctBy { it.pkg }
    }

    fun isDefaultHome(ctx: Context): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val ri = ctx.packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)
        return ri?.activityInfo?.packageName == ctx.packageName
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
