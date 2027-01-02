package app.localmind.assistant

import androidx.test.core.app.ApplicationProvider
import app.localmind.assistant.data.books.BookShelf
import app.localmind.assistant.data.books.PaperMarkStore
import app.localmind.assistant.data.files.KeyWrapper
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.data.local.ConversationEntity
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.local.MessageEntity
import app.localmind.assistant.data.persona.PersonaRepository
import app.localmind.assistant.data.reading.HighlightStore
import app.localmind.assistant.data.study.Flashcard
import app.localmind.assistant.data.study.FlashcardRepository
import app.localmind.assistant.data.study.Grade
import app.localmind.assistant.data.study.StudyBook
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.data.suggest.KeptCard
import app.localmind.assistant.data.suggest.Suggestions
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.domain.books.Book
import app.localmind.assistant.domain.books.Kinds
import app.localmind.assistant.domain.books.MarkColour
import app.localmind.assistant.domain.books.PageBox
import app.localmind.assistant.domain.books.PaperMark
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import app.localmind.assistant.domain.persona.BuiltInPersonas
import app.localmind.assistant.domain.persona.SpeechLanguage
import app.localmind.assistant.domain.suggest.FilePapers
import app.localmind.assistant.domain.suggest.ReadingCards
import app.localmind.assistant.domain.suggest.SuggestRoom
import app.localmind.assistant.domain.suggest.TagNotes
import app.localmind.assistant.domain.suggest.WordCards
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode
import java.io.File

