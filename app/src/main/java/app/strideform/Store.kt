package app.strideform

import android.content.Context
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

private val format = Json { ignoreUnknownKeys = true }

object JournalSerializer : Serializer<Journal> {
    override val defaultValue = Journal()
    override suspend fun readFrom(input: InputStream): Journal =
        format.decodeFromString(input.readBytes().decodeToString())

    override suspend fun writeTo(t: Journal, output: OutputStream) {
        output.write(format.encodeToString(Journal.serializer(), t).encodeToByteArray())
    }
}

val Context.journal by dataStore("journal.json", JournalSerializer)
