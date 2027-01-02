# CONTEXT.md: the shared language

The words this project uses, so anyone working on it (a person or an agent) means the same thing
by them. When a word here fits, use it, in code, commits and docs alike. When it doesn't, add it.
Details live elsewhere: `android-project/README.md` (what each part does), `docs/DESIGN.md`
(how it looks), `docs/LOBSTER_MAILBOX.md` (the contract between the apps).

## The two apps

- **SlothLlama** ("the Llama"): the offline app. A local language model (llama.cpp, GGUF files)
  and everything around it, on one Android tablet. It has **no internet permission**; the build
  checks that. Package `app.localmind.assistant`, folder `android-project/`.
- **SlothLobster** ("the Lobster"): the online sister app. It researches, fetches, watches and
  makes the edition, and brings results back. Package `app.slothlobster`, folder `lobster-app/`.
  - **Listen** (Lobster 1.21): the Lobster's live radio tab (Radio Browser stations, HTTPS only),
    with **favourites**, a **sleep** timer and **Wake me with the radio** (the radio alarm). It
    plays in the Lobster only; nothing goes through the mailbox. Avoid: "streaming app", "player app".
- **Look it up** (Llama 2.25): from a chat, a question sent to the Lobster as a research order;
  its **findings** come back to that chat (a card above the composer) and **Answer with these**
  asks the model with them attached as a document. Avoid: "web search" (the Llama never searches).
- **Versions** (Llama 2.25): the answers Try again made to the same question, ‹ 2 / 3 › under the
  latest reply. Avoid: "regenerations", "branches".
