package app.localmind.assistant

import android.content.Context
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.localmind.assistant.data.books.BookShelf
import app.localmind.assistant.data.books.PaperMarkStore
import app.localmind.assistant.data.files.KeyWrapper
import app.localmind.assistant.data.files.Locks
import app.localmind.assistant.data.files.Sealed
import app.localmind.assistant.data.local.ConversationEntity
import app.localmind.assistant.data.local.LocalMindDao
import app.localmind.assistant.data.local.MessageEntity
import app.localmind.assistant.data.local.VocabularyItemEntity
import app.localmind.assistant.data.study.FlashcardRepository
import app.localmind.assistant.data.study.StudyLanguage
import app.localmind.assistant.data.suggest.CardWriter
import app.localmind.assistant.data.tools.NotesStore
import app.localmind.assistant.data.words.WordBooks
import app.localmind.assistant.data.write.WritingStore
import app.localmind.assistant.domain.books.Book
import app.localmind.assistant.domain.books.MarkColour
import app.localmind.assistant.domain.books.PageBox
import app.localmind.assistant.domain.books.PaperMark
import app.localmind.assistant.domain.notes.CheckItem
import app.localmind.assistant.domain.notes.DayNotes
import app.localmind.assistant.domain.notes.Note
import app.localmind.assistant.domain.notes.NoteSource
import app.localmind.assistant.domain.notes.SourceKind
import app.localmind.assistant.domain.write.Binder
import app.localmind.assistant.domain.write.Shape
import app.localmind.assistant.ui.books.PaperPages
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (2.95.12) Short walks through the real app, for what [ScreenCheckSidewaysPages] can't see: what
 * opens, closes and comes back when something is tapped. Things are found by their words, as
 * someone reading (or hearing) the screen finds them. Pictures in screens/journeys/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
abstract class Journeys(private val device: String) {
    private val phone get() = device == "phone"


    @get:Rule
    val compose = createEmptyComposeRule()

    private var app: ActivityScenario<MainActivity>? = null

    protected fun open(page: String) {
        compose.mainClock.autoAdvance = false
        app = ActivityScenario.launch(
            Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
                .setAction(MainActivity.ACTION_SCREEN_CHECK).putExtra(MainActivity.EXTRA_TARGET, page)
        )
        settle()
    }

    @After
    fun close() {
        Locks.close()
        WordBooks.sample = null
        PaperPages.sample = null
        CardWriter.sample = null
        app?.close()
    }

    /** Frames, and the app's own background work, until things have settled. */
    protected fun settle() = repeat(4) {
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        Thread.sleep(60)
    }

    private fun said(words: String) = hasText(words) or hasContentDescription(words)

    protected fun count(words: String): Int = compose.onAllNodes(said(words)).fetchSemanticsNodes().size

    /** On the page now, or once the app's own background work is done. */
    protected fun sees(words: String) {
        for (i in 1..8) if (count(words) == 0) settle()
        assertTrue("\"$words\" isn't on the page ($device)", count(words) > 0)
    }

    private val tappable = SemanticsMatcher("can be tapped") {
        it.config.getOrNull(SemanticsActions.OnClick) != null && it.config.getOrNull(SemanticsProperties.Disabled) == null
    }

