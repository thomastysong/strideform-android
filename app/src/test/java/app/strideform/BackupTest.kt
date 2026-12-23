package app.strideform

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class BackupTest {
    private val user = """{"sub":"one","email":"test@example.org","email_verified":true}"""
    private val file = """{"id":"abc","version":"2"}"""
    private val listing = """{"files":[$file]}"""
    private val account = DriveLink("one", "test@example.org")
    private val date = "2026-12-12"
    private val data = Journal(
        profile = "Alex", drive = account, active = Workout(date, programs.first()),
        schedule = mapOf(date to programs.last()), days = mapOf(date to CheckIn(steps = 800)),
        cycles = listOf(Cycle("Notes", date, null, "private")),
        meals = listOf(Meal(date, "Lunch", "Rice", 100.0, 2.0, 22.0, 0.3, true))
    )

    @Test fun fullJournalRoundTripExcludesGoogleConnection() {
        val bytes = data.archive()
        assertTrue(bytes.decodeToString().contains("\"start\":${data.active!!.start}"))
        assertFalse(bytes.decodeToString().contains(account.email))
        assertEquals(data.copy(drive = null), readBackup(bytes.inputStream()).journal)
        val synced = data.copy(drive = account.copy(pending = false))
        assertTrue(synced.edited { it.copy(profile = "New name") }.drive!!.pending)
        assertNull(synced.edited { it.copy(drive = null) }.drive)
    }

    @Test fun rejectsInvalidAndIncompatibleImports() {
        val unknown = data.copy(routines = listOf(Routine("X", listOf("Unknown lift"))))
        val badDay = data.copy(days = mapOf("invalid" to CheckIn()))
        for (bytes in listOf(unknown.archive(), badDay.archive(), "{}".encodeToByteArray(),
            data.archive().decodeToString().replace("strideform/1", "strideform/2").encodeToByteArray())) {
            assertThrows(Exception::class.java) { readBackup(bytes.inputStream()) }
        }
    }

    private fun MockWebServer.reply(body: String) = enqueue(MockResponse().setBody(body))

    @Test fun createInAppDataThenRestoreOnFreshInstall() {
        MockWebServer().use { server ->
            val drive = GoogleDrive("test", server.url("/"))
            server.reply(user)
            server.reply("""{"files":[]}""")
            server.reply(file)
            assertEquals(DriveFile("abc", "2"), drive.upload(data))
            server.takeRequest()
            assertEquals("appDataFolder", server.takeRequest().requestUrl!!.queryParameter("spaces"))
            val create = server.takeRequest()
            assertEquals("POST", create.method)
            assertTrue(create.body.readUtf8().contains("appDataFolder"))
            server.reply(user)
            server.reply(listing)
            server.reply(data.archive().decodeToString())
            val restored = drive.inspect(null)
            assertEquals(data.copy(drive = null), restored.backup!!.journal)
            assertFalse(restored.link!!.pending)
            assertEquals(DriveFile("abc", "2"), restored.link.file)
        }
    }

    @Test fun emptyFirstPageDoesNotHideExistingBackup() {
        MockWebServer().use { server ->
            val drive = GoogleDrive("test", server.url("/"))
            server.reply(user)
            server.reply("""{"files":[],"nextPageToken":"abc+/="}""")
            server.reply(listing)
            server.reply(data.archive().decodeToString())
            assertEquals(data.copy(drive = null), drive.inspect(null).backup!!.journal)
            server.takeRequest()
            assertTrue(server.takeRequest().requestUrl!!.queryParameter("fields")!!.contains("nextPageToken"))
            assertEquals("abc+/=", server.takeRequest().requestUrl!!.queryParameter("pageToken"))
        }
    }

    @Test fun lostUploadResponseAndRetryAdoptTheMatchingVersionWithoutRewriting() {
        MockWebServer().use { server ->
            val drive = GoogleDrive("test", server.url("/"))
            server.reply(user)
            server.reply("""{"files":[]}""")
            server.enqueue(MockResponse().setResponseCode(504))
            server.reply(listing)
            server.reply(data.archive().decodeToString())
            assertEquals(DriveFile("abc", "2"), drive.upload(data))
            server.reply(user)
            server.reply(listing)
            server.reply(data.archive().decodeToString())
            val stale = data.copy(drive = account.copy(file = DriveFile("abc", "1")))
            assertEquals(DriveFile("abc", "2"), drive.upload(stale))
            assertEquals(8, server.requestCount)
        }
    }

    @Test fun updateOnlyTheLinkedAccountsUnchangedBackup() {
        MockWebServer().use { server ->
            val drive = GoogleDrive("test", server.url("/"))
            val linked = data.copy(drive = account.copy(file = DriveFile("abc", "2")))
            server.reply(user)
            server.reply(listing)
            server.enqueue(MockResponse().setBody(file).setHeader("ETag", "v2"))
            server.reply("""{"id":"abc","version":"3"}""")
            assertEquals("3", drive.upload(linked).version)
            repeat(3) { server.takeRequest() }
            val update = server.takeRequest()
            assertEquals("PATCH", update.method)
            assertEquals("v2", update.getHeader("If-Match"))
            assertEquals(linked.copy(drive = null), readBackup(update.body.inputStream()).journal)
            server.reply(user)
            server.reply(listing)
            server.reply(data.copy(profile = "Different").archive().decodeToString())
            assertThrows(DriveProblem::class.java) { drive.upload(data) }
            server.reply(user.replace("one", "two"))
            assertThrows(DriveProblem::class.java) { drive.upload(linked) }
            assertEquals(8, server.requestCount)
        }
    }
}
