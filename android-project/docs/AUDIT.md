# Outside reviews: every finding and what became of it

Each finding from an outside review, checked against the code before anything was changed.
**Fixed** names the version. **Not a bug** says why. **Open** means it hasn't been checked or fixed yet.
New reviews are added at the top. Keep a finding's own words short, and point at the code as it is now.

How a finding is handled:
1. Read the exact lines it names, at the current commit (line numbers drift daily).
2. Confirm it in the code, or reproduce it. Re-rate its severity if needed: P0 is for silent,
   remotely triggerable or data-losing defects.
3. Fix the root cause with a test where one can be written, and note the version here.

## Antigravity, 2026-12-30 (SlothLlama 2.90.0)

### P0 as reported

| Finding | Status |
|---|---|
| `androidx.hilt:hilt-compiler` missing from KSP, so the four `@HiltWorker`s break | **Not a bug.** `app/build.gradle.kts` already has `ksp(libs.androidx.hilt.compiler)`. |
| `PdfRenderer.close()` races page renders | **Fixed 2.92.0.** Close waits on the render lock, off the main thread. Re-rated P1. |
| Text from Ask (selection) and short Share enters chats untainted and uncleaned | **Fixed 2.92.0.** It comes as a document marked not yours. Re-rated P1: you choose to share it and see it first. |
| Shared text over 10,000 characters saved to Notes loses its outside mark | **Fixed 2.92.0.** |
| LiteRT / MediaPipe prompts don't defuse control tokens | **Fixed 2.92.0.** `ChatTemplate.render` defuses known markers in every turn (`ChatTemplateDefuseUnitTests`). |
| Unit tests, shared-look and regex checks don't block signing | **Fixed 2.95.3.** 2.92.0 removed `continue-on-error` and listed `tests` in `sign.needs`, but `sign`'s `if:` begins with `always()` and checked only `build` and `screens`, so failed tests still let a release be signed. It now requires `tests` (and `lint`) to succeed. |

### P1

