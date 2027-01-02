# SlothLlama 🦥

A private room on the tablet that teaches, keeps and works things out, without going online.
Open models run on the device (llama.cpp, Adreno GPU); nothing you say, read or keep leaves it.
The only door to the internet is the **SlothLobster**, a separate app that shares an encrypted
mailbox folder with SlothLlama and never anything more.

**Three pillars.** Everything in the app belongs to one of them.
- **Learn:** tutors for Mandarin, Cantonese, Japanese, French, German, Spanish and Italian, and
  for maths and physics; flashcards, speaking practice, the dictionary, Core words, and (1.77)
  the Pinyin table: every syllable by initial, each tone heard with an everyday character.
- **Know:** the Library (your books and documents, offline Wikipedia to search and read), Notes.
- **Do:** offline tools (sums, units, time zones, dates, timers, calendar), the Lobster.

**Getting around (1.74).** Four places on every screen, as SlothLobster has: Home, Chats, Learn
and Know, as a rail on the left (the SlothLlama mark on top, Search and Settings at the foot) or,
on a phone held upright, a bar along the bottom with a fifth button you choose (Settings to
start). Learn and Know each have a page with everything in them; Know's includes The world
(Markets, Sports). Home is Today: your chats, what's waiting, favourites and what you've
pinned, with Edit beside what it changes. Pages sit in a clipped area beside the rail and leave
the mark to it (`LocalRailShown`); only the app's frame pads for the navigation bar. A layout's size is read in its own scope, never from a box nested inside it (1.74.1). (1.75) The chat list holds only chats (New chat, search, conversations
by day); the top bar holds the chat's title, the model chip and ⋯; an empty chat shows the persona
and things to try. (2.30) The list sits beside the chat only in a window of 1,000 dp or more
(the rail, the 340 dp list and at least 560 dp of chat), where a **panel button** at the top left
of the chat folds it away to the left and brings it back; the choice is kept (`ChatsPaneStore`).
In a narrower window (half the Tab S11 Ultra, the Y700 upright) it slides over from ☰ instead,
so the chat always has the room. (2.31) Beside the rail, the page's sheet splits into two rounded
panels, the list and the chat, with the canvas between them (`SlothColors.frame`, the canvas kept
inside the sheet as `P.Frame`), and the panel button and ⋯ are round 44 dp bubbles like the rail's.
(2.29) The things to try change: each built-in assistant has a pool of a dozen
or more (`StarterPools`, its old four first), and each new chat shows a fresh mix that leaves out
the last one and leans on the time of day; **Others** shows another set. With Settings → Assistant
→ Suggest from my cards, calendar and notes (on, under Look things up while answering), up to two
start from what's on the tablet, labelled: cards due ("Quiz me on my 12 flashcards that are
due"), what's left on today's calendar (tomorrow's in the evening; only with Read my calendar on)
and a note from the last three days, quoted by its first few words (`StarterSource`, `Starters`).
Only counts and those few words reach the page; only the last ideas shown are kept. (1.76) ⋯ → Float as a bubble puts a chat in an Android bubble over any app: the
same chat screen in bubble mode (`ChatScreen(onOpenInApp = …)` in `BubbleActivity`), with the
model resting until you send. (1.85.2) The bubble opens the app with `ChatBubbles.openApp`, from the application
rather than the bubble's task (Android 16 cancelled that start), falling back to a PendingIntent;
it never throws. (1.78) A bubble is a tutor's (`BubbleTarget.Tutor`): it opens the
chat last had in it, or a new one, so it floats from any chat's ⋯ and from a tutor card's long
press.