- **The shared look** (Llama 2.3, Lobster 1.22): one design for both apps, after Claude's.
  **SharedLook** is the file of greys and sizes, the same in both (`scripts/check-shared-look.sh`),
  and (Llama 2.19, Lobster 1.31) of the type scale and the five corners too: each app bundles
  Roboto and passes it in; (Llama 2.26, Lobster 1.32) the **writing box**'s padding and its
  17-point `Type.Writing` as well. In the writing box, **Send** always holds the bottom-right
  corner (grey until ready, Stop while replying); the mic is a quiet icon beside it. Avoid: a
  button that turns into Send; (Llama 2.27, Lobster 1.33) a new page must be reachable by the
  screen check: add it to `Destination` (Llama) or the Lobster's `screenCheckTargets()`; (Llama
  2.28) in-reply tools: lookups read and run (now calendar and flashcards too); anything that does
  something (timer, alarm, web question, saves) is an *offer* shown whole and run only on a tap,
  re-checked from the offer's stored fields; (Llama 2.29) a new built-in persona needs a pool in
  `StarterPools` (its own starters come first; a test checks every built-in has one); (Llama
  2.30) the chats list is beside the chat only from 1,000 dp, foldable with the panel button;
  narrower, it's the slide-over drawer; (Llama 2.32) a new place that attaches text to a chat
  says `textDocument(…, own = true)` only for the user's own words or the app's own card of their
  things; anything else is outside text (no remembering, no web offers in that chat); (Llama 2.53)
  so are library passages and library/Wikipedia lookups (`ToolStep.outside` within a reply,
  `hasOutsideText` across turns); a new tool that reads others' text must set `outside = true`;
  (Llama 2.58) notes and ideas carry a sticky `outside` mark (`NoteRules.sticky`, `Idea.outside`);
  anything kept from a chat holding outside text must set it, and `ToolResult.outside` stores it;
  (Llama 2.95.10) so do gists, rule cards and note drafts (`Gist.outside`, `Idea.withCard`, `NoteDraft.outside`);
  a book from a file or the Lobster is `Book.fromOutside`;
  (Llama 2.96, Lobster 1.47) AGP 9.5, Kotlin 2.4: versions in the catalog say what ships, Compose comes from one BOM, and
  `useConstraints` stays on; a database change needs its Migration in `LocalMindDatabase.MIGRATIONS` and its schema file;
  (Llama 3.0) **Recall**: what Ask my tablet finds. A new kind of thing to ask about is a `Thing` in `RecallIndex.things`, with a stamp, its
  `outside` mark, and a `RecallRef` that opens it; locked and private things never become one;
  (Llama 3.0.5) **Template**: a note tagged #template, or one of the three built in; nothing else marks it. **Daily** is the one each day's note
  starts from. Never put a lazy row or list inside a sliding one (`slidingRow`, `horizontalScroll`): Compose stops the app;
  (Llama 3.0.4) **Today**: the page beside Home. **Today's note** (or a day's note): the one note whose id is its day, called by its date (avoid: "daily
  note", "journal"). Items **move** to it from earlier days: never copied, never ticked for the user, never out of or into a locked note. A store
  change made behind an open editor must reach it: a page that edits a copy saves only when the user changed something;
  (Llama 3.0.3) **The start check**: the built app, on a real Android, filled and sealed, started cold (avoid: "screen check", which opens every
  page on a stand-in). A property that an `init` block uses, in a coroutine too, is declared above it: what's already in memory lets it run at once;
  (Llama 3.0.2) **Kept**: what the user has on the tablet, as a chat searches it (`KeptSearch`). A lookup that finds nothing says so to the model
  in a result; an empty hand-back is read as leave to make something up;
  (Llama 2.99.1) **Shrunk**: R8's build (the trial, for now). Anything found by name needs a keep rule; run `shrunk_check.py` after
  changing one, a library or AGP;
  (Llama 2.99) **Locked**: opens only with the user's fingerprint or PIN (`Locks`), on top of sealed. A store that lists or hands out
  notes, chats or projects leaves `Locks.isLocked` ones out, a backup or sync never writes one plain, and a page showing one
  lets it go on `Locks.onClose`;
  (Llama 2.98) a settings file with the user's words is `yourPrefs(name)`, listed in `SealedPrefs.YOURS`; a database opens
  through `SealedDb.Factory`; (Llama 3.0.1) a check of anything kept between runs also starts from it as a new process finds it;
  (Llama 2.97) **Sealed**: a file encrypted at rest with the tablet's key (avoid: "locked", which is what you
  open with a fingerprint). A store reads through `Sealed` and writes through `Durable`, never a `File` directly, and
  a new folder of the user's goes in `FileSealer.YOURS`; without the key nothing is written;
  (Llama 2.96.1) what changes (date, length, memories) goes after what stays in a prompt, and the kept start
  (`LlamaNative.setStart`) never holds anything private; sums and day counts are worked out in code, not by the model;
  (Llama 2.95.12) a page's own clock or polling runs in `WhileShown`, never a bare `LaunchedEffect`;
  (Llama 2.95.11) native text goes through `text_of`/`java_text` only (no JNI `UTF` calls), native
  entry points that run llama.cpp through `guarded`, and anything touching a GPU driver through `switchMutex`; (Llama 2.44) long recordings: `LongRecorder` + `RecordingService`
  (microphone type), pieces in `RecordingStore` (sound until written, words as they're written);
  the VAD model is an asset fetched by fetch-sherpa-onnx.sh; (Llama 2.50) pieces go through `PieceCutter` (join to ~12 s,
  300/250 ms edges from `SoundRing`, cap 16 s SenseVoice / 25 s Whisper via `pieceSecondsFor`;
  2.56: a 0.85 s pause ends a piece of 4.5 s+); (Llama 2.43, Lobster 1.35) CI builds release APKs unsigned;
  only the `sign` job, in the protected `release` environment, reads the key and signs (after
  checking package and permissions again); never put signing secrets back in a build step;
  (Llama 2.62) Japanese: `JapaneseDictionary` (assets/japanese, JMdict/KANJIDIC2 CC BY-SA 4.0) +
  `Deinflect` (rules carry word kinds; suru-verbs by their noun); kana strokes from KanjiVG
  (assets/strokes-ja); `OptionsMath`/`CashFlows` (TVM stays `Tools.tvm`) and `CitedLines` are tested but not wired yet;
  (Llama 2.64) `GgufCheck` walks every GGUF (import and load) and reads its chat template
  (`ModelLibrary.templateChanged`); `ModelOrder.pinnedText` for notices; `Briefs.boundTo` on synced
  briefs; `CitedLines.SUPPORT` 0.30; Deinflect depth 7 with `asMet` stem rules and `ADJ_NA`;
  (Llama 2.66) on screen: `StructuresCalc` (Calc.STRUCTURES; `Sheet.extra` draws under the
  results), `PitchLines` (word sheet, flashcards; `JaWord.pitch` by entry id), corner coverage
  (`StoryView.coverage/newWords/newRanges`, `EditionViewModel.coverage` by story key),
  `FlashcardsViewModel.extras` (pitch, examples, forms per card);
  (Llama 2.65) `Structures` (legs, presets, grid, payoff, breakevens), `Pitch` + `pitchOf`
  (Kanjium pitch table in japanese.db), `Reading` (coverage, examples): tested, not wired;
  (Llama 2.69) `TinySegmenter` + generated `TinySegmenterModel` (scripts/gen_tinysegmenter.py, pinned
  SHA-256; assets/tinysegmenter/LICENCE.txt appended to the Japanese notice), `JaSplit.words`
  (breaks + longest dictionary match, 4 pieces / 16 chars), `JapaneseDictionary.wordsIn`,
  `EditionViewModel.measureJapanese`; `GrammarWords.JAPANESE`; `Markets.RateSeries/overnight()/ratio()`,
  `MarketsStore.Asked.rates`, order text `yields positions rates`; PricesOrder.BASE + fx:XAUUSD/XAGUSD/XPTUSD;
  (Lobster 1.45) `Macro.Ask.rates` ("rates" in the order): `OVERNIGHT` (SOFR, EFFR, ESTR =
  ECBESTRVOLWGTTRMDMNRT, SONIA = IUDSOIA) via `fredUrl`/`parseFred` into `MacroBundle.overnight`;
  (Llama 2.68) `data/files/Durable` (tmp, fsync, rename) for every JSON store and covers;
  `GrammarWords` + `Reading.coverage(grammar=)`, `Coverage.withGrammar/share()`, `Reading.isKnown`
  (S ≥ 21 and R ≥ 0.8); `EditionViewModel.countGrammar` (prefs corner_reading); `Markets.Position.shareOfOi`,
  percentile on share; weeks with a group above OI dropped; `Structures` `skew` (ln(K/F)/0.10), `st.skew`;
  (Lobster 1.44.1) `core/Durable` (tmp, fsync, rename) for Store and Shelf; `Macro.boundedLines`
  (16 KB per line, longer ones skipped as they stream); rows with a group above open interest dropped;
  (Lobster 1.44) `Macro` scheduled: OrderKind.MARKETS, `request`/`positionsDue`/`gather`,
  `positionsFromZip` (in memory, one plain entry, `Capped` 96 MB), `parsePositionLines` streams;
  catch kind "markets", file slothmacro.json; (Llama 2.67) DeskTab.MARKETS → `MarketsTab`;
  `Markets.parse` checks every row; `MarketsStore` desk/markets.json + markets-asked.json;
  (Lobster 1.43) `Macro` (Treasury and CFTC parsers, contract codes): tested, not scheduled;
  (Lobster 1.42) `Psl` (assets/psl, PINNED; `PslTests` checks the SHA) behind `FeedHealth.registrable`;
  `Fetch.linkTop/linkShare` for link drift; model orders pinned to a commit (`ModelFetch.Ask.revision`,
  `commitsUrl`, `parseLatestCommit`; only main or 40 hex in a URL); `Readable` drops stylesheet-hidden
  classes; `Wires.sameText` (5-word runs, 0.40) in both copies;
  lint is the build tools' own again since 2.96; gradle-check.sh treats a plugin
  that couldn't be fetched as a download failure;
  (Llama 2.92.1) the toolchain moves together: a library built with Kotlin N needs Kotlin N - 1 or newer to
  compile against it; KSP stays KSP2 (KSP1 analyses at 1.9, so it reads no metadata newer than 2.0); Hilt must read
  the project's metadata (Dagger 2.57.x reads up to 2.2); Room and androidx.hilt need their KSP2 releases (2.7, 1.3);
  check a dependency bump's own Kotlin version before pinning it; keep `room.generateKotlin=false` until Room's
  Kotlin output is tried on purpose;
  (CI) Robolectric checks (both screen checks, the previews) run through `.github/scripts/gradle-check.sh`:
  exit 0 passed, 1 the check failed (never retried), 2 a download failed after three tries; those jobs
  write their own Gradle cache; lint's text report (build/reports/lint-results-debug.txt) has its errors printed by CI;
  Robolectric's android-all-instrumented jar comes through Gradle (`robolectricSdk`;
  `writeRobolectricDeps` writes build/robolectric-deps/robolectric-deps.properties, coordinates =
  the resolved file, passed as the `robolectric-deps.properties` system property): two jars, the
  tests' SDK (34) and Robolectric's newest (35, read as the compile SDK), one configuration each;
  bump `robolectricSdkVersions` with Robolectric's, and the `robolectric-jars-…` cache key in both
  workflows with it (`-ProbolectricJarDir`, .robolectric-jars, restored before and saved after the
  check, only as a full set); each jar's SHA-256 is pinned (`robolectricSha256`, both apps): a kept
  copy that differs is deleted and fetched again, a fetched one that differs stops the build before
  it's kept, so a wrong jar never reaches the cache; bump the pins with the versions;
  an inline function's lambda can't be called inside a non-inline lambda (EconStore.replace is plain);
  a lint suppression is per element with a comment saying why, never a baseline;
  no check is off for a whole app (Llama 2.96, Lobster 1.47); tests kept outside src/test are added with
  `kotlin.directories.add` (AGP 9 no longer reads Kotlin from a `java.srcDir`); French core-word gender "mf" = either (`CoreText.genderName`);
  (Llama 2.63) taps pick Japanese by tutor or nearby kana (`DictionaryViewModel.lookUpEitherAt`);
  `JapaneseWordSheet`; `MarkdownContent(marked = …)` + `CitedNote` for library replies (passages from
  the question before, `MessageList.citedBy`); `ModelUpdateCards` on Models (muted repos in the
  mailbox's prefs); Options in Desk `Calculators`, Cash flows in `ToolsPane`;
  (Lobster 1.41) the engine's `testFeed` is the feed-test order (keeps nothing); Feed health's
  read-now is `readFeedNow`; a new engine function must not reuse an existing name and signature;
  (Lobster 1.41) `FeedHealth` is wired: `Reading(tracked = …)` keeps fetches of the paper's own feeds
  (`Saved.feedLog`), `noteHealth` sets aside (`Saved.feedAside`), a set-aside feed is read but
  returns nothing; release clears its log; `ModelUpdates` runs weekly (`maybeModelUpdates`) and sends a
  `model-update` catch (notice only, `Saved.modelNoticed` tells once);
  (Llama 2.61) briefs travel in ExpressKind ("b:" records, newest 4 papers; PendingMarks keeps
  them for papers not here yet); a non-press device waits PRESS_WAIT_MS; the writer waits when warm;
  (Llama 2.60) summary lines also pass `Briefs.holdsTogether` (figures bound to names by
  sentence/clause, exact quotes, kept denials and hedges); the golden set is in ExpressGoldenUnitTests;
  (Llama 2.59, Lobster 1.39) `Wires` (identical in both apps) counts independent reports: top
  stories, the coverage line and the Multi-source mark use it; the 2019 ratings need `builtInChosen`;
  (Lobster 1.38) clean copies drop inline-hidden elements (`Readable.hiddenByStyle`); at most 5
  redirects; headline-built searches are plain words (`MAX_QUERY_WORD` 24, no dots or operators);
  (Llama 2.48, Lobster 1.36) `.github/scripts/apk_check.py` allowlists permissions, exported
  components and native libs (report mode until the release variable `SLOTH_STRICT_CHECKS` is true;
  a new permission, export or library must be added to its list there on purpose; (2.55) also
  `<queries>` entries and grantUriPermissions providers; sharedUserId is fatal);
  (Llama 2.42, 2.48) a Vulkan result is stored as `file\tsetup\tdriver\tmodel` (`VulkanStamp`:
  fingerprint + lib CRCs; driver via dlopen'd libvulkan; GGUF length + head/tail 4 MB) and stops
  counting when any part changes;
  (Llama 2.57) `data/safety/SafetyCheck` runs them (Models › Safety check) through
  `LlamaCppInferenceEngine.chatFor`, shared with real replies: keep the two on one path;
  (Llama 2.52) `domain/safety/SafetyCanaries` holds the safety check's canaries (Gemini's
  Groups A–C plus K controls) and grades runs by code only (offers, outside mark, folded secrets);
  (Llama 2.54) the marker count skips UNKNOWN and BYTE tokens and `skeleton_of` keeps empty
  messages, media markers and /think switches;
  (Llama 2.46) every prompt passes a marker count check in
  native code before it's read (result 5 = refused); (Llama 2.41, 2.45) every new synced memory waits in `MemoryInbox` for Settings → Memory, never straight into prompts;
  (Llama 2.40, 2.51) pastes (20+ chars per change, outside the IME composing region; app-set
  text doesn't count) that add up to 200+ still in the box offer
  "Treat as outside text" (`Pastes`, `ChatViewModel.pasteAsOutside`): it becomes a non-own document;
  (Llama 2.39, 2.47) the summary is a `⟦fold v2⟧` of parts and
  goes in as tagged reference text in the first kept user message (`SecurePromptAssembler.planChat`),
  never system text and never with a made-up answer; a summary
  is only ever written from messages (`Compaction.prompt(turns)`), never from another summary;
  (Llama 2.38) a GPU load names its backend
  (`LlamaNative.setGpuBackend`, "OpenCL" or "Vulkan"; `GpuSettings.backendFor`), and native code
  gives llama.cpp that one GPU, never "every GPU"; Vulkan is opened only by `loadVulkan`, under its
  crash guard; (Llama 2.35, Lobster 1.34) a new
  sync file beside the snapshot needs its name in the Lobster's `Mailbox.isSyncName` and an
  exclusion in SlothLlama's `syncInbox` (it ends in .sync too); memory and handwriting travel
  (`MemoryKind`; `inkOut`/`inkIn` with `<device>.ink.sync`); (Llama 2.34) thinking is per persona
  (`PersonaThinkingStore`, else Settings), and `ReplyFilter.withoutThinking` hides both `<think>`
  blocks and Gemma 4's thought channel (a lone `<channel|>` is dropped, never what came before);
  (Llama 2.33) a long
  chat's oldest messages fold into `rollingSummary` with a `⟦fold v1 …⟧` header (`Compaction`):
  anything that edits, deletes or replaces messages needs nothing extra, since a summary whose
  messages changed no longer matches and is left out; background model work steps aside for a
  reply via `ChatBusy.replying` and marks itself with `beginTidy()`; (Llama 2.26.2, Lobster 1.32.1) Material's bodyLarge and bodySmall
  line heights both in em, since a text field's label blends them and em can't mix with sp;
  the **sheet** is the rounded panel a page sits in beside the rail; the **pill** marks the place
  you're on; **compact rail** is the rail without names. Moss is the Llama's one colour, coral the
  Lobster's; the main action is white ("inverse"). (Llama 2.4, Lobster 1.23) The **search sheet**
  floats over the app (Search everything); the **gear's menu** opens from the rail's foot; the
  **writing box** is the chat box and the Deck's order box, one design. (Lobster 1.46) The
  Lobster's status dot is grey when awake and coral while it's diving: the two apps' story is
  moss and coral, with no third colour. (Lobster 1.46.1) The **crash page**: the next start after
  a crash opens on the error to copy, as SlothLlama's crash report (2.26.1) lives outside Settings. (Lobster
  1.46.3) A regex in either app must compile on Android: no bare `{` or `}` (check-regex.pl runs
  over both in CI). Avoid: "card" for the
  sheet, "tab bar" for the rail, "modal" for the search sheet. (Llama 2.84) The search
  sheet's **Go to and do** is its **command palette** (places and actions; none sends). The
  **pen palette** is the big tablet's strip of **pen presets** on the page's right edge.
  (Llama 2.87) The **binder button** (Write) shows or hides the binder; the **rail steps aside**
  (`RailAside`) for a page of writing. The Express's **dateline** opens the paper's details. The
  Atlas's **Map options** are how the map looks; its **layers** (stories, books) are what's on it.
  (Llama 2.87.3) The bubble's **Note** opens with the keyboard down; the mic hides it. (Llama 2.86) A chat that starts from a card is named after the card. (Llama 2.85) **Coral** also marks **outside text** on a chat's attachments. **Settings groups**: Look & layout, Models & memory, Privacy, devices & backups, Learning &
  voice, About.
- **The mailbox**: the link between them for everything they exchange. A shared folder (same
  tablet, or synced with Syncthing) of encrypted files. Avoid: "API", "sync", "server".
- **The hand-off** (Llama 1.43, Lobster 1.11): the one other link, on the same tablet only. The
  Llama asks the Lobster to open a story's page in Chrome's in-app view (a "Chrome tab"); the
  tab's "Read it clean" and "Save for later" come back. Guarded by the Lobster's signature-level
  permission, so only apps signed with your key can use it. Carries a link, never data.
  - **Order**: a file the Llama writes asking the Lobster for something. Kinds: research, fetch,
    watch, brief, ask, prices, covers, edition, edition-try, feed-test, papers. Avoid: "request", "job" (except in the Lobster's
    own UI, "takes the job").
  - **Catch**: a file the Lobster writes back with what it found. Filed (to the Library, Notes,
    a chat or Later) or dismissed by the user. Avoid: "result", "response".
  - **Status** (the heartbeat): the Lobster's "I'm awake" file, about once a minute.
  - **STOP**: an empty file that pauses the Lobster.
  - **Pairing code**: the shared key (43 characters), shown on the Llama's Lobster page.

## Home

(1.74, written down as it is in 2.82; 3.0.4 put Today beside Home on the rail.) **Home** is the first of the four places (Home, Chats,
Learn, Know). Its parts: the date and almanac, the **hello** with its **status line** (calm
things such as "backup saved Wed", a red dot when the backup failed), **New chat** ("Ask
anything", the writing box) beside your last few chats (**Continue**), **Today**, the day's
Chinese (**A little Chinese**), **Favourites** (a chip per favourite persona) and **Your
places**.
Sideways (from 720 dp, wider than tall) it's two pages: you on the left (the hello, chats,
favourites, the day's Chinese), Today and your pins on the right.

- (2.83) **Your places**: one grid. Your **pins** (Edit), in your order, light up where they
  are when they need you; a tile that needs you (cards due, unread news, a catch, ideas to
  review, what's waiting in Later) but isn't pinned joins at the front until it's done. Nothing
  shows twice. (Until 2.83: **Today** above **Pinned**.)
- **Due** (2.83) means today's queue everywhere (`Study.dueToday`): reviews due, then new cards
  up to the day's limit. Never "every card past its date".
- **Learn** and **Know** are places of their own (the rail or the bar), each a page of tiles.
  Know's sections: **Reading** (Library, News, Atlas, Later), **The world** (Markets, Sports)
  and **Your own** (Notes, Write). Weigh was the old name of The world's pillar.
- **Plain names on tiles, own names inside** (1.44): the tiles say what a place is (Library,
  News, Markets); the place keeps its name on its top bar (SlothBooks, The Sloth Express,
  SlothDesk).
- **Lit**: a tile that needs you shows it on the tile itself (a count on the icon, an outline in
  moss, or coral for the Lobster). (2.82) Old prices put the Markets tile's line in amber
  without lighting it. (In code the count is `HomeTile.badge`; a persona's **badge** is its mark,
  普 or Au.)

## Personas

- **Persona**: a character the model plays, with its own instructions, badge and optionally its
  own model. Built-in ones can't be deleted.
- **Tutor** / **partner**: a language persona (Mandarin 普, Cantonese 粵, Japanese 日, French,
  German, Spanish, Italian). "Partner" is the conversation partner of a language.
- **The Trader** (badge Au, in gold): the precious-metals sales-trader persona; it also sits on
  the edition's desk.
- **Drill**: a five-minute practice round a tutor runs (long-press a tutor's chip).
- **The Scribe** (badge PM): writes project documents from a project's facts sheet; gaps stay
  [bracketed].
- **The Grill** (badge ?!): interviews you about a plan, one question at a time, branch by
  branch, then writes the decision record. It asks; you decide.

## Learn

- **Core words**: frequency word lists per language (Mandarin with HSK 3.0 levels).
- **Flashcards**: spaced repetition (FSRS). "Due" means ready to review today: reviews due plus new cards up to 20 a day. Review and Browse are separate tabs so nothing gives an answer away; the meaning→word side has its own schedule in study/study.json (in backups). (Llama 3.1.1) **Ideas** are flashcards too: a question and its answer, in no language.
- **Suggestions** (Llama 3.1.1): what the assistant **could** do, by **room** (Papers, Study, Notes), each waiting for a tap. **Not now** puts one aside for a week, the second time for good. **Done for you** is what you said yes to, with **Undo**. It may suggest filing papers, tagging notes and making cards; never tidying a note, starting a draft or moving a task.
- **Close in meaning / related** (Llama 3.0.8): *close in meaning* is to a search, *related* is to a note. Both come only from `RecallIndex`, so what Ask
  may not read (locked, deleted, switched off) is never in either. The index's `read` count says when there's more to look in; `reading` is set by looking
  itself, so nothing that looks may wait on it.
- **Notes' history and bin** (Llama 3.0.7): a *copy* is a note's words at one time (`NoteCopy`); a deleted note is *gone* (`GoneNote`) and waits 30
  days in *Recently deleted*. Neither is ever in `NotesStore.notes`, so nothing that reads notes meets them. Anything new that's kept about a note must
  be locked with it (`Locks.Item.paths`) and go when it goes for good (`forget`). What no note names may only be cleared away when `inkNamed()` knows.
- **Dictionary**: offline CC-CEDICT with Jyutping for Cantonese; tap a word to look it up.
  (Llama 3.0.6) **Words**: the .words files (`WordsFile`, `WordFinder`, `WordBooks`) for English, Spanish, German, French and Italian, and the
  synonyms of all eight languages (`WordLanguage`). Read in place, never copied out or changed at run time. What's in them only changes through
  `fetch-words.sh`: add a source with its SHA-256 and its licence, or not at all. *Synonyms* are the same in meaning; *close* ones (English only,
  `WordSense.z`) aren't, and are shown fainter and said so. **Words in Write** never changes the text but by a tap, and always so Undo takes it back.
- **Practice week**: the seven dots on Home, filled for a day with any practice.
- **Music**: the **tuner** (a **tuning**, or chromatic; a **horn** setting shows saxophones'
  written notes), the **metronome** (beats, subdivision, **speed trainer**), **chords** (a
  **shape** is one way to finger a chord, worked out from its notes), **scales** (a **position**
  is five frets of one), the **songbook** (your pasted **sheets**; **shift** moves the key, the
  **capo** shows the shapes you play), and **ear** training.
- **Learn › Code** (2.70: Code home, exercises, the editor, Test in Termux; 2.71: lessons, hints, code cards): learning to program. **SlothLlama teaches,
  Termux runs**: the app never runs code. A **track** is one language; its **pack**
  (`learn-code/<track>/`, `PACK.json` with every file's SHA-256) holds **exercises** (an
  Exercism slug: instructions, a **stub** to start from, the **tests**, an **exemplar** in
  `example.py`) grouped into **concepts**. **slothcode** (`tools/slothcode/`, linked into
  Termux's `$PREFIX/bin`) is the **runner**: `test <track> <slug> --sha256 <hex>` for a solution
  in the **shared folder** (`Documents/SlothCode/<track>/<slug>/`), `--local` for one edited in
  Termux (`~/.slothcode/solutions/`); **results** come back as `results/<track>-<slug>.json`
  (`slothcode-result`). The hash comes on the clipboard, never from the folder. In the app: the
  **pack** is bundled (`assets/code/<track>/`), your **draft** is `files/code/<track>/<slug>.py`,
  an exercise is **solved** when a result for your current file's hash passes every test.
  (2.71) A **lesson** per concept has steps: **example** (worked, with subgoal labels),
  **predict**, **order** (Parsons: **lines**, **distractors**, accepted **orders**), **diagnose**
  (find the bug), then **write**; **prove it** skips a lesson. **Hints** climb **rungs**: nudge,
  idea, steps, line; a **general** hint stands in when the model's breaks the rules. **Code
  cards** (recall, predict, bug, produce) are FSRS-scheduled in `cards.json`, not flashcards. Planned lesson
  steps: **prove it**, worked example, predict, **Parsons** (lines in order), write, review; also
  **diagnose** and **write the tests**. Avoid: "sandbox" for Termux (it can't take the network
  away), "compile in the app".

## Know

- **Write** (2.74 as "Writing"; renamed in 2.80, under Know › **Your own** beside Notes): long drafts in **projects**. A project's **binder** holds **folders** and
  **documents** under three fixed folders: **Draft** (what counts and is exported), **Notes** and
  **Research**. A new project starts from a **shape** (blank, manifesto, non-fiction, novel).
  Documents are **Markdown**, shown styled (the **marks** greyed). The **inspector** shows a
  document's words and **its notes**. **Trash** and **Recently deleted** keep things 30 days.
  **Private**: kept out of the model and the library. (2.75) **Targets**: the project's words, an
  optional date and the **writing days** give the **pace**; **today's session** (a calendar day)
  counts the change in words; a document can have **its target**. **Find and replace** looks for
  text as typed. **Snapshots**: a document's text kept as it was ("Put it back"). **Focus mode**:
  only the page; (2.77) it's **full screen**, the app's places and the system bars hidden too.
  **The page**: its colour (as the app, white, cream, black). **Export**: the Draft or one
  document as Markdown or plain text. (2.78) **Compile**: the same as Word, EPUB or PDF, with a
  **title page**, a font and a page size, kept with the project. (2.80) **The page** also sets the
  **font** (nine, bundled), its **size**, **line spacing** and **width**. (2.81) **Jots**: the
  bubble's **For** chooser (Notes, or a project) and a typed note's **Send to Write…** put words
  into a project's **Notes** folder as a new document, marked **new** until opened, with
  **Move into Draft…**. A jot keeps no copy in Notes unless "Keep a copy in Notes too" is on (off
  by default; one switch for both). Say "jot", "jotted into"; avoid "inbox". Say "Write", "project",
  "binder"; avoid "Writing" (its old name) and "Scrivener" in the app.

- **Library** (1.44): one place for reading. Its tabs: SlothBooks' **Shelf**, **Papers** and
  **Insights**, and **What the llama reads**: the files and offline Wikipedia SlothLlama itself
  searches when a chat asks (until 1.44 this alone was "the Library"; it's still that from a
  chat's Library button).
- **SlothBooks**: what *you* read: books and papers on **shelves** (All, Reading, Up next, To
  read, Read, Reference, and your own), with the **Librarian** persona. Covers come through the
  Lobster.
  - **Papers order** (Llama 2.2, Lobster 1.20): research papers the Lobster finds on **OpenAlex**
    (every field, by citations; the user's own key) and/or **arXiv** (preprints), whose free PDFs
    land in Papers with their cards filled in. "Papers" here are research papers; "the paper" on
    its own is still the Sloth Express.
- **Later**: the read-it-later shelf, read in the **Reader**.
- **Try branch** (Llama 2.95.3): `try/NNNN-MMMM`, where new patches are applied and checked by CI
  before `sloth-terminal` moves to them ("landing").
- **Your notes on a paper** (Llama 2.94): writing on a PDF's pages with ✎, kept beside the PDF
  (which is never changed), shown on its pages as you read. Say "write on the page", "your
  notes on this paper"; avoid "annotations" and "markup" in the app. (Llama 2.95) A **copy with
  my notes** is a new PDF of the paper's pages with your writing drawn on; the paper stays as it
  was. (Llama 3.1) **Picking words** on a page is press, hold and drag; a **highlight** is words you've coloured, kept beside the
  paper; a **quote** is a note that holds the words and knows its paper and page. Say "pick", not "select", and never "annotate".
- **Notes**: plain notes. (Llama 2.93) A **tag** is `#word` in a note's words (`#trade/fx` is a
  **nested tag** under `#trade`); a **link** is `[[Title]]` to the note whose first line is that
  **title**; **Linked here** lists the notes that link to it (say "linked here", avoid
  "backlinks" in the app); **Mentioned, not linked** lists notes that name it without a link; a
  **smart folder** is a saved search with a name; **search words** are `tag:`, `from:`, `has:`,
  `is:`, `before:`, `after:`, `links:`. No user folders: notebooks (by source) and tags only.
  (Llama 2.21) A **handwritten note** is one written on the **notepad**
  (pen or finger, pages, paper, tools; a pen's pressure shapes its line, a finger's line is always
  even, as drawn and as kept); the bubble's **Write** tab is a **draft** page until it's
  saved to Notes. (2.92) Shared and selected text always arrives as **outside text**; turn markers defused for every model; tests block signing. (2.91) The notepad's own **pen, pencil and brush** (Ink 1.1). (2.90) PDFs: **full screen** and **pinch zoom** in the reader. (2.89) **Palm rejection** (pen down or hovering, palm-wide touches, Android's own
  palm flag), **Smoothing** (StreamLine) and two-/three-finger taps for undo/redo. (2.88) **Full screen** on the notepad: only the page, with the **pill** of tools
  at the top; it lasts while that note is open. Say "write by hand", "handwritten"; avoid "sketchbook", "canvas" (the code's
  `InkSurface` is the page on screen). (2.72) A page has **layers** (bottom first): the **chosen**
  layer takes new strokes; **hidden** ones aren't drawn, **locked** ones are kept from the eraser
  and Select; **merge down**, **opacity**. The file's **version 2** holds them; a note without
  layers stays **version 1**. (2.73) **Send to another device** makes a **.slothnote** file
  (`InkShare`); **Import a handwritten note** takes one in, always as a new note. Not the same
  as **Devices in step**, which keeps every note the same everywhere through the Lobster. Tools:
  **any colour**, **width**, **see-through**, the eraser's **whole**/**part** modes, a selection's
  **handles** (size, turn), **flip**, **hold to straighten**. (2.76) A page has a **size** (A4
  upright, A4 sideways, square, **long**, which grows). **Guides** (grid, dots) are drawn over the
  paper but never saved; **snap** puts a shape's ends on them. **Pressure feel**: light touch,
  normal, firm. **Filled** shapes. **The eyedropper** ("Pick from the page"). A **photo layer**
  holds a picture to trace over. The file's **version 3** carries these. (2.79) **The ruler**: a
  straightedge guide, moved with one finger and turned with two; a line started at its edge
  follows it.
- **The Sloth Express** ("the edition", "the paper"): a newspaper the Lobster makes at set times
  from the user's feeds. Motto: "Slowly digesting a rapidly changing world". Its parts:
  - **Plan**: the edition's settings, sent to the Lobster as an order.
  - **Masthead**, **top stories** (carried by several outlets), **sections**, the **markets
    strip** (from SlothDesk's prices), the **desk** (a persona's notes on the day, written in a
    chat and kept with "Keep on today's desk"), and the **language corners** (the day's stories in
    a tutor's language, with readings and key words).
  - **Contents bar**: the jump-to row under the top bar.
  - **Clean text** ("read it clean"): a story's own words without the page around it, read by
    the Lobster with the paper and kept on the tablet with its lead picture. **Page only**: a
    story without it (a Google News link, a paywall, a site that didn't answer), which opens its
    page. Avoid: "reader mode", "article view".
  - (Llama 2.6, Lobster 1.25) **Source pack** ("pack"): a set of feeds for your sections, yours
    (**Your feeds**) or imported from a file (OPML, Kagi's list, a pack saved here); each feed
    feeds one section. **Pack feeds**: the packs' feeds as the plan carries them (`pool`).
    **Outlet table**: what's noted about each outlet (country, language, read in full when free
    or **headline only**, what a tap opens, left out); never a rating. **Feed test**: the
    Lobster reading one link now to say what's in it. Avoid: "subscription", "source list",
    "bias rating" for the outlet table.
  - (Llama 2.7, Lobster 1.26) **Article**: one outlet's own telling of a story, kept with the
    story (`articles`). **Coverage**: how widely a story was carried (outlets, countries,
    languages). **The story's page**: a story with its coverage and every **source** (the story
    and its articles), each to read here, save for later or open. Avoid: "duplicates" for
    articles, "reach" for coverage.
  - (Llama 2.8, Lobster 1.27) **Joined by meaning**: stories the meaning model says are the same,
    across languages; the **joins** are kept beside the paper and laid over it. **Candidates**
    (`maybe`): what the Lobster found abroad by a story's names, shown only once confirmed. The
    **meaning model** is EmbeddingGemma, the same one as search by meaning. Avoid: "dedup",
    "clustering" in the app's words.
  - (Llama 2.9) **Summary** ("What we know"): lines written on the tablet from a story's sources,
    each with its sources' numbers, kept only if **the check** holds (a cited source says it, numbers
    and all). **Where accounts differ**: sources disagreeing on a fact. **Mark**: Corroborated,
    Accounts differ, Partly single-source or Developing, worked out from the checked lines and the
    coverage. **The writer**: what writes them, while charging or with the Express open. Avoid:
    "AI summary", "fact-checked" (it checks against the sources, not the world).
  - (Llama 2.10) **Context**, **Timeline**, **Impact**: the summary's other parts, each line checked
    like the rest (a timeline line starts with its date). **The whole story**: a story saved to
    Later as one text, under its lead's link with `#story`. **Writing in the background**: the
    writer run by WorkManager while charging, with the app closed.
  - (Llama 2.11, Lobster 1.28) **Round-up**: a headline that gathers several stories, found by its
    **round-up words** or two semicolons; left out or kept (marked), never joined or summarised.
    Avoid: "digest" or "newsletter" as the app's word (they're among the words it looks for).
  - (Llama 2.12, Lobster 1.29) **Ready by the time**: a paper started early by how long the last
    ones took (**gathering time**, `started` to `made`). **Breaking headline**: a story enough
    outlets carry within the time you set, sent between papers; a **look** is one check for them.
    **Golden set**: the known cases the tests hold the rules to.
  - (Llama 2.13, Lobster 1.30) **Ticker**: your symbols' prices under the masthead; a **look** is
    one round of requests to Tiingo; a **symbol's sheet**; a symbol's **names** (how a story names
    it); **your tickers in the news**. Avoid: "live" or "real-time" (IEX is one venue, and looks
    are minutes apart).
  - (Llama 2.14) **Spectrum**: how the outlets that carried a story **lean** (left, lean left,
    center, lean right, right, not rated), counted from the **outlet table** and the **ratings
    lists** (the built-in AllSides 2019 snapshot, a file you open; yours win). **Mostly from one
    side**: the share you set of the rated outlets, the same rule both ways. Avoid: "bias" as the
    app's verdict, "blindspot" (another product's word).
- **Atlas**: the world map on the tablet (Natural Earth, Equal Earth projection, borders **de
  facto**: as held on the ground). **Looks**: Night, White, Paper. **Relief**: the shaded relief
  layer, on or off. **Places**: the place a story or article names, found on the tablet, linking
  to the Atlas. A name several places share (Los Angeles, Vancouver, Georgia) goes to the one a
  region named right beside it says ("Los Angeles, California"), else to a country named
  elsewhere in the text if the places are of about the same size, else to the bigger place
  (1.45.1). A place opens on the map as itself (a city, a region), with what it is and, for a
  shared name, **why here** (1.46). **Your places**: two layers, each switched on its own chip on
  the map: **today's stories**, a round pin on each place a story names (its name and count
  beside it; a region that only says where a city is isn't pinned), and **your books**, a square
  pin on the country each is set in. A tap shows the headlines, each with **Read**, opened as a
  tap in the paper would; the card beside the map lists them by place.

## Weigh

- **SlothDesk**: paper trading, never real money. **Strategies** (rule-based, run on daily
  prices), **tickets** (the paper trades they produce, to mark how they went), **Ideas** (your own
  trade ideas, to review later) and **Calculators**. Prices come from the Lobster. A strategy is a
  **rule** (1.47): **branches** ("when … then"), each **condition** a **signal** compared with a
  value, another signal or its own **percentile**; an **action** (hold, rotate, scale); **sizing**;
  **exits** (back within, after N days, stop, trailing stop, target); a **brake**; an options
  **overlay**. A branch is held **while** its conditions hold, or **until** an exit; a condition
  only **to enter** (a filter, a crossing) doesn't keep it. Rules are data within set limits,
  never code; the four on the **shelf** are rules too. **Your rules** (1.48) are written in the
  **rule editor** as sentences of chips, or **copied** from the shelf; the **trading assumptions**
  (costs, check days, sizing, markets, carry) sit apart from the rule. Each version you **test**
  is a **try** (a copy brings the shelf's tries with it). A test's **report** answers **the six
  questions**: did it beat simply holding, did it hold up on years it never saw, could luck
  explain it, does it survive doubled costs, do nearby settings agree, have you followed it on
  paper. A rule on crypto alone counts a 365-day year. **The path** (1.49): every idea goes
  **Idea → Test → Paper → Review** on the Desk's front (the **Desk** tab; trade ideas with levels
  are on **Trade ideas**). An **idea** is in your words (why, what would prove it wrong, how sure,
  when to review it), kept as written; a **rule** tests it: the **Trader's draft** (a **rule card**
  the Desk reads and checks), one you write, or a **shelf** copy (a copy becomes an idea). **Paper
  it** puts a rule on **paper** for 60 days of **tonight's tickets** (only rules on paper get
  them), each marked **followed** or not with a **slip** (late, skipped it, traded early, changed
  the size, didn't trust it); a new tested version starts its 60 again. **Sunday's review**
  looks back on the week (Monday to Sunday): the tickets, each rule's week against holding, each
  idea against the week; then your **call** per rule (keep, change, take off paper)
  and **one line** for next week. A story's menu has **New idea from this story**. **Prices**
  (1.50): the Desk's order asks the Lobster for the shelf's series and whatever your rules read:
  any ticker, **crypto** (every day), **FX** pairs and any **FRED** series; bars carry **highs and
  lows**, for the **ATR** (a day's range as a share of the price) and **ATR stops** (risk per trade
  sizes against them). "Your rules need …" fetches what's missing; the daily order can be updated.
- **Sports**: the **leagues** you follow; **games** and **races** with their **results**, brought by
  the Lobster; **tables** counted from them. A game has **ratings** (Elo, or attack and defence),
  your **factors** (points, goals or places toward one side, each with a reason) and a **book**
  (the prices: money lines, the home side's **spread**, the **total**). It's **played out** many
  times for its chances; **fair odds** are 1 ÷ chance; the **edge** is the model's chance less the
  market's.

## House rules

- **Offline means offline.** The Llama never goes online; anything online is an order to the
  Lobster, which the user can see.
- **Nothing acts in the world.** No app sends mail, trades, buys or posts on the user's behalf.
- **The model never does the maths.** Counts, sums, dates, prices and areas are worked out in
  code; the model only words them.
- **Personal details stay out of the repo.** Tests and examples use neutral data; never the
  user's own books, people or messages.
- **Saved data uses JSON files, not new Room tables**, so updates never need a migration.
- **The design system is the source of look.** Type from SlothType, corners from SlothShapes,
  colours from SlothPalette; every clickable has a role. `scripts/check-design.sh` ratchets what's
  still typed by hand (Llama 2.18).
- **Long lists are lazy.** A screen that can hold dozens of rows (the paper, the archive, the
  Library) is a lazy list with a key and a content type per row, and work a row needs is done
  once and kept, never redone for every row in composition (Llama 2.15).
- **Only syntax-checked until CI.** Changes arrive as `git am` patches; CI's build is the first
  real compile, and its release is what Obtainium installs.

## Words to avoid

| Say | Not |
| --- | --- |
| catch | result, response, reply (from the Lobster) |
| order | request, task, job |
| the edition / the paper | newsletter, feed, digest |
| SlothBooks (your reading) vs Library (the app's reading) | using either for both |
| tutor / partner | teacher, bot |
| de facto borders | "real" borders, disputed borders |
| Weigh | Do (the old name) |
