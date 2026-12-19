package de.arbeitszeiten

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.documentfile.provider.DocumentFile
import androidx.room.*
import java.time.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*

@Entity data class Snapshot(@PrimaryKey val id: Int = 1, val content: String)

@Dao
interface Journal {
    @Query("SELECT * FROM Snapshot WHERE id=1") suspend fun get(): Snapshot?

    @Upsert suspend fun put(value: Snapshot)
}

@Database(entities = [Snapshot::class], version = 1, exportSchema = false)
abstract class Ledger : RoomDatabase() {
    abstract fun journal(): Journal
}

private val Context.settings by preferencesDataStore("settings")
private val target = stringPreferencesKey("weeklyFolder")
private val owned = stringSetPreferencesKey("weeklyExports")

// The entire validated ledger is committed as one SQLite row. No partial restore can be observed.
class Repository(
    private val context: Context,
    private val clock: Clock,
    private val db: Ledger =
        Room.databaseBuilder(context, Ledger::class.java, "arbeitszeiten.db").build(),
) {
    private val mutex = Mutex()
    private val state = MutableStateFlow<Book?>(null)
    val book = state.asStateFlow()

    suspend fun load(): Book? =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                state.value
                    ?: db.journal()
                        .get()
                        ?.let { codec.decodeFromString<Book>(it.content) }
                        ?.also { state.value = it }
            }
        }

    suspend fun save(before: Book?, after: Book) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                check(state.value == before) { "Daten geändert. Bitte erneut öffnen." }
                db.journal().put(Snapshot(content = codec.encodeToString(after)))
                state.value = after
            }
        }

    private fun root(uri: Uri) =
        checkNotNull(DocumentFile.fromTreeUri(context, uri)) { "Ordner nicht erreichbar" }

    private fun read(dir: DocumentFile) = Backup.restore { name ->
        val file = dir.findFile(name) ?: error("Datei fehlt")
        context.contentResolver.openInputStream(file.uri)!!.use { it.readBytes() }
    }

    suspend fun preview(uri: Uri) = withContext(Dispatchers.IO) { read(root(uri)) }

    suspend fun export(uri: Uri, value: Book, automatic: Boolean = false) =
        withContext(Dispatchers.IO) {
            val dir = root(uri)
            val now = OffsetDateTime.now(clock)
            val name = Backup.folder(now)
            check(dir.findFile(name) == null) { "Sicherung existiert bereits" }
            val folder = checkNotNull(dir.createDirectory(name)) { "Ordner nicht beschreibbar" }
            Backup.export(value, now).forEach { (file, bytes) ->
                val dest = checkNotNull(folder.createFile("text/csv", file)) { file }
                context.contentResolver.openOutputStream(dest.uri)!!.use { it.write(bytes) }
            }
            check(read(folder) == value) { "Sicherung konnte nicht verifiziert werden" }
            if (automatic)
                context.settings.edit { prefs ->
                    val names = (prefs[owned].orEmpty() + name).sorted()
                    val old = names.dropLast(value.options.keep)
                    old.forEach { filename -> dir.findFile(filename)?.let { check(it.delete()) } }
                    prefs[owned] = (names - old.toSet()).toSet()
                }
            name
        }

    suspend fun restore(uri: Uri, before: Book?, after: Book) {
        if (before != null) export(uri, before)
        save(before, after)
    }

    suspend fun folder(uri: Uri) {
        context.settings.edit {
            if (it[target] != uri.toString()) it.remove(owned)
            it[target] = uri.toString()
        }
    }

    suspend fun weekly() {
        val current = load() ?: return
        if (current.options.weekly)
            export(
                Uri.parse(context.settings.data.first()[target] ?: error("Ordner fehlt")),
                current,
                true,
            )
    }
}