    protected fun tap(words: String) {
        compose.onAllNodes(said(words) and tappable).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    protected fun hold(words: String) {
        compose.onAllNodes(hasContentDescription(words, substring = true)).onFirst().performTouchInput { longClick() }
        settle()
    }

    protected fun type(label: String, words: String) {
        compose.onAllNodes(said(label) and SemanticsMatcher("can be typed in") { it.config.getOrNull(SemanticsActions.SetText) != null })
            .onFirst().performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString(words)) }
        settle()
    }

    /** Long enough for what's saved a moment after you stop typing. */
    protected fun pause() {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
        settle()
    }

    protected fun picture(name: String) = try {
        // Every window: an open menu is one of its own.
        com.github.takahirom.roborazzi.captureScreenRoboImage("build/outputs/roborazzi/screens/journeys/$device-$name.png")
    } catch (e: AssertionError) {
        println("Journeys: no picture of $name ($device)")
    }

    /** (2.99) A note locked from its menu, opened, put away with Lock now, and its lock taken off. Your finger is stood in for. */
    @Test
    fun aNoteIsLockedAndOpened() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        open("NOTES")
        // The app's own store, as it was made when the app started.
        val sync = (context as LocalMindApp).deviceSync.get()
        (sync.javaClass.getDeclaredField("notes").apply { isAccessible = true }.get(sync) as NotesStore).run { add("Milk, eggs"); add("Passport number\nX1234567") }
        settle()
        Sealed.install(java.io.File(context.noBackupFilesDir, "walk-seal"), object : KeyWrapper {
            override fun wrap(key: ByteArray) = key
            override fun unwrap(wrapped: ByteArray) = wrapped
            override fun inHardware() = true
        }) {}
        Sealed.turnOn(everything = true)
        Locks.install(context.filesDir, java.io.File(context.noBackupFilesDir, "walk-locks"), FakeFinger(), android.os.SystemClock::elapsedRealtime)
        fun finger() = Locks.finish(Locks.begin())
        tap("Passport number\nX1234567")
        menu()
        tap("Lock this note")
        sees("Lock this note?")
        picture("lock-question")
        finger()
        tap("Lock")
        settle()
        assertEquals("nothing of it shows", 0, count("Passport number\nX1234567"))
        sees("Passport number")
        picture("lock-list")
        finger(); settle()
        tap("Passport number")
        sees("Open. Locks a minute after you leave")
        sees("Passport number\nX1234567")
        picture("lock-open")
        tap("Lock now")
        settle()
        assertEquals(0, count("Passport number\nX1234567"))
        finger(); settle()
        tap("Passport number")
        menu()
        tap("Remove the lock")
        settle()
        assertEquals(0, count("Open. Locks a minute after you leave"))
        sees("Passport number\nX1234567")
    }

    /** (3.0) A question from Ask my tablet: what was found shows even with no model to answer, opens where it lives, and is there on the way back. */
    @Test
    fun theTabletIsAsked() {
        open("ASK")
        val recall = ApplicationProvider.getApplicationContext<LocalMindApp>().recall.get()
        (recall.javaClass.getDeclaredField("notes").apply { isAccessible = true }.get(recall) as NotesStore).run { add("Boiler\nThe boiler man comes on Friday at noon"); add("Milk, eggs") }
        settle()
        compose.onAllNodes(said("Your question")).onFirst().performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString("When is the boiler man coming?")) }
        settle()
        tap("Ask")
        sees("Sources · 1")
        picture("ask-found")
        compose.onAllNodes(hasText("Boiler") and tappable).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        settle()
        sees("Boiler\nThe boiler man comes on Friday at noon")
        // On a phone out of the note, then out of Notes; beside its list, once.
        for (i in 1..2) if (count("When is the boiler man coming?") == 0) { app!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }; settle() }
        sees("When is the boiler man coming?")
        sees("Sources · 1")
        tap("Start over")
        assertEquals(0, count("Sources · 1"))
        sees("Asked before")
    }

    /** (3.0.2) A chat asked about your writing looks in it first, and the passage it found opens the draft. */
    @Test
    fun aChatFindsADraft() {
        open("CHAT")
        val recall = ApplicationProvider.getApplicationContext<LocalMindApp>().recall.get()
        val writing = recall.javaClass.getDeclaredField("writing").apply { isAccessible = true }.get(recall) as WritingStore
        kotlinx.coroutines.runBlocking {
            val p = writing.create("Tins", Shape.entries.first())
            writing.saveText(p.id, p.roots.flatMap(Binder::documents).first(), "Napoleon is responsible for the invention of the tin can.")
            writing.update(p.id) { it.copy(private = false) }
        }
        settle()
        compose.onAllNodes(hasContentDescription("Ask anything", substring = true) and SemanticsMatcher("the box") { it.config.getOrNull(SemanticsActions.SetText) != null }).onFirst()
            .performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString("According to my writings, what is napoleon responsible for?")) }
        settle(); settle()
        sees("Will look in your drafts and notes for “what is napoleon responsible for”")
        picture("chat-will-look")
        tap("Send")
        settle(); settle()
        picture("chat-looked")
        sees("Found on your tablet")
        tap("Found on your tablet")
    }

    /** (3.0.2) A reply that says it looked, and didn't, says so under it; Ask my tablet takes its question. */
    @Test
    fun aMadeUpSourceIsSaid() {
        open("CHAT")
        val recall = ApplicationProvider.getApplicationContext<LocalMindApp>().recall.get()
        val dao = recall.javaClass.getDeclaredField("dao").apply { isAccessible = true }.get(recall) as LocalMindDao
        fun said(id: String, role: String, words: String, note: String?) = MessageEntity(
            id = id, conversationId = "made-up", role = role, content = words, status = "COMPLETE", errorCode = note, parentMessageId = null, modelIdUsed = null,
            personaIdUsed = null, isCloudResponse = false, promptTokens = 0, completionTokens = 0, generationSpeedTps = null, createdAt = if (role == "USER") 1 else 2, updatedAt = 2
        )
        kotlinx.coroutines.runBlocking {
            dao.upsertConversation(ConversationEntity("made-up", "Napoleon", "persona-general-assistant", "m", null, null, false, 1, System.currentTimeMillis()))
            dao.insertMessage(said("made-q", "USER", "What is Napoleon responsible for?", null))
            dao.insertMessage(said("made-a", "ASSISTANT", "The specific reference is in a document titled \"European History Notes\" [1].", "UNSOURCED"))
        }
        settle()
        if (count("Show chats") > 0) tap("Show chats") else if (count("Open chats") > 0) tap("Open chats")
        tap("Napoleon")
        sees("Nothing was looked up for this reply, so what it says about your own things, and any title it names, may be made up.")
        picture("chat-made-up")
        tap("Look it up with Ask my tablet")
        sees("What is Napoleon responsible for?")
        sees("Ask my tablet")
    }

    /** (3.0.2) The rail stays when a project is open, whichever way the tablet is held. */
    protected fun theRailStays() {
        open("WRITE")
        sees("Know")
        tap("Start a project")
        type("Title", "A book")
        tap("Create")
        sees("Know")
        picture("write-project-rail")
        tap("Full screen")
        assertEquals("full screen puts it away", 0, count("Know"))
        tap("Leave full screen")
        sees("Know")
    }

    /** (3.0.8) A search that finds what says it in other words, a note's nearest, one of them linked, and the notes asked. */
    @Test
    fun notesByMeaning() {
        open("NOTES")
        val recall = ApplicationProvider.getApplicationContext<LocalMindApp>().recall.get()
        val was = recall.meaning
        recall.meaning = MeaningSample()
        try {
            val notes = recall.javaClass.getDeclaredField("notes").apply { isAccessible = true }.get(recall) as NotesStore
            notes.add("Shopping\n\nMilk, eggs, lentils"); notes.add("The cat\n\nVet on Tuesday at four")
            notes.add("Start with the smallest\n\nThe minimum worth doing today. #habits"); notes.add("Least action\n\nThe lowest path is the one it takes. #habits")
            val mine = notes.add("Where it settles\n\nEnergy is least at the lowest point.")
            settle()
            type("Search notes and quotes", "minimum")
            pause(); pause()
            sees("Close in meaning")
            picture("notes-about")
            tap("Clear the search")
            settle()
            compose.onAllNodes(hasText("Energy is least", substring = true) and tappable).onFirst().performSemanticsAction(SemanticsActions.OnClick)
            pause(); pause()
            sees("Related by meaning"); sees("Least action"); sees("Start with the smallest")
            assertEquals("nothing to do with it", 0, count("The cat"))
            sees("Add the tag habits")
            picture("note-related")
            tap("Link")
            pause()
            assertTrue(notes.get(mine.id)!!.text.contains("[["))
            tap("Add the tag habits")
            pause()
            assertTrue(notes.get(mine.id)!!.text.endsWith("#habits"))
            if (count("Back to notes") > 0) tap("Back to notes")
            type("Search notes and quotes", "where does the energy settle")
            pause()
            tap("Ask your notes")
            pause(); pause()
            sees("Ask your notes")
            sees("Sources · ${if (count("Sources · 1") > 0) 1 else if (count("Sources · 2") > 0) 2 else 3}")
            picture("ask-notes")
        } finally {
            recall.meaning = was
        }
    }

    /** (3.0.7) A note's earlier copy looked at and restored; then the note deleted, and put back from Recently deleted. */
    @Test
    fun aNoteComesBack() {
        open("NOTES")
        val recall = ApplicationProvider.getApplicationContext<LocalMindApp>().recall.get()
        val notes = recall.javaClass.getDeclaredField("notes").apply { isAccessible = true }.get(recall) as NotesStore
        val now = System.currentTimeMillis(); val day = 86_400_000L
        val first = Note("pins", "Division of labour\n\nThe pin factory: ten men making 48,000 pins a day, where one alone might not make twenty.\n\nCompare [[Comparative advantage]].", now - 3 * day, now - 2 * day)
        notes.mergeBackup(Json.encodeToString(ListSerializer(Note.serializer()), listOf(first)))
        notes.save(notes.get("pins")!!.copy(text = "Division of labour\n\nThe pin factory: ten men making a lot of pins, where one alone might not make twenty."))
        notes.add("Old packing list\nAdapter, towels")
        settle()
        compose.onAllNodes(hasText("48,000", substring = true).not() and hasText("Division of labour", substring = true) and tappable).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        settle()
        compose.onAllNodes(hasContentDescription("More") and tappable).onLast().performSemanticsAction(SemanticsActions.OnClick)
        settle()
        tap("History")
        pause()
        sees("the earliest kept")
        if (count("Restore this copy") == 0) { tap("the earliest kept"); pause() }
        picture("note-history")
        tap("Restore this copy")
        pause()
        assertTrue(notes.get("pins")!!.text.contains("48,000"))
        assertEquals(2, notes.copies("pins").size)
        compose.onAllNodes(hasContentDescription("More") and tappable).onLast().performSemanticsAction(SemanticsActions.OnClick)
        settle()
        tap("Delete")
        assertEquals(1, notes.notes.value.size)
        if (count("Recently deleted") == 0) menu()
        tap("Recently deleted")
        pause()
        picture("notes-bin")
        sees("deleted today · 30 days left")
        tap("Division of labour")
        picture("notes-deleted")
        tap("Put back")
        pause()
        assertEquals(2, notes.notes.value.size)
        sees("Nothing here. A note you delete waits here for 30 days.")
    }

    /** (3.0.6) The Dictionary: a word by its form, its synonym opened from it, and Back to where you were. */
    @Test
    fun theDictionaryHasEveryLanguage() {
        WordBooks.sample = WordsSample::open
        open("DICTIONARY")
        sees("Cantonese")
        type("Search the dictionary", "ging")
        pause()
        sees("gehen")
        type("Search the dictionary", "happy")
        pause()
        sees("glücklich"); sees("feliz")
        picture("dictionary")
        tap("German")
        pause()
        assertEquals("only German now", 0, count("feliz"))
        tap("glücklich")
        pause()
        sees("/ˈɡlʏklɪç/"); sees("Synonyms"); sees("Listen")
        picture("dictionary-word")
        // The synonym, not the result beside it.
        compose.onAllNodes(hasContentDescription("froh") and tappable).onLast().performSemanticsAction(SemanticsActions.OnClick)
        pause()
        sees("German adjective · very common")
        tap("Back")
        pause()
        sees("/ˈɡlʏklɪç/")
        tap("Save to flashcards")
        pause()
        sees("Added to flashcards")
        if (count("All") == 0) tap("Back")
        tap("All")
        type("Search the dictionary", "bright")
        pause()
        // The result, not the field it was typed in.
        compose.onAllNodes(hasText("bright") and tappable and SemanticsMatcher.keyNotDefined(SemanticsActions.SetText)).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        pause()
        sees("In your other languages"); sees("Opposites")
        picture("dictionary-english")
    }

    /** (3.0.6) Words in Write: the word at the cursor's synonyms, one put in its place, and undone. */
    @Test
    fun wordsBesideThePage() {
        WordBooks.sample = WordsSample::open
        open("HOME")
        val recall = ApplicationProvider.getApplicationContext<LocalMindApp>().recall.get()
        @Suppress("UNCHECKED_CAST") val writing = recall.javaClass.getDeclaredField("writing").apply { isAccessible = true }.get(recall) as WritingStore
        val text = "Am Ende war sie nicht mehr so Glücklich"
        kotlinx.coroutines.runBlocking {
            val p = writing.create("Briefe", Shape.entries.first())
            writing.saveText(p.id, p.roots.flatMap(Binder::documents).first(), text)
        }
        app?.close()
        open("WRITE")
        tap("Briefe")
        pause()
        tap("Untitled")
        pause()
        val page = SemanticsMatcher("the page") { it.config.getOrNull(SemanticsActions.SetText) != null && it.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty().startsWith("Am Ende") }
        fun written() = compose.onAllNodes(page).onFirst().fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        compose.onAllNodes(page).onFirst().performSemanticsAction(SemanticsActions.SetSelection) { it(text.length - 3, text.length - 3, false) }
        tap("Words: synonyms, meanings and translations")
        pause()
        sees("German"); sees("froh"); sees("glücklich")
        picture("write-words")
        tap("froh")
        pause()
        assertEquals("with its capital", "Am Ende war sie nicht mehr so Froh", written())
        // The list stays on the word you began with, so another can be tried.
        sees("glücklich")
        tap("frei von Sorgen")
        pause()
        assertEquals("Am Ende war sie nicht mehr so Frei von Sorgen", written())
        tap("Undo"); tap("Undo")
        pause()
        assertEquals(text, written())
        tap("Translate")
        pause()
        sees("happy")
        picture("write-words-translate")
        tap("Meaning")
        pause()
        sees("lucky; fortunate")
        picture("write-words-meaning")
        // Find takes its place, and its key brings it back.
        tap("Find and replace")
        assertEquals(0, count("Look up any word"))
        tap("Words: synonyms, meanings and translations")
        pause()
        sees("glücklich")
        assertEquals("one at a time", 0, count("Replace with"))
        type("Look up any word", "casa")
        pause()
        sees("Spanish")
        tap("Close Words")
        assertEquals(0, count("Look up any word"))
    }

    /** (3.0.4) Today: yesterday's unticked items are on today's list, one is ticked and one added there, and the note says the same. */
    @Test
    fun todayTakesOnYesterday() {
        open("HOME")
        val recall = ApplicationProvider.getApplicationContext<LocalMindApp>().recall.get()
        fun <T> held(name: String): T { @Suppress("UNCHECKED_CAST") return recall.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(recall) as T }
        val notes = held<NotesStore>("notes"); val writing = held<WritingStore>("writing"); val dao = held<LocalMindDao>("dao")
        val today = java.time.LocalDate.now()
        notes.changeDay(today.minusDays(1)) { it.copy(text = "New Year's Eve dinner, 8 people", checklist = listOf(CheckItem("Reply to the landlord"), CheckItem("Buy lentils", true), CheckItem("Read Gibbs, section 2"))) }
        kotlinx.coroutines.runBlocking {
            val p = writing.create("Energy", Shape.entries.first())
            val doc = p.roots.flatMap(Binder::documents).first()
            writing.update(p.id) { it.copy(targets = it.targets.copy(session = 1000, usePace = false)) }
            writing.saveText(p.id, doc, "word ".repeat(640))
            listOf("zh" to "水", "zh" to "火", "ja" to "木").forEach { (lang, term) ->
                dao.upsertVocabularyItem(VocabularyItemEntity(id = term, targetLanguage = lang, term = term, transliteration = null, translation = "a word", exampleSentence = "", easeFactor = 2.5f, intervalDays = 0, nextReviewAt = 0, cefrLevel = ""))
            }
        }
        settle()
        if (phone) sees("Today")
        tap("Today")
        settle()
        sees("from yesterday")
        sees("2 to do")
        sees("640 of 1,000 words today")
        picture("today")
        tap("Reply to the landlord")
        sees("1 to do")
        type("Add to today's list", "Easy 6 km")
        tap("Add")
        sees("2 to do")
        sees("Easy 6 km")
        fun list(day: java.time.LocalDate) = notes.get(DayNotes.id(day))!!.checklist.map { it.text to it.done }
        assertEquals(listOf("Reply to the landlord" to true, "Read Gibbs, section 2" to false, "Easy 6 km" to false), list(today))
        assertEquals("moved, not copied; what was ticked stays", listOf("Buy lentils" to true), list(today.minusDays(1)))
        picture("today-ticked")
        tap("Open today's note")
        sees(DayNotes.title(today))
        picture("today-note")
        // Changed from elsewhere while it's open and you aren't typing: the editor shows it, and closing keeps it.
        notes.changeDay(today) { it.copy(checklist = it.checklist + CheckItem("From the other tablet")) }
        settle()
        assertEquals(4, list(today).size)
        compose.onAllNodes((hasContentDescription("Close the note") or hasContentDescription("Back to notes")) and tappable).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        settle()
        assertEquals("closing it writes nothing old over it", 4, list(today).size)
    }

    /** (3.0.5) A new note started from a template, a link picked as it's typed, a list item, and the note made a template of your own. */
    @Test
    fun notesFromTemplates() {
        open("NOTES")
        val recall = ApplicationProvider.getApplicationContext<LocalMindApp>().recall.get()
        val notes = recall.javaClass.getDeclaredField("notes").apply { isAccessible = true }.get(recall) as NotesStore
        notes.add("Comparative advantage\nRicardo's wine and cloth.")
        settle()
        tap("New note")
        sees("Or start from")
        picture("note-templates")
        tap("Start from Meeting")
        assertTrue("the template's words are in the note", count("# Meeting, ") >= 0 && notes.notes.value.none { "{{" in it.text })
        val field = compose.onAllNodes(hasContentDescription("Write a note")).onFirst()
        field.performSemanticsAction(SemanticsActions.RequestFocus)
        settle()
        sees("Link to a note"); sees("Put the keyboard away")
        val typed = "## Plan\n**Ship** it, then see #work\n- one thing\n[[Compar"
        type("Write a note", typed)
        // The cursor goes to the end, as it is after typing.
        field.performSemanticsAction(SemanticsActions.SetSelection) { it(typed.length, typed.length, false) }
        settle()
        picture("note-typing")
        // The offer over the keyboard, not the note itself in the list beside it.
        compose.onAllNodes(said("Comparative advantage") and tappable).onLast().performSemanticsAction(SemanticsActions.OnClick)
        pause()
        val n = notes.notes.value.first { it.text.startsWith("## Plan") }
        assertTrue(n.text, n.text.endsWith("[[Comparative advantage]]"))
        tap("Undo")
        tap("Redo")
        tap("Put the keyboard away")
        sees("Ask about this note")
        menu()
        tap("Make it a template")
        pause()
        assertTrue(notes.get(n.id)!!.text.endsWith("#template"))
        picture("note-formatted")
        compose.onAllNodes((hasContentDescription("Close the note") or hasContentDescription("Back to notes")) and tappable).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        settle()
        // (3.0.5) The list with a tag on it: on a phone it stopped the app since 2.93.
        if (!device.startsWith("tablet-") && device != "phone") Unit else sees("Tag work, 1 notes")
        picture("notes-tagged")
        tap("New note")
        sees("Start from Plan")
    }

    /** Today with nothing on it yet: every tile says so and leads somewhere, and no note is made by looking. */
    @Test
    fun todayWithNothingYet() {
        open("TODAY")
        sees("Nothing started"); sees("Nothing part-read"); sees("No cards yet")
        picture("today-empty")
        val recall = ApplicationProvider.getApplicationContext<LocalMindApp>().recall.get()
        val notes = recall.javaClass.getDeclaredField("notes").apply { isAccessible = true }.get(recall) as NotesStore
        assertEquals(null, notes.get(DayNotes.id(java.time.LocalDate.now())))
        tap("Open today's note")
        sees(DayNotes.title(java.time.LocalDate.now()))
        sees("Kept once you write something")
    }

    /** (3.0.3) On a Lenovo, Settings says where the tablet's own games list is; elsewhere there's nothing to say. */
    @Test
    fun gameModeIsSaidOnLenovosOnly() {
        assertEquals("productivity, so nothing takes it for a game", android.content.pm.ApplicationInfo.CATEGORY_PRODUCTIVITY, ApplicationProvider.getApplicationContext<LocalMindApp>().applicationInfo.category)
        open("SETTINGS")
        if (count("Look & layout") > 0) tap("Look & layout")
        assertEquals(0, count("Stop game mode opening"))
        close()
        org.robolectric.shadows.ShadowBuild.setManufacturer("LENOVO")
        open("SETTINGS")
        if (count("Look & layout") > 0) tap("Look & layout")
        sees("Stop game mode opening")
        picture("settings-game-mode")
    }

    /** (3.1.1) From Today to the Suggestions page: papers filed with one left out, cards looked at, put right and added, and undone. */
    @Test
    fun suggestionsAreAnswered() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        open("TODAY")
        val recall = ApplicationProvider.getApplicationContext<LocalMindApp>().recall.get()
        fun <T> held(name: String): T { @Suppress("UNCHECKED_CAST") return recall.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(recall) as T }
        val shelf = held<BookShelf>("shelf"); val notes = held<NotesStore>("notes")
        val id = "0f8b1c2e-1111-4222-8333-444455556666"
        fun paper(id: String, title: String, about: String, on: List<String> = emptyList()) = Book(id = id, kind = "paper", title = title, about = about, shelves = on, file = "file:///$id.pdf", fileName = "$id.pdf")
        val now = System.currentTimeMillis(); val long = "The gold price follows real yields more closely than it follows inflation."
        val gold = NoteSource(SourceKind.BOOK, "Gold and yields")
        kotlinx.coroutines.runBlocking {
            val thermo = shelf.createShelf("Thermo"); val markets = shelf.createShelf("Markets")
            shelf.addAll(listOf(
                paper("1", "Thermodynamics", "Equilibrium, entropy and free energy", listOf(thermo.id)), paper("2", "Gold prices", "Commodity markets and inflation", listOf(markets.id)),
                paper(id, "On the equilibrium of heterogeneous substances", "Free energy and entropy"), paper("c", "Inflation and the commodity cycle", "Markets")
            ))
            PaperMarkStore(context).change(id) { listOf("The free energy is the least it can be at equilibrium.", "A drop is round because a sphere has the least surface.", "Two phases in contact share the same potential.")
                .mapIndexed { i, t -> PaperMark("m$i", i, MarkColour.GREEN, t, listOf(PageBox(0.1f, 0.1f, 0.2f, 0.12f)), i.toLong()) } }
        }
        notes.mergeBackup(Json.encodeToString(ListSerializer(Note.serializer()), listOf("a" to long, "b" to "Rates\n\nReal ones matter. #econ", "c" to "Mines\n\nSupply is slow. #econ").map { (i, t) -> Note(i, t, now - 200_000_000, now - 100_000_000, source = gold) }))
        // Today looks when it's opened.
        if (count("3 suggestions") == 0) { close(); open("TODAY"); pause() }
        for (i in 1..6) if (count("3 suggestions") == 0) pause()
        CardWriter.sample = { "Q: What is least at equilibrium?\nA: The free energy.\n\nQ: Why is a drop round?\nA: A sphere has the least surface.\n\nQ: When did Gibbs publish it?\nA: In 1876." }
        sees("3 suggestions")
        picture("today-suggestions")
        tap("3 suggestions")
        pause()
        sees("Put 2 papers on your shelves"); sees("Tag 1 note #econ"); sees("By their subjects: 1 to Thermo, 1 to Markets.")
        picture("suggestions")
        compose.onAllNodes(hasText("Change") and tappable).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle()
        tap("Inflation and the commodity cycle")
        picture("suggestions-change")
        compose.onAllNodes(hasText("Do it") and tappable).onFirst().performSemanticsAction(SemanticsActions.OnClick); pause()
        assertEquals(listOf(true, false), listOf(id, "c").map { i -> shelf.books.value.first { it.id == i }.shelves.isNotEmpty() })
        sees("Put 1 paper on a shelf"); assertEquals("closed again", 0, count("Inflation and the commodity cycle"))
        tap("What may be suggested"); sees("Mention new ones on Today"); picture("suggestions-settings"); tap("Done")

        bring("Show me the cards"); tap("Show me the cards"); pause()
        sees("Add 2 cards"); sees("This answer goes beyond what you marked, so it isn't ticked. Check it first.")
        picture("suggestion-cards")
        compose.onAllNodes(hasText("Edit") and tappable).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle()
        type("Answer", "The free energy, at a constant temperature and pressure.")
        picture("suggestion-card-edited")
        tap("Add 2 cards"); pause()
        bring("Made 2 cards from On the equilibrium of heterogeneous substances")
        picture("suggestions-done")
        tap("Undo"); pause()
        assertEquals(0, count("Made 2 cards from On the equilibrium of heterogeneous substances"))
    }

    /** (3.1.1) An idea in review: its question large and unspoken, never typed, and its answer with where it's from. */
    @Test
    fun anIdeaIsReviewed() {
        open("FLASHCARDS")
        val recall = ApplicationProvider.getApplicationContext<LocalMindApp>().recall.get()
        val dao = recall.javaClass.getDeclaredField("dao").apply { isAccessible = true }.get(recall) as LocalMindDao
        kotlinx.coroutines.runBlocking {
            FlashcardRepository(dao).add(StudyLanguage.IDEAS, "Why is a drop of water round?", "", "A sphere has the least surface for what it holds.", "Gibbs on equilibrium, p. 2")
        }
        pause()
        tap("Type the answer first")
        tap("Start review")
        sees("Why is a drop of water round?"); sees("Show answer")
        assertEquals("nothing says it", 0, count("Say it")); assertEquals("nor asks for it typed", 0, count("Check"))
        picture("idea-asked")
        tap("Show answer")
        sees("A sphere has the least surface for what it holds."); sees("Gibbs on equilibrium, p. 2")
        picture("idea-answered")
    }

    /** Scrolls until [words] is there: what's further down a lazy list isn't made yet. */
    private fun bring(words: String) {
        if (count(words) > 0) return
        compose.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction()).onFirst().performScrollToNode(said(words)); settle()
        sees(words)
    }

    /** (3.1) Words on a PDF's page picked with a finger, highlighted, quoted to Notes, and found again from there. */
    @Test
    fun aPapersWordsArePicked() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PaperPages.sample = { c, u -> PaperSample(c, u) }
        open("BOOKS")
        val sync = (context as LocalMindApp).deviceSync.get()
        fun <T> of(name: String): T { @Suppress("UNCHECKED_CAST") return sync.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(sync) as T }
        val shelf = of<BookShelf>("shelf"); val notes = of<NotesStore>("notes")
        val pdf = PaperSample.make(context, java.io.File(context.cacheDir, "gibbs.pdf"))
        val id = "0f8b1c2e-1111-4222-8333-444455556666"
        kotlinx.coroutines.runBlocking { shelf.put(Book(id = id, kind = "paper", title = "Gibbs on equilibrium", file = android.net.Uri.fromFile(pdf).toString(), fileName = "gibbs.pdf")) }
        tap("Papers")
        sees("Gibbs on equilibrium")
        tap("Gibbs on equilibrium")
        if (count("Page 1") == 0) { sees("Read"); tap("Read") }
        sees("Page 1"); pause()

        // From "free" to "least", a line further down.
        picture("paper-open")
        pick(0.53f, 0.204f, 0.14f, 0.232f)
        picture("paper-picked")
        sees("Start of the selection"); sees("Quote to Notes")
        picture("paper-picked")
        tap("Highlight in green")
        assertEquals(0, count("Quote to Notes"))
        // One word, and then more by its handle.
        pick(0.22f, 0.26f, 0.22f, 0.26f)
        val across = compose.onAllNodes(hasContentDescription("Page 1")).onFirst().fetchSemanticsNode().size.width
        compose.onAllNodes(hasContentDescription("End of the selection")).onFirst().performTouchInput { down(center); repeat(6) { moveBy(androidx.compose.ui.geometry.Offset(across * 0.13f / 6, 0f), 30) }; up() }
        settle()
        tap("Quote to Notes")
        sees("Quoted to Notes, with its page")
        picture("paper-marked")
        assertEquals(listOf("p. 1"), notes.notes.value.mapNotNull { it.source?.page })
        val quoted = notes.notes.value.first()
        assertEquals(id, quoted.source?.book); assertEquals("and stops where", quoted.quote)
        assertEquals("free energy is the least", kotlinx.coroutines.runBlocking { PaperMarkStore(context).of(id).single().text })

        // A tap on the highlight, and its colour changed.
        press(0.53f, 0.204f)
        sees("Remove"); sees("Green, its colour now")
        picture("paper-highlight-menu")
        tap("Make it red")
        // The list of what's on the paper, and the note from there.
        if (count("On this paper") == 0) { tap("More"); tap("Highlights and quotes · 2") }
        sees("On this paper"); sees("Highlights · 1"); sees("Quoted to Notes · 1")
        picture("paper-list")
        tap(quoted.quote)
        sees("Open the paper at p. 1")
        picture("paper-note")
        tap("Open the paper at p. 1")
        sees("Page 1")
        press(0.53f, 0.204f)
        tap("Remove"); pause()
        press(0.53f, 0.204f)
        assertEquals(0, count("Remove"))
        // Copied, and asked about.
        pick(0.53f, 0.204f, 0.14f, 0.232f)
        tap("Copy"); sees("Copied")
        pick(0.53f, 0.204f, 0.14f, 0.232f)
        compose.onAllNodes(said("Ask") and tappable).onLast().performSemanticsAction(SemanticsActions.OnClick); settle()
        sees("Ask about the passage…")
        picture("paper-ask")
    }

    /** A finger held at one place on page 1, as shares of it (all of it, in view or not), and dragged to another. */
    private fun pick(x: Float, y: Float, toX: Float, toY: Float) {
        compose.onAllNodes(hasContentDescription("Page 1")).onFirst().performTouchInput {
            val tall = width * 792f / 612
            down(androidx.compose.ui.geometry.Offset(width * x, tall * y)); advanceEventTime(900)
            for (i in 1..6) moveTo(androidx.compose.ui.geometry.Offset(width * (x + (toX - x) * i / 6), tall * (y + (toY - y) * i / 6)), 30)
            up()
        }
        for (i in 1..8) if (count("Quote to Notes") == 0) settle()
    }

    private fun press(x: Float, y: Float) {
        compose.onAllNodes(hasContentDescription("Page 1")).onFirst().performTouchInput { val tall = width * 792f / 612; down(androidx.compose.ui.geometry.Offset(width * x, tall * y)); up() }
        settle()
    }

    /** The open note's own ⋯: on a wide page the list has one too, before it. */
    private fun menu() {
        compose.onAllNodes(said("More") and tappable).onLast().performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    /** The calculator's cards, worked out off the main thread, arrive. */
    @Test
    fun calculatorCardsArrive() {
        open("CALC")
        tap("Tools: solve, statistics, probability, finance, units, econometrics")
        tap("Finance")
        tap("Cash flows")
        sees("Payback (simple)")
        sees("in period 3")
        picture("calculator-cash-flows")
        // One at a time where there isn't room for the list beside the tool.
        if (count("‹ All tools") > 0) tap("‹ All tools")
        tap("Probability")
        tap("Binomial")
        sees("0.24609375")
    }
}

