package app.strideform

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

private val network = OkHttpClient.Builder().callTimeout(45, TimeUnit.SECONDS)
    .followRedirects(false).retryOnConnectionFailure(false).build()
private val json = Json { ignoreUnknownKeys = true }
private val mime = "application/json".toMediaType()

@Serializable
private data class GoogleUser(val sub: String, val email: String, val email_verified: Boolean)

@Serializable
private data class Listing(val files: List<DriveFile>, val incompleteSearch: Boolean = false,
                           val nextPageToken: String? = null)

class DriveProblem(val detail: String) : Exception(detail)

data class BackupPreview(val link: DriveLink?, val backup: Backup?)

class GoogleDrive(private val token: String,
                  private val base: HttpUrl = "https://www.googleapis.com/".toHttpUrl()) {
    private fun request(path: String) = Request.Builder().url(requireNotNull(base.resolve(path)))
        .header("Authorization", "Bearer $token")

    private fun <T> execute(builder: Request.Builder, read: (Response) -> T): T =
        network.newCall(builder.build()).execute().use { response ->
            when (response.code) {
                401, 403 -> throw DriveProblem("Drive access denied. Check permissions and storage, then reconnect.")
                404, 412 -> throw DriveProblem("The Drive copy changed. Check Drive before backing up again.")
                in 500..599, 429 -> throw IOException()
            }
            if (!response.isSuccessful) throw DriveProblem("Couldn’t access your Drive backup. Retry later.")
            read(response)
        }

    private fun account(): GoogleUser = execute(request("oauth2/v3/userinfo")) {
        json.decodeFromString<GoogleUser>(it.body!!.string()).also { user ->
            require(user.email_verified && user.sub.isNotBlank() && user.email.isNotBlank())
        }
    }

    private fun latest(): DriveFile? {
        val url = base.newBuilder().addPathSegments("drive/v3/files")
            .addQueryParameter("spaces", "appDataFolder")
            .addQueryParameter("q", "name = 'strideform.json' and trashed = false")
            .addQueryParameter("fields", "nextPageToken,incompleteSearch,files(id,version)")
            .addQueryParameter("orderBy", "modifiedTime desc")
            .addQueryParameter("pageSize", "1").build()
        var page = url
        while (true) {
            val result = execute(request(page.toString())) {
                json.decodeFromString<Listing>(it.body!!.string())
            }
            if (result.incompleteSearch) throw IOException()
            result.files.firstOrNull()?.let { return it }
            val token = result.nextPageToken ?: return null
            page = url.newBuilder().addQueryParameter("pageToken", token).build()
        }
    }

    private fun download(file: DriveFile): Backup =
        execute(request("drive/v3/files/${file.id}?alt=media")) { response ->
            readBackup(response.body!!.byteStream())
        }

    fun inspect(expected: DriveLink?): BackupPreview {
        val user = account()
        if (expected != null && user.sub != expected.subject) throw DriveProblem("Select the linked Google account.")
        val file = latest()
        val backup = file?.let(::download)
        val link = DriveLink(user.sub, user.email, file, backup?.created ?: 0, pending = backup == null)
        return BackupPreview(link, backup)
    }

    fun upload(journal: Journal): DriveFile {
        val link = requireNotNull(journal.drive)
        if (account().sub != link.subject) throw DriveProblem("Reconnect the linked Google account.")
        val file = latest()
        if (file != link.file) {
            // A previous upload can succeed even if its response never reaches the worker.
            if (file != null && download(file).journal == journal.copy(drive = null)) return file
            throw DriveProblem("Drive changed on another device. Check Drive to restore its copy.")
        }
        val content = journal.archive().toRequestBody(mime)
        val upload = "upload/drive/v3/files"
        val builder = if (file == null) {
            val metadata = """{"name":"strideform.json","parents":["appDataFolder"]}"""
            val body = MultipartBody.Builder().setType("multipart/related".toMediaType())
                .addPart(metadata.toRequestBody(mime)).addPart(content).build()
            request("$upload?uploadType=multipart&fields=id,version").post(body)
        } else {
            val tag = execute(request("drive/v3/files/${file.id}?fields=id,version")) {
                if (json.decodeFromString<DriveFile>(it.body!!.string()) != file)
                    throw DriveProblem("Drive changed during backup. Check Drive to restore its copy.")
                it.header("ETag")
            }
            request("$upload/${file.id}?uploadType=media&fields=id,version")
                .apply { if (tag != null) header("If-Match", tag) }.patch(content)
        }
        return try {
            execute(builder) { json.decodeFromString<DriveFile>(it.body!!.string()) }
        } catch (failure: IOException) {
            // Reconcile the attempted snapshot before a queued edit replaces it.
            val saved = latest()
            if (saved != null && saved != file && download(saved).journal == journal.copy(drive = null)) saved
            else throw failure
        }
    }
}
