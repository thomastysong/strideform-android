package app.strideform

import android.accounts.AccountManager
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.AccountPicker
import com.google.android.gms.common.api.ApiException
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

private fun timestamp(value: Long) = DateFormat.getDateTimeInstance().format(Date(value))

private data class Preview(val link: DriveLink?, val backup: Backup?)

@Composable
fun ProfileSheet(j: Journal, save: Save, onRestore: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val link = j.drive
    var name by rememberSaveable(j.profile) { mutableStateOf(j.profile) }
    var preview by remember { mutableStateOf<Preview?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    fun runAction(failure: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = ""
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = when (e) {
                    is DriveProblem -> e.detail
                    is ApiException -> if (e.statusCode == 10) "Google sign-in needs Android OAuth setup for this build." else failure
                    else -> failure
                }
            } finally {
                busy = false
            }
        }
    }

    suspend fun checkDrive(token: String?) {
        val result = withContext(Dispatchers.IO) { GoogleDrive(requireNotNull(token)).inspect(link) }
        preview = Preview(result.link, result.backup)
    }

    val authError = "Couldn’t connect. Check your Google account, Drive access and network."
    val consent = rememberLauncherForActivityResult(StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) runAction(authError) {
            val auth = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(result.data)
            checkDrive(auth.accessToken)
        }
    }
    fun connect(email: String) = runAction(authError) {
        val auth = context.authorizeDrive(email).await()
        if (auth.hasResolution()) {
            consent.launch(IntentSenderRequest.Builder(requireNotNull(auth.pendingIntent)).build())
        } else checkDrive(auth.accessToken)
    }
    val picker = rememberLauncherForActivityResult(StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)?.let { connect(it) }
        }
    }
    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) runAction("Couldn’t write the backup. Try another location.") {
            withContext(Dispatchers.IO) {
                val bytes = j.archive()
                requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
            }
            message = "Backup exported."
        }
    }
    val restore = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) runAction("Choose a valid Strideform backup from this version of the app.") {
            val backup = withContext(Dispatchers.IO) {
                requireNotNull(context.contentResolver.openInputStream(uri)).use(::readBackup)
            }
            preview = Preview(null, backup)
        }
    }

    Sheet("Profile & backup", close) {
        Label(if (link == null) "Local profile" else "Google profile", Lime)
        Field("Display name", name) { name = it.take(50) }
        if (j.profile.isBlank() || name != j.profile) {
            Action(if (j.profile.isBlank() && link == null) "Create local profile" else "Save name", name.isNotBlank()) {
                save { it.copy(profile = name.trim()) }
            }
        }
        if (link == null) Detail("Your journal lives on this phone. Uninstalling or clearing app data erases the local copy.")
        HorizontalDivider(color = Line)
        Title("Google Drive", 24)
        Detail("Automatic backups include workouts, meals, check-ins, Health Connect totals and hidden cycles. Sign in with the same Google account after reinstalling to restore.")
        if (link == null) {
            Action("Sign in with Google", !busy, Icons.Rounded.Cloud) {
                runAction("Google Play services are required. You can still export a file.") {
                    val options = AccountPicker.AccountChooserOptions.Builder()
                        .setAllowableAccountsTypes(listOf("com.google"))
                        .setAlwaysShowAccountPicker(true).build()
                    picker.launch(AccountPicker.newChooseAccountIntent(options))
                }
            }
        } else {
            Text(link.email)
            if (link.backedUp > 0) Detail("Last backup  ·  ${timestamp(link.backedUp)}", Aqua)
            if (link.pending) Detail("Backup pending")
            link.problem?.let { Detail(it, Peach) }
            Action("Back up now", !busy, Icons.Rounded.CloudUpload) {
                save { current -> current.copy(drive = current.drive?.copy(pending = true, problem = null)) }
            }
            OutlinedButton({ connect(link.email) }, Modifier.fillMaxWidth(), enabled = !busy) {
                Text("Check Drive & restore")
            }
            TextButton({ save { it.copy(drive = null) } }, enabled = !busy) { Text("Sign out & keep local copy") }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (message.isNotEmpty()) Text(message)
        HorizontalDivider(color = Line)
        Title("Backup file", 24)
        Detail("Choose Drive or another location in the Android file picker. The exported JSON contains your full journal in readable form.")
        Row(horizontalArrangement = Gap) {
            OutlinedButton({ export.launch("Strideform-${LocalDate.now()}.json") }, Modifier.weight(1f), enabled = !busy) {
                Text("Export")
            }
            OutlinedButton({ restore.launch(arrayOf("*/*")) }, Modifier.weight(1f), enabled = !busy) {
                Text("Import")
            }
        }
    }

    preview?.let { candidate ->
        val backup = candidate.backup
        val account = candidate.link
        AlertDialog(onDismissRequest = { preview = null },
            title = { Text(if (backup == null) "Enable automatic backup?" else "Restore journal?") },
            text = {
                Column(verticalArrangement = Gap) {
                    account?.let { Text(it.email) }
                    if (backup == null) {
                        Text("Your current journal will be backed up to this account after changes, including any existing entries.")
                    } else {
                        Text(timestamp(backup.created))
                        Text("${backup.journal.history.size} workouts · ${backup.journal.meals.size} meal entries · ${backup.journal.days.size} check-ins")
                        Text("Restoring replaces the entire journal on this phone, including unsaved progress.")
                        if (account != null) Text("Future changes will back up to this account.")
                        else if (link != null) Text("Import signs you out and keeps your existing Drive backup.")
                    }
                }
            },
            confirmButton = {
                TextButton({
                    save { current ->
                        val contents = backup?.journal ?: current
                        val display = contents.profile.ifBlank { account?.email?.substringBefore('@').orEmpty() }
                        contents.copy(profile = display, drive = account)
                    }
                    preview = null
                    if (backup != null) onRestore()
                    close()
                }) { Text(if (backup == null) "Enable backup" else "Restore") }
            },
            dismissButton = { TextButton({ preview = null }) { Text("Cancel") } })
    }
}