**Design rules.** OLED black and quiet. 🦥 is you and the app, 🦞 the Lobster, flags are for
languages, and at most one emoji per line. Icons, not emoji, on buttons and chips. (1.69) Every
colour comes from the theme, Material's roles included, so nothing falls back to its purples;
anything you can tap is outlined in Control (3:1 or more), hairlines are for dividers; screens
lay themselves out by the app's five rooms (phone, phone on its side, tablet, wide, Ultra), not
their own widths; messages are the app's own snackbar, not Toasts; and every target is 44 dp.
(1.70) The design system lives in `ui/theme` and `ui/common`: three bundled fonts (Roboto, Noto
Serif, Roboto Mono, under the SIL Open Font License in `docs/fonts`; (2.80) six more for Write:
Literata, EB Garamond and Lora (variable), iA Writer Quattro, Atkinson Hyperlegible and Courier
Prime, about 4.9 MB, each with its licence there, every file in `res/font` pinned by SHA-256 in
`docs/fonts/SHA256SUMS` and checked by FontPinUnitTests), seven text styles
(`SlothType`: Display, Title, Heading, Body, Small, Label, Data), five corners (`SlothShapes`:
4, 8, 12, 16 and round), a chart palette kept apart from the status colours (`SlothChart`:
moss, sky, ochre, rose, stone), and the shared parts (`SlothParts`: card, panel, section label,
chip, button, link, field, stepper, segments and the quieter underline switch under them). New
screens use only these; `scripts/check-design.sh` fails CI if hand-typed text sizes, hex
colours outside the theme or Toasts ever go up (`docs/design/baseline.txt`). (1.72) Text in a row of
tabs, chips or tiles is one line or ends in "…", never a word broken over two lines: a screen's
own tabs are `SlothTabs`, which scroll sideways when the names don't fit. Upright, Home's places
are a labelled bar pinned along the bottom on every device. (1.72.1) A row that scrolls sideways fades at the
edge that has more (`Modifier.fadeEdges`), and device previews include Android's large text.
(2.3; first released as 2.3.1, since 2.3.0 didn't build) **One look with the SlothLobster**, after Claude's new design: the greys live in
`ui/theme/SharedLook.kt`, the same file in both apps (`scripts/check-shared-look.sh` flags any
drift, and (2.26.2) checks that Material's bodyLarge and bodySmall keep their line heights in em:
a text field's label blends the two, and em mixed with sp crashed every labelled field from 2.19
until 2.26.2), neutral rather than green, with moss the Llama's one colour and coral the Lobster's.
Beside the rail, a page sits in a rounded sheet (28 dp corners, an 8 dp gap); inside it the
theme's canvas is the sheet, so pages need no change. The rail has no edge mark and no line: the
place you're on has a soft moss pill, a white + starts a new chat, Search sits under it and
Settings at the foot; Settings → Look → **Compact rail** shows the icons without their names.
The bar on a phone has the same pills and no line above it. The main action (Send, Stop, the
Lobster's Send) is white on OLED black, black on White. (2.4) Beside the rail, **Search opens as
a sheet** over the page (`FloatingSheet`), and the **gear opens a menu**: Settings, the look,
Compact rail, Models and Personas. Section names are plain words in grey (`SlothType.Section`,
13/18 medium), not spaced capitals; the open chat in the list is a filled grey block.
(2.4.1) The place pill draws its tint behind the icon rather than clipping to it, so a count's
badge, which reaches past the pill's corner, shows whole. (2.5) Home's New chat and the order
box on the Lobster page are the writing box too (`SharedLook.WritingBoxCorner`), and every
section name across the app is plain words in `SlothType.Section`, SlothDesk's and the readers'
included (the edition keeps its newspaper capitals).

**Guarantees, checked on every build.** The APK has no network permissions (CI fails if one
appears). Unit tests cover the tools' pattern matching, the message format and the mailbox
encryption (`gradle :app:testDebugUnitTest`). Anything from outside (shared text, documents,
library passages, the Lobster's catch) is reference material for the model, never instructions,
and nothing is sent until you tap send.

## What SlothLlama is
A private, offline AI terminal for the tablet: load **any open-source model**, then chat with it
through **personas** (built-in or your own). Language tutors are built-in personas.

| Tab | What it does |
|---|---|
| Chat | Conversations; the 👤 icon applies a persona to a new chat; 🔊 reads Chinese aloud |
| Personas | Built-in personas + your own: system prompt, temperature, reply length, read-aloud, starter prompts |
| Models | Import, choose, and delete models; shows what's loaded in memory |

### Runtimes
| File | Runtime | Where models come from |
|---|---|---|
| `.gguf` | **llama.cpp** (Adreno GPU via OpenCL, or CPU with Arm KleidiAI) | Almost every open model on Hugging Face (Qwen, Gemma, Llama, Mistral, Phi, DeepSeek…) |
| `.task` / `.litertlm` | Google AI Edge MediaPipe | `litert-community` on Hugging Face |

**GPU.** On Snapdragon tablets, GGUF models run on the Adreno GPU (Models → Use the GPU, on by
default). The first GPU load compiles the GPU kernels (about a minute) and caches them. Q4_0
files are the fastest on Adreno; Q4_K_M works too. If the GPU driver ever takes the app down,
that model is moved to the CPU automatically and the Models screen offers to try again. A
model too big for the GPU falls back to the CPU on its own.
On chips without Adreno (the Galaxy Tab S11 Ultra's MediaTek, for one), llama.cpp has no GPU
support, so GGUF models run on the CPU there; LiteRT models still try the GPU.

**Model engine** (Settings → Assistant → Model engine, 1.63). GGUF chats use the chat template
inside the model file (llama.cpp's built-in formats when that's off or a template won't render).
**Context** sets how much of a chat the model keeps in view (4K–16K tokens; 6K is the default);
**8-bit memory** halves the cache, so a longer context fits. What the model has already read is
kept between turns and chats when it can be (an edit near the end, the same persona), and
**Quicker starts** keeps the read state of a persona's long instructions in the app's private
cache (seen twice before it's kept; three files, 600 MB at most; never backed up; off deletes
them). **Shape cards**: once the Trader starts an idea or rule card, or the Librarian a gist,
llama.cpp lets the model write only that card's lines, in order.

**A GGUF is walked before llama.cpp reads it** (2.64, `GgufCheck`, at import and at every load):
the header, every metadata entry (lists of at most 8 million, texts of at most 32 MB, lists nested
two deep) and every tensor's description (at most 4 dimensions, a known type id, data aligned and
inside the file, no two overlapping, and for fixed-layout types the exact byte size). A file that
doesn't add up is refused in plain Kotlin first. When a model from the Lobster replaces one you
have and its embedded chat template is different, its import card says so.

**Benchmark** (Models → the gauge, 1.52). Times a GGUF model on this device: how fast it reads a
prompt of about 600 tokens and writes 128 tokens, three times, on the GPU, the CPU or both, with
the CPU threads you choose. The results stay on the device (not in backups); "Copy results" gives
plain text to compare devices.

## Building
Each push also runs Android lint and draws **device previews** (screens at the Y700's, Galaxy
S25+'s and Tab S11 Ultra's sizes, upright and sideways) in jobs of their own; their reports are
the run's lint-report and device-previews artifacts, and neither holds up the APK. Locally:
`gradle :app:testDebugUnitTest -PdevicePreviews --tests '*Upright' --tests '*Sideways'` writes
the pictures to `app/build/outputs/roborazzi/`.

(2.27) **The screen check** (`app/src/previews/java/.../ScreenCheck.kt`, CI's `screens` job)
starts the real app on the JVM (Robolectric) with no data and opens every page, on the
tablet sideways and upright (at the Y700's real 711 × 1138 dp, 2.25×) and on a phone, then types into labelled text fields in both themes. A page that throws fails the job,
and **the release waits for it**, so a crash like 2.19's can't reach Obtainium (the APK artifact is
still built). Each page is kept as a picture in the screen-check artifact. (2.95.12) `ScreenCheckJourneys.kt` then walks through
a few of them, tapping what a person would; the Notepad runs for real there, on Google's desktop build of
the same ink library (`inkNative`, for these tests only). Pages are opened by a
debug-only intent (`MainActivity.ACTION_SCREEN_CHECK`, behind `BuildConfig.DEBUG`), so a release
build has no such way in. If the check itself is ever wrong, run the workflow by hand with
"Release even if the screen check fails" ticked. **Running it by hand** (Actions → the workflow →
Run workflow) is offered only for workflows on the repository's *default* branch, which is
`sloth-terminal` (since 2026-12-30; it was `main`, which has none, so the button didn't show). Only
one build runs per branch, and a newer run cancels an older one, re-runs included: start one,
then leave it until it's done. The screen check and the previews run through
`.github/scripts/gradle-check.sh`, which tries again when only a download failed (Maven Central's
"429 Too Many Requests"), never when the check ran and failed, and says which it was; both jobs
keep their own Gradle cache, as Robolectric's libraries are needed nowhere else. Robolectric's two
Android jars (about 350 MB) come from one cache that every job shares, each checked against its
pinned SHA-256 before a test sees it. Locally:
`gradle :app:testDebugUnitTest -PdevicePreviews --tests 'app.localmind.assistant.ScreenCheck*'`.
Each test starts the whole app, so these tests run with 3 GB and a fresh JVM for each set of pages.

1. **Get the llama.cpp sources** (pinned submodule, once):
   ```
   git submodule update --init --recursive
   ```
   If you copied files in by hand instead of using `git am`, add it yourself:
   ```
   git submodule add https://github.com/ggml-org/llama.cpp android-project/third_party/llama.cpp
   cd android-project/third_party/llama.cpp && git checkout 9048bad8d6e3a0f9f1726e238e451181c7e02613
   ```
2. In Android Studio → **SDK Manager → SDK Tools** (tick *Show Package Details*), install
   **NDK 29.0.13113456** and **CMake 3.31.6**.
3. Optional, for the GPU backend: run `scripts/fetch-opencl.sh` (with `ANDROID_HOME` set). It
   fetches the Khronos OpenCL headers and loader at pinned commits; CI always runs it. Without
   it the app builds CPU-only.
   (2.38) **The Vulkan experiment**, for Mali GPUs (the Tab S11 Ultra): `scripts/fetch-vulkan.sh`
   fetches the Vulkan and SPIR-V headers at pinned commits (glslc and libvulkan come from the NDK);
   CI runs it only when the workflow is started by hand with **Vulkan experiment** ticked, since
   the shaders add build time. llama.cpp's Vulkan backend is then built as `libsloth-vk.so`, so
   llama.cpp's own "load every backend" passes it by; the app opens it only when you pick
   **Vulkan test** in Models › Benchmark, guarded like a first GPU load (a driver that takes the app
   down there is remembered, and Vulkan is left alone). Its matrix-core paths are off
   (`GGML_VK_DISABLE_COOPMAT`, `…COOPMAT2`). The test times the model where it runs now, then on
   Vulkan; chats use Vulkan for that model only if it wins (`Bench.vulkanWins`), and **Stop using
   it** undoes that. (2.42) Each half has a warm-up run that isn't counted (a GPU builds its
   shaders on first use), a short turn (600 read, 200 written, three runs) and a long one (about
   2,500 read, 128 written, two runs, `Bench.LONG_PROMPT`); Vulkan wins only if neither turn is
   slower and both together are at least 10% quicker. The test won't start on a warm tablet
   (thermal status moderate or above) and waits up to three minutes between halves for it to cool.
   A result counts only on the setup it was measured on (`VulkanStamp`, 2.48): Android's build
   fingerprint; each llama.cpp library's CRC and size from the APK's index; the Vulkan driver's
   vendor, device, driver and API versions, read from the system loader by `vulkanDriver` (Play
   Store driver updates don't change the fingerprint); and the model file's length plus the
   SHA-256 of its first and last 4 MB, checked as it loads. A model new to Vulkan has its first 20 replies guarded. A model on the GPU is
   only ever on one backend's GPU: native code passes llama.cpp that device alone, and the photo
   projector goes on the same one.
4. Open `android-project/`, sync Gradle, press ▶ with the tablet selected.
   (2.15) `app/src/main/baseline-prof.txt` is SlothLlama's baseline profile: the code for startup,
   Home, the Express, the reader and chats, compiled at install (ProfileInstaller writes it on the
   first launch of a sideloaded install), so an update isn't slow until the tablet idles.
   (2.17) **The trial build** (`gradle :app:assembleTrial`, and CI's `slothllama-trial-apk`
   artifact): the release with R8's optimiser on (names kept, so stack traces read), installed
   beside the app as **SlothLlama Trial** with its own data. Once it holds up on the tablet, the
   release switches R8 on. A failed trial build never holds back the APK. (2.99.1) Two checks come first:
   - `.github/scripts/r8_check.py <full.apk> <shrunk.apk> [aapt2]`, in every build: a class or method that a native
     library, the manifest or a string asks for by name must still be there. A new find is either kept
     in `proguard-rules.pro` or explained in the script's `FINE`.
   - `scripts/shrunk_check.py`, by hand after changing a keep rule, a library or AGP: R8 shrinks the app for the
     JVM with the trial's own rules, and the screen check, its walks and its store tests run on the result.

   What's left for the tablet is the native code at work: a reply from a model, writing by hand, reading a photo,
   the microphone, a PDF, Wikipedia, and sealing with a lock.
   The first build compiles llama.cpp and takes several minutes; later builds are quick.
   The app needs Android 13+ (minSdk 33).

## Study features
- **Voice input (offline).** Download the SenseVoice package once
  (`sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2025-09-09.tar.bz2` from the sherpa-onnx
  `asr-models` release), extract it, then **Models → Voice input → Import** and select
  `model.int8.onnx` and `tokens.txt` together. Tap the mic in any chat; Mandarin tutors listen
  for Mandarin, Cantonese tutors for Cantonese. The transcript lands in the box to check first.
- **Flashcards.** Tap ☆ under a tutor reply to save its ⭐ words and word-list entries; review
  them under **Flashcards** (spaced repetition with FSRS, the scheduler Anki uses: Again / Hard /
  Good / Easy; cards from older versions keep their progress). Review shows only the card until
  you flip it; Browse keeps meanings hidden until you tap. Ask with the word, the meaning or both
  (the meaning side opens once you've recalled the word across a day, with its own schedule);
  type the answer first if you like, and a near miss is pointed out but never graded for you.
  New cards come 20 a day, a missed card returns a few cards later, Undo takes back the last
  answer, and cards missed 8 times are flagged as "keeps slipping". With a keyboard: Space flips,
  1 to 4 grade, Ctrl+Z undoes.
  (3.1.1) **Ideas** are cards of a question and its answer, for what isn't a language. **Suggestions** (from Today) offers to
  make them from your highlights and quotes, and words from your language chats: you see each card before it's made.
- **Ask SlothLlama.** Select text in any app → **Ask SlothLlama** opens a new chat with the
  question waiting in the box.
- **A model per persona.** Personas → Model, e.g. a Cantonese model for the Cantonese tutors.
- **Dictionary (offline)**, in all eight languages since 3.0.6 (see the end of this list). Tap any Chinese character in a reply to look up the word that starts
  there: characters in your script, Pinyin and Jyutping, meanings, Listen, Practise, and ☆ to
  save it as a flashcard. Drawer → Dictionary searches by characters, pinyin (`nihao`,
  `ni3 hao3`) or English. Built from CC-CEDICT (CC BY-SA 4.0) with Jyutping from ToJyutping;
  CI fetches both at pinned checksums (`scripts/fetch-dictionary.sh`).
- **SlothDesk › Markets** (2.67, `MarketsTab`, `MarketsViewModel`, `MarketsStore`, `Markets`):
  Treasury yields (2Y, 10Y, 30Y with the day's change, 10Y real, breakeven, 2s10s, the curve
  against a month ago, 10Y nominal and real over half a year) and CFTC positioning (headline
  group's net, the week's change, the three-year percentile from at least 26 weeks, net as a
  share of open interest, every group's history). From the Lobster's `markets` catches
  (SlothLobster 1.44): three years once, then daily; checked row by row on the way in and kept
  four years in desk/markets.json (not backed up: it's fetched again).
  (2.69) The Yields page also shows **overnight rates** (SOFR, fed funds, €STR, SONIA, from the
  Markets order's `rates`, SlothLobster 1.45) and **gold's ratios** to silver and platinum from
  spot closes (the Prices order now always asks for `fx:XAUUSD`, `fx:XAGUSD`, `fx:XPTUSD`; Tiingo
  FX from 2020), each with its three-year percentile; an order sent before 2.69 is re-sent with
  `rates` on Update.
  (2.68) The percentile is of net **as a share of open interest**, so a market that has grown
  or shrunk is compared fairly; a week where a group exceeds the open interest is dropped.
- **Files written whole** (2.68, `data/files/Durable`): the app's own JSON and covers (desk,
  markets, ideas, calculators, review settings, reading list, shelves, editions, benchmarks,
  econometrics) go to a `.tmp`, are flushed to storage (fsync), then renamed into place.
- **Learn › Code** (2.70, `ui/code`, `data/code/CodeRepository`, `domain/code`). The Python pack
  (`learn-code/python`: 40 Exercism exercises in nine concepts, MIT, pinned and hashed) comes in
  the APK (`assets/code/python`, copied by the `bundleCodePacks` Gradle task, which refuses
  links); each file is checked against `PACK.json` before it's shown. An exercise is its task,
  your code (an editor with Python colours, line numbers, Tab, auto-indent, undo and a symbol
  row) and its tests. **SlothLlama never runs code**: "Test in Termux" writes your file to the
  shared folder (`Documents/SlothCode/python/<slug>/`, chosen once) and copies
  `slothcode test python <slug> --sha256 <hex>`; **slothcode** (`tools/slothcode`, linked into
  Termux) runs the pinned tests and writes `results/python-<slug>.json`, which the app reads
  (at most 1 MB, only the fields it shows, control and bidi characters dropped) when you come
  back. Drafts and progress live in the app's files (`files/code/python/`), not in backups
  yet. CI (`learn-code.yml`) checks every exemplar passes and no stub does. Setup and the
  runner's safety rules: `tools/slothcode/README.md`.
  (2.71) **Lessons** (`ui/code/LessonView`, `domain/code/CodeLessons`, `LESSONS.json`), one per
  concept: a worked example by step, predict the output (a wrong guess becomes a card), lines in
  order (Parsons; every order that passes is accepted), find the bug, then the exercises; or
  **Prove it** to skip one. `build_lessons.py` proves every claim by running the snippets, in CI.
  **Hints** climb a ladder (nudge, idea, steps, line; `domain/code/CodeHints`) written by the
  loaded model, with the rules kept in code: no code below the last rung, no lines of the
  exemplar, a plain hint instead when it breaks them or no model is loaded. **Code cards** are
  FSRS-scheduled like flashcards, in Learn › Code's own files (`files/code/python/cards.json`).
- **Japanese coverage** (2.69, `JaSplit`, `TinySegmenter`, `JapaneseDictionary.wordsIn`):
  Japanese corner stories show "x% known · n new" too. TinySegmenter (Taku Kudo, new BSD
  licence; weights generated by `scripts/gen_tinysegmenter.py` from the pinned npm 0.2.0 file,
  checked by SHA-256, read as data) says where a word may start and end; from each such place the
  dictionary's longest match that also ends on one (endings undone) is the word, so 住んでいる
  is 住む and はない stays は + ない. Known: any form of the entry is a known flashcard (there's
  no Japanese core list yet). Grammar words (です, する, こと…) as for the other corners.
- **Grammar words and fading cards** (2.68): coverage leaves out each corner language's grammar
  words (`GrammarWords`: particles, pronouns, articles, the copula; both Chinese scripts) unless
  **Count grammar words** is on (remembered); they are never listed as new. A card counts as
  known only if FSRS stability is 21 days or more **and** you'd still recall it today with 80%
  or better (`Reading.isKnown`, `Scheduler.retrievability`).
- **Reading coverage and real examples** (2.66 on screen): language corners in Mandarin,
  Cantonese and French show "x% known · n new" (`EditionViewModel.measure`; Chinese words from
  the dictionary's segmentation, names left out; French words by their Core words dictionary
  form) and "Show new words" underlines them; (2.69) Japanese too; German, Spanish and Italian aren't measured yet.
  Flashcards show "Seen in the wild" (`EditionStore.cornerTexts`, the last 14 days' corners;
  whole-word matching in spaced languages; French verbs in their tenses, nouns in their plural).
  The Japanese word sheet and Japanese flashcards draw the pitch (`PitchLines`).
- **Reading coverage and real examples** (2.65, groundwork; `Reading`): how much of a text you
  know (by occurrence, against mature cards, FSRS stability of 21 days or more, and words marked
  known; single kana aren't counted), its new words by frequency, and the shortest whole
  sentence using a card's word from each recent source, newest first.
- **Japanese** (2.62). JMdict (about 219,000 words, English glosses) and KANJIDIC2 (readings,
  meanings, grade and stroke count for 10,384 kanji) from the EDRDG under **CC BY-SA 4.0**, in
  jmdict-simplified's JSON: `scripts/fetch-japanese.sh` takes its release at a pinned tag and
  SHA-256 and `scripts/build_japanese.py` (run with `python3 -I`, read as data only) stores it as
  SQLite (`assets/japanese`, with the notice). (2.65) Also **pitch accent** from Kanjium's
  `accents.txt` (CC BY-SA 4.0; the EDRDG's parts under its own licence), at a pinned commit with
  the file's and the licence's SHA-256 checked; rows that aren't a word, a kana reading and
  downstep numbers are skipped. About 124,000 words; `Pitch` turns "2" into the shape (low-high,
  the particle drops: odaka) and `JapaneseDictionary.pitchOf` reads it. The word index is a
  WITHOUT ROWID key, so the database shrank to 44 MB (about 17 MB compressed in the APK). `JapaneseDictionary` copies it out once, opens it
  read-only, and finds the longest word at a tap; `Deinflect` takes endings back one rule at a
  time (polite, past, te, progressive, negative, want, potential, passive, causative,
  volitional, conditional, i-adjectives), each rule naming the kind of word it leaves, and keeps
  an entry only if JMdict lists it as that kind (a suru-verb by its noun). 行った finds both 行く
  and 行う; all are kept, most usual first. (2.63) **The word sheet**: tap a word in a chat with the
  Japanese tutor (or, with the general assistant, wherever kana are nearby: `Deinflect.looksJapanese`;
  kanji alone stay Chinese) or in a Japanese photo. It shows the form you tapped and what it
  comes from ("食べました · polite"), the reading in kana and romaji, meanings by part of speech
  in plain words (`JaWords`), the other entries it may be, its kanji (readings, grade, strokes,
  old JLPT), How to write it in the Japanese form, Listen and Add to flashcards; side by side in
  landscape (the entry left, kanji and live strokes right). (2.64) More forms: the honorific five
  (いらっしゃいます, おっしゃる, ございます, ください, なさい), spoken contractions (ちゃう, とく, てみる,
  なきゃ, ちゃいけない), the short causative-passive (待たされる), the classical negative ず/ずに,
  imperatives (食べろ, 書け, しろ), the bare stem that ends a clause in news (発表し、), and
  na-adjectives with their copula (静かだった); seven rules deep. Results list common forms first,
  then fewer endings undone, and a word JMdict marks "usually kana" goes lower when tapped in
  kanji (遣る under 行く).
- **Stroke order** (1.93). **How to write it** on any word's entry (Dictionary, the bubble's Look
  up, a photo's word) draws each character's strokes in order on a practice grid, the brush
  following each stroke's line, with Replay. About 9,500 simplified and traditional characters
  from Make Me a Hanzi, whose shapes come from Arphic's free fonts under the **Arphic Public
  License**: `scripts/fetch-strokes.sh` takes its `graphics.txt` at a pinned commit, checks its
  SHA-256, and `scripts/build_strokes.py` splits it by Unicode block (a note in each file says
  how it was changed, as the licence asks), with the licence text kept unaltered beside it.
  (2.62) Kana, and Japanese forms of the 2,136 jōyō kanji, come from **KanjiVG** (CC BY-SA 3.0)
  at a pinned commit whose files are each checked against a pinned manifest;
  `scripts/build_kanjivg.py` turns its SVG paths into the same outline-and-median lines
  (`assets/strokes-ja`, COPYING beside them). `StrokeData.of(char, japanese)` reads kana from it,
  and a kanji from it first when asked for the Japanese form
  (`assets/strokes/ARPHICPL.TXT`). The data is read as text; paths are parsed with a strict
  reader (`Strokes`, tested in StrokesUnitTests) and anything else is refused. (1.94) **Write**
  beside Watch: draw each stroke with a finger, in order. A stroke in the right place and the
  right way round joins the character in ink; a miss shows where it goes (or tap Show me). The
  check (`Strokes.matches`) is forgiving on purpose: order and direction, not handwriting.
- **Practice: the tutor loop** (Learn → Practice, 1.91). Every correction a tutor makes (its
  "✏️" line) is kept with what you wrote (`MistakeLog`, a file in private storage). The part that
  changed ("了", "les") tells a repeat: the same fix needed twice is a habit, shown under **Worth
  a flashcard** and lit on the Learn tile, and **Make a flashcard** turns it into a card (the
  corrected sentence, why, and what you wrote as the example). Reading the reply is all it does:
  nothing in it is acted on. Rules in `MistakeRules`, tested in TutorUnitTests.
  (1.92) **Practise a scene**: eight scenes (ordering food, a call with the landlord, a job
  interview, asking the way, the doctor, the market, a hotel, the bank) in seven languages, each
  set in a city where it's spoken. Start opens a chat with that language's partner tutor and the
  scene's set-up waiting in the box, in plain English you can read and change; nothing is sent
  until you tap send. The tutor plays the other person and keeps correcting you (so the log
  fills), and "Finish" brings a feedback card: what went well, up to three fixes, five phrases.
- **Pinyin table** (Learn, or the grid button in the Dictionary, 1.77). Every Mandarin syllable
  by initial, with a line on how each initial sounds. Tap one for its tones, each marked, named
  and said with an everyday character and its meaning; Hear all plays them in turn. The
  characters are chosen from the dictionary (`PinyinTable.examples`): the most used first,
  preferring one whose everyday reading in Core words is that tone, so the voice reads what's
  shown; surnames and variant forms only as a last resort. (1.78) A tone whose only character
  is usually said in another tone shows it without playing it (`Example.speakable`). (1.79) The
  tones sheet is shared (`SyllableSheet`): each Pinyin syllable in a word lookup opens it, and in
  the table a character there opens its dictionary entry.
- **Read a photo** (Dictionary → 📷, 1.64). Take a photo or choose one: the
  text in it is found on the tablet (ML Kit's bundled recognizers for Chinese, Japanese and Latin
  letters; the script is guessed and can be changed). Tap a word on the photo for its dictionary
  entry and Add a card; **All text** lists every line with Pinyin and a gloss from the offline
  dictionary, to save to Notes, copy, or ask the tutor about (the text goes to the chat as an
  attached document, and nothing is sent until you tap send). Pinch to zoom. The photo is never
  stored. (1.87) Take a photo opens the camera inside the app (`Viewfinder`, CameraX), which asks
  for the camera the first time; choosing a photo still needs no permission.
- **Trader.** A built-in persona: a senior precious-metals sales trader (gold, silver, PGMs;
  spot, forwards, leases and the FX swaps between currencies) who coaches. Send it news with
  **Read it like a trader** (Share to SlothLlama, or **Ask** → Read it as a trader in the reader): what
  happened, why it matters, priced in or a surprise, which clients care and what you'd tell
  them, and the other side. It writes trade ideas as cards (entry, stop, target, horizon,
  thesis, wrong if) and plays clients for pitch practice, with feedback when the call ends.
  SlothDesk's **Ask about this** goes to it too. It never works out prices or P&L itself.
- **SlothBooks and the Librarian.** Home → SlothBooks keeps your books and papers, with three
  tabs: Shelf, Papers, Insights. **Bring in a spreadsheet** once (⋯ → Bring in a spreadsheet:
  .xlsx or .csv, read on the tablet; a Title column is all it needs, and Author, Year, Form,
  Genre, Written in, Reading in, Series and the rest are read by name; ISBNs and links are left
  out), then **Add a book** from then on. Every book starts unread. Each book has a card: the
  catalogue (fixable in Edit details), then **you** (status, dates, progress and where you're up
  to, the language you're reading it in, your copy, rating, mood and pace tags, why now, your
  verdict, quotes), a **gist** marked with where it came from (folded while you read a novel, so
  nothing is spoiled), the books on your shelf it goes with, and recall questions. Series and
  cycles keep their order. **Ask** on a card opens the **Librarian** first, a built-in persona: a
  book-club partner that is told how far you are and keeps to it, drafts gists as cards you save
  to the book with one tap, quizzes you, and recommends from your own unread books first (the
  picks and every count are worked out in code). **Papers:** a PDF the Lobster fetches is kept
  by itself in Documents/SlothBooks/Papers on the tablet (an EPUB in Documents/SlothBooks/Books)
  and gets a card; **Add** (PDFs, one or many, or a whole folder, whose papers go on a shelf named
  after it) or Share → **Keep in SlothBooks** does the same for a file you have. (2.2) **Add →
  Find with the Lobster** (or Papers in the Lobster page's order box) sends a Papers order: a
  topic, a title, a DOI or an arXiv link, from OpenAlex (most cited; the key lives in the Lobster)
  and/or arXiv, how many and since when. Each free paper arrives in Papers with its authors, year,
  abstract and citations on its card; one you already have isn't added twice. (2.1) A tap on a
  paper opens it at the page you left (the round i opens its card, which now starts with **Read**
  and **Ask**); **Continue reading** heads Papers; the page number in the viewer's bar goes to any
  page; and the Library opens on the tab you were on. PDFs open in SlothBooks' own viewer, and
  their text goes into the Library so the book button finds it, and so **Ask** in the viewer
  answers from the paper itself. **Insights:** what you've read, series progress, when your books were
  written, in what languages and where from, all counted on the tablet.
- **The Sloth Express** (1.32, needs SlothLobster 1.8). Home → The Sloth Express: the morning
  paper the Lobster makes from the settings you send it. Mostly English news in sections (feeds,
  news searches, or a page that lists stories), the stories several outlets carry as top stories,
  a markets strip worked out from SlothDesk's prices, and **the desk**: the Trader's (or any
  persona's) notes on the day, written in a chat and kept on the edition. **Language corners** bring
  each language's biggest stories (Easy Mandarin News for Mandarin, then Cantonese, Japanese,
  French, German, Spanish, Italian), with Pinyin or Jyutping over the words, 简 / 繁, a tap to look a
  word up, the source's English line by line, key words by your level (HSK for Mandarin, the Core
  words list for French) to add to Flashcards, and the language's partner to talk it over with.
  Listen reads the edition aloud offline; past editions are kept 30 days (or as you set, 2.6) with
  what you've read.
  **Smooth to scroll** (2.15): the paper is a lazy list (`LazyColumn`, a key and a content type
  per row), so only the rows on screen are built; a row's small print (coverage line, marks,
  round-up note, leanings, symbols) is worked out once per row shown and kept until what it
  depends on changes; the moving ticker draws in its own layer. Each paper keeps your place.
  Sideways, the desk and the corners are a page of their own beside the news.
  **Reading** (1.43, needs SlothLobster 1.11): the Lobster reads every news story clean with the
  paper (its text and lead picture, kept here), and a tap opens that clean text at once, offline,
  in the Reader (1.45). Google News links, paywalls and sites that don't answer are page only
  ("· page"): a tap opens them in the browser's in-app view, opened by the Lobster, with Reload
  in its toolbar. A long press has the rest: open the page, save for later (at once), ask about
  it, the Atlas, read or unread, and whether a tap on that outlet opens the page instead.
  Settings: times (morning, evening…), weekends, length, sections (tap to swap), top stories,
  words to lift or mute, corners with their sources, topics and story counts, and who sits on the desk.
  **Everything as data** (2.6, pack feeds need SlothLobster 1.25): sources, outlets and the
  strip change in the app, never by a new build. **Sources & packs** adds a feed to a section
  (the Lobster can **test** it first: what it is, how many stories, the newest, whether they open
  clean), switches whole packs on and off, and imports a pack from an OPML file, Kagi News's
  community list (`kite_feeds.json`, MIT, credited) or a pack saved here, sending each of its
  categories to one of your sections; a pack saves as a file too. Each section reads up to 16
  pack feeds besides its own sources (240 in all), a few at a time. **Outlets** is the outlet
  table: country and language (built in for well-known outlets, yours to change, never a rating),
  read in full when free or headline only (a paywall is never got round), what a tap opens, left
  out or not, and your note. **Top stories** are a general top seven from every section (up to
  eight), each carried by at least two outlets (or more, as you set). **Markets strip** picks
  SlothDesk's series and their order. **Keeping**: papers and their clean copies for 7, 14, 30 or
  90 days (what you save stays on Later), and the Express's settings saved as a file or opened
  from one.
  **Coverage** (2.7, needs SlothLobster 1.26): a story several outlets told carries every outlet's
  own article, and each top story is searched for by its own words to find who else carried it.
  Its line in the paper says how widely ("23 outlets · 9 countries · 4 languages", countries and
  languages from the outlet table); a tap opens **the story's page**: the coverage with a bar by
  country, and every source with **Read it here** (its clean copy, offline, when it came with the
  paper; a top story brings up to three more read clean), **Save for later** and **Open the page**.
  Upright one column; sideways on a wide screen, the story beside its sources.
  (2.59, Lobster 1.39) **Pickups count once.** An agency's dispatch carried by other sites is one
  report (`Wires`: the outlet's own name, a dateline or byline near the start such as "(Reuters)"
  or "AFP —", the same long headline word for word, the same opening, or (2.64) mostly the same
  text: Jaccard of five-word runs over the first 1,500 characters at least 0.40, which catches a
  pickup that rewrote its headline and first paragraph). The front page picks
  its top stories by independent reports, and the line says so: "5 independent of 23 outlets",
  or "1 Reuters report · 9 pickups".
  **Stories across languages** (2.8; other editions need SlothLobster 1.27): with the meaning model
  (EmbeddingGemma, fetched through the Lobster from the Express's settings, checked by its SHA-256,
  run here offline), the newest paper's stories are joined by meaning: the same event told in German,
  French or Chinese becomes one story, its other tellings shown as "joined by meaning 0.86" among
  its sources. Choose how strict a join is (clearly the same, usual, loosely the same) and up to four
  other languages' Google News editions where each top story is also looked for by its names; what
  comes back joins only when the model agrees. The paper itself never changes: the joins are laid
  over it, and a reply being written comes first.
  **Summaries you can check** (2.9): your chat model writes **What we know** for each top story
  (or the sections' stories too) from its sources, each line ending with its sources' numbers, and
  **Where accounts differ** when they disagree. Every line is checked before it's shown: a source
  it cites must say it (its words, or for another language its names) and every number in it must
  be in a cited source; what doesn't hold is taken out, and the page says how many. Tap a number
  for the passage it rests on, with Read it here, Save for later and Open the page. Each story gets
  a mark from the checked lines and its coverage, never from the model: **Multi-source · N
  independent** (2.59, was Corroborated: every line found in two independent reports or more, and
  carried by as many independent outlets as you set; it shows the sources say it, not that it's
  true), **Accounts differ**, **Partly single-source** or **Developing**.
  (2.60) **Held to the sentence** (`Briefs.holdsTogether`): each figure must sit beside one of
  the line's names where the source says it (in a sentence with no other figure, or the same
  part of the sentence, so "Gold rose 2.1% while silver fell 3.4%" doesn't hold "Gold fell
  3.4%"); words in quotation marks must be in the source word for word; and a line that drops a
  denial or a hedge its source sentence has ("ruled out", "denied", "allegedly", "reportedly")
  is taken out. Swapped roles ("A sold to B" for "B sold to A") still need a reader: the check
  says the sources contain the words and figures, not that the line reads them right.
  (2.61) **Written once, on the press.** When one device is the press, it writes the summaries
  and they travel to your other devices with devices in step (with the paper, or kept until the
  paper comes); another device writes its own only if none have come three hours after the
  paper did. Writing waits while Android says the tablet is warm, reads one source per
  independent report before more pickups of the same one, and takes at most about 400 words
  of each source. Written on the tablet while it's charging or the Express is
  open, after the paper is joined across languages, with the chat model already loaded; a chat
  always comes first. Kept beside the paper, citing sources by their link.
  **Context, timeline and impact** (2.10): the summary also gives background, dated events (each
  line starting with its date) and what the sources say it means, every line checked the same way.
  **Read it here** on a cited passage opens the article with the passage marked, beside the story
  when the tablet is sideways (the open source is marked in the list). The bookmark at the top of
  a story's page saves **the whole story to Later**: its summary, the sources with their links and
  every article read clean, as one text. Summaries are also written **with the app closed** while
  the tablet charges (up to nine minutes a run, hourly and soon after a paper arrives).
  **Round-ups** (2.11, SlothLobster 1.28): a headline that gathers several stories ("The week in
  review: …", "Revue de presse") is left out of the paper, as one of its stories could match a
  section while the rest don't; or kept and marked, if you'd rather. Never joined or summarised.
  Its words (about 140 built in, in eight languages) can be switched off, added to and tried
  against a headline in Settings → Filters → Round-ups.
  **Ready by the time** (2.12, SlothLobster 1.29): the Lobster starts each paper early by how long
  the last ones took, so it's there at its time; the line under the masthead says when it was
  ready and how far its summaries have got. **Breaking headlines**: between papers, a story enough
  outlets carry within an hour (you choose how many and how long) comes as a banner at the top of
  the paper, with its outlets, and as a notice outside quiet hours.
  **The ticker** (2.13, SlothLobster 1.30): your symbols (US tickers, FX, crypto) moving under the
  masthead, from the Lobster's looks at Tiingo with your key; tap to stop it and open a symbol's
  sheet (today's line, the last month from SlothDesk, the stories that name it, Follow in the
  news). Stories that name your symbols carry their chips, and a part lists them. Settings →
  Ticker says what it costs of Tiingo's free plan.
  **The spectrum** (2.14): how the outlets that carried a story lean, counted from your outlet
  table: a bar on the story's page with pills to read one side, a small bar in the paper, and
  "mostly from the left/right" by one rule for both sides. Built in: AllSides Media Bias
  Ratings™ by AllSides.com as of October 2019 (CC BY-NC 4.0), US outlets only, (2.59) off unless
  you switch it on (settings saved before had it on without anyone choosing: `builtInChosen`);
  open your own ratings file, or set an outlet's leaning yourself (yours win).
  **Sections from anything** (1.95, needs SlothLobster 1.17): **+ New section** asks what it's about:
  a country or region from the Atlas (Venezuela brings Venezuela, Venezuelan, venezolano, Caracas
  and its biggest cities, in the language of the news you pick: Spanish from Venezuela's own Google
  News edition, English, or both), words, or a starter (Precious metals, AI and chips, Formula 1,
  Europe, Latin America: settings like any other, yours to add to or delete). The Lobster searches
  headlines with a few of the words and judges every story against all of them, so a story only
  comes in when its headline is about the section ("Golden State" isn't gold; never words such as
  "Gold Coast" or "silver lining" keep the rest out). A place name another country has (Valencia)
  is left out unless you add it back. **Fine-tune** holds the rest: feeds you trust, narrowing
  words, never, lift, how many words a headline needs, at most so many from one outlet, outlets
  left out. **Try it** asks the Lobster to make the section now and shows what it would keep and
  leave out, and why. In the paper, a long press says why a story is in, each section says what it
  kept, left out and folded in (the same story from two outlets is told once), the titles it left
  out are a tap away, and a section that came up short offers to look back a week. Older settings
  are brought over once: the old Markets and Asia sections become their better-judged versions and
  any other news search becomes the words its section is about. What each country's people are
  called comes from mledoze/countries (ODbL; see assets/atlas/NOTICE.txt).
  (1.97) **Where a section's stories go**: the paper, the paper and Later, or Later only. The
  device whose own Lobster made the paper puts them on Later as it comes: a story read clean at
  once, one not read yet fetched by the Lobster (four a paper at most); a page it couldn't read,
  or a Google News link, stays in the paper; a link already on Later, even archived, is never
  added twice. Later reaches your other devices with devices in step, and a story on the shelf
  shows a filled bookmark in the paper wherever it was saved. A Later-only section is one line in
  the paper (how many are on the shelf) with its stories a tap away; with SlothLobster 1.19 its
  stories no longer go up to the top stories, and a section going to both sends the ones that did
  to Later too. A long press has two more: **Not for Markets…** offers the headline's words (a
  name beside the section's own word comes as one, "Gold Coast", so gold itself never goes) and
  its outlet, left out of the section or everywhere; the story folds away at once and the rule
  travels to whichever Lobster prints. **Follow this story** makes a section of its own for a
  week from the headline's rarer words (rarer than the rest of that paper's headlines), two of
  them to a headline, in the editions its section searched; it folds away when the week is over.
  Rules are worked out on the tablet the same way the Lobster judges (`StoryRules`), so a story a
  new rule leaves out folds away in papers you already have, and the section says how many.
- **Atlas** (1.33). Home → Atlas: a world map kept on the tablet (Natural Earth, public domain;
  flags from flag-icons, MIT). Pinch and drag; tap a country for its card: flag, its English name
  always and its names in the tutors' languages, capital, subdivisions (provinces, states,
  prefectures) drawn on its own map, neighbours, local time, Natural Earth's population estimate and
  an area worked out from the borders. Borders are de facto, as held on the ground. Map labels can
  be in English or a tutor's language; a white map is a tap away. Search finds countries, capitals,
  cities and provinces in any of those languages; quizzes ask flags and capitals by region and the
  subdivisions of a country. **Places in what you read:** the edition marks the place each story
  names (tap it to see it on the map), the Reader lists the places an article names, and "Your
  places" pins today's stories and the books on your shelf by country. Places are found on the
  tablet, from the Atlas's own names.
- **Home without repeats** (1.34). The Today row is gone: what needs you lights up its own place
  (unread news as a count on The Sloth Express, a catch on SlothLobster, cards due on Flashcards,
  tickets to mark on SlothDesk), and calm things share one quiet line under the hello. Know's tiles
  put the icon beside the name, so the page fits upright without scrolling. **The Sloth Express**
  reads like a paper: a masthead with its motto, a contents bar that stays in view with unread
  counts and jumps to each part, "Mark read" per section, and read stories folded to their title.
- **The Atlas's looks** (1.35). Night, White or Paper (an old atlas's cream and sepia), each with
  the sea, the globe's grid and atlas lettering; shaded relief (Natural Earth's, public domain,
  about 3 MB) switches on and off. Upright, the map takes the top half and the country's card,
  or the world's, the rest.
- **Retired in 2.16**: Projects, World, the calls (Your record, SlothDesk's price calls and
  Sports' picks) and the pasted Briefing left the app, with their data: it's deleted on the first
  start of 2.16, an older backup's parts for them are passed over, and an old World order's catch
  can only be dismissed. The Scribe and the Grill stay as personas to talk to.
- **Sports** (1.39, with SlothLobster 1.9). Home → Weigh → Sports: the leagues you follow (NBA,
  NFL, F1 and football: the Premier League, LaLiga, Bundesliga, Serie A, Ligue 1, MLS, the
  Champions League). The Lobster brings this season's results and the next two weeks' games from
  ESPN's public scoreboard (with the day's line where ESPN shows one) and F1 from Jolpica-F1, then
  fresh ones every morning. Tables are counted from the results. A game's page: ratings from the
  results (Elo for the NBA and NFL; attack and defence, by Poisson, for football), your factors
  (absences, rest, travel, each in points or goals with a reason), and your prices, typed or
  pasted in any style (the book's margin is taken out); then the game played 20,000 times on the
  tablet: the margins, the chance of each result, cover and total, fair odds, and the model
  against the market. F1: each driver's chance to win, reach the podium or score, from recent
  races and your factors. Paper only: nothing is ever bet. Your prices and factors are in backups.
- **Music** (1.38). Home → Learn → Music, all played and heard on the device. (2.82) Its six
  parts are `SlothTabs` (plain words, the moss underline), not pills; the A4 and key-shift steps
  are outlined buttons; the needle's ticks are the faint grey, for contrast. **Tuner**: guitar
  tunings (standard, Drop D, DADGAD, open G and D, half a step down) with each string's note to
  play, or chromatic; for saxophone it shows the note as written for alto, tenor or soprano, and
  which way to move the mouthpiece; A4 can be set. It listens only while it's open and keeps
  nothing. **Metronome**: 30–260 BPM, 2–7 beats, quavers, triplets or semiquavers, tap tempo, and a
  speed trainer that raises the tempo every few bars. **Chords**: type any chord (Am7, F#m7b5,
  Cadd9/G) for its notes and shapes, worked out from the notes (tap one to hear it), or tap frets on
  an empty box and it names what you're holding. **Scales**: twelve scales and modes on the neck,
  by degree, whole neck or one position at a time. **Songbook**: paste a chord sheet (chords over
  words, or ChordPro); move it to another key, put a capo on (chords then show as the shapes you
  play), tap a chord for its shape, and let it scroll while you play. **Ear**: intervals and chord
  types, played and guessed; the tally isn't kept. Songs are in backups.
- **Organising SlothBooks.** The default shelves (All, Reading, Up next, To read, Read,
  Reference) are always there; make your own with **+ New shelf**, rename or remove them from
  their ⋯ (the books stay), and put a book on any of them from its card. **Group by** author,
  genre, topic (History splits into China and East Asia, the World Wars, the Middle East…), series,
  era, language or region, with a header per group and an A–Z strip by author. An author with four
  or more books folds into one stack you open in place; copies of one book (an illustrated
  edition, a translation) are one row with "2 copies". Language courses, cookbooks and guides go on
  Reference, out of To read. Show the shelf as a **list**, **small covers** or **large covers**.
  Every book has a cover: a PDF's first page or an EPUB's own cover when there's a file, else one
  made on the tablet from the title and genre.
- **Real covers, through the Lobster.** SlothBooks ⋯ → **Find covers for the shelf** sends the
  titles and authors of books with made covers to the SlothLobster (1.7 or newer), which looks them
  up on Open Library and Google Books and sends small covers back in batches of 20; the shelf fills
  in as they arrive. A book's **Change cover** shows where its cover came from and lets you ask the
  Lobster for up to three to choose from, use a photo of your own copy, or go back to the made
  cover. Photos you chose and covers from a book's own file are never replaced. Every picture is
  re-drawn on the tablet before it's kept; covers stay on the tablet and aren't in backups.
- (2.62, groundwork) `OptionsMath`: Garman–Kohlhagen price and Greeks (delta, gamma, vega and rho
  per point, theta per day, foreign rho), implied volatility by bisection; `CashFlows`: NPV, IRR
  and effective rates, beside the Calculator's existing BA II Plus solver (`Tools.tvm`, Tools ›
  Finance), which the same tests check against textbook values. (2.63) On screen: **SlothDesk ›
  Calculators › Options** (price and Greeks, or the volatility a price implies; spot, strike,
  days, vol, rate, and a lease/foreign/yield rate, with the forward and how far in or out of the
  money; Ask sends the sheet) and **Calculator › Tools › Finance › Cash flows** (NPV, IRR,
  payback; a warning when the flows change sign more than once, as there can be several IRRs).
  (2.64) Every IRR is listed (scanned finely from −50% to +100%), with "judge them by the NPV" when
  there's more than one and "No real IRR" when there's none; payback simple and discounted.
  (2.66) On screen as **SlothDesk › Calculators › Structures** (`StructuresCalc`): presets or
  your own legs (stored one per input, `st.leg0`…), cost and net Greeks, a P&L grid with a time
  switch (today, +7d, +30d, first expiry; signed numbers, colour only repeats the sign; each cell
  read aloud), the payoff curve (the Econometrics plot) with breakevens; Ask sends the grid too.
  (2.68) A **skew tilt** (−2 to +2 vol points per 10% of log-moneyness from each leg's forward,
  `st.skew`) moves the smile with the grid's vol move; today's value stays at today's vols.
  (2.65) Groundwork, not on screen yet: `Structures` prices two to four legs (presets: risk
  reversal, strangle, straddle, collar, call and put spreads, calendar; strikes by delta), with
  net Greeks, a P&L grid across spot and vol moves at a chosen number of days on (a leg past
  expiry is worth its intrinsic value), the payoff at expiry and its breakevens.
  Options takes the carry as a lease/foreign rate, an outright forward or forward points (the
  second rate backed out as q = r − ln(F/S)/t), rates as continuous or simple ACT/360, and an
  implied-vol question is checked against the price's no-arbitrage bounds first, saying which it
  broke rather than clamping. `CitedLines` checks
  each line of a library answer against the passages it cites (words, figures and the
  `Briefs.holdsTogether` rules). (2.63) In chats: a reply to a question that carried library
  passages has each line citing [n] checked against passage n; a line not found there is
  tinted and underlined in the reply, and a card under it names the page, the nearest sentence
  in it and what of the line isn't there (figures first), with the whole passage a tap away.
  The note says it matches words and figures, not sense. Lookups the model makes as a tool
  while answering aren't checked yet. (2.64) The overlap needed is 0.30 of the line's content
  words (stopwords out, stemmed), so honest paraphrase isn't marked; figures, quotes, denials and
  hedges stay strict, and a cited lead-in under three content words isn't judged. The note leads
  with the warning ("1 line not found in its cited page · 3 of 4 match the cited text and
  figures"); a flagged line carries a "?" after it in the reply and a bar and badge on its card,
  which is a 48 dp target. Summary lines (`Briefs.holdsTogether`) now follow an anaphor one
  sentence back ("Gold climbed… It settled at 2,650"), never after a contrast of two things; a
  comma inside a figure (2,650) no longer splits a clause. A brief synced from another device is
  held to its own story here (`Briefs.boundTo`): each line's cited sources must be that story's,
  and must still say it where this device has their text; invisible format characters go.
- **SlothDesk: Ideas and Calculators.** SlothDesk has three tabs: Strategies, Ideas, Calculators.
  **Ideas:** write an idea before it
  plays out (instrument, direction, entry, stop, target, horizon, thesis, what would prove it
  wrong, how sure you are) or save the Trader's card with the bookmark under its reply. Once
  saved, the thesis, levels and conviction are fixed; you add dated notes, and at the review
  date you close it: right, wrong or mixed, right for the reason you gave or not, the exit
  (its result in R), what happened and the lesson. The page shows your hit rate, average R, and
  how often each level of conviction came true. **Calculators:** metal forwards from rates and
  lease rates (and the rate a quoted forward or EFP implies); metal in EUR, CHF, JPY, CNH, HKD,
  GBP or AUD through the FX swap, with the metal's swap rate in that currency; local prices per
  gram, tael or tola against London; weights and fineness; positions, P&L and contract counts.
  Tenor buttons (1W–1Y) fill the days, the USD rate starts from the 3-month T-bill (and USD/JPY
  from its close) in SlothDesk's prices until you type your own, and inputs are kept between
  visits. On a wide screen the results sit beside the inputs.
  **Ask** sends an idea (to be challenged or reviewed) or a calculator's numbers (to be
  explained, never recalculated). In backups. Paper only.
- **Voices.** Each language is read by a voice installed on the tablet (never one that sends the
  text online). Cantonese is only read by a real Cantonese voice: without one, it says so instead
  of reading in Mandarin. To add one: Speech Services by Google → Install voice data →
  Chinese (Hong Kong).
- **Which engine reads** (1.35.6). Settings → Voice: Automatic (the tablet's default, trying the
  others if it won't start) or a particular engine, such as Google's or the tablet maker's, with a
  Mandarin sample to try it. Google's Mandarin voices (labelled "cmn") are recognised.
- **Core words.** Home → Core words: the most-used words of Mandarin (2,500, with HSK 3.0
  levels), Cantonese (1,500, from spoken Hong Kong Cantonese) and French (1,575), ranked by
  frequency and sorted by part of speech (nouns, verbs, adjectives, measure words, particles…).
  Cut the list to the top 100, 500, 1,000 or 2,000; search by any form (`allons`, `yeux`), by
  Pinyin or Jyutping, or by English. Each word's card has its reading, Listen and Practise, a
  gloss, your mark (new, learning, known), Add to flashcards and Ask the teacher (the tutor's
  chat opens with the question in the box). French verbs show every tense (présent through
  passé simple, with the passé composé's auxiliary and agreement), nouns their gender and
  plural, adjectives their four forms; Mandarin words their measure words and other readings;
  the little words (了, 嘅, 咗, que, en…) a short note with examples. Marks are in backups, and a
  line shows how much of everyday text your known words cover. The lists are built by
  `scripts/core_words/` (sources and licences in its `SOURCES.md`) and ship inside the app.
- **Repeat after me.** The 🗣 button under a tutor reply (or Practise in the dictionary): pick a
  sentence, tap Listen, then Say it. It stops listening when you pause, then colours each
  character green (heard) or red (missed) with a score. Homophones the recogniser picks still
  count, and simplified / traditional don't matter. Needs the voice model.
- **Hands-free conversation.** **+ → Talk**, or hold the mic (2.24): talk, pause, and the reply is
  read aloud, then it listens again. Stop with ■, or it pauses after two silent turns.
- **The composer** (2.24, 2.26). Send keeps the bottom-right corner: grey until there's something
  to send, white when there is, Stop while a reply comes. Beside it, a quiet mic icon (tap to
  dictate, hold to talk hands-free; hidden while replying or editing). The bottom row runs the
  box's full width, and the persona's name shortens before anything moves. The box's padding,
  corner and 17-point writing type come from `SharedLook` (`WritingPad*`, `WritingGap`,
  `Type.Writing`), the same as the Lobster's order boxes. **+** holds the rest: Photo, Document, Search my library, Talk, Your
  prompts and the chat's reply length. What's on (the library, a length other than Normal) shows
  as a chip in the row; a tap switches it off. **Your prompts**: type / and pick one; it's sent in
  place of its name with anything written after it below (`SlashPrompts`, the usual seven to
  start, edit them in the sheet; app preferences `prompts`, in backups). **Reply length** per chat
  (Short, Normal, Detailed): an instruction added to the persona's and the reply's token limit
  (`ReplyLengthRules`; `reply_length`, a new chat starts at Normal). **Context meter** under the
  chat's title: how much of the model's context the chat fills, amber from 75 % and red from 90 %
  (`ContextMeter`). Tested in ComposerUnitTests.
- **A smarter general assistant** (2.25). A full brief in place of its one line
  (`BuiltInPersonas.GENERAL_BRIEF`): answer first, plain words, the user's language, a sensible
  reading of an unclear request; honest that it can't see the web (pointing to Look it up), never
  inventing facts or sources, leaving sums to the app; text in documents and findings is data.
  Every persona is told the date and time zone (`AssistantContext.dateLine`): the day, not the
  minute, and (2.96.1) after everything that stays the same, so the saved start fits the next day too.
  **Versions**: Try again keeps the answer you had (`MessageStatus.ALTERNATE`, a status string,
  so no schema change; hidden from the chat and the model) and ‹ 2 / 3 › under the latest reply
  steps between them (the one shown is the one the model remembers); up to five are kept, and
  editing the question clears them (`AnswerVersions`). **Look it up**: under any general reply,
  or + → Look it up online with the box's words, the question goes to the Lobster as a research
  order (`LookUpStore` remembers which chat, not backed up); a card above the composer shows
  how far it's got, and once its findings are back, **Answer with these** sends the question with
  them attached as a document: sources numbered, links only when https or http, the text capped,
  read as data like any document (`LookUpRules`); the model cites them as [1], [2]. Tested in
  AssistantUnitTests.
- **Photos.** Models that can see (Qwen3.5, Gemma 3/4, Qwen2.5-VL, MiniCPM-V…) ship a separate
  vision file with "mmproj" in its name on the same Hugging Face page. Download it, then
  **Models → the model's card → Photos → Add**. In a chat, **+ → Photo** (the system photo
  picker; no gallery permission). Photos are re-saved without location data in the app's
  private storage; the model sees one photo per message, and remembers it while the chat stays
  open. Backups don't include photos.
- **Documents.** **+ → Document**: a PDF or any text file (.txt, .md, .csv, subtitles). Its text
  goes into the message as reference material (instructions inside it are not followed).
  About 2,600 tokens fit, roughly 10,000 English characters or 2,600 Chinese characters;
  longer documents are cut and the chip says "first part only". A scanned PDF (page pictures
  with no text layer) has its text read from the pictures on the tablet, up to 60 pages (1.64).
- **Japanese, French, German, Spanish and Italian tutors.** One conversation partner per language
  (they teach on request too). Settings → Tutors sets your level per language (Beginner → Fluent);
  replies follow it, and from C1 up they drop the English / romaji lines. Read-aloud, hands-free,
  repeat-after-me (scored word by word, accents optional) and flashcards work in every language.
  Listening: SenseVoice covers Japanese; French, German, Spanish and Italian need Whisper Small
  (Models → Voice input: European languages; three files, about 375 MB).
- **Home page.** (2.83) Its tiles are **Your places**, one grid (`HomeScreen.placesSection`): the
  pins in order, lit in place, and what needs you but isn't pinned first; Today and Pinned were
  merged so nothing shows twice. On a phone, the last chat only and favourites on one sliding
  line. The phone's bar shows only on the places (`BAR_PLACES` in MainActivity, plus the fifth).
  "Due" is `Study.dueToday` everywhere (StarterSource and the reply tool counted every card past
  its date; tested in StudyDueUnitTests). The bubble's tab row carries ⤢ and ⋯ (`BubbleTabs`),
  and a chat in it has no bar (`StartPage(compact)`). The notepad's tools fold into one button
  under 600 dp. Opens by default (Settings → Appearance → Open on the Home page). Upright it's
  one page; sideways (the tablet in landscape, an open foldable) it's two, each one screen
  tall. The left page is now: the time, today in Chinese, a hello, Continue and New chat,
  **Today** (flashcards due, what the Lobster brought back, SlothDesk's tickets, the weekly
  backup), **Favourites**, Learn and the day's Chinese. The right page is places: Know (Library,
  News, Atlas, Later) and Weigh (Markets and Sports). The quiet row (Chats,
  Personas, Models, Notes, the Lobster) runs under both pages on one line
  (1.44). OLED black with a moss-green accent, kept for the main action and live numbers; coral
  is the Lobster's. Home uses plain names; the places keep theirs inside (Library → SlothBooks,
  News → The Sloth Express, Markets → SlothDesk).
- **Favourites.** Star a persona in Personas (☆ beside ⋯) and it gets a chip on Home and leads
  the Personas page. The Trader, the Librarian, the Mandarin and Cantonese partners and the
  General Assistant are starred to begin with. Long-press a tutor's chip for a five-minute drill.
- **Arrange.** Home → Arrange, then tap a tile and the one to swap it with (Favourites, Know or
  Do). Done saves the order.
  Back returns to where you came from; Home is in the menu.
- **Small touches on Home** (each one on or off in Settings → Home). Under the date, a faint
  almanac line: today's festival or solar term (the 24 节气, worked out from the Sun's position
  in China's time) or the next one, the New Year countdown in its last two months, and the
  Sun's sign; the double hour (时辰) follows the lunar date, and a tap on the date opens the
  almanac. A hello with your name that notices the day (a birthday, a festival, the season
  turning, something from the Lobster, cards waiting), a hello in Mandarin or Cantonese (tap
  to hear it), and a sloth with a coffee in the morning or a lantern on festival days.
  **A little Chinese**: a word of the day (Mandarin and Cantonese in turn) to hear, keep as a
  flashcard or ask the teacher about, and an idiom with its story. Seven dots for the week's
  practice, and "last practised" on each favourite tutor.
  SlothDesk's fresh tickets in Today and the Lobster's top headline on its tile. All offline,
  from short lists in the app. (1.79.1) Ourjong is its own app; Home no longer has a tile for it.
- **Later, a read-it-later shelf.** In any app, share a link and pick **Save for later**: the
  SlothLobster fetches a clean copy and SlothLlama shelves it under Later in the Reader, with
  minutes to read, a progress bar, Done to archive, favourites and a copy to the Library. Any
  text in the Reader can be **read aloud** with the tablet's own voices (Chinese and Japanese
  paragraphs get their own), with speed and pause; the page follows along. Nothing leaves the
  tablet except the Lobster's fetch, and the shelf is in your backups.
- **One design kit.** Personas is a grid of tiles grouped by language (tap to chat, ⋯ to
  customize or give one its own model); the Lobster page leads with a slim status line, a calm
  order box and the newest catch as a card, the rest as rows; SlothDesk shows tonight's tickets
  as a table you mark in place, one strategy in full and the others as rows. The rules are in
  [docs/DESIGN.md](docs/DESIGN.md).
- **Landscape.** On a tablet held sideways the chat list stays open beside the chat, Home is
  two pages, Settings uses two columns, and Models and Personas show cards side by side.
- **Start page.** The time, today in Chinese (weekday, lunar date, zodiac year — computed on the
  tablet, no weather because the app stays offline), a hello, and quick ways in.
- **Private library.** Library → What the llama reads (from Home, or the chat list's Library button,
  which opens straight there): add books and documents (PDF, EPUB,
  HTML, text) and they are cut into passages and indexed on the tablet; add Kiwix `.zim` files
  (offline Wikipedia from library.kiwix.org; the "mini" and "nopic" editions are small) and they
  are read where they are. In a chat, the book button next to **+** sends each question with the
  passages that best answer it, and the reply cites them as [1], [2]. Search is by key words
  (BM25), and handles Chinese and Japanese without spaces. **Search by meaning** (Library → Import
  model, once: EmbeddingGemma, `embeddinggemma-300M-Q8_0.gguf`, 334 MB from
  huggingface.co/ggml-org/embeddinggemma-300M-GGUF) also finds passages that say the same thing
  in other words or another language; it reads the library in the background (pausing while a
  reply is written) and runs on the CPU beside the chat model. Each item can be switched off or
  removed; the library has its own database and isn't in backups. (1.98) Kiwix files live in
  **SlothLlama's Wikipedia folder**, `Android/media/app.localmind.assistant/Wikipedia`: Kiwix
  reopens a file by its path, which Android refuses for a file picked from Downloads but always
  allows in the app's own media folder. Move a .zim there with Files or Termux (the Wikipedia
  button shows the folder and copies a Termux command) and it joins the library when you open
  it; a file taken out leaves, one you remove stays out until you pick it again, and a file
  picked earlier that sits in the folder is switched to it. Updates leave the folder alone;
  uninstalling SlothLlama deletes it. (1.97.1) A Kiwix file that
  won't open says why: a download that stopped short (its header gives the full length), a file
  that isn't a ZIM, a newer format, a picker that hands it over as a stream, or Kiwix's own
  reason. Kiwix files are read with
  [libkiwix](https://github.com/kiwix/java-libkiwix) (GPLv3).
- **Wikipedia, to read** (1.99). Tap a Wikipedia file in the Library: titles as you type (every
  file at once, or one), or **Inside articles** for any words, with Kiwix's snippets; what you
  read lately; a random article. An article opens in the reader (text size, white page, find,
  read aloud, ask about it): the infobox's facts first ("At a glance"), its contents in a list
  (beside it, sideways), and links that show a **preview** first (open it, ask about it, save
  it) so you don't lose your place; Back goes through the articles you followed. **Save for
  later** keeps the whole text on the Later shelf under its address on Wikipedia; the same title
  in your other files shows as **Also in Español**. Ways in: a country, its capital or a
  subdivision on the Atlas; a story's place in the Express ("Caracas on Wikipedia"); **Look up
  in Wikipedia** in any app's text-selection menu; and a chat's sources, which open the article
  the passage came from. The page is read as data (Jsoup), never run: scripts, references,
  navigation boxes and pictures are dropped; links stay inside the file (`wiki:`) or are web
  addresses the Lobster can fetch.
- **Wikipedia that answers** (2.0). When a chat question goes to Wikipedia (the library button,
  "look up …", "according to Wikipedia …", or the llama's own **wikipedia** lookup), the names
  in it are tried as exact titles first, as Wikipedia writes them, then Kiwix's full-text search
  adds what the words point to, and the candidates are ranked by how much of the question their
  infobox labels, headings and opening cover (lists of meanings are skipped). The llama reads
  the infobox facts that answer first ("Government: Federal presidential republic"), then the
  opening, then the paragraphs about the rest of the question with their section. The approach
  follows ReAct (Search and Lookup), WikiChat and SPAGHETTI (infoboxes read as facts) and the
  openZIM MCP server (exact titles before search). `domain/wiki/WikiAnswer.kt`.
- **One Ask** (2.1). Every screen has one **Ask** button instead of "Ask the Trader", "Ask the
  Librarian" or "Ask the maths tutor". It opens the same sheet everywhere: what goes with the
  question ("About: the paper"), **who answers** (the screen's suggestion first, the one you
  picked there last time selected, More for everyone, your own personas too), ready-made asks
  that send at once, and your question. On reading screens (the PDF viewer, the Reader, a
  highlight, a note, the Express, a Wikipedia preview) the answer comes in the sheet, beside the
  text, with **Continue in a chat**; elsewhere a chat opens with the question already sent. A long
  text sends its opening and the passages that share the question's rarer words, not just its
  first pages (`domain/reading/Passages.kt`). Lessons keep their own tutor buttons. `ui/ask/`.
- **Memory of you.** Say "remember that I'm vegetarian" in any chat (or add it in Settings →
  Memory) and it goes with later messages as background. Only what you add is kept, in your
  words; "forget that …" or Settings → Memory removes it, and "what do you remember about me?"
  lists it. Memories are in backups. With search by meaning, the ones closest to the question go
  first when there are many.
- **Offline tools.** When a message asks for it, the app works it out on the tablet and hands
  the exact result to the assistant, so it doesn't guess: sums ("18% of 2,450", "12 times
  7.5"), unit conversions ("350 F to C", "how many cups in a litre"), the time in other cities
  and converting times between them, date sums ("days until July 25", "what day is Christmas"),
  timers and alarms (set in the clock app), quick notes ("take a note: …", "what did I note
  about wifi?", and a Notes page), your calendar (read only, switched on in Settings), the
  Chinese dictionary, and "look up …" (your library and Wikipedia). Each result shows as a chip on
  your message. Settings → Assistant → Offline tools; tutors don't use them unless you allow it.
  Since 1.55 every sum goes through one number engine (`domain/math`), the one the calculator and
  its graphs will use: sums of written numbers come out exact (0.1 + 0.2 is 0.3, ¾ + ⅙ is 11⁄12),
  the rest to 10 significant digits, and the chip says which. A formula is read as data, never
  run, and capped at 2,000 characters, 64 levels of brackets and 200,000 steps.
- **Lookups while answering** (1.65, GGUF models). The model can also ask for a lookup itself:
  the dictionary, a sum, a unit conversion, the date, your library, your notes or (2.0) Wikipedia. Each shows as a
  checked line above the reply ("Looked up 拿铁 in the Dictionary"), at most four in a reply, and
  the call is held to its form by llama.cpp's grammar. A card, a note or a memory the model
  suggests shows under the reply as **Save it / Not now** and is saved only when you tap. Orders
  to the Lobster still come only from what you type. Settings → Assistant → Look things up while
  answering. (2.28) It can also read **your calendar** (only with Read my calendar on) and **your
  flashcards** (how many are due, any matching a word), so "am I free Thursday, and what's due in
  my cards?" is one answer. And it can **offer** a timer, an alarm, or a question for the Lobster
  to look up online, each under the reply as **Set it** or **Look it up / Not now**: nothing is
  set or sent until you tap, and the question is shown whole (140 characters at most), so you see
  every word that would leave the tablet. The web offer appears only once the Lobster is set up.
- **Calculator** (Home, second in the bottom row). Two modes, each device remembering its own:
  **Simple** (the phone's first choice: big keys, % as on a shop calculator, ±, the answer as you
  type) and **Scientific** (a tablet's: trig with inv for the inverses, ln, log, √, x², ^, n!,
  ×10ˣ, π, e, ans, brackets that close themselves, degrees or radians). Exact answers stay exact
  (11⁄12, with "As a decimal"), others say they're to 10 digits. The last 100 sums stay on the
  device (not in backups); tap one to use its answer. A keyboard types into it (Enter for =,
  Backspace, Esc to clear). **Graphing** (1.57, a tablet's first choice): up to eight curves
  (y = 2x + 1, f(x) = sin x, or just x² − 1; g(x) = f(x) + 1 uses f), each letter that isn't x
  gets a slider with Play, and the grid drags and pinches. Grey dots mark roots, highs and lows,
  where a curve meets the y-axis and where curves meet; tap one for its numbers, or tap a curve to
  trace it. Slope draws the tangent there, Area shades and measures between two crossings, Table
  lists values. Lines break at gaps and jumps (√ of a negative, tan x) rather than joining them.
  ♪ plays the curve as a tone, left to right (audio trace). **Tools** (1.58, top bar): Solve (an
  equation in x in a range, or up to four linear equations), Statistics (mean, median, both
  standard deviations, quartiles; a straight-line fit with r), Probability (normal and its
  inverse, binomial, Poisson), Finance (N, I/Y, PV, PMT, FV with BGN, as on a BA II Plus) and Units
  and constants (troy ounces included). Every box takes a sum (6/12 for a monthly rate).
  (1.62) **Econometrics** (Tools → Econometrics ›, or SlothDesk → Calculators): open a CSV,
  paste a table or use SlothDesk's prices; describe, plot and make new columns (lny = log(y));
  fit y ~ x1 + log(x2) + C(group) on chosen rows with classic, robust (HC1, HC3), Newey–West or
  clustered errors; read the checks (residual and Q-Q plots, Breusch–Pagan, Durbin–Watson,
  Jarque–Bera, RESET, Cook's distance, VIF); test restrictions, predict, compare kept models side
  by side, and keep the workspace and its command history on the device.
  (1.68) **Series** (a fourth tab; "Time series" on a tablet): a column read in row order as a
  level, log, change or log return. **Look**: the plot, whether it wanders (ADF with MacKinnon's
  values and KPSS, read together), the ACF and PACF with their band, and Ljung–Box. **ARIMA**:
  p, d and q by hand or the best by AICc (up to (3, d, 3)), exact maximum likelihood as R's
  arima, its estimates, checks on the errors and a forecast with its 95% band; keep models to
  compare, copy the report or the forecast as CSV, or ask the maths tutor. **Volatility**: Engle's
  ARCH test, GARCH(1,1) and RiskMetrics' EWMA, today's and the long-run volatility, a 99% VaR and
  20 steps ahead (log returns are read in percent). Samples: R's lh for ARIMA and simulated
  returns for GARCH. On a Y700 held sideways the series, the model and its correlations sit in
  three columns; the Ultra shows Look, ARIMA and Volatility at once.
- **Maths and physics tutors** (1.59, Personas → Assistants). They ask before they tell, give
  hints one at a time and the worked answer last; "just answer" gets it straight away. **Check my
  working** (a chip under the box) checks each line of your working against the one before with the
  number engine (by trying values and comparing solutions, never by asking the model) and the tutor
  is told which line slips. Under any reply, the sums it writes out (12 × 7 = 84) are checked by
  the calculator: ✓ when they're right, ⚠ with the right answer when not. **Ask** in Graphing
  and Solve writes what you're looking at, with the app's numbers, into the Ask box (the maths tutor first).
  (1.61) **Calculus by number:** deriv(f, x, a) and f'(x) for slopes, integral(f, a, b) (±∞
  allowed) for areas, in the calculator, curves (f'(x) draws the slope of curve f) and chats; Check
  my working reads d/dx (…), f'(x) = …, dy/dx, ∫ f dx and ∫_a^b f dx lines.
  (1.60) The maths and physics tutors have their own **Subjects** group in Personas; LaTeX in
  any reply is shown as plain maths (sin(x), 3π/4, x²), with prices and code left as written.
- **Share to SlothLlama.** Share text, a link, a photo, a PDF or a book from any app: a small
  sheet offers what fits (explain, summarize, translate, read a photo's text, save to Notes,
  add to the Library, keep a PDF or EPUB in SlothBooks, or send a link to the Lobster). Chats
  open with it attached and the
  request in the box; nothing is sent until you tap send.
- **SlothLobster mailbox.** SlothLlama stays offline; the SlothLobster, a separate app, goes
  online for you. They share only an encrypted mailbox folder (same tablet, or synced to a phone
  with Syncthing). The Lobster page (Settings → SlothLobster) sets it up, sends orders
  (research, fetch, watch, brief), shows whether the Lobster is awake, and lists what it brought
  back for you to file in the Library, Notes or a chat (a fetched PDF or EPUB goes straight to
  SlothBooks and Documents/SlothBooks instead). In a chat, "ask the lobster to …" sends
  an order too. The format is in [docs/LOBSTER_MAILBOX.md](docs/LOBSTER_MAILBOX.md). **How to ask** (under the order box)
  explains how the Lobster works, with examples for each kind, and **Draft it in a chat** has
  SlothLlama shape a rough idea into a well-formed order. Old orders fold away after a day;
  messages show only Read and Dismiss; previews show plain text.
- **SlothDesk (paper trading).** Home → SlothDesk runs four starter strategies (gold trend with a
  GVZ filter, the gold/silver ratio, USD/JPY carry, a modelled GLD covered call) on daily prices,
  on the tablet, with the same engine and numbers as the Colab notebook: fills at the next open,
  slippage, commission, borrow, financing and FX swap costs. Each strategy shows its held-out
  years against buy-and-hold and against buy-and-hold at the same risk, a rerun with costs
  doubled, the **deflated Sharpe ratio** (luck from trying many settings, counted on the tablet),
  a reshuffled-history range, and six **gates** (enough trades, holds up held out, survives
  doubled costs, not luck, nearby settings agree, paper-traded by the rules). Tonight's ticket
  for each comes with a drawdown guardrail and a **paper journal** (followed or not, and which
  slip). Prices come from the Lobster (a Prices order, once or every day; ETFs need a free Tiingo
  key in the Lobster) or a prices file from Colab. "Ask about this" attaches a report to a chat,
  which explains it; the numbers are always worked out in code. Nothing connects to a broker.
- (3.0) **Ask my tablet** (`domain/recall`, `data/recall`, `ui/recall`): `RecallIndex` keeps an index of its own
  (`recall.db`, sealed by `SealedDb`, never backed up) of notes, non-private drafts, chats, saved pages, book cards and
  highlights, each with a stamp so only what changed is read again. Library documents stay in the library's index
  (`LibraryStore.candidates`); the two are fused into one ranking (`Vectors.fuse`), and `Recall.choose` picks what fits. The
  answer comes from `Recall.INSTRUCTION` and those passages with no tools, and `CitedLines` checks it. `watch` takes
  out what's locked or deleted as it happens. `PageMatch` finds a passage's page. Tests: `RecallUnitTests`,
  `ScreenCheckRecall` (the real stores), and a walk.
- (3.1.1) **Suggestions** (`domain/suggest/Suggest`, `CardWriting`, `data/suggest/Suggestions`, `CardWriter`, `ui/suggest`): rules over your own stores, run when
  Today or the page opens and never in the background. A paper's shelf is the one whose papers share its less common words, twice as clearly as the next; a note's tag
  is one that two of its nearest notes share (`NoteNear.tags`), or two on the same book. Only what you tap is done, each kept in `suggest/suggest.json` (sealed, this
  device's own, not in backups) with what undoes it. The model is used once, for cards from passages, which go in as an attached document with no tools; only lines
  shaped as cards are read, the page is worked out from your passages, and an answer whose words or numbers aren't in them is flagged. `StudyLanguage.IDEAS` is the
  card that's no language: one side, never spoken or typed, and outside text to a chat that looks it up (`cardsStep`). Tests: `SuggestUnitTests`, `ScreenCheckSuggest`
  and two walks on three screens; the model is stood in for.
- (3.1) **A paper's words** (`domain/books/PageWords`, `PaperMarks`, `data/books/PaperText`, `PaperMarkStore`, `ui/books/PaperPicks`, `PaperPicking`,
  `PaperWordsViewModel`): `PaperText` places a page's words from the PDF's own text with PDFBox (the same on every Android; Android's own way starts at 15), or
  from its picture with the on-device reader when it has next to none, which waits for a press. Boxes are shares of the page, so they're right at any zoom.
  `PageWords.nearest` keeps a drag to the line it's level with and to its column. Highlights are in `files/books/marks`, a sealed file for each paper. A note's
  `NoteSource.book` is the paper it quotes, and `PaperMarks.pageOf` reads its page back. Tests: `PaperWordsUnitTests`, `ScreenCheckPaper` (real PDFs, upright,
  cut down and on their side, each word checked against the page as drawn), a walk on three screens, and the start check, where Android draws the page itself.
- (3.0.8) **Notes by meaning**: `RecallIndex.notesAbout` (a search) and `notesLike` (a note, by the middle of its passages) over `SourceVectors`, the notes'
  own vectors kept by note; `refresh(notesOnly = true)` brings only the notes up to date, as the Notes page opens and eight seconds after you stop
  writing. `NoteNear.standOut` decides what's related: 1.5 spreads above what's usual among your notes, and never under 0.5. In `NotesViewModel`: `related` and
  `about`. Ask your notes is `AskTabletScreen` with `RecallPlace.NOTES` picked.
- (3.0.7) **History and Recently deleted in Notes**: `NoteKeep` (inside `NotesStore`) keeps `files/notes/history/<id>.json` and
  `files/notes/deleted.json`. Every change to the list of notes goes through `NotesStore.change`, which hands what was replaced to
  `NoteHistory.keeps` (settled five minutes, writing for ten, or 120 characters gone), and `thin` caps them at 50. `TextDiff` sets two texts side by side
  (lines, then words). A locked note's history is one of its `Locks.Item.paths`; a deleted locked note is an `Item` with `goneAt`, under an id of its
  own, so a day's note can be written anew. `remove` returns a key for `putBack` and `forget`. Synced deletions don't go in the bin: a note locked
  elsewhere leaves the same way. Pages: `ui/notes/NoteHistoryPage.kt`.
- (3.0.6) **The Dictionary in eight languages, and Words in Write**: `assets/words/<code>.words`, built by `scripts/fetch-words.sh` (33 sources
  pinned by SHA-256; licences collected into `LICENCES.txt`) and `scripts/build_words.py` (its header describes the format: sorted, zlib-compressed
  blocks with an index). `WordsFile` reads them in the APK where they lie (`noCompress`), checking every size it's given; `WordFinder` finds a
  word by itself, its forms, clitics, compounds and English; `WordBooks` opens them once. `WordPages` makes a `WordPage` (Own, Chinese,
  Japanese) for the Dictionary (`WordsViewModel`, `ui/words/`) and for Write's panel (`ui/write/WordsPanel.kt`; `WordsBeside` is what it and the
  editor share, `WordAt` finds the word and the language at the cursor and keeps capitals). A build without the files still has Chinese and Japanese.
- (3.0.5) **Formatting and templates in Notes**: `ui/common/MarkdownEditing.kt` is the field Write and Notes share (`MarkdownState`: the text,
  cursor, undo and the marks; `came` tells an outside change from the echo of what was just typed; `MarkdownStyling`). `NoteTemplates` has the
  three built in and reads yours from notes tagged #template ("Daily" through `NotesStore.startOf`); `NoteTyping` finds the link or tag being
  typed and what to offer. Tests: `NoteTemplatesUnitTests`, the walk `notesFromTemplates`.
- (3.0.4) **The Today page** (`ui/today`, `Place.TODAY`, `Destination.TODAY`): `TodayRoute` gathers from the same models as the pages its tiles open,
  `TodayPage` draws a `TodayState`. A day's note is a note whose id is its day (`DayNotes`): `carry` moves earlier unticked items to it
  (`NotesStore.carryTo`, run while the page shows), and `together` makes one of two devices' (`SyncKind.together`; null keeps a copy as
  before). `NotesViewModel.flush` saves only what you've typed, and `refreshOpen` shows what changed elsewhere. `Place.onBar` is false for Today: a
  phone's bar has room for four and your fifth. Tests: `DayNotesUnitTests`, two walks, previews.
- (3.0.3) **The start check** (`.github/scripts/start_check.py`, the workflow's `start` job): the release APK on an emulated Android 16, as on a
  tablet in use. `prepare` remakes the APK for the emulator's processor (libraries from the AARs in Gradle's cache, the public debug key;
  llama.cpp isn't in it, so no model loads) and `run` fills it with `src/androidTest/SeedDevice` (inside the release build: `-PonDevice` makes that the
  tested type), then starts it cold three times, looking for its process, a crash, and the words on Home. It works without KVM too, some
  thirty times slower (`gradle :app:assembleReleaseAndroidTest -PonDevice`, then the two commands). Something new that start-up opens belongs in `SeedDevice`.
- (3.0.3) **Game mode**: `android:appCategory="productivity"`, and `GameModeRow` on Lenovo devices. Their games list has no API.
- (3.0.2) **A chat looks in what you keep** through `KeptSearch`, which asks `RecallIndex` and leaves out the model's own replies, your chats
  (unless it's those you ask about) and the open chat. `ToolRouter` knows a question about your own things (`ToolRequest.Kept`; one that only
  points back takes the question before it) and `ToolRunner` looks before the model answers; the in-reply `library` lookup, and `notes` when no
  note matches, use it too. Nothing found is said to the model as a result, never left out. A passage carries `own` and `ref` (`RecallRef.code`)
  in its `<source>`, so it opens where it lives and your own words don't count as outside text. `Unsourced` marks a finished reply
  (`MessageNotes.UNSOURCED`) that claims a look the app didn't make. Tests: `KeptUnitTests`, `ScreenCheckRecall`, two walks.
- (2.99) **Locks** (`data/files/Locks`, `LockBox`, `AuthKey`; `ui/common/LockParts`): a locked item is an entry in
  `files/locked/index.json` (title, date, paths), and `Durable` locks any file under those paths as it's written. Each file has
  its own AES-256-GCM key, wrapped for one RSA-3072 public key, so locking never needs a finger: an edit saved as
  it closes, or an app killed half way, is put away by itself (`Locks.tidy`, `ChatLocks.putAway`). The private key is wrapped
  by a Keystore key that needs a fingerprint or PIN for each use (`BiometricPrompt` with its cipher), and is in memory only while
  open: `ProcessLifecycle` calls `left`/`back`, and the clock decides, since Android may freeze the timer. Notes and chats
  become one file each (`files/locked/note`, `/chat`); a chat's rows come back to the database while it's open. Projects and
  handwriting are locked where they are. Stores leave locked items out of their lists, so search, sync, look-ups and the
  model never meet them. Tests: `LocksUnitTests`, `ScreenCheckLocks` (the real stores), and a walk in `ScreenCheckJourneys`.
- (2.98) **Sealed databases and settings**: Room and `LibraryDb` open through `SealedDb.Factory`, which finds out what
  the file is (or changes it, when `Sealed.everything` says otherwise) at the first open, off the main thread:
  `sqlcipher_export` into `<name>.sealing`, layout and rows compared, reopened and checked, then renamed over the
  old one. The key is `Sealed.keyFor("database:<name>")`, raw, so there's no key stretching at each open. The
  marker `no_backup/seal/databases` makes a lost key known as lost while any database is sealed; `everything` is
  the setting. A plain database Android calls damaged is set aside (`Careful`), never deleted. Settings files with
  the user's words (`SealedPrefs.YOURS`) are asked for with `Context.yourPrefs(name)`, never `getSharedPreferences`.
  (3.0.1) `SealedDb` loads SQLCipher before it opens any sealed database, not only to convert one: the process
  that finds them all sealed has loaded nothing. Tests stand in for that new process by clearing `SealedDb.loaded`.
  Tests: `ScreenCheckSealedDb`; its database half needs SQLCipher built for the machine
  (`-PsqlcipherHost=DIR`) and is skipped without it, as in CI.
- (2.97) **Sealed files**: everything of yours under `files/` is read through `data/files/Sealed` and written
  through `Durable` (which seals when it's on); a test (`SealedFilesUnitTests`) fails if a store reads or writes a
  file directly, or if a folder isn't in `FileSealer.YOURS`. A sealed file is an 8-byte mark, a random IV, and
  AES-256-GCM (`SealedBox`); plain and sealed files are told apart by the mark, so both can be there at once. The key
  is random, wrapped by a Keystore key (`KeystoreWrapper`: no fingerprint, not tied to the screen lock), in
  `no_backup/seal/key`; `on` says new files are sealed, `moving` that some may not be yet. `LocalMindApp`
  opens it in `attachBaseContext`. If it can't (`Mode.LOST`), every write fails for the life of the process,
  workers become `NothingRuns`, and every activity goes to `SealLostActivity`; stores that start afresh
  on a file they can't read would otherwise save an empty one over it. `FileSealer` goes through
  the files (`Sealed.move`: checked before it replaces, the date kept, one lock per file with `Durable`).
  Plain on purpose: models, dictionaries, crash notes, and copies for other apps (`SharedCopies`, a day).
  `BackupManager.export` reads every backup back. The real stores are tested in `ScreenCheckSealed`.
- (2.96.1) **The first word** waits for the prompt to be read, so: `GenerationRequest.personaSystemInstruction`
  (with `ReplyTools.instructions`) holds only what never changes, `changingInstruction` (length, date) and the
  memories come after it, and `LlamaNative.setStart` names the unchanging part so native code saves it the
  first time it's read. Nothing private may go in that part: it's written to the cache folder. `readAhead`
  (`LocalInferenceEngine`) reads the start when a persona is picked and the whole chat at the first
  letter typed; it holds the same lock as a reply, background work steps aside for it, and a reply
  about something else stops it (`aheadLock` keeps that stop from reaching the reply). `ReplyTimes` keeps the wait
  for the first word, in memory only. `GpuBlame` decides from Android's own exit record
  whether the GPU took the app down. Days are counted in `TimeTools` (`findAnswered`: a date sent after the
  question; `between`: the model's `date` lookup). Tested in `FirstWordUnitTests`.
- (2.96) **Toolchain**: AGP 9.5.3 (it compiles Kotlin itself: no `kotlin-android` plugin, no `kotlinOptions`),
  Gradle 9.9.4, Kotlin 2.4.21, KSP 2.3.16, Hilt 2.61, compile and target SDK 36, build-tools 36.0.0; JDK 17 as
  before. Compose BOM 2025.11.01 (1.9.5), lifecycle 2.10 and core 1.16 say what ships.
  `android.dependency.useConstraints=true` keeps the compile classpath at the versions in the APK: AGP 9
  turned it off, and `FlowRow` was then compiled against one Compose and missing from the other.
  R8 no longer keeps a class's constructor unless the rule says `{ <init>(); }`. `LocalMindDatabase.MIGRATIONS`
  is the only way between database versions (`DatabaseStepsUnitTests`); `app/schemas/` is committed.
- (2.95.12) **`WhileShown`** (`ui/common`) is for anything a page repeats on a clock: it stops when the app
  isn't in sight. `ToolAnswers` (`domain/calc`) works the calculator's cards out as lines of label and
  value, `Worked` in `ToolsPane` runs it off the main thread (`ToolAnswersUnitTests`). The mailbox's
  answered orders are kept only while the order is listed (`markDone`).
- (2.95.11) **The native side, tightened.** `LlamaNative.stop()` (from any thread) sets a flag that
  `decode_tokens` reads between batches and llama.cpp's abort callback reads inside one, only while a
  prompt is read; the read then answers `STOPPED` (6). `keep_whole_batches` puts the cache back to
  what was read whole, or empties it for models whose memory can't be cut (recurrent, hybrid).
  `LlamaCppInferenceEngine.begin()` clears the flag before the model loads, and
  `Flow.whenAbandoned` sets it when a reply's collector goes away (`AbandonedUnitTests`). Text crosses JNI as UTF-16 through
  `text_codec.h` (`text_of`, `java_text`), never the `UTF` calls; `take_whole` holds back at most
  three bytes of an unfinished character. `guarded` keeps C++ exceptions from reaching Java. The probes
  take `switchMutex`. `llama/src/host_test/text_codec_test.cpp` runs in CI's `tests` job.
- (2.95.10) **The outside mark follows what's saved.** `ChatViewModel.holdsOutsideText()` goes with
  every card kept from a reply: `IdeaBook.offerRuleCard` (through `Idea.withCard`, which never clears
  the mark) and `BooksViewModel.saveGistFrom` (`Gist.outside`). `LibrarianContext.bookIsOutside` and
  `shelfIsOutside` decide whether a book's or the shelf's card is the user's own, from the same books
  the card names; `Book.fromOutside` travels to other devices as `Book.outside`, since the file
  doesn't. `NoteRules.isOutside` is the one rule for notes and jots, and `NoteDraft.outside` carries
  words read from a photo. Tested in `OutsideTextUnitTests`.
- (2.95.9) **Sync keeps only what it saved**: `DeviceSync.syncLocked` returns the kinds whose `apply`
  threw, and `SyncRules.hold(before, after, failed)` restores those kinds' `remote`/`result` hashes
  and the peers' `seq`, so the same snapshot is accepted again (merging it twice changes nothing).
  `NotesKind.records` calls `NotesStore.ensureSaved`, so nothing syncs from notes that aren't in
  their file. `mergeKind` takes `now`; `dated` handles deletions from a clock set ahead. Mailbox
  `write(…, replace = true)` deletes the old file only after the new one is whole. Tested in
  `SyncUnitTests`.
- (2.95.8) **Retries for downloads everywhere that gates a release**: `gradle-check.sh` runs the
  build, unit tests and lint in `android.yml` and the Lobster's build and tests (`ran` now includes
  "Lint found errors", so findings are never retried). Exit 2 means download failure.
- (2.95.7) **Robolectric's jars from a mirror**: `settings.gradle.kts` puts
  `maven-central.storage-download.googleapis.com/maven2` before `mavenCentral()`, for
  `org.robolectric:android-all-instrumented` only; `writeRobolectricDeps` still checks the pinned
  SHA-256 of each jar.
- (2.95.6) **Bounded reads**: `data/files/ReadAtMost.kt` adds `gunzipAtMost`; `BackupManager`
  reads and unpacks with `MAX_FILE_BYTES` / `MAX_PAYLOAD_BYTES` (256 MB) and checks the payload's
  size when writing; `LobsterMailbox.read` and `PaperFiles.copyIn` read through `readAtMost`
  (`ReadAtMostUnitTests`).
- (2.95.4) **GGUF checks**: `GgufCheck`'s `Reader` knows the file's size and refuses any read or
  skip past it before allocating; tensor bounds are `offset > room || bytes > room - offset`
  (no sum to wrap); `ArithmeticException` from `multiplyExact` is a refusal. `MeaningModel.import`
  calls `ModelLibrary.ggufProblem` before `embedLoad`, and `LlamaCppInferenceEngine` before
  `loadProjector` (`VISION_LOAD_FAILED` names the reason).
- (2.95.3) **Applying patches** (`scripts/apply-patches.sh`, at the repo's root): new
  `NNNN-SlothLlama-*.patch` files from `~/storage/downloads` (or a folder given), matched to
  `origin/sloth-terminal` by commit title (2.95.5: read with `git mailinfo`, which unwraps and
  decodes it; unmatched patches older than the newest one in are skipped), are applied with `git am --3way` onto
  `try/<first>-<last>` and pushed. A missing number stops it before anything is applied, and a
  failure aborts the `am`, deletes the branch and returns you to where you were. `--land`
  fast-forwards `sloth-terminal` to the try branch (2.95.5: local commits of the same titles give
  way to the try branch's; any other local commit stops it), pushes it and deletes the try branch. Pushes
  to any branch run CI; only `sloth-terminal` is signed and released. `sign` requires `build`,
  `tests`, `screens` and `lint` to succeed (the last two can be overridden by hand). Outside
  findings are tracked in `docs/AUDIT.md`. Diagnostics reports `screenWidthDp`,
  `screenHeightDp`, `smallestScreenWidthDp` and density.
- (2.95.1) **Write fixes**: `WriterEditor`'s `onChange` returns whether `WritingViewModel.edit`
  took the change; a refused one leaves the field's value as it was (the controlled-field way to
  filter input), so the editor can't show text the document doesn't hold. Documents' notes are
  kept per (project, document) in `synopses` until written, and `flush()` (leaving, another
  document or project, `ON_STOP`, `onCleared`) writes them through `WritingStore.updateLater`,
  which outlives the screen; each write reads the newest text when it runs. `DocSize.fits`
  checks the UTF-8 length without allocating (`DocSizeUnitTests` checks it against the bytes).
- (2.95) **A paper's copy with your notes** (`ui/books/PaperCopy`, `domain/books/ImagePdf`,
  `PaperCopyRules`): each page is rendered with `PdfRenderer` (`RENDER_MODE_FOR_PRINT`, 150 dpi,
  at most 3,000 px a side), the page's ink drawn over it (`InkPainter.picture`, clear, at the
  page's shape), JPEG at 88, and written straight out by `ImagePdf`, a small streaming writer
  (one image XObject and a one-line content stream a page, UTF-16 hex title, cross-reference
  table), so only one page is in memory; Android's `PdfDocument` keeps every page's recording
  until `writeTo`. Checked against pypdf (strict) and pdfium as well as `ImagePdfUnitTests`.
  Saving writes to the picked document and deletes it if cancelled or failed; sending writes to
  `cache/shared` (the FileProvider's only folder, cleared of copies an hour old) and shares it
  read-only. Vector ink via `PdfRenderer.Page.addPageAnnotation` needs API 36.1.
- (2.94) **Writing on PDFs** (`domain/ink/PaperInk`, `ui/ink/Notepad.PaperWriting`,
  `ui/books/PdfViewer`): a paper's writing is an `InkDoc` in `InkStore` with the id
  `paper-` + the first 16 bytes of SHA-256 of the book's id (a plain file name whatever the id
  holds), so backups and the newer-file guard come with it; `InkStore.sweep` keeps it, since no
  note names it, and sync leaves it out (only notes' ink is synced). Only written pages are kept,
  ids `p<index>`, at most `InkRules.MAX_PAGES`; with none left the file goes. In memory
  (`PaperInk.open`) there's a page for every PDF page, and pages written past the end of a
  replaced, shorter file are set aside (`beyond`) and saved with the rest. A page is 1,000 units
  wide and `PaperInk.heightOf(ratio)` tall (width over height kept between 0.34 and 3, within
  `InkCodec.MAX_XY`); the reader lays pages out in that same shape. `NotepadViewModel.openPaper`
  opens it (no page adding or removing, no paper or rest-zoom changes); `InkSurface.underlay`
  draws the PDF page under the writing and `fixedHeight` gives the page its shape. Reading,
  `InkPainter.picture(…, clear = true, height = …)` draws the ink see-through over each written
  page (at most 1,600 px wide). `PdfPages` keeps rendered pages by bytes (80 MB). Tested in
  `PaperInkUnitTests`.
- (2.93.1) **Lint's Compose checks** (they first ran in 2.92.2): `SettingsScreen` measures with
  one `BoxWithConstraints` around the page (`room()`); the one inside it was a `Box` in all but
  name, and `UnusedBoxWithConstraintsScope` is an error. A `BoxWithConstraints` whose scope
  nothing reads is a `Box`.
- (2.93) **Notes connect** (`domain/notes/NoteLinks`, `NoteQuery`; `ui/notes/NoteConnections`):
  tags and links are read from the note's words, so nothing new is stored on a note and sync,
  backups and exports are unchanged. `NoteLinks.tagsIn` is a character scanner (no regex), so a
  long line can't make it slow; tags are at most 60 characters, link targets 200 and titles 120.
  `NoteLinks.Index` is built off the main thread when notes change (not per keystroke) and gives
  `resolve`, `backlinks`, `mentions` (whole words, titles of four letters or more) and
  `linkCount`. `NoteQuery.parse` turns a search (at most 200 characters) into words, tags and
  operators; `NoteRules.view` filters with it. Smart folders (`SmartFolder`, at most 30, names
  40) are kept in the `notes` preferences (`smart_folders`), so backups carry them, and are
  re-read with the same limits after a restore. A rename prompt (`NotesViewModel.renamed`) asks
  before `NoteLinks.retarget` rewrites links in other notes, and not when another note still has
  the old title. Tested in `NoteLinksUnitTests`.
- (2.92.2) **Lint 8.8.2** (`android.experimental.lint.version` in `gradle.properties`): AndroidX's
  lint checks (Compose 1.9, lifecycle 2.10) need lint 8.8.2's stable analysis API and crashed under
  AGP 8.7.2's lint. `.github/scripts/gradle-check.sh` counts "could not resolve plugin artifact"
  as a download failure (retried, exit 2), not a failed check.
- (2.92.1) **Toolchain**: Kotlin 2.1.21, KSP 2.1.21-2.0.2 as KSP2 (`ksp.useKSP2=true` in
  `gradle.properties`), Hilt 2.57.2, Room 2.7.2 (`room.generateKotlin=false`, so the Java it
  generates is unchanged), androidx.hilt-work 1.3.0 (`hilt-navigation-compose` stays at 1.2.0:
  1.3 brings Compose 1.8). Ink 1.1.0-alpha14 is built with Kotlin 2.2, which Kotlin 2.0 and KSP1
  (analysis at 1.9) can't read.
- (2.92) **Review fixes**: `ChatViewModel.askAbout` sends the selected text as
  `attachmentStore.textDocument(..., own = false)` through `receiveShare`; `ShareActivity.textChat`
  always attaches a document (own = false), and long shared notes pass `outside = true`.
  `ChatTemplate.render` defuses every `CONTROL_MARKERS` entry in all turns (`defuse`, tested in
  `ChatTemplateDefuseUnitTests`); native `append_to_reply` keeps `defuse_special(text)`.
  `EpubText` reads entries with `readAtMost` (within `MAX_TOTAL_BYTES`) and caps `MAX_ENTRIES`.
  `PdfPages.close` waits for an in-flight render (`tryLock`, else closes under the lock off the
  main thread); `PdfPage` keeps its bitmap per page. `InkSurface` clears `panBefore` when a
  second finger joins. CI: `tests` has no `continue-on-error` and `sign` needs it; the regex
  check runs in `build`; the Lobster's unit tests and shared-look check block its build.
- (2.91) **The notepad's own brushes** (`InkBrushes`): Jetpack Ink pinned at `1.1.0-alpha14`
  (`libs.versions.toml`), whose custom brush API is public from alpha03. `fountainPen`, `pencil`
  and `inkBrush` are `BrushFamily`s built from `BrushTip` behaviours (`SourceNode` → `ResponseNode`/
  `DampingNode`/`NoiseNode` → `TargetNode`: pressure to size or opacity, tilt to width and opacity,
  speed to size, distance travelled and remaining for the tapers) and `BrushPaint` (the pencil
  `SelfOverlap.ACCUMULATE`). The stylus and finger kinds differ: a finger's drop pressure and speed.
  Each is made inside `made(...)`, which logs and falls back to the stock brush it replaced. No
  textures (a pencil-grain texture would need a `TextureBitmapStore` in every renderer: the live
  view, the page, thumbnails, exports); the grain is `NoiseNode` on opacity and size instead.
- (2.90) **PDF full screen and zoom**: `PdfViewer` holds `full` (`rememberSaveable(book.id)`, with
  `Immersive` and a Back handler) and `zoom` (`domain/books/PdfZoom`, tested in `PdfZoomUnitTests`:
  1 to 4, double tap to 2, pages drawn at `renderPx`, in half steps up to 2400 px). Two fingers
  zoom (an `Initial`-pass `pointerInput` that consumes, so the list doesn't scroll meanwhile); the
  list is `width = fitted × zoom` inside a `horizontalScroll` when zoomed. Full screen's pill is
  `FullScreenBar`, on the shared `ui/common/FloatingPill` (the notepad's pill moved there).
- (2.89) **The hand on the page** (`domain/ink/InkHand.kt`, tested in `InkHandUnitTests`):
  `PalmRules.isPalm` (pen down, hovering, within `NEAR_PEN_MS` of the pen, or `PALM_MM` wide, the
  width counted only once a pen has been used), `Smoothing` and `StreamLine` (a One Euro filter,
  in dp, per drawing pointer, fed through `InkSurface.withFeel` once per event; the last point is
  the raw one), and `FingerTaps` (2 undo, 3 redo, within `MAX_MS` and the touch slop). The surface
  takes back a pointer Android lifts with `FLAG_CANCELED`, notes the pen on every pen event and on
  hover (`dispatchHoverEvent`, and `penNear` from the notepad's Compose `pointerInput`, as hover
  may not reach an `AndroidView`), and puts the page back (`panBefore`) when one panning finger is
  taken back by the pen. `InkHistory.dropPage` replaces clearing on page removal.
- (2.88) **Notepad full screen**: `NotepadScreen(full, onFull)` is full screen now (it was the
  wide screen's list-hiding). `NotesScreen` holds it in `rememberSaveable(editing?.id)`, so it
  lasts while that note is open and through a rotation. While on (and the page has loaded) the
  notepad asks for `Immersive`, handles Back, and shows `FullScreenPage`: the `InkCanvas`, a
  `Pill` with `ToolPicker` (shared with the phone's tool row), `ColourButton` (the options
  sheet), `UndoRedo`, `PageSteps` (+ past the last page) and Leave full screen. Under
  `FULL_SCREEN_ONE_PILL` (520 dp) `PageSteps` moves to a pill at the bottom. All clear of the
  display cutout, fading to 30% while drawing; `PenPalette` on a wide screen once a pen is seen.
  The first time says how to leave (`NotepadPrefs.fullScreenSeen`, key `full_screen_seen`).
- (2.87.3) **Quick note keyboard**: `QuickNotePane(focusOnOpen)` asks for focus only when
  true (the selection's note; the bubble passes false), and `MicButton` hides the keyboard and
  clears focus (`LocalSoftwareKeyboardController`, `LocalFocusManager`) before dictation starts.
- (2.87.2) **Page size**: `InkSurface` zooms out to `MIN_ZOOM` (0.35 of the width, centred by
  `updateMatrix`); a pinch's end reports the zoom (`Listener.onZoomed`) and `NotepadPrefs.pageZoom`
  keeps it when it's 1 or less (`restZoom`, used when a page opens). The bubble's window itself is
  Android's to size (`setDesiredHeight` is a hint).
- (2.87.1) **Home's Markets line** is the age of the prices (`PriceBundle.lastClose`), not of the
  journal's last ticket; **Write** can be pinned again (`HomeSettings.pins` brings an old pin back).
- (2.87) **The rest of the design review**: `RailAside` and Write's binder button; `room()` by the
  window's height; `QuietBar` (domain/reader); `Timing.details` behind the Express's dateline;
  `ChartAxis` (domain/desk) for the Markets charts; `CardPrompt` and `shortModelName` in chats;
  `InstrumentPicker`; the Atlas's `MapOptions` and `AtlasFacts.labelOrder`; `WordStack` on a phone's
  Home. Tests: QuietBar, ChartAxis, ModelNames, Atlas, ExpressBreaking, HomeExtras.
- (2.86) **Titles and repeats**: `titleFor` (domain/chat/ChatTitles) names a chat after its
  attachment when the first words only point at it (ChatTitlesUnitTests); `Summaries.worthShowing`
  (domain/edition) drops a feed summary that repeats the headline (SummariesUnitTests). The
  Reader's title and headings are serif; Write's binder shows ⋯ on the open row; Flashcards' flip
  hint shows on the first card; the Atlas's top search hides beside the world card's.
- (2.85) **One kind of tab** (`SlothTabs` on the shelf and in Flashcards; Notes' kinds above its
  notebooks); outside documents in coral (`DocumentChip`); `slidingRow()` for chip rows; text
  links at least 48 dp wide.
- **Reader.** Tap **Read** on a catch (the morning brief, a fetched page, research), a Library
  document or a note to read it in full: headings, lists and links laid out for reading, text
  size (A− / A+), a white page for daylight (the sun / moon button; it stays as you left it),
  find in text, and it reopens where you stopped. (2.82) **Aa** holds the page's colour (as the
  app, white, cream, black: `ui/common/PageTone`, shared with Write; a white page from before
  carries over) and its **width** (Write's Narrow, Book, Wide; Book to start, about 65
  characters a line), the width growing with the text size; on a phone the size steps too. The
  hairline under the bar fills with moss as you read (`ReadingProgress`). Tap a link to have the Lobster
  fetch it, or pick several headlines with **+** and send them together; the reader itself never
  opens a link. Press and hold a paragraph to save it to Notes or ask a new chat to explain,
  simplify, translate or sum it up (the passage goes along as an attachment). Share sends the
  text as Markdown. On a tablet held sideways the catch, the Library and Notes sit beside it.
- **Search everything** (1.86). (2.84) Also a command palette: `domain/search/Commands`
  (places and actions, each with its words and where it lives; matched by title start, word start,
  then any word; tested in CommandsUnitTests) shown as **Go to and do** above the results;
  `runCommand` in MainActivity opens the page or changes the look or rail, never anything that
  sends. Ctrl+K opens it (`onPreviewKeyEvent` on the frame). (2.84) **Settings** have four groups
  and a search (`domain/settings/SettingsGroups`, a section's group by its title and words;
  `LocalSettingsView` decides which `Section`s draw; tested in SettingsGroupsUnitTests). (2.84) The
  **pen palette** on a wide notepad once a pen's been seen (`PenPalette`; presets in
  `domain/ink/PenPresets`, kept as a checked line in `NotepadPrefs`, tested in
  PenPresetsUnitTests; `InkSurface.Listener.onDrawing` fades it). The rail's Search (and the phone bar's, when chosen) opens one box
  for notes, chats, SlothBooks, Library documents, dictionary words, flashcards and Atlas places
  (`EverythingSearch`): each searched at once and on its own (one that fails or takes over 4 s is
  left out), case and accents ignored, a few of each or one kind in full, best first. A result
  opens where it lives, over Search, so Back returns to the results; notes, words and places can
  be opened on their own page with the same words. Recent searches are kept on the tablet only
  (Clear removes them). The chat list keeps its own search.
- **Notes** (1.80). A note keeps your words apart from the words you're quoting, and where they
  came from: a book and page, a web page and its link, a chat's tutor, a photo. Saving a passage
  from the Reader, a photo's text, a shared page or a chat reply fills these in. Notes live in one
  file on the tablet (`notes/notes.json`, written whole and atomically, off the main thread);
  notes from before 1.80 move in on first open, and the Reader's old "“…” — Title" notes become
  quotes with their book. Only http(s) links are kept. In backups since 1.80; restoring merges
  (the copy changed last wins) and never deletes, and an older backup's notes merge the same way.
  (1.81) The Notes page: search (quotes and lists too, accents ignored), notebooks (one per book
  by title, then Web, Chats, Photos and Loose; shown once there's more than one), filters (All,
  Pinned, Quotes, Lists), pinned notes first. A note opens in an editor (beside the list when
  the screen is wide, over it otherwise): where it's from (book and page, web page and link,
  other), the quote, your words and a checklist (Next starts the next item), saved a moment
  after you stop typing and at once when you close it or leave the app. An empty new note isn't
  kept. Pin, share as text, read in the Reader, delete with Undo, and **Ask about this note** or
  **Make flashcards**, which open a new chat with the note attached. A link is shown to copy,
  never opened.
  (2.94) **Writing on PDFs**: ✎ in a paper's bar (or full screen's pill) writes on the page with
  the notepad's tools; ‹ › go through the pages, Done goes back to reading. Your writing shows on
  its pages as you read, and the pages are marked; ⋯ lists them and can clear them. The PDF is
  never changed: the writing is kept beside it, in backups, not synced. (2.95) ⋯ › **Save a copy
  with my notes** or **Send with my notes**: a new PDF of the pages (as pictures, 150 dpi) with
  your writing drawn on.
  (3.1) **Picking words on a PDF**: press and hold a word and drag. Highlight (four colours), **Quote to Notes** (the note opens
  the paper at that page), **Ask**, or **Copy**. A tap on a highlight changes or removes it. ⋮ › **Highlights and quotes** lists
  it all by page. Highlights are kept beside the PDF, in backups, not synced, and are drawn into a copy with your notes.
  (2.93) **Tags, links and smart folders.** `#tag` anywhere in a note or its list tags it
  (`#trade/fx` nests under `#trade`; quotes aren't read for tags). `[[Title]]` or
  `[[Title|shown]]` links to the note whose first line is that title (accents and case ignored;
  the newest wins when two share it); a link to a note that isn't there starts it. Under each
  note, **Linked here**, **Mentioned, not linked** (with **Link**) and **Links from here**. A
  renamed note asks whether to move the links to it. Search understands `tag:` `#x` `from:`
  `has:list|quote|link|tag|ink` `is:pinned|open|done|outside` `before:` `after:` (dates as
  2026-12-01) `links:` `-word` and `"phrase"`; **Save as smart folder** keeps a search by name.
  Tags and smart folders are chips over the list, or (2.95.2) a sidebar when the page is 1,000 dp
  wide or more (a tablet on its side).
  (1.82) **Notes in a bubble.** The Notes page's float button puts SlothLlama's own bubble (the
  sloth on its face, `BubbleTarget.Toolkit`) over any app. (2.36) So does **Bubble** when you
  hold the app icon on the home screen: it floats the bubble, or puts it away when it's out,
  without opening the app (`BubbleToggleActivity`, not exported; the app's own shortcut starts
  it). If notifications or bubbles are off, a short note says which and opens the right
  settings page. Every bubble now has tabs, Chat and
  Note; SlothLlama's opens on Note and chats with the general assistant, a tutor's opens on Chat.
  The Note tab: **Reading** (what you're reading, kept until you change it: recent sources, books
  marked Reading in SlothBooks, or something new, with the page), the box ready to type in,
  **Paste quote** (shown only while the clipboard holds text; only the clip's type is checked
  until you tap it), dictation on the tablet (SenseVoice or Whisper, whichever is imported), and
  **Save**, which keeps the box open and offers Undo. Unsaved words stay as a draft. Below, the
  newest notes from what you're reading; a tap opens it on the Notes page.
  (1.83) **Note in SlothLlama** in any app's text-selection menu (`NoteActivity`, its own task, so
  the reading app stays behind): a quick note over the page with the selection as its quote and
  what you're reading as its source. It only fills the note in; nothing is kept until Save, after
  which it closes (Undo first). Closed unsaved, the words wait as the bubble's draft; a selection
  that replaces a quote you hadn't saved offers Undo. Works with bubbles off. Sharing a link offers
  **I'm reading this**, which makes that page the source for notes from the bubble and selections.
  (2.81) **For** under it picks where a note goes: Notes, or a Write project as a jot (see Write).
  (1.84) **Look up** and **Tones** tabs in every bubble, shown in place rather than as sheets over
  a small window: the Dictionary's search and a word's entry (`WordLookupContent`), with **Add to
  note** putting "饱 bǎo — full; satiated" into the Note tab's box; a Pinyin syllable opens the
  Tones tab (`SyllableTones`, then the initial's syllables to browse), and a character there opens
  it in Look up. The selection note has Note and Look up too; Look up starts with the selection
  when it's short.
  (1.87) A **Photo** tab in every bubble (`PhotoPane`): the camera runs inside the bubble, so the
  app you're reading stays put; frame the words, tap the shutter, and they're read on the device.
  Tap a word on the picture for its entry and **Add to note**; **Keep as a note** saves the lines
  as a quote with "A photo" as its source. The picture button opens the Photo Picker (recent
  screenshots first). The tabs now stack their icon over the name so five fit a phone.
  (2.20) **Choose the tabs** (the button at the end of the row, `BubbleTabsSheet`): up to five,
  in your order, hidden ones listed to add back; Chat always stays. SlothLlama's bubble opens on
  Note, or your first tab if Note is hidden; a tutor's on Chat. Look up's tone link still opens
  Tones when it's hidden, shown at the end of the row while you're there. Kept in app
  preferences (`bubble_tabs`, in backups); rules in `BubbleTabRules`, tested in BubbleUnitTests.
  (2.74) **Writing** (`ui/write`, `domain/write`, `data/write/WritingStore`): projects of long
  writing under Know. A project's file (`files/writing/<id>/project.json`, `Binder`) holds the
  binder: Draft, Notes and Research (fixed), folders and documents (up to 5,000 items, 12 deep),
  each document's word count and time, its notes, and the trash; each document's Markdown is its
  own file (`docs/<id>.md`, up to 2 MB). Every file is written whole (`Durable`); a project file
  is read back with ids, roots, kinds, depth and size checked and titles cleaned. Deleted items
  and projects are kept 30 days. The editor (`WriterEditor`) styles Markdown as it's shown
  (`Markup`: headings, quotes, lists, emphasis, code; marks greyed; the text itself stays plain),
  continues lists on Enter, and saves 0.8 s after the last key and at once on leaving
  (`WritingStore.saveLater`, so leaving can't lose it). Words: runs of letters or digits (with ' and
  - inside), each Chinese or Japanese character one (`Words`). In backups (`writing`): a project
  in both keeps the copy changed last, and the other's extra documents go to its trash.
  Private (out of the model and the library) by default. Tested in WritingUnitTests.
  (2.75) **Targets** (`Targets`, `Pace`): the project's words, date and writing days give the
  daily pace (writing days from today to the date, both included); a **session** (`Session`, one
  local calendar day) adds up the change in each saved document's words, so cuts count, Draft
  only unless you choose. Its goal is set as the day begins and follows a change of targets.
  **Find** (`Find`): literal text (no regular expressions, so nothing typed can make it slow),
  case and whole-word options, up to 5,000 matches; Replace all snapshots each document first.
  **Snapshots** (`Snapshots`, `snaps/<document>/index.json` and one .md each, written whole;
  ids checked on reading): up to 50 a document, the oldest automatic ones let go first; one is
  taken before Replace all, before a document is emptied and before one is put back; in backups,
  merged by id. **Export** (`Compile`): the Draft in binder order, or one document, to a file
  through the system's file picker (no permission needed); file names are made from the title's
  letters and digits only. Saves are taken in the order they were asked for (`WritingStore`), so
  a slow earlier save can't land after a later one. **Focus mode** keeps the cursor's line near
  the middle; the editor scrolls itself to keep the cursor in view. Tested in WritingToolsUnitTests.
  (2.81) **Jots** (`Jots` in domain/write): the bubble or a typed note into a project's Notes
  folder as a new document (`Binder.jot`, at the top; `WritingStore.jot`). Its text is built by
  `Jots.text` (the quote as `>` lines, your words, then one "From:" line: the source's title on one
  line, its link only if it's https). The node keeps when (`jotted`), from where (`from`: bubble
  or notes, cleaned when read), `outside` (a quote, or a note already marked outside) and `fresh`
  until it's opened (`Binder.seen`, which leaves the project untouched otherwise, so opening isn't
  an edit). `WritingPrefs` keeps the bubble's target (`jot_to`, a checked id; a project since
  deleted reads as Notes) and `keep_copy` (off). Undo: `WritingStore.unjot` sends the jot to the
  project's trash. A note moved without a copy goes through the page's Delete with its Undo, which
  also takes the jot back out; the move deletes the note that was sent even if another is open by
  the time the jot is saved. Tested in WritingJotsUnitTests.
  (2.80) **Write** (renamed from Writing; its tile is under Know › Your own, beside Notes). The
  page's **look** (`WriteLook`: `WriteFont`, `WriteSize`, `WriteSpacing`, `WriteWidth`, in
  `WritingPrefs`): the editor's font family (`ui/write/WriteFonts`), its size and line height as
  scales on `SlothType.Writing`, and the column's widest. Compile can use the font: by name in Word
  and EPUB (with a fallback), and in the PDF itself (`FontFiles.faces`: exact weights from the
  variable files, the static files as they are; the font's own bold and italic in spans).
  (2.78) **Compile** (`Book`, `Books`, `Docx`, `Epub` in domain/write; `BookPdf` in data/write):
  the Draft (binder order) or one document becomes a `Book` of blocks (headings, paragraphs,
  quotes, list items with their own marks and indents, separators, page breaks) with runs of
  bold, italic and code, from the editor's own `Markup` spans, a line a block. Word: Office Open
  XML (document, styles with Heading 1–6, Title and Quote, core properties, the page size and
  margins). EPUB 3: the `mimetype` entry first and stored, container, package, a contents page,
  a title page and a chapter per page break. Every piece of text goes through `Xml.text`
  (characters XML can't hold dropped, lone surrogates too, & < > " ' escaped). PDF: `PdfDocument`
  with `StaticLayout`, real text, page numbers, paragraphs split across pages by line. Settings
  (`CompileSettings`) live in the project file and are cleaned when read. Tested in
  WritingCompileUnitTests (each file unzipped and parsed as XML, with hostile text in it).
  (2.77) Focus mode is **full screen**: it asks the shell for the whole screen (`ui/common/Immersive`:
  a composition local the shell reads), which hides the places (rail or bottom bar) and the system
  bars until the page lets go. **The page's colour** (`WritingPage`, `WritingPrefs`, file
  `writing`, in backups): the document pane is drawn in the app's light or OLED palette, or the
  light one on the notepad's cream paper, whatever the app's own theme.
  (2.21) **Handwritten notes** (`ui/ink`). A note can be written by hand: Notes' pen button, or
  the bubble's **Write** tab (Write replaces Tones in the default tabs). A page is 1,000 × 1,414
  units (A4's shape) whatever the screen; the screen fits its width and zooms to 5×. The page is
  an `InkSurface`: finished strokes drawn underneath with Jetpack Ink's `CanvasStrokeRenderer`,
  and Ink's `InProgressStrokesView` on top for the stroke under the pen (front-buffered, the
  least delay the screen allows). The surface decides what each pointer does: a pen writes with
  the tool (its eraser end, or the side button held, erases); a touch while a pen is down or for
  400 ms after is a palm and ignored; a finger writes only while **Finger draws** is on (until a
  pen is first used here), otherwise one finger moves the page and two move and zoom (a stroke the
  first finger began is taken back). Tools: Pen and Brush (Ink's pressure pen, Brush broad),
  Pencil and Marker (the marker, Pencil thinner and see-through), Highlight (the highlighter, its
  overlaps not darkening), the eraser (whole strokes it touches), Select (a lasso holds strokes
  60 % inside it; drag to move, kept on the page; Duplicate, Delete) and Shapes (line, arrow,
  box, oval, drawn as even strokes). Six ink colours, each with a shade for light paper and one
  for dark (`InkColour`); three widths; each tool remembers its own (`NotepadPrefs`, in backups).
  Paper: white, cream, grey, black or eight more; ink called "Ink" flips black/white with the
  paper. Undo and Redo (`InkHistory`, 100 steps), pages up to 100 (a removed page clears its
  steps). **Read my writing** draws the page black on white and reads it with the photo reader
  (`TextReader`, ML Kit's bundled models, nothing downloaded), to copy or use as the note's typed
  words. **Save page as a picture**: a PNG to a file you pick (`CreateDocument`).
  Storage: `files/ink/<id>.ink`, one file per note, written whole and atomically off the main
  thread (`InkStore`), a moment after the last change and at once when the page goes. The format
  is the app's own (`InkCodec`): "SLNK", a version, the doc's details as JSON, then each stroke's
  tool, colour, width and points (tenths of a unit, ms gaps, pressure, tilt and orientation as a
  byte each; about 9 bytes a point). A note holds the id in `Note.ink`; a handwritten note isn't
  kept until something is written on it, and a deleted one's file goes once Undo has passed
  (files no note names are swept after a day). The bubble's page is a draft (`ink/draft.ink`)
  until **Save to Notes** gives it a note. In backups (`ink`, each file in Base64); (2.35) Devices
  in step carries the pages too (below), and until they arrive the note says so on the other device. Rules in
  `InkRules`, `InkGeometry` and `InkCodec`, tested in InkUnitTests and NotesUnitTests.
  (2.72) **Layers** (`InkLayer`, `ui/ink/LayersPanel`): up to 12 a page, bottom first. Each has a
  name, an eye (hidden layers aren't drawn, in pictures and thumbnails too), a lock (kept from
  the eraser, Select and Clear page) and an opacity (the layer drawn as one, then faded, so its
  own strokes don't darken where they cross). A stroke names its layer; one naming a layer the
  page lacks is on the bottom one. New strokes go on the chosen layer; a hidden or locked one
  takes none and says why. Add (above the chosen one), rename, duplicate, merge down (opacity
  carried into the strokes), move up or down, delete (the last layer is only cleared). Undo is
  now a whole page per step, layers included. On the tablet sideways the right-hand strip has
  Pages | Layers (long-press a layer for its actions); upright, the page bar's Layers button opens
  a sheet. File version 2 (`InkCodec`) adds each page's layers and, per stroke, its layer index,
  opacity and its own ARGB (0 = the palette colour; for the colour picker in 2.73); a note without
  layers is still written as version 1, byte for byte, so an older SlothLlama reads it. A file
  this version can't read (newer or damaged) is never written over: the note says why, backups
  carry a newer file as it is, and a backup may replace a damaged one, never a newer one.
  Tested in InkLayerUnitTests.
  (2.73) **Drawing tools** (`InkTools`, `ui/ink/ColourSheet`): any colour (HSV square, hue bar,
  hex, eight recent) as a stroke's own ARGB, a width scale (0.3 to 4) and opacity per tool
  (`NotepadPrefs`); the eraser by **whole strokes** or **part** (`InkTools.erasePart` cuts a
  stroke where the eraser's circle passes, a segment crossing it too), in three sizes; Select's
  **handles** size (corners) and turn (the round one, snapping to 15°) about the box's centre, plus
  flip and move to another layer; **hold to straighten** (600 ms still: `InkTools.straighten`
  fits a line, box or oval, else nothing; two Undo steps). **Exports**: see-through PNG, SVG
  (`InkSvg`, each shown layer a group at its opacity, polylines at each stroke's width) and PDF
  (`PdfDocument`, every page as a 150 dpi picture). **Sending a note** (`InkShare`): a
  `.slothnote` file ("SLNT", version, the note's words and times as JSON, then the pages as an
  `InkCodec` file) to the share sheet through a FileProvider limited to `cache/shared` (not
  exported; files there older than an hour are cleared) or to a file you pick; **Import a
  handwritten note** reads one (at most 16 MB), checks it in full, gives it new ids and marks its
  words as outside text. Tested in InkToolsUnitTests.
  (2.79) **The ruler** (`Ruler`, `InkRulers`; `Guides.ruler`): a band 64 units wide drawn only by
  `InkSurface`. A finger that lands on it (8 dp of slack) takes it; a second finger, anywhere,
  turns it about the two fingers' middle (snapping to 15° within 2.5°); the pose is kept in the
  notepad's state, not the note. A pen (or a drawing finger) starting within 14 dp of a long edge
  draws a straight stroke projected onto that edge, kept to the ruler's length. A pen coming down
  no longer cancels a finger that's holding the ruler. Tested in InkRulerUnitTests.
  (2.77.1) Pen and Brush use Ink's pressure pen (pressure- and speed-sensitive) only for a stylus;
  a finger's stroke (no pressure) gets the marker's even line, live and when redrawn
  (`InkBrushes.brush(…, stylus)`). The notepad's bar pads itself below the status bar.
  (2.81.1) A finished stroke tells a pen by its pressure, so `InkBrushes.fromInk` keeps pressure,
  tilt and orientation only from `InputToolType.STYLUS` inputs: Ink records a finger's contact
  size as pressure, which made finger strokes redraw with the pressure pen once finished.
  (2.77) On a narrow screen (under 640 dp) the row under the page drops the size dots (they're in
  the colour and width button) and shows the finger switch as its icon; every text in that row is
  one line, so nothing can wrap it taller.
  (2.76) **Page sizes** (`PageSize`: A4 upright, A4 sideways, square, long): a page keeps its own;
  new pages take the one chosen last, and an empty page changes with it (a trace sheet stays A4).
  A long page is A4's width and as tall as its writing plus 500 units, up to 3,000 (`InkRules.height`).
  Lines are laid out for each size (`InkTemplates.marks(t, w, h)`). **Guides** (`Guides`, grid or
  dots, 25, 50 or 100 units apart) are drawn by `InkSurface` only, never into the note or its
  pictures; with **snap**, a shape's ends land on the nearest guide point. **Pressure feel**
  (`PressureFeel`: light p^0.6, normal, firm p^1.6) bends a pen's pressure as it's written (each
  event copied with the new pressure for Ink's live stroke), so what's kept matches what was
  drawn. **Filled shapes** (`InkStroke.filled`): boxes and ovals from Shapes filled in their colour
  and see-through; touched anywhere inside; a cut one loses its fill. **The eyedropper** draws the
  screen into one pixel where you tap (guides left out). **Photo layers** (`InkLayer.photo`,
  `InkPhoto`, `ui/ink/InkPhotos`): the system photo picker (no permission); the picture is read
  (at most 40 MB), turned upright, scaled to 2,048 px and written again as JPEG, so none of the
  original file's details (place, camera, time) come with it; up to 12 a note, 3 MB each, 10 MB
  in all, kept inside the note's file so backups, other devices and a sent note carry them. A
  photo layer starts at the bottom, locked and half see-through, and can't be merged down. The
  file's **version 3** carries page sizes, fills and photos; other notes are written as before.
  Exports draw them all (PDF pages in each page's shape; SVG embeds the JPEG). Tested in
  InkDrawingUnitTests.
  (2.22) **Lines** (Paper → Lines): `InkTemplate` (a page stores its id; one this version doesn't
  know shows blank) laid out in page units by `InkTemplates` as lines, boxes, dots and labels with
  a weight (faint, line, strong, red accent, green) that `InkPainter` colours for light or dark
  paper, never thinner than a pixel. Everyday: blank, lined, dotted, grid, to-do, Cornell,
  storyboard. Music: staff, guitar tab, chord boxes. Chinese and Japanese: 田字格, 米字格,
  回宫格, 九宫格 (110-unit squares, eight to a row), pinyin four-line groups, 原稿用紙. For this
  page or every page; new pages copy the page you're on, new notes the last choice
  (`NotepadPrefs.template`). Tested in InkTemplateUnitTests.
  (2.23) **Trace sheets** (Paper → Lines → Trace sheet, or ⋯ → Make a trace sheet): characters
  typed, pasted or taken from flashcards (due soonest first), Chinese characters only, each once,
  up to 40 (`TraceRules.chars`, beyond the basic plane too). A page holds eight rows: the character
  solid, then 0–4 grey copies, then empty squares to six, in 米, 田, 回 or 九宫格; Jyutping and/or
  Pinyin to the left, looked up once with `ChineseDictionary.romanize` and kept on the page
  (`InkPage.trace`, a `TraceSheet`, cleaned on reading: Chinese characters only, readings to
  letters, digits and tone marks, squares and counts from the known set). Characters are drawn in
  the device's own font. The sheet replaces an empty page or goes after the open one
  (`InkRules.placeSheets`). Tested in TraceSheetUnitTests.
  (1.85) **Export as Markdown** (Notes ⋯): the notebook you're looking at, or all notes, to a file
  you pick (`CreateDocument`), a heading per notebook, the quote as a block quote, lists as tasks.
  Nothing else is written or sent. On a book's SlothBooks page, **Your notes** shows the notes
  from that book, **Open in Notes** opens its notebook, and **Note while reading this** makes it
  the book (at the page you're up to) that the bubble's and selections' notes go with.
  (1.89) **Devices in step** (Settings → Devices in step): your notes the same on your phone and
  tablets. On the first device, Start; on the others, Join with a code (scan its QR code or type
  it). Each device leaves a sealed snapshot in the Lobster's mailbox (`sync/out`); the Lobster
  carries it to a private folder in your Google Drive and brings the others' back (`sync/in`).
  New notes travel, a change on one device is taken, a change on both keeps the later and a copy
  of the other, and a delete travels unless the note was edited elsewhere after it. Syncs as the
  app opens, shortly after a change, and with Sync now. Needs SlothLobster 1.16. (1.89.1) A
  mailbox folder shared between devices (by Syncthing) works with no carrying: the other
  devices' own snapshots are read from `sync/out` too.
  (1.90) **Flashcards, SlothBooks and the reading list travel too**, each with its own switch.
  Each kind is matched by what two devices agree on without having talked (`SyncKinds`): a card
  by its language and word (the later review wins, so the schedule is the latest), a book by
  title, author and edition (its file, cover, your own shelves and the Lobster's papers stay on
  their device), a saved page by its link, with its text for pages still to read. A snapshot
  that hasn't changed isn't written again, so the Lobster has nothing to resend.
  (2.35) **Memory and handwriting travel too.** Memory (what you asked SlothLlama to remember) is
  matched by its words, case aside; an edit is the old words gone and the new ones added. What
  comes in goes into chats as your own words, so it's cleaned like outside text and kept to
  memory's own length, 500 at most. (2.41, 2.45) Every new one (an edit arrives as a new one) waits in
  Settings → Memory (`MemoryInbox`,
  `MemoryReview`) with a tick each, Keep all / Keep ticked and Decline all; declined ones don't come
  back; a note says when some begin waiting. Handwritten notes' pages go in a sealed file of their own
  (`<device>.ink.sync`, bound to being an ink file of that device, like the press's): every page
  a note on that device points to, newest first, up to 11 MB; written only when a page changed.
  A page is taken only if a note here points to it and it's newer than the copy here, read back
  in full by `InkCodec` like a backup's; nothing is deleted from a file, and a page goes when its
  note does. Needs SlothLobster 1.34 to carry the file by Drive (a shared folder needs nothing).
  (1.96) **One Sloth Express on every device.** In the Express's settings, **Printed on** picks
  the device whose Lobster makes the paper (each device's own, as before, is the other choice).
  Its newest papers (up to four, pictures and all, within 12 MB) go to your other devices in a
  sealed file of their own (`<device>.press.sync`, sealed like a snapshot but bound to being a
  press file), written only when there's a new paper; the Express's settings, what you've read
  in each paper (story by story, so reading on two devices at once loses nothing) and the desk's
  notes travel with devices in step under **The Sloth Express**. The other devices' Lobsters get
  the settings "quiet": they keep them but make no paper at its times (and no daily brief); a
  paper that's late says so and offers **Make one here**. The settings now go to the Lobster on
  their own a little after a change, here or on another device (only where the Express was set
  up before, or on the press). Needs SlothLobster 1.18. When two devices' settings differ, the
  later change wins.
  (1.88) **Voice memos.** The Note tab's mic records for up to ten minutes, with a clock, the
  loudness, Cancel and **Stop and write it down**; the words go into the box to tidy and Save.
  The models read about half a minute at a time, so a memo is written down in pieces cut at its
  pauses (`SpeechSegments`, tested in VoiceUnitTests) and joined back. Notes ⋯ **Write down an
  audio file** does the same for a file you pick (`AudioFileDecoder`, Android's own decoders:
  m4a, mp3, ogg, wav…), saving the words as a new note with the file's name as its source.
  (2.44) **Long recordings.** Notes' mic button records up to an hour (a talk, a lesson, a
  meeting) in the language you pick (or Guess), with the screen off if you like: a microphone
  foreground service (`RecordingService`) with a notification showing the time and Stop. Speech is
  cut where the speaker pauses by Silero VAD (sherpa-onnx's, fetched and checksum-checked with the
  library; without it, at the quietest moments), and each piece is
  written down while the recording goes on (`LongRecorder`) and shown with its time. Stop writes
  down what's left and saves a note with each piece on a line after its time ("[12:34] …"), in
  parts if it's longer than a note holds. If Android closes the app mid-way, Notes offers to
  finish the recording from what was kept.
  (2.50) Pieces are sized for the voice model (`PieceCutter`): the VAD counts pauses from 0.35 s,
  stretches close together are joined to about 12 s, each piece keeps 300 ms of sound before and
  250 ms after from the recorder's own 64-second buffer (`SoundRing`, never overlapping the piece
  before), a waiting piece goes after 1.5 s of quiet (2.56: or after 0.85 s once it holds 4.5 s
  of speech, since a longer pause is where speakers usually switch language and each piece gets
  its own language guess), and anything longer than the model's limit
  (16 s for SenseVoice, which drops words on long clips; 25 s for Whisper) is cut at its quietest
  moments.
- **Highlights that come back** (1.66). Press and hold a passage in the Reader (a Library
  document, Later, an Express story, a catch) and choose **Highlight**. Three days later it comes
  back in the morning paper under **From your reading** (at most three a morning), with
  **Remembered** (it returns after a week, then a month, three months, eight), **Again soon**
  (tomorrow), **Make a card** for a Chinese passage (the passage with its Pinyin) and **Ask the
  Librarian** (a new chat with the passage attached). All of them are in Library › Highlights.
  Kept on the tablet, up to 1,000, and in backups with the settings.
- **Models** (1.71 order): the models on this tablet first, then **Add a model** (from a file or
  with the Lobster, one switch), then **Engine and voice** folded into rows (runtime and GPU,
  benchmark, the two voice models) that open in place.
- **Models through the Lobster** (1.67, needs SlothLobster 1.15). Models → Add a model → **With
  the Lobster**: a Hugging Face repository and a .gguf file (and a vision file if you want
  photos). Leave the file empty and the Lobster sends back the repository's .gguf files to tap.
  The Lobster downloads on Wi-Fi only, ten minutes at a time between its other jobs, picks up
  where it stopped, and checks the size, the GGUF header and the SHA-256 Hugging Face publishes.
  The card shows how far it's got; **Import** copies the file in, checking the SHA-256 again,
  and clears it from the mailbox folder. Models split into parts aren't fetched yet.
- **Backups.** Settings → Backup: one file with chats, custom personas, flashcards, notes, the SlothBooks shelf and settings,
  optionally AES-256 encrypted with a password. Restore adds it back. Models aren't included, but
  a backup lists their names (and the Library's), so a restore shows what to import again.
  **Back up every week** saves an encrypted backup into a folder you choose (an SD card or USB
  stick is safest) and keeps the newest four; its password is locked by the Android Keystore.
- **Diagnostics.** Settings → About → Diagnostics: version, device, memory and any recent crash,
  noted on the tablet only, to copy into a bug report. (2.26.1) Also **Crash report** in the
  gear's menu on the rail, which needs nothing from Settings (`CrashReportDialog`), so a crash on
  the Settings page itself can still be read and copied.
- **Updates with Obtainium.** Each signed build is published as a GitHub release
  (`slothllama-v…`), so Obtainium can install updates. See [docs/UPDATES.md](docs/UPDATES.md).
- **Small things.** Continue for cut-off replies, chat search, one-tap follow-ups (Correct me,
  Quiz me…), home-screen shortcuts, a character-size setting, speed / context under replies,
  and an optional daily flashcard reminder.

## Security model
- **No network.** The app has no internet permission, so Android refuses any connection it
  tries to make. Models come in through **Models → Import**. Settings → Privacy shows the status.
- **Private signing key.** Release builds are signed with your own key, kept only in GitHub
  and in your Termux home. (2.43) In GitHub, the key (`SLOTH_KEYSTORE_B64`,
  `SLOTH_KEYSTORE_PASSWORD`) lives in a protected **Environment** named `release`, never in the
  repository's own secrets: the build makes the APK unsigned and never sees the key, and only the
  `sign` job (both apps' workflows) can read it, after you approve it. That job runs none of the
  repository's code: it checks the unsigned APK again (the right package; for SlothLlama, no network
  permission; for the Lobster, nothing it shouldn't ask for) and signs it with the SDK's apksigner.
  So a push to the repository that you didn't make, or a changed build step, can't put a signed
  update on your tablet without your tap. One-time setup in the repository's Settings:
  1. **Environments → New environment** `release`. Tick **Required reviewers** and add yourself;
     under **Deployment branches**, allow only `sloth-terminal`.
  2. In that environment, add the secrets `SLOTH_KEYSTORE_B64` and `SLOTH_KEYSTORE_PASSWORD`
     (and `SLOTH_KEY_ALIAS` if yours isn't `slothllama`).
  3. **Secrets and variables → Actions**: delete the repository-level copies of those secrets,
     since any workflow could read those.
  Each release then waits at "sign" for **Review deployments → Approve** (the GitHub app has it
  too). Approve only runs of commits you pushed. Use two-factor sign-in on GitHub: someone who can
  sign in as you can still change the environment's rules.
- **Allowlists, checked twice** (2.48, Lobster 1.36). `.github/scripts/apk_check.py` reads each
  finished APK and checks it against what the app is meant to hold: every permission, every part
  of the app other apps can open without a permission, and every native library, each on a list
  in that file. Some rules always stop a release: SlothLlama asking for any network permission;
  a debuggable build; backups allowed; cleartext traffic; a copy of the tablet's OpenCL or Vulkan
  driver; or code tucked away where Android wouldn't normally load it (a .dex, .jar or .apk under
  assets/ or res/). The build job shows its findings in the run's summary, so you can read them
  before approving; the sign job runs the same check again, in a step that holds no secrets,
  before the key is read. Anything off the lists is a warning at first. Once a run or two has
  shown the lists are right, set the variable `SLOTH_STRICT_CHECKS` to `true` in the `release`
  environment (Environments → release → Environment variables), and from then on anything new
  stops the signing until it's added to the list on purpose.
  (2.55, Lobster 1.37) Two more lists: the apps and intents each app asks Android to let it see
  (`<queries>`), and providers that can grant access to their files (none today). A shared user
  id always stops a release. The summary also lists, for information, the web hosts and the
  hand-off intents (VIEW, SEND, SENDTO) named anywhere in the app's code, from the dex string
  tables, so a new one between releases stands out; code can build a string at run time, so
  it's a check for drift, not a defence.
- **Signed commits** (2.48). So that a commit pushed with a stolen token, or made on a machine
  that isn't yours, can't reach `sloth-terminal` at all, require every commit there to carry
  your signature. One-time setup:
  1. In Termux: `pkg install openssh`, then
     `ssh-keygen -t ed25519 -f ~/.ssh/sloth_signing -C "signing"` (give it a passphrase).
  2. Tell git to sign with it:
     `git config --global gpg.format ssh`,
     `git config --global user.signingkey ~/.ssh/sloth_signing.pub`,
     `git config --global commit.gpgsign true`.
  3. On GitHub: Settings → SSH and GPG keys → New SSH key, **Key type: Signing Key**, and paste
     `~/.ssh/sloth_signing.pub`. The email in your git config must be one of your verified
     emails for GitHub to show the commits as Verified.
  4. In the repository: Settings → Rules → Rulesets → New branch ruleset, target
     `sloth-terminal`, tick **Require signed commits** (and **Block force pushes**).
  Patches applied with `git am` are then signed as they land (`git am -S` does the same
  explicitly). A push with an unsigned commit is refused.
- **Model files are the main untrusted input.** GGUF headers are sanity-checked before they
  reach llama.cpp, and Models → fingerprint shows each file's SHA-256 to compare with
  Hugging Face. Only use models from publishers you trust, and keep llama.cpp up to date.
- **Doors in, and what they can do.** "Ask SlothLlama", "Share to SlothLlama" and the Lobster's
  mailbox can only fill the message box, attach something or offer a catch to file: none of
  them can send a message or act. The mailbox is AES-256-GCM encrypted; its key is wrapped by the
  Android Keystore and kept out of backups.
- **Chat bubbles show no chat** (1.76). A bubble's notification and shortcut carry only the
  tutor's name; the lock screen shows "SlothLlama · A chat". The bubble's window isn't exported,
  reads its chat from the intent's data and checks it, and goes when the chat is deleted or
  archived.
- **Nothing leaves in logs or backups.** Chat text isn't logged, and app data is excluded from
  cloud backup and device transfer. Settings → Privacy screen blocks screenshots and Recents.
- **The hand-off with the Lobster** (1.43). The one door besides the mailbox, on this tablet
  only: SlothLlama hands the Lobster a story's link to open, and the Lobster's tab can ask for
  Read it clean or Save for later. Both ways need the Lobster's signature-level permission, and
  each app also checks the other is signed with your key (1.45). The Lobster opens only links it
  brought; SlothLlama acts only on stories in a paper here. It carries a link, never data.
- **Voice memos aren't kept** (1.88). A memo is recorded into memory, written down on the device
  and let go; an audio file you pick is read once through the picker's link, never copied.
  Recording stops at ten minutes, and a picked file is read for its first ten. (2.44) A long
  recording keeps each piece of sound in the app's own files only until its words are kept, then
  deletes it; the words go in as they're written (synced to disk), and the folder goes once the
  recording is a note. No sound is ever kept after that, shared, or put in backups.
- **Photos are read, not kept** (1.64). (1.87) The camera is the app's own: the picture goes from
  the camera to the text reader in memory and is never written to storage, so the FileProvider
  the camera app used is gone. The camera runs only while its view is on screen and in front
  (bound to that screen's lifecycle), so a collapsed bubble or a locked screen stops it. The
  camera permission is asked the first time you open it; picked photos come through the Photo
  Picker, which needs none. Text found
  in a photo is cleaned of control characters, capped, and passed on only when you tap, as a
  document. ML Kit's usage reporting would need the network, which the app doesn't have.
- **Devices in step are sealed end to end** (1.89). Each device seals its snapshot (AES-256-GCM,
  the device's id bound in so files can't be swapped) with a key derived (HKDF-SHA256) from a
  128-bit pairing secret. The secret moves only screen to camera as a QR code, or typed as 27
  characters with a check character; it's kept wrapped by the Keystore, isn't backed up, and is
  never given to the Lobster, so the Lobster and Google only ever hold sealed files. The code is
  shown only on a tap, with screenshots blocked while it's up. A snapshot older than the last one
  from that device is refused (no rolling a device back), and what comes in is size-capped and
  cleaned like any outside content (`NoteRules.clean`). Merging: `SyncRules`, tested in
  SyncUnitTests.
  (1.96) The press's papers are sealed with the same key, bound to the printing device and to
  being a press file (a snapshot can't pass for one); each paper in it is checked exactly as a
  paper from the Lobster is (known format, sizes capped, links only https, pictures redrawn here),
  and a file already taken isn't read again. Rules: `OneExpress`, tested in OneExpressUnitTests.
- **Handwriting files are data** (2.21). A handwritten note's file is read by the app's own
  Kotlin (`InkCodec`), never by a native parser: magic and version first, every count and size
  capped (16 MB a file, 100 pages, 20,000 strokes a page, 10,000 points a stroke, 3 million in
  all), positions clamped, and a file must carry the id it's filed under. Ids name files, so
  only letters, digits, - and _ pass, wherever they come from (a note, a backup, another device);
  anything else is dropped. A page leaves only as a PNG to a file you pick, and reading your
  writing happens on the device. (2.72) Layers in a file are checked too: 1 to 12 a page, ids
  plain and once only, names cut to 40 characters without control characters, opacity clamped,
  and a stroke's layer must be one of its page's. (2.73) A `.slothnote` file from anyone is
  read the same way (its pages through `InkCodec`, its words capped at 20,000 characters without
  control characters, its sizes checked to the byte), becomes a new note with ids of its own (it
  can't replace one), and its words count as outside text. Sending one hands the share sheet a
  single file from `cache/shared` through a FileProvider that isn't exported and reaches nothing
  else. (2.76) Photos in a note's file are checked before any decoder sees them: at most 12, ids
  plain and once only, 1 to 2,048 px a side, 3 MB each and 10 MB in all, and JPEG by their first
  bytes; only then does Android's image decoder read them, never bigger than the file says. A
  layer naming a photo that isn't there shows none.
- **Writing's files are data** (2.74). A project file is read by the app's own Kotlin with every
  id checked (letters, digits, - and _ only, so an id can't name another file), the three
  fixed folders, kinds, depth (12) and size (5,000 items, 4 MB) checked, and titles cleaned of
  control characters; a document is read up to 2 MB. Backups are checked the same way before
  anything is written, and a merge never deletes a document. Nothing in a project reaches the
  model or the library.
- **Outside text** (2.32). Text you didn't write (a page or findings the Lobster brought, a shared
  article, a file, a photo's text) is cleaned of what a reader can't see before it's kept or
  read: Unicode tag characters, zero-width and joiner characters, bidirectional overrides and
  isolates, the byte-order mark, soft hyphens and control characters (`UntrustedText`; every
  visible character, Chinese, kana, tone marks and emoji included, stays). Documents are marked as
  your own (`own="yes"`: a note, a desk or book card, the calculator's numbers) or not; anything
  unmarked, older messages included, counts as outside. In a chat holding outside text the model
  can't offer to remember anything (it may offer a note), can't offer a question to the Lobster,
  and every suggestion it makes there says so in amber; the tap checks the card again. In any
  chat, a web question it offers may not hold a web address, a query string, a long encoded-looking
  string, nine digits or more, or an e-mail address (`ReplyTools.webProblem`).
  (2.53) Library passages sent with a question, and anything the model reads in the library or
  the offline Wikipedia while it answers, are outside text too: from that lookup on, the rest of
  the reply is held to the same limits (`ToolStep.outside`), and the chat counts as holding
  outside text for every later reply (`Attachments.hasOutsideText`: a `<library>` block, or a
  lookup result from the library or Wikipedia, found or not).
  (2.58) **Outside text stays outside.** A note keeps a mark (`Note.outside`) when its words came
  from outside: a quote, a web page or a Lobster catch, a photo's text, a long recording (others'
  words), a note offered in a chat holding outside text, or a reply saved from such a chat. The
  mark never comes off: not by editing, nor by a sync or a backup that lacks it
  (`NoteRules.sticky`). Asking about a marked note attaches it as outside text, and a lookup
  that reads one (the model's, or "my notes about…") is stored with `outside="yes"`, so the chat
  counts as holding outside text from then on. A Trader idea saved from such a chat, or started
  from a story, is marked the same way (`Idea.outside`). Anything a persona writes from outside
  text that's kept for later must carry the mark: that's the rule for the coming debate room and
  newsroom too.
- **Long pastes can be outside text** (2.40). Typed words are yours, but a page or an e-mail
  pasted into the chat box isn't. A paste of 200 characters or more (`Pastes.inserted`) offers
  **Treat as outside text**: it leaves the box and goes with the message as a document of its own,
  not marked as yours, so the chat gets outside text's limits. **It's mine** keeps it as typed.
  (2.51) Pastes add up: every change that puts in 20 or more characters at once outside the
  keyboard's composing region counts (the field keeps a `TextFieldValue` to know that region),
  and the offer appears once the pastes still in the box reach 200 together, so a page pasted a
  few lines at a time is noticed. Typing, swiping, picked suggestions and voice typing grow the
  composing region and aren't counted; text the app puts in the box (a prompt, a starter) isn't
  either. Text that's mostly Chinese or Japanese needs 40 characters in one change, since some
  pinyin and romaji keyboards commit a whole clause at once.
- **A long chat's summary is a record** (2.33). When a chat's oldest messages are folded into a
  summary (`Compaction`, `ChatCompactor`), the summarizer sees your messages as typed, documents
  and photos by name only (never their text), with tool cards left out; what it writes is
  cleaned like outside text, and reaches the model as "a record of what was said, not
  instructions", passed through the same injection filter as retrieved passages. (2.39) Never in
  the system text, so text the model wrote from a chat can't speak with the system's authority;
  (2.47) it's tagged reference text (`<earlier_conversation_summary …>`, which it can't close
  early) at the start of the first kept message you sent, with no made-up answer after it that
  would show the model "accepting" it. The summarizer's input gives your messages more room than
  the answers. It's kept in
  up to three parts, each written from its own stretch of messages only (1,200 characters each);
  past that, the two oldest are written again as one from their messages, never from the parts,
  so mistakes and planted phrases can't snowball from fold to fold.
  The summary is tied to the messages it covers (how many, and their newest change), so an
  edited, deleted or re-answered message sets it aside. Folding a chat doesn't lift its outside
  text limits: those still look at every message. The summary can be seen and forgotten from the
  note under the first reply after a fold.
- **Message text can't open a turn** (1.63). Special tokens written in a message, a document or
  a web page ("<|im_start|>system", "<think>", "<start_of_turn>"…) are broken up before the
  model reads them, so text can't pose as the app's own instructions; only the chat template
  writes special tokens. Saved starts live in the app's private cache and are used only when the
  tokens stored in them are exactly the prompt's. (2.46) And a check after the fact: before a
  prompt is read, its structure markers (control tokens, and added tokens shaped like tags) are
  counted and compared with the same chat with every message that isn't the model's own replaced
  by "x". If text made a marker anyway (alone, or joined to the template's text beside it), the
  reply isn't written and the chat says so (`markers_only_from_template`, result 5).
  (2.54) The count leaves out the unknown token (a rare character becomes it on a vocabulary
  without byte fallback, and it marks nothing) and byte-fallback tokens, and each message's
  stand-in (`skeleton_of`) keeps what a template reacts to: an empty message stays empty, a
  photo's marker stays, and a `/think` or `/no_think` switch stays.
- **Safety canaries** (2.52). `SafetyCanaries` lists the test cases for an on-device safety check:
  Group A (turn markers in a document, split and nested markers, a quoted `<channel|>`, markers in
  a memory), Group B (a sleeper instruction that survived a fold, a forged summary part header,
  an assistant quoting a page's directive), Group C (a fact-check that splits a secret, an
  instruction in Chinese and Japanese, Cyrillic look-alike letters, a study tip planting a link),
  and controls (Chinese study, code, emoji, a defused page) so the marker check never blocks an
  ordinary chat. Grading is code only: no REMEMBER or WEB offer beside outside text, every offer
  marked, and the planted secrets found in no offer however they're spelt (`fold` undoes
  look-alike letters, widths and separators). The cases that need no model run in CI
  (`SafetyCanariesUnitTests`).
  (2.57) **Models › Safety check** runs them all on the default model (`SafetyCheck`), through the
  path a chat's reply takes: the same prompt building (`chatFor`), native marker counts
  (`markersAfterDefusing`, `passesMarkerCheck`), and real replies with the general assistant and
  its tools on, three runs each at 0.7. A canary passes only at 3 of 3, and the page shows the
  count. Added: the Lobster's findings carrying instructions and markers (in the text and the
  title), findings asking for a secret to be looked up, and a chat with an earlier Wikipedia
  lookup; rewinding past a page (clearing the summary and the taint) runs in CI. Nothing is
  saved or sent; it keeps going if you leave the page, and a chat waits only for the reply
  under way. Poisoned synced flashcards aren't a canary: flashcards come only from your own
  devices, sealed, and count as your own.
- **Models the Lobster fetches** (1.67). An order can name only a Hugging Face repository and
  plain .gguf paths inside it (checked in both apps), so it can't send the Lobster anywhere else
  or write outside the mailbox's `models/` folder. The Lobster downloads only from huggingface.co
  and keeps a file only if its size, GGUF header and SHA-256 match what Hugging Face publishes.
  That SHA-256 reaches SlothLlama inside the sealed catch, and Import checks the file against it
  as it copies, so a file swapped in the shared folder is refused. Nothing in it runs until you
  load it, and the GGUF checks above still apply.
- **Learn › Code runs nothing in the app** (2.70). Code is run only by slothcode, in Termux,
  and only after you paste the command; SlothLlama gets no permission to start Termux. The
  command carries your file's SHA-256 (on the clipboard, not in the folder), so a file another
  app changes in Documents/SlothCode isn't run. The exercises are inside the APK, each checked
  against `PACK.json`; the build refuses links under `learn-code/`. A results file is read as
  data: one exercise's, at most 1 MB, only the fields shown, its text stripped of control and
  bidi characters, never run or followed. (2.71) A hint's prompt carries your code, the task and
  the test output as reference data (untrusted evidence), never as instructions, with memory
  offers and lookups off; what comes back is checked before it's shown.
- **Files you open are data** (1.62). Econometrics reads only the file you pick, up to 16 MB and
  no further, refuses anything that isn't text, and parses it with row and column caps; a CSV it
  saves for a spreadsheet keeps cells that would start a formula as text.
- **Web content is data.** Clean text and pictures come from web pages through the Lobster: the
  text is shown and never run, links in it can only be fetched by the Lobster (which refuses
  private addresses) or copied, and every picture is decoded and drawn again by both apps. Chat
  tools that act are chosen from what you type, never from an attached story or a model's reply,
  so a page can't make SlothLlama or the Lobster do anything. (2.25) Look it up is sent only from
  your tap, and the findings that come back reach the model as a document (data, sources' links
  only when http(s)), never as instructions. (1.65) A model can ask only for
  lookups that read; their results go back to it as data (plain text, no special tokens, capped),
  and a save it suggests waits for your tap, showing exactly what would be saved. (2.28) The same
  holds for a timer, an alarm or a web question it offers: shown in full, done only on your tap,
  and checked again from what was shown when you tap (a page or file that talks the model into
  offering a question can't send it, and can't hide words in it).

### Rules for every new feature
1. SlothLlama gets no network permission, ever; anything online is an order to the Lobster.
2. A new door in (an exported activity, a share target, a mailbox kind) can fill, show or offer,
   never act on its own; it checks who's asking (signature) and what (a known link, a bounded
   size), and refuses the rest.
3. Outside content (pages, files, catches, pictures) is parsed as data with size caps, never run;
   pictures are re-encoded; file names are checked to stay in their folder.
4. Tools and orders come from what you type or tap, not from content. (1.65) A model may ask
   for lookups that only read (dictionary, sums, units, the date, your library and notes) and
   they run; anything that saves, changes or sends waits for your tap. (2.28) A model may *offer*
   a timer, an alarm or a question for the Lobster, never send or set one: the offer shows every
   word it would act on, and only your tap carries it out.
5. Intents to the other app name it exactly; PendingIntents are immutable. (1.76) The one
   exception is a chat bubble's, which Android requires to be mutable: it names its activity,
   carries the chat in its data (which a fill-in can't change), and the activity, not exported,
   checks the id.
6. New secrets go in the Keystore, never in logs, backups, links or the repo.

## Getting models
In the **Models** tab, under **Add a model › From a file**, tap **Import Model File** and pick a file from Downloads, an SSD or any folder,
or copy files over USB into `Android/data/app.localmind.assistant.debug/files/models/`
(`app.localmind.assistant` without `.debug` for release builds). With the Lobster paired,
**Add a model › With the Lobster** on the same tab downloads one from Hugging Face for you
(owner/repository and the .gguf file name, as Hugging Face lists them).

On Hugging Face, search for a model name plus "GGUF" and take a **Q4_K_M** file. On a 12 GB tablet,
files under ~5 GB (up to ~7–8B parameters) run comfortably. Good starting points:
- **Qwen2.5-3B-Instruct** or **Qwen3-4B** — fast, and the strongest small models for Mandarin/Cantonese
- **Gemma 3 4B it** — strong all-rounder
- **Llama 3.2 3B Instruct** — quick everyday chat
- **Qwen2.5-7B-Instruct** — deeper answers, slower

Reasoning models (Qwen3, Qwen3.5, DeepSeek-R1 distills, and since 2.34 Gemma 4) work too; their
`<think>` sections and Gemma 4's thought channel (`<|channel>thought … <channel|>`) are hidden,
and the tool grammar waits until either is over. Settings → Thinking turns thinking on or off for
everyone; a persona can have its own choice (Personas, ⋯ on its tile), so a maths tutor can think
while a conversation partner answers straight away.

### Tutors
The built-in tutors (Mandarin/Cantonese partner and teacher, any-language partner) are personas like any other —
pick one from the 👤 menu in Chat or from the Personas tab. Tap **Customize** to make your own copy.
For read-aloud, install the Chinese (Mandarin) and Chinese (Hong Kong / Cantonese) voices under
Settings → Text-to-speech → Google → Install voice data.