| Finding | Status |
|---|---|
| Native `append_to_reply` keeps raw tool output in `assistant_ss` | **Fixed 2.92.0.** Written through `defuse_special`. |
| `NewStringUTF` given 4-byte UTF-8 (a CheckJNI crash); 32-bit overflow in `processUserPromptWithImage` | **Fixed 2.95.11.** The crash: not on current Android, whose CheckJNI accepts 4-byte sequences on purpose (`check_jni.cc`) and whose `utf.cc` writes them; it marks that as a bug to fix, so text is now converted by `text_codec.h` both ways. The overflow: confirmed, though the only caller sends photos about 900 px across; counted in 64 bits. |
| `probeVulkan` / `probeGpu` outside `switchMutex`; prefill can't be aborted | **Fixed 2.95.11.** Both confirmed. The probes ran on the native thread, so never at the same moment as a token, but could fall between two; they now wait for the reply. Prefill stops through `LlamaNative.stop()`. |
| More taint leaks: `offerRuleCard`, `BooksViewModel` `own = true`, `QuickNoteViewModel.jot` | **Fixed 2.95.10.** All three confirmed. Rule cards mark their idea (and its report and week); a book's or the shelf's card is the user's own only when nothing in it came from outside, and gists keep the mark; a jot follows the same rule as a note (`NoteRules.isOutside`), so a web page's title counts. |
| EPUB read whole before the size check (a zip bomb) | **Fixed 2.92.0.** Read within `MAX_TOTAL_BYTES`, at most 10,000 entries. |
| `GgufCheck` 64-bit offset overflow | **Fixed 2.95.4.** Confirmed: an offset and a size near 2^62 each added past `Long.MAX_VALUE`, wrapped negative and passed. Now compared without the sum. Texts and skips are also measured against what's left of the file before they're read, and a size too large to work out is refused with a reason (it threw). The three new tests fail on the old code. |
| Meaning and projector models skip `GgufCheck` | **Fixed 2.95.4.** Meaning models: confirmed (only the magic was checked); now walked in full on import. Projectors: they were checked when added, not when loaded; now also when loaded, as chat models are. |
| Unbounded reads in backup restore, the mailbox and `PaperFiles` | **Fixed 2.95.6 (Lobster 1.46.6).** Confirmed. Restore reads through `readAtMost` and unpacks through `gunzipAtMost` (256 MB each; a zip bomb is tested), and won't write a backup past that. Both mailboxes stop reading at their limit whatever size the provider reports. `PaperFiles.copyIn` reads up to 200 MB. |
| Sync: `peer.seq` advances past a failed `apply` | **Fixed 2.95.9.** Confirmed, and the peer's hashes were remembered as well, so a changed item stayed old here even when sent again. `SyncRules.hold` puts back the sequence number and the failed kinds' memory; the failure is shown. `NotesStore.ensureSaved` and `InkStore.mergeSync` now report failed writes. |
| Sync: tombstone bounds and clock skew | **Fixed 2.95.9.** `accept` limits their number and key length, `localTombs` keeps the newest 50,000, and one dated over a day ahead counts from when it's first seen (not judged by a clock behind `CLOCK_FLOOR`). |
| Sync: delete-before-write in `putSync` / `putSyncIn` | **Fixed 2.95.9 (Lobster 1.46.9).** Confirmed. It recovered at the next sync; now the new file is written first. |
| Sync: `pressIn` / `inkIn` mark files as seen before opening them | **Not a bug.** The marks are written only at the end, so an error leaves the file unmarked; one that doesn't open with the pairing key never will, and is read again when it changes. (Handwriting hid a failed write; see above.) |
| Writer: editor shows an edit refused at 2 MB | **Fixed 2.95.1.** `onChange` reports refusal, and the field keeps what it had. |
| Writer: `synopsisSave` not flushed, and cancelled by another document's notes | **Fixed 2.95.1.** Notes are kept per document and written by `flush()` through `WritingStore.updateLater`. |
| Writer: UTF-8 bytes made on every key | **Fixed 2.95.1.** `DocSize.fits` counts without allocating (`DocSizeUnitTests`). |
| `PdfPage` flashes white while zooming | **Fixed 2.92.0.** |
| Write focus mode's invisible exit; folder actions behind long-press only | **Fixed 2.95.12.** The exit also took taps meant for the text under it. ⋯ is on the open row only since 2.86, on purpose; a folder could never be that row, so an open folder now counts as one. |
| Notepad: `setShape` keeps the previous tool's colour; full screen on a phone drops the marker; `ToolPicker` and `PenPalette` don't scroll; removing a preset has no undo | **Fixed 2.95.12.** `setShape` had the shapes' colour and size but not their own custom colour, width or see-through. |
| `release` without R8; `trial` signed with the production key; `apk_check.py` defaults to report mode | **Open.** R8 is checked on every build since 2.99.1 (`r8_check.py`, `shrunk_check.py`); the release takes it once the trial has held up on the tablet. The shared trial key is deliberate for now. |
| No check starts the built app on a real Android system with data, sealing and locks as a tablet in use has them | **Fixed 3.0.3.** The `start` job (`start_check.py`). It let 2.98.0 to 3.0.0 stop at every start after the first once all was sealed (fixed 3.0.1); run on 3.0.0, it finds it. Still open: updating from the last release over its data, and the trial sealed. |
| Notes stops the app without its sidebar (phone, upright tablet) once a note has a #tag or there's a smart folder: a `LazyRow` inside `slidingRow()` | **Fixed 3.0.5.** In since 2.93; the previews had no tagged notes. The walk `notesFromTemplates` now opens the list with a tag in every layout, and no other lazy row or list is nested so (checked in both apps). |
| A note left open in Notes is saved on closing even when nothing was typed, over a newer version a sync had put in the store | **Fixed 3.0.4.** `flush` only saves what's been typed, and the editor takes in what changed elsewhere. Found while building Today, which moves items between notes. |
| `ToolsPane` runs heavy maths during composition | **Fixed 2.95.12.** Solve already ran in the background (1.60); the rest does now, through `ToolAnswers`. |

### P2

| Finding | Status |
|---|---|
| `InkSurface` keeps `panBefore` through a pinch | **Fixed 2.92.0.** |
| `skeleton_of` switch order, dead `benchModel`, `vulkanReplyDone` count, `save_state` fsync | **Fixed 2.95.11.** |
| Stale `.ink.sync`, unbounded `KEY_DONE` | **Fixed 2.95.12.** |
| Design ratchet blind spots (multi-argument corners, `Color.White` / `Color.Black` outside the theme), ad-hoc breakpoints, duplicate snackbars | **Open** |
| The Desk polling while stopped | **Fixed 2.95.12.** Home, the Lobster's page and the Express did too (`WhileShown`). |
| Repository hygiene: stale root web prototype | **Fixed 2.96.** |
| Repository hygiene: uncached stroke data, no Gradle verification metadata, unused dependencies | **Open** |

## Found here, not by a review