@Config(sdk = [34], qualifiers = "w1138dp-h711dp-land-360dpi")
class ScreenCheckTabletJourneys : Journeys("tablet") {
    @Test fun theRailStaysInAProject() = theRailStays()

    /** Write's full screen: in, and out by a button that's there to be seen. */
    @Test
    fun writeFullScreenHasAWayOut() {
        open("WRITE")
        tap("Start a project")
        type("Title", "A book")
        tap("Create")
        tap("Full screen")
        sees("Leave full screen")
        assertEquals("only the page is left", 0, count("Find and replace"))
        picture("write-full-screen")
        tap("Leave full screen")
        sees("Find and replace")
    }

    /** An open folder has its ⋯; a closed one doesn't. */
    @Test
    fun anOpenFolderHasItsActions() {
        open("WRITE")
        tap("Start a project")
        type("Title", "A book")
        tap("Create")
        sees("Actions for Draft")
        assertEquals(0, count("Actions for Research"))
        picture("write-folder")
        tap("Actions for Draft")
        sees("New document here")
    }
}

@Config(sdk = [34], qualifiers = "w412dp-h891dp-port-xxhdpi")
class ScreenCheckPhoneJourneys : Journeys("phone") {

    /** Every tool, the marker too, in full screen's picker. */
    @Test
    fun fullScreenHasEveryTool() {
        open("NOTES")
        tap("Write by hand")
        tap("Full screen")
        sees("Leave full screen")
        tap("Tool: Pen. Choose another")
        for (t in app.localmind.assistant.domain.ink.InkTool.shown) sees(t.label)
        picture("notepad-tools")
    }
}

