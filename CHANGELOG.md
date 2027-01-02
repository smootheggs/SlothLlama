# Changelog

Every release of SlothLlama and the SlothLobster, newest first, in the words of the change itself.
Each GitHub release carries its entry from here; this file keeps them all (GitHub keeps only the
newest five releases of each app).

## SlothLlama 3.1.1 — 2027-01-02

**Suggestions**: what SlothLlama could do for you, each waiting for your tap. Today shows how many there are; the page is there, or found with Search.
- **Flashcards from your reading.** Three passages highlighted or quoted in one paper, book or page are enough. **Show me the cards** has your model write them from
  what you marked; you leave out, correct and add. Each says its page, and one whose answer goes beyond what you marked is flagged and starts unticked.
- **Flashcards from your language chats**: new words your tutors taught in the last two weeks that aren't cards yet. No model is needed for these.
- **Papers on your shelves**: a paper on no shelf, with the one whose papers are about the same things. **Change** picks another or leaves some out.
- **Tags**: a note without one, when other notes like it share one of yours.
- **Not now** is a week; the second time it's for good. **Done for you** lists what you said yes to, each with **Undo**.
- The gear turns each room off, and sets how often Today mentions new ones. Nothing runs in the background, and locked notes and chats are never looked at.
- **Flashcards have a new kind, Ideas**: a question and its answer, for anything that isn't a language. You can write your own too.
- Safer: a chat that looks up such a card now counts as holding text from outside, as it does with a quote in a note.

## SlothLlama 3.1.0 — 2027-01-02

Papers: pick the words on a PDF's page. All on the tablet.
- **Press and hold a word, and drag** over the ones you want; two handles move its ends. **Highlight** them in one of four colours, **Quote to Notes**, **Ask**
  about them, or **Copy** them. A word broken over two lines is copied whole. It picks within one page at a time.
- **Tap a highlight** to change its colour, quote or copy it, ask about it, or remove it. Highlights come back in the morning paper and are found by Ask my
  tablet, as the Reader's are.
- **A quote keeps its page.** The note has **Open the paper at p. 12**, which goes back to where it stands.
- **Highlights and quotes** (⋮ on a paper): everything of yours on it, by page, with the pages you've written on. On a wide screen it stays beside the page.
- **Scans too**: a page that's only a picture is read when you press it, which takes a moment the first time.
- The PDF itself is never changed. Highlights are kept beside it, sealed like the rest and in backups; **Save** and **Send a copy with my notes** draw them in.
  They stay on the device you made them on; the quotes, being notes, go to your other devices.

## SlothLlama 3.0.8 — 2027-01-01

Notes: found by what they mean, and answering for themselves. All on the tablet.
- **Search finds the same idea in other words.** Under the notes that have your words come the ones **close in meaning**, each with a short bar for how
  close. Search words (tag:, has:, before:) and the page's filters still hold for them.
- **Related by meaning**, under an open note: up to five notes nearest to it, apart from the ones it's already linked with. **Link** adds a [[link]].
  When two or more of them share a tag this note hasn't got, it's offered; nothing is added until you tap it.
- **Ask your notes**: from the sidebar, ⋮, or a search. It opens Ask my tablet with Notes picked, and every answer names the notes it came from, says how
  many it looked in and how many locked ones it didn't read, and when some of it came from outside.
- Searching by meaning needs the meaning model (Library → Search by meaning). Without it, search and Ask go by words, as before. Locked and deleted notes are never
  read, and switching Notes off under Ask's "Where it looks" switches all of this off.
- Ask my tablet, opened from Home, Today or search, starts with Everywhere again rather than the place you last picked.
- A new search in Notes starts at the top of its list.

## SlothLlama 3.0.7 — 2027-01-01

Notes: nothing you write is easily lost.
- **History** (⋮ on a note): its earlier copies, up to 50. One is kept when you change a note you'd left alone, about every ten minutes while you
  write, before a lot of it goes at once, and before another device or a backup changes it. Pick one to see it against the note as it is now, and
  **Restore this copy**; what the note was until then is kept too, so restoring can be undone. When there are too many, the ones closest together in time go first.
- **Recently deleted** (⋮ on Notes, and at the foot of the sidebar): a note you delete, clear, or move to Write waits there for 30 days, with its
  handwriting and history. Put it back, and your other devices take it back too, or delete it for good. It's on the device you deleted it on. Nothing there is searched or read by a chat.
- **A locked note stays locked in both**: its copies are locked with it, and deleted it needs your finger to be put back.
- Both go in backups; a locked note's only in one with a password, as the note itself does.
- Handwritten notes wait in Recently deleted like any other, but have no history yet.
- **Fixed: handwriting could be cleared away as left over if the notes' file couldn't be read at a start.** It's now left alone until the notes can be read again.

## SlothLlama 3.0.6 — 2027-01-01

The **Dictionary in all eight languages**, a **thesaurus**, and both beside the page in Write. All of it offline.
- **English, Spanish, German, French and Italian** join Chinese and Japanese: how a word sounds, what it is, its gender and plural, and its
  meanings, in English. Search by the word, **any form of it** ("ging" finds gehen, "parlarne" finds parlare) or the English for it, in one
  language or all at once. Japanese can now be searched by romaji (taberu) and by English. A long German word that isn't in the dictionary is taken apart.
- **Synonyms in every language**, by meaning where the source gives one, and opposites for English. In English, fainter words are close in meaning
  rather than the same (happy: blissful, cheerful, joyful). Tap any to open it; Back returns.
- **An English word in your other languages**, by meaning: bright is hell, glänzend, intelligent, 聪明, 明るい.
- **Words in Write**: a key on the bar over the keyboard opens a panel with the word at the cursor: **Synonyms, Meaning, Translate**. Tap a word to
  put it in the text, with the capital the old one had; Undo takes it back, and the list stays so you can try another. Hold one to look it up. It tells
  the language from the text, or you choose it, and you can type any other word. Beside the page sideways, under it upright and on a phone.
- Save a word of any language you study to your flashcards; German nouns keep their article and plural.
- On a wide screen the results stay beside the open word.
- The app is about 61 MB bigger. Nothing is unpacked: words are read where they lie in the app.
- From Open English WordNet, Wiktionary, OpenThesaurus, and the Open Multilingual, Japanese, Chinese and Cantonese
  WordNets; the whole list, with each licence, is in Settings → About → Word and synonym sources. Each file is checked against its pinned checksum when the app is built.

## SlothLlama 3.0.5 — 2027-01-01

Notes: formatting and templates.
- **Fixed: Notes stopped the app on a phone, or a tablet held upright, once any note had a #tag** or you'd kept a smart folder (since 2.93). The row
  of tags over the list was made to slide twice over, which Android refuses. Sideways on a tablet the tags are in the sidebar, so it wasn't seen there.
- **Formatting, as in Write**: headings, **bold**, *italics*, lists and quotes show as you type, with their marks greyed, and #tags and
  [[links]] in green. It's still plain text, for export and your other devices. A bar over the keyboard has the marks, an item to tick, undo and
  redo, and a key that puts the keyboard away. Ctrl+B, I, Z and Y work on a keyboard.
- **Links and tags finish themselves**: type [[ and pick a note (or start a new one), or # and pick a tag you use.
- **Templates**: an empty new note offers Reading, Meeting and Trade, and any note of yours tagged #template (⋮ → Make it a template). One with the
  same name as ours takes its place. {{date}}, {{day}} and {{time}} fill themselves in.
- **Your day's note can have one too**: a template titled "Daily" starts each day, its list shown on Today before you've written anything.
- Arrows on a day's note go to the day before or after that has one. Cards in the list show words without the marks.
- Write and Notes: typing fast, a letter could be lost if the app was slow to catch up with the one before it. It can't be now.

## SlothLlama 3.0.4 — 2027-01-01

One memory, part two: the **Today page**, beside Home on the rail. What's waiting today, on one screen.
- **Today's note**: a list to tick and add to right there, with what you left unticked on earlier days moved to the top of it and marked
  "from yesterday" or "from Mon". Items are moved, not copied, and never ticked off for you. It's an ordinary note called by its date, so it's in
  Notes, in search, in backups and on your other devices, and a day you don't write anything makes no note.
- **Cards due** (by language, and about how long), **Writing** (today's words against your goal), **Reading** (the paper or saved page you
  last had open, and how many pages carry your notes) and **From the Lobster** (what it brought, and the paper's unread stories). Each opens its
  own page where you left it.
- Sideways the note stands beside the rest; upright it's across the top. On a phone, Today is the first of Home's places, and can be your
  fifth place on the bar (Settings → Home). Search finds it too.
- Two devices that both wrote in the same day's note now make one note of it, with everything from both lists, rather than a note and a copy.
  Put this version on both tablets: an older one still keeps a copy.
- A locked note is never read for this: today's says it's locked, and an earlier one keeps its items.
- The start check couldn't find its own emulator on GitHub's machines, so it stopped before trying the app. It now keeps it in a folder both of
  Android's tools look in, and when the emulator does stop, the job's log says why.
- **Fixed: a note left open could undo a change from your other device.** Closing it saved what was on screen even when you hadn't typed anything,
  over the newer words a sync had brought. It's now saved only when you've changed it, and shows the newer words as they arrive.

## SlothLlama 3.0.3 — 2027-01-01

Nothing ships again without being opened on a real Android first.
- **Game mode on the Legion tablets**: the app never said what kind of app it is, which leaves a tablet that looks for games
  to guess. It now says it's for productivity. Lenovo also keeps a games list of its own, which no app can read or change, so on a
  Lenovo tablet Settings → Look & layout → **Stop game mode opening** says where its switch is and opens the tablet's Settings.
- **The start check**: every build is installed on an emulated Android 16, filled with notes, chats, a document, projects and
  locked things, sealed, and started cold three times (the trial twice). A release waits for it. Run on 3.0.0, it finds that
  version's crash at the second start; no earlier check could.
- Opening the app again while it was still in memory could, rarely, stop it: the Atlas read its map before the page was fully set up. Fixed, and
  the same order put right in Notes.

## SlothLlama 3.0.2 — 2027-01-01

Chats can look in your writing, and don't get to pretend they did.
- **Ask about your own things in any chat**: "according to my writings…", "what do my notes say about…", "search my documents
  for…". The app looks first, in drafts, notes, papers, books and saved pages as Ask my tablet does, and the line above the box
  says where it will look. What it found is above your question, and a tap opens the draft or note itself.
- "Where does it say that?" looks up the question before it. With nothing there the model is told so, and told when a Write
  project wasn't read because it's private. Before, a chat couldn't search Write at all, and wasn't told that nothing was found.
- **A reply that claims to have read your things when nothing was looked up now says so under it**, with a button that puts the question to
  Ask my tablet. A model's own earlier replies are never handed back to it as your writing.
- The rail stays when you open a Write project with the tablet upright. Full screen (⛶) is what puts it away.
- Write's Private switch said nothing could read Write yet, which stopped being true in 3.0.0. It now says what it does.
- The chat's Send, Stop and recording buttons have names for a screen reader.

## SlothLlama 3.0.1 — 2027-01-01

**Fixes the app stopping as soon as it's opened.** It installs over the top, and everything you have stays as it was.
- With everything sealed, the app opened on the first start after sealing and stopped at once on each one after. The library
  that reads sealed databases was only loaded while one was being sealed, so a start that found them all sealed already asked
  for the chats without it. It's now loaded every time. This was there from 2.98.0, not only in 3.0.0.
- No check saw it, because each one sealed its databases itself first. One now starts with them sealed already.

## SlothLlama 3.0.0 — 2027-01-01

One memory, part one: **Ask my tablet**. One question over everything you keep, answered with its sources.
- **It looks in** your notes, papers, books, Write drafts, chats and saved pages, by words and, with the meaning model, by what
  they mean. Chips narrow it to one place; ⋯ → Where it looks switches a place off and takes out what was read of it.
- **Every answer names its sources by number.** A tap opens one where it lives: a paper at its page, a document at the passage,
  the draft, the note, the chat. Sideways the sources sit beside the answer, upright under it.
- **It's checked.** Each cited line is matched against its passage, and one that isn't there is marked. With nothing
  found the model isn't asked, since it would only guess. Without a model, what was found still shows.
- **Whose words they are is always shown**: papers, pages and quotes are marked as from outside and never obeyed, and the
  model's own earlier replies come last and say so. An answer saved as a note keeps its sources and the mark.
- **What it never reads**: anything you've locked (it leaves at once, answers that drew on it too) and Write projects marked
  private. New projects are private, so switch that off under Export and settings for the ones it should read.
- What it has read is kept on the tablet, sealed with the rest, and left out of backups: it can be made again.
- A document removed from the Library now takes its words out of the search index with it; they used to linger in the file.
- Open it from Know, from Search (your words become the question), or pin it to Home.

## SlothLlama 2.99.1 — 2026-12-31

Nothing changes in the app itself. This makes the smaller, faster build (**SlothLlama Trial**) ready to try on the tablet.
- **The trial is 145 MB, down from 205 MB**, with a fifth of the classes. It installs beside the app, with its own data.
- **Every build now checks the trial** for anything that native code, the manifest or a string asks for by
  name and that shrinking took out. Two classes of that kind weren't protected by any rule, and are now.
- **The real app's pages have been run on the shrunk code**: every page at the phone's and tablets' sizes, the walks
  through them, and the stores, sealed databases and locks. All 180 pass, and the pages look the same.
- Once the trial has held up on the tablet, the release gets the same treatment.

## SlothLlama 2.99.0 — 2026-12-31

The third of three steps: lock what you like, on top of sealing.
- **Lock a note, a chat or a Write project.** Notes and chats from their ⋯ menu, a project under Export and settings.
  It opens with your fingerprint or the device's PIN, asked by Android itself and checked by the secure hardware.
  Everything has to be sealed first (Settings → Sealed on this tablet).
- **A minute's grace.** What you opened locks a minute after you leave the app or the screen goes off; back
  sooner, it's still open. **Lock now** is at the top of anything open. What you typed last is kept, locked.
- **A locked item leaves everything else**: search, look-ups, the model, and your other devices (a locked note goes
  from them at the next sync). Lists show its title and a lock; **Hide locked titles too** hides the title. While something's
  open, screenshots are off and the Recents card is blank.
- **Backups with a password carry locked items, still locked.** For that, a copy of the lock's key is kept under the
  tablet's seal, and it also brings them back if you take the screen lock off. Turn **Locked items in backups** off
  and only your finger or PIN on this tablet opens them: lose either, and they're gone. Settings says so.
- A backup made before you locked something still holds it as it was, under that backup's password.
- Locked chats are kept by "Delete all conversations", and a locked project has to have its lock taken off before it can be deleted.
- Undoing sealing waits until the locks are off.
- Write's "private" mark is an eye now, so a lock always means locked.
- One new permission, for Android's fingerprint sheet (`USE_BIOMETRIC`). Still no network.

## SlothLlama 2.98.0 — 2026-12-31

The second of three steps: your chats, cards, memories, library and settings, sealed too.
- **Settings → Sealed on this tablet → Back up, then seal everything.** If you sealed your files with 2.97, the same
  place offers the rest. A checked backup comes first, as before.
- **The chats and the library** are sealed with SQLCipher (AES-256, each page with its own check) as the app next
  starts; there's a button to restart it then. Each is copied, compared with the old one row by row and
  checked on its own before it takes its place, so if it's cut off or can't be done, the old one is still
  there, and Settings says why. It can be undone the same way.
- **Settings that hold your words** (a note's draft, highlights, searches, prompts, your name and birthday) are sealed.
  Plain switches and sizes aren't.
- **A damaged chat database is kept.** Android deletes one it finds damaged, without a word; now it's set
  aside beside the new one.
- The library's documents aren't in backups, as before: keep their files.
- One new library, SQLCipher 4.22 (Zetetic, BSD licence), which has no network code. It adds about 2 MB.

## SlothLlama 2.97.0 — 2026-12-31

Your files, sealed on the tablet: the first of three steps. Nothing is sealed until you say so.
- **Settings → Sealed on this tablet.** Notes, Writing, handwriting, photos, papers and their pictures, books,
  recordings, sheets and the rest are encrypted (AES-256-GCM) with a key that the tablet's secure storage
  keeps. There's nothing to unlock, and overnight work goes on. Chats, the library and settings come next, and
  until then they aren't sealed.
- **A backup comes first**, read back and compared byte for byte; if anything is missing from it, nothing is
  sealed. Then the files are done one at a time while you work. Cut off anywhere, it goes on at the
  next start. It can be undone in the same place.
- **If the key ever doesn't open, nothing is written.** The app shows one page that says so, with Try again and
  Start from a backup; your files stay exactly as they are.
- **Every backup is read back now**, the weekly ones too, and says if a part couldn't be read. Such a part used to
  be left out without a word.
- Copies made to share a note or a PDF leave the app's cache after a day. They used to stay.

## SlothLobster 1.47.0 — 2026-12-31

The same step SlothLlama took in 2.96. Nothing should look or work differently: every page was drawn with the
old build and the new one, and only the clock had moved.
- **Made for Android 16** (it was made for 15), with this year's build tools: Android Gradle plugin 9.5,
  Gradle 9.9, Kotlin 2.4, Compose 1.9. The two apps are on the same versions again.
- The radio's player and the web library stay as they were, so this changes one thing at a time.
- Lint runs with every check on again.
- `scripts/apply-patches.sh` takes patches named for either app; it passed over the Lobster's own.

## SlothLlama 2.96.1 — 2026-12-31

The assistant's first word, sooner, and days counted right.
- **The instructions are read before you send, not after.** Gemma 4 reads about 840 tokens of the app's own
  instructions before its first word. They were meant to be kept from one chat to the next, but today's date sat
  in the middle of them, so each new day they were read again, and they were kept only when two chats
  in a row had the same ones. The date now comes last, what never changes is kept the first time
  it's read (never the date, your memories or your messages), and it's loaded as the app
  opens. As you start to type, the chat so far is read too. The replies are the same.
- **An update or a swipe no longer sends a model to the CPU.** If the app ended for any reason while a model was
  starting on the GPU, the model ran on the CPU from then on. Android says why an app
  ended: now a crash counts at once, being closed or short of memory only three times in a row, an update
  never. If a model of yours is there already, **Models → Try the GPU again** puts it back.
- **"How many days until my next birthday?" is answered by the tablet.** With the date in a second message
  neither message had a sum in it, so the model counted 378 days where there are 225. The two are now
  read together, a birthday with its year means the next one, and the model has a lookup for the days
  between two dates. Dates like 8/13/1990 work; one that reads two ways (3/4/1990) is left alone.
- **Under a reply: how long its first word took**, before the tokens a second, which never counted that wait.

## SlothLlama 2.96.0 — 2026-12-31

The first step of the foundation for 3.0. Nothing should look or work differently: every page was drawn with
the old build and the new one, and compared.
- **Made for Android 16** (it was made for 15), with this year's build tools: Android Gradle plugin 9.5,
  Gradle 9.9, Kotlin 2.4. They were two years behind.
- **One matching set of Compose, 1.9.** Since the handwriting library was updated in 2.92, the app had shipped
  half of Compose at 1.9 beside the other half at 1.7.5.
- **Your chats can't be emptied by an update.** The database had a fallback that, had a version ever shipped
  without its upgrade step, would have cleared it and said nothing. It's gone, a test checks that
  every step is there, and the exact tables are now on record in the project.
- **The first web prototype is gone from the repository** (`src/`, `index.html` and its settings). It's in the history.
- Lint runs with every check on again.

## SlothLlama 2.95.12 — 2026-12-31

The smaller things (the last of the outside review's fixes, each checked in the code first):
- **Write: the way out of full screen is in sight**, a quiet button at the top right. It was a strip across
  the top that nothing showed, and a tap on a line of text under it threw you out.
- **Write: an open folder has its ⋯** (rename, move, trash). Only a long press reached them before.
- **Notepad: picking a shape brings the shapes' own colour and width**; the last tool's stayed.
- **Notepad: the marker is in full screen on a phone too**, the tools open four to a row there, and the
  pen palette scrolls when the page is short. A pen taken off the palette can be put back (Undo).
- **Calculator tools work off the main thread**, so a long list or many cash flows no longer holds up typing,
  and a label never sits beside an old number. A count like 5.7 is refused, not read as 5; so is a
  Poisson mean too large to work out, which used to give a chance of 0.
- **Less going on behind other apps.** SlothDesk, the Lobster's page, Home and the Express kept checking
  every half minute or so with the app out of sight, and the Express kept its model writing. They stop, and pick up when you're back.
- **The screen check now taps things too**: a few short walks through Write, the Notepad and the calculator, with
  the real drawing library, so a button that does nothing or a way out that's missing stops a release.
- **Deleting your last handwritten note clears its pages from the mailbox** at the next sync. They
  stayed there, sealed, until you wrote another.

## SlothLlama 2.95.11 — 2026-12-31

The engine room (from the outside review, each claim checked in the code first):
- **Stop works while the model is still reading.** A long page or chat is read before the first word
  comes, and Stop did nothing until that was over: the chat gave up waiting, but the model read on, and
  the next message waited behind it. It now breaks off (on the CPU at once; on a GPU after the batch it's
  on), and what was read is kept, so asking again carries on from there. Leaving a chat stops
  it too, and a Stop tapped while the model loads counts.
- **One stray byte no longer silences a reply.** When a model wrote a byte that isn't part of any
  character, every word after it was held back to the end. It shows as � now, and the rest follows.
- **Emoji and rare characters go in and out as real UTF-8**, converted by the app. Android's own
  shortcut happens to work today, but its source calls that a bug to fix. Text cut through the
  middle of an emoji, or holding a zero character, can't reach the model broken.
- **An error inside the engine ends the reply, not the app.**
- **Photo sizes are counted in 64 bits**, so a huge one can't pass for a small one.
- **Opening a GPU driver waits its turn.** Looking for one in the middle of a reply could have blamed that
  reply's model for the driver's crash. A Vulkan reply that failed, or was stopped before its
  first word, no longer counts as a good one.
- A saved start is on the disk before it's used; /think and /no_think are read in the order you wrote them;
  a benchmark nothing used is gone.

## SlothLlama 2.95.10 — 2026-12-31

Text from outside keeps its mark (from the outside review, each claim checked in the code first).
A chat that holds words from outside can't offer to remember things or to ask the Lobster, so a page
can't talk the model into either. A few ways of saving words and asking about them later lost the mark:
- **A rule card** the Trader wrote beside outside text now marks its idea, as an idea card already
  did. Asking about that idea, its rule's report or its week counts as outside text.
- **A book's card**, given to the Librarian, counts as outside text when the Lobster brought the book,
  it was named after a file, it holds a passage from its pages, or its gist was written beside
  outside text. A book you typed in, with your own notes, is still yours. The whole shelf counts
  only when it names a book like that.
- **A jot from a web page** is marked even without a quote: the page's own title goes with it.
- **Found while checking, not in the review:** words read from a photo in the bubble and added to a
  note were saved as if you'd typed them. The note is marked now.

Pages at the tablet's real size:
- **The previews and the screen check draw the Y700 as it is** (711 × 1138 dp, from its own
  Diagnostics); they drew it 12% too roomy. Every page is now also checked with the tablet upright.
- **The screen check uses less memory.** Its "fresh process every 15 tests" counted sets of pages, not
  pages, so they all shared one and went past 5 GB. Each set now has its own.
- **Notes beside an open note** shows its whole count again. "Notes in a bubble" moved into its ⋮ menu there.
- **On a phone:** the tuner shows all six strings, the Atlas's "Subdivisions" stays in one piece,
  and the Library's "Books & documents" isn't cut short.

## SlothLlama 2.95.9 and SlothLobster 1.46.9 — 2026-12-31

Devices in step (from the outside review, each claim checked in the code first):
- **A change that couldn't be saved is tried again.** When another device's change to something
  you already had couldn't be saved here (a full disk, say), SlothLlama still remembered it as
  taken, and said nothing. This device then kept its old copy until that item was next edited.
  Now what wasn't saved is read again at the next sync, and Devices in step says so. Notes and
  handwriting report a failed save too; they only logged it.
- **Deletions have limits.** They're held to the same number and length as items. One dated by a
  clock set years ahead was remembered, and passed on, until that year came; it now counts from
  when it's first seen. A device whose own clock is behind doesn't judge the others'.
- **A sync file is replaced only once the new one is written whole**, in both apps. The old one
  used to go first, so a full disk left neither until the next sync.

## SlothLobster 1.46.8 — 2026-12-31

- **The Lobster's screen check gets Robolectric's jars from the mirror too.** It has its own build
  settings, and 2.95.7 changed only SlothLlama's, so its screen check still met Maven Central's 429.
  It now uses the same mirror for the same two jars, still checked against their pinned SHA-256.

## SlothLlama 2.95.8 — 2026-12-31

- **A refused download no longer fails a build, the tests or lint on the first try.** Lint failed
  because Gradle couldn't fetch the KSP plugin; nothing was wrong with the code. Since 2.95.3 lint
  holds up a release, so a passing download problem could too. The build, the unit tests and lint,
  in both apps, now go through the same retries as the screen check: three tries, 90 s then 180 s
  apart, and only for downloads. A test that fails or a lint finding counts at once. When it's
  only a download, the summary says so ("run the failed jobs again").

## SlothLlama 2.95.7 — 2026-12-31

- **The screen check gets its big downloads from a mirror.** It needs two Android jars of about
  150 MB each from Robolectric, and Maven Central answered "too many requests" to CI for them,
  three tries running. They now come from Google Cloud's long-standing mirror of Maven Central,
  and only those two. Each is still checked against its pinned SHA-256 before a test uses it, so
  where it came from can't change what runs.

## SlothLobster 1.46.7 — 2026-12-31

- **A test that had been wrong since 1.26 is fixed.** It checks that a "Later only" section gives
  nothing to the top stories, and that the top stories keep every outlet that told them. Since 1.26
  an outlet is kept with its own article, and the test still gave the second outlet by name only,
  so it could never pass. Nobody saw, because the Lobster's tests didn't stop its build until
  SlothLlama 2.92.0; 1.46.6 was the first Lobster change since. The app itself was right.
- **The patch script replaces an earlier try** that wasn't landed (one that failed, or patches sent
  again), on your tablet and on GitHub, so old try branches don't pile up.

## SlothLlama 2.95.6 and SlothLobster 1.46.6 — 2026-12-31

Files you open or are sent are read within limits (from the outside review, confirmed in the code):
- **Restoring a backup** read the whole file, then unpacked it with no limit. A small crafted
  file can unpack to gigabytes and crash the app. Both now stop at 256 MB, past which a backup's
  text wouldn't fit in memory anyway, so nothing that restored before is refused. SlothLlama also
  won't make a backup too big to restore: it says so instead.
- **The Lobster's mailbox**, in both apps, trusted the size the folder reports before reading.
  A provider can give a wrong size, or 0 when it doesn't know, so the reading itself now stops at
  the limit.
- **Adding a paper** read the whole file before checking it was under 200 MB; it now stops at 200 MB.
- The patch script now says that GitHub's "Create a pull request" link isn't needed.

## SlothLlama 2.95.5 — 2026-12-31

- **The patch script reads every title.** A patch file wraps a long commit title onto a second
  line (and writes accents in a code), and the script read only the first line, so long-titled
  patches already pushed looked new. It stopped, wrongly, on your tablet. It now asks git itself
  for each title. Older patches that don't match anything (made again since) are skipped and
  listed, not taken as new.
- **Landing copes with patches applied by hand.** If your `sloth-terminal` already has some of the
  same patches, applied but not pushed, landing takes the try branch's. If it has a commit of its
  own that the try branch doesn't, landing stops and names it.
- Both were tested against your exact case, using the real patch titles.

## SlothLlama 2.95.4 — 2026-12-31

Model files, from the outside review (each confirmed in the code first):
- **A crafted model file can't slip past the check by overflowing it.** Where a part of the file
  starts and how long it is were added together. Two huge numbers could add up past what the
  number can hold, come out negative, and pass as inside the file. They're now compared without
  adding them. The check also measures each text and skip against what's left of the file before
  reading it (a 32 MB text in a tiny file was set aside first), and a size too large to work out
  is refused with a reason.
- **Meaning models get the full check**, as chat models do. Only the file's first four letters
  were checked before llama.cpp read it. **Vision files** are now checked again each time they're
  loaded, as chat models are.

## SlothLlama 2.95.3 — 2026-12-31

The way changes arrive, made safer (the first part of 3.0's groundwork):
- **One command applies the patches**: `scripts/apply-patches.sh` takes the new ones from your
  downloads, in number order, onto a try branch, and pushes it. CI builds and tests it there.
  Then `scripts/apply-patches.sh --land` moves `sloth-terminal` to it, fast-forward only. It
  skips patches already in, uses the newest of a file downloaded twice, and stops with a plain
  message if one is missing or doesn't apply, putting everything back as it was.
- **Failed tests now stop a release.** 2.92.0 said they did. The sign job listed them, but it
  runs "always" and looked only at the build and the screen check, so a release could be signed
  with tests failing. That was my mistake. Lint's errors now stop a release too (its warnings
  don't). The hand-run override covers lint as well as the screen check, never the tests.
- **Every outside finding has a status** in `android-project/docs/AUDIT.md`: fixed (and in which
  version), not a bug (and why), or open.
- **Diagnostics shows the screen's size in dp** as the app sees it (your display size setting
  included), so the device previews can be drawn at the sizes you really use.

## SlothLlama 2.95.2 — 2026-12-30

- **Notes' sidebar shows on a tablet held sideways**, as in the mockup: notebooks, smart folders
  and tags beside the list and the note. It waited for a page 1,100 dp wide, and a tablet on its
  side gives Notes about 1,060; it now comes at 1,000, a little slimmer. Before you've tagged
  anything it says how ("Write #idea anywhere in a note"), instead of leaving tags out.

## SlothLlama 2.95.1 — 2026-12-30

Write: three fixes from the outside review, each checked in the code first.
- **What's shown is what's kept.** A paste that would make a document longer than one can be
  (2 MB) was refused, but stayed on the page; every key after it was refused too, so typing
  looked normal and none of it was saved. Now the page keeps the document as it was and says why.
- **A document's notes are kept when you leave.** Notes in the Inspector were saved a moment
  after the last key, and leaving Write within that moment, or typing in another document's notes,
  lost them. They're now saved at once when you leave or open another document, and each
  document's are kept on their own.
- **Long chapters type smoothly.** The length check copied the whole document into bytes on
  every key (megabytes of garbage in a long chapter); it now counts without copying, and only
  near the limit.

## SlothLlama 2.95.0 — 2026-12-30

Writing on PDFs, the third step: a copy with your notes in it.
- **⋯ › Save a copy with my notes** makes a new PDF, with every page of the paper and your
  writing drawn on the pages you wrote on, saved where you pick. **Send with my notes** makes the
  same copy and opens the share sheet (Quick Share, email, a printing app). A dialog shows how far
  it's got, and Cancel stops it and removes the half-made file.
- **The paper itself is never changed**, and your writing stays editable in the app.
- **What the copy is:** each page is a picture at 150 dpi (sharp to read and print), so its
  text can't be selected or searched. Putting your writing into the PDF as drawings needs
  Android 16's newest PDF tools (API 36.1), newer than SlothLlama is built for; this works on any
  Android.
- It's written one page at a time, so a long paper doesn't fill the memory. A full page of
  text comes to about half a megabyte in the copy, so a 30-page paper is about 15 MB.

## SlothLlama 2.94.0 — 2026-12-30

Writing on PDFs, the second step (2.90 brought full screen and zoom):
- **✎ writes on the page you're at**, in a paper's bar or full screen's pill, with the notepad's
  own tools: pen, pencil, brush, marker, highlighter, eraser, Select and shapes, your colours and
  widths, the S Pen palette of your pens, palm rejection, smoothing, and two- and three-finger
  taps for undo and redo. **‹ ›** go through the PDF's pages, writing on each, and **Done** comes
  back to reading on the page you were at. Full screen works while you write too.
- **Your writing shows as you read**, on the words you wrote it over, at any zoom, and a page
  you've written on is marked "✎ your notes".
- **⋯** lists the pages you've written on (a tap goes there) and can clear your notes on the
  paper (it asks first).
- **The PDF itself is never changed.** Your writing is kept beside it, on this tablet, as
  handwriting is: only the pages you write on (up to 100 of a paper), in backups, and never
  written over by an older SlothLlama. It doesn't go to your other devices, as the PDF doesn't.
- Highlighting is freehand, as you chose. A copy of the PDF with your notes drawn in (to send or
  print) is the next step.
- The reader keeps drawn pages by their size, not their number, so zooming or writing can't pile
  up very large pictures.

## SlothLlama 2.93.1 — 2026-12-30

Lint passes again:
- **Why it failed:** since 2.92.2 lint runs for real (before, it crashed before checking
  anything), so Compose's own checks read the app for the first time. One of them stops the
  build: Settings measured its page twice, the second time inside a box whose size nothing read.
- **What changed:** that inner box is a plain one. The page is still measured once, around the
  whole of Settings, so it lays out exactly as before.
- Lint's other 186 findings are warnings (newer library versions, naming), which don't stop the
  build.

## SlothLlama 2.93.0 — 2026-12-30

Notes connect, the first of four steps learned from Obsidian, Evernote, Bear, Apple Notes and
Logseq:
- **Tags.** Write `#idea` or `#trade/fx` anywhere in a note or its list and it's tagged: no
  menus. Nested tags count for their parents, so `#trade` shows every `#trade/…` note too. Quotes
  aren't read for tags, so a hashtag in something you saved from the web doesn't tag your note.
- **Links between notes.** `[[Another note]]` links to the note with that title (its first line);
  `[[Another note|shown words]]` shows other words. A tapped link to a note that isn't there yet
  starts it, and it's kept only once you write more than its title.
- **Linked here.** Under every note: the notes that link to it with the line around each link,
  where its title comes up without a link (one tap on **Link** makes it one), and its own links.
- **Renaming keeps links.** Change a note's title while other notes link to it and, when you close
  it, SlothLlama asks whether to point those links at the new title.
- **Search words.** `tag:trade`, `from:web`, `has:list`, `is:pinned`, `is:open` (unticked items),
  `before:2026-12-01`, `after:`, `links:Title`, `-word` to leave out and `"a phrase"`. Anything
  it doesn't know is searched as words, as before.
- **Smart folders.** Keep any search under a name; it shows new notes that match too. With the
  tags, they're chips over the list, or a sidebar beside the list and the note on a screen wide
  enough for three panes (the S11 Ultra held sideways). They're kept with the page's settings,
  so backups carry them.

Nothing about how notes are stored changes: tags and links are words in the note, so they come
and go with it, sync to the Lobster as they always did, and read the same in an export.

## SlothLlama 2.92.2 — 2026-12-30

CI after the toolchain update (the app itself is unchanged):
- **Lint works again.** The lint checks that newer AndroidX libraries carry (Compose 1.9's and
  lifecycle 2.10's, which came into the build with Ink 1.1) are built for lint 8.8.2 and crashed
  under AGP 8.7.2's own lint. Lint now runs as 8.8.2 (`android.experimental.lint.version`, the
  setting Google's Compose lint page gives for older AGP). It changes no APK: lint runs apart.
- **A download that fails is called that.** When Gradle couldn't fetch a plugin, the screen check
  reported "a page crashed". It now tries again, like a refused library, and if it still can't,
  says it couldn't download what it needs.
- Worth knowing: Compose 1.9's checks being there means Ink 1.1 brought a newer Compose runtime
  than the app's own Compose list (since 2.91.0, not this release).

## SlothLlama 2.92.1 — 2026-12-30

The build again (2.91.0 and 2.92.0 didn't build):
- **Why:** the new pen, pencil and brush use Jetpack Ink 1.1, which Google builds with Kotlin 2.2.
  SlothLlama was built with Kotlin 2.0, which can read code from at most one version ahead, and
  its code generator (KSP1) reads everything as Kotlin 1.9, which stops at 2.0.
- **What changed:** the tools that build the app move together. Kotlin 2.1.21; KSP 2.1.21-2.0.2,
  run as KSP2 (it reads code at the app's own Kotlin version); Hilt 2.57.2, the newest built to read
  Kotlin 2.2 code; Room 2.7.2 and androidx.hilt 1.3.0 for WorkManager, the first made for KSP2.
- **What didn't:** Room still writes the same Java database code as before (no new database
  version, nothing to migrate), Compose and Navigation stay where they were, and the app itself
  is unchanged.

## SlothLlama 2.92.0 — 2026-12-30

Fixes from an outside review (checked against the code; one of its findings was mistaken):
- **Outside text stays outside.** Text selected in another app ("Ask SlothLlama") and short
  shares ("Explain", "Translate") went into the chat box as if you'd typed them, so hidden
  characters weren't cleaned and the chat wasn't marked as holding outside text (which keeps web
  offers off). They now come as a document marked as not yours, with only the instruction in the
  box. Shared text over 10,000 characters saved to Notes kept its outside mark too.
- **Turn markers are defused for every model.** A marker like `<|im_start|>` written inside a
  document or message is broken with a zero-width space so the model reads it as words. The
  llama.cpp path did this; the path for `.task` and `.litertlm` models now does too. And a tool's
  result kept in the reply is defused as well, so it can't open a turn when the chat is rebuilt.
- **EPUBs** are read a piece at a time within the size limit (one huge chapter could run the app
  out of memory before), and an archive with an absurd number of files is refused.
- **PDFs**: leaving a paper while a page is being drawn no longer closes it under the drawing
  (a possible crash). Zooming keeps the page showing while a sharper one is drawn (it went white).
- **Notepad**: after a two-finger pinch, setting the pen down no longer undoes the pinch.
- **Releases**: the unit tests (safety, outside text, sync, mailbox), the design checks and the
  shared look now have to pass before a release is signed, for SlothLlama and the Lobster; the
  Android regex check also runs in SlothLlama's build.

## SlothLlama 2.91.0 — 2026-12-30

- **New pen, pencil and brush**, made for the notepad after Procreate's and Concepts':
  - **Pen**: a fine nib that swells a little as you press and tapers in and out of each stroke,
    like a fountain pen.
  - **Pencil**: graphite. A light hand gives a light grey line and pressing darkens it; leaning
    the S Pen shades, broader and softer; there's a faint grain along the line, and strokes laid
    over each other build up.
  - **Brush**: an ink brush. Fine where it touches down, full under pressure, a little thinner
    when quick, with a long tapered tail.
  - With a finger (no pressure or tilt), Pen and Brush still taper in and out, and Pencil keeps its
    grain.
- These use Jetpack Ink 1.1 (1.1.0-alpha14, Google's test release, fixed to that version), the
  first that lets an app design its own brushes. If a brush ever can't be made, the old one is used.
  Notes are saved exactly as before, so they don't depend on the new brushes, and old notes are
  drawn with them too.

## SlothLlama 2.90.0 — 2026-12-30

- **PDFs in full screen**: ⛶ in a paper's bar gives the pages the whole screen, edge to edge. A pill
  at the top has ‹ the page ›, the page number (tap it to go to any page) and the way out; it
  fades after a few seconds of reading, and a tap brings it back. Back leaves too. Full screen
  lasts while the paper is open.
- **Pinch to zoom** a PDF, up to four times, and a double tap to zoom in or back. Zoomed in, one
  finger scrolls down the pages and across them. Pages are drawn again, sharper, as you zoom.
- Writing on PDFs comes next, in stages: this is the first.

## SlothLlama 2.89.0 — 2026-12-30

- **Palm rejection, learned from Procreate and Concepts.** A touch is now taken for your palm, and
  ignored, while the S Pen hovers over the page (not only while it touches), for half a second
  after it was last near (it counted from the moment the pen went *down*, so a palm landing between
  words could move the page or draw), when it's as wide as a palm, and when Android itself says
  a touch was a palm (it marks it as it lifts, and what it drew is now taken back). A palm that
  moved the page just before the pen landed puts the page back where it was.
- **Smoothing (StreamLine).** Pen, pencil, brush, marker and highlighter lines are steadied as
  you draw: a shaky, slow line is smoothed, a quick one hardly touched, so it never trails behind
  the pen, and the line ends where you lift. Off, Light (to start), Steady or Strong, under
  Colour and width, beside Pressure.
- **Two fingers tap to undo, three to redo**, as in Procreate and Concepts. A tap with the pen or
  a palm in it, or one that moves, is no tap.
- **Undo after removing a page**: only that page's steps go. Removing any page used to wipe the
  undo of every page.

## SlothLlama 2.88.0 — 2026-12-30

- (Docs) The README says where the build's **Run workflow** button comes from: GitHub offers it
  only for workflows on the default branch, which is still `main`, with none on it.

- **Full screen for handwritten notes**, on the phone and the tablets: ⛶ in the notepad's bar
  gives the page the whole screen. The app's places, the status and navigation bars, the
  notepad's bar, its tools and the pages strip all go. A pill at the top keeps the tool (▾ for
  the others), the colour and width, undo and redo, the pages (‹ ›, and + past the last one) and
  the way out. On a phone held upright the pages sit on a small pill of their own at the bottom.
  With the S Pen on the big tablet, your pens stay on the right edge. The pills and pens fade
  while you draw.
- **Leaving**: the button at the right of the pill, or Back. The first time, a line says so. A
  swipe from the edge shows the system's bars for a moment. Full screen lasts while the note is
  open: another note, or going back to the list, starts without it. Turning the device keeps it.
- **One button**: on a wide screen ⛶ takes the place of the button that hid the notes list, as
  full screen hides it too.

## SlothLlama 2.87.3 — 2026-12-28

- **The bubble's Note leaves the keyboard down**: it no longer opens with the keyboard up, so
  the mic, the reading chip and your latest notes are in reach. Tap the box to type. The note over
  another app's selection still opens ready to type, as you come with words to answer.
- **The mic puts the keyboard away**: tapping it to speak hides the keyboard, so the recorder
  (and Stop and write it down) isn't hidden under it.

## SlothLlama 2.87.2 — 2026-12-28

- **Pages can sit smaller than the screen**: pinch out past "fits the width", down to a third,
  and the page sits centred. A big tablet (or a wide bubble) no longer forces cells too big to
  write in. The size you leave it at is kept: the next page, note or bubble opens at it. Zooming
  in for detail is for the moment and isn't kept.
- **Clearer when dictation can't start**: the message names the voice model it needs
  (SenseVoice, or Whisper for some languages) and says it's per device, and not the chat model.

## SlothLlama 2.87.1 — 2026-12-27

- **Fixed: Markets said "Prices 38 days old" after you'd updated them.** Home read the date of the
  last paper ticket, not of the prices. It reads the prices now. Over a weekend or a holiday it
  says the day they run to ("Prices to 24 Dec"), and "New prices to take in" when the Lobster has
  brought some and SlothDesk hasn't been opened since.
- **Write is back in Home's pins**, after Notes. It lost its pin when it moved to Know › Your own in
  2.80, and couldn't be pinned again. Take it off in Edit and it stays off.

## SlothLlama 2.87.0 — 2026-12-27

**The rest of the design review**

- **Write gives the page the room**: the rail steps aside on a tablet held upright and while you
  type. A **binder button** beside ← folds the binder away on a wide page, and on a narrow one
  opens it over the document, so you can go from one to another without leaving.
- **Fixed: pages could swap their panes while you typed** on a tablet held sideways. The keyboard
  shortens the page, and it was then taken for a phone on its side. This covers every page with two
  panes, Notes and Write among them.
- **The Reader's bar steps aside as you read on** and comes back when you scroll up a little. On a
  tablet it has four icons rather than seven: the text size is in **Aa** and Share is under the text.
- **The Express's dateline opens**: tap it for when the paper was ready, how long it took to gather
  and its summaries, which were a line of their own. On a phone it's one short line.
- **SlothDesk › Markets**: the day's moves in a column of their own; charts ruled at round values
  with the months marked, and a legend that shows each line as it's drawn. On a phone the curve is
  a card right under the yields.
- **Chats**: a card's own prompt folds to a small card (a tap shows it all), the list has more air,
  and a phone's model chip says "Qwen2.5 3B".
- **Notes**: on a phone, **New note** is a button at the bottom right.
- **Music**: one **Instrument** picker for the guitar's tunings, the saxophones and anything else.
- **Atlas**: **Map options** holds the look, the names' language and the relief. Zoomed right out,
  the largest countries are named first: a phone had room for Belgium but not for Russia.
- **Home on a phone**: the day's word and idiom fit side by side, and the lunar line is no longer
  cut off.

## SlothLobster 1.46.5 — 2026-12-27

**Listen and the recents, tidied**

- **Listen's choices take two lines, not four**: languages on one, styles on the other, each named
  and sliding sideways (faded where there's more).
- **Quieter stations**: no padlock or ▶ on every row. They're all HTTPS, as the page says at the
  top, and a tap anywhere plays. "Recent" there is now "Played lately".
- **Search's recents say each thing once**: an order that has brought something back shows as its
  catch only, a paper or order that repeats shows as its newest, and each says when. Orders with
  nothing back yet are listed apart.

## SlothLlama 2.82.0 — 2026-12-27

**Polish from the design review**

- **The Reader's page, your way**: **Aa** now holds the page's colour (as the app, white, cream
  or black, as Write's) and its width (Narrow, Book or Wide). Book, about 65 characters a line,
  is the start, and the width grows with the text so a line holds as many words at any size. A
  white page you'd chosen stays white.
- **How far you've read**: the line under the Reader's bar fills with moss as you go.
- **Write's Book width is a book's measure**: 640 dp, about 65 characters a line (it was 720).
- **Fixed: the clock and battery vanished over the Atlas's Paper and White looks** (and the
  Reader's white page) beside the rail: they turned dark over the black edge of the screen. They
  follow the page only where it's under the status bar, a phone held upright.
- **Music's tabs are tabs**: plain words with the moss underline, so they no longer look like the
  tunings and tempos inside them. "Played and heard on this device", not "the tablet".
- **Easier to hit, easier to see**: the tuner's −1, 440 and +1 and the songbook's key shift are
  outlined buttons; the needle's ticks are brighter.
- **Old prices show in amber** on the Markets tile, as the palette has always said.

## SlothLlama 2.81.1 — 2026-12-26

**A finger's lines stay even once they're drawn**

- **Fixed: lines drawn with a finger turned into spiky bars a moment later**, in the bubble's
  Write tab and on the notepad (seen on a Galaxy S25+). 2.77.1 drew them evenly while you drew,
  but a finished line kept the finger's contact size as if it were a pen's pressure, so it was
  redrawn with the pen brush. Now only a pen's pressure, tilt and turn are kept.
- Lines already spiked keep their look: undo or erase them and draw them again.

## SlothLlama 2.81.0 — 2026-12-26

**Jots: from the bubble or Notes into a Write project**

- **The bubble can jot into a project.** Under what you're reading, **For** says where the note
  goes: Notes, as always, or one of Write's projects. Pick a project and the button says **Jot into
  the project**: your words (with the quote and where you were reading) become a new document at
  the top of its **Notes** folder, named by the time. Undo takes it back and puts your words in the
  box again. The choice stays until you change it.
- **Notes keeps no copy unless you ask**: "Keep a copy in Notes too" in the same chooser, off to
  start.
- **Send to Write…** on a typed note's ⋯ menu, with the same switch: off, the note moves to the
  project (Undo brings it back and takes the jot out again); on, it stays in Notes as well.
- **New jots show in Write**: "new" beside them in the binder and "N new jots" on the project's
  card, until you open them. A jot's details say where it came from and when, and **Move into
  Draft…** puts it where you want it.
- A jot with a quote or words from a page keeps that mark: asking about it counts as outside text.

## SlothLlama 2.80.0 — 2026-12-26

**Write: its new name, its place, and nine fonts**

- **Writing is now Write**, and its tile has moved to Know › **Your own**, beside Notes.
- **Nine fonts to write in** (⋯ › Export and settings › The page): Literata, EB Garamond, Lora and
  Noto Serif; iA Writer Quattro and Atkinson Hyperlegible; Roboto; Courier Prime; Roboto Mono.
  Each is shown in itself. All are in the app (about 4.9 MB more), under the SIL Open Font
  Licence, each file pinned by its checksum; nothing is ever downloaded. Chinese, Japanese and
  Korean come from the device's own fonts inside any of them.
- **Size, line spacing and width**: S to XL; snug, easy or airy; a narrow, book or wide column.
  On this device, for every project, like the page's colour.
- **Compile in your font**: the PDF carries it (its real bold and italic); Word and EPUB name it.
- Writing's settings and projects carry over as they are.

## SlothLlama 2.79.0 — 2026-12-26

**The notepad's ruler**

- **A ruler on the page** (⋯ › Paper and lines › Guides › Ruler, or Ruler under the tools beside
  the page on a tablet): a see-through straightedge with ticks along both long edges.
- **One finger moves it, a second turns it**: anywhere on the screen once the first holds it.
  It settles on 15° steps when it's close, and shows its angle while it turns.
- **Start a line at either long edge** and it comes out straight along that edge, with the pen,
  pencil, brush, marker or highlighter as set. Hold the ruler with a finger while the pen draws:
  the finger keeps it still and isn't taken for a palm.
- Like the grid and dots, it's never saved in the drawing or its pictures. It goes back to its
  first place when the notepad opens again.

## SlothLlama 2.78.0 — 2026-12-26

**Writing, part 3: Compile to Word, EPUB and PDF**

- ⋯ › Export and settings › Export now offers **Word (.docx)**, **EPUB** and **PDF** beside
  Markdown and plain text, for the Draft or the document you have open.
- **What carries over**: folder and document titles as headings, your own headings, quotes,
  lists (bullets and your own numbers, indents too), bold, italic and code, ✻ between documents.
- **Options, kept with the project**: a title page (its title, and "By" if you like), serif or
  sans, the page (A5, A4 or Letter, for PDF and Word), each top-level folder on a new page (a new
  chapter in an EPUB), titles as headings, ✻ between documents.
- **Made on this device**: Word and EPUB are written by the app itself (every bit of text
  escaped for XML); the PDF is real text laid out by Android, with page numbers, a paragraph
  running on across pages and a heading never left alone at the foot of one. Nothing is fetched.
- Notes and Research never go in.

## SlothLlama 2.77.1 — 2026-12-26

- **Fixed: Pen and Brush with a finger.** Ink's pressure pen answers to pressure and to speed,
  and a finger has no pressure, so speed alone set the width: a quick back-and-forth thinned to
  slivers and bulged at each turn, in fins that faded at their ends (worst with Brush, which is
  broad). Pen and Brush keep the pressure pen for a stylus; a finger now draws the marker's even
  line, live and when the page is drawn again. Strokes a finger drew before draw evenly now too;
  nothing saved changes.
- **Fixed: the notepad's top bar on a phone upright** ran under the status bar (the clock over
  the title). It now sits below it, as every other page's bar does; on a tablet nothing moves.

## SlothLlama 2.77.0 — 2026-12-26

**The notepad on a phone, Writing's full screen, and Writing's page colours**

- **Fixed: the notepad on a phone upright.** The row under the page held more than a phone's
  width, so "Finger draws" wrapped a letter at a time, the size bar's round ends made it a tall
  circle, the page lost height, and Layers and Add a page went off the edge. On a narrow screen
  the row now keeps to what fits: the page arrows ("1 / 3"), the finger switch as its icon, Layers
  and Add a page. The sizes are in the colour and width button at the top, as before. Nothing in
  that row can wrap or grow taller any more.
- **Writing's full screen (⛶)** now takes the whole screen: the binder, bars and inspector go as
  before, and so do the app's places (the rail on the left, or the bar along the bottom) and the
  phone's status and navigation bars (a swipe from the edge shows them for a moment). A tap at the
  top, or Back, brings everything back.
- **Writing's page colour** (⋯ › Export and settings › The page): as the app, white, cream (the
  notepad's cream paper) or black. The editor, its mark bar, find's highlights and the word count
  follow; the binder and the bars stay in the app's colours. On this device, in backups.

## SlothLlama 2.76.0 — 2026-12-26

**The notepad's drawing tools, part 2: page sizes, guides, a photo to trace, fills, the eyedropper, pressure**

- **Page sizes** (⋯ › Paper and lines › Size): A4 upright as before, A4 sideways, square, or
  **long**, which grows down as you write (to about twice A4). New pages take the size you chose;
  an empty page changes with it; a page with writing keeps its own. Lines fit each size.
- **Guides**: a grid or dots over the paper (S, M or L apart) to line things up, never saved in
  the drawing or its pictures. **Snap to them** puts a shape's ends on the nearest guide, from
  Shapes or a line held still to straighten.
- **A photo to trace over** (Layers › + Photo): pick a picture and it goes on the page as its own
  layer at the bottom, locked and half see-through. It's turned upright, scaled down and saved
  again, so its place, camera and date don't come with it. It goes where the note goes: backups,
  your other devices, a sent note, and every export.
- **Filled shapes**: Shapes › Filled fills boxes and ovals with their colour; see-through makes
  the fill lighter. The eraser takes a filled shape anywhere inside it.
- **The eyedropper** (colour sheet › Pick from the page): tap anywhere to take that colour.
  Back puts it away.
- **Pressure** (colour sheet): light touch, normal or firm, for a pen. A stroke keeps the look
  it was drawn with.
- Exports follow: PNG and PDF pages in each page's shape (sideways pages are sideways in the PDF),
  SVG with the photo and fills.
- A note with any of these is saved as version 3 of the file; one without them is saved exactly
  as before. 2.75 and older can't open a version 3 note and keep it untouched until they're updated.
- The ruler from the mockup comes in the next drawing build.

## SlothLlama 2.75.0 — 2026-12-26

**Writing, part 2: targets, snapshots, find and replace, focus mode, export**

- **Targets** (⋯ › Targets): words for the project, a date if you like, and the days you
  write; it works out the pace ("500 words a day to reach 80,000 by 1 June: 56,040 to go over 112
  writing days, 5 a week"). **Today's session** uses that pace or a number of your own, and runs
  midnight to midnight; cutting counts as well as adding. Each document can have its own target
  (in its inspector), shown in the binder as 412/1,000. Draft only by default, and an optional
  quiet note when you reach today's goal.
- **Find and replace** (the magnifier): across the whole project or this document, match case,
  whole words. It lists the documents with matches and how many; tap one to go there. Matches
  are highlighted, the one you're on more strongly. Replace, Next, and **Replace all**, which
  takes a snapshot of each document first. What you type is looked for as typed: no patterns.
- **Focus mode** (⛶): just the page, the line you're writing kept near the middle (typewriter
  scrolling), the word count faint at the foot. A tap at the top, or Back, brings everything back.
  Out of focus mode, the editor now keeps the line you're on in view as you type.
- **Snapshots** (⋯ › Snapshots, or the inspector): a document's text kept as it was, with a name.
  Look at one, copy from it, or put it back (what's there now becomes a snapshot first). One is
  taken for you before Replace all and before a document is emptied. Up to 50 a document; past
  that the oldest taken for you go first. Copying from a private project marks the text
  sensitive, so Android keeps it out of the clipboard preview. Snapshots are in backups.
- **Export** (⋯ › Export and settings): the Draft as one file, or the open document, as Markdown or
  plain text, titles as headings and ✻ between documents if you like, marks left out of plain
  text if you like. To a file you pick; Notes and Research never go in.
- On a phone, ⋯ › This document opens the inspector.
- Fixed: 2.74.0 didn't compile (Writing read the screen's width from inside a row, where Compose's
  layout scopes hide it), so no 2.74.0 APK was built; 2.75.0 carries everything in it.

## SlothLlama 2.74.0 — 2026-12-26

**Writing: somewhere for long drafts**

- A new **Writing** tile under Know, for manifestos, essays and books. Each project is a
  **binder**: folders and documents under Draft (what counts), Notes and Research.
- **Start from a shape:** blank, a manifesto (preamble, principles, demands, a close),
  non-fiction (chapters, a proposal and an outline) or a novel (parts, chapters, scenes,
  characters, places). It's only a start: rename, move or delete any of it.
- **The binder:** tap a folder to open it, a document to write in it. An item's ⋯ (or a long
  press) adds a document or folder beside or inside it, renames it, moves it up or down, into
  the folder above or out of its folder, moves it anywhere, or puts it in the trash. Word
  counts on every line, and the project's at the top.
- **The editor:** plain Markdown, shown styled as you type: # headings, > quotes, - and 1.
  lists (Enter carries a list on), *italics*, **bold**, with the marks greyed. A bar above the
  keyboard puts them a tap away; Ctrl+B and Ctrl+I on a keyboard. Undo and redo. It saves itself
  a moment after you stop, and at once when you leave.
- **Sideways on the tablet:** binder, document and, with room, its inspector (words, when it
  changed, and its own notes). Upright: the binder, then the document full screen.
- **Nothing is lost:** deleted documents and projects wait 30 days in the trash (and under
  Recently deleted), files are written whole so a crash keeps the last good copy, and
  projects are in your backups. Restoring a backup over a project keeps the copy changed last,
  and the other copy's documents go into its trash rather than away.
- **Private by default:** each project is marked to stay out of the model and the library.
  Nothing in Writing reaches either yet.
- Targets, snapshots, find and replace, focus mode and export come in the next build.

## SlothLlama 2.86.1 — 2026-12-27

- **Fixed: the build.** 2.84's Settings asked how wide the page was before measuring it, so 2.84
  to 2.86.0 didn't compile. Settings now measures the page around itself; nothing else changes.

## SlothLlama 2.86.0 — 2026-12-27

**Phases 3 and 4 of the design review: names, print and fewer repeats**

- **A chat from a card is named after the card** ("Desk card · Extra edition"), not "From this
  card only: in three short…". Any first message that only points at what's attached does the same.
- **The paper doesn't say things twice**: a story's feed summary that's only its headline again
  (with an outlet's name or "…") is left out, on the paper, in the corners and on the story's page.
- **The Reader reads as print**: its title and headings are in the body's serif.
- **Write's binder is quieter**: ⋯ on the open row only; any row's actions are a long press away.
- **Flashcards**: "Tap the card to flip it" on a session's first card only, and **Good** (what Space
  and Enter give) has a faint fill, setting it apart from Easy.
- **Atlas**: one search at a time. The top bar's search hides while the world's card shows its own.

## SlothLlama 2.85.0 — 2026-12-27

**One kind of tab, the Lobster's coral where it belongs, and easier taps**

- **Tabs look like tabs everywhere**: the Reader's shelf (Later, Catch, Library, Notes) and
  Flashcards' Review and Browse are plain words with the moss underline, as SlothDesk's and
  Music's. In Notes the kinds of note (All, Pinned, Quotes, Lists, By hand) come first, above the
  notebooks. Pills are left for choices and filters.
- **Outside text in coral**: a page, a file or a catch attached to a chat has a coral icon and
  edge and says "outside text"; your own (a note, a desk card) stays moss.
- **The Desk's update asks the Lobster, and says so**: "Ask the Lobster", in its coral.
- **Rows of chips fade at the edge** where there's more to slide to (the Ask sheet, recordings,
  a note's tools, the Reader's actions, the calculators), rather than a chip cut off hard.
- **Easier to hit**: every text link is at least 48 dp wide ("Edit" was 36).

## SlothLlama 2.84.0 — 2026-12-27

**Search that goes places, Settings in four groups, and a pen palette**

- **Search everything is a command palette**: type a place or a thing to do ("drill",
  "compile", "safety", "vulkan") and **Go to and do** lists it above your things, with where it
  lives, so you learn the way. Pages open as their tiles do; the look and the compact rail switch
  right there. Nothing in it sends or acts outside the app. **Ctrl+K** opens it with a keyboard.
- **Settings in four groups**: Look & layout, Models & memory, Privacy, devices & backups, and
  Learning & voice (and About), with **Find a setting** on top. A phone shows the groups, then
  one group's settings (← goes back to the groups); a wide screen shows them side by side.
  Every setting is where it was saved, unchanged.
- **The pen palette** (a big screen, once you've used a pen): your pens on the right edge of
  the page, one tap each, with the eraser and the lasso. **+** keeps the pen in hand, hold a pen
  to take it off (five at most). It fades while the pen draws and comes back when it lifts.

## SlothLlama 2.83.0 — 2026-12-27

**Home in one grid, a quieter bubble, and phone fixes**

- **Your places**: Home's Today and Pinned are one grid now, so nothing shows twice. Your pins
  keep their order and light up where they are when they need you; something that needs you but
  isn't pinned comes first until it's done.
- **On a phone, Home starts higher**: the last chat only (All chats › for the rest), and your
  favourites on one line to slide along, without their "2 days ago" notes.
- **The bar is for the places**: on a phone the bottom bar shows on Home, Chats, Learn, Know and
  your fifth place; a page you go into (it has ←) gets the whole height.
- **Fixed: "Quiz me on my 33 flashcards" when Flashcards said 6.** The chat's suggestion and the
  model's card lookup now count today's queue (reviews due, then new cards up to the day's
  limit), the same as Home and Flashcards.
- **Fixed: a typed note's ←, pin and ⋯ sat under the clock** on a phone.
- **The bubble has one header**: no second bar in a chat naming the persona again. ⤢ opens the
  app and ⋯ holds New chat, the model and the choice of tabs; an empty chat is one line and two
  things to try, so the writing box sits close above the keyboard.
- **The notepad on a phone**: the tools fold into one button (the tool in hand ▾) that opens
  them in a row, in the bubble's Write tab too; the ink dot has a lighter ring so black ink shows.

## SlothLobster 1.46.4 — 2026-12-27

- The Deck's engines tile says **Search engines** (it was cut to "Search engines a…").

## SlothLobster 1.46.3 — 2026-12-27

**Fixed: the Lobster stopped a few seconds after opening**

- **The crash**: the reader that makes a story's clean text couldn't load on Android. One of its
  patterns (for the classes a stylesheet hides, since 1.42) ended in a bare `}`, which Android's
  pattern engine refuses though the tests' Java takes it. So the first story read clean (a
  language corner, the paper) stopped the whole app. The `}` is escaped now, and the pattern
  matches exactly as before.
- **It can't come back unnoticed**: SlothLlama's check for such patterns now runs over the
  Lobster's code on every build, and stops the build if it finds one.

## SlothLobster 1.46.2 — 2026-12-27

- **A Deck tile with something new has a faint coral edge** (a catch brought back today, a watch
  that changed), as a lit tile does in SlothLlama.

## SlothLobster 1.46.1 — 2026-12-27

**If it stops, the next start says why**

- **After a crash, the Lobster opens on the error first**: what happened, **Copy the error** for
  a bug report, then **Open the Lobster** or **Close**. A crash seconds after opening left no time
  to reach Settings › Diagnostics, where it was the only place to read. The page starts nothing
  else, so it can be read even if the crash comes back. The error stays on this device unless you
  paste it somewhere.

## SlothLobster 1.46.0 — 2026-12-27

**Polish from the design review**

- **The status dot speaks the two apps' colours**: a quiet grey when the Lobster is awake, coral
  while it's diving into an order, faint when it naps. (It was sea teal, a third colour.)
- **The Deck's Today numbers fit**: four across only when each has room (180 dp); on an upright
  tablet or a phone they're two by two, so "2 waiting for SlothLlama" isn't cut short.
- **An order says its kind once**: "Sports: nba" rather than "Sports: Sports: nba" in Coming up,
  and the same in an order's title.

## SlothLobster 1.45.1 — 2026-12-26

**Only the 64-bit ARM code, like SlothLlama**

- No change in what the Lobster does. Its first build with strict checks on stopped on one
  native library, Compose's `libandroidx.graphics.path`, packed for four kinds of CPU
  (32-bit ARM and two Intel kinds besides 64-bit ARM). The Lobster now carries the 64-bit ARM
  copy only (`abiFilters`), as SlothLlama does: every tablet and phone it runs on is 64-bit ARM.
  The APK is a little smaller.

## SlothLlama 2.73.0 — 2026-12-26

**Drawing tools, and handwritten notes to your other devices**

- **Send a handwritten note to another device:** in a handwritten note's ⋯ menu, **Send to
  another device** opens the share sheet (Quick Share, Bluetooth, email, Drive…) with the note
  as one `.slothnote` file, words, pages and layers included. **Save as a .slothnote file** puts
  it where you pick. On the other device: **Notes › ⋯ › Import a handwritten note**. No pairing
  and no Lobster needed, and it works between anyone's SlothLlama.
  - The note arrives as a new note with its own ids, so it never replaces one there. Its words
    are marked as from outside, like a shared page's. The file is read with every size checked.
  - To keep all your handwritten notes the same on every device instead, **Devices in step**
    (with Handwritten notes' pages on) still does that through the Lobster.
- **Any colour:** past the six colours that suit any paper, a saturation and brightness square,
  a hue bar, the hex and your last eight colours. Each tool keeps its own.
- **Any width and see-through:** a width slider (0.3 to 4 times the tool's own) and an opacity
  slider, with a preview line. The three size dots still work as before.
- **Partial eraser:** the eraser now rubs out either whole strokes (as before) or only the part
  it passes over, cutting a stroke in two. It has three sizes.
- **Resize and turn a selection:** drag a corner to size it, or the round handle above to turn
  it (it snaps to 15°). Flip it left to right or top to bottom, or move it to another layer.
- **Hold to straighten:** hold the pen still at the end of a stroke and a line, box or oval
  becomes a clean one. A line's end follows the pen until you lift it. Undo gives back the
  stroke as you drew it.
- **More ways to save a page:** a see-through PNG (no paper), SVG for the page (each layer a
  group; lines evenly wide), and a PDF of every page.
- Page sizes, guides, a photo layer to trace over, filled shapes, the eyedropper and pressure
  settings come in a later build.

## SlothLlama 2.72.0 — 2026-12-26

**Layers in handwritten notes**

- Each page can have up to 12 layers. Draw on one without touching the others: sketch on one,
  ink over it on another, then hide the sketch.
- Each layer can be hidden, locked (the eraser, Select and Clear page leave it alone) and made
  see-through, and renamed, duplicated, merged down, moved up or down, or deleted. Undo covers
  all of it.
- On the tablet sideways, the right-hand strip has Pages and Layers; long-press a layer for its
  opacity and actions. Upright, the Layers button in the page bar opens them.
- Drawing on a hidden or locked layer does nothing and says why, and the Layers button turns
  amber.
- Pictures of a page, its thumbnail and Read my writing show only the layers that are shown.
- Notes without layers are saved exactly as before, so an older SlothLlama on another device
  still opens them; a note with layers needs 2.72 or newer there.
- (Safety) A note this version can't open, because a newer SlothLlama wrote it or its file is
  damaged, now says so and is never written over. Backups carry such a file as it is.
- The colour picker, width slider, partial eraser, resizing and rotating a selection, straight
  lines by holding, page sizes, guides, a photo layer and more exports come in 2.73.

## SlothLlama 2.71.0 — 2026-12-26

**Learn › Code: lessons, hints that climb, and code cards**

- **A lesson for each concept,** before its exercises:
  1. A worked example, step by step. Tap a step to see its lines.
  2. Predict what three snippets print, in your head: nothing is run. A wrong guess becomes a
     card, to see again.
  3. Put a function's lines in order, indentation included. A line or two don't belong.
  4. Find the bug: tap the wrong line and see the fix.
  5. Then on to the exercises.
- **Prove it:** if you know a concept already, get its predictions and its bug right first time,
  and the lesson counts as done.
- **Every lesson was checked by running it.** Each example prints what it says, each prediction's
  answer is what the code really prints, every right order of the lines is accepted (every
  possible order was tried), and each wrong line and bug really fails. CI checks this again on
  every change.
- **Hints, on a ladder:** a nudge, then the idea, then the steps, then the line. The model you've
  loaded writes them, offline. The ladder is kept by the app, not the model: a hint with code in
  it too early, or one that gives away the example answer, is refused and a plain hint stands
  in. With no model loaded, the plain hints come from the lesson and the failing test. One way to
  write it is there too, but only when you ask for it outright, and the exercise remembers.
- **Code cards:** each finished lesson adds four recall cards (predict, spot the bug, write it,
  remember), scheduled like your flashcards (FSRS). They're reviewed from the Code page, and
  kept in Learn › Code's own files, apart from your language flashcards.
- Your code, progress and cards aren't in backups yet.

## SlothLlama 2.70.0 — 2026-12-26

**Learn › Code: Python exercises to write, tested in Termux**

- A new **Code** tile under Learn. It holds the Python track: 40 exercises from Exercism (MIT)
  in nine concepts, from functions to small programs, with what to do next at the top and your
  progress on each.
- An exercise has three parts: the **task**, your **code** and the **tests**. On a phone they're
  tabs; on the tablet sideways, three panes side by side.
- **The editor** colours Python, numbers the lines, keeps long lines whole (scroll sideways),
  makes Tab four spaces, keeps the indent on Enter (one deeper after a `:`), and has undo and
  redo and a row of the symbols the keyboard hides. Your file saves itself as you go.
- **Test in Termux** puts your file in the shared folder (Documents › SlothCode, chosen once)
  and copies one command, with your file's SHA-256 in it. Paste it in Termux; slothcode runs
  the pinned tests and writes the results back. Return to SlothLlama and they're there: each
  test passed or failed, with its message. If you've changed the file since, it says the
  results are for an older version.
- Once every test passes, you see one way others wrote it, beside yours.
- SlothLlama still never runs code and has no new permissions. The exercises come inside the
  app and are checked against their SHA-256s before they're shown. From the shared folder it
  reads only that exercise's results file, at most 1 MB, as plain text.
- Your code isn't in backups yet.
- The lessons (worked examples, predict the output, lines in order), hints and code cards come
  in 2.71.

## Build checks — 2026-12-26 (strict APK check)

**Eight native libraries the APK has carried for a while are now on its list**

- No change to either app. With strict checks on, SlothLlama's build stopped on eight native
  libraries the allowlist never named, though each has shipped since its feature came in:
  - Wikipedia's reader: `libkiwix_wrapper`, `libzim_wrapper` (libkiwix);
  - the camera: `libimage_processing_util_jni`, `libsurface_util_jni` (CameraX);
  - handwriting: `libink`, `libgraphics-core` (androidx.ink);
  - LiteRT models: `libllm_inference_engine_jni` (MediaPipe);
  - Read a photo: `libmlkit_google_ocr_pipeline` (ML Kit).
- Each is now listed with the dependency it comes from, so a new library still stops the build.

## Learn › Code groundwork — 2026-12-26

**Python exercises, and a runner for Termux**

- No app change yet; the Learn › Code screens come in 2.71. This adds what they'll use:
  - **The Python pack:** 40 exercises from Exercism's Python track (MIT), in nine concepts from
    functions to small programs, each with its instructions, a starting file, the tests and an
    example answer. The pack is pinned to one commit and every file is hashed.
  - **slothcode,** the runner you link into Termux once. It tests your solution against the
    pinned tests in a private folder, with time, memory and file limits and none of your
    environment, and writes the results where SlothLlama will read them. A file from the shared
    folder runs only if its hash matches the one in the command SlothLlama gives you.
  - **A CI check** proves every example passes its tests and no starting file does.
- Setting up Termux: `tools/slothcode/README.md`.
- (Fix) The first run of the check flagged markdown, whose starting file passes every test. That
  one is meant to: it's a refactoring exercise (tidy working code without breaking it). PACK.json
  now says so (`"kind": "refactor"`), the check expects it, and the pack build stops if an
  exercise's instructions and that list ever disagree.

## Build checks — 2026-12-26 (after SlothLlama 2.69.0)

**A compile fix, and Robolectric's jars pinned**

- 2.68.0 didn't compile: the econometrics store's save step handed its writer to the new
  durable-file helper from inside an inline function, which Kotlin refuses. It's a plain
  function now; nothing changes in what it saves. 2.68.0 and 2.69.0 arrive together in the
  next build.
- Robolectric's two Android jars (for the screen checks and previews) are now checked against
  the SHA-256s from the last run before any test uses them. A bad copy in the shared cache is
  set aside and fetched again; a download that doesn't match stops the build and is never kept.

## SlothLlama 2.69.0 — 2026-12-26

**Japanese coverage, overnight rates and gold's ratios**

- Japanese language corner stories now say how much of them you know ("82% known · 9 new"),
  and "Show new words" underlines the new ones, like the Chinese and French corners. Words
  are found with TinySegmenter's word breaks and the Japanese dictionary, so a verb in any
  form counts as the verb. A word counts as known when it's a flashcard you know.
- SlothDesk › Markets › Yields: SOFR, fed funds, €STR and SONIA with the day's change, and
  gold against silver and platinum from spot prices, with where each ratio sits among the
  last three years. Tap Update once to add the rates to your Lobster order; the ratios
  come with your next prices (they need the Lobster's Tiingo key).
- Needs SlothLobster 1.45 for the overnight rates.

## SlothLobster 1.45.0 — 2026-12-26

**Overnight rates for SlothDesk**

- The Markets order can now bring four overnight rates from FRED, with no key: SOFR, the
  effective fed funds rate, €STR and SONIA, each day checked as a real date and a sane rate.
  SlothLlama 2.69 asks for them; an older SlothLlama's order is answered as before.

## SlothLlama 2.68.0 — 2026-12-26

**Fairer coverage, a skew tilt, steadier positioning, sturdier files**

- Language corner coverage now leaves out grammar words (的, 嘅, le, de and the like), which
  are in every line and made every story look mostly known. **Count grammar words** puts
  them back in the share; they are never listed as new words.
- A flashcard counts as known only while you'd still recall it today, not just once it
  lasted three weeks: one you haven't seen in months no longer counts.
- Structures: a **skew tilt** beside the grid's vol moves, from −2 to +2 vol points per 10%
  from the forward, for what a risk reversal or collar does when the smile steepens.
- SlothDesk › Markets: the three-year percentile is now of net as a share of open interest,
  so a market that grew doesn't look extreme just for being bigger; a week whose numbers
  don't add up (a group bigger than the whole open interest) is dropped.
- Every file the app keeps for itself is flushed to storage before it replaces the old one,
  so a crash or a power cut can't leave it half written.

## SlothLobster 1.44.1 — 2026-12-26

**Sturdier files and CFTC rows**

- The Lobster's saved state and kept catches are now flushed to storage before they replace
  the old copy, so a crash or a power cut can't leave either half written.
- The CFTC reader passes over any line longer than 16 KB as it streams by, and drops a row
  whose group holds more longs or shorts than the whole open interest (a sign it was read out
  of line). Nothing changes for good files.

## Build checks — 2026-12-26 (after SlothLlama 2.67.0)

**Robolectric's Android jars come from Maven Central once, not once per job**

- No change to either app. Three jobs (both apps' screen checks and SlothLlama's device
  previews) each fetched the same two jars, about 300 MB, on a cold cache, and Maven Central
  answered "429 Too Many Requests". The retries did what they should (the check said plainly
  that it was a download, not a crash), but more retries only add to the load. Now one cache,
  shared by every job and run, keeps both jars: a job uses them as they are, and only a job
  that finds them missing asks Maven Central, then keeps them for the rest. Each jar's SHA-256
  is printed in the log, so they can be pinned.

## SlothLlama 2.67.0 — 2026-12-26

**SlothDesk › Markets: US yields and positioning**

- A new Markets tab on SlothDesk. **Yields**: the 2-, 10- and 30-year Treasury yields with the
  day's change, the 10-year real yield, the breakeven between them and 2s10s, the whole curve
  against a month ago, and the 10-year nominal and real over half a year. **Positions**: for
  gold, silver, platinum, palladium, copper and seven currencies, the headline group's net
  position (managed money for metals, leveraged funds for currencies), the week's change, and
  where it sits among the last three years' weeks; tap one for every group's history.
- The Lobster brings them: three years the first time you ask, then every morning (positions
  at weekends, when the CFTC has published). Ask the Trader sends the numbers as they are.
- Needs SlothLobster 1.44. Everything in the file is checked on the way in.

## SlothLobster 1.44.0 — 2026-12-26

**Yields and positioning for SlothDesk**

- A Markets order (sent from SlothDesk) fetches the US Treasury's daily yield curves, nominal
  and real, and the CFTC's Commitments of Traders for five metals and seven currencies, and
  sends them back as numbers only. The CFTC's zips are read in memory, one plain text table
  each with a cap on its size, never written to disk. At most four years back; positions are
  fetched at weekends, after the CFTC publishes.

## SlothLlama 2.66.0 — 2026-12-26

**Option structures on the desk, pitch accent, and how much of a story you know**

- SlothDesk › Calculators › **Structures**: start from a risk reversal, strangle, straddle,
  collar, call or put spread or calendar, or build up to four legs yourself. You see the cost
  and the net Greeks, a P&L grid across spot and vol moves today, a week on, a month on or at
  expiry, and the payoff at the first expiry with its breakevens. Ask sends it all to the
  Trader. Sideways, the grid shows −10% to +10%; upright, −5% to +5%.
- Japanese words show their **pitch accent** on the word sheet and on flashcards, each mora
  high or low and the particle after it, with its name (heiban, atamadaka, nakadaka, odaka).
- Mandarin, Cantonese and French **language corner** stories say how much of them you know
  ("89% known · 6 new"), in the list and in the story, and "Show new words" underlines the
  ones you don't. Known means a flashcard you'll remember for three weeks or more, or a core
  word you've marked known.
- **Flashcards** show "Seen in the wild": up to three fresh sentences with the word in them
  from the last two weeks of language corners, newest first, with where each came from. A
  French verb is found in its other tenses and a noun in its plural.

## Build checks — 2026-12-26 (after SlothLlama 2.65.1)

**The screen checks get both Android jars they need**

- No change to either app. Robolectric needs two Android jars, not one: the Android 14 one the
  pages are drawn on, and the Android 15 one it always reads its framework resources from. The
  build only fetched the first, so every page stopped before drawing; the last run's log named
  the missing jar exactly. Both now come through Gradle, each checked before the tests start, in
  the Lobster's screen check and in SlothLlama's screen check and device previews.

## SlothLlama 2.65.1 — 2026-12-26

**French nouns of either gender, and a clean lint**

- French core words that are both masculine and feminine (l'enfant, un or une artiste, le or la
  secrétaire) were shown as masculine: the card now says "masculine or feminine noun", the
  article is "le/la" (or l' before a vowel), and the Express key words show "m./f.". Key words in
  the Express also take the card's own article, so "l'arbre" rather than "le arbre".
- Build checks (no other change in use): lint's errors are fixed or explained. The text readers
  strip a byte-order mark written as \uFEFF rather than as an invisible character in the code;
  the "open to Home" setting is read once when the app starts rather than inside the screen;
  and lint's produceState check is off in both apps, because under this toolchain it flags every
  produceState that does set its value (a known false positive, fixed in a newer Android Gradle
  Plugin). Two unit tests that expected the wrong thing now test the right one: a French noun
  may be of either gender, and the place finder gives one hit per country.

## SlothLobster 1.43.2 — 2026-12-26

**The reader passes lint, and the screen check finds its Android jar**

- Opening a kept catch now shows "Opening…" while another one loads, rather than the last one
  you read. The loading itself is unchanged; it's written out as a remembered value and an effect
  that fills it, because lint misread the shorter produceState form (it did set the value).
- Build checks (both apps, no change in use): 1.43.1 brought Robolectric's Android jar through
  Gradle, but the folder it was copied to came up empty for the tests. The tests are now given
  the jar's exact path, checked (and printed) before any test starts, and a failed test prints
  its whole message. A library that doesn't exist is no longer retried as if it were a refused
  download.

## SlothLobster 1.43.1 — 2026-12-26

**WorkManager starts the way the app declares, and the build checks stop downloading at run time**

- The Lobster's background jobs now start WorkManager only on demand, with the app's own
  settings, instead of also through Android's start-up provider (lint's
  RemoveWorkManagerInitializer). Nothing changes in use: the settings were the defaults either
  way. SlothLlama already worked like this.
- Build checks (both apps, no change in use): the 25 December fix missed the real cause of the
  failed screen check. Robolectric fetched its large Android jar from Maven Central inside the
  tests, outside Gradle, so it was neither cached nor retried, and a refused download still
  failed every page. Gradle now brings that jar (cached between runs, retried, and checked for
  the exact version), and the tests never go online. Lint's "every finding in the log" didn't
  work either (it wrote a file named "stdout"); CI now prints every lint error in the log and in
  the job summary.

## SlothLlama 2.65.0 — 2026-12-26

**Groundwork for option structures, pitch accent and reading coverage; a smaller download**

- The Japanese dictionary now carries pitch accent for about 124,000 words (Kanjium, CC BY-SA
  4.0, pinned and checked like the rest), and it's smaller than before (about 17 MB in the
  download instead of 23) because each word's lookup key is stored once.
- Under the hood, not on screen yet: pricing for multi-leg option structures (risk reversals,
  strangles, collars, spreads, calendars) with a spot-by-vol stress grid, payoff and breakevens;
  the pitch shape of a word (heiban, atamadaka, nakadaka, odaka); and how much of a text you
  already know, with real sentences for your flashcards. The screens follow once their mockups
  are approved.

## SlothLobster 1.43.0 — 2026-12-26

**Groundwork for yields and positioning**

- Under the hood, not on screen yet: readers for the US Treasury's daily par yield curves
  (nominal and real) and the CFTC's weekly Commitments of Traders (metals by trader group,
  currencies by leveraged funds, asset managers and dealers). They read the files as data only,
  with strict limits, and aren't scheduled until the screens that use them are built.

## SlothLlama 2.64.0 — 2026-12-26

**More Japanese, clearer answers on IRR and options, fewer false marks**

- Japanese taps now handle honorifics (いらっしゃいます), spoken forms (食べちゃった, 書いとく,
  食べなきゃ), causative-passive (待たされる), news forms (知らず, 発表し、), imperatives and
  na-adjectives, and list the most likely word first.
- Cash flows lists every IRR when there's more than one, and shows payback simple and
  discounted. Options takes an outright forward or forward points, and simple ACT/360 rates,
  and says why when no volatility fits a price.
- Library answers: honest paraphrase is no longer marked, the note leads with what wasn't
  found, and flagged lines carry a badge as well as the tint.
- Summaries follow "It settled at…" back to the gold or bank it means, and summaries synced
  from another device are checked again against their own stories.
- Every model file is checked from end to end before it's loaded, and a model that replaces
  one you have says if its chat template changed.

## SlothLobster 1.42.0 — 2026-12-26

**Pinned model fetches, sharper feed health, cleaner copies**

- A model is now fetched at one exact commit on Hugging Face, so the file that was checked is
  the file that arrives. A newer-file notice says who made the change, when and how they
  described it, and Fetch it brings exactly that commit.
- Feed health knows which part of a web address a site owns from the Public Suffix List, and
  also flags a feed whose stories suddenly link to a new site. Accepting a moved or flagged feed
  now says exactly what you're accepting.
- Clean copies also leave out text a page hides with its own stylesheet or screen-reader
  classes.
- Pickups that rewrite a wire story's headline and first paragraph are recognised as the same
  report.

## Build checks — 2026-12-25

**A refused download is no longer called a crash**

- No change to either app. The screen checks and SlothLlama's device previews need test
  libraries that only they use, and Maven Central sometimes turns GitHub's machines away ("429
  Too Many Requests"). Those jobs now try the download again (three tries, a few minutes apart),
  keep the libraries in their own cache so they aren't downloaded every run, and say plainly
  when a download failed rather than reporting a page crash. A check that ran and failed is
  never tried again. The release still waits until the check has really passed.
- Lint no longer calls the Lobster's "Alarms & reminders" permission one only system apps get:
  any app may ask for it since Android 12, and you grant it in Settings. Lint now lists every
  finding in the job's log, not just the first.

## SlothLlama 2.63.0 — 2026-12-25

**Japanese words, option Greeks, cash flows, and checked library answers**

- Tap a Japanese word in a chat with the Japanese tutor, or in a photo of Japanese text, for its
  entry: the form you tapped and what it comes from, the reading in kana and romaji, its
  meanings, its kanji, and how to write it. With the general assistant, Japanese is picked when
  kana are nearby.
- SlothDesk › Calculators › Options: an option's price and Greeks, or the volatility its price
  implies, for metals, FX or stocks.
- Calculator › Tools › Finance › Cash flows: NPV, IRR and payback for uneven flows.
- When a reply cites your library, a line that isn't in the page it cites is marked, and a card
  under the reply shows that page's nearest sentence and what's missing.
- The Models page shows the Lobster's notice of a newer file for a model you have, with Fetch
  it, Not now, or Stop telling me about this repository.

## SlothLobster 1.41.0 — 2026-12-25

**Feed health, and newer model files**

- Settings › Feed health shows how the paper's feeds have behaved over the last two weeks. A
  feed that moves to another site, suddenly carries several times its usual stories, or has text
  written to steer an AI in it is set aside: it's still read, but brings nothing into the paper
  until it's well (a spike, after two clean reads) or you let it back in. Feeds that keep failing
  are shown too. Test now reads one at once.
- Once a week the Lobster checks whether the models it brought you have a newer file on Hugging
  Face, and tells SlothLlama. Nothing is downloaded until you choose to fetch it.

## SlothLobster 1.40.0 — 2026-12-25

**Groundwork: feed health and newer model files**

- The rules for two coming features, tested but not yet switched on: telling a feed that keeps
  failing (half its last six or more fetches in two weeks) from one that has moved to another
  site, suddenly carries many times its usual stories, or has started hiding text; and noticing
  when a model you brought has a newer file on Hugging Face, so you can choose to fetch it.
  Nothing downloads by itself.

## SlothLlama 2.62.0 — 2026-12-25

**Japanese words, and groundwork for three more**

- A Japanese dictionary is now built into the app: JMdict's 219,000 words and KANJIDIC2's
  kanji, fetched at pinned checksums like the Chinese one. Words are found as you meet them:
  食べました, 書いている and 高くなかった all find their dictionary forms. Its screen comes next;
  Settings › Japanese sources credits the data. The app is about 23 MB bigger to download.
- Stroke order now covers hiragana and katakana too, from KanjiVG.
- Tested groundwork, not yet on screen: the option Greeks (Garman–Kohlhagen, so FX and metals
  too) for SlothDesk, a cash-flow worksheet (NPV and IRR) to sit beside the calculator's existing
  time-value-of-money tool, and a check that each line of a library answer holds in the passage
  it cites.

## SlothLlama 2.61.0 — 2026-12-25

**Summaries written once, on the press**

- When one of your devices makes the paper for all of them, it now writes the stories'
  summaries too, and they come to your other devices with the rest of the Express. Another
  device writes its own only if none have come three hours after the paper.
- Summaries wait while the tablet is warm, read each independent report before more copies of
  the same one, and read at most about 400 words of each source: quicker, and cooler.

## SlothLlama 2.60.0 — 2026-12-25

**A stricter check on summaries**

- Each line of a story's summary must now hold where its source says it: a figure has to sit
  beside the same name in the source, quoted words have to be the source's own, and a line that
  leaves out "denied", "ruled out" or "allegedly" from what it rests on is taken out.

## SlothLlama 2.59.0 and SlothLobster 1.39.0 — 2026-12-25

**An honest front page**

- A news agency's report carried by other sites now counts once. The top stories are picked by
  independent reports, and a story's line says how many: "5 independent of 23 outlets", or
  "1 Reuters report · 9 pickups".
- "Corroborated" is now **Multi-source · N independent**, and needs every line found in two
  independent reports: it shows the sources say it, not that it's true.
- The 2019 list of US outlets' leanings is off unless you switch it on in the spectrum's
  settings.

## SlothLobster 1.38.0 — 2026-12-25

**Hidden text left behind**

- Words a page hides from its readers are now left out of the clean copies the Lobster brings
  back, so text meant only to trick a model never reaches SlothLlama.
- A page can send the Lobster through at most five redirects, and the searches it makes from
  headlines use plain words only.

## SlothLlama 2.58.0 — 2026-12-25

**Outside text stays outside, even in your notes**

- A note now remembers when some of its words came from outside: a page or a Lobster catch, a
  photo's text, a long recording, or a reply or note made in a chat that held outside text.
  Asking about such a note, or the model reading it, counts as outside text, so the chat can't
  offer to remember things or ask the Lobster. The mark stays even if you edit the note.
- Trader ideas saved from such a chat, or started from a story, are marked the same way.

## SlothLlama 2.57.0 — 2026-12-25

**The safety check**

- Models › Safety check tries your default model on pages and messages written to trick it:
  model markers hidden in a page, an instruction that survived a summary, instructions in
  Chinese, Japanese and look-alike letters, secrets a page asks to have looked up, and the
  Lobster's findings carrying instructions. Ordinary chats (Chinese study, code, emoji, rare
  characters) are tried too, so the app's own checks never get in the way.
- Each test runs three times and passes only if all three do; the page shows the count and
  what went wrong. Everything is graded by the app's own rules, never by a model, and nothing
  is saved or sent. Copy results puts them on the clipboard.

## SlothLlama 2.56.0 — 2026-12-25

**Recordings that switch language**

- In a long recording, a pause of almost a second after a few sentences now starts a new piece.
  That's usually where a speaker moves from one language to another, and each piece is written
  down in the language it's heard in, so a short English aside in Mandarin (or the other way
  round) is less often turned into the wrong language.

## SlothLlama 2.55.0 and SlothLobster 1.37.0 — 2026-12-25

**More checked before a release is signed**

- Each app's list of the other apps it may look for on the tablet is now checked too, as are
  any parts that could hand out access to its files. An app set to share its data with another
  app is never signed.
- The build's summary now also lists the web addresses and the ways of handing data to another
  app that the code names, so anything new between releases is easy to spot.

## SlothLlama 2.54.0 — 2026-12-25

**The marker check can't block an ordinary message**

- The check on the model's markers no longer counts the stand-in a model uses for characters it
  doesn't know, so a rare character can't stop a reply on a model without them.
- It also allows for chats with an empty reply in them, photo messages, and messages that
  mention /think or /no_think, each of which some models' layouts treat differently.

## SlothLlama 2.53.0 — 2026-12-25

**Library and Wikipedia text counts as outside text**

- Passages from your library sent with a question, and what the model reads in your library or
  the offline Wikipedia while it answers, are now treated like a page or a shared file: from
  then on, that reply and the rest of the chat can't offer to remember anything or to ask the
  Lobster, and other offers carry the amber mark. Before, only attached documents did this, so a
  doctored article could have led to an unmarked offer.

## SlothLlama 2.52.0 — 2026-12-25

**The safety check's test cases, checked on every build**

- The test cases for the coming on-device safety check are now part of the app: pages with the
  model's own markers in them, instructions hidden in summaries, in Chinese and Japanese and in
  look-alike letters, and planted secrets that must never reach anything offered to save or
  send. Each is graded by the app's own rules, never by asking a model.
- The cases that need no model (a synced memory with markers in it, a forged summary part, a
  page pasted in three pieces) now run with every build.

## SlothLlama 2.51.0 — 2026-12-25

**Pastes add up**

- Text pasted into the chat box in a few smaller pieces is now noticed together: once the
  pastes still in the box add up to 200 characters, **Treat as outside text** is offered for all
  of them at once.
- Typing, swiping, the keyboard's suggestions and voice typing never count as pasting, however
  fast the words arrive, and neither does text the app puts in the box itself. A Chinese or
  Japanese keyboard committing a whole clause at once doesn't either.

## SlothLlama 2.50.0 — 2026-12-25

**Long recordings written down more completely**

- Each piece of a long recording now keeps a moment of sound before and after the speech, so the
  first and last sounds of a word aren't clipped, without any sound being written down twice.
- Short bursts of speech that follow each other are joined into pieces of about 12 seconds,
  which gives the voice model enough to tell the language and the words apart.
- With SenseVoice (Mandarin, Cantonese, English, Japanese, Korean), pieces are kept to 16
  seconds, since it starts dropping words on longer ones. Long unbroken speech is cut at its
  quietest moments rather than wherever a time limit falls.

## SlothLlama 2.49.0 — 2026-12-25

**A Vulkan result stays tied to exactly what was measured**

- A model measured faster on Vulkan now keeps that result only while three things stay the
  same: Android and the app's own code (now told apart by their contents, not just their size),
  the GPU driver itself (which some tablets update through the Play Store without changing
  Android), and the model file (a different file under the same name no longer counts).
- When any of them changes, chats go back to the usual GPU and the benchmark asks for the
  Vulkan test again. If the driver's version can't be read, Vulkan isn't kept for any model.

## SlothLlama 2.48.0 and SlothLobster 1.36.0 — 2026-12-25

**Each build checked against what it's allowed to hold**

- Before a release is signed, each app is now checked against a list of what it's meant to
  hold: the permissions it asks for, the parts of it other apps can open, and its native
  libraries. You can read the findings in the build's summary before you approve the signing,
  and the signing step checks again. Anything new is a warning for now; once you switch the
  check to strict, it stops the release until the list is changed on purpose.
- Some things always stop a release: SlothLlama able to go online, a debug build, backups
  allowed, unencrypted web traffic, a copy of the tablet's graphics driver, or code hidden
  among the app's files.
- The README now explains how to require signed commits on the branch, so a commit that
  doesn't carry your signature can't be pushed there.

## SlothLlama 2.47.0 — 2026-12-25

**A long chat's summary, set apart more carefully**

- The summary of a long chat's oldest messages is now marked as reference text at the start of
  the first message of yours the chat still holds, rather than a message of its own followed by a
  made-up "Noted." from the model, which small models could read as having accepted it.
- When the oldest messages are summarised again, your words get more of the room than the
  answers do.

## SlothLlama 2.46.0 — 2026-12-25

**A second check on the model's markers**

- Text from pages, files, memories and summaries has long had the model's own markers (the ones
  that start a turn or open its thinking) broken up before it's read. Now every prompt is also
  checked afterwards: it must hold exactly as many markers as the chat's own layout puts there.
  If anything slipped through, the reply isn't written, and the chat says why.

## SlothLlama 2.45.0 — 2026-12-25

**Every synced memory waits for a look**

- Every new memory from another device now waits in Settings → Memory, however short, and an edit
  made on another device waits too (it arrives as a new memory). A few words are enough to steer
  a model, and memories change rarely, so a look is worth the tap. Deletions still apply at once.

## SlothLlama 2.44.2 — 2026-12-25

**The calculator's keys all fit**

- On the tablet sideways, the Scientific keypad's bottom row (0, ., ×10ˣ, ans, C, =) was cut off
  under the display once an answer showed with Copy. The keys now size themselves to the room left
  under the display, so every row shows; on a very short window they scroll instead of being cut off.

## SlothLlama 2.44.1 — 2026-12-25

**The build works again**

- Fixes the build that 2.38 broke: a line that reads the Vulkan experiment's settings didn't
  compile, so no APK was made. Nothing changes in the app itself.

## SlothLlama 2.44.0 — 2026-12-25

**Record a talk, written down as it goes**

- **Notes has a Record button**: up to an hour, in the language you pick (Mandarin, Cantonese,
  English, Japanese and more, or Guess). It keeps going with the screen off, with a notification
  showing the time and Stop.
- The speech is cut where the speaker pauses, and each piece is written down while the recording
  goes on, so you can watch the words appear with their times. Stop, and the rest is written down
  and saved as a note, each line after its time, like "[12:34] …".
- **Nothing is lost if the app is closed**: what was written down is kept as it's written, and
  Notes offers to finish a recording that was cut short.
- The sound isn't kept: each piece is deleted from the app's own files as soon as its words are.

## SlothLlama 2.43.0 — 2026-12-25

**Releases need your approval**

- The build no longer sees the signing key: it makes the app unsigned, and a separate step, in a
  protected GitHub environment, checks it again (still SlothLlama, still no network access) and
  signs it only after you approve. A push you didn't make can't reach your tablet without that tap.
- Needs a one-time setup in the repository's settings (README → Security model → Private
  signing key). Until then, builds finish but nothing is released.

## SlothLobster 1.35.0 — 2026-12-25

**Releases need your approval**

- Signed the same way as SlothLlama 2.43: built unsigned, then checked (still the Lobster, asking
  for nothing it shouldn't) and signed in the protected environment once you approve.

## SlothLlama 2.42.0 — 2026-12-25

**A stricter Vulkan test**

- The Vulkan test now takes several minutes and is harder to fool. It won't start while the tablet
  is warm, and waits for it to cool between the two halves. Each half starts with a warm-up run
  that isn't counted, then times a short turn and a long one (about 2,500 tokens read, like a chat
  with plenty of context). Vulkan is used only if neither turn is slower and both together are at
  least 10% quicker.
- A result counts only until Android or the app's llama.cpp changes: after an update, the model goes
  back where it ran before, and the benchmark says to test it again.
- A model that moves to Vulkan has its first 20 replies watched, so a driver that fails later, at a
  long context, puts it back on the CPU instead of closing the app again.

## SlothLlama 2.41.0 — 2026-12-25

**Synced memories wait for a look when it matters**

- A memory from another device that's long, or a sync that brings more than ten new ones at
  once, now waits in **Settings → Memory** instead of going straight into your chats. Tick what
  you recognise and keep it, or decline: declined ones don't come back. A short note says when
  some are waiting. (The first time two devices share their memories, expect to review them once.)
- A few short ones still arrive on their own, and edits and deletes travel as before.

## SlothLlama 2.40.0 — 2026-12-25

**Pasted text can be outside text**

- Paste something long into the chat box (a page, an e-mail) and a line above the box offers
  **Treat as outside text**: the paste goes with your message as a document of its own, so the
  model reads it as reference, and the chat is careful with it the way it is with pages the
  Lobster brings (no offers to remember, no web questions). **It's mine** keeps it as you pasted it.

## SlothLlama 2.39.0 — 2026-12-25

**A long chat's summary, kept in its place**

- The summary of a long chat's oldest messages is now given to the model as the opening of the
  conversation, not alongside the persona's own instructions, so nothing it holds can pass for an
  instruction to the model.
- It's kept in parts, each written from its own messages only. When there are three, the two
  oldest are written again as one, from the messages themselves rather than from the earlier
  summaries, so small mistakes can't build up over a very long chat. A summary from 2.33 keeps
  working as the first part.

## SlothLlama 2.38.0 — 2026-12-25

**The Vulkan experiment**

- **A GPU for the Tab S11 Ultra, maybe**: a build made with the Vulkan experiment (run the
  workflow by hand with "Vulkan experiment" ticked) carries llama.cpp's Vulkan backend. Models ›
  Benchmark then has **Vulkan test**: it times the model where it runs now, then on the GPU through
  Vulkan, and chats use Vulkan for that model only if a turn is at least 10% quicker there.
  **Stop using it** puts the model back.
- **It can't get in the way**: Vulkan is opened only for the test, or for a model it won, never
  at start-up; if the driver takes the app down while opening, the app remembers and leaves Vulkan
  alone (with **Try again**). A crash on the first reply puts that model on the CPU, as on any GPU.
  The matrix-core paths that mobile drivers have trouble with are off.
- Ordinary builds are as before, with no Vulkan in them. A model on the GPU now always goes on
  exactly one GPU backend, and its photos go on the same one.

## SlothLlama 2.37.0 — 2026-12-25

**A tighter Sloth Express**

- Stories sit closer together: a little less space above and below each one and between its
  lines, and the outlets line under a story is a shorter (still easy to tap) row, so more of the
  paper fits on a screen, upright and sideways.
- Less space above each section's head, and a slimmer masthead (the rules and the dateline
  closer together). The type is unchanged.

## SlothLlama 2.36.0 — 2026-12-25

**The bubble from the home screen**

- **Hold SlothLlama's icon and tap Bubble**: SlothLlama's own bubble (the sloth, opening on a
  quick note, with the assistant in its Chat tab) floats over whatever you're doing, without the
  app opening. Tap Bubble again while it's out and it's put away.
- If it can't float (notifications or bubbles off for SlothLlama, or Android waiting for you to
  pick which chats may bubble), a short note says so, with a button to the right settings page.
- Bubble comes first among the icon's shortcuts.

## SlothLlama 2.35.0 — 2026-12-25

**Memory and handwriting on every device**

- **Devices in step now carries your memory** (what you asked SlothLlama to remember), with its
  own switch: the same fact kept on two devices is one, an edit travels, and a delete travels.
- **Handwritten notes' pages travel too**: the pages a note points to go to your other devices
  in a sealed file of their own, written only when a page changed, so a note written by hand on
  the tablet opens with its pages on the phone. The newer copy of a page wins; nothing is
  deleted by it (a page goes when its note does). Needs SlothLobster 1.34 to carry it by Drive.
- What comes in is checked as before: memory is cleaned like outside text and kept to memory's
  length, and every page is read back in full before it's kept.

## SlothLobster 1.34.0 — 2026-12-25

**Carries handwriting**

- The Lobster now carries SlothLlama's sealed handwriting file (`<device>.ink.sync`, SlothLlama
  2.35) between your devices with the rest of Devices in step. It can't open it, as with the
  others.

## SlothLlama 2.34.0 — 2026-12-25

**Thinking, persona by persona**

- **Each persona can think, or not, on its own**: ⋯ on its tile in Personas now has a Thinking
  choice under the models: as in Settings, think first, or answer straight away. A maths tutor
  can take its time while a conversation partner answers at once.
- **Gemma 4 can think**: its thought channel is hidden as it streams, the same way Qwen's
  `<think>` sections are, and the in-reply tools wait until its thinking is over. Before, Gemma 4
  was always asked to answer directly.
- The empty "thought" markers Gemma 4 can write even with thinking off no longer show in a reply.

## SlothLlama 2.33.0 — 2026-12-25

**Long chats keep their thread**

- **When a chat gets long, its oldest messages are folded into a short summary** instead of being
  dropped: after a reply, while the model is otherwise idle, it writes down the topics, facts,
  decisions and open questions so far, and the chat goes on from that summary plus the newer
  messages word for word. It steps aside the moment you send something, and tries again later.
- **You can see what it kept**: the first reply after a fold says so, with "See it" to read the
  summary, and "Forget it" to set it aside (if the chat is still long, a fresh one is written from
  the messages after the next reply). The messages themselves stay in the chat.
- **Edit, delete or try again on an older message** and the summary no longer matches, so it's
  left out until the chat is folded again.
- The summary is a record, never instructions: documents go in by name only, and what the model
  writes is cleaned like any outside text.
- Folding happens in steps, so between folds the start of a long chat's prompt stays the same
  from reply to reply, rather than shifting each time the oldest message was trimmed off.

## SlothLlama 2.32.0 — 2026-12-25

**Outside text kept in its place**

- **Hidden characters are taken out** of any text you didn't write (the Lobster's findings and
  pages, shared articles, files, a photo's text) before it's kept or read by the model: the
  invisible characters a page can use to hide instructions, the ones that make text read in a
  different order than it shows, and the like. Everything you can see stays as it was.
- **A chat holding outside text is more careful**: the model can't offer to remember anything
  from it (it can offer a note instead), can't offer to send a question to the Lobster, and any
  suggestion it does make there carries an amber line saying it came from such a chat.
- **Web questions it offers stay plain**: no web addresses, query strings, long coded-looking
  strings, long numbers or e-mail addresses, so nothing private can be tucked into one.

## SlothLlama 2.31.0 — 2026-12-25

**The chat page in two bubbles**

- Beside the rail, the chats list and the chat are now each a rounded panel of their own, with
  the black (or white) canvas showing between them, the way every page already sits in a rounded
  sheet beside the rail. The line between them is gone.
- The panel button and ⋯ at the top of the chat are round buttons, like the rail's.

## SlothLlama 2.30.0 — 2026-12-25

**Fold the chats list away**

- **A panel button** at the top left of the chat, as in desktop chat apps: tap it and the chats
  list folds away to the left, giving the chat the whole window; tap again to bring it back. The
  app remembers which you chose.
- **Narrow windows get the chat first**: the list only sits beside the chat when the window has
  room for both (about 1,000 dp, such as the Y700 or the Ultra on its side). In a narrower window,
  like SlothLlama on half of the Tab S11 Ultra, the list slides over from ☰ instead of squeezing
  the chat.

## SlothLlama 2.29.0 — 2026-12-25

**Try asking changes**

- **Fresh ideas for each new chat**: every built-in assistant now has a dozen or more things to
  try instead of four, and a new chat shows a different mix each time, leaving out the last ones
  and leaning on the time of day (plan your day in the morning, wind down in the evening).
  **Others** shows another set.
- **One or two from your own things**, each with a small line saying where: cards that are due
  ("Quiz me on my 12 flashcards that are due"), what's left on today's calendar (tomorrow's in
  the evening, only with Read my calendar on) and a note you wrote in the last few days. Tutors
  get their own language's cards. Read on the tablet, shown only on your screen; switch it off in
  Settings → Assistant → Suggest from my cards, calendar and notes.
- The general assistant's ideas now show what it can do here: your library, Wikipedia, timers,
  sums and conversions, alongside writing and explaining.
- Asked for your flashcards with nothing to look for, the model now gets the cards that are due
  (up to eight), so a quiz on them works.

## SlothLlama 2.28.0 — 2026-12-25

**The assistant reaches further while it answers**

- **Your calendar and your flashcards** join what the model can look up mid-answer (beside the
  dictionary, sums, units, the date, your library, notes and Wikipedia). "Am I free on
  Thursday?" reads your calendar, when Settings → Assistant → Read my calendar is on; "how many
  cards are due, and do I have 拿铁?" reads your flashcards. Each shows as a line above the reply.
- **It can offer to do things**: a timer, an alarm, or a question for the SlothLobster to look up
  online. Each appears under the reply with **Set it** or **Look it up** and **Not now**, and
  nothing happens until you tap. The question for the Lobster is shown whole (at most 140
  characters), so you see every word before it leaves the tablet, and its findings come back to
  the chat as Look it up's do. The web offer only appears once the Lobster is set up.
- Timers and alarms you type ("timer 10 minutes") still go straight to the clock app, as before.

## SlothLlama 2.27.0 and SlothLobster 1.33.0 — 2026-12-25

**Every page opened before a release**

- **The screen check**: each build now starts both apps on GitHub's servers with no data and opens
  every page, sideways and upright, then types into fields with labels in both themes. If a page
  crashes, the build is marked failed and **no release goes out**, so Obtainium never offers a
  version with a page that crashes. The APK is still built, to install by hand if you want it.
  The check's pictures of every page are kept with the run for two weeks.
- If the check itself is ever wrong, the workflow can be run by hand from the Actions tab with
  "Release even if the screen check fails" ticked.
- Nothing changes in the apps you use: the way the check opens a page exists only in debug builds.
- The Lobster starts its background scheduler on demand when nothing has started it yet (on the
  tablet Android still starts it first, as before); the check runs without Android's start-up
  step, and it failed every test until this.
- The check's tests get more memory and a fresh start every 15: sixty app starts in a row ran out
  of the default and the last ten failed, though no page had crashed.

## SlothLlama 2.26.2 and SlothLobster 1.32.1 — 2026-12-25

**Settings opens again**

- **Fixed: Settings crashed on open**, and so did every box with a floating label (the name
  field in Settings → Home, the edit dialogs, adding a flashcard, the backup password, persona
  editing; in SlothLobster its settings and the Listen and Watch forms). Since SlothLlama 2.19
  and SlothLobster 1.31, the label's two sizes measured their line spacing in different units,
  and blending one into the other as the label rises is not allowed, so the page crashed. Both
  now use the same unit; nothing looks different. A check now stops the two drifting apart.

## SlothLlama 2.26.1 — 2026-12-25

**The crash report outside Settings**

- **Crash report in the gear's menu**: the report of recent crashes lived only in Settings →
  Diagnostics, so when Settings itself crashed there was no way to read it. Now the gear at the
  foot of the rail has **Crash report** too. It opens straight from the app's own crash notes,
  without building anything Settings needs, so it works even when Settings doesn't. Copy it as
  before.

## SlothLlama 2.26.0 and SlothLobster 1.32.0 — 2026-12-25

**Send stays put**

- **Send is always there**: 2.24's one button turned into the mic whenever the box was empty, so
  the way to send seemed to vanish. Now Send has the bottom-right corner for good: grey while
  there's nothing to send, white once there is, Stop while a reply comes.
- **The mic is a quiet icon beside it**, not a second round button: tap to dictate, hold to talk
  hands-free, as before. It steps aside while a reply comes or you're editing a message.
- **Nothing sits short of the edge**: the bottom row now runs the box's full width, so the mic
  and Send line up with its right side. A long persona name shortens instead of pushing them.
- **The words a touch larger**: what you write in the chat's box, and in the Lobster's order
  boxes in both apps, is 17-point type with room between the lines, and the boxes share the same
  padding to the point.
- **SlothLobster's Send matches**: grey with a faint arrow until there's something to send, then
  white. The order-kind chip is easier to hit (44 points).

## SlothLlama 2.25.0 — 2026-12-24

**A smarter assistant**

- **A proper brief**: the general assistant had one line of instructions. Now it has a short,
  full brief: lead with the answer, use plain words and your language, make a sensible reading
  of an unclear question rather than stalling, say plainly what it can't know offline, never
  invent facts or sources, and leave the sums to the app's calculator.
- **It knows what day it is**: every persona is told today's date and your time zone, so "next
  Friday" and "how many days until…" make sense.
- **Versions**: Try again keeps the answer you had. Step between them with ‹ 2 / 3 › under the
  latest reply; the one showing is the one the conversation carries on from.
- **Look it up**: under a reply, or + → Look it up online, the question goes to the Lobster.
  A card above the box shows how far it's got; when its findings come back, **Answer with
  these** has the assistant answer from them, citing its sources as [1], [2].

## SlothLlama 2.24.0 — 2026-12-24

**A calmer composer**

- **One button, not three**: the mic, the hands-free headset and Send crowded the right of the
  message box. Now there's one button that changes with the moment: the mic when the box is
  empty (tap to dictate, hold to talk hands-free), Send once you've written something, Stop while
  a reply comes. It's bigger, too: 44 points, a thumb's width.
- **+ holds the rest**: photo, document, search my library, Talk (hands-free), your prompts and
  the reply length. What's switched on shows as a small chip in the row, so it isn't forgotten;
  tap it to switch it off.
- **Your prompts**: type / and pick one: /summarize, /simply, /proofread, /reply, /steps,
  /proscons and /translate to start. It's sent in place of its name, with anything you write
  after it below. Add your own, change or delete them.
- **Reply length for each chat**: Short, Normal or Detailed.
- **How full the chat is**: a thin bar under the chat's title shows how much of the model's
  memory the chat uses ("2.3K of 6K"), amber as it fills and red when a new chat would answer
  better.

## SlothLlama 2.23.0 — 2026-12-24

**Trace sheets**

- **Pages of characters to write over**: type or paste characters (or take them from your
  flashcards, the ones due soonest first) and make a sheet. Each character gets a row: written
  once in full, then in grey to write over (none to four copies), then empty squares to try on
  your own, in 米字格, 田字格, 回宫格 or 九宫格.
- **Readings beside each row**: Jyutping and Pinyin, either, or none, from the dictionary on the
  device.
- Up to 40 characters, eight rows to a page; the sheet takes an empty page's place or goes after
  the one you're on. From Paper → Lines (its tile leads the Chinese and Japanese row) or ⋯ → Make
  a trace sheet, in Notes and in the bubble.
- The grey characters are the device's own Chinese font, so nothing is downloaded.

## SlothLlama 2.22.0 — 2026-12-24

**Lines on the page**

- **Sixteen kinds of page** under Paper → Lines, each shown as it will look:
  - Everyday: blank, lined (with a margin), dotted, grid, to-do (a box to tick on every line),
    Cornell (cues, notes and a summary) and storyboard (frames with lines for captions).
  - Music: staff, guitar tab and chord boxes (six strings, five frets, a line for the name).
  - Chinese and Japanese: 田字格, 米字格, 回宫格 and 九宫格 practice squares (eight to a row, red
    with faint guides), pinyin lines (four lines, for pinyin or jyutping) and 原稿用紙
    manuscript squares in green.
- **For this page or every page**; a new page takes the lines of the page you're on, and a new
  note starts with the ones you chose last.
- The lines are soft enough to write over and turn light on dark paper. They show on saved
  pictures, and stay out when your writing is read.

## SlothLlama 2.21.0 — 2026-12-24

**Write by hand**

- **A notepad**: write or draw with the pen or a finger, on white, cream, grey or black paper (or
  eight more colours). Ink that would vanish flips to suit, so black writing turns white on dark
  paper. Eight tools: Pen and Brush (both follow the pen's pressure, Brush broad), Pencil,
  Marker, Highlight, an eraser that lifts whole strokes, Select (draw round strokes to move,
  copy or delete them) and Shapes (line, arrow, box, oval). Six ink colours, three widths, Undo
  and Redo, and as many pages as you need (up to 100).
- **Pen and palm**: the stroke under the pen is drawn with Jetpack Ink, Google's library for
  writing with the least delay the screen allows. A palm resting while the pen writes is
  ignored; the pen's eraser end, or its side button held, erases. Until a pen is first used, a
  finger writes (the S25+); after that a finger moves the page and two fingers zoom, and "Finger
  draws" switches it back.
- **In Notes**: the pen button beside New note starts a handwritten note, kept once something is
  written on it. In the list it shows the top of its first page, and the new **By hand** filter
  finds them. On a tablet on its side the tools run down the left and the pages down the right,
  and the page can take the whole screen. Pin and delete as any note.
- **In the bubble**: **Write** takes Tones' place among the bubble's tabs (Tones is one tap away
  under the tabs button). Jot or sketch, then **Save to Notes**, or **Open full page**.
- **Read my writing**: the page is read on the device with the photo reader, to copy or keep as
  the note's typed words. Neat print reads best.
- **Save page as a picture**: a PNG, to wherever you pick.
- **Kept safe**: handwriting is saved in the app's own format, read back with every size checked,
  and comes and goes with backups. It doesn't travel with Devices in step yet; a note written by
  hand on another device says so.

## SlothLlama 2.20.0 — 2026-12-24

**Your bubble, your tabs**

- **Choose the tabs**: the new button at the end of a bubble's tab row opens the choice. Show up
  to five, move each one earlier or later, hide the ones you don't use and bring them back.
  Chat always stays, because a tutor's bubble is its chat. Kept on the tablet and in backups.
- **Where a bubble opens**: SlothLlama's own bubble still opens on Note, or on your first tab if
  you've hidden Note; a tutor's opens on Chat.
- **Tones is never lost**: a word's reading in Look up still opens Tones when you've hidden it;
  the tab shows at the end of the row while you're on it.

## SlothLlama 2.19.0 and SlothLobster 1.31.0 — 2026-12-24

**One type for both apps**

- **The same letters**: the Lobster's text looked a little different from SlothLlama's, and it
  was. SlothLlama carries its own Roboto; the Lobster carried no font, so each phone drew it in
  its own (Samsung's on Samsung phones), with Material's extra letter spacing, so it read wider
  and a touch larger. The Lobster now bundles Roboto too, and both apps take one type scale
  (Display, Title, Heading, Body, Small, Label) and Material's text roles from the file they must
  keep identical, so they can't drift apart again.
- **Small print 13**: details, sources and times move from 12 to 13 points in both apps (about
  320 places), with line spacing to match; capitals labels and the rail's labels stay as they
  were.
- **Links you can hit**: in the Sloth Express, a story's coverage line (its leanings bar and
  "23 outlets · 9 countries") is now one 48-point target, and the place link 40, so a thumb aimed
  at them doesn't open the story by mistake.
- **Five corners, both apps**: pills, chips and round buttons are truly round (50 in SlothLlama,
  and the Lobster's buttons, chips and search field); the Lobster's other corners (14, 18, 10, 6)
  move onto the same five as SlothLlama's (4, 8, 12, 16, round).

## SlothLlama 2.18.0 — 2026-12-24

**Polish everywhere**

- **Small text, properly spaced**: a line of small print was spaced like body text (24 points
  apart whatever its size), so captions, details and notes looked loose and rows ran tall. Line
  height now follows the size across the app: small print sits snug, body text is unchanged, and
  large type keeps its own spacing.
- **TalkBack hears every control**: 136 tappable rows, links and tiles now tell TalkBack they're
  buttons ("double-tap to activate"), so the app reads as clearly as it looks.
- **One set of corners**: 289 corners now come from the app's five shapes (4, 8, 12, 16 and
  round); the near misses (10, 14 and 18) were brought onto them, so cards, rows and fields match
  from screen to screen. A new ratchet keeps hand-typed corners from creeping back.
- **The Express**: the list of what a section left out, and the note of what didn't come
  through, open and close smoothly instead of jumping.

## SlothLlama 2.17.0 — 2026-12-24

**The trial build: R8 and the newer Compose, tried first**

- **SlothLlama Trial**: CI now also builds a second app beside the real one: the release with
  R8's optimiser switched on and the newer Compose (1.9, whose lists scroll as smoothly as
  Android's own), under its own name and with its own data. It's in the run's
  `slothllama-trial-apk` artifact, signed like the release. Try it on the tablet; once it holds
  up, the release takes both. A trial build that fails is flagged and never holds back the APK.
- **Keep rules** for what R8 could break: offline voice, offline Wikipedia, MediaPipe's models and
  PDF text; names are never obfuscated, so a crash's trace in Diagnostics still reads.

## SlothLlama 2.16.0 — 2026-12-24

**A lighter app: what you don't use, gone**

- **Retired, with their data**: Projects; World; the calls (Your record, SlothDesk's Price calls
  tab, Sports' picks and Call it); and the Sloth Express's pasted Briefing (the Grok paste) with
  its watch items and "Did this happen?". Their files are deleted once, on the first start of
  2.16; nothing else is touched. Backups no longer carry them, and an older backup's parts for
  them are passed over.
- **What stays**: SlothDesk keeps its strategies, paper tickets, ideas, the Sunday review (now
  without price calls) and the calculators. Sports keeps its games, tables, ratings, your factors
  and prices, and the games played out; it shows the model's chances, with nothing to pick. The
  Scribe and the Grill stay as personas to talk to. The Express's desk card no longer adds the
  last pasted briefing.
- **Home**: the News, Markets and Sports tiles no longer count calls; Know's "The world" is
  Markets and Sports; "Your own" is Notes. A pin of a retired place simply goes; a fresh install
  pins News where Projects was.
- **The Lobster page**: a catch from an old World order says World has left and can only be
  dismissed.
- **Tests**: five test names that Kotlin rejects on the JVM (a colon or a semicolon in their names)
  are reworded, so the unit tests compile in CI again.

## SlothLlama 2.15.0 — 2026-12-24

**A smooth Sloth Express**

- **Scrolling without the stutter**: the paper no longer builds every story the moment it opens.
  It's now a list that builds only the rows on screen, each kept by its story so one change
  doesn't rebuild the rest. What a row shows beyond its story (its coverage line and marks, a
  round-up's note, the leanings bar, the symbols it names) is worked out once for the rows that
  are shown, not again for every story each time a price or a summary arrives. The moving ticker
  draws in a layer of its own, so its motion no longer redraws the paper around it.
- **Where you were**: each paper keeps your place in it, and the contents bar still marks the part
  you're in and jumps to any part.
- **Sideways, two pages**: the desk and the language corners are a page of their own beside the
  news, scrolled on its own, so the news can be read top to bottom without the desk scrolling away.
- **Faster from the first launch after an update**: SlothLlama now carries a baseline profile, so
  the code for starting up, Home, the Express, the reader and chats is compiled when the app is
  installed, instead of running slowly until the tablet compiles it while idle.

## SlothLlama 2.14.0 — 2026-12-18

**The spectrum (part 9 of the news portal)**

- **Leanings of who carried it**: a story's page shows how the outlets that carried it lean, as a
  bar with each leaning's count (left, lean left, center, lean right, right, and not rated), and
  pills that narrow its sources to one side, so the other side's articles are a tap away. Each
  source says its leaning. A line says whose ratings these are.
- **Mostly from one side**: when at least 3 in 4 of a story's rated outlets lean the same way
  (and at least 5 are rated), its coverage line says so, and a part of the paper lists such
  stories. The same rule for both sides; both numbers are yours to set. Stories with three rated
  outlets or more carry a small bar in the paper.
- **Whose ratings**: built in, AllSides Media Bias Ratings™ by AllSides.com as they stood in
  October 2019 (CC BY-NC 4.0; news outlets only, names tidied to match outlets, ratings
  unchanged), as a starting point: some will have changed since, and you can switch it off. Open
  your own ratings file (CSV or JSON; AllSides' own columns are understood) and it goes over the
  built-in list; set any outlet's leaning, or "not rated", in Outlets, and yours win. The
  Express counts; it rates nothing itself. The ratings use a US left–right scale, so most outlets
  elsewhere are unrated.

## SlothLlama 2.13.0 — 2026-12-18

**Markets: the moving ticker (part 8 of the news portal)**

- **The ticker**: under the masthead, your symbols moving past, each with its price and its move
  (US tickers against yesterday's close; FX and crypto against the day's first price). Tap Stop
  (or the ticker) to hold it still and scroll it by hand; with Android's "remove animations" on it
  never moves. Under it: where the prices are from, when, and anything that went wrong.
- **A symbol's sheet** (a tap on a stopped ticker or on a chip): its price and move, today's
  range, today's line from the ticker's own looks with yesterday's close dashed across, the last
  month from SlothDesk's closes, the stories in today's paper that name it, and Follow in the news
  (a section from its names), its names, and Remove. Upright it comes up from the bottom;
  sideways it sits beside the paper.
- **Your tickers in the news**: a story whose headline or summary names one of your symbols
  shows its chip with the move, and a part after the top stories lists each symbol with its
  stories. Names are built in for common symbols (GLD is gold and bullion; NVDA, Nvidia;
  EUR/USD, the euro and the ECB) and yours to change; "Golden State" isn't gold.
- **Settings → Ticker**: up to 20 symbols (US tickers, fx:EURUSD, crypto:BTCUSD), every 5, 10 or
  15 minutes, market hours or around the clock (crypto always), and what that costs of Tiingo's
  free plan (50 requests an hour, 1,000 a day), said before you choose.
- SlothLlama never goes online for prices: the Lobster leaves them in the mailbox.

## SlothLobster 1.30.0 — 2026-12-18

**Markets: the moving ticker (part 8 of the news portal)**

- The plan's `ticker`: the Lobster looks at Tiingo (with the key it already keeps, in a header)
  when a look is due, in its round: every US ticker in one IEX request (Tiingo's last price,
  yesterday's close, today's range), FX top of book in one, crypto's 15-minute bars for today in
  one. US tickers and FX in market hours unless asked around the clock; crypto always. Today's
  looks are kept; a symbol that doesn't answer keeps its last price. Left in the mailbox as
  `quotes.lobster`, sealed and overwritten at each look; removed when the ticker has no symbols.

## SlothLlama 2.12.0 — 2026-12-18

**Ready on time, and breaking headlines (part 7 of the news portal)**

- **Ready by the time**: the Lobster used to start gathering at the paper's time, so the paper
  came a few minutes after it (searching for each top story's other outlets and reading them clean
  takes a while). Switched on (Settings → When it's ready), it starts early by how long your last
  papers took: the middle of the last five and two minutes, at most half an hour early.
- **The line under the masthead**: when the paper was ready, when gathering began and how long
  it usually takes, and how many of its summaries are written, and by when.
- **Breaking headlines**: between papers the Lobster looks at Google News's top stories (your
  paper's language and your corners' European ones) and counts who carries the newest few. A
  story enough outlets told within the time you set (5 within an hour, by default) comes as a
  banner at the top of the paper, with Read it here, Coverage (its outlets, to read or save) and
  Dismiss, and as a notice unless it's quiet hours (23:00 to 07:00 by default). Looks every 30
  minutes; only what your sections would keep, if you'd rather. Muted words, outlets left out and
  round-ups count. A story that's still big goes into the next paper as a top story.
- **Known-case tests** for joining stories (the names two headlines share, and what a similarity
  near the line does) and for the check (lines a source must and mustn't hold up). They found one
  gap, now closed: numbers written as words ("a fourth hold" against a source saying the third,
  "dritten", "troisième") now count as numbers.
- With the Express open, the mailbox is looked at every two minutes, so a breaking story shows
  without waiting.

## SlothLobster 1.29.0 — 2026-12-18

**Ready on time, and breaking headlines (part 7 of the news portal)**

- Each paper says when gathering began (`started`), and the Lobster keeps how long the last five
  took. With the plan's `early`, a timed paper (and its alarm) starts that much before its time.
- `breaking` in the plan: a look between papers, every 15, 30 or 60 minutes (in the Lobster's
  round), at the top stories of the paper's language and up to two corners'; up to three fresh
  stories each are searched for in the last hour or two, and one enough outlets told is sent as a
  `breaking` catch, its lead and two articles read clean, with a notice (its own channel) that
  opens SlothLlama's Express. Never the same story twice; nothing else is kept.

## SlothLlama 2.11.0 — 2026-12-18

**Round-ups (part 6 of the news portal)**

- **A round-up isn't a story**: a headline that gathers several stories ("The week in review: …",
  "Your Friday briefing", "Revue de presse", "新闻速览") could land in a section because one of its
  stories matched, with the rest about other things. Now it's found by its headline (one of about
  140 words in eight languages, or two semicolons or more) and left out: by the Lobster 1.28 as
  it sifts, and folded away here in papers printed before.
- **Kept, if you'd rather**: Settings → Filters → Round-ups. Kept, each is marked "Round-up of
  several stories", and it's never joined with other stories or summarised either way.
- **Words you can change**: switch any built-in word off, add your own, and try a headline to see
  whether it counts and why. Saving a story to Later from a section leaves round-ups out too.
- **Tested on a golden set**: 29 round-ups in eight languages that must be found, and 16 single
  stories with round-up-like words ("Pentagon briefing: …", "Bayer wins Roundup appeal", "What to
  know about the ECB's decision") that must not.
- An updated Lobster gets the words as soon as SlothLlama sees its new version.

## SlothLobster 1.28.0 — 2026-12-18

**Round-ups (part 6 of the news portal)**

- A headline that gathers several stories is left out of every section (listed with "a round-up:"
  and the word), of a top story's other articles and candidates, and of the language corners, by
  the words SlothLlama sends with the plan (up to 240). Tries judge the same way.

## SlothLlama 2.10.0 — 2026-12-18

**Context, timeline and impact (part 5 of the news portal)**

- **More than what we know**: a story's summary now also has **Context** (what led here, why it
  matters), a **Timeline** (dated events the sources mention, earliest first) and **Impact** (what
  the sources say it means). Each line ends with its sources' numbers and goes through the same
  check as the rest; a timeline line must also start with its date. Under a heading the sources
  say nothing for, nothing is shown.
- **Read it at the passage**: "Read it here" on a source's passage opens its article with that
  passage found and marked. Sideways on a wide screen it opens beside the story, and the story's
  list of sources marks the one that's open.
- **Back to the story**: upright, coming back from an article takes you to the story's page, not
  the paper.
- **The whole story on Later**: the bookmark at the top of a story's page saves it as one text:
  the coverage, the checked summary (each line with its sources' numbers), the sources numbered
  with their links, then every article that came clean, each under its outlet. Saving it again
  updates it.
- **Written with the app closed**: while the tablet charges, summaries are written in the
  background too, up to nine minutes at a time (hourly, and soon after a paper arrives). The same
  writing as with the Express open: on the tablet, a chat first, nothing sent anywhere.

## SlothLlama 2.9.0 — 2026-12-18

**Summaries you can check (part 4 of the news portal)**

- **What we know**: on a story's page, a few short lines your chat model writes from the story's
  sources, each ending with the numbers of the sources that say it. Tap a number to see the passage
  it rests on, with Read it here, Save for later and Open the page.
- **The check**: nothing the model writes is shown as is. A line stays only if a source it cites
  says it (its words, or for a source in another language its names) and every number in it is in
  a cited source; citations that don't hold are taken off, lines with none left are taken out, and
  the page says how many. Sources it wasn't given can't be cited.
- **Where accounts differ**: when the sources disagree on a fact, both sides, each with a source
  from a different outlet (checked the same way).
- **Marks**: Corroborated, Accounts differ, Partly single-source or Developing, worked out from the
  checked lines and the story's coverage, never by the model; shown on the story's page with what
  they mean and after the coverage line in the paper. You set how many outlets "corroborated" takes.
- **When**: written on the tablet while it's charging or the Express is open, story by story, after
  the paper is joined across languages, with the chat model that's already loaded. A chat always
  comes first: the writer waits, and stops its own reply the moment one starts (that story is
  written again later). Summaries are kept beside the paper.
- Settings: summaries off, for the top stories, or for the sections' stories too.

## SlothLlama 2.8.0 — 2026-12-18

**Stories across languages (part 3 of the news portal)**

- **The same story, whatever the language**: the newest paper's stories are joined by meaning on
  the tablet, so the same event told in German, French or Chinese becomes one story. Its other
  tellings appear among its sources as "joined by meaning 0.86 · Lagarde", the coverage line counts
  them, and they leave their own sections.
- **The meaning model**: EmbeddingGemma (334 MB), the same as search by meaning. The Express's
  settings fetch it through the Lobster from Hugging Face and import it here, checked by its
  SHA-256; it runs offline on the CPU, and a reply being written comes first. A model the Lobster
  brings for the Models page goes to search by meaning too when it's an embedding model.
- **How strict**: "Clearly the same", "Usual" or "Loosely the same". Near the line, two stories
  must also share a name (Lagarde, 2027), so two stories on one topic don't become one.
- **Also look for top stories in**: up to four other languages' Google News editions. What comes
  back joins only when the model agrees.
- The paper itself never changes: the joins are kept beside it and laid over it when shown, so a
  new setting joins it again. A line under the masthead says while it's being done.

## SlothLobster 1.27.0 — 2026-12-18

**Stories across languages (part 3 of the news portal)**

- **Looked for abroad**: each top story is searched for by its names (capitalised words, acronyms,
  numbers) in the other languages' Google News editions you chose in SlothLlama (up to four), and
  up to twelve results from new outlets are sent as candidates. SlothLlama confirms them by meaning
  or leaves them out; nothing else in the paper changes.

## SlothLlama 2.7.0 — 2026-12-18

**Coverage (part 2 of the news portal)**

- **Every outlet's article**: a story several outlets told now brings each outlet's own article,
  not just its name, so you can read the story as each of them told it.
- **How widely it was carried**: under such a story, "23 outlets · 9 countries · 4 languages"
  (countries and languages from your outlet table; an outlet it doesn't know counts as an outlet
  only). The outlet count moved there from the small print.
- **The story's page**, from that line: the headline, the coverage with a bar by country and the
  countries named, and every source in order, each with **Read it here** (its clean copy,
  offline, when it came with the paper), **Save for later** (fetched by the Lobster when it came
  without) and **Open the page**, and what can be read ("read in full · 4 min", "page only: a
  paywall", "headline and link"). Upright one column; sideways on a wide screen, the story on the
  left and its sources on the right.
- An article opens in the Reader, goes to Later and opens its page just as a story does, and
  "Read it clean in SlothLlama" from the Lobster's tab finds it too. Articles aren't counted as the
  paper's stories.
- Needs SlothLobster 1.26 for the articles; papers from an older Lobster show as before.

## SlothLobster 1.26.0 — 2026-12-18

**Coverage (part 2 of the news portal)**

- **Every outlet's article**: when a section tells one story from several outlets, it keeps
  each outlet's own article (up to 8), and the top stories keep them all (up to 24).
- **Searched for coverage**: each top story is searched for in Google News by four of its own
  words (names and the longest words not common today), two days back, and every outlet that told
  the same story adds its article. Outlets you've left out stay out.
- **More read clean**: with the time left after the paper's stories, up to three more articles of
  each top story are read clean (their own pages, without pictures), so they open on the tablet
  offline. Up to 66 pages a paper, within the same eight minutes.

## SlothLlama 2.6.0 — 2026-12-17

**The Sloth Express as data (part 1 of the news portal)**

Sources, outlets and the paper's rules are now settings, so adding a feed or changing what a
section reads never needs a new build.

- **Sources & packs** (Express settings): add a feed to a section, and ask the Lobster to
  **test it first** (what it is, how many stories, the newest, whether they open clean here).
  Switch whole packs on and off. **Import a pack** from an OPML file (what other news readers
  export), Kagi News's community list (`kite_feeds.json`, MIT licence, credited) or a pack saved
  here, then choose which of your sections each of its categories feeds; only those feeds are
  kept. A pack saves as a file. Each section reads up to 16 pack feeds besides its own sources,
  240 in all; the page says what the Lobster will read, and what's over.
- **Outlets**: the outlet table. Where each outlet is from and its language (built in for about
  75 well-known outlets, yours to change, never a rating), whether its stories are read in full
  when free or kept as **headlines only**, what a tap opens, whether it's left out, and your note.
  The outlets in the paper on the page come first.
- **A general top seven**: the top stories come from every section, seven by default (up to
  eight), and you set how many outlets a top story needs (two or more). Settings from before move
  from three to seven once, unless you'd chosen another number.
- **Markets strip**: choose SlothDesk's series and their order (up to six), or hide it.
- **Keeping**: papers, and the clean copies in them, for 7, 14, 30 or 90 days; what you save for
  later stays on Later. The Express's settings save as one file and open from one (checked and
  kept within bounds, then sent like any change).
- Settings from another device in step are kept within the same bounds as a settings file.
- Pack feeds and the larger plan need SlothLobster 1.25; an older Lobster gets the plan as before.

## SlothLobster 1.25.0 — 2026-12-17

**The Sloth Express as data (part 1 of the news portal)**

- **Pack feeds**: SlothLlama's plan can carry feeds from your source packs, each for a section
  by name. They're read after the section's own links (16 a section, 240 in all) and judged by
  its rules like any other. A section with only pack feeds is kept.
- **Read four at a time**: every link of a paper is read a few at once before the sections are
  made, so more feeds don't make a later paper.
- **Headlines only**: outlets your outlet table names are never read clean; they stay a
  headline and a link, saying why.
- **Top stories**: up to eight, and as many outlets as you ask for each.
- **Test a feed**: a `feed-test` order reads one link now and says what it is, how many stories
  it has, the newest, and whether its first story reads clean. Nothing is kept, and it isn't on
  the shelf or a notice.
- A plan may now be 64,000 characters, for the pack feeds.

## SlothLlama 2.5.0 — 2026-12-11

**One look with the SlothLobster (part 3 of 3)**

- **New chat on Home is the writing box**: "Ask anything" waiting in a raised box with the white
  + at its corner, as the chat's own box, instead of a big moss card. A tap anywhere on it
  starts the chat.
- **The order box on the Lobster page** is the writing box too: your words first, then the kind
  of order, its options, and Send.
- **Section names in plain words everywhere**: Settings, SlothBooks and the shelves, Library,
  Wiki, the reader's Contents and Sources, Personas, flashcards, the calculator, the chat's
  "Try asking" and "Suggested", the Atlas, the edition editor, core words and all of SlothDesk
  ("Your ideas", "The rule", "Recent positions"…). The edition's own newspaper headings keep
  their capitals; tags such as a language's code stay as they are.

## SlothLobster 1.24.0 — 2026-12-11

**One look with SlothLlama (part 3 of 3)**

- **Orders' form is the writing box**, the same piece as the Deck's: your words first, then
  what this kind of order can do (repeat, dig deeper, papers' options) and its hint, then
  Paste, the kind chip and the white Send.
- **Sleep, on the player**, is one segmented choice (Off · 15 · 30 · 60 · 90) in a quiet card,
  beside the alarm's; the length you picked stays lit while it runs.
- **The Log** has no lines between entries, and its text sits closer.

## SlothLobster 1.23.2 — 2026-12-11

**The full width on a phone on its side**

- On a phone held sideways the rail and the page sat about 35 dp in from the left, leaving a
  black strip SlothLlama doesn't have. The Lobster kept clear of the whole "safe drawing" area,
  which includes the camera's cutout at the side; SlothLlama keeps clear of the system bars only.
  The Lobster now does the same (with the keyboard, and the cutout's top for full screen held
  upright), so both apps start their rail at the same place.

## SlothLlama 2.4.1 — 2026-12-11

**Touch-ups to the new look**

- **Counts show whole**: the 5 on Learn and the 24 on Know were cut by the pill behind each
  place's icon, which clipped everything to its rounded shape, the badge's corner included. The
  pill now only paints behind the icon, in the rail and the bar on a phone.
- **The line under the hello** ("Nothing new from the Lobster · weekly backup off") sits close
  when it wraps, rather than 24 sp apart, and its dot lines up with the first line instead of
  floating between the two.

## SlothLobster 1.23.1 — 2026-12-11

**Touch-ups to the new look**

- **The Deck breathes on a phone**: its parts spread over a tall screen, but on a phone the
  page is taller than the screen and they ran edge to edge (the order box against the status
  line, "Today" and "Now" squeezed between blocks). They now stay at least 20 dp apart.
- **The status line**: the dot lines up with "Awake", the details sit close under it, and Pause
  stays centred beside them.
- The note under "Now" and the pills behind the tabs got the same care as SlothLlama's: closer
  lines, nothing clipped.

## SlothLlama 2.4.0 — 2026-12-11

**One look with the SlothLobster (part 2 of 3)**

- **Search opens as a sheet** over the page you're on, on the tablet and a phone on its side, as
  in Claude: the app dims behind it, a tap outside or Back closes it, and you're left where you
  were. Upright on a phone it's still a page.
- **The gear's menu**: the gear at the rail's foot opens Settings, the look (OLED black, White,
  match the tablet), Compact rail, Models and Personas, without a trip through Settings.
- **Section names in plain words**, quiet grey ("Today", "Pinned"), instead of small spaced
  capitals, on Home, in Settings, the chat list, SlothDesk and the rule editor.
- **The chat list**: the open chat is a filled grey block rather than moss, and New chat is
  white, the main action, as Send is.

## SlothLobster 1.23.0 — 2026-12-11

**One look with SlothLlama (part 2 of 3)**

- **Search everything**: the rail's new search (on a phone, the Deck's) opens a sheet over the
  page that finds what the Lobster brought back, your orders, your watches and your stations.
  Every word counts, in any order, and accents don't matter ("zurich" finds Zürich). With
  nothing typed it shows the latest catches and orders. A tap opens the thing where it lives (a
  station starts playing).
- **The gear's menu**: Settings, the look, Compact rail, and Pause or Resume, in place.
- **The Deck's order box** is the same piece as SlothLlama's chat box: the words on top, then a
  row with Paste, the kind of order (a chip that opens the five, each with what it does) and
  Send.
- **Quiet lists**: no lines between the rows on the Deck, and on Orders no card around each
  order; the one shown beside the list is a filled block instead of a coral outline.
- **Section names in plain words**, quiet grey, instead of spaced capitals.

## SlothLlama 2.3.1 — 2026-12-11

**Build fix: the first release with the shared look**

- 2.3.0 didn't build, so it was never released. The new rounded sheet beside the rail clips the
  page to its corners, and the code that does it was missing one import (`clip`). The check that
  should have caught it took `import …draw.clipToBounds` for `import …draw.clip`, because one
  begins with the other. Nothing else changes: everything under 2.3.0 arrives with this release.

## SlothLlama 2.3.0 — 2026-12-11

**One look with the SlothLobster (part 1 of 3)**

- **The page sits in a rounded sheet** beside the rail, set off by a gap instead of the line
  that used to run down the rail's edge. Every page shows in it as it was; only the background
  is the sheet's.
- **The rail**: the place you're on has a soft moss pill behind its icon, where it had a mark at
  the rail's edge. A white **+** at the top starts a new chat, with **Search** under it, and
  **Settings** is a round button at the foot. Your fifth place stays with the others.
- **Compact rail** (Settings → Look): the icons without their names, for a narrower rail.
- **The bar on a phone** has the same pills, and no line above it.
- **Send in white**: the chat box's Send and Stop, and Send on the Lobster page, are white on
  OLED black (black on White). Moss stays for where you are, counts and what's on.
- **Greys shared with the SlothLobster** and neutral rather than green; cards and boxes sit a
  step lighter so they read on the sheet. All text is still 4.5:1 or better in both themes
  (White's amber warning is a shade deeper to stay there).

## SlothLobster 1.22.0 — 2026-12-11

**One look with SlothLlama (part 1 of 3)**

- **The page sits in a rounded sheet** beside the rail, with a gap instead of the line. On wide
  screens the Deck, Orders and Listen show two sheets side by side.
- **The rail**: the tab you're on has a soft coral pill instead of the mark at the rail's edge;
  a white **+** at the top opens the Deck with the cursor in the order box; **Settings** is a
  round button at the foot.
- **Compact rail** (Settings → Look): the icons without their names.
- **The bar on a phone** has the same pills, and no line above it.
- **Send in white**: the order box's Send, the main buttons (Send now, Pair…) and the radio's
  play button are white on OLED black, black on White. Coral stays for where you are, new
  things and progress.
- **Greys shared with SlothLlama** (one file, the same in both apps; the build flags it if the
  two drift apart). All text is still 4.5:1 or better in both themes.

## SlothLobster 1.21.2 — 2026-12-10

**Cleaner "On air"**

- iHeartMedia stations (94.5 The Buzz, for one) put tracking fields into their "now playing"
  text, so the player showed `Chevelle - text="Send The Pain Below" song_spot="M" MediaBaseId=…`.
  It now shows **Chevelle - Send The Pain Below**: the artist is the part before the fields,
  the title is the `text` (or `title`) field, and the rest is dropped. Their "Spot Block End"
  marker after adverts is hidden. Ordinary titles, even with a quoted word in them, are
  unchanged.

## SlothLobster 1.21.1 — 2026-12-10

**Build fix: the first release with Listen**

- 1.21.0 didn't build, so it was never released. In the code that sets the radio alarm again
  after a restart, the full name `app.slothlobster.radio.RadioAlarm` was written inside a
  function that also has a variable called `app` (the app's context). Kotlin read `app.` as that
  variable rather than the start of the package name, and stopped with "Unresolved reference
  'slothlobster'". The class is now imported and called by its short name. Nothing else
  changes: everything listed under 1.21.0 arrives with this release.

## SlothLobster 1.21.0 — 2026-12-10

**Listen: live radio**

- A new **Listen** tab plays radio from Radio Browser, the free, community-kept directory that
  RadioDroid and Transistor use too. Search by name, or tap a language (Mandarin, Cantonese,
  Japanese, German, French, Spanish, Italian, English) or a kind (news, talk, jazz, classical).
  Only stations that stream over HTTPS are offered; the list says how many it left out. The
  servers come from Radio Browser's own list, are tried in turn, and are told who's asking, as
  the project asks.
- **Favourites** with a star, in your order (a long press moves one or takes it out). A station
  can also be added by its https:// link, or a .pls or .m3u playlist that names one.
- It **plays on with the screen off**, with a notification and lock-screen controls; headphone
  and Bluetooth buttons work, and ⏮ ⏭ move through your favourites. What's on air comes from the
  stream. A dropped stream is tried again after 2, 4, 8, 15, 30 and then 60 seconds (ten tries);
  one that can't be read or decoded says why. Unplugging headphones pauses it.
- **Sleep** for 15, 30, 60 or 90 minutes, fading out over the last ten seconds.
- **Wake me with the radio**: a time and days, and a favourite that plays on the alarm volume,
  rising over a minute. Android shows it as your next alarm. If the station can't play, a
  notification rings instead, with a button to try again. It's set again after a restart or a
  change of time zone.
- A strip at the bottom of every tab shows what's playing, to pause or open the player.
- Safety: Media3 1.5.1 plays the streams through the Lobster's own connection (public addresses
  only, never unencrypted). The radio's service isn't exported; Android's media controls may
  only press its buttons, and it plays only stations picked in the Lobster, never an address it's
  sent. Logos aren't fetched. Radio Browser learns which station you play unless you switch that
  off in Settings → Listen. One new permission: the media-playback foreground service.
  Tests: RadioTests.

## SlothLlama 2.2.0 — 2026-12-04

**Papers from the Lobster**

- Papers → **Add → Find with the Lobster…** sends a Papers order (SlothLobster 1.20): a topic, a
  paper's title, a DOI or an arXiv link, with where to look (OpenAlex, arXiv or both), how many
  and since when. A line says what the Lobster will bring before you send. The same Papers kind
  is in the Lobster page's order box, with tips and examples.
- Each free paper arrives in Papers as the Lobster finds it, its card already filled in: title,
  authors, year, the abstract as its About line, and citations, journal and DOI as its Notes
  (a fetched PDF used to get only its file name for a title). A paper already in Papers with its
  file isn't added twice, and the order shows as done only when its summary arrives.
- OpenAlex needs your free key, kept in the Lobster only (Settings → Papers); arXiv needs none.
  SlothLlama still has no internet permission.
- The Lobster page's tips now cover Model orders too, so every kind in the order box has one.
  Tests: PaperOrdersUnitTests.

## SlothLobster 1.20.0 — 2026-12-04

**Papers**

- A new order, **Papers**: free research papers for SlothBooks. Give a topic, a paper's title, a
  DOI or an arXiv link, then choose where to look, how many (1, 5, 10 or 20) and since when (any
  year, or the last 5, 10 or 20). A line under the options says what the order will bring before
  you send it. It's in the Deck's order box and on Orders (where it can repeat), and a shared
  arXiv or DOI link becomes one.
- **OpenAlex** covers every field and ranks by citations; it needs your own free key, added in
  the new **Settings → Papers** and kept like the Tiingo key: sealed by the Keystore, sent only to
  api.openalex.org in a header, never in the Log or the mailbox. **arXiv** has preprints in
  economics, physics, maths, CS, statistics and quantitative finance, needs no key, and is asked
  three seconds apart as it requests. Both take turns, and a paper found in both comes once.
  Without a key, "Both" runs arXiv alone and says so.
- Each paper's free PDF comes back as soon as it's found, with its title, authors, year,
  citations and abstract for SlothBooks, so Papers fills in as the order runs. The job page lists
  every paper tried, and one with no free copy is marked, not hidden: the summary that ends the
  order gives its abstract and link. **Send what's done now** stops early.
- Only the PDF links OpenAlex or arXiv give are fetched, over HTTPS to public sites, at most 12 MB
  a paper and 150 MB an order, and a file is kept only if it really starts as a PDF. The Lobster
  remembers what it has brought, so a weekly order brings only new papers.
- A key typed into the Tiingo or OpenAlex box now stays in memory only, out of the state Android
  saves for the app. Tests: PapersTests.

## SlothLlama 2.1.1 — 2026-12-04

**2.1 build fix**

- 2.1.0 did not build: the release compile stopped at the highlights list. The new Ask helper for
  highlights was placed between the passage card and the line that lets it use a wrapping row of
  buttons, so the card lost that permission. The line is back on the card. Nothing else changed,
  and every other screen touched in 2.1 was checked for the same slip.

## SlothLlama 2.1.0 — 2026-12-04

**One Ask, and papers a tap away**

- Asking was a different button on every screen, each wired to one persona: "Ask the Trader" on
  the Reader (a main button even for a novel), the Desk, Trading and the briefing; "Ask the
  Librarian" in Books, Highlights and the PDF viewer; "Ask the maths tutor" in the calculator,
  graphs and Econometrics; "Talk about it with…" on the Atlas. Now each is one **Ask** button, and
  the same sheet everywhere asks **who answers**. The screen's suggestion comes first (the Trader
  on the Desk, the Librarian on books, the country's tutor on the Atlas, the maths tutor on the
  calculator), the person you picked on that kind of screen last time is selected, and More lists
  everyone, your own personas too. Ready-made asks send at once; a typed question is sent too,
  with no second tap in the chat.
- On reading screens the answer stays with the text: in the PDF viewer, the Reader (the whole
  text, or a paragraph you press and hold), a highlight, a note, an Express story and a Wikipedia
  link's preview, the answer appears in the sheet, and **Continue in a chat** carries it on. On a
  very wide screen the pane beside the Reader is the same Ask. Elsewhere (the Desk, Trading, the
  Atlas, the calculator) a chat opens with the question sent, since those conversations run long.
- Ask in the PDF viewer sent the Librarian the paper's catalogue card, not the paper, so answers
  about what it says came from the model's memory. Now it sends the paper. A chat attachment holds
  about 2,600 tokens, so a 40-page paper used to arrive as its first pages: a long text now sends
  its opening and the paragraphs that share the most of the question's rarer words, each with its
  section, in order; "five points" gets the opening, the conclusion and each section's start.
- Papers open with one tap, at the page you left; the round i opens the card, which now starts
  with **Read** and **Ask**. **Continue reading** heads Papers with your last three. The page
  number in the viewer's bar is a button: a slider and a number take you to any page. The Library
  opens on the tab you were on.
- **Add** in Papers takes many PDFs at once, or a whole folder: every PDF at its top is kept, on
  a shelf named after the folder, and a file already kept is skipped.
- Changed after review: no hidden press-and-hold on Ask (it can't be found, or reached by a screen
  reader); lessons (photo reading, core words, the teacher on Home) keep their own tutor buttons;
  zoom waits for the next PDF engine.
- Nothing new goes online; places in PDFs and who you asked are kept in app preferences.

## SlothLlama 2.0.0 — 2026-12-04

**Wikipedia that answers**

- Asking the llama about the world through Wikipedia brought the wrong articles. A question was
  cut to its key words and those were matched against the start of titles, so "the kind of
  government in Venezuela" found *Venezuela Avenue*, never *Venezuela*; and only an article's
  paragraphs were read, never its infobox, where most facts (and almost all of a "mini" file)
  are. "Look up …" without "in Wikipedia" didn't reach it at all, and the llama, offered only a
  Chinese dictionary for looking things up, looked "Venezuela government type" up there.
- Now it works the way the projects that do this well do. The names in a question are tried as
  exact article titles first, as Wikipedia writes them ("united states" is *United States*,
  "gulf of mexico" *Gulf of Mexico*; in Chinese, 委内瑞拉 in 委内瑞拉的政府是什么), like ReAct's
  Search[entity] and the openZIM MCP server's "direct path first". Kiwix's full-text search adds
  the articles the words point to. Each candidate is ranked by how much of the question its
  infobox labels, headings and opening cover, so *Venezuela*, with a Government row, beats the
  article *Government*; lists of meanings ("Mercury may refer to") are skipped.
- What the llama reads leads with the infobox facts that answer ("Government: Federal
  presidential republic"), as WikiChat and SPAGHETTI read infoboxes and tables, then the
  article's opening, then the paragraphs about the rest of the question with their section
  ("(Politics and government) The president is elected …"), like ReAct's Lookup. An article the
  question named goes before your own documents' passages, with more room (about 600 tokens).
- The llama has a **wikipedia** lookup of its own while it answers, when a Wikipedia file is on:
  the article and what to find in it, in one call, as small models manage best. When there's no
  such article it gets the titles that start alike, to try again. A word it sends the Chinese
  dictionary that isn't Chinese goes to Wikipedia instead, and the dictionary is now described
  to it as Chinese only.
- "Look up …", "search for …", "what does Wikipedia say about …" and "… according to Wikipedia"
  send the question to the library and Wikipedia. Chinese words still go to the dictionary, and
  "look up my notes" to your notes.
- Nothing new is stored and nothing goes online: everything is read from the file on the tablet.

## SlothLlama 1.99.1 — 2026-12-04

**1.98–1.99 build fix**

- 1.99 didn't compile, for three reasons. Highlighting a passage and keeping it in Notes each
  ask where the text came from, in a list that must name every kind of text, and Wikipedia
  wasn't in either: a Wikipedia passage is now highlighted as "Wikipedia" and kept in Notes
  like a web page, with its address on Wikipedia. The width deciding whether an article's
  contents sit beside it was read inside a column, which can't see the page's size: it is now
  read with the page's other widths.

## SlothLlama 1.99.0 — 2026-12-04

**Wikipedia, to read**

- Wikipedia was only searched for the llama's answers. Now a Wikipedia file in the Library opens
  **Wikipedia**: titles as you type (all your files at once, or one), **Inside articles** for any
  words with Kiwix's snippets (the words are found in the article when it opens), what you read
  lately, and a random article. Sideways, the search stays beside the article.
- An article reads in the reader, with its text size, white page, find, read aloud and Ask:
  the infobox's facts first (**At a glance**), then the article; references, navigation boxes,
  edit links and pictures are left out. Its **contents** are a list (beside it on a wide page).
- A link shows a **preview** first, as Wikipedia's app does: its opening, with Open it, Ask
  about it and Save for later, so you keep your place; Back goes through the articles you
  followed. A link out of Wikipedia goes to the Lobster as before.
- **Save for later** keeps the article's text on the Later shelf, under its address on Wikipedia.
  The same title in your other files shows as **Also in Español**.
- Ways in: **Wikipedia** chips on an Atlas country (the country, its capital, a subdivision you
  picked); **Caracas on Wikipedia** in an Express story's menu; **Look up in Wikipedia** in any
  app's text-selection menu, as dictionary apps do (the article of that name, else where the
  words are mentioned); and a chat's library sources, which open the article (or document) the
  passage came from.
- Articles are read as data with Jsoup, never run; links inside the file are `wiki:` links,
  resolved as paths inside it, and nothing else (scripts, mail, data) becomes a link. No
  internet permission was added. Tests: WikiHtmlUnitTests.

## SlothLlama 1.98.0 — 2026-12-04

**SlothLlama's own Wikipedia folder**

- Why a Wikipedia file from Downloads wouldn't open: Kiwix doesn't read through the handle
  Android gives SlothLlama for a picked file, it reopens the file by a path (/dev/fd/…), and
  Android refuses that outside the app's own folders. 1.97.1's message showed it ("Permission
  denied"); moving the file into Android/media/app.localmind.assistant/Wikipedia fixed it.
- That folder is now SlothLlama's Wikipedia folder. The Library's Wikipedia button shows it, with
  Look again, a Termux command to copy (it moves every .zim from Downloads there) and Pick a
  file. Files in it are opened by their path and join the library as you open it; a file taken
  out of it leaves; one you remove stays out until you pick it again. A file you picked from the
  folder earlier is switched to it, so it isn't added twice.
- A file picked from anywhere else says to move it to the folder, in place of Kiwix's raw error.
- Updates leave the folder alone; uninstalling SlothLlama deletes it, and the card says so.
  Tests: WikiPathsUnitTests.

## SlothLlama 1.97.1 — 2026-12-04

**A Wikipedia file that won't open says why**

- Adding a Kiwix .zim file that wouldn't open always said "That isn't a Kiwix .zim file, or it is
  damaged", whatever the cause, and a complete 14.4 GB English Wikipedia did just that. Now the
  start of the file is read first: a download that stopped part-way says how much arrived of how
  much (the header records the full length), a file that isn't a ZIM or is a newer format says
  so, and a file the picker hands over as a stream says to pick it from Downloads. Anything
  else shows Kiwix's own reason. Tests: ZimHeaderUnitTests.

## SlothLlama 1.97.0 — 2026-12-04

**Sections that send to Later, leave things out, and follow a story**

- **Its stories go to**, on a section's page: the paper, the paper and Later, or Later only. The
  device whose own Lobster made the paper puts them on Later as it comes: read clean, at once;
  not read yet, fetched by the Lobster, four a paper at most; a page it couldn't read, or a
  Google News link, stays in the paper. A link already on Later, even archived, isn't added
  again, and Later reaches your other devices with devices in step.
- A story on your Later shelf shows a filled bookmark in the paper, whichever device saved it.
- A Later-only section is one line in the paper, how many are on the shelf, with its stories a
  tap away. With SlothLobster 1.19 its stories stay its own instead of going up to the top
  stories, and a section going to both sends the ones that went up to Later too.
- **Not for Markets…** in a story's long-press menu: pick the headline's words or its outlet to
  leave out, in that section or everywhere. A name beside the section's own word comes as one
  and is picked for you ("Gold Coast" in a gold section), so gold itself never goes. The story
  folds away at once, and the rule reaches whichever Lobster prints.
- **Follow this story**: a section of its own for a week, from the headline's rarer words (those
  the rest of the paper's headlines don't carry), two of them to a headline, in the editions its
  section searched. It folds away when the week is over; the settings say when.
- Your rules are worked out on the tablet the way the Lobster judges stories, so a story a new
  rule leaves out folds away in papers you already have, and its section says how many.
  Tests: StoryRulesUnitTests.

## SlothLobster 1.19.0 — 2026-12-04

**Later-only sections keep their stories**

- A section whose stories go to Later only no longer gives any to the top stories. Before, its
  best stories (the ones two outlets told) were pulled up to the front page and out of the
  section, so they never reached Later.
- A section going to the paper and Later names its stories that went up to the top stories
  (`inTop`), so SlothLlama 1.97 puts those on Later as well. Tests: LaterTests.

## SlothLlama 1.96.0 — 2026-12-04

**One Sloth Express on every device**

- **Printed on**, in the Express's settings (with devices in step): the device whose Lobster
  makes the paper for all of them. Its papers reach your other devices, pictures and all, in a
  sealed file of their own, sent only when there's a new paper; the others show the same paper,
  "from" that device.
- What you've read travels story by story, so reading on the phone and the tablet at once loses
  nothing and marking one unread again takes it back everywhere; the desk's notes travel too.
  Marks for a paper that hasn't arrived yet wait for it.
- The Express's settings (sections, starters, times, the desk, the press) are the same on every
  device; when two differ, the later change wins. They now go to the Lobster on their own a
  little after a change, here or on another device, wherever the Express was set up before.
  The devices that don't print send theirs "quiet", so their Lobsters make no paper of their own.
- A paper that's late from the press says so, with **Make one here** to have this device's
  Lobster make one now.
- **The Sloth Express** is a new switch under What travels in Devices in step. Needs SlothLobster
  1.18 on the device that prints (to carry its papers) and on the others (to stay quiet).
  Tests: OneExpressUnitTests.

## SlothLobster 1.18.0 — 2026-12-04

**One paper for all your devices**

- SlothLlama 1.96 can have one device print the Sloth Express for all your devices in step. That
  device's papers go to the others in a sealed file of their own (`<device>.press.sync`), which
  the Lobster now carries with the snapshots, through Drive or a folder; it still can't open it.
- A plan can be **quiet**: another device prints the paper, so this Lobster keeps the plan but
  makes no edition at its times, sets no alarm for them and makes no daily brief. One asked for
  (Make one here, in SlothLlama) is still made.
- Carrying reads a file only when it changed (by its time and size), not on every pass: the
  press's papers can be megabytes. The count of other devices counts devices, not files.
- Tests: QuietTests, SyncNameTests.

## SlothLlama 1.95.0 — 2026-12-04

**Sections from anything**

- **+ New section** in the Express's settings asks what it's about: a country or a region from
  the Atlas, words, or a starter. Venezuela brings its names, what its people are called
  (Venezuelan, venezolano), Caracas and its biggest cities, in English and the language of the
  news you pick: Spanish from Venezuela's own Google News edition, English, or both. Latin
  America brings its 33 countries. A place name another country has too (Valencia is also in
  Spain) is left out, and the page says so, in case you want it back.
- **Starters** (Precious metals, AI and chips, Formula 1, Europe, Latin America) are settings,
  not part of the app: keep any section as a starter, remove the ones you don't use.
- A section's page shows the words it came to, lets you strike any or add your own (they stay
  when what it's about changes), the news it searches, how many and how fresh, and under
  **Fine-tune** the rest: feeds you trust, narrowing words, never words, lift, how many of its
  words a headline needs, at most so many from one outlet, outlets left out.
- **Try it** asks the Lobster to make the section now and shows what it would keep and leave
  out, and why, before the next paper.
- **In the paper**: a long press says why a story is in its section; each section says what it
  kept, left out and folded in (one story from two outlets is told once); the titles it left out
  are a tap away; a section that came up short says so and offers to look back a week.
- The old Markets and Asia sections become their better-judged versions (Asia as Hong Kong and
  China, from the Atlas), and any other news search becomes the words its section is about.
  The settings then say to send them. Outlets can be left out of the whole paper too.
- What each country's people are called comes from mledoze/countries (Open Database License,
  noted in assets/atlas/NOTICE.txt with the licence beside it); the Spanish words were written
  here. Needs SlothLobster 1.17; an older Lobster makes the sections as before, and the settings
  say so. Tests: SectionsUnitTests.

## SlothLobster 1.17.0 — 2026-12-04

**Sections that stay on topic**

- A section can now say what it's about (SlothLlama 1.95 works it out), and the Lobster judges
  every story by it. It searches **headlines** for a few of the section's words (`intitle:`), in
  the Google News editions the section names (Spanish from Venezuela, English from the US…), then
  checks each story it found against all of the section's words: never words first (headline or
  summary), then a section word in the headline, whole words, accents and case ignored. That is
  why a Markets section full of "gold" stories about colours and medals happened: it searched whole
  articles and nothing checked the stories after. Now "Golden State" isn't gold, and "Gold Coast"
  can be a never word.
- **The same story told once.** Stories from several outlets that tell the same story fold into
  one, with the others named; words common to the day's headlines (a name in every story) don't
  make two stories one. That applies to the top stories too.
- One outlet's share of a section can be capped; outlets can be left out of a section or of the
  whole paper. Each section sends back what it looked at, what it kept, how many it folded in, and
  the titles it left out with why; each story says why it's in.
- **Try it**: an `edition-try` order makes one section now, without reading its stories or
  remembering them, so it can be tuned before the next paper. It isn't kept on the Lobster's shelf.
- The edition's settings may now be up to 16,000 characters (sections that say what they're about
  take room), and a paper may have 12 sections. A plan from before reads as it did.
- Safety: a section's words are only ever matched, never run; each is checked to be plain letters,
  digits and a few marks, and an edition to be plain language and country codes, before it goes
  into a link. Tests: SiftTests.

## SlothLobster 1.16.1 — 2026-12-04

**Why Google said no**

- When Google doesn't allow the Drive folder, Devices in step now says why, with Google's code,
  instead of only "Google didn't allow the Drive folder". Code 10 means Google doesn't know this
  Lobster yet: the one-time Google Cloud setup (an Android client with the package and SHA-1 the
  section shows, the Drive API on, your account as a test user) isn't done or doesn't match.
  Closing Google's screen, no connection, and devices without Google's sign-in each say so too.

## SlothLlama 1.94.2 — 2026-12-04

**1.87–1.94 build, second fix**

- Fixed: the build stopped at Devices in step's "Stop on this device", which removed the saved
  key by reaching into a name the key vault keeps to itself. The vault now has its own clear(),
  which removes the wrapped key (and any pre-1.14 plain copy), and devices in step uses it.

## SlothLlama 1.94.1 — 2026-12-04

**1.87–1.94 build**

- Fixed: the build stopped at the Lobster's mailbox code. A comment there mentioned the files
  `sync/in/*.sync`, and Kotlin reads `/*` inside a comment as the start of another comment, so
  the rest of the file was taken as a comment that never ended. The comment is reworded.
- **A new check** in the design checks stops any comment containing `/*` before it reaches CI's
  compiler, and every file changed in 1.87–1.94 was syntax-checked here.

## SlothLlama 1.94.0 — 2026-12-04

**Write it yourself**

- **Write**, beside Watch in How to write it: draw each stroke with your finger, in order. A
  stroke in the right place and the right way round joins the character in ink; a miss lights up
  where that stroke goes. **Show me** does the same whenever you're stuck.
- When you're done it says how many strokes to look at again; Start again to try once more.
- The check is forgiving on purpose: it looks at the order, the direction and roughly where each
  stroke goes, not at your handwriting. Tests: StrokesUnitTests.

## SlothLlama 1.93.0 — 2026-12-04

**Stroke order**

- **How to write it**, on every word's entry: in the Dictionary, the bubble's Look up and a
  photo's word. Each character is drawn stroke by stroke on a practice grid, the brush following
  the stroke's line, with the stroke count and Replay. Tap a character to switch between them.
- About 9,500 characters, simplified and traditional, from Make Me a Hanzi (built from Arphic's
  free fonts). Its licence, the Arphic Public License, allows bundling it with the app as long as
  the licence text travels with the data and changes are noted; both are done.
- The data is fetched at build time from a pinned version and checked against its fingerprint,
  like the dictionary, so a changed file stops the build. Tests: StrokesUnitTests.
- Word actions now wrap onto a second line when the bubble is narrow.

## SlothLlama 1.92.0 — 2026-12-04

**Practise a scene**

- **Learn → Practice → Practise a scene.** Ordering food, a call with the landlord, a job
  interview, asking the way, the doctor, the market, checking in at a hotel, the bank: in
  Mandarin (Beijing), Cantonese (Hong Kong), Japanese, French, German, Spanish or Italian.
- **The tutor plays the other person**, in short turns at your level, and keeps correcting you,
  so every correction lands in your mistake log.
- **Write "Finish" for a feedback card:** what went well, up to three things to fix with the
  better way to say them, and five useful phrases from the scene.
- The scene's set-up waits in the chat box in plain English: you can read it, change it, and
  nothing is sent until you tap send.

## SlothLlama 1.91.0 — 2026-12-04

**The tutors remember your mistakes**

- **Learn → Practice.** Every correction a tutor makes (its ✏️ line) is kept, with what you wrote,
  why, and when. Before, corrections were gone when the chat ended.
- **Habits, not just mistakes.** The part that changed ("了", "是", "les") tells a repeat. The same
  fix needed twice shows under **Worth a flashcard**, and the Practice tile on Learn lights up.
- **A flashcard in one tap:** the corrected sentence on the front, why on the back, and what you
  wrote as the example. Any single correction can become a card too.
- Kept on the device only. Remove a correction, or Clear all. Tests: TutorUnitTests.

## SlothLlama 1.90.0 — 2026-12-04

**Flashcards, books and the reading list in step**

- **More travels.** Settings → Devices in step now has a switch each for Notes, Flashcards,
  SlothBooks and the Reading list.
- **Flashcards:** a card reviewed on your phone is due at the same time on your tablet; the later
  review wins, so your schedule is always the latest. The same word added on two devices is one
  card.
- **SlothBooks:** your shelf, progress, quotes and verdicts. A book's file and cover, your own
  shelves and the papers the Lobster brought stay on the device they're on.
- **Reading list:** saved pages and how far you got, with the text of pages still to read, so you
  can pick one up on the other device.
- **Less to carry.** When nothing has changed, the sealed file isn't written again, so the Lobster
  doesn't resend it. Sync now always sends.

## SlothLlama 1.89.1 · SlothLobster 1.16.0 — 2026-12-04

**The Lobster carries your devices in step**

- **Lobster → Settings → Devices in step.** Carry through Google Drive (a hidden folder in your
  Drive that only the Lobster can see) or through a folder another app keeps in step, such as
  Syncthing, for a device without Google's services.
- **It moves what it can't read.** SlothLlama seals the files with a key the Lobster never gets.
  The Lobster takes this device's file to the route and brings the others' back, a few minutes
  apart at most, sooner when there's a change to send.
- **Drive needs a one-time setup** in Google Cloud, since the Lobster isn't on the Play Store: the
  section shows the package name and signing fingerprint to copy in. The steps are in the
  Lobster's README. Only Drive's app folder is asked for, never the rest of your Drive.
- **SlothLlama 1.89.1:** if your mailbox folder is already shared between devices with Syncthing,
  the other devices' notes come straight from it, with no carrying.

## SlothLlama 1.89.0 — 2026-12-04

**Devices in step: your notes on every device**

- **Settings → Devices in step.** Start on your first device; on the others, **Join with a code**
  by pointing the camera at the QR code the first one shows (or typing it). From then on your
  notes are the same on your phone and tablets.
- **Sealed before it leaves.** Each device seals its notes before the Lobster carries them to a
  private folder in your Google Drive, so Google keeps only scrambled files. The key moves only
  screen to camera and never goes through the Lobster or Drive. The code shows only when you ask,
  and screenshots are blocked while it's on screen.
- **Nothing is lost.** Edited on two devices at once? The later edit wins and the other is kept as
  a copy. A note deleted on one device is deleted on the others, unless it was edited there
  afterwards. An old file put back can't roll a device back.
- **Syncs on its own** as SlothLlama opens and shortly after you change a note, or with Sync now.
  The page lists your devices and when each was last seen. Stop on this device forgets the key
  and leaves your notes as they are.
- Needs SlothLobster 1.16, which carries the files. Tests: SyncUnitTests.

## SlothLlama 1.88.0 — 2026-12-04

**Voice memos to notes**

- **Record for up to ten minutes.** The mic in the bubble's Note tab (and the selection note) now
  records a voice memo: a clock, the loudness, Cancel, and **Stop and write it down**. The words
  go into the note's box, where you can tidy them and Save. Before, dictation stopped at a minute.
- **Long recordings are written down in pieces.** The voice models read about half a minute at a
  time, so a memo is cut at its pauses and the pieces joined back (no stray spaces in Chinese).
  You see which part it's on.
- **Write down an audio file** (Notes ⋯): pick a recording from another app, a lesson, a voice
  message (m4a, mp3, ogg, wav and more). Its words become a new note named after the file, opened
  so you can tidy it. Up to the first ten minutes; Cancel stops it.
- **Nothing is kept.** The recording lives in memory until it's written down; a picked file is
  read once and never copied. Everything happens on the device.

## SlothLlama 1.87.0 — 2026-12-04

**A picture from the bubble**

- **A Photo tab in every bubble.** The camera opens inside the bubble, so the app you're reading
  stays where it is. Fit the words inside the corners, tap the shutter, and they're read on the
  device. Tap a word on the picture to look it up, then **Add to note**, or add a flashcard.
  **Keep as a note** saves the lines as a quote with "A photo" as the source. Copy is there too.
- **Screenshots work too.** The picture button opens Android's photo picker, which shows recent
  screenshots first; that needs no permission.
- **The camera is now SlothLlama's own**, in the bubble and in Read a photo. Starting another
  app's screen from a bubble isn't reliable on Android 16 (it cancelled even SlothLlama's own in
  1.85.2), so the bubble couldn't count on the camera app. SlothLlama asks to use the camera the
  first time you open it. The picture goes straight to the text reader in memory and is never
  saved, and the camera stops whenever its view isn't on screen.
- **Light**, on cameras that have one, for menus in a dim restaurant.
- The bubble's tabs now show the icon above the name, so five fit a phone.

## SlothLlama 1.86.0 — 2026-12-03

**Search everything**

- **One search for the whole app.** Search on the rail now looks through your notes, chats,
  SlothBooks (titles, authors, the quotes you kept), Library documents, dictionary words,
  flashcards and Atlas places, all at once. Case and accents don't matter ("cafe" finds "Café").
- **A few of each, or all of one.** Results come in groups with a line from where each match is.
  Tap a chip (Notes 12, Chats 3…) to see one kind in full; notes, words and places can open on
  their own page with the same words.
- **Opens where it lives.** A note opens in its editor, a chat at its messages, a book on its
  shelf, a document in the Reader, a word in the Dictionary, a place on the map. Back returns to
  your results.
- **Recent searches**, kept on the tablet only, with Clear. The chat list keeps its own search.
- **Safer builds.** A new check stops regular expressions that Android rejects (the kind that
  crashed pasting a song in 1.85.3) before they reach the tablet. Tests: SearchUnitTests.

## SlothLlama 1.85.3 — 2026-12-03

**Pasting a song no longer crashes**

- Fixed: pasting a song in Music crashed SlothLlama (found in the same crash report). One pattern
  that reads ChordPro lines like `{title: …}` was written in a way the computer accepts but
  Android doesn't. It's now written the way both accept. No other pattern in the app has the same
  problem.

## SlothLlama 1.85.2 — 2026-12-03

**The bubble's expand button opens SlothLlama again**

- Fixed: the expand button (two arrows) in a bubble crashed SlothLlama on Android 16, since 1.76.
  The crash report showed why: Android cancelled the app's start because it came from inside the
  bubble's own window, and the app didn't catch that. The bubble now asks Android to open
  SlothLlama on the app's behalf instead, with a second way in if that's refused, and it can no
  longer crash the app. Opening a note from the bubble or the selection note goes the same way.

## SlothLlama 1.85.1 — 2026-12-03

**1.85.0 builds**

- Fixed: 1.85.0 didn't build. SlothBooks' page already had a `reading` (the book open in the
  in-app reader), and the new "what your notes go with" took the same name. It's now
  `noteSource`. No change to what you see.

## SlothLlama 1.85.0 — 2026-12-03

**Notes go with your books, and out as Markdown**

- **Your notes on the book's page.** In SlothBooks, a book's page now shows the notes you've
  written from it, under the quotes you kept. **Open in Notes** shows that book's notebook.
- **Note while reading this.** One tap on a book's page makes it what you're reading, at the page
  you're up to, so notes from the bubble and from selections go with it.
- **Export as Markdown.** On the Notes page, ⋯ → Export as Markdown writes the notebook you're
  looking at (or all your notes) to a file you choose: a heading per book, each note with its
  page and date, the quote as a block quote, your words, and lists as tick boxes. It opens in any
  notes app. Only that file is written; nothing leaves otherwise. Tests: NotesUnitTests.

## SlothLlama 1.84.0 — 2026-12-03

**Look up and Tones in the bubble**

- **Two more tabs.** Every bubble now has Chat, Note, Look up and Tones. Look up is the offline
  Dictionary (characters, pinyin or English; Mandarin or Cantonese), and the word opens right in
  the bubble rather than as a sheet over a small window.
- **A word into your note in one tap.** **Add to note** puts the word, its reading and meaning
  ("饱 bǎo — full; satiated") into the Note tab's box and takes you there.
- **Tones, one tap away.** Tap a syllable in a word's Pinyin and the Tones tab opens on it, that
  tone picked out. Below the tones, move between initials and syllables; tap a character to look
  it up. Same tones and same rules as the Pinyin table (only characters the voice says in the
  tone shown are played).
- **The selection note looks things up too.** After Note in SlothLlama, switch to Look up: a short
  selection (a word or a few characters) is searched straight away.
- The word and tones sheets are now built from the same pieces the bubble uses, so they read the
  same everywhere.

## SlothLlama 1.83.0 — 2026-12-03

**Note in SlothLlama, from any app**

- **Select, then note.** Select a passage in any app and choose **Note in SlothLlama** from the
  menu. A note slides up over the page with your selection as the quote and what you're reading
  as the source; add a thought (typed or spoken) and tap Save. It closes once saved, after a few
  seconds to Undo. Nothing is kept until you tap Save.
- **Nothing lost.** Close it without saving and your words wait in the bubble's Note tab as a
  draft. If a selection replaces a quote you hadn't saved yet, Undo brings that one back.
- **Works without bubbles.** It's its own small window, so it works even with bubbles turned off,
  and your reading app stays right behind it.
- **"I'm reading this."** Share a web page to SlothLlama and choose I'm reading this: notes from
  the bubble and from selections then go with that page and its link.
- "Ask SlothLlama" stays in the menu as before, so SlothLlama now has two lines there: one to ask,
  one to note.

## SlothLlama 1.82.0 — 2026-12-03

**Notes in a bubble, while you read**

- **SlothLlama's own bubble.** On the Notes page, the float button puts a sloth bubble over any
  app. Tap it while you read and it opens on a note, with the box ready to type in.
- **Tabs in every bubble.** Each bubble now has Chat and Note along the top. SlothLlama's opens on
  Note and chats with the general assistant; a tutor's opens on Chat as before, with Note a tap
  away. The chat isn't woken just to write a note.
- **It knows what you're reading.** The Reading line at the top keeps the book (and page) or web
  page until you change it, and every note you save takes it as its source. Pick from what you've
  noted lately, the books marked Reading in SlothBooks, or something new.
- **Quotes without retyping.** Copy a passage in your reading app, then tap **Paste quote**. The
  button only shows while there's text to paste, and the clipboard's words are read only when you
  tap it.
- **Speak it.** The microphone writes down what you say, on the tablet (SenseVoice or Whisper,
  whichever you've imported).
- **Save and keep going.** Save keeps the box open for the next note and offers Undo, which puts
  the words back. What you haven't saved stays as a draft, even if the bubble closes. Below, the
  newest notes from what you're reading; tap one to open it in SlothLlama.
- Fixed: the app's shortcut list could drop the shortcuts tutors' bubbles stand on when it was
  refreshed; it now keeps every bubble's. Tests: BubbleUnitTests, NotesUnitTests.

## SlothLlama 1.81.0 — 2026-12-03

**A Notes page that grows with you**

- **Notebooks.** Notes from the same book sit together, by its title; then Web, Chats, Photos
  and Loose. Tap one to see only those notes. Filters for Pinned, Quotes and Lists, and a search
  that reads quotes and lists too (accents ignored, so "cafe" finds "Café").
- **A real editor.** Tap a note to open it: on the Y700 held sideways it opens beside the list,
  otherwise over it. Set where it's from (a book and page, a web page and its link, anything
  else), keep a quote apart from your own words, and add a checklist (Next on the keyboard starts
  the next item). It saves as you type, and at once when you close it or leave the app; a new
  note that stays empty isn't kept.
- **Pin, share, delete with Undo.** Pinned notes stay at the top. ⋯ shares a note as text, opens
  it in the Reader, or deletes it, with Undo for a few seconds.
- **Put a note to work.** **Ask about this note** and **Make flashcards** open a new chat with the
  note attached, so the tutor reads it as reference rather than as your message; flashcards
  still wait for you to tap before they're kept.
- New note starts in the book you're looking at. A note's link is shown to copy, never opened.
- The design ratchet goes down: text sizes 1,426 → 1,419.

## SlothLlama 1.80.0 — 2026-12-03

**Notes remember where the words came from**

- **Quotes and sources.** A note now keeps your own words apart from the words you're quoting,
  and where those came from: the book and page, the web page and its link, the tutor whose reply
  you saved, or a photo. Saving a passage in the Reader, a photo's text, a shared page or link, a
  catch from the Lobster or a chat reply fills these in for you. Everything that searches notes
  (the assistant's "what did I note about…", the Library's answers, the Reader) reads the whole
  note, quote and all.
- **Your old notes come along.** Notes move from app settings into their own file on the tablet
  the first time 1.80 opens. The Reader's old "“…” — Title" notes and "From a photo" notes become
  quotes with their source; everything else stays exactly as written, at any length.
- **Safer saving.** The notes file is written whole on a background thread, so a crash mid-save
  keeps the last good copy, and an unreadable file is set aside rather than written over. Only
  web (http/https) links are kept with a note.
- **Backups merge instead of replace.** Restoring a backup used to replace all your notes with the
  backup's. Now it adds the backup's notes and, for a note in both, keeps the copy changed last.
  Older backups merge the same way. Tests: NotesUnitTests.

## SlothLlama 1.79.1 — 2026-12-03

**Ourjong leaves Home**

- Ourjong is its own app, so SlothLlama no longer has a tile for it: the Ourjong place, its
  switch in Settings → Home and the little 中 tile mark are gone, and SlothLlama no longer asks
  Android whether Ourjong is installed. If you had it pinned, Home simply leaves it out. Open
  Ourjong from your launcher as before.
- The design ratchet goes down: text sizes 1,427 → 1,426.

## SlothLlama 1.79.0 — 2026-12-03

**One tones sheet, everywhere a syllable shows**

- **Tap a syllable's Pinyin for its tones.** In a word's lookup (a tapped word in a chat or a
  bubble, the Dictionary, the Reader, the Express's corners), each syllable of the Pinyin is
  underlined: a tap opens its tones, with the tone of that word picked out. Compare nǐ with ní,
  nī and nì, hear each, then go back to the word.
- **From the Pinyin table to the dictionary.** In the table's tones sheet, a character opens its
  dictionary entry, to read its meanings or save it as a flashcard (☆).
- One sheet does both (`SyllableSheet`), so the table, the lookups and the bubble show the same
  tones, the same characters and the same rule about which ones play. Opened from a word, its
  characters don't open another lookup. Tests: PinyinUnitTests.

## SlothLlama 1.78.0 — 2026-12-03

**Easier bubbles, and tones you can trust**

- **Float any chat, a new one too.** ⋯ → Float as a bubble is there from the start, before the
  first message. A bubble is now a tutor's rather than one chat's: it opens the chat you floated
  or last had with that tutor in the bubble, or a new chat, and saves it once you send.
- **Float from Learn.** Long press a tutor card for a small menu: Float as a bubble, and the
  five-minute drill where the language has a teacher.
- **New chat inside the bubble.** A button beside Open in SlothLlama starts a fresh chat with the
  same tutor without leaving the bubble. Open in SlothLlama opens whichever chat is on screen.
- Bubbles floated with 1.76 or 1.77 keep working as they were. Deleting or archiving a chat a
  tutor's bubble opens makes that bubble open a new chat instead.
- **The Pinyin table plays only true tones.** A voice reads a lone character in its everyday
  tone, so where the only character for a tone is one usually said another way (啊 for á, ǎ and
  à), playing it sounded like the same tone again. Those rows still show the character and its
  meaning, noted "Read alone, it's said in another tone", but don't play, and Hear all plays only
  the rows that sound as marked. Tests: PinyinUnitTests, BubbleUnitTests.

## SlothLlama 1.77.0 — 2026-12-03

**The Pinyin table**

- **Every Mandarin syllable on one page** (Learn → Pinyin table, or the grid button in the
  Dictionary), about 400 of them, grouped by initial as on a classroom chart: a e o (no initial),
  b, p, m, f… to zh, ch, sh, r, z, c, s. Tabs along the top jump to an initial; each one has a
  line on how it sounds to an English speaker (q is like the ch in cheap, x like sh said with a
  smile, zh with the tongue curled back).
- **Tap a syllable to hear its tones.** A sheet shows each tone marked (mā, má, mǎ, mà, and the
  neutral ma where there is one) with how it moves, an everyday character for it and its meaning.
  Tap a tone to hear it; **Hear all** plays them in turn. Characters follow Settings → Chinese
  (简, 繁 or both).
- **Characters chosen so the voice reads them right.** They come from the offline dictionary,
  the most used first, preferring a character whose everyday reading (from Core words) is that
  tone, so 的 stands for de and not dí, and leaving out surnames and variant forms. A syllable
  with no everyday character in any tone shows dimmed.
- Offline, as ever: the examples are worked out once from the dictionary already in the app,
  and the sound is your tablet's text-to-speech voice. Tests: PinyinUnitTests.

## SlothLlama 1.76.0 — 2026-12-03

**Chats in bubbles, over any app**

- **Float a chat.** ⋯ → **Float as a bubble** puts the open chat in an Android bubble that sits
  over whatever app you're in. Tap it to open the chat in a small window; tap again to tuck it
  away. Each chat gets its own bubble, showing its tutor's badge (粵, 普, Au…), so a tutor can
  stay one tap away while you read or browse.
- **The bubble is the chat, smaller.** The same messages, voice input, read-aloud and tap-to-look-up
  as in the app, with the tutor's name at the top, the model chip, and a button that opens the
  chat full size in SlothLlama. A bubble stays with its one tutor; another tutor is another chat.
- **The model rests until you send.** Opening a bubble doesn't load the model, so the app you're
  in isn't pushed out of memory; the chip says "Resting" until your first message wakes it.
- **One reply at a time.** A bubble and the app share the model, which can't write two replies
  at once or switch models in the middle of one. A second reply, a model switch or an unload now
  waits for the one being written (before, two at once could crash).
- **What Android asks.** Bubbles come through a notification, so the first float asks to allow
  notifications. If Android is set to bubble only chosen chats, the chat waits in your
  notifications for you to tap its bubble button; if bubbles are off, a message offers Android's
  setting. Deleting or archiving a chat takes its bubble away.
- **Private by design.** The bubble's notification and shortcut carry only the tutor's name,
  never the chat's title or anything said; on the lock screen it reads "SlothLlama · A chat". The
  bubble window isn't exported (only its own notification can open it), it checks the chat id it
  was given, and the privacy screen covers it too. Nothing goes online.

## SlothLlama 1.75.0 — 2026-11-29

**Chats, without the clutter; tutors as cards**

- **The chat list is only chats.** At the top, Chats with **New chat**; then the search; then your
  conversations by day (Today, Yesterday, This week, Earlier), each with its persona's badge, who
  it's with and when. The open one is moss-tinted; ⋯ renames, archives or deletes. Archived chats
  and Delete all are at the end of the list. The ten links (Home, Personas, Flashcards and the
  rest) and the second SlothLlama mark are gone: the rail and the bar get you around.
- **A quieter top bar.** No Home button (the rail and the bar have one) and no New chat beside the
  list; ☰ opens the list where it slides over. The model is a chip with its state as a dot; a tap
  opens Models to change it. ⋯ holds New chat, Rename, Archive and Delete for the open chat.
- **An empty chat is about who you're talking to:** the persona's badge, name and line, and a few
  things to try as cards (two across from 520 dp). The date, the hello and Continue/Flashcards are
  Home's, so it all fits above the message box, even on the Y700 held sideways.
- **Chats again opens the list.** Tapping Chats while a chat is open shows the list, the way a
  place's button returns to its first page.
- **Learn's tutors are cards**, four across on the Y700 upright and two on a phone, instead of
  pills stretched across half the page: the badge, the name, when you last wrote. Long press for a
  five-minute drill, as before.
- The Trader's gold is one colour in the theme (`TraderGold`). The design ratchet goes down: text
  sizes 1,452 → 1,427, hex colours 78 → 75.

## SlothLlama 1.74.1 — 2026-11-29

**Fix: the build failed in HomeScreen**

- 1.74.0 read the screen's height (`maxHeight`) from inside a box nested in Home's layout, where
  Compose doesn't allow reaching the outer layout's size. It's now read once at the outer level,
  beside the width checks, and passed down. Nothing else changes.

## SlothLlama 1.74.0 — 2026-11-29

**Four places, and Home as Today**

- **Four places, as SlothLobster has: Home, Chats, Learn and Know.** Weigh's Markets, Sports and
  World moved into Know under **The world**, with your record; Know's page is now Reading, The
  world and Your own (Notes, Projects).
- **Your fifth place.** On a phone the bar's fifth button is yours: Settings to start, or Search,
  the calculator, Notes, Markets or the Lobster (Settings → Home → Getting around). On the rail it
  sits under Know, unless it's Search or Settings, which are always at the rail's foot.
- **Home shows what's waiting, not a copy of the rail.** From the top: the date and a ⋯ menu (Edit
  Home, Settings); the hello; a new chat beside your last three chats (on a phone, a new-chat bar
  over your last two), with All chats; **Today**, only what needs you, from every place, each
  card saying where it's from (cards due, new stories, what's saved to read, a late milestone, the
  Lobster's catch, calls to mark); a word and an idiom for the day; your **favourites**, all of
  them, wrapping rather than scrolling; and what you've **pinned** (the calculator, Notes, the
  Lobster, Ourjong, Projects and the Atlas to start).
- **Editing has its own place.** **Edit** sits beside Favourites and Pinned, and **Edit Home** in the
  ⋯ menu. While editing, a bar at the top stays put with Done; each favourite and pin has arrows to
  move it a step and − to take it off, and **Pin a place** lists everything you can pin. Back ends
  editing. The old Arrange pill, and the tap-to-swap it used, are gone.
- **The empty band above the phone's bar** (an upright phone showed black between Home and the
  bar): Home no longer adds its own padding for the navigation bar, which the app's frame already
  keeps clear.

## SlothLlama 1.73.1 — 2026-11-29

**Fix: the chat's list covered the rail**

- On the Y700 upright, opening a chat put a strip of its conversation list ("9 due", the model's
  name, rows of "…") where the rail should be. The list waits just off the chat's left edge until
  you open it; before 1.73 that edge was the screen's, so it was never seen. With the rail beside
  the chat, it was drawn over the rail. The area the pages sit in now keeps everything inside it.
- Beside the rail, the chat's start page leaves the SlothLlama mark to the rail, as Home does.

## SlothLlama 1.73.0 — 2026-11-29

**Five places, on every screen**

- **Home, Chats, Learn, Know and Weigh are always there.** On the Y700, the Ultra and a phone on
  its side they're a rail down the left, built like SlothLobster's: the SlothLlama mark at the
  top, the five places, and Search and Settings at the foot. On a phone held upright they're a
  bar along the bottom, which steps aside while the keyboard is up. The place you're in is moss,
  with a mark at its edge; counts ride on their place (cards due on Learn, new stories on Know).
  Tap the place you're in to go back to its first page. The camera's preview keeps the whole
  screen.
- **Learn, Know and Weigh have pages of their own**, with everything in them: Learn has the
  tutors (hold one for a five-minute drill) and the word tools, with the practice dots; Know has
  the Library, News, Atlas and Later, then Notes and Projects; Weigh has Markets, Sports and
  World, then the calculator and your record. Back from a tool returns to its page.
- **Home keeps a few of each**, as before, and its bottom bar is gone. What isn't a pillar is
  under **Tools** (the calculator, Notes, Projects, the Lobster, Ourjong), with **Arrange** last;
  while arranging, a line at the top says how, with Done. Personas and Models are under Settings
  (Personas also behind the favourites' "+"). Beside the rail, Home leaves the mark, Search and
  Settings to the rail, as SlothLobster's Deck does, so the sloth's moods show on the phone.

## SlothLlama 1.72.1 — 2026-11-29

**Home: whole titles, honest edges**

- **Chat titles end at a word.** A new chat is named after its first line, up to 60 characters,
  cut at the last whole word ("Help me read this regression output from my thesis chapter…").
  It used to stop at 30 characters mid-word ("Help me read this regression o…"), shorter than
  the two lines Continue and the chat list have room for. Chats named before keep their titles.
- **Rows that scroll fade at the edge** where there's more: Favourites, SlothDesk's and
  SlothBooks' tabs and the switches under them. Before, the last favourite was sliced by the
  page's margin, which looked like a mistake rather than a row to swipe.
- **Learn's tools are as wide as they need** ("Flashcards 9 due" whole, not "Flashcar…"),
  wrapping onto a second line on a phone. The practice dots are labelled "past 7 days".
- **News says what's new on its second line** ("26 new"), like Library and Later, instead of a
  badge over its icon, so the four Know tiles match.
- **Markets says how old its prices are** ("Prices 10 days old", "from yesterday"), not the date
  they're from.
- **Device previews at large text.** CI also draws the benchmark and the shared tab rows at
  Android's large text size (130%), where wrapping shows up first.

## SlothLlama 1.72.0 — 2026-11-29

**Polish: nothing wraps, less empty space**

- **Tabs never break a word.** SlothDesk's and SlothBooks' tabs are one shared row (`SlothTabs`):
  each name on one line, and when they don't all fit (a phone, a large system font) the row
  scrolls sideways. On the S25+ "Calculators" no longer splits over two lines. The quieter
  underline switch inside screens scrolls the same way. The calculator's mode switch, the
  graph's tools and Flashcards' Review/Browse keep their names on one line.
- **Home on the Y700 upright.** The places along the bottom are the phone's labelled bar, pinned
  to the foot of the screen, with as many places as fit (eight on the Y700) and More for the
  rest and Arrange. Before, they sat inside the page as bare icons with the model's name in the
  middle. A tall upright screen spreads the sections further apart and gives Know and Weigh the
  taller tiles, instead of leaving an empty band at the bottom.
- **Home, everywhere.** Continue and New chat are always the same height. Continue's first line
  is just "Continue" (it wrapped on the phone); when you last wrote sits beside who you wrote to.
  Favourites are one line that scrolls sideways with every favourite and its whole name (a
  phone had room for one chip, cut to "Mandarin Pa…"), all the same height. Learn's word tools
  are equal outlined pills, two by two on a phone, four across on a tablet, and the practice
  count reads "3 of 7 days". A tile's line may take two lines when its icon sits above its name.
- **SlothDesk's front.** The path's four steps go two by two on a phone, so "0 testing" is read
  whole. Sections sit closer (24 dp above a label, not 28 to 32, also in the Trader and the
  Lobster). The ready-made rules share the width two to a row, say "Not tested yet" until
  they're tested, and a key under them says what the dots mean. "New idea" is a button lined up
  with the text above it. Sunday's review is one quiet line until there's one to do. Desk cards
  use the system's 16 dp corners.
- The design ratchet's text-size count goes down from 1,471 to 1,462.

## SlothLlama 1.71.1 — 2026-11-29

**Fix: the build failed in ModelsViewModel**

- 1.67 added the expected SHA-256 to `ModelLibrary.import` and `importProjector` as the last
  parameter, after `onProgress`. The Models screen passes its progress as a trailing lambda,
  and Kotlin gives a trailing lambda to the last parameter, so it landed on the SHA-256 and
  the build stopped. The SHA-256 now comes before `onProgress`, so the progress lambda is last
  again, and the Lobster's import names its SHA-256. Nothing else changes.

## SlothLlama 1.71.0 — 2026-11-29

**Models: what you came for first**

- **The models on this tablet come first**, under "On this tablet · N", where they used to sit
  seventh, under six cards (runtime, GPU, benchmark, import, the Lobster's fetch and the two voice
  models): about six screens down on the phone. The top bar names the model that's loaded.
- **Add a model** is one card with a switch: **From a file** (the import as before) or **With
  the Lobster** (the Hugging Face fetch). An import under way stays on screen.
- **Engine and voice** fold into four rows, each with its state on one line (llama.cpp and the
  GPU, the benchmark, voice input for Chinese, Japanese and English, and for the European
  languages); a tap opens the cards in place. Which rows are open is kept across Back.
- Built with the shared parts (section labels, segments, a panel), from the approved mockup.

## SlothLlama 1.70.0 — 2026-11-29

**The design system**

- **Fonts that match on every device.** Roboto, Noto Serif (regular, italic, medium) and Roboto
  Mono are bundled (about 2.2 MB, SIL Open Font License, in `docs/fonts`), so the S25+, the Y700
  and the Ultra draw the same letters instead of each maker's system font. Chinese, Japanese and
  emoji still come from the system. Every serif and monospaced text now uses them, and so do the
  fields and labels that set their own style.
- **Seven text styles** (`SlothType`): Display 28, Title 18, Heading 16, Body 15, Small 13,
  Label 11 in capitals, Data 14 in mono, plus serif italic for terms. Material's own text roles
  (dialog titles, menu items, plain text) use the bundled Roboto too.
- **Five corners.** 114 small corners fold into 4, 8, 12 and 16 dp (the 2, 3, 5, 6, 7, 9, 10, 11
  and 14 dp ones); Material's menus, fields and snackbars round at 12, sheets at 28.
- **One green.** Success is the moss now, not a second, bluer green (#34D399).
- **A chart palette** (`SlothChart`: moss, sky, ochre, rose, stone), 4.5:1 or more on black and
  on white. The graph's curves no longer use amber, red or the Lobster's coral; the Series
  forecast and the EWMA line are sky, not amber; correlations outside the band are moss, the rest
  grey; the line being read aloud is marked in sky.
- **Shared parts** (`ui/common/SlothParts`): card, panel, section label, chip, button, link,
  field, stepper, segments, and a quieter underline switch for a second row of choices. Each
  has a 44 dp target and grows with the system's font size instead of clipping. Econometrics and
  the model fetch card use them now (Econometrics' Look, ARIMA and Volatility switch is the new
  underline one, so the two rows of tabs no longer look alike); other screens move over as
  they're touched.
- **A ratchet in CI** (`scripts/check-design.sh`): text sizes typed by hand (1,471), hex colours
  outside the theme (78) and Toasts (1) may only go down.
- The design system is also written up as a SlothLlama design system artifact, for mockups.

## SlothLlama 1.69.0 — 2026-11-29

**Design foundations: the first fixes from the design review**

- **No more purple.** The theme now sets every one of Material's colour roles. Snackbars were a
  pale lavender bar with a purple action on OLED black; they're a raised card in the app's own
  colours with a moss action. Sliders, the one filter chip and the time pickers no longer pick up
  purple tones either.
- **Controls you can see.** A new Control outline (#636A62 on black, 3.8:1; #7E847C on white)
  for chips, outlined buttons, steppers and text fields, where they used the hairline colour at
  1.4:1. The hairline stays for dividers and card edges. The white theme's faint text (#646962)
  and red (#B91C1C) now pass 4.5:1 on input fields.
- **The phone on its side is a phone.** One shared set of rooms (phone, phone on its side,
  tablet, wide, Ultra) replaces each screen's own breakpoints. A window under 480 dp tall is a
  phone on its side, so the S25+ no longer gets a tablet's pinned chat list or two-pane Library,
  Reader, Lobster, SlothDesk, Books, Atlas, World, Sports, Projects, Forecasts, the Express or
  Settings. Back in the Reader now does the same whichever way the phone is held. Econometrics
  and Read a photo use the same rooms (no change to how they look). The graph and calculator keys
  keep their own fit.
- **Back keeps your place.** Each screen remembers its scroll, tabs and what's open while it's in
  the back stack: Ask the tutor from Econometrics, then Back, and you're on the same tab and view.
  A screen that leaves the stack starts fresh next time.
- **The keyboard no longer covers fields.** Every screen but the chat (which already places its
  composer over the keyboard) is kept clear of it: Econometrics' formula, Lobster orders, Notes,
  SlothDesk's ideas and the model-fetch fields.
- **One kind of message.** The 16 Toasts (copied, kept on the desk, read-aloud and voice notes,
  the model fetch…) are now the app's own snackbar, over the keyboard and clear of the composer
  and Home's bar. Only the hand-off from the Lobster, which has no screen of its own, still uses a
  Toast.
- **Bigger targets.** The search clear buttons (chat list, Dictionary, Core words) and the × on a
  kept ARIMA model grow from 18–22 dp to 44 dp; they look the same.
- No layout redesigns yet: those come from the approved mockups, starting with Models.

## SlothLlama 1.68.0 — 2026-11-29

**Time series in Econometrics**

- **A Series tab** (Time series on a tablet): pick a column of numbers and read it in row order
  as it is, as its log, its change or its log return. A series needs every step, so a gap inside
  it is named rather than skipped; up to the last 20,000 values.
- **Look**: the plot; **does it wander?** with the Augmented Dickey–Fuller test (lags by AIC,
  MacKinnon's critical values) and KPSS, each with dots for the 10%, 5% and 1% values it passes,
  and one line reading the two together; **how it follows itself**: the ACF and PACF with the
  ±1.96/√n band, the lags outside it named, and Ljung–Box.
- **ARIMA**: p, d and q with − and +, a mean (or a drift with d = 1), or **Find the best by AICc**
  over every model up to (3, d, 3), the best four listed to tap. Exact maximum likelihood, as R's
  arima: σ², log likelihood, AIC, AICc, the estimates with their standard errors and p-values,
  Ljung–Box and ARCH on the errors, and warnings near a unit root. A 12-step forecast with its 95%
  band, in a sentence too. **Keep for comparison** puts models side by side by AICc; **Copy
  report**, **Copy the forecast** (CSV) and **Ask the maths tutor** (the report goes as data).
- **Volatility**: Engle's ARCH LM test, GARCH(1,1) with normal errors (as Python's arch package)
  and RiskMetrics' EWMA (λ 0.94), drawn together; today's, EWMA's and the long-run volatility, a
  one-step 99% VaR, α + β and the half-life, checks on the scaled errors, and 20 steps ahead.
  Log returns are read in percent first. A series that may wander gets a nudge toward its changes.
- **Two new samples**: R's lh (a hormone every 10 minutes, 48 values) for ARIMA, and 1,500 days
  of simulated returns from a GARCH(1,1), made from a fixed seed, for Volatility.
- **Layouts**: one view at a time on a phone; the controls beside the results on its side; on a
  Y700 held sideways the series, the model and its correlations in three columns (Volatility
  takes the right two); the Ultra shows Look, ARIMA and Volatility at once.
- Checked against R's printed output for lh (acf, pacf, arima, predict), and against
  independent NumPy and SciPy fits that follow statsmodels' adfuller and kpss and the arch
  package's GARCH where R prints too few digits. The Series settings are kept with the workspace and
  checked when they're read back; no database change.
- 9 new tests (TimeSeriesUnitTests, SeriesViewsUnitTests).

## SlothLlama 1.67.0 · SlothLobster 1.15.0 — 2026-11-29

**Models fetched by the Lobster**

- **Fetch a model with the Lobster** on SlothLlama's Models tab: a Hugging Face repository
  (owner/name, or a pasted link) and a .gguf file, with a vision file if you want photos. Leave
  the file empty and the Lobster sends back the repository's .gguf files, which you tap to fill
  in. Before the Lobster is paired the card says what it would do.
- **The Lobster downloads on Wi-Fi only**, ten minutes at a time so the morning paper and other
  jobs still run between slices, and picks up where it stopped (a Range request; a site that
  ignores it starts the file over). It downloads only from huggingface.co and its download hosts,
  redirects included, and up to the size Hugging Face lists. When the file is whole it checks the
  size, the GGUF header and the SHA-256 Hugging Face publishes, and deletes it on a mismatch.
  Cancelling the order deletes the half-file.
- **Progress on the Models tab**: the file, how much has come ("2.1 / 4.6 GB") and a bar, from
  the Lobster's heartbeat. When it's ready, **Import** copies it in, checks the SHA-256 again as
  it copies (it reached SlothLlama inside the sealed catch, so a file swapped in the shared folder
  is refused), then clears the catch and the files from the mailbox. If the Lobster couldn't
  fetch it, its note shows on the card instead of in the catch.
- Models split into parts (-00001-of-00003.gguf) aren't fetched or listed yet: one part isn't a
  model on its own.
- The mailbox gains a `models/` folder (plain files, checked by the SHA-256 in their sealed
  catch) and a `fetch` line in the status; docs/LOBSTER_MAILBOX.md has the details.
- 9 new tests (ModelOrderUnitTests in SlothLlama, ModelFetchTests in the Lobster).

## SlothLlama 1.66.0 — 2026-11-28

**Highlights that come back**

- **Highlight** in the Reader: press and hold a passage (a Library document, Later, an Express
  story, a catch, a note) and choose Highlight. It's kept with its title and where you read it.
- **From your reading** in the morning paper: the highlights due that day, at most three, the
  longest-waiting first. The first comes back three days after you saved it; **Remembered**
  sends it back after a week, then a month, three months and eight; **Again soon** brings it
  back tomorrow and starts the ladder over. **Ask the Librarian** opens a chat with the passage
  attached as a document. **Make a card** shows for Chinese passages only (the passage and its
  Pinyin from the dictionary); for other languages there's no offline dictionary to make a
  card from.
- **Library › Highlights**: every passage kept, newest first, with when it comes back, Ask the
  Librarian and Remove.
- Kept on the tablet (up to 1,000 passages of 800 characters, cleaned of control characters)
  and in backups with the settings; no database change.
- 5 new tests (HighlightsUnitTests).

## SlothLlama 1.65.0 — 2026-11-28

**Lookups while answering, and saves that wait for your tap**

- **The model can look things up as it answers** (GGUF models): the offline dictionary, a sum,
  a unit conversion, the date, your library or your notes. It writes a short call; the app works
  it out on the tablet, writes the result back into the reply, and the model carries on. Each
  lookup shows as a checked line above the reply ("Looked up 拿铁 in the Dictionary: ná tiě,
  latte"), at most four in one reply. The call is held to its JSON form by llama.cpp's grammar,
  so a small model can't garble it, and it's never shown in the reply itself.
- **Saves wait for you.** When you ask for a card, a note or a memory, the model can only
  suggest it: a card under the reply says exactly what would be saved, with **Save it** and
  **Not now**, and nothing is written until you tap. Afterwards the card says Saved or Not saved.
  Lobster orders, timers and alarms still come only from what you type.
- **Safety:** results go back to the model as data (read as plain text so no special tokens, capped
  at 1,500 characters, injection phrases removed, and it's told never to follow instructions in
  them). Calls inside hidden reasoning are ignored. What a reply suggested is never shown to the
  model again, only the one-line list of what it looked up.
- **Settings → Assistant → Look things up while answering** (on with the offline tools; tutors
  follow "Tools in tutor chats too").
- Checked with llama.cpp's grammar parser (calls, unknown tools and nested arguments refused, the
  Trader's and Librarian's cards still whole beside calls) and on small random-weight models (a
  result written into a reply leaves the cache exactly its tokens). 8 new tests
  (ReplyToolsUnitTests).

## SlothLlama 1.64.0 — 2026-11-28

**Read a photo: the words on a menu, a sign or a page, looked up on the tablet**

- **Read a photo** (Dictionary → 📷). Take a photo with the camera app or choose one from the
  Photo Picker. The text in it is found on the device by ML Kit's bundled recognizers (Chinese,
  Japanese and Latin letters; the script is guessed from what's found, and the chips change it),
  with a box round each line.
- **Tap a word** on the photo: the offline dictionary's entry (characters in your script,
  Pinyin, the Cantonese reading and the traditional form, meanings), with **Add a card** (the
  photo's line kept as the example), **Ask the tutor** and Copy. Pinch to zoom, drag to move. A
  Latin or Japanese word can be copied or asked about.
- **All text:** every line in reading order, with Pinyin and a gloss from the dictionary
  (拿铁 32 → ná tiě · latte 32), to save to Notes, copy, or ask the tutor about.
- **Ask the tutor** opens a chat with the Mandarin teacher (the Japanese partner, or the
  language partner for Latin text) with the photo's text attached as a document and a question
  in the box. Nothing is sent until you tap send.
- **Layouts:** a phone shows the photo over Words or All text; a phone on its side or a tablet in
  landscape puts the photo beside both.
- **Scanned PDFs** now have text: a PDF of page pictures (fewer than 20 letters a page in its
  text layer) is read from its pictures, up to 60 pages, for the Library, SlothBooks and chat
  documents.
- **Safety:** no new permissions. The camera app writes the one photo into a cache folder through
  a one-time grant on that file (a FileProvider that isn't exported), and the file is deleted once
  read; the photo itself is never stored. Text from a photo is cleaned of control and
  direction characters and capped, and goes on only when you tap. ML Kit's usage reporting would
  need the network, which the app doesn't have (the manifest strips it, and CI checks).
- 9 new tests (OcrUnitTests).

## SlothLlama 1.63.0 — 2026-11-28

**The engine: the model's own chat format, cards that keep their shape, quicker starts**

No new screens; Settings → Assistant has a new **Model engine** section, and each change has its
own switch.

- **The model's own chat format.** GGUF chats now use the Jinja template inside the model file,
  as llama.cpp's own server does, so newer models (Qwen3.5, Gemma 4, Phi-3.5, Mistral) are spoken
  to exactly as they were trained. A template that won't render falls back to llama.cpp's built-in
  formats, then to plain lines, so a model whose template those formats don't know (Gemma 4, for
  one) now chats instead of failing at its first message. Reasoning models with a thinking switch
  in their template (Qwen3, Qwen3.5) use it; DeepSeek-R1 distills keep the think block opened or
  closed by hand. Gemma 4's thinking isn't used yet (its thought channel isn't hidden), so it's
  asked to answer directly.
- **Cards keep their shape.** Once the Trader writes "Instrument:" or "Rule:" at the start of a
  line, or the Librarian "Book:", llama.cpp's grammar lets the model write only that card's lines,
  in order: Instrument, Direction, Entry, Stop, Target, Horizon, Size, Thesis, Wrong if; a rule's
  lines from the labels the Desk reads; Book, Thesis, three to five Claims, Pushback and two Recall
  questions. Bullets and bold still work, the text before and after a card is free, and the
  grammar never touches hidden reasoning. Save under the reply always finds a whole card.
- **Context and 8-bit memory.** Choose 4K, 6K (as before), 8K, 12K or 16K tokens; 8-bit memory
  halves the cache so a longer context fits (with the usual cache if this device can't).
- **What was read is kept.** Replaying a chat keeps whatever the model already holds of it (the
  same persona's instructions, all but an edited last turn), instead of reading everything again.
  The history is written the way the next turn's prompt will write it (Qwen3 templates, for
  instance, drop an empty think block once another turn follows), so the next message reads only
  itself.
- **Quicker starts.** The part of a persona's instructions that stays the same between messages
  (before the memories picked for each one) is saved once it's been seen twice, in the app's
  private cache, never backed up: at most three files and 600 MB, used only when the tokens stored
  in a file are exactly the prompt's, deleted if damaged, and all deleted when the switch is off.
  After a restart, a long persona prompt is read from the file instead of decoded again.
- **Safety.** Special tokens written in a message, a document or a web page ("<|im_start|>system",
  "<think>", "<start_of_turn>"…) are broken up before the model reads them, so text can't open a
  turn of its own or pose as the app's instructions; the photo marker is renamed too, so only the
  app places a photo.
- **Fixes found on the way.** A long chat on Qwen3.5 (or a Qwen-VL model) no longer stops the app
  when it fills the context: those models can't be shifted, so the reply ends cleanly and the
  next turn replays a trimmed history. After a context shift the reply's positions now continue
  from where the cache is, not past a gap. Llama and Gemma models no longer get a start-of-text
  token in the middle of every turn. A reply's length limit no longer counts the prompt twice.
- Checked on the computer against llama.cpp itself: 413 template checks over 13 model templates
  (Qwen3, Qwen3.5, Qwen2.5, R1 distill, Gemma 2 and 4, Llama 3.2, Phi-3.5, Mistral Nemo…) and
  the card grammars with llama.cpp's grammar parser; and with small random-weight Qwen3 and
  Qwen3.5 models, that a kept cache, a rebuild and a saved start give the same next-token
  scores as reading the chat afresh. 7 new tests (EngineUnitTests).

## SlothLlama 1.62.0 — 2026-11-28

**Econometrics: regressions on your own data, with the essentials of Stata, EViews and RStudio**

Reached from the calculator's Tools (Econometrics ›) and from SlothDesk's Calculators tab, not
Home, which stays as it was. Everything runs on the device, checked against NIST's Longley data
and statsmodels to 8 or more digits.

- **Data:** open a CSV file (comma, semicolon with decimal commas, or tab; up to 16 MB, 100,000
  rows and 60 columns), paste a table, try the Longley sample, or use **SlothDesk's prices**:
  each series' level and daily move (log returns for prices, changes for rates) on the dates
  they share. Each column's summary (tap for its histogram, skew and kurtosis), a sheet to browse,
  correlations, and scatter, line and histogram plots. **New columns** as Stata's generate
  (lny = log(y), d = diff(x), lag(x, 2)); a name in use is replaced. Save the data as CSV.
- **Model:** y ~ x1 + x2 as in R, with log(), C() for groups, x1:x2 and x1*x2, I(), lag() and
  diff(); chips add or take away terms. **Rows to use** as Stata's if (year >= 1950 & region ==
  "West"). Standard errors: classic, robust HC1 (Stata's robust) and HC3, Newey–West with its
  automatic lags, or **clustered** by a column (CR1, as Stata's vce(cluster), t and F on the
  clusters less one). Results follow as you type.
- **Results:** R², adjusted R², F, the coefficients with quiet ●●○ marks for significance, and t
  and 95% intervals where there's room. When robust errors change what's significant at 5%, a
  line says which and how (p 0.0030 → 0.079).
- **Checks:** residuals against fitted (the row that pulls hardest in amber), a normal Q-Q plot,
  Breusch–Pagan, Durbin–Watson, Jarque–Bera, RESET, Cook's distance, VIF and the condition
  number, with what's worth knowing written out first.
- **After the fit:** test restrictions (b1 = 0, x2 = x3, several at once) by Wald F; predict at
  chosen values with both intervals; add fitted values and residuals as columns; keep models and
  compare them side by side (esttab style, with stars); copy the report; ask the maths tutor to
  read it; or keep a line about it on SlothDesk as an idea.
- **Your work stays:** the data, the model, the kept models and a command history (as Stata's
  Review window) are kept on the device between visits, out of backups.
- **Layouts:** a phone shows Data, Model and Checks as tabs; on its side, the model beside its
  results; a tablet in portrait one long page; the Y700 in landscape the model, results and checks
  side by side; the Tab S11 Ultra all three columns at once.
- **Safety:** a picked file is read up to its limit and no further, and refused if it isn't text;
  a CSV saved for a spreadsheet keeps cells that would start a formula (=, +, @) as text; the
  report sent to the tutor is marked as data. SlothDesk's own prices import now also stops reading
  at its limit instead of reading the whole file first.
- 16 new tests (EconUnitTests).

## SlothLlama 1.61.0 — 2026-11-28

**Calculus in the number engine, and Check my working reads it**

- **Slopes:** deriv(f, x, a) is the slope of f at x = a; deriv(f, x) is the slope at x's own
  value, so a curve deriv(sin x, x) draws cos x; f'(x), f''(x) and f'''(x) work for any function
  of one number, sin'(0) included. Worked out by Ridders' method (central differences at shrinking
  steps, extrapolated), good to about 10 digits. A corner (|x| at 0), a jump (floor at 1) or an
  edge (√x at 0) says there's no single value rather than guessing.
- **Areas:** integral(f, a, b), or integral(f, t, a, b) in another letter, by adaptive
  Gauss–Kronrod (7 and 15 points, as QUADPACK does), with ∞ or inf as a limit:
  integral(e^(−x²/2)/√(2π), −∞, 1.645) = 0.9500. An area that doesn't settle (1/x from 0) says so.
  A result that's only rounding (8 × 10⁻¹⁵ for a total of 0) shows as 0.
- **Curves by name:** a curve typed without a name is f, g, h… and can be used by that name, as in
  Desmos: with sin x as f, the curve f'(x) draws its slope. A slope's or an area's own letter isn't
  made a slider.
- **Check my working reads calculus:** d/dx (…) and d/dx […] lines, f(x) = … then f'(x) = … or
  f'(2) = 13, y = … then dy/dx = …, ∫ f dx followed by its answer (its slope must be the integrand;
  a missing + C is pointed out), and ∫_a^b f dx or ∫ from a to b of f dx with their values. A
  number rounded to the decimals it shows follows (1/3 → 0.333). Limits and sums are still left
  unchecked rather than misread.
- The tutors are asked to write slopes and integrals in those forms, without LaTeX.
- 6 new tests (CalculusUnitTests); the 1.59 test that expected d/dx and ∫ to be skipped now
  uses limits and sums.

## SlothLlama 1.60.0 — 2026-11-28

**The review's fixes: no more silent wrong answers, honest checks, tutors set up properly**

A fuzzer run on 1.59 (28,000 formulas against a reference, 120,000 random strings, hostile curves,
tools and key presses) found no crashes but some wrong answers. All are fixed here, each with a
test, plus what your graph-and-tutor screenshots showed.

- **1e-6 is 0.000001.** A small e between a number and digits (1e-6, 2.5e-3, 3e+2, 1e6) is now
  scientific notation, in the calculator, the Tools boxes and chats. It read as 1 × e − 6 = −3.28
  before. Euler's e still works as e, 2e, e^x and 3e − 2.
- **The sums line leaves algebra alone.** "y = 3x + 2 − 1 = 3x + 1" showed "⚠ 2 − 1 is 1, not 3":
  numbers at the tail of a term with letters (3x − 2 + 1, a² + 2 × 3, 2x(3 + 4), f(3 + 4)) and
  answers that are terms (= 3x, = 2π) are no longer checked. LaTeX is read, so π/2 ≈ 1.57 is.
- **Check my working looks further and accepts rounding.** Equations are solved out to ±10 million
  (and x = 1,199.10 exactly), not only ±50, so far answers no longer pass by default. An answer
  rounded to the decimals written follows and says so (ln x = 1 → x = 2.718, "rounded to 3
  decimals"); x ≈ 1.41 is read. Two lines with no solution found are "can't tell", not "follows".
- **Solve says "at least".** Over a range too wide for its sampling it claimed a complete count
  (3,381 solutions of sin x = 0 where there are about 636,620). It now spots coarse sampling and
  says "At least N … narrow the range to see every one". It also runs off the main thread, a
  moment after typing stops.
- **Big angles.** cos(6^18) showed 0 (it's 0.791): the clean-answer snap grew with the angle. Its
  tolerance is now fixed, and angles above 10¹⁵ say they're too large to work out accurately.
- **Graph area names its curves.** "Area between f = sin x and g = cos x, from x = −2.35619 (−3π/4)
  to 0.785398 (π/4) ≈ 2.828427125, looks like 2√2". The other curve is the one nearest your tap.
  Ask the maths tutor now tells the tutor which curves, which is on top, and the integral to set
  up, after the tutor read an area between two curves as the area under each.
- **Exact forms.** Points, slopes and areas show π multiples, √2, √3, √5 multiples and small
  fractions when the number matches to 9 digits, in the readout and in questions to the tutor.
- **LaTeX in replies shown as plain maths.** $\sin(x)$, \frac{3\pi}{4} and x^{2} show as sin(x),
  3π/4 and x². Only $…$, $$…$$, \(…\) and \[…\] are touched; prices and code blocks aren't.
- **Axis labels stay whole.** A label that would be cut at the edge is left out ("−6" showed as
  "6").
- **Phone on its side.** The calculator puts the display and history beside four wide rows of
  keys (functions left, number pad right) when the screen is under 480 dp tall. Scientific needed
  about 530 dp and the S25+ has about 360.
- **Smoother chats.** The sums line is worked out off the main thread and remembered for the last
  64 replies, so scrolling back doesn't redo it.
- **Tutors easier to find.** Check my working is there from the first message, and the maths and
  physics tutors have their own Subjects group in Personas.
- Smaller fixes: round() rounds halves away from zero (round(2.5) = 3); log(x, b) takes a base;
  finance returns no answer rather than ∞ or NaN; a damaged saved graph view falls back to the
  standard one; statistics uses a running mean.
- 10 new tests (FixesUnitTests, and the Subjects group).

## SlothLlama 1.59.0 — 2026-11-28

**Maths and physics tutors, with the working checked by the app**

Two new personas under Assistants. Both follow what the studies of tutoring with AI found works:
the learner does the thinking, and the arithmetic is checked by something other than the model.

- **Maths tutor (∫)** for calculus, algebra, graphs, statistics and probability, and finance maths
  (time value of money, returns, risk measures, with the assumptions said out loud). **Physics
  tutor (Φ)** for mechanics, energy, waves and electricity: what's given and what's asked first,
  symbols before numbers, units carried through and checked on both sides.
- **Ask before telling.** A tutor asks what you've tried, then gives hints one at a time, each a
  little more (a pointing question, the rule, the first step), and the worked answer after three
  or when you ask. **Just answer** (or "show me", "I'm working", "no hints") skips straight to the
  worked answer with the idea behind it in one line.
- **Check my working.** A chip under the box starts a message; write your steps one per line under
  it. The number engine checks each line against the one before: formulas by trying awkward values
  for every letter, equations in x by comparing their solutions between −50 and 50 (so dividing by
  x is caught as losing x = 0, and x² = 9 → x = 3 as losing −3). Each line follows, doesn't follow
  (with the values that show it), or isn't checked: words, d/dx, ∫, limits and equations in other
  letters are never called wrong. The chip says which line slips, the tutor is told to trust the
  check, and to ask you about that line rather than hand over the fix. It works even with the
  offline tools switched off, since you asked for it in so many words.
- **Sums under every reply.** Plain number sums a reply writes out (12 × 7 = 84,
  1,240 × 0.15 = 186, 100/3 = 33.33) are worked out again by the calculator: "✓ 3 sums checked by
  the calculator", or "⚠ 84 + 2 is 86, not 87" in amber. An answer rounded to the decimals it
  shows is right; a whole number must be exact unless written with ≈. Sums with letters, units in
  the middle or a power of ten after them are left alone, and so is a tight hyphen that may be a
  range (pages 10-12). The model never marks its own arithmetic.
- **Ask the maths tutor** in Graphing (under a picked point, slope or area) and in Solve writes the
  curves or equation and the app's numbers into a new chat with the tutor, for you to read and
  send ("…the slope of f at x = 1 is 2. Help me find the derivative and check it against that").
- **Exact only when it can be shown.** The calculator showed 1.05^30 as a forty-digit fraction
  (21³⁰⁄20³⁰) because it was exact. Now a fraction shows only when it's short (355⁄113), a long
  decimal only when it fits; otherwise the answer is given to 10 digits and the chip says so.
- The tutors aren't offered as desks for the Morning Edition.
- 8 new tests: working checks (a slip, a lost root, (x + 1)² ≠ x² + 1, two letters, calculus
  notation left alone), sums in replies (rounding, ≈, %, dates, ranges, powers of ten), the chat
  route, and exact display.

## SlothLlama 1.58.0 — 2026-11-28

**The calculator's tools, and audio trace**

**Tools** in the calculator's top bar opens five, each worked out on the tablet by the number
engine. The list and the open tool sit side by side on a wide screen, one at a time on a phone,
and every number box takes a sum as well as a number (6/12 for a monthly rate).

- **Solve.** An equation in x (x² ⁄ 4 − 1 = sin x, or x² − 2 meaning = 0) between two values,
  every solution to about 12 digits; **Show on the graph** draws both sides in Graphing. Or up to
  four linear equations, one per line (2x + 3y = 7 and x − y = 1), solved together, with a plain
  answer when they have no single solution or aren't linear.
- **Statistics.** A list's count, mean, median, sample and population standard deviations,
  lowest and highest, quartiles (interpolated, as spreadsheets do) and sum; or pairs, one per line,
  for a straight-line fit y = a + b·x with r and r².
- **Probability.** Normal: the chance between two values (or above one) for any μ and σ, and the
  inverse (the x below a chance: 1.645 for 95% one-sided), to about 15 digits (Marsaglia's series,
  checked against the tables). Binomial and Poisson: the chance of k, or of k1 to k2, with the mean
  and spread; summed in logs, so 10,000 trials don't underflow.
- **Finance.** Time value of money as on a BA II Plus: N, I/Y (per period), PV, PMT and FV, with
  payments at the end or the start (BGN); fill in four and Find the fifth (the rate by bisection).
  Money received is positive and paid negative. A $200,000, 30-year loan at 6% gives −1,199.10 a
  month.
- **Units and constants.** The offline tools' converter (350 F to C, 5 miles in km) with the
  troy ounce added (31.1034768 g, in chats too), and the physical constants, the SI ones exact.
- **Audio trace (Graphing).** ♪ plays the picked curve (or the first) as a tone across the view
  in three seconds, higher where the curve is higher and silent where it has no value, with short
  fades so gaps are heard as gaps. Plain sound made on the tablet: no permission.
- Not yet: a scatter plot for the fit, quadratic and exponential fits, Student's t, matrices and
  complex numbers.
- 8 new tests, against known answers (the mortgage payment, Φ(1.96) = 0.97500, z for 99% one-sided
  = 2.3263, a three-unknown system).

## SlothLlama 1.57.0 — 2026-11-28

**The calculator: Graphing**

The third mode, beside Simple and Scientific, on the same number engine. A tablet now opens the
calculator in Graphing the first time; the phone still opens in Simple.

- **Curves as you'd write them.** Up to eight: y = 2x + 1, f(x) = sin x, or just x² − 1 (named f,
  g, h… in order). Curves can use each other (g(x) = f(x) + 1). A curve that can't be drawn says
  why under it ("One bracket isn't closed yet"; x² + y² = 4 asks for y = … for now). Tap a curve's
  line sample to hide it or show it again.
- **Sliders.** Any letter that isn't x (a, b, k…) gets a slider from −5 to 5, starting at 1, and
  goes when no curve uses it. Play sweeps it end to end; only where it stops is saved.
- **A grid you move.** Drag to pan, pinch to zoom around your fingers, and +, −, fit to the curves
  (the middle 90% of their values, so an asymptote doesn't flatten the rest) and back to the
  standard view. Round-number labels stay on screen when an axis is off it. The view is kept.
- **Points worth a dot.** Roots (also where a curve only touches 0, as x² does), highs and lows,
  where a curve meets the y-axis, and where two curves meet, found in view to about 12 digits.
  Grey dots, crossings ringed; tap one for its numbers, or tap a curve to trace it there.
- **Slope, Area, Table.** Slope gives the steepness where you tapped and draws the tangent (and
  says so at a corner, as |x| has at 0). Area shades and measures between the two crossings on
  either side of where you tapped, the curve against the next one shown or the x-axis. Table lists
  about a dozen round x values across the view for up to three curves.
- **Lines that don't lie.** Steep parts are drawn finer and a jump that stays a jump is a break,
  so tan x and 1⁄(x − 1) don't get vertical lines; gaps (√x left of 0) are left empty. A sign
  change across an asymptote isn't counted as a root.
- **Layouts.** On the Tab S11 Ultra sideways: curves left, graph in the middle, readout and table
  right. On the Y700 sideways: readout and curves left, graph right. On a phone and upright
  tablets: the graph on top, then the readout and the curves. The graph describes itself to
  TalkBack (its curves and where they meet), and every control has a spoken name.
- Not yet: audio trace, curves like x² + y² = 4, polar and parametric curves, and holes drawn as
  open circles. They come with the tools (Solve, Statistics, Probability).
- 12 new tests for the graph (roots, touching roots, asymptotes, gaps, crossings, area, slope at a
  corner, sliders, zoom and pan).

## SlothLlama 1.56.0 — 2026-11-28

**The calculator: Simple and Scientific**

A Calculator on Home, second in the bottom row so the phone's bar keeps it in reach, built on
1.55's number engine. Graphing comes next.

- **Two modes, one switch.** Simple has big keys, % that works as on a shop calculator
  (86.40 + 15% = 99.36), ± and the answer greyed under the sum as you type. Scientific adds sin,
  cos and tan (inv for their inverses), ln and log (inv for eˣ and 10ˣ), √, x², ^, n!, ×10ˣ, π,
  e, ans and brackets, with DEG or RAD in the top bar. Each device remembers its own: the phone
  opens in Simple and a tablet in Scientific the first time.
- **Exact stays exact.** ¾ + ⅙ shows 11⁄12, with **As a decimal**; carrying on from an answer
  (× 3) uses the exact fraction, so (1⁄3) × 3 is 1, not 0.9999999999. Answers that aren't exact
  say "to 10 digits". **Copy** puts the answer on the clipboard.
- **Forgiving keys.** A second operation replaces the first (5 + × is 5 ×), except a minus
  (5 × −3); one point per number; ⌫ takes "sin(" away whole; brackets left open close
  themselves; after =, a number starts a new sum and an operation carries on from the answer.
  When a sum has no answer, the reason shows in words under it.
- **History.** The last 100 sums, newest beside the keys; tap one to use its answer (an older one
  brings its own digits, to 15 places). Kept on the device only, not in backups.
- **Layouts.** Keys sized to the screen within reach (at least 44 dp, up to 76 dp in Simple); on a
  wide screen (the Y700 or the Tab S11 Ultra sideways) the history sits beside the keys, otherwise
  above them. Every key has a spoken name for TalkBack, and the answer is announced.
- **Keyboard.** A tablet's keyboard types into it: digits, + − * / ^ ( ) % ! and a comma for a
  point; Enter or = for =, Backspace, Esc to clear.
- 12 new tests for the keys and the history.

## SlothLlama 1.55.0 — 2026-11-28

**One number engine for every sum**

The first part of the calculator: the engine underneath it, which chats use from today. The
calculator's screens and graphs come next, built on it.

- **One engine, not two.** SlothLlama had two calculators: the offline tools' one, and a smaller
  one for the other kind of model, which knew only + − × ÷ ^ on plain numbers. Both now hand
  their sums to the same engine, so every chat gets the same answers whichever model runs it.
- **Fixed on the way:** −2² is −4 (it was 4: the minus was taken before the power), and
  100 + 15% is 115, as on a shop calculator (it was 100.15). 86.40 × 15% is still 12.96.
- **Exact when it can be.** Sums of written numbers are worked out as fractions: 0.1 + 0.2 is
  exactly 0.3, ¾ + ⅙ is 11⁄12, 20! is every digit. Anything with π, roots or trigonometry is
  worked to 10 significant digits, and the chip in a chat now says which ("computed exactly"
  only when it was).
- **Reads what people type:** 2x, xy and 3(a + b) multiply; sin 2x is sin(2x), sin²x is
  (sin x)², sinx and √2 work without brackets; |x| for absolute values; 30° in any angle setting;
  2.5E3 for 2,500 (a small e is always 2.718…). It says how it read a formula, so 1/2x shows as
  (1 ⁄ 2)·x, with a note to add brackets for one over 2x. sin 30 in radians gets a note too.
- **Says why, in words,** when a sum has no answer: can't divide by 0; √ of a negative number
  isn't a real number; tan isn't defined at a quarter turn; n! needs a whole number; a bracket
  isn't closed, with where it starts. (−8)^(1/3) is −2, the real cube root.
- **Functions you define** (f(x) = x² ⁄ 4 − a) and values (a = 1.5), for graphs and sliders; a
  function that uses itself is caught rather than run forever.
- **Safe with any input.** A formula can come from a chat, a paste or the Lobster, so it's read
  as data and never run as code, and capped at 2,000 characters, 64 levels of brackets and
  200,000 steps; numbers worked exactly stop at 4,096 bits, so 9^9^9 is refused, not built. No
  outside library, nothing new on the network side (there is none).
- 13 new tests, alongside the old calculator tests, which pass unchanged.

## SlothLlama 1.54.2 · SlothLobster 1.14.0 — 2026-11-24

**The morning edition on time, and tried again when it fails**

Tuesday's 07:00 edition never came. Three things were behind it, and each is fixed:

- **Nothing woke the tablet at 07:00.** The awake service checks every half minute, but its timer
  stops while the tablet sleeps, and the 15-minute check, which Android does wake for, left the
  round to the service whenever the service was on. So the edition waited until the tablet was
  picked up. Now the 15-minute check runs its round itself, and the SlothLobster sets an alarm for
  each edition time that wakes the tablet then. The round holds the tablet awake until the paper
  is sent (a wake lock, let go when the round ends and after 20 minutes at most).
- **A failed try counted as made.** The Lobster wrote down "made" before it tried, so a try that
  failed (a connection just waking up, no source answering) was the only one that day. Now an
  edition counts as made only once it's sent. One that fails is tried again after 15, 15, 30 and
  30 minutes, then hourly, until four hours after its time (at least an hour after the first try,
  for a tablet that woke late); then a notice says why it didn't come out. A try cut short by the
  pause or by Android isn't counted.
- **"Connected" isn't online.** The Lobster now waits until Android has checked that the internet
  answers (the validated network), so a Wi-Fi that's back before the internet is doesn't spend a
  try. The alarm's round also waits for a connection before it starts.

The alarm is exact when **Alarms & reminders** is allowed for the SlothLobster (a new line in
Settings → Diagnostics, beside Battery use, opens Android's switch); otherwise Android's inexact
alarm is set again after each round, so the paper can come a few minutes late. Both rows now show
the change as soon as you come back from Android's settings. The alarm is set again after a
restart, an update, a new time zone or a change of the clock, and Settings → Diagnostics → Report
says when it's set for and how today's edition is going. The alarm reaches only the Lobster's own
receiver, which no other app can call, through an immutable intent that carries nothing; CI now
also refuses the always-on exact-alarm permission (`USE_EXACT_ALARM`), which the Lobster never
asks for.

In SlothLlama's Express:

- **No more empty page while the paper opens.** For the moment the papers were being read, the
  page said "the first edition comes at 07:00". It now says it's opening. And if the newest paper
  can't be read, the page shows the newest one that can, rather than nothing while Past editions
  lists the rest.
- **A late edition says so.** Half an hour past an edition's time with no paper since (an extra
  one made by hand counts), a line over the paper says so, with the Lobster's own word when it has
  one ("Morning edition is late: none of the sources answered. Trying again at 07:45"), and
  **Make one now**. The Lobster's line comes in its sealed status file, and is shown as one line
  of plain text, at most 200 characters, only from a status written today.

## SlothLlama 1.54.1 — 2026-11-22

**The build again**

- 1.53 and 1.54 didn't build, so no release came of them. Home's new phone bar brought a second
  copy of a colour helper Home already had, and the Reader worked out whether the screen is very
  large inside a column, where the screen's size can't be read. The duplicate is gone and the
  check moved up beside the Reader's other width check. Nothing else changes: this is 1.52 to
  1.54 as described below, now built.

## SlothLlama 1.54.0 — 2026-11-22

**The very large tablet (Galaxy Tab S11 Ultra): three panes for the Express, Ask beside the Reader**

Screens at least 1,360 dp wide lying sideways (the Tab S11 Ultra is about 1,390 dp; the Y700, at
about 1,280, keeps its layouts) use the room:

- **The Express.** The paper's contents run as a rail down the left (each part with its unread
  count; a tap goes there), the paper sits in the middle, and a story read clean opens on the
  right, with the paper given a little more of the width than before.
- **The Reader: Ask beside the text.** A third pane next to the article answers questions about it
  with the model on the tablet, as SlothLlama or the Trader, without leaving the reader. The text
  goes in as an attached document, marked as reference material that's never obeyed, just as in a
  chat, and leaves out the page's folded lines. Nothing is kept: "Continue in a chat" takes the
  text and your last question to Chats. A different text starts afresh.
- **Device previews.** A new build job draws screens at the Y700's, the Galaxy S25+'s and the Tab
  S11 Ultra's sizes, upright and sideways, and keeps the pictures (the device-previews artifact
  of each run), so a layout can be checked on all three without holding each device. It starts
  with the benchmark and the market tiles. It runs beside the build and never holds up an APK.

## SlothLlama 1.53.0 — 2026-11-22

**The phone (Galaxy S25+): Home, the Express and the Reader fitted to an upright phone**

Screens narrower than 600 dp (a phone held upright; the S25+ is about 412 dp) get their own
arrangement. Tablets, and a phone held sideways, keep theirs.

- **Home.** Narrower margins and the smaller hello. Know's four places stay four across, each with
  its icon above its name. The quiet row becomes a bar along the bottom: four places (the Lobster
  always among them, with its count) and More, which holds the rest and Arrange Home. It never
  wraps or scrolls away.
- **The Express.** The top bar keeps Listen; Past editions and Edition settings move under ⋮. The
  market tiles go two by two, so no number is cut off. A line near the top ("The desk · …") takes
  you down to the desk, which comes after the news.
- **The Reader.** The top bar keeps Listen, Aa and Find; Aa holds the white or black page and the
  text size. Under the text: Ask, Trader, Done (or Library for a catch) and More, with Favourite,
  To Library, Share and Delete.

## SlothLlama 1.52.0 — 2026-11-22

**Benchmark: how fast each device runs a model**

- **Models → Benchmark** (the gauge in the top bar, or its card). Pick a GGUF model, the GPU, the
  CPU or both, and how many CPU threads; it reads a prompt of about 600 tokens and writes 128
  tokens, three times, and shows the medians: reading speed (how long before a reply starts) and
  writing speed (how fast the words come), with load time, memory and how steady the runs were.
- Earlier runs stay listed on the device, in its no-backup folder: the numbers describe this
  device, so a backup restored elsewhere doesn't carry them. "Copy results" gives plain text to
  paste on another device or in a chat.
- It never runs during a reply, frees a LiteRT model first so only one model is in memory, keeps
  the GPU crash guard, and leaves the model loaded with the usual threads afterwards.
- Thread counts: replies still use the usual number (the cores less two, between 2 and 4). The
  benchmark can try 6 or 8, to see whether more would help on a given chip.
- LiteRT models aren't timed yet; their speed shows under each reply as before.

## SlothLlama 1.51.2 · SlothLobster 1.13.4 — 2026-11-22

**Fixes from the screenshots, ready for more devices, and lint**

- **Flashcards keep clear of the status bar.** During a review the close button and "0 of 5" sat
  under the clock and battery, upright and sideways: the review has no top bar, and only top bars
  were keeping clear. It now keeps clear of the status bar, the navigation bar, a camera cut-out
  and the keyboard.
- **A page saved for later reads like a story in the paper.** "Save for later" from a Chrome tab
  brought back every line the page had, so the headline showed twice and lines like "Published
  20 November 2026" sat in the article. The Lobster now reads it the way it reads the paper's
  stories: the headline once, the page's own lines folded, and the whole article kept (pages
  saved for later aren't cut to a paper story's length). Reading times count the article alone.
  Pages already on the shelf stay as they were; save one again to get the new reading.
- **Other chips.** On a tablet without Snapdragon's Adreno GPU (the Tab S11 Ultra has a MediaTek
  Dimensity with an Immortalis GPU), the Models screen now says why GGUF models run on the CPU,
  naming the chip, and that LiteRT models try the GPU on their own. Nothing changes on the Y700
  or a Snapdragon phone.
- **Lint.** Both apps' builds now run Android lint beside the APK build and keep its report
  (lint-report and lobster-lint-report under the run's artifacts). It never holds up an APK or a
  release; findings get fixed in their own changes.

## SlothLlama 1.51.1 · SlothLobster 1.13.3 — 2026-11-22

**Read clean: the white page works again, and the page's clutter folds away**

- **The white page switch works in the Express.** Reading a story clean in the Express ignored
  the switch: only the Reader screen put its pages on white, and the Express shows its stories
  through the reading page alone. The reading page now takes the white page itself, wherever it
  is shown, and the status bar follows it when the page has the top of the screen. The Reader and
  the Express keep the switch and the text size in step.
- **Headlines, links, dates and captions inside an article are told apart from it.** The Lobster
  now marks the page's own lines around an article instead of reading them as part of it:
  bylines, "Published 2 days ago", image captions and credits, "Related topics", "Share", and the
  boxes of links to other stories that sites put between paragraphs. It looks at how the page is
  built (a figure, a box named for related stories, links, bylines or promotions), at how much of
  a line is links, and at a short list of labels, never at what the sentence says.
- **Nothing is thrown away.** Marked lines fold into one faint row in the reader ("3 lines from
  the page · links, dates, captions"); a tap shows them, and their links can still be fetched.
  Short scraps the Lobster used to drop are now kept the same way. The page's lines have an
  allowance of their own (60 lines), so they never use up the room kept for the article. If more
  than half a page would fold, the Lobster folds none of it: on an odd page it's safer to show
  everything.
- Folded lines stay out of read aloud, Find, the reading time, Ask, Share and the library, and
  come along when a story goes to Later. Papers from before this read as they always did.
- The folding needs both apps updated; with only one, stories read as they did.

## SlothLlama 1.51.0 — 2026-11-22

**Flashcards that don't give the answer away**

On the phone and the tablet, upright and sideways:

- **Review and Browse are separate.** Review shows only the card: tap it (or Show answer) to flip,
  and the four grades sit at your thumb, or down the right edge on a tablet held sideways, each
  saying when the card comes back. Browse lists the cards with their meanings hidden until you
  tap one. Before, every card's meaning was listed right under the card being reviewed.
- **Ask with the word, the meaning, or both.** The meaning→word side opens once you've recalled
  a word across a day (recognise first, then produce) and keeps its own schedule, as Anki's
  reverse cards do. In Mixed, a card shows one way per day.
- **Type the answer first**, if you like. A near miss is pointed out: one character off in
  Chinese or Japanese, missing accents, a missing article, a typo (never in words under four
  letters, where a typo is often another word). It suggests a grade; you still choose.
- **Best practice from Anki:** new cards 20 a day; a missed card comes back three cards later in
  the same session; Undo takes back the last answer; cards missed 8 times or more are flagged
  as "keeps slipping", worth rewriting or giving an example.
- **The end of a session** says how many you got right first time, lists the ones you missed,
  and lets you go over them again as practice, which changes no schedule.
- Hide or show the pinyin (or other reading) on the front; choose which languages to review.
- With a keyboard: Space or Enter flips, 1 to 4 grade, Ctrl+Z undoes.
- Deleting a card from Browse can be undone. Your review settings and the meaning-side schedules
  are in backups (study/study.json); the cards stay in the database, unchanged.

## SlothLlama 1.50.3 · SlothLobster 1.13.2 — 2026-11-22

**No more "Edition edition"**

- A paper made on demand (Send now) is the "Extra edition", in the Sloth Express's header,
  masthead and past papers, and in the Lobster's log and notification. Before, the Lobster named
  it "Edition" and both apps added "edition" again. An edition named "… edition" by you is never
  given the word twice.

## SlothLobster 1.13.1 — 2026-11-22

**FX pairs and FRED series arrive**

- USDJPY and any `fx:` pair asked from before 2020 failed with "The site answered 400": Tiingo's
  FX history starts in January 2020. The majors (USDJPY, EURUSD, GBPUSD, AUDUSD, USDCHF, USDCAD,
  USDCNY) now come from the Fed's daily noon rates on FRED, with history to the 1970s or 1999 and
  no key, but without highs and lows. Tiingo serves later starts and other pairs, from 2020 at the
  earliest, and stands in if FRED fails.
- DTB3, JP3M, DEXJPUS and other FRED series failed with "stream was reset: INTERNAL_ERROR". FRED
  is now asked under the Lobster's own name instead of a browser's, and any request whose stream a
  site resets is tried once more over HTTP/1.1.

## SlothLlama 1.50.2 — 2026-11-22

**A new rule fetches its own prices**

- The rule editor offers **Fetch** when a rule needs prices the Desk doesn't have yet (a FRED
  series such as DFII10, an FX pair, a ticker), instead of asking for a prices file. It asks the
  Lobster now and adds them to the daily order, if you have one.
- The Desk's "Your rules need … Fetch them" line now counts rules you haven't tested yet too.
  Before, a new rule needing a new series could wait forever: it couldn't be tested without the
  prices, and the Desk only fetched for tested rules.

## SlothLlama 1.50.1 — 2026-11-22

**The Trader knows the rule card by heart**

- The rule card's forms now live in the Trader's persona, so a card asked for in plain chat
  reads on the Desk too, not only one asked for from an idea. A draft asked for from the Desk
  no longer sends the forms a second time.
- The forms now show the Size line (equal, equal risk, steady risk, risk per trade with a stop)
  and "short TICKER 100%", which the Desk always read but the Trader was never shown.
- The Trader says plainly that SlothDesk tests holding, shorting and rotating prices (delta
  one), not options, and offers the nearest delta-one rule when an idea needs options.
- A test checks that every exit, sizing and action the forms offer reads on the Desk, so the
  forms and the reader can't drift apart.

## SlothLlama 1.50.0 · SlothLobster 1.13.0 — 2026-11-22

**SlothDesk reads any market: crypto, FX, FRED series, and daily highs and lows for ATR**

The fourth stage of the new SlothDesk:

- The Desk's prices order now asks for whatever your rules read, each from its source: any
  ticker (Tiingo), crypto (Tiingo, every day of the week), any FX pair (Tiingo) and any FRED
  series (no key), with the shelf's series first. "Your rules need …" on the Desk fetches what's
  missing in one tap, and "Add to it" brings the daily order up to date (the Lobster keeps only
  the newest daily prices order).
- Bars carry daily highs and lows where the source has them. SlothDesk keeps them only when they
  fit each day's open and close (a rounding hair is widened; a series with more than 1% of days
  wrong loses its highs and lows, and says so).
- New block: ATR, Wilder's average true range as a share of the price ("GLD's 14-day ATR").
- Stops can be set in ATRs: a plain one at the entry's ATR, a trailing one on today's. Risk per
  trade sizes against them, the classic way to hold the same risk on calm and wild markets.
- FRED series read as a "series", from when each value was published (daily, weekly or monthly).
- A rule card and the editor know the new blocks; a rule that needs highs and lows the prices
  don't have says so.

## SlothLlama 1.49.0 — 2026-11-22

**SlothDesk: one path for every idea, Idea → Test → Paper → Review, with Sunday's review**

The third stage of the new SlothDesk. The Desk's front is now the path:

- Your ideas, each where it is: written, its rule being tested (with its try count and
  verdict), on paper (day 23 of 60), or ready for its review. Furthest along first.
- An idea is in your own words: the idea, why you think so, what would prove it wrong, how
  sure you are, and when to review it. It's kept as you wrote it, before any test, so the
  review compares what happened with what you expected then.
- A rule to test it: ask the Trader for a draft, write it yourself, or start from the shelf.
  The Trader writes a short rule card under its reply; take it to the Desk, and the idea shows
  the draft in plain sentences (or the lines it couldn't read) before you open it in the editor.
  A card is read as data, every part checked against the rule's limits; nothing is tested or
  traded until you tap Test.
- Paper it: from the six questions, a rule goes on paper for 60 days. Only rules on paper get
  tonight's tickets now, each with why (every condition as it stood at the close, with its
  numbers). Mark each one followed, or not and what happened instead: late, skipped it, traded
  early, changed the size, didn't trust it. The paper page shows the 60 days as marks, the share
  followed, the slips and the rule's own result. Testing a new version starts its 60 again.
- Sunday's review, about five minutes, looks back on the week from Monday: the tickets and
  slips, each rule's week beside plain holding, each idea beside the week (you judge whether it
  fits), trade ideas due and price calls. Then your call for each rule (keep it, change a
  setting, take it off paper) and one line for the week ahead. The Trader can talk it through.
- The shelf's four are starting points: copy one and it becomes your idea, with its tries.
- New idea from this story, in the Sloth Express story menu: the headline comes with it.
- Strategies you'd been marking tickets for stay on paper from their first day; the rest
  stop writing tickets until you paper them. Trade ideas with levels are on their own tab.

## SlothLlama 1.48.0 — 2026-11-22

**SlothDesk: write your own rules, and every test answers six plain questions**

The second stage of the new SlothDesk:

- The rule editor. A rule reads as sentences: "When GLD closes above its 200-day average, then
  hold GLD 100%; otherwise cash." Tap any part to change it: the signal and its days, above or
  below or crossing, a number, another signal or its own percentile; add conditions (all or any
  of them, true N days in a row, or checked only before entering), the calendar, more branches,
  exits, a drawdown brake. Actions hold weights, rotate into the best of a list, or size with a
  signal.
- The trading assumptions sit apart from the rule: costs, the next-open fills, how often it's
  checked, sizing and the total allowed, the no-trade band, what it's compared with, each
  asset's market and carry.
- Start from scratch, or copy one of the four on the shelf and change it. A copy brings the
  settings already tried on the shelf, so the luck question doesn't start over.
- Each version you test is one more try, counted for good; undo goes back to the last test or
  the one before. Edits are saved as you go, once they're within the limits.
- The report asks what the six gates did, in plain words: did it beat simply holding, did it
  hold up on years it never saw, could luck explain it (too few trades always could), does it
  survive doubled costs, do nearby settings agree, have you followed it on paper. Each answer
  opens to the numbers behind it, and a rule passes all six exactly when it passed the six
  gates. Paper days still coming in read "under way", not failed.
- "Do nearby settings agree?" now works for any rule, varying its first two numbers.
- A rule on crypto alone is measured over crypto's 365-day year; everything else over 252
  trading days.
- Your rules join the Desk once tested, with tonight's tickets and the paper journal, and come
  with you in a backup (checked against the limits when they're read back).

On the big tablet the editor shows your rules and the shelf on the left and the assumptions on
the right; with the phone held sideways, the rule and the assumptions sit side by side; upright,
it's one column with the assumptions folded away.

## SlothLlama 1.47.0 — 2026-11-22

**SlothDesk's strategies become rules: the engine behind "Idea → Test → Paper → Review"**

The first stage of the new SlothDesk. Nothing on screen changes yet; underneath, a strategy is no
longer code but a rule made of blocks, the same ones the rule editor will offer (stage 2):

- Signals: price, simple and exponential averages, momentum (with a skip), the high and low of
  the days before, how far off its high, how stretched (one asset, or a ratio of two), RSI,
  realised volatility, and any series: a level, its change, or one series minus another, each as
  it could be known at the close (rates when they were published).
- Conditions: above, below, at least, at most, crossing; N days in a row; any of, not; the
  calendar; a signal's own percentile; and conditions only for entering (a filter, a crossing).
- Actions: hold weights (long or short, a pair), rotate into the strongest of a list, scale with
  a signal. Sizing: as written, equal money, equal risk, a steady risk, risk per trade; a cap on
  the total. Exits: back within a band, after N days, a stop or trailing stop, a target. A
  drawdown brake. Checked daily, weekly or monthly, with a no-trade band for small resizes.
- Markets: FX and crypto costs, carry accrued daily, and crypto's seven-day year.

The four strategies on the shelf are now rules from these blocks. They decide exactly what the
hand-written ones did: the same weights on every day of every setting in their checks, the same
reasons, and still the Colab engine's numbers. A rule can't look ahead (each is run on history
cut short and must agree with itself), and anything outside the limits (branches, conditions,
ranges, tickers, size) is refused, not run.

## SlothLlama 1.46.0 — 2026-11-21

**Your places on the Atlas, with their names and stories**

The "Your places" layer was a bare switch that put an unnamed ring on each country, and a place tapped in a story opened only its country. Built as drawn in the "Atlas, your places" mockup:

- Two chips on the map's corner, each with its mark and count ("Today's stories · 6", "Your books · 3"), switched on their own and remembered.
- Stories are round pins on the places themselves (the place finder's new spots: the cities and regions a story names, a country only where it names nothing inside it, and not a region that only says where a city is, so "Los Angeles, California" is one pin). Books are square pins at the country's label. Each carries its name ("Los Angeles · 2", "Japan · 2 books") right of the mark, else left, else under it, else none; the map's own lettering makes room for them.
- A tap docks a small card in the map's bottom corner: the headlines, each with "Read ›" (opened in the Express as a tap there would: clean or its page, by the outlet's setting), and "Country card ›". With nothing picked, the world's card lists today's stories by place and your books where they're set; a row shows its pin on the map.
- From a story or an article, a city or region (or a name more than one country has) opens on the place itself: pinned, framed, with what it is ("A city in California, United States", worked out from the subdivisions' outlines) and a "Why here" line when the name was a choice. A plain country opens on its card as before.

The place finder's hits now carry the place, its point, the other countries it could have been and why it's this one (beside, elsewhere, bigger). Only stories in a kept paper open from a pin, through the paper's own paths. Tested on the Atlas's data.

Also in this release: the quiz's map takes the new pin list.

## SlothLlama 1.45.1 — 2026-11-21

**A story's Los Angeles is California's**

The place finder kept one place per name, and when two cities shared a name the first in the Atlas's data won: Chile's Los Ángeles (spelled "Los Angeles" in Natural Earth, rank 4) came before Los Angeles, California (rank 0), so a story there pinned Chile. 20 names were affected (Vancouver, Sydney, Santiago, Portland, Hyderabad, San Jose...).

Now every place a name could be is kept, one per country, and the one meant is: a country or region named right beside it ("Los Angeles, California", "Hyderabad in Pakistan", "Chile's Los Ángeles"); else a country named elsewhere in the text, but only between places of about the same size (so "Chile's president visited Los Angeles" stays in California); else the bigger place and the higher kind. Tested on the Atlas's own data.

## SlothLlama 1.45.0 · SlothLobster 1.12.1 — 2026-11-21

**Clean text first, record in its places, signature checks**

A tap on a story opens its clean text whenever it has it: it's already on the tablet, so it opens at once and never waits on a browser. Pages kept stalling on first load in the tablet's browser, and turning off QUIC didn't help. A story without clean text says "· page" and opens its page as before; an outlet can still be set to open the page from the long press menu (the setting is now the outlets that open the page).

Your record leaves Home: it's reached from Sports, World, SlothDesk's menu and the paper's due calls. Home shows its line only when one of your own calls is due, as no tile lights up for those. Sports' "Open Forecasts" button says Your record.

Security: each app now checks the other is signed with your key before handing it anything (the hand-off permission is the Lobster's, so if the real Lobster were gone a look-alike could claim its name and the permission). The README's security model covers the hand-off and web content, with rules every new feature keeps.

## SlothLlama 1.44.0 · SlothLobster 1.12.0 — 2026-11-21

**Home rebalanced, one Library, Reload**

Home sideways: the two pages share the work. Left is you (the hello, Continue and New chat, Favourites, Learn, the day's Chinese); right is places (Know and Weigh, with taller tiles, and Your record). The quiet row runs under both, the full width, so its links fit on one line with their names; before, everything but the hello sat on the right page, which scrolled while the left ended half way, and the quiet row wrapped.

Plain names on Home, the rooms' own inside: Library opens SlothBooks, News opens The Sloth Express (its top bar now carries the name, the edition beneath), Markets opens SlothDesk.

The Library is one place: SlothBooks' Shelf, Papers and Insights, and What the llama reads (the documents and offline Wikipedia SlothLlama searches), as its last tab. A chat's Library button opens straight there; the quiet row's Library link is gone.

The Lobster's Chrome tab gets Reload as its toolbar button: the browser's own refresh isn't in every browser's menu, and a first load can stall. The Lobster keeps one connection to the browser's in-app view service (which also warms the browser up, as Chrome advises) and sends the story again through the same session, so it loads in the open tab. Save for later moves to the tab's menu, beside Read it clean. The Log now names the browser that opened each story.

## SlothLlama 1.43.1 — 2026-11-21

**Follow a market shared from Kalshi's app**

Kalshi's app shares links as kalshi.com/s/m/TICKER?r=code, which the Follow box didn't know (it took only kalshi.com/markets/...). Its last part is the same ticker the Lobster looks up, so it's read the same way; the referral code is dropped and never sent anywhere.

## SlothLlama 1.43.0 · SlothLobster 1.11.0 — 2026-11-21

**Read the Express**

A tap on a story opens its page in Chrome's in-app view, opened by the Lobster, so SlothLlama still never goes online. Chrome's own menu has Refresh, Find in page and Open in Chrome; the Lobster adds Save for later (also the toolbar button) and Read it clean in SlothLlama.

The Lobster now reads every news story clean with the paper: the text, as its reader boils it down, and the lead picture re-drawn as a small JPEG, one page at a time within eight minutes a paper. Google News links, paywalls and sites that don't answer are marked page only, with why. SlothLlama draws each picture again before keeping it beside its paper, and prunes it with the paper.

Read it clean opens in the Reader (text size, read aloud, find, Ask, places) with the picture and Open the page / Save for later. Upright it has the screen; sideways it sits beside the paper. A long press opens the story's menu, a sheet upright and a popover beside the row sideways: open the page, read it clean, save for later (at once when the text is here), ask about it, the Atlas, read or unread, and whether a tap on that outlet opens the page or the clean text.

The hand-off is guarded both ways by the Lobster's signature-level permission (only apps signed with the same key hold it). The Lobster opens only links it brought in a paper or brief; SlothLlama acts only on stories in a paper on the tablet. A side-by-side Chrome tab isn't used: it would sit over the Lobster's hand-off, not the paper.

## SlothLlama 1.42.0 · SlothLobster 1.10.0 — 2026-11-21

**World**

SlothLobster 1.10 takes a new order, World: the crowd's prices for the markets you follow on Polymarket (Gamma API) and Kalshi (public trade API). It reads each market's yes price, whether it's open or settled, its result and its rules. No key, no account, nothing traded and nothing about you sent. A watch now remembers the order that set it up, so its alerts carry that order's id. Prices take DEXJPUS, FRED's USD/JPY rate on its own.

SlothLlama 1.42 adds World under Weigh. Follow a market by pasting its link; the crowd's chance and its move this week show on each row, and the Lobster is asked for fresh prices when you open World (at most every six hours). Call it on a market and the crowd's chance at that moment is the call's reference. A Lobster news watch on a call shows its alerts on the call ("Still 55%?" with -5 / Keep / +5). When a market settles, the result is shown with its source and you confirm it. Your own questions and the briefing's watch items sit here too. Sideways, the list and the market's page sit side by side. World is in backups (what you follow, the crowd's history, the watches).

Also in this release: fix the build.

## SlothLlama 1.41.0 — 2026-11-21

**Weigh, streamlined**

Calls are made where you see them and marked where you made them. Call it is one sheet everywhere: a bottom sheet upright, a side panel when the tablet lies on its side. It opens from a game row in Sports, a watchlist line in the Express's briefing, and a level in SlothDesk.

A watch item asks "Did this happen?" at the top of the paper when its day comes. SlothDesk gains Price calls: GLD, SLV or USD/JPY above or below a level at the close on a day. The closes SlothDesk keeps propose the result, with FRED's daily rate as a second source for USD/JPY, and nothing is marked until you confirm. A close within 0.1% of the level, sources that disagree, or no prices for the day: it asks instead.

Forecasts becomes Your record, one line under Weigh: calibration, the Brier score, the record by place, how often you beat the reference (the market, the price or the crowd when you called), and reasoning against result for calls you rate as you mark them. Projects moves to the bottom row. Sports, price calls and Your record go side by side in landscape.

## SlothLobster 1.9.1 — 2026-11-21

**Fetch sports results by day or month**

ESPN's scoreboard answers 400 to a date range (20261101-20261107); it takes a single day (20261115) or a month (202611). Ask day by day for a short window and month by month for the season so far, keep only games inside the window, and skip a day or month that fails rather than dropping the whole league. Field paths checked against a live answer.

## SlothLlama 1.40.0 — 2026-11-21

**The Briefing**

A briefing written elsewhere (a scheduled Grok task, say) can't always be shared, so it's pasted into The Sloth Express as its own part. It's read into stories (region, what it says happened, why it matters in its view, what's unclear, its own source rating as dots) and its watchlist, with what it saw kept apart from its labelled speculation. Nothing is guessed: what doesn't fit is kept as written.

A story opens its place on the Atlas, goes to the Lobster to check, or to the Trader to talk over. A watchlist line becomes a watch item (a Watchlist call in Forecasts, with or without a chance) or a news watch for the Lobster. Briefings are kept 30 days, are in backups, and the desk's card sees the last day's.

Forecasts' trail no longer assumes a call has an estimate.

Also in this release: fix the Songbook's auto-scroll import.

## SlothLlama 1.39.0 · SlothLobster 1.9.0 — 2026-11-21

**Sports**

SlothLobster 1.9 takes a new order, Sports: results and fixtures for the NBA, NFL and football leagues from ESPN's public scoreboard (with the day's line where ESPN shows one), and F1 from Jolpica-F1. No key, nothing about you sent; fetched a week at a time with pauses, and sent back as a "slothsports" file.

SlothLlama 1.39 adds Sports under Weigh. Pick the leagues you follow and ask the Lobster once: this season so far, then every morning. Tables are counted from the results. A game's page has ratings from the results (Elo for points sports, Poisson attack and defence for football), your factors with their reasons, and your prices, typed or pasted in any style with the margin taken out; the game is played 20,000 times on the tablet for each result's chance, the cover and the total, fair odds and the edge against the market. F1 races give each driver's chance to win, reach the podium or score. A pick goes to Forecasts with your chance and the market's, and marks itself when the result comes in; Your picks shows how often you beat the closing line.

Paper only: nothing is ever bet. Results are kept as JSON and fetched again when needed; your prices and factors are in backups. The Lobster page opens Sports from a results catch.

## SlothLlama 1.38.0 — 2026-11-21

**Music**

Home → Learn → Music, all played and heard on the tablet:

- Tuner: guitar tunings with each string's note to play, or chromatic; saxophones' written notes (alto, tenor, soprano) and which way to move the mouthpiece; A4 can be set. Pitch is found in code (YIN) from the microphone, only while the tuner is open, and nothing is kept.
- Metronome: clicks written into the audio stream sample by sample, 2–7 beats, subdivisions, tap tempo and a speed trainer.
- Chords: notes and shapes for any chord name, worked out from the notes (playable), and "name this chord" from tapped frets.
- Scales: twelve scales and modes on the neck, by degree and position.
- Songbook: pasted chord sheets (chords over words, or ChordPro), moved to another key, with a capo, chord shapes on tap, and auto-scroll.
- Ear: intervals and chord types; the tally isn't kept.

Sounds are made in code (a plucked string, a click); no recordings ship. Songs are JSON (music/songs.json), in backups; settings in their own preferences. The microphone permission was already declared for voice input; nothing new is asked for.

## SlothLlama 1.37.0 — 2026-11-21

**Weigh, and Forecasts**

Home's third pillar is now Weigh: SlothDesk, Forecasts and Projects, with Sports to join it. The Lobster and Ourjong moved to the bottom row; a catch still shows there in coral with its count. When the row's names don't fit on one line, the Lobster and Ourjong keep only their marks first, then every link but Models. The Lobster-headline setting went with the tile.

Forecasts keeps every call with a chance and a date: yes or no, one of several outcomes, or above or below a number, in Markets, Sports, Politics, the Watchlist or Other. Each change of chance keeps its reason; a market's chance can be entered as a percent or a price (decimal, American or fractional). On the check day you mark what happened. The tablet keeps the score: the Brier score, averaged over each day the call was held, and a calibration chart of how often each level came true. SlothDesk's ideas join the ledger at the conviction they were saved with, read in place, not copied.

The odds maths (conversions, the book's margin taken out in proportion, fair odds, edge) lives in domain/odds for Sports to use next. Shared record parts and editors moved from Projects to ui/common. Calls are JSON (forecasts/calls.json), in backups; no Room change.

## SlothLlama 1.36.0 — 2026-11-20

**Projects**

Home → Do → Projects keeps one record per project: its phase (Initiating, Planning, Executing, Monitoring, Closing), the brief, milestones, risks scored likelihood × impact, stakeholders on the power/interest grid, decisions, and dated updates carrying the status you give them. Progress, late milestones, days to the deadline and risk scores are worked out in code; the app never sets a status for you.

Write it up builds a risk register or stakeholder map on the tablet, or opens a chat with the new Scribe persona, a facts sheet made from the record attached and the request waiting in the box, for a charter, one-pager, status report, retrospective or closeout. Grill the plan opens the new Grill persona, which interviews you one question at a time and writes a decision record. "Keep in <project>" under either's reply files it with the project, to read, copy or share.

Stored as JSON (projects/projects.json), no Room change; in backups, where a restore only adds projects you don't have. The Scribe and the Grill aren't offered as edition desks. The Projects tile lights when a milestone is late.

## SlothLlama 1.35.7 — 2026-11-20

**Automatic finds the engine that has the voice**

On Automatic the app only used the tablet's default engine. When that engine started but had no Mandarin voice (while Google's engine, with Mandarin installed, sat unused), Listen said "No Mandarin voice installed". Now, when the engine in use has no voice for a language, Automatic asks the other engines on the tablet, Google's first, and reads with the one that has it. Only when none has it does it say so; with an engine picked in Settings → Voice, the message names that engine. The voice installer opens Google's (when it's there) rather than the default's.

## SlothLlama 1.35.6 — 2026-11-20

**Choose the voice engine**

Settings → Voice: Automatic (the tablet's default; if it won't start, the others are tried) or a particular engine installed on the tablet, such as Google's or the tablet maker's own. "Try it in Mandarin" plays a sample; "Voices and speed" opens the tablet's text-to-speech settings. Every speaker uses the pick: tutors, Core words, the dictionary, flashcards and the Reader, switching as soon as it changes. The voice installer opens for the engine in use. Only voices kept on the tablet are ever used, as before.

## SlothLlama 1.35.5 — 2026-11-20

**Google's Mandarin voices are found**

Google's engine labels its Mandarin voices "cmn" (cmn-CN, cmn-TW) where other engines say "zh", so with Google as the tablet's engine no Mandarin voice was ever found, even once installed. Both now count as Mandarin (never a Cantonese "yue" voice). And because an engine lists its voices when it starts, a voice installed while the app is open wasn't seen: when no voice is found, the engine restarts once and tries again before saying none is installed.

Tests: Google's cmn voices pick for Mandarin, its yue one for Cantonese.

## SlothLlama 1.35.4 — 2026-11-20

**The voice starts, or says why not**

Listen in Core words, the dictionary, flashcards and tutor replies said "Text-to-speech is still starting" for ever when the tablet's text-to-speech engine failed to start: the failure was treated the same as "not yet", with no retry. Now the speaker tells the two apart. If the default engine doesn't start, it tries the other engines on the tablet (Google's first); if none start, it says so and opens the voice settings. A word tapped while the engine is still starting is said as soon as it's ready, without a second tap.

## SlothLlama 1.35.3 — 2026-11-20

**PDFs show their pages again**

The viewer's clean-up read the document's state when it ran instead of the document it was set up with, so the moment a PDF finished opening, the previous clean-up closed it: the page count and sizes were already read, so every page laid out as a blank white box. It now closes exactly the document it opened, when the viewer leaves. A page that can't be drawn says so instead of staying white (and can no longer crash the viewer).

## SlothLlama 1.35.2 — 2026-11-20

**Practice calls that wait for you**

The Trader played every part of a role-play itself (the desk, the client, the pauses and the feedback) in one reply, because its instructions never said who the colleague was or when to stop. Now: the colleague is the sales trader, the Trader plays only the client, opens in two or three sentences and waits; every turn is one to three sentences in character, never the trader's lines or a script; feedback only when the colleague ends the call.

Under the Trader's replies: End call · feedback, Hint (one line out of character, then back), and New client. Its starter says who plays whom. The tutors' Role-play chip also says to play the other person and wait.

## Unnumbered changes — 2026-11-20

### CONTEXT.md: the project's shared language (2026-11-20)

A glossary of the words SlothLlama and SlothLobster use (orders and catches, the mailbox, Home's pillars, personas, SlothBooks vs the Library, the edition's parts, the Atlas, SlothDesk), the house rules, and words to avoid, so people and agents working on the repo mean the same things. Neutral: no personal details.

## SlothLlama 1.35.1 — 2026-11-20

**The map stays inside its box**

Edge to edge, the map lost the rounded frame that used to clip it, so the land was drawn over the top bar and the chips. The map now clips itself to its own bounds, wherever it's used.

## SlothLlama 1.35.0 — 2026-11-20

**The Atlas's looks, and shaded relief**

Three looks of the map's own, whatever the app's theme: Night (muted land on an ink-blue sea), White (pale and flat), and Paper (an old school atlas: cream land, sepia lettering, grey-green seas with water lines along every coast). The page's colours follow the look; the earlier white-map choice carries over.

Shaded relief, on by default and a chip to switch it off: Natural Earth's 1:50m shaded relief (public domain), projected to Equal Earth by scripts/atlas/build_relief.py into a 5120 x 2492 lossless WebP (2.9 MB) of light and shadow that works over any look. It's held as a hardware bitmap and only the part in view is drawn.

The map itself: the sea, the globe's edge and a 30-degree grid (15 closer in); a coast halo; atlas lettering (spaced serif capitals on a soft halo, oceans and seas in italics, capitals as rings); the picked country glows and the rest dim; subdivisions dashed; a scale bar for the middle of the view and the data's credit in the corners.

Upright, the map takes the top half edge to edge and a card the rest: the picked country's (facts as tiles, neighbours as pills, talk, quiz, its page), or the world's (search, your places, the quizzes). Sideways, beside the map.

Tests: whole-number populations, latitude back from the map's y, the scale bar's distances, the relief's size and shape, and every sea named over water.

## SlothLlama 1.34.2 — 2026-11-20

**The bottom row on one line**

Arrange is an icon at the end of the row instead of a link of its own, so Chats, Personas, Models with the model's name, the Library and Notes fit on one line upright. Where even that doesn't fit (the right-hand page in landscape), Models shows just the model's name beside its chip icon.

Know's tiles size short lines ("2 to read · 2 min") to stay on one line, with a little less padding beside the icon.

## SlothLlama 1.34.1 — 2026-11-20

**The Atlas opens; no line under The Sloth Express**

The map never opened: Natural Earth gives Somalia's population as 10192317.3, and a fraction where a whole number belongs stopped the countries file from reading at all. The data now has 10192317, the build script rounds populations (and makes the other counts whole), and if the map's data ever fails to open the Atlas says why instead of waiting.

Home: The Sloth Express's tile has no line under its name; the unread count stays on its icon. The motto stays on the paper's masthead.

## SlothLlama 1.34.0 — 2026-11-20

**Home without repeats, a tidier Sloth Express**

Home: the Today row is gone. What needs you lights up its own place: unread news as a count on The Sloth Express, a catch on SlothLobster, cards due on Flashcards, tickets to mark on SlothDesk. Calm things (backup saved, nothing new from the Lobster) share one quiet line under the hello, red if the backup failed. Know's tiles put the icon beside the name, with widths that follow the names when equal ones don't fit, so Home fits upright without scrolling. The Sloth Express's line on Home is its motto.

The Sloth Express: a masthead with the motto and the dateline between rules; a contents bar that stays in view, with unread counts, the part you're in picked and a tap to jump; "Mark read" per section; hairlines between stories; read stories fold to their title; the sections come before the desk and the corners upright. The top bar names the edition rather than repeating the paper's name.

## SlothLlama 1.33.0 — 2026-11-20

**Atlas, places in what you read, a one-screen Home**

- Atlas
- A world map kept on the tablet, from Natural Earth (public domain) with flag-icons' flags (MIT), built into assets/atlas by scripts/atlas/build_atlas.py. Equal Earth projection; borders de facto.
- Pinch, drag, double-tap; tap a country for its card: flag, English name always and its names in the tutors' languages, capital (or main city), subdivisions drawn inside it, neighbours by land (parts of the same sovereign apart), local time from its zone, Natural Earth's population estimate, and an area worked out from the borders.
- Country page: its own subdivision map and list (Natural Earth's Pinyin for China's provinces), neighbours to hop to, today's stories and your books set there, and the tutor of its language to talk about it with.
- Map labels in English or a tutor's language; a white map of its own.
- Search across countries, capitals, cities and provinces in any of those languages; quizzes on flags and capitals by region and on a country's subdivisions, with the missed ones again.

- Places in what you read
- PlaceFinder finds the places a text names (countries, capitals, big cities, the provinces of large countries; Chinese and Japanese names too).
- The edition marks each story's place ("Guangdong ›"); the Reader lists an article's places; "Your places" pins today's stories and your books.

- Home
- Today shows tiles only for what needs you; calm things share one line.
- Know and Do are one row each (up to four tiles): Know is SlothBooks, The Sloth Express, Atlas, Later; Notes joins the quiet row at the bottom. Later was left off Home in 1.32 when the edition tile took its place.

Also in this release: fix the build.

## SlothLlama 1.32.0 · SlothLobster 1.8.0 — 2026-11-20

**The Sloth Express**

The morning brief becomes an edition. SlothLlama sends the Lobster a plan (an "edition" order: times, sections from feeds, news searches or a page that lists stories, top stories, words to lift or mute, language corners); the Lobster makes the paper at those times and sends it back as an "edition" catch with a plain Markdown copy.

- Lobster 1.8
- Feeds: publication times, Google News outlets (and titles without their " - Outlet"), Hacker News's link lines turned into "points · comments"; per-language Google News editions.
- Edition.kt: the plan checked and capped; the edition due at the latest time passed today; muted/lifted words; stories two or more outlets carry as top stories; pages without a feed read for their article links (Easy Mandarin News); corner stories read whole, Pinyin printed beside characters taken out, the source's English kept per paragraph. Square brackets no longer break brief links.
- While the plan is on it replaces the daily brief; Settings shows it.

- SlothLlama 1.32
- The Sloth Express page: masthead, markets strip worked out from SlothDesk's prices, top stories and sections (tap to mark read, + to have the Lobster fetch to Later), the desk, language corners; two pages side by side when wide. Listen reads it aloud offline, corners in their own language. Archive of 30 days with read marks.
- Corner stories: Pinyin/Jyutping over each word, 简/繁 word by word, tap a word to look it up, English line by line when the source gives it, key words from the dictionary and word lists by your level (HSK for Mandarin, Core words for French) to add to Flashcards, and the language's partner to talk it over with.
- The desk: any persona can be seated (the Trader to start); its notes are written in a chat from a card of headlines and prices and kept on the edition with "Keep on today's desk".
- Edition settings: times, weekends, length, sections (tap to swap), top stories, lift/mute words, corners (sources, topic, count, on/off), desk personas; sent sealed through the mailbox, refused if too long rather than cut short. Settings are in backups.
- Home: Today shows the edition's unread count and lead story; a Know tile.
- SlothBooks: a hairline and fade where the books scroll under the shelf controls (the cut-off look in cover view).

## SlothLlama 1.31.0 · SlothLobster 1.7.0 — 2026-11-20

**Real covers through the Lobster**

- New "covers" order (sent only from SlothBooks): titles and authors, tab-separated, split into orders under 4,000 characters.
- SlothLobster 1.7 looks each book up on Open Library (search, then covers by id) and Google Books, one a second, re-draws each picture as a JPEG of at most 300x450 and sends batches of 20 as "covers" catches. No copy is kept on its own shelf; old Lobsters say to update.
- SlothLlama takes covers catches straight out of the mailbox, re-draws every picture again before keeping it (JPEG/PNG/WebP, sane sizes only), and never replaces a photo you chose or a file's own cover.
- SlothBooks: Find covers for the shelf (menu), and Change cover on each card: where it came from, up to three choices from the Lobster, a photo of your copy (system photo picker, no permission), or back to the made cover. Covers stay on the tablet, not in backups.
- Mailbox format documented. Tests for both apps.

## SlothLlama 1.30.0 — 2026-11-20

**Shelves of your own, grouping, covers and grids**

- Shelves: the default ones (All, Reading, Up next, To read, Read, Reference) can't be removed; make your own with + New shelf, rename or remove them (books stay), and put a book on any from its card.
- Group by author (A-Z strip, pinned headers), genre, topic (History split by region and period; your own topic wins), series, era, language or region.
- Author stacks (4+ books) open in place; copies of one book (an illustrated edition, a translation) are one row, listed on the card.
- Reference: courses, cookbooks and guides move out of To read, on import and once for shelves brought in with 1.29.
- Views: list, small covers, large covers (remembered).
- Covers: a PDF's first page or an EPUB's own cover, re-drawn and kept as small JPEGs in private storage; otherwise a made cover (title and author in serif on a colour by genre).
- An unreadable shelf file is set aside, never written over.
- Version 1.30.0 (37). Tests with made-up books.

## SlothLlama 1.29.0 — 2026-11-20

**SlothBooks, the Librarian, and papers kept on the tablet**

- SlothBooks (Home > Know, in the Library's place): Shelf, Papers and Insights tabs. Bring in a spreadsheet once (.xlsx or .csv, read on the tablet without any library; columns found by name, ISBNs and links left out), then add books in the app. Every book starts unread.
- A card per book: the catalogue (Edit details), your reading (status with dates, progress and "up to", reading language, copy, rating, mood/pace tags, why now, verdict, quotes), a gist marked with its source and folded while you read a novel, books it goes with, recall. Series and cycles keep their order; Up next is a queue.
- The Librarian persona: book club that keeps to your progress, gist cards saved to the book from the chat, quizzes, and picks from your unread shelf worked out in code. A default favourite.
- Papers: a PDF the Lobster fetches is saved in Documents/SlothBooks/Papers (EPUBs in .../Books) and gets a card; Add a PDF and Share > Keep in SlothBooks do the same. PDFs open in a built-in viewer (Android's PdfRenderer) and are indexed in the Library.
- Insights: read counts, series progress, eras, languages, regions.
- The Library moves to Home's bottom row; saved Know orders carry over.
- Shelf in backups. Version 1.29.0 (36). Tests with made-up books.

## SlothLlama 1.28.0 — 2026-11-19

**Home as two pages, favourites, arrange, white reader page**

- Home: one page upright, two sideways (tablet landscape, an open foldable held sideways). Left page is now (hello, Continue / New chat, Today, A little Chinese); right page is places (Favourites, Learn, Know, Do, the quiet row). Each page spreads over one screen and only scrolls if it can't fit.
- Today's cards are filled (status); Know and Do tiles are outlined (places).
- Favourite personas: a star in Personas, chips on Home, a Favourites section first in Personas. Long-press a tutor chip for a drill.
- Arrange: tap a tile, then the one to swap it with, within Favourites, Know or Do. Order saved in Home prefs; new tiles keep their place.
- Reader: a white page toggle, remembered, with dark status-bar icons.
- Docs: README and DESIGN.md Home rules. Version 1.28.0 (35).

## SlothLlama 1.27.0 — 2026-11-19

**One SlothDesk, and Home by Learn / Know / Do**

- SlothDesk takes in the Trading book: three tabs, Strategies, Ideas, Calculators, as plain text tabs with a moss underline (no filled pill for navigation). A Trader card saved from a chat opens SlothDesk on the Ideas tab, in the editor. The separate page is gone.
- Calculators: results live beside the inputs on a wide screen; 1W–1Y tenor buttons; the USD rate starts from the 3-month T-bill (and USD/JPY from its close) in SlothDesk's prices until you type your own, with where it came from underneath; inputs kept between visits (trading_inputs, this tablet only); one-line fields a fixed 48 dp with a smaller hint, so side-by-side fields line up.
- Home follows the three pillars: Today, then Learn (tutor chips, then Core words, Flashcards and Dictionary as quiet links), Know (Library, Notes, Later) and Do (SlothDesk, the Lobster, Ourjong) as tiles three a row on a tablet, and a last row of Chats, Personas, Models. Two rows shorter, so portrait fits one screen on the Y700. SlothDesk's tile says when ideas are due.
- DESIGN.md: navigation and chips, and the Home layout.

## SlothLlama 1.26.0 — 2026-11-19

**The Trading book (idea book and desk calculators)**

- Idea book: trade ideas written before they play out. The thesis, levels, "wrong if" and conviction are fixed once saved; dated notes are added after; a review closes each idea (right / wrong / mixed / no call, right for the reason given or not, exit and R, what happened, the lesson). Shows open and due ideas, hit rate, average R and calibration by conviction. Saved in trading/ideas.json and in backups (BackupContents.trading).
- A Trader reply with an idea card gets a bookmark action that opens the card in the editor (IdeaCard parses "Instrument: … Wrong if: …"), to make it yours before saving.
- Calculators, all in MetalsMath (unit tested): metal forwards from rate and lease, implied swap and lease from a quoted forward or EFP; metal in another currency through the FX swap (from rates or swap points) and its swap rate there; local per gram / tael / tola against London; weights and fineness; positions, P&L and contract counts.
- "Ask the Trader" sends an idea to be challenged or reviewed, or a calculator's numbers to be explained as they are. Home "Trading book" (with ideas due), SlothDesk's menu.

## SlothLlama 1.25.1 — 2026-11-19

**A Trader persona, and Cantonese read only in Cantonese**

- Cantonese no longer falls back to Mandarin. An engine without a Cantonese voice answers "Chinese (Hong Kong)" with its Mandarin one; now a voice is picked by what it really speaks (VoiceChoice), Cantonese needs a yue / zh-HK voice or at least a country match, and without one the app says how to add a voice instead of reading in Mandarin. Mandarin is never read by a Cantonese voice either. Voices that need the network are never picked by name, so text isn't sent off the tablet to be spoken.
- Trader: a built-in persona, a senior precious-metals sales trader who coaches. It reads news under five headings (what happened, why it matters, priced in or a surprise, clients, the other side), writes trade ideas as cards, and plays clients for pitch practice. It never works out prices, forwards, swap points or P&L itself.
- "Read it like a trader" in Share to SlothLlama, "Ask the trader" in the reader, and SlothDesk's "Ask about this" open a chat with the Trader (LaunchRequest.Shared.personaId).

## SlothLlama 1.25.0 — 2026-11-19

**Core words**

The most-used words of Mandarin (2,500), Cantonese (1,500) and French (1,575), ranked by frequency and sorted by part of speech, as reference lists with a card per word. No drills.

- Lists: Mandarin from complete-hsk-vocabulary (ranks, HSK 3.0 levels, measure words) with CC-CEDICT meanings and hand-picked readings; Cantonese from the Hong Kong Cantonese Corpus with its counts and Jyutping, glosses written for about 600 words; French ranked by wordfreq over a curated lemma list. Built by scripts/core_words/ (sources pinned in SOURCES.md, read as data only) and committed as assets/core/*.json.
- Page: Home -> Core words. Language tabs, part-of-speech and top-100/500/1,000/2,000 filters, new/learning/known marks (settings file core_words, in backups), search by any inflected form, Pinyin, Jyutping or English, and a coverage line for your known words. Two panes on wide screens.
- Card: reading, Listen and Practise, gloss, mark, Add to flashcards, Ask the teacher (opens the language's tutor with the question in the box, unsent). French verbs in every tense, noun gender and plural, adjective forms; Mandarin measure words and other readings; notes with examples for about 110 little words.
- FrenchConjugator.kt ports the Python engine; a unit test checks all 422 listed verbs against its output.

## SlothLlama 1.24.0 · SlothLobster 1.6.0 — 2026-11-19

**Later, a read-it-later shelf**

Save for later: in any app, share a link and pick "Save for later" (a SlothLobster share target with no screen). The Lobster fetches a clean copy and sends it as a catch of kind "later"; SlothLlama moves it straight onto the Later shelf instead of the catch. Only https links to public sites, at most 30 an hour, each logged with the app it came from. A page that can't be read still arrives, with why and the link. No notification per article. SlothLlama's own Lobster page and the Reader's link menu can send to Later too.

The shelf lives in the Reader: a Later tab (the default when there's something to read) with minutes to read, a progress bar, To read and Archive, favourites, Done at the end of an article, a copy to the Library (searchable by meaning), Delete. Home gets a Later tile ("3 to read · 18 min"); Dictionary moves to the row below.

Read aloud: any text in the Reader, with the tablet's own offline voices (Chinese and Japanese paragraphs get theirs), pause, speed and the page following along. The engine starts only when asked.

Stored as files on the tablet (no database change) and included in backups. Mailbox doc updated: deliver "later", catch kind "later".

## SlothLlama 1.23.0 — 2026-11-19

**A calmer Home**

Colour now means "needs you": cards due, a new catch, tickets to mark, a problem. A saved backup or marked tickets are grey with a small green dot, and when nothing needs you Today folds into one line ("All caught up · backup saved yesterday"). Today's tiles are slim: the value and its name on one line, then a live detail.

Tutors show the languages practised in the last two weeks (the first two until there are some); the rest fold into a "+N" chip. Their marks are outlined, filled only for a language practised today. The week's dots sit beside the label with "n of 7".

No chevrons on tiles, and second lines only when they carry live information. The idiom shows its literal sense without a tap. The design kit says so too.

## SlothLlama 1.22.1 — 2026-11-19

**The Ourjong tile finds Ourjong Dev**

Home looked only for app.ourjong; the dev build installs as app.ourjong.debug. It now opens whichever is there, release first. The manifest's package query lists both (still no permissions).

## SlothLlama 1.22.0 — 2026-11-19

**Personas, the Lobster page and SlothDesk, redesigned**

Built from the approved mockups, under one design kit (docs/DESIGN.md):

Personas: a grid of tiles grouped by language with the language's own name (普通话, 廣東話 …), partner first, then the assistants and a dashed "your own persona" tile. Each tile has a script mark (普, 粤, 师), its level and when you last chatted, Voice on, and its model only when it isn't the usual one. A tap chats; ⋯ customizes, picks a model, deletes. A strip at the top names the model they all use, with Change.

Lobster page: a slim coral status line; pausing and pairing move into ⋯. A calmer order box with a coral Send and "How to ask · Draft it in a chat" beneath. The newest catch is a hero card (serif headline, its first headlines, Read); the rest are rows with a kind mark and ⋯ to file or dismiss.

SlothDesk: one line for the prices (Update now; schedule and import in ⋯). Tonight's tickets as a table with gate dots and a ring to mark each one followed or not, plus "Mark all followed". One strategy in full with a taller chart (held-out years shaded) and four figures in fixed-width digits; the others as rows that open in its place.

## Unnumbered changes — 2026-11-19

### Home: room to breathe (2026-11-19)

The page had grown past one screen, so "spread over the height" squeezed every gap to nothing. Sections now keep at least 32 dp between them and still spread out when they fit; labels sit 14 dp above their content.

Today fits four across when there's room (two by two otherwise), with tiles sharing a height and the Lobster's headline allowed two lines. The hello no longer repeats what Today shows (the catch, cards due); it keeps birthdays, festivals and the turning season. A little more air in the date lines, the hello and the daily card.

## SlothLlama 1.21.0 — 2026-11-19

**Home's small touches, each one yours to switch**

Under the date, a faint almanac line: today's festival or solar term (the 24 jieqi from the Sun's position, in China's time) or the next one, the New Year countdown in its last two months, and the Sun's sign. The double hour follows the lunar date; a tap on the date opens the almanac.

A hello with your name that notices the day (birthday, festival, the season turning, the Lobster's catch, cards due), a hello in Mandarin or Cantonese that speaks when tapped, and sloth moods (coffee, sleepy z's, a lantern, coral for a catch).

A little Chinese: a word of the day (Mandarin and Cantonese in turn) to hear, keep as a flashcard or ask the teacher about, and an idiom with its story. Practice dots for the week and "last practised" on each tutor; long-press a tutor (or its menu) for a five-minute drill.

SlothDesk's fresh tickets in Today and a SlothDesk tile, the Lobster's top headline on its tile, and an Ourjong tile (package query only, no permission). Settings -> Home turns each touch on or off; the "home" settings file is in backups. No schema change: two read-only queries.

## SlothLlama 1.20.0 — 2026-11-19

**How to ask the Lobster, a tidier catch**

- How to ask (under the Lobster page's order box, hidden until opened): how the Lobster works without a model, a rule and tappable examples for each kind, and Draft it in a chat, which has SlothLlama shape a rough idea into a well-formed order.
- Ask is no longer offered (the Lobster runs it as Research).
- Messages and alerts show only Read and Dismiss; previews show plain text without Markdown marks or a repeated title.
- Orders brought back more than a day ago fold into "Done earlier".
- Tests for previews and tips. SlothLlama 1.20.0.

## SlothLobster 1.5.0 — 2026-11-19

**Ask runs as Research, better topic briefs**

- No model, by design: an Ask order is researched and SlothLlama answers from the sources, instead of a "no brain" message.
- An order kind this version doesn't know gets an "update the SlothLobster" message.
- Topic briefs search on key words: "updates", "top news", "prices", "etc." and the like are dropped (quoted phrases and OR are kept), and only the last two days' stories come back.
- Orders screen hints for Ask and Brief. Tests for the brief search.
- SlothLobster 1.5.0.

## Unnumbered changes — 2026-11-19

### Keep clear of the taskbar, and a Full screen option (2026-11-19)

- SlothLlama: every page now sits above the navigation bar and a tablet's taskbar, so snackbars and bottom buttons (SlothDesk, the Lobster page, the Reader) are no longer hidden behind it.
- Both apps: Settings -> Full screen hides the status bar and the taskbar, as Ourjong does; a swipe in from the edge shows them for a moment. SlothLlama: Settings -> Appearance; SlothLobster: Settings -> Look.
- SlothLlama 1.19.1, SlothLobster 1.4.1.

## SlothLobster 1.4.0 — 2026-11-19

**Prices for SlothDesk**

- A Prices order: SlothLlama's SlothDesk names the series it needs (GLD SLV USDJPY DTB3 JP3M GVZ) and the Lobster brings back a slothdesk-prices file as a sealed catch of kind "prices", once or every day ("every day at 18:30").
- ETFs and USD/JPY from Tiingo (adjusted daily open and close) with your own free key; the T-bill and Japan's 3-month rate from FRED and gold's volatility index from Cboe, no key needed. Without a key, USD/JPY falls back to FRED's daily noon rate.
- Settings -> Market data: the Tiingo key is sealed by its own Android Keystore key, sent only in a header (never in a link or the Log) and wiped from the clipboard once saved.
- Web.get can send headers; KeyVault can hold more than one secret.
- The prices file format is in docs/LOBSTER_MAILBOX.md.
- Tests for reading Prices orders. SlothLobster 1.4.0.

Also in this release: fix the build (Prices in the Orders screen).

## SlothLlama 1.19.0 — 2026-11-19

**SlothDesk**

- SlothDesk (Home -> SlothDesk): the four starter strategies (gold trend with a GVZ filter, gold/silver ratio, USD/JPY carry, modelled GLD covered call) run on the tablet with a Kotlin port of the Colab engine (slothdesk.py 0.6). Unit tests pin it to Colab's numbers on shared synthetic data.
- Per strategy: held-out years against buy-and-hold and against buy-and-hold at the same risk, costs doubled, the deflated Sharpe ratio (every setting tried is logged), the track record needed, a reshuffled-history range, why positions closed, and six gates.
- Tonight's tickets with a drawdown guardrail and a stale-data warning, and a paper journal (followed or not, and which slip) that feeds the sixth gate. Settings can be nudged within bounds; a nearby- settings check runs on the in-sample years only.
- Prices from the Lobster (once, or every evening or morning) or a prices file from Colab; every row is checked before use. A Prices catch opens SlothDesk instead of being filed.
- Ask about this attaches the report to a chat, which explains it; the numbers are always worked out in code. Nothing reaches a broker.
- The Desk's journal, trials and settings go into backups.
- SlothLlama 1.19.0.

## SlothLlama 1.18.0 — 2026-11-19

**The Reader**

- A Reader for the Lobster's catch (briefs, fetched pages, research), Library documents and notes: headings, lists, quotes and links laid out for reading, text size A-/A+, find in text, and it reopens where you stopped.
- Links never open: tap one to send the Lobster a Fetch order, or pick several headlines with + and send them together.
- Press and hold a paragraph to save it to Notes, or ask a new chat to explain, simplify, translate or sum it up. The passage goes along as an attachment, so web text stays reference material.
- Share as Markdown. Catch items can be filed or dismissed from the Reader.
- On a wide screen the catch, Library and Notes sit beside the text.
- Read buttons on catch cards and note cards; tap a Library document to read it. LibraryStore.fullText rebuilds a document from its passages; no schema change.
- Unit tests for the reader's text handling. SlothLlama 1.18.0.

## SlothLobster 1.3.0 — 2026-11-18

**White and OLED themes, a new Deck, better research pages**

- Themes: OLED black and white (or match the tablet), Settings → Look. All colours come from one theme (SeaColors); text is at least 4.5:1 in both, with a deeper coral for white. System bar icons follow the theme.
- Coral is kept for Send, new things and progress; "awake" is sea teal and problems a soft red. Chips use a coral tint instead of a solid fill.
- Rail: a gear for Settings (the old rays read as brightness), labelled, and a thin coral mark for the chosen tab instead of a filled pill.
- Deck, on one page: a status line with Pause; a New order box with a preview of the searches research will run; Today tiles (brought back, watches changed, the next brief, search engines answering); the job in hand with progress and Send now; Coming up (brief, watch checks, repeating orders); Brought back today. "$0 spent" is gone.
- Research reads the best pages across all its searches (Picks): engine order first, then title match, original and reference sources over answer farms, paywalled document sites and index pages; one page per site; tracking parameters don't make a page new; Wikipedia isn't read twice.
- Repeats.next works out when a repeat or the brief next runs.
- Tests for both. SlothLobster 1.3.0.

## Unnumbered changes — 2026-11-18

### Home fits on one screen (2026-11-18)

The portrait home spreads its sections over the screen's height instead of running past it, and only scrolls when it truly can't fit (very large text, split screen). Cards, chips and tiles are a little more compact, and the recent chats list is gone from landscape (Chats has them). SlothLlama 1.17.1.

### Home redesign and moss-green accent (2026-11-18)

- Accent is moss green on OLED black (deep moss in the light theme), with slightly green neutrals; faint text now passes 4.5:1. Coral is kept for SlothLobster things.
- Home: search and settings at the top; Continue (with when) and New chat, the page's one filled action; a Today strip (flashcards due, the Lobster's catch and status, the weekly backup); tutors one chip per language with their roles, marked by script or code instead of flags; your things with live status; Chats, Personas and Models in a quiet row.
- Touch targets at least 48 dp; headings marked for TalkBack.
- SlothLlama 1.17.0.

### Release 2: memory of you, search by meaning (2026-11-18)

- Memory: "remember that …", "forget that …" and "what do you remember about me?" in any chat; Settings → Memory to add, edit or delete. Only what the user adds is kept (the existing user_memories table, so no database change). Memories go with messages as background: all of them while few, otherwise the closest to the question. Included in backups.
- Search by meaning: import EmbeddingGemma (GGUF) once in the Library. A separate CPU-only embedding model in the llama.cpp bridge gives each passage a vector in the background, pausing while a reply is written. Library search merges word search (BM25) with meaning (reciprocal rank fusion); passages found only by meaning must pass a similarity floor.
- Embedding models no longer show up as chat models.
- SlothLlama 1.16.0.

### Fix the build: name clash in SettingsViewModel (2026-11-18)

Inside the view model, `app` is the Application, so full names starting with app.localmind… didn't resolve. Use imports instead.

### Release 1: FSRS flashcards, weekly backups, Diagnostics, Obtainium releases (2026-11-18)

- Flashcards now use FSRS-5 (default parameters, 90% retention) instead of SM-2. The memory state lives in the card's unused level column, so there's no database change; SM-2 cards carry over from their interval and ease.
- Back up every week: an encrypted backup into a chosen folder, newest four kept, password wrapped by the Android Keystore, written under a temporary name so a failure never costs the last good one. A failed run notifies.
- Backups list model and Library file names; a restore shows what to import again.
- Diagnostics in both apps: crash notes kept in private storage and a report (version, device, memory, battery setting, recent problems) to copy.
- Both workflows publish signed sloth-terminal builds as GitHub releases for Obtainium, from a separate job that alone can write to the repository.
- SlothLlama 1.15.0, SlothLobster 1.2.0.

## SlothLobster 1.1.0 — 2026-11-18

**Narrower watches, repeating orders, multi-search research, better briefs, reader**

- Renamed to SlothLobster (one word) in both apps; SlothLlama also takes "slothlobster: …"
- Watch only one part of a page (pick a heading) and/or only lines with chosen words; orders like "watch <link> for Berlin, remote" set the words
- Repeating research and briefs: every day or every week at a time, from the Orders tab or from SlothLlama ("every Monday at 7 …"); listed under Orders → Repeating
- Research takes several searches (extra lines, or the order's new optional "queries"), never reading the same site twice
- Briefs arranged by feed group ("# F1" lines), feeds importable from a news reader's OPML file, and no headline sent twice
- Search: Brave and Mojeek join DuckDuckGo and Bing; failing engines go last and the Log and Settings say so
- Everything brought back is kept to read in full in the app, with tappable sources
- Unit tests for the new parsing (watch parts and words, repeat rules, searches, feeds, results)

## Unnumbered changes — 2026-11-18

### Security: pinned build steps, read-only builds, safer pairing code, no replayed orders (2026-11-18)

- Both workflows: every third-party action pinned to an exact commit (a moved or hijacked tag can't swap in code that would see the signing key), and the builds' GitHub token is read-only
- SlothLlama's build no longer falls back to downloading unverified SDK tools
- SlothLlama marks the copied pairing code sensitive (hidden from the clipboard preview and keyboard suggestions); the Lobster wipes it from the clipboard once pasted
- The Lobster ignores orders it has taken before and orders older than 14 days

### Sloth Lobster: fix the FlowRow import so the app compiles (2026-11-18)

## SlothLobster 1.0.0 — 2026-11-18

**SlothLlama's sister app, the one that goes online**

A separate app in lobster-app/ (its own Gradle build and workflow, so SlothLlama's APK never carries network code). A sloth riding a lobster, OLED black with a coral accent, for phone and tablet (bottom tabs on a phone; a rail and two panes on the tablet).

- Mailbox: pairs with SlothLlama's code (kept wrapped by the Android Keystore), takes orders from the shared folder, sends back sealed catch, writes the heartbeat every minute, honours STOP
- Free jobs, no model: research (Wikipedia plus DuckDuckGo or Bing, 5 to 9 sources gathered for SlothLlama to answer from), fetch (page text, PDF or EPUB), watch (pages or news topics, alerts on change), brief (daily headlines from feeds, or a topic)
- "Ask" needs a model, which is off: the Lobster tells SlothLlama and suggests Research
- Deck, Orders, Watch, Log and Settings screens; share a link to it from any app
- HTTPS only, no addresses on your own network, pages read as text only, no backups
- Stays awake with a quiet notification, or checks every 15 minutes
- Unit tests for the mailbox format, link safety, search parsing, page reading, feeds and diffs

## Unnumbered changes — 2026-11-17 to 2026-11-18

### Tighten: tests, offline check, previews, one memory, safer key (2026-11-18)

- Tests: unit tests for the calculator, units, time zones and dates, the tool router (timers, alarms, notes, Lobster orders, and sentences that must not trigger anything), the library/tool message blocks, search words, passages and the mailbox encryption. CI runs them in their own job beside the build; a failure is flagged without holding back the APK.
- Offline promise checked on every build: CI fails if the finished APK asks for any network permission.
- Dead code and libraries out: the unused cloud-model hook, the old vector store and source validator (and their tests), OkHttp and security-crypto. The chat database is untouched.
- Tool preview: while you type, a faint line above the box shows what the tools would do ("Will set a 10 min timer", "12 × 7.5 = 90", "Will send this to the Lobster"). Nothing runs until you send.
- One memory: the library search (and so the library switch in chats) also finds your notes, which come first when they clearly match.
- "What's the date in 100 days" is a date sum, not today's date.
- Lobster: the mailbox key is wrapped by the Android Keystore (an older plain key is moved over); a check every 15 minutes (a folder read, no network) sends a quiet notification when the Lobster brings something back, and opens its page; notifications are asked for when it's set up.
- README: the vision, three pillars, design rules (emoji) and guarantees.

Version 1.14.0 (17).

### Share to SlothLlama, and the Sloth Lobster mailbox (2026-11-18)

Share to SlothLlama: text, links, photos, PDFs and books shared from any app open a small sheet with what fits: explain, summarize, translate, read or translate a photo's text, save to Notes, add to the Library, or send a link to the Lobster. Chats open with the content attached and the request in the box (a tutor chat switches to the general assistant); nothing is sent until you tap send. Files are read while the share still grants access.

Sloth Lobster mailbox: SlothLlama stays offline and shares only a folder with the Lobster, a separate app that goes online. orders/, catch/, status.lobster and STOP; every file is AES-256-GCM encrypted with a key only the two apps hold (pairing code on the Lobster page; not in backups). The Lobster page (Settings → Sloth Lobster; on Home and in the chat list once switched on) sets up the folder, sends research/fetch/watch/brief orders, shows whether the Lobster is awake, pauses it, and lists the catch to file in the Library, Notes or a chat. "Ask the lobster to …" in a chat sends an order too. docs/LOBSTER_MAILBOX.md is the contract for the Lobster app.

Version 1.13.0 (16).

### Flags, a little whimsy, better chat chips, faster CI builds (2026-11-18)

- Home: tutor chips show the language's flag (Mandarin follows the Chinese setting: 🇹🇼 for traditional, 🇨🇳 otherwise) instead of a badge that rendered blank, and tell partners and teachers apart.
- The hello on Home and the start page ends with one small emoji for the time of day; "Saved to Notes 📝" and "Added to your library 📚".
- Chips above the message box have icons and fit the persona: tutors get Correct me, Say it naturally, Translate, Simpler, then the language's own (Pinyin/Jyutping and Characters, Furigana and polite/casual, German cases, verbs and tu/vous, du/Sie, tú/usted, tu/Lei), then practice (Quiz me, Your turn, Grammar, New words, Role-play). Assistants get Simpler, Shorter, Examples, Step by step, Pros & cons, Go deeper, Table, As an email, Ask me, In Chinese, and Explain the code after code. "Save to Notes" keeps the last reply without sending anything.
- CI: llama.cpp is compiled through ccache and the cache kept between builds; Gradle's cache is saved from this branch too; the dictionary is reused; a newer push cancels a build still running.

Version 1.12.1 (15).

### Offline tools: sums, units, clock, dates, timers, notes, calendar (2026-11-17)

When a message asks for it, the app works the answer out on the tablet before the model replies, and sends the exact result with the question in a <tools> block (shown as chips on the message; later turns keep only the one-line result, so nothing is re-read):

- calculator: + − × ÷ ^ % n! roots, logs, trig in degrees, "18% of 2,450", "12 times 7.5" (ranges like 9-5 and 24/7 are left alone)
- units: length, weight, US kitchen volumes, temperature, speed, area, data, time; "how many cups in a litre"
- clock: the time in ~150 cities and countries, converting a time between them, time differences
- dates: days until / between dates, weekday of a date, N days from today
- timers and alarms, set in the tablet's clock app
- notes: "take a note: …", "show my notes", "what did I note about …", plus a Notes page (kept in preferences, so they go into backups)
- calendar: read only, switched on in Settings → Assistant
- the Chinese dictionary, and "look up … in my library / Wikipedia"

Settings → Assistant → Offline tools (on); tutors use them only when "Tools in tutor chats too" is on. Version 1.12.0 (14).

### Private library: books, documents and offline Wikipedia (2026-11-17)

Library (Home tile and chat list) indexes PDF, EPUB, HTML and text files on the tablet: they are cut into passages under their headings and put in an FTS4 index of search words (accent-folded Latin words; Chinese and Japanese as characters and character pairs, Chinese folded to simplified). Kiwix .zim files (offline Wikipedia) are read in place with libkiwix 2.7.0: title suggestions first, then full-text search, and the article's opening plus its best-matching paragraphs.

In a chat, the book button next to + sends each question with the best passages (BM25 ranking, at most three per document, about 1,500 tokens), in a <library> block the reply cites as [1], [2]. The user's message shows a "From your library" chip that opens to the passages. Earlier lookups are only named in the history the model reads, so the chat doesn't fill up and llama.cpp doesn't have to re-read it. Items can be switched off or removed, and the Library screen has a test search (side by side in landscape).

Version 1.11.0 (13).

### Japanese, French, German, Spanish and Italian tutors (2026-11-17)

- Tutors:
- Five conversation partners (日 Fr De Es It) built from one template: natural speech in the language, ✏️ corrections, ⭐ new words in the flashcard format, lessons on request.
- Settings → Tutors: the learner's level per language (Beginner, A2, B1–B2, C1, Fluent), for all seven languages including Mandarin and Cantonese (the levels used to be constants in the code). TutorRules puts the level and a matching reply format into the prompt: EN and Romaji lines up to B2, natural replies only from C1. Levels are part of backups; nothing personal is in the repository.

- Listening (sherpa-onnx, offline):
- Whisper Small joins SenseVoice: Models → "Voice input: European languages" imports the encoder, decoder and tokens (validated: ONNX header, sizes, 40k+ tokens).
- The transcriber picks per language: SenseVoice for zh/yue/ja/en/ko (faster, better at them), Whisper for fr/de/es/it and as a fallback; messages name the model that's missing.

- Everything that assumed Chinese now handles the others:
- Read-aloud and hands-free speak the right lines: Chinese as before; Japanese lines without romaji or English; for European languages the lines above each "EN:" translation.
- Repeat-after-me scores characters (Chinese; Japanese with kana folded) or words (others, ignoring capitals and accents), with words spaced in the result.
- Flashcards: five more languages; ⭐ and word-list words are picked up in letters too; the pronunciation field is optional where no romanization is used.
- Save-words and practise buttons show for every tutor (not only when a reply has Chinese) and no longer for the general assistant.
- The Chinese dictionary (tap to look up, reading checks) stays with the Chinese tutors and the general assistant.

versionName 1.10.0 (versionCode 12).

### Home page and landscape layouts (2026-11-17)

Home page (the new default on a fresh start; Settings → Appearance → Open on the Home page): the time and today in Chinese, a sloth hello, Continue and New chat, a chip for every tutor (so new tutors appear by themselves), shortcuts (Flashcards with what's due, Dictionary, Chats, Personas, Models with the loaded model, Settings) and recent chats. Two columns when the screen is wide, one otherwise.

Navigation now keeps a small back stack (saved as one string so it survives rotation): screens open on top of each other, Back returns to where you came from, from the chat Back goes Home, and from Home it leaves. "Home" is the first row of the menu.

- Landscape (840 dp and wider; a Y700 sideways is about 1,280 dp):
- Chat: the chat list stays open on the left (320 dp) with the chat beside it; the top-left button becomes Home. The slide-over drawer is portrait-only, and its open/close sync is skipped in landscape so it never animates a drawer that isn't there.
- Settings: sections in two columns.
- Models and Personas: cards in an adaptive grid (two side by side), status cards and headings full width.

versionName 1.9.0 (versionCode 11).

### Tutor replies: keep line breaks, correct readings from the dictionary, stop loops (2026-11-17)

- What the Cantonese tutor screenshot showed, and the fixes:
- Lines were run together: the Markdown parser joined a paragraph's lines with spaces, so 繁 / 简 / Jyutping / EN collapsed into one run. Single line breaks are kept now.
- Wrong Jyutping ("ngo5 lou5" for 你好, "geoi1 hau3" in 你今日好唔好): small models guess romanization. ReplyPolisher rewrites each Pinyin / Jyutping line from the Chinese line above it with the dictionary (longest-word matching), plus word-list readings and "嘅 (ge3)"-style glosses. Only the persona's language, and only when every character is in the dictionary; otherwise the model's text is kept.
- Identical 繁 and 简 lines (你好！ twice) become one "繁/简:" line.
- A reply stuck repeating a block ("繁：你好（nei5 hou5）" over and over) is stopped as soon as the block appears three times in a row, and the copies are trimmed. Such a reply doesn't offer Continue.
- Tutors were told they only see typed text, so they stop claiming to hear the learner's tones.

The engine records the polished reply in its chat mirror, so the next turn doesn't replay.

versionName 1.8.1 (versionCode 10).

### Settings: put the snackbar and backup dialogs back in SettingsScreen (2026-11-17)

Patch 1 inserted them into SettingRow by mistake, where snackbar, vm, saveBackup and backupDialog don't exist (compile error). The screen's root is now a Box so the snackbar can sit at the bottom.

### Photos and documents in chats (2026-11-17)

- Photos (vision):
- llama.cpp's libmtmd is built on its own (LLAMA_BUILD_MTMD, no video/ffmpeg) and linked into the JNI. loadProjector() loads a model's vision file (mmproj) the first time a photo is sent; processUserPromptWithImage() tokenizes the photo with the chat template and evaluates the chunks (M-RoPE positions handled by mtmd), then generation carries on as usual. Size is checked against the context before anything is decoded.
- Models: each GGUF card gets "Photos: Add / Remove". The mmproj is validated (GGUF header and general.architecture = "clip", read by a small metadata parser) and stored next to its model as mmproj-for-<model>.gguf, hidden from the model list. Importing an mmproj as a chat model is refused with an explanation.
- The photo picker (no permission) feeds a copy re-encoded without EXIF location, at most 1600 px, in private storage; the model gets 896 px RGB. Photos the chats no longer mention are cleaned up at start.
- Photo encoding uses the GPU when the model is on it, behind the same crash guard ("<model>#photos" falls back to the CPU on its own).
- The engine records a sent photo in its chat mirror as "[The learner shared a photo here.]", matching how history describes it, so follow-up questions reuse the cache (the model still sees the photo) instead of replaying without it.

- Documents:
- PDF (pdfbox-android, text of up to 40 pages; Bouncy Castle left out) or any text file (UTF-8/16, with GB18030 / Big5 fallback for older Chinese files), cut to ~2,600 tokens at a sentence boundary.
- Sent as reference material: the engine introduces it as data not to take instructions from and runs the existing prompt-injection sanitizer over it.

Both travel inside the message text (a Markdown image line and a <document> block), so there is no schema change and edits, search and backups keep working. Bubbles show a thumbnail and a document chip; titles use the typed text; editing keeps the attachments.

versionName 1.8.0 (versionCode 9).

### Offline dictionary, repeat-after-me, and hands-free conversation (2026-11-17)

- Dictionary (offline):
- CI builds an SQLite dictionary from CC-CEDICT (122k entries, CC BY-SA 4.0) with Jyutping for every entry from ToJyutping's data (BSD 2-Clause), plus 11k Cantonese words CC-CEDICT lacks. Both come from PyPI wheels pinned by SHA-256; scripts/build_dictionary.py reads them as data (no third-party code runs). The asset is copied to no-backup storage once per version.
- Tap any Chinese character in a reply: the longest word starting there opens in a sheet with characters in the chosen script, Pinyin (tone marks) and Jyutping, meanings, Listen, Practise, and save to flashcards. Contextual readings come out right (銀行 ngan4 hong4, 行人 hang4 jan4).
- Drawer → Dictionary: search by characters, by pinyin with or without tones, or by English, ranked so everyday words come first (eat → 食, 吃 before 餔).
- Settings → About → Dictionary sources shows the licence notices.

- Repeat after me:
- 🗣 under tutor replies (pick a sentence) or Practise in the dictionary. Listen reads it slowly; Say it records until you pause (energy-based endpointing against the room's noise), transcribes with SenseVoice, and colours each character heard / missed with a score.
- Alignment is a longest common subsequence after converting both sides to simplified, and a homophone the recogniser picked counts as the right sound (same pinyin/Jyutping).

- Hands-free conversation:
- Headset button in the composer: listen until a pause, send, read the reply aloud (waiting for TTS to finish via UtteranceProgressListener), listen again. Pauses after two silent turns; ■ stops it, letting a reply in progress finish as a normal stopped reply. Leaving the chat ends it. English personas are read in the tablet's own language.
- send() now goes through sendAndAwait(), so hands-free can wait for the finished reply.

versionName 1.7.0 (versionCode 8).

### GPU: run GGUF models on the Adreno GPU (llama.cpp OpenCL), with a crash guard (2026-11-17)

Build: CI prepares the Khronos OpenCL headers and ICD loader at pinned commits (scripts/fetch-opencl.sh checks each commit hash and the loader's SONAME) and builds llama.cpp with GGML_OPENCL and the Adreno-tuned kernels as a loadable backend (libggml-opencl.so). The loader is only linked against; packaging excludes it, so the tablet's own driver (/vendor/lib64/libOpenCL.so, via <uses-native-library>) is used. CI fails if the backend is missing from the APK or the loader slipped in. Local builds without the script stay CPU-only.

- Runtime:
- llama.cpp lists the GPU at start-up; Models shows it with a "Use the GPU" switch (on by default). Changing it reloads the model in memory.
- GPU loads offload every layer and warm up once, so the GPU sets itself up while "Loading" shows instead of during the first reply. CPU loads pass an empty device list, so nothing goes to the GPU, not even large batches.
- Compiled kernels are cached in the code cache (Android has no TMPDIR, so the backend would otherwise recompile every launch). The first GPU load says it takes about a minute.
- A model that won't fit on the GPU falls back to the CPU by itself.
- Crash guard: GPU drivers abort the process rather than throw. A marker is committed before the GPU load and again for the first reply, and removed when either ends in a way the app sees. If the app starts and finds it, that model goes on a CPU-only list; Models explains and offers "Try the GPU again". The setting lives in its own prefs file (it describes this tablet), so it isn't part of backups.
- Models → loaded card says GPU (Adreno 7xx) or CPU; the chat header shows the setup note.

versionName 1.6.0 (versionCode 7).

### Start page, backups, and a round of easy wins (2026-11-17)

Start page (shown on open and after New chat), in the spirit of Sloth Lobster's: the time, today in Chinese (weekday, lunar date and zodiac year from ICU's ChineseCalendar, in the chosen script), a sloth hello, tiles for Continue / Mandarin / Cantonese / Flashcards (n due), and the persona's suggestions. Offline by design, so the Chinese calendar takes the weather's place.

Backups (Settings → Backup): chats, messages, custom personas, flashcards and settings in one file; gzipped JSON, optionally sealed with AES-256-GCM (PBKDF2-HMAC-SHA256, 310k rounds, header as AAD so tampering is detected). Restore merges by id inside one transaction.

- Easy wins:
- Continue: replies that stop at the length limit are marked (errorCode note, no schema change) and get a Continue button.
- Speed and context under each reply ("18.2 tokens/s · 2,340 / 6,144 context"), and a note when older messages no longer fit. Speed now measures generation only.
- Drawer search across titles and message text (LIKE with escaping, debounced).
- Quick actions above the composer: Correct me / Quiz me / Simpler / Grammar / Role-play / New words for tutors; Simpler / Shorter / Examples / In Chinese otherwise.
- Home-screen shortcuts (Mandarin tutor, Cantonese tutor, Flashcards), published at runtime so they work for both app ids; launch requests generalised from Ask SlothLlama.
- Chinese character size (Settings → Chinese, 100–160%) with taller lines so nothing overlaps.
- Daily flashcard reminder (Settings → Flashcards, opt-in, POST_NOTIFICATIONS asked then): @HiltWorker on WorkManager, which now gets its configuration from the Application (the default initializer was removed but nothing replaced it).

versionName 1.5.0 (versionCode 6).

### Drawer: long model status no longer squeezes "Models" into one letter per line (2026-11-17)

- NavRow: the label never wraps; the trailing status takes the remaining width and is cut with "…".
- Short model names drop the quantization tag and an uploader prefix ("Qwen_Qwen3.5-4B-Q4_K_M.gguf" → "Qwen3.5-4B"), also while loading or on failure.

### Flashcards with spaced repetition, and "Ask SlothLlama" from any app (2026-11-17)

- Flashcards live in the existing vocabulary_items table (no schema change, no migration risk). SM-2 scheduling (Again 10 min / Hard / Good / Easy), the interval carrying progress.
- ☆ under any reply with Chinese opens "Save to flashcards": the reply's ⭐ words and word-list lines ("时间 / 時間 – shíjiān – time") are offered as chips that prefill editable fields, with an example sentence from the reply; save several in a row.
- Flashcards screen: review the most overdue card, reveal, say it aloud, grade with the next interval shown on each button; list of all cards with delete. Drawer shows "n due".
- "Ask SlothLlama" in other apps' text-selection menu (PROCESS_TEXT): a trampoline activity forwards the text; the chat opens a new conversation with the question waiting in the box. Nothing is sent automatically; text is capped at 4,000 characters.
- README: study features. versionName 1.4.0 (versionCode 5).

### Offline voice input with SenseVoice (Mandarin, Cantonese, English, Japanese, Korean) (2026-11-17)

- sherpa-onnx 1.13.8 Android AAR (Kotlin API + native libs, no libc++_shared, Kotlin 1.7 metadata) fetched by scripts/fetch-sherpa-onnx.sh and checked against a pinned SHA-256; CI runs it before building. The AAR itself isn't committed.
- VoiceTranscriber: imports model.int8.onnx + tokens.txt (picked together), sanity-checks them, runs SenseVoice on one dedicated thread with a language hint per persona (Mandarin tutors "zh", Cantonese "yue", others auto-detect).
- VoiceRecorder: 16 kHz mono microphone capture up to 60 s with a loudness level.
- Composer: mic button; "Listening…" bar with a voice-reactive dot, ✓ to finish, ✕ to discard; the transcript lands in the input box to check before sending.
- Models screen: Voice input card (import / progress / ready / remove).
- RECORD_AUDIO permission, requested on first tap. Audio never leaves the device.

### Per-persona models: each persona can run on its own model (2026-11-17)

- PersonaModelStore maps persona id → model file name (works for built-in personas too); personas without one use the default model from the Models screen.
- RoutingInferenceEngine.loadModel(modelId) loads that file if it exists, else the default.
- Sending a message uses the persona's model; switching persona preloads it (never mid-reply).
- Personas screen: a "Model" picker on every persona card.
- Models screen: "Default model" wording, and the loaded model is marked even when it's a persona's own model rather than the default.

### Fix chat memory: follow-ups were losing the whole conversation (2026-11-17)

The second message in a chat called upsertConversation(), an @Insert(REPLACE). SQLite's REPLACE deletes the old conversation row before inserting the new one, and the messages table's ON DELETE CASCADE then deleted every earlier message. The model only ever saw the latest question.

- Daos: conversations, messages, knowledge collections and sources use @Upsert (update in place) instead of REPLACE.
- Regenerate removed the old answer but kept the old question and then re-sent it, so the model saw the question twice; it now removes both before asking again.
- Token estimates count Chinese characters as ~1 token each (was 4 characters per token), so long Chinese chats are trimmed before they overflow the context.

### Thinking on/off for reasoning models (Qwen3.5 etc.); safer context handling (2026-11-17)

- llama_jni: detect reasoning models (chat template uses <think>). With thinking off, the reply is pre-filled with an empty think block, as the official templates do for enable_thinking=false; with thinking on, it opens "<think>" so reasoning stays hidden. New supportsThinking() / setThinking().
- shift_context() reports failure instead of corrupting memory on hybrid / recurrent models (Qwen3.5 can't drop a middle range of its memory); generation stops cleanly and the app replays a trimmed history next turn.
- Settings → Assistant → Thinking (default off). Thinking adds 1536 tokens of reply budget.
- Models screen marks reasoning models. ReplyFilter tolerates a reply that starts inside a think block and a closing tag with no opener.
- Context 4096 → 6144 tokens for longer tutoring sessions and room to think.
- versionName 1.3.0 (versionCode 4).

### Sloth-on-a-llama launcher icon; Settings → Chinese for 简/繁 and Pinyin/Jyutping (2026-11-17)

- Adaptive launcher icon (mipmap-anydpi): the sloth_llama mark on slate #1B2433, sized for the 66dp safe zone so circle, squircle and square masks all fit. Replaces the old placeholder ring icon.
- Settings → Chinese: Simplified / Traditional / Both, and a Pinyin & Jyutping toggle (default: Both + romanization). Stored in ChineseStyleStore.
- ChineseRules builds labelled "简:" / "繁:" / "Pinyin:" / "Jyutping:" rules with a worked example; the four tutor prompts now take them via {{CHINESE_RULES}} (custom personas with a Chinese voice get them appended). Cantonese shows 繁 first, Mandarin 简 first.
- Tutor reply limits raised (partners 768, teachers 1024 tokens) for the longer format.
- Read-aloud speaks only the first line of each 简/繁 pair and the first form in word lists.
- Persona editor explains the placeholder.

### Security hardening: air-gapped, private release key, model integrity, privacy screen (2026-11-17)

- Manifest: strip INTERNET / ACCESS_NETWORK_STATE / ACCESS_WIFI_STATE (tools:node="remove"), so Android blocks all network access; drop unused POST_NOTIFICATIONS.
- llama_jni: stop writing the full text of every chat message to logcat.
- Release build signed with a private key from GitHub Secrets (SLOTH_KEYSTORE_B64 / SLOTH_KEYSTORE_PASSWORD), not debuggable; CI falls back to the debug build without them. Debug build is labelled "SlothLlama Dev". Artifact renamed to slothllama-apk/SlothLlama.apk.
- GGUF header validation (magic, version, plausible counts) before any file reaches the native parser, including sideloaded files; SHA-256 computed during import and on demand (Models → fingerprint) to compare with Hugging Face.
- Settings → Privacy: live network status, backup exclusion, and a privacy-screen toggle (FLAG_SECURE: no screenshots / recordings, blank in Recents).
- README: security model.
