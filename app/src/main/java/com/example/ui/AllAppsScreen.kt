package com.example.ui

import com.example.ui.theme.themedBackground
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppInfo
import com.example.ui.theme.PureBlack
import com.example.ui.theme.TextDimmed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AllAppsScreen(
  apps: List<AppInfo>,
  onLaunchApp: (AppInfo) -> Unit,
  onBack: () -> Unit,
  showHeader: Boolean = true,
  backEnabled: Boolean = true,
  pinnedPackages: Set<String> = emptySet(),
  onTogglePin: (AppInfo) -> Unit = {},
) {
  val context = LocalContext.current

  BackHandler(enabled = backEnabled, onBack = onBack)

  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .themedBackground()
        .windowInsetsPadding(WindowInsets.safeDrawing),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .widthIn(max = 600.dp),
    ) {
      if (showHeader) Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(
          onClick = onBack,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("all_apps_back_button"),
        ) {
          Text(
            text = stringResource(R.string.back_button_label),
            color = TextPrimary,
            fontSize = 16.sp,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.all_apps_title),
          color = TextPrimary,
          fontSize = 20.sp,
          fontWeight = FontWeight.Medium,
        )
      }

      if (apps.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize().padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = stringResource(R.string.no_apps_found),
            color = TextSecondary,
            fontSize = 16.sp,
          )
        }
      } else {
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize().zoomOnFastScroll(listState).testTag("all_apps_list"),
          contentPadding = PaddingValues(bottom = 16.dp),
        ) {
          item(key = "pin_hint") {
            Text(
              text = stringResource(R.string.pin_hint),
              color = TextDimmed,
              fontSize = 13.sp,
              modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
          }
          items(items = apps, key = { it.packageName }) { app ->
            var menuOpen by remember { mutableStateOf(false) }
            val isPinned = app.packageName in pinnedPackages
            Box {
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .combinedClickable(
                      onClick = { onLaunchApp(app) },
                      onLongClick = { menuOpen = true },
                    )
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .testTag("all_apps_item_${app.packageName}"),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = app.label,
                  color = TextPrimary,
                  fontSize = 18.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                if (isPinned) {
                  Text(
                    text = stringResource(R.string.pinned_label),
                    color = TextDimmed,
                    fontSize = 12.sp,
                  )
                }
              }
              DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                  text = {
                    Text(
                      stringResource(
                        if (isPinned) R.string.unpin_from_home else R.string.pin_to_home,
                      ),
                    )
                  },
                  onClick = {
                    menuOpen = false
                    onTogglePin(app)
                  },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.app_info)) },
                  onClick = {
                    menuOpen = false
                    openAppInfo(context, app.packageName)
                  },
                )
                // Android does not let built-in apps be removed.
                if (menuOpen && canUninstall(context, app.packageName)) {
                  DropdownMenuItem(
                    text = { Text(stringResource(R.string.uninstall)) },
                    onClick = {
                      menuOpen = false
                      uninstallApp(context, app.packageName)
                    },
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

private fun canUninstall(context: Context, packageName: String): Boolean =
  try {
    val flags = context.packageManager.getApplicationInfo(packageName, 0).flags
    (flags and ApplicationInfo.FLAG_SYSTEM) == 0 && packageName != context.packageName
  } catch (_: PackageManager.NameNotFoundException) {
    false
  }

private fun openAppInfo(context: Context, packageName: String) =
  openSystemScreen(
    context,
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
  )

/** Android shows its own confirmation before anything is removed. */
private fun uninstallApp(context: Context, packageName: String) =
  openSystemScreen(context, Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null)))

private fun openSystemScreen(context: Context, intent: Intent) {
  try {
    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  } catch (_: ActivityNotFoundException) {
    Toast.makeText(context, R.string.cannot_launch_app, Toast.LENGTH_SHORT).show()
  }
}