/** (3.1.1) Suggestions over the app's own stores: found, done, undone, and nothing locked looked at. */
@RunWith(RobolectricTestRunner::class)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenCheckSuggest {
    private object Vault : KeyWrapper {
        override fun wrap(key: ByteArray) = key.reversedArray()
        override fun unwrap(wrapped: ByteArray) = wrapped.reversedArray()
        override fun inHardware() = true
    }
    private val app = ApplicationProvider.getApplicationContext<LocalMindApp>()
    private val recall = app.recall.get()
    @Suppress("UNCHECKED_CAST") private fun <T> of(name: String): T = recall.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(recall) as T
    private val notes: NotesStore = of("notes"); private val shelf: BookShelf = of("shelf"); private val highlights: HighlightStore = of("highlights"); private val dao: LocalMindDao = of("dao")
    private val marks = PaperMarkStore(app); private val cards = FlashcardRepository(dao); private val study = StudyBook(app)
    private fun make() = Suggestions(app, shelf, marks, notes, highlights, cards, study, dao, { recall }, PersonaRepository(dao))
    private val s = make()
    private val now = System.currentTimeMillis(); private val day = 86_400_000L

    @Before fun start() {
        Sealed.install(File(app.noBackupFilesDir, "suggest-seal"), Vault) {}
        Locks.install(app.filesDir, File(app.noBackupFilesDir, "suggest-locks"), FakeFinger()) { 0L }
    }
    @After fun end() { Locks.close() }

    private fun paper(id: String, title: String, about: String, on: List<String> = emptyList()) = Book(id = id, kind = Kinds.PAPER, title = title, about = about, shelves = on, file = "file:///$id.pdf", fileName = "$id.pdf")
    private fun old(id: String, text: String) = Note(id, text, now - 3 * day, now - 2 * day)
    private fun give(vararg n: Note) = notes.mergeBackup(Json.encodeToString(ListSerializer(Note.serializer()), n.toList()))
    private val tutor = BuiltInPersonas.all.first { it.speech == SpeechLanguage.MANDARIN }.id
    private suspend fun taught(chat: String, words: String, at: Long = now) {
        dao.upsertConversation(ConversationEntity(chat, "Lesson", tutor, "m", null, null, false, at, at))
        dao.insertMessage(MessageEntity(id = "$chat-1", conversationId = chat, role = "ASSISTANT", content = words, modelIdUsed = null, personaIdUsed = null, createdAt = at))
    }
    private inline fun <reified T> one(): T? = s.found.value.orEmpty().filterIsInstance<T>().singleOrNull()

    @Test
    fun `papers go to their shelf, and come off it again`(): Unit = runBlocking {
        val thermo = shelf.createShelf("Thermo"); val markets = shelf.createShelf("Markets")
        shelf.addAll(listOf(
            paper("1", "Thermodynamics", "Equilibrium, entropy and free energy", listOf(thermo.id)), paper("2", "Gold prices", "Commodity markets and inflation", listOf(markets.id)),
            paper("g", "On the equilibrium of substances", "Free energy and entropy")
        ))
        s.look()
        val f = one<FilePapers>()!!
        assertEquals(listOf("g" to thermo.id), f.papers.map { it.book to it.shelf })
        assertTrue("nothing has moved yet", shelf.books.value.first { it.id == "g" }.shelves.isEmpty())
        // You choose the other one.
        s.file(f.papers.map { it.copy(shelf = markets.id, shelfName = markets.name) })
        assertEquals(listOf(markets.id), shelf.books.value.first { it.id == "g" }.shelves)
        assertNull(one<FilePapers>())
        assertEquals("Put “On the equilibrium of substances” on Markets", s.state.value.done.single().said)
        // Another app's life later, it can still be taken back, and isn't offered again at once.
        val later = make(); later.look(); later.undo(later.state.value.done.single().id)
        assertTrue(shelf.books.value.first { it.id == "g" }.shelves.isEmpty())
        assertTrue(later.state.value.done.isEmpty() && later.found.value.orEmpty().none { it is FilePapers })
    }

    @Test
    fun `notes get a tag you use, and lose it with what you wrote since kept`(): Unit = runBlocking {
        val long = "The gold price follows real yields more closely than it follows inflation."
        val src = NoteSource(SourceKind.BOOK, "Gold")
        give(old("a", long).copy(source = src), old("b", "One #econ").copy(source = src), old("c", "Two #econ").copy(source = src))
        s.look()
        val t = one<TagNotes>()!!
        assertEquals("econ" to listOf("a"), t.tag to t.notes.map { it.id })
        s.tag(t.tag, listOf("a"))
        assertEquals("$long\n\n#econ", notes.get("a")!!.text)
        notes.save(notes.get("a")!!.copy(text = "$long\n\n#econ\n\nAnd more."))
        s.undo(s.state.value.done.single().id)
        assertEquals("$long\n\nAnd more.", notes.get("a")!!.text)
    }

    private val passages = listOf("The free energy is the least it can be at equilibrium.", "A drop is round because a sphere has the least surface.")

    @Test
    fun `what's marked in a paper makes cards once, and undo takes them away`(): Unit = runBlocking {
        val id = "0f8b1c2e-1111-4222-8333-444455556666"
        shelf.put(paper(id, "Gibbs on equilibrium", ""))
        marks.change(id) { passages.mapIndexed { i, p -> PaperMark("m$i", i, MarkColour.GREEN, p, listOf(PageBox(0.1f, 0.1f, 0.2f, 0.12f)), i.toLong()) } }
        // As the viewer does: each is a highlight that comes back as well.
        passages.forEach { highlights.add(it, "Gibbs on equilibrium", "SlothBooks") }
        s.look()
        assertNull("two aren't enough, nor the same two twice", one<ReadingCards>())
        notes.add("", quote = "Two phases in contact share the same potential.", source = NoteSource(SourceKind.BOOK, "Gibbs on equilibrium", "p. 7", book = id))
        s.look()
        val r = one<ReadingCards>()!!
        assertEquals("From 2 highlights and 1 quote. You'll see each card first.", r.why); assertEquals(setOf(0, 1, 6), r.passages.map { it.page }.toSet())

        study.settings { it.copy(languages = listOf("zh")) }
        val kept = listOf("Why is a drop round?" to "A sphere has the least surface.", "What is least at equilibrium?" to "The free energy.").map { (q, a) -> KeptCard(StudyLanguage.IDEAS, q, "", a, "Gibbs, p. 1") }
        assertEquals(2, s.keep(kept, r.name, r.passages))
        assertEquals(0, s.keep(kept, r.name, r.passages))
        assertNull("not offered of the same words again", one<ReadingCards>())
        assertEquals("they come up in reviews, whatever languages were chosen", listOf("zh", "idea"), study.state.value.settings.languages)
        val mine = dao.getAllVocabulary(); assertEquals(setOf(StudyLanguage.IDEAS.code), mine.map { it.targetLanguage }.toSet())
        cards.review(mine[0].run { Flashcard(id, StudyLanguage.IDEAS, term, "", translation, exampleSentence, easeFactor, intervalDays, nextReviewAt, cefrLevel) }, Grade.GOOD)
        val d = s.state.value.done.single()
        assertEquals("Made 2 cards from Gibbs on equilibrium", d.said); assertEquals(1, s.reviewed(d))
        s.undo(d.id)
        assertTrue(dao.getAllVocabulary().isEmpty())
        assertEquals("the passages can make others", 3, one<ReadingCards>()!!.passages.size)
    }

    @Test
    fun `a tutor's new words, but not an old chat's, nor a locked one's`(): Unit = runBlocking {
        val list = "时间 – shíjiān – time\n机会 – jīhuì – chance\n银行 – yínháng – bank"
        taught("old", list, now - 40 * day)
        s.look(); assertNull(one<WordCards>())
        taught("new", list)
        s.look()
        assertEquals(listOf("时间", "机会", "银行"), one<WordCards>()!!.words.map { it.term })
        assertEquals("shíjiān", one<WordCards>()!!.words[0].pronunciation)
        Sealed.turnOn(everything = true); Locks.finish(Locks.begin())
        app.chatLocks.get().lock("new"); app.chatLocks.get().bringOut("new")
        s.look(); assertNull("locked, even while it's open", one<WordCards>())
    }

    @Test
    fun `not now, a room switched off, and it's all kept sealed`(): Unit = runBlocking {
        Sealed.turnOn(everything = true)
        taught("new", "时间 – shíjiān – time\n机会 – jīhuì – chance\n银行 – yínháng – bank")
        s.look()
        assertFalse(s.notNow(one<WordCards>()!!))
        assertNull(one<WordCards>())
        taught("more", "动物 – dòngwù – animal\n森林 – sēnlín – forest\n河流 – héliú – river")
        s.look(); assertEquals("new ones still come", 3, one<WordCards>()!!.words.size)
        s.setOn(SuggestRoom.STUDY, false)
        assertTrue(s.found.value!!.isEmpty())
        s.opened(); assertFalse("Today has said it", s.mentions()); assertTrue(s.mentions(now + 2 * day))
        val f = File(app.filesDir, "suggest/suggest.json")
        assertFalse(f.readBytes().toString(Charsets.UTF_8).contains("时间"))
        assertEquals(s.state.value, make().also { it.look() }.state.value)
    }
}
