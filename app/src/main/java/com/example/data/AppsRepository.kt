package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder

data class AppInfo(
  val label: String,
  val packageName: String,
)

class AppsRepository(private val context: Context) {

  suspend fun loadLaunchableApps(): List<AppInfo> =
    withContext(Dispatchers.IO) {
      val pm = context.packageManager
      val mainIntent =
        Intent(Intent.ACTION_MAIN).apply {
          addCategory(Intent.CATEGORY_LAUNCHER)
        }

      val resolveInfos =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
          @Suppress("DEPRECATION")
          pm.queryIntentActivities(mainIntent, 0)
        }

      val selfPackage = context.packageName
      resolveInfos
        .asSequence()
        .mapNotNull { info ->
          val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
          if (pkg == selfPackage) return@mapNotNull null
          val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
          if (label.isEmpty()) return@mapNotNull null
          AppInfo(label = label, packageName = pkg)
        }
        .distinctBy { it.packageName }
        .sortedWith(
          compareBy<AppInfo, String>(String.CASE_INSENSITIVE_ORDER) { it.label }
            .thenBy { it.packageName }
        )
        .toList()
    }

  fun launchApp(packageName: String): Boolean {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
      context.startActivity(launchIntent)
      true
    } catch (_: Exception) {
      false
    }
  }

  /** Opens [query] in the default browser: a web address opens directly, anything else is searched. */
  fun openWeb(query: String): Boolean {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return false
    val intent =
      Intent(Intent.ACTION_VIEW, Uri.parse(webAddressFor(trimmed))).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    return try {
      context.startActivity(intent)
      true
    } catch (_: Exception) {
      false
    }
  }

  companion object {
    private const val SEARCH_URL = "https://www.google.com/search?q="
    private val WEB_ADDRESS = Regex("""^[\w-]+(\.[\w-]+)*\.[A-Za-z]{2,}(:\d+)?(/\S*)?$""")

    fun webAddressFor(query: String): String {
      val q = query.trim()
      return when {
        q.startsWith("http://") || q.startsWith("https://") -> q
        WEB_ADDRESS.matches(q) -> "https://$q"
        else -> SEARCH_URL + URLEncoder.encode(q, "UTF-8")
      }
    }

    fun filterAndRankApps(
      apps: List<AppInfo>,
      query: String,
      limit: Int = 8,
    ): List<AppInfo> {
      val trimmed = query.trim()
      if (trimmed.isEmpty()) return emptyList()

      val startsWithMatches = mutableListOf<AppInfo>()
      val containsMatches = mutableListOf<AppInfo>()

      for (app in apps) {
        if (app.label.startsWith(trimmed, ignoreCase = true)) {
          startsWithMatches.add(app)
        } else if (app.label.contains(trimmed, ignoreCase = true)) {
          containsMatches.add(app)
        }
      }

      return (startsWithMatches + containsMatches).take(limit)
    }
  }
}
