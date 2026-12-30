package com.lopa.app.ui.record

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.ACTIVITY_RECOGNITION
import android.Manifest.permission.POST_NOTIFICATIONS
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lopa.app.permission.Missing
import com.lopa.app.permission.missingFor
import com.lopa.app.record.LocationSource
import com.lopa.app.record.StepSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch

data class Readiness(val missing: List<Missing> = emptyList(), val onlyApproximate: Boolean = false)

/** Checks again every two seconds, because GPS can be switched off without leaving the app. */
@Composable
fun rememberReadiness(location: LocationSource, steps: StepSource): Readiness {
  val context = LocalContext.current
  val owner = LocalLifecycleOwner.current
  var readiness by remember { mutableStateOf(readinessOf(context, location, steps)) }
  LaunchedEffect(owner) {
    owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      while (true) {
        readiness = readinessOf(context, location, steps)
        delay(2_000)
      }
    }
  }
  return readiness
}

/** The accuracy of the latest GPS point in metres. GPS is only on while this is on screen. */
@Composable
fun rememberGpsAccuracy(location: LocationSource, enabled: Boolean): Float? {
  val owner = LocalLifecycleOwner.current
  var accuracy by remember { mutableStateOf<Float?>(null) }
  LaunchedEffect(owner, enabled) {
    accuracy = null
    if (!enabled) return@LaunchedEffect
    owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      location.points().catch { if (it !is SecurityException) throw it }.collect {
        accuracy = it.accuracyM
      }
    }
  }
  return accuracy
}

/** Returns the action that fixes a missing item: ask for it, or open the right settings page. */
@Composable
fun rememberFixer(): (Missing) -> Unit {
  val context = LocalContext.current
  val activity = LocalActivity.current
  var refusedForGood by rememberSaveable { mutableStateOf(emptyList<String>()) }
  val launcher =
    rememberLauncherForActivityResult(RequestMultiplePermissions()) { result ->
      refusedForGood =
        result.filter { (permission, granted) ->
            !granted &&
              activity != null &&
              !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
          }
          .keys
          .toList()
    }
  fun ask(vararg permissions: String) {
    if (permissions.any { it in refusedForGood }) context.openAppInfo()
    else launcher.launch(arrayOf(*permissions))
  }
  return { missing ->
    when (missing) {
      Missing.FINE_LOCATION -> ask(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)
      Missing.STEPS -> ask(ACTIVITY_RECOGNITION)
      Missing.GPS_OFF -> context.open(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
      Missing.NOTIFICATIONS ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ask(POST_NOTIFICATIONS)
        else context.openAppInfo()
      Missing.BATTERY -> context.askToIgnoreBatterySaving()
    }
  }
}

fun isXiaomi(): Boolean = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)

fun Context.openXiaomiAutostart() =
  open(
    xiaomiPage("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
  )

fun Context.openXiaomiBattery() =
  open(
    xiaomiPage("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
      .putExtra("package_name", packageName)
      .putExtra("package_label", applicationInfo.loadLabel(packageManager).toString())
  )

private fun xiaomiPage(pkg: String, page: String) = Intent().setComponent(ComponentName(pkg, page))

private fun readinessOf(
  context: Context,
  location: LocationSource,
  steps: StepSource,
): Readiness {
  val fine = context.isAllowed(ACCESS_FINE_LOCATION)
  return Readiness(
    missing =
      missingFor(
        fineLocation = fine,
        gpsOn = location.isGpsOn(),
        steps = !steps.isAvailable || context.isAllowed(ACTIVITY_RECOGNITION),
        notifications =
          context.getSystemService(NotificationManager::class.java).areNotificationsEnabled(),
        batteryExempt =
          context
            .getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName),
      ),
    onlyApproximate = !fine && context.isAllowed(ACCESS_COARSE_LOCATION),
  )
}

private fun Context.isAllowed(permission: String) =
  ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

@SuppressLint("BatteryLife")
private fun Context.askToIgnoreBatterySaving() =
  open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri()))

private fun Context.openAppInfo() =
  startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()))

private fun Context.packageUri() = Uri.fromParts("package", packageName, null)

/** Not every phone has every settings page, so fall back to the page about this app. */
private fun Context.open(intent: Intent) {
  try {
    startActivity(intent)
  } catch (_: ActivityNotFoundException) {
    openAppInfo()
  } catch (_: SecurityException) {
    openAppInfo()
  }
}
