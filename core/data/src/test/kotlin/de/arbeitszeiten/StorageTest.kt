package de.arbeitszeiten

import androidx.room.Room
import java.time.*
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StorageTest {
    private val now = "2026-12-18T14:03:05+01:00".time()
    private val d = "2026-12-17".date()
    private val ctx
        get() = RuntimeEnvironment.getApplication()

    private val db by lazy { Room.inMemoryDatabaseBuilder(ctx, Ledger::class.java).build() }
    private val clock = Clock.fixed(now.toInstant(), now.offset)
    private val repo by lazy { Repository(ctx, clock, db) }
    private val uid = byteArrayOf(11, 22, 33, 44)
    private val badge = Badge.learn("Werk", uid, uid)
    private val b = Book(Options(d.toString(), badges = listOf(badge)))
    private val day =
        Day(
            pairs = listOf(Span("${d}T08:00+01:00", "${d}T16:30+01:00")),
            breaks = listOf(Span("${d}T12:00+01:00", "${d}T12:30+01:00")),
            note = "ä;Ö\n\"Tag\"",
            absence = "Urlaub",
            half = true,
            adjustment = -120,
            reason = "Abgleich",
        )
    private val data = b.edit(d, day, now.toString())

    @After
    fun close() {
        db.close()
    }

    @Test
    fun A26_A27_A34() = runBlocking {
        repo.save(null, data)
        val edited =
            data.edit(
                d,
                day.copy(pairs = listOf(day.pairs.first().copy(start = "${d}T07:30+01:00"))),
                now.toString(),
            )
        repo.save(data, edited)
        val loaded = Repository(ctx, clock, db).load()!!
        assertEquals(edited, loaded)
        val log = loaded.day(d).history.last()
        assertTrue(
            log.old.contains("08:00") && log.new.contains("07:30") && log.at == now.toString()
        )
        assertEquals(-120, loaded.day(d).adjustment)
        assertEquals(30, loaded.balance(d, now.toString()) - data.balance(d, now.toString()))
    }

    @Test
    fun A1_A2_A5_A25_A60_A61_A62() = runBlocking {
        val tap = Clock.fixed("${d}T07:30+01:00".time().toInstant(), now.offset)
        val first = b.stamp(tap, "Fingerabdruck")
        repo.save(null, first)
        assertEquals("07:30", repo.load()!!.day(d).open!!.start.time().hm())
        assertEquals("Fingerabdruck", first.day(d).open!!.via)
        repo.save(first, b)
        assertNull(repo.load()!!.active)
        assertFalse(badge.matches(byteArrayOf(2)))
        assertTrue(badge.matches(uid))
        val next = b.stamp(tap, "Ausweis")
        repo.save(b, next)
        val last = next.stamp(Clock.offset(tap, Duration.ofMinutes(525)), "PIN")
        repo.save(next, last)
        assertEquals("Ausweis", last.day(d).pairs.single().via)
        assertEquals(480, repo.load()!!.result(d, now.toString()).net)
        assertNotNull(b.rules(d).balanceWarning(215 * 60 + last.result(d, now.toString()).delta))
    }

    @Test
    fun A35() = runBlocking {
        val demo = b.demo(d)
        repo.save(null, demo)
        val start = System.nanoTime()
        val book = Repository(ctx, clock, db).load()!!
        val series =
            dates(book.options.start.date(), d)
                .map { book.result(it, now.toString()).delta }
                .toList()
        assertTrue(series.size >= 1095)
        assertTrue(System.nanoTime() - start < 1_000_000_000L)
    }

    @Test
    fun A44_A45_A49_A65() = runBlocking {
        repo.save(null, data)
        val archive = Backup.export(repo.load()!!, now)
        assertEquals("Arbeitszeiten_2026-12-18_14-03-05", Backup.folder(now))
        assertEquals(10, archive.size)
        assertTrue(archive.values.all { it.decodeToString().startsWith("\uFEFF") })
        assertFalse(archive.values.any { it.decodeToString().contains("11, 22, 33, 44") })
        val restored = Backup.restore(archive::getValue)
        assertEquals(data, restored)
        val again = Backup.export(restored, now)
        archive.forEach { (k, v) -> assertArrayEquals(v, again[k]) }
    }

    @Test
    fun A46_A47_A48() = runBlocking {
        repo.save(null, data)
        val files = Backup.export(data, now)
        fun failure(bad: Archive, message: String) {
            val ex = assertThrows(Exception::class.java) { Backup.restore(bad::getValue) }
            assertTrue(ex.message, ex.message!!.contains(message))
        }
        failure(files - "tage.csv", "tage.csv")
        failure(files + ("tage.csv" to byteArrayOf()), "Prüfsumme")
        val manifest = files.getValue("manifest.csv").decodeToString()
        failure(
            files + ("manifest.csv" to manifest.replace("\"1\";", "\"2\";").toByteArray()),
            "neuerer",
        )
        val old = files.getValue("tage.csv")
        val invalid = old.decodeToString().replace(d.toString(), "2026-13-42").toByteArray()
        failure(
            files +
                mapOf(
                    "tage.csv" to invalid,
                    "manifest.csv" to manifest.replace(old.sha256(), invalid.sha256()).toByteArray(),
                ),
            "tage.csv Zeile 2",
        )
        assertEquals(data, repo.load())
    }
}