| Finding | Status |
|---|---|
| Lint never ran (its checks crashed on the lint version) | **Fixed 2.92.2** (`android.experimental.lint.version`); its first real error **fixed 2.93.1**. |
| Lint (now a release gate) failed on a plugin download, with no retry | **Fixed 2.95.8.** Build, unit tests and lint in both apps run through `gradle-check.sh` (retries only for downloads; a lint finding or failed test counts at once). |
| The screen check failed on Maven Central's 429 for Robolectric's jars (three tries) | **Fixed 2.95.7.** Those two jars come from Google Cloud's Maven Central mirror, still checked against the pinned SHA-256; the Lobster's build too in **1.46.8** (it has its own settings). |
| A Lobster test (`LaterTests`) failing since 1.26, unseen while the Lobster's tests didn't block | **Fixed 1.46.7.** The test, not the app: it gave an outlet without its article. |
| `apply-patches.sh` missed patches whose long title is wrapped in the file | **Fixed 2.95.5.** Titles come from `git mailinfo`. Tests now use real wrapped and encoded titles. |
| Notes' sidebar waited for a wider page than a tablet held sideways gives | **Fixed 2.95.2.** The Y700's previews and screen check use its real 711 × 1138 dp since **2.95.10**. |
| One invalid byte from a model held back the rest of its reply (`is_valid_utf8` on everything held) | **Fixed 2.95.11.** `take_whole`, tested on every character and 200,000 random byte strings. |
| A C++ exception in a native call would have ended the app | **Fixed 2.95.11.** `guarded`. |
| `fallbackToDestructiveMigration()`: a version without its migration would have emptied the chats' database silently | **Fixed 2.96.** Removed; steps and tables are tested and on record. |
| Compose UI 1.9 shipped beside foundation 1.7.5 since Ink 1.1 (2.92) | **Fixed 2.96.** One BOM. |
| The date in the middle of the instructions, so the model's saved start was useless each new day and first words were slow | **Fixed 2.96.1.** Measured with Gemma 4's vocabulary: 846 tokens to read before, about 50 after. |
| Any ending of the app while a model started on the GPU (an update, a swipe) put the model on the CPU for good | **Fixed 2.96.1.** `GpuBlame`, from Android's exit record. |
| Parts of a backup that couldn't be read were left out silently, and no backup was ever read back | **Fixed 2.97.** Read back and compared; what's missing is named. |
| Copies made for sharing stayed in the cache | **Fixed 2.97.** Gone after a day. |
| Files, chats, library and settings plain in the app's private storage (Android's own encryption only) | **Fixed 2.97 (files) and 2.98 (chats, library, settings)**, when turned on. |
| Sealing alone opens with the app: anyone holding the unlocked tablet could read everything | **Fixed 2.99**, for what you lock. |
| A note being locked was in the list twice for a moment, which would have closed the app | **Fixed 2.99**, before it shipped. Found by the walk through the real app. |
| Handwriting saved just as its lock came off could have stayed locked with no lock to open it | **Fixed 2.99**, before it shipped (`Locks.release`). |
| A message could name any path as its photo (`![photo](…:..)`), and locking a chat locks its photos | **Fixed 2.99**, before it shipped. Only the app's own photo names count. |
| A search index outliving what it was made from: a deleted or newly locked note's words staying in it | **Ruled out in 3.0** for Ask my tablet: taken out as it happens, the word index merged and the space overwritten (`RecallIndex.watch`, `forgetWords`), with tests that read the file. |
| A document removed from the Library left its words in `library.db`'s word index until SQLite happened to merge it | **Fixed 3.0.** Merged as it's removed, and overwritten. |
| Android deletes a database it finds damaged: the chats would have gone without a word | **Fixed 2.98.** Set aside. |
| A flashcard written from a paper or a page would have been read back into a chat as the user's own words | **Fixed 3.1.1**, before it shipped (`cardsStep`). Such a chat holds outside text: nothing is remembered or sent to the Lobster from it. |
| Words read from a photo, added to the bubble's note, saved as the user's own | **Fixed 2.95.10.** `NoteDraft.outside`. |
| The screen check's `forkEvery = 15` counts test classes, so every set of pages shared one JVM (over 5 GB) | **Fixed 2.95.10.** `forkEvery = 1`. |
| Cut-off labels at real sizes: Notes' count, the tuner's sixth string, the Atlas's quizzes, the Library's button | **Fixed 2.95.10.** Seen in the screen check's own pictures. |

SlothLynx's findings from the same review are tracked in its own repo.