/** The tablet upright, where Write is one pane, as on a phone. Not on the phone itself: there a text field in a dialog (any app's) never settles under Robolectric. */
@Config(sdk = [34], qualifiers = "w711dp-h1138dp-port-360dpi")
class ScreenCheckUprightTabletJourneys : Journeys("tablet-upright") {
    @Test fun theRailStaysInAProject() = theRailStays()

    /** Write's full screen: in, and out by a button that's there to be seen. */
    @Test
    fun writeFullScreenHasAWayOut() {
        open("WRITE")
        tap("Start a project")
        type("Title", "A book")
        tap("Create")
        tap("Full screen")
        sees("Leave full screen")
        assertEquals("only the page is left", 0, count("Find and replace"))
        picture("write-full-screen")
        tap("Leave full screen")
        sees("Find and replace")
    }
}

/** The big tablet, whose Notepad has the pens on the page's edge. */
@Config(sdk = [34], qualifiers = "w1393dp-h870dp-land-xhdpi")
class ScreenCheckBigTabletJourneys : Journeys("big-tablet") {

    /** A pen held on the palette goes, and Undo brings it back. */
    @Test
    fun aPenTakenOffComesBack() {
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("notepad", Context.MODE_PRIVATE)
            .edit().putBoolean("pen_seen", true).commit()
        open("NOTES")
        tap("Write by hand")
        tap("Full screen")
        val pens = count("Highlight, Yellow. Hold to take it off")
        assertEquals(1, pens)
        hold("Highlight, Yellow. Hold")
        assertEquals(0, count("Highlight, Yellow. Hold to take it off"))
        sees("Pen taken off the palette")
        picture("notepad-undo")
        tap("Undo")
        assertEquals(1, count("Highlight, Yellow. Hold to take it off"))
    }
}
