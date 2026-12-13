package app.strideform

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

private const val privacy = "Strideform reads steps for the chosen day and sleep from noon the day before through noon that day. Sleep can adjust training suggestions. Your journal includes imported totals. If you enable Drive backup or export a file, those totals are included. You can remove imported totals in Life and revoke access in Health Connect."

class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = scheme) {
                Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Gap) {
                    Title("Health data")
                    Detail(privacy)
                    Action("Close") { finish() }
                }
            }
        }
    }
}

@Composable
fun HealthImport(date: String, day: CheckIn, save: Save) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val stepsPermission = HealthPermission.getReadPermission(StepsRecord::class)
    val sleepPermission = HealthPermission.getReadPermission(SleepSessionRecord::class)
    val wanted = setOf(stepsPermission, sleepPermission)
    val available = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    fun read(granted: Set<String>) {
        if (granted.intersect(wanted).isEmpty()) {
            result = "Allow sleep or steps in Health Connect to import."
            return
        }
        busy = true
        scope.launch {
            try {
                val client = HealthConnectClient.getOrCreate(context)
                val local = LocalDate.parse(date)
                val zone = ZoneId.systemDefault()
                val midnight = local.atStartOfDay(zone)
                val noon = local.atTime(12, 0).atZone(zone)
                val steps = if (stepsPermission in granted) {
                    val metric = StepsRecord.COUNT_TOTAL
                    val range = TimeRangeFilter.between(midnight.toInstant(), midnight.plusDays(1).toInstant())
                    client.aggregate(AggregateRequest(setOf(metric), range))[metric]
                } else null
                val hours = if (sleepPermission in granted) {
                    val metric = SleepSessionRecord.SLEEP_DURATION_TOTAL
                    val range = TimeRangeFilter.between(noon.minusDays(1).toInstant(), noon.toInstant())
                    client.aggregate(AggregateRequest(setOf(metric), range))[metric]?.toMinutes()?.div(60.0)
                } else null
                result = if (steps == null && hours == null) "No shared records found for $date."
                else {
                    save { it.updateDay(date) { d -> d.copy(steps = steps ?: d.steps, importedSleep = hours ?: d.importedSleep) } }
                    "Imported " + listOfNotNull(steps?.let { "$it steps" }, hours?.let { "${it.fmt()} h sleep" }).joinToString()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                result = "Import failed. Check permissions and try a recent date."
            } finally {
                busy = false
            }
        }
    }

    val permissions = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        read(it)
    }
    Tile {
        LineRow("Health Connect", "For Oura, enable sleep and steps sharing in the Oura app.", Icons.Rounded.Sync, Aqua)
        Detail(privacy)
        if (available) {
            Action(if (busy) "Importing…" else "Import for $date", !busy) {
                scope.launch {
                    try {
                        val granted = HealthConnectClient.getOrCreate(context).permissionController.getGrantedPermissions()
                        if (granted.intersect(wanted).isEmpty()) permissions.launch(wanted) else read(granted)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        result = "Unable to request access. Check Health Connect settings."
                    }
                }
            }
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }
                    .onFailure { result = "Open Health Connect from Android settings." }
            }) { Text("Manage permissions") }
        } else Detail("Health Connect is unavailable. Check for Android or Health Connect updates.", Peach)
        if (result.isNotBlank()) Detail(result, Aqua)
        if (day.steps != null || day.importedSleep != null) {
            TextButton(onClick = {
                save { it.updateDay(date) { d -> d.copy(steps = null, importedSleep = null) } }
                result = "Cleared imported totals for $date."
            }, enabled = !busy) { Text("Clear imported totals") }
        }
    }
}
