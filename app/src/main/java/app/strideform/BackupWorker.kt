package app.strideform

import android.accounts.Account
import android.content.Context
import androidx.work.*
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.util.concurrent.TimeUnit

fun Context.authorizeDrive(email: String) = Identity.getAuthorizationClient(this).authorize(
    AuthorizationRequest.builder()
        .setAccount(Account(email, "com.google"))
        .setRequestedScopes(listOf(
            Scope("openid"), Scope("https://www.googleapis.com/auth/userinfo.email"),
            Scope("https://www.googleapis.com/auth/drive.appdata")
        )).build()
)

fun Context.queueBackup() {
    val work = OneTimeWorkRequestBuilder<BackupWorker>()
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .setInitialDelay(3, TimeUnit.SECONDS).build()
    WorkManager.getInstance(this).enqueueUniqueWork("journal-backup", ExistingWorkPolicy.REPLACE, work)
}

private val backupLock = Mutex()

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = backupLock.withLock {
        val store = applicationContext.journal
        val snapshot = store.data.first()
        val link = snapshot.drive?.takeIf { it.pending } ?: return Result.success()
        try {
            val auth = applicationContext.authorizeDrive(link.email).await()
            val token = auth.accessToken ?: throw DriveProblem("Reconnect to allow Drive backups.")
            currentCoroutineContext().ensureActive()
            // A later edit may replace this work. Finish recording a successful upload
            // before the next worker reads the remote version.
            withContext(NonCancellable + Dispatchers.IO) {
                if (store.data.first().drive != link) return@withContext
                val file = GoogleDrive(token).upload(snapshot)
                store.updateData { current ->
                    if (current.drive != link) current else current.copy(drive = link.copy(
                        file = file, backedUp = System.currentTimeMillis(), pending = current != snapshot,
                        problem = null
                    ))
                }
            }
            return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val issue = when (e) {
                is DriveProblem -> e.detail
                is IOException -> "Network or storage unavailable. Backup will retry."
                else -> "Backup paused. Check Drive access and reconnect."
            }
            store.updateData { if (it.drive == link) it.copy(drive = link.copy(problem = issue)) else it }
            return if (e is IOException) Result.retry() else Result.success()
        }
    }
}
