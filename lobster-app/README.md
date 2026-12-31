# SlothLobster 🦞

SlothLlama's sister app: **the sloth goes to sea**. SlothLlama never goes online; the Lobster is
the one that does. It takes orders from SlothLlama through a shared, encrypted mailbox folder,
goes out on the web, and brings back what it finds for SlothLlama to read offline.

## What it does (free jobs, no AI model, no account)

- **Research**: searches Wikipedia and the web (DuckDuckGo, Bing as a fallback), reads 5 to 9
  pages and brings back their text with numbered sources. SlothLlama writes the answer offline.
- **Fetch**: brings back a page as clean text, or a PDF or EPUB as a file.
- **Watch**: checks a page (or a news topic) every hour, 6 hours or day, and sends an alert when it changes.
- **Brief**: headlines from your feeds every morning, or a round-up on a topic.
- **Covers** (sent from SlothBooks): looks each book up by title and author on Open Library, then
  Google Books, and sends back small covers (re-drawn as 300×450 JPEGs), a second between books.
  Only the titles and authors are searched.
- **Listen** (1.21.1; 1.21.0 didn't build, so this is the first release with it): live radio, from Radio Browser (the free, community-kept directory RadioDroid
  and Transistor use). Search by name, or start from a language (Mandarin, Cantonese, Japanese,
  German, French, Spanish, Italian, English) or a kind (news, talk, jazz, classical). Only
  stations that stream over HTTPS are offered, and the list says how many it left out. Stars make
  favourites (a long press moves one or takes it out); a station can also be added by its link
  or playlist. It plays on with the screen off, from the notification, the lock screen and
  headphones, where ⏮ ⏭ move through your favourites. "Now on air" comes from the stream, as artist and title (tracking fields some stations add are dropped); a
  dropped stream is tried again (2 s, then longer, ten times). A sleep timer fades out; **Wake me
  with the radio** plays a favourite on the alarm volume at a set time and days, and rings a
  notification instead if the station can't play. A strip at the bottom of every tab shows
  what's playing.
- **Papers** (1.20): free research papers for SlothBooks. Give a topic, a paper's title, a DOI or
  an arXiv link, and choose where to look: **OpenAlex** (every field, the most cited first; needs
  your own free key, Settings → Papers), **arXiv** (economics, physics, maths, CS, statistics and
  quantitative finance preprints, the most relevant first; no key) or both. How many (1 to 20)
  and since when are options. Each paper's free PDF comes back as it's found, with its title,
  authors, year, citations and abstract for its card in Papers, and a summary ends the order (what
  had no free copy, with its abstract and link). Papers brought before are skipped, so a weekly
  order brings only new ones. A paper's arXiv or DOI link shared to the Lobster becomes a Papers order.
- **The edition** (1.8, set in SlothLlama): the morning paper. Sections from feeds, news
  searches or a page that lists stories (sites without a feed, such as Easy Mandarin News); the
  stories several outlets carry pulled out as top stories; muted words left out and lifted ones
  first; and a corner per language with its biggest stories read whole (Pinyin printed beside the
  characters is taken out; SlothLlama adds its own). Hacker News's "Article URL / Comments URL"
  lines become "113 points · 19 comments". While the plan is on, it replaces the daily brief.
  Since 1.11 every news story is also **read clean**: its text, as the reader boils it down, and
  its lead picture re-drawn as a small JPEG, one page at a time within eight minutes a paper.
  Google News links (they open only in a browser), paywalls and sites that don't answer are
  marked page only, with why.
  Since 1.14 it comes **on time**: an alarm wakes the tablet at the edition's time, the round
  holds it awake till the paper is sent, and an edition only counts as made once it's sent. One
  that fails is tried again (15, 15, 30, 30, then every 60 minutes) until four hours after its
  time; then a notice says why, and SlothLlama's Express shows it too.
  Since 1.17 a section can say what it's about, as SlothLlama worked it out: the Lobster searches
  headlines (`intitle:`) for a few of its words in the Google News editions it names, then judges
  every story it found against all of them, never words first, so the paper's sections stay on
  their topic. The same story from several outlets is told once, one outlet's share can be capped,
  and each section sends back what it left out and why. **Try it** (an `edition-try` order) makes
  one section now, without reading the stories or remembering them.
  Since 1.25 the plan also carries feeds from SlothLlama's **source packs**, each for a section
  by name (16 a section, 240 in all, after the section's own links), the outlets to keep as
  **headlines only**, and how many outlets a **top story** needs (up to eight top stories). Every
  link of a paper is read four at a time. **Test a feed** (a `feed-test` order) reads one link
  now and says what it is, how many stories it has, the newest, and whether its first story reads
  clean; nothing is kept.
  (1.41) **Feed health** (Settings › Feed health): every fetch of the paper's own feeds and pages
  is kept for two weeks (`FeedHealth`; searches aren't). A feed is *not answering* when half of
  six or more fetches failed; it is *set aside* when it moved (it now ends at a different site
  from where its earlier fetches ended, so a feed that always redirects isn't flagged), spiked
  (15+ stories and over three times its usual), or carried a model's chat markers. A feed set
  aside is still read but brings nothing into the paper, with a note in it; a spike comes back
  after two clean reads, a move or markers only when you let it back in (which starts its record
  again). Test now reads it at once (not when offline or paused). Feeds are added and removed in
  SlothLlama. (1.42) Which part of a host a site owns comes from the **Public Suffix List**
  (publicsuffix.org, MPL-2.0, its private section included: a blogspot.com or github.io site is
  its own), bundled as `assets/psl` at a commit and SHA-256 in `PINNED` (a unit test checks the
  file against it; `scripts/update-psl.sh <commit>` refreshes both). A feed has also *moved*
  when its stories, which used to link mostly to one site, now mostly link to one none of its
  earlier fetches did (aggregators, whose links vary, aren't judged this way). A move's button
  names the site you're accepting ("Accept the new site: …"), a marked feed's is "Clear the
  warning and resume", a spike's "Let it back in".
  Since 1.26 a story keeps **every outlet's own article** (not just their names): up to 24 for a
  top story, 8 for a section's. Each top story is **searched for by its own words** in Google News
  to find who else carried it, and with the time left after the paper is read clean, up to three
  more of its articles are read clean too (without their pictures).
  Since 1.27 each top story is also looked for in up to four other languages' Google News editions
  (chosen in SlothLlama), by its names; what comes back is sent as candidates (`maybe`), which
  SlothLlama confirms by meaning or leaves out.
  Since 1.28 **round-ups** of several stories ("The week in review: …", "Revue de presse") are
  left out everywhere, by the words SlothLlama sends, and listed under the section with why: one
  of their stories could match a section while the rest are about other things.
  Since 1.29 a paper can be **ready by its time** (started early by how long the last ones took),
  and between papers the Lobster can look for **breaking headlines**: a story many outlets carry
  within the hour goes to SlothLlama with a notice that opens the Express.
  Since 1.30 the Lobster keeps the Express's **ticker**: your symbols' prices from Tiingo (US
  tickers from IEX, FX, crypto), three requests a look at most, left in the mailbox for SlothLlama.
- **Opening a story for SlothLlama** (1.11): SlothLlama hands over a story's link and the Lobster
  opens it in Chrome's in-app view (Custom Tabs), with Save for later and Read it clean in
  SlothLlama added to the tab's menu. Each visit is in the Log, with the browser that opened it.
  Since 1.12 the tab's toolbar button is **Reload**: the Lobster keeps one connection to the
  browser (which also warms it up for a faster first load) and sends the story again through it,
  so the browser loads it in the open tab.
- **Sports** (1.9, set in SlothLlama's Sports page): results, fixtures and the day's line for the
  NBA, NFL and football leagues from ESPN's public scoreboard, and F1 from Jolpica-F1 (both free,
  no key). Fetched a day or a month at a time (the scoreboard takes no ranges), gently; nothing
  about you is sent. SlothLlama works out the tables, ratings and simulations itself.
- **World** (1.10, set in SlothLlama's World page): the crowd's prices for the markets you follow
  on Polymarket and Kalshi, read from their public market data (no key, no account; nothing is
  traded and nothing about you is sent): each market's yes price, whether it's open or settled,
  its result, and its rules as written. Prices also take **DEXJPUS**, FRED's USD/JPY rate on its
  own, which SlothLlama uses as a second source for price calls.
- **Model** (1.15, sent from SlothLlama's Models tab): downloads a .gguf model (and its vision
  file) from Hugging Face into the mailbox's `models/` folder for SlothLlama to import. On Wi-Fi
  only, ten minutes at a time so the paper and other jobs still run, and it picks up where it
  stopped. With no file named it sends back the repository's .gguf files to choose from.
- **Ask** needs a model, which is switched off for now: the Lobster says so and suggests Research.

Orders come from SlothLlama's Lobster page, or can be given in the Lobster itself (or shared to it
from any app). Everything it opens is listed in the **Log**.

New in 1.1:

- **Watch part of a page, or only chosen words**: pick a heading on the Watch tab, or list words.
- **Repeating orders**: research or briefs every day or every week, from the Lobster or by
  writing "every Monday at 7" in an order from SlothLlama.
- **Several searches per research order**: put extra searches on new lines.
- **Better briefs**: feeds in groups ("# F1"), import from a news reader's OPML file, and no
  headline is sent twice.
- **Sturdier search**: Brave and Mojeek join DuckDuckGo and Bing; Settings shows which answer.
- **Read it all here**: everything brought back opens in full in the Lobster.

New in 1.5:

- **Ask runs as Research**: there's still no model here, by design (the Lobster reads the web, so
  it has no brain to be talked into anything); a question is researched and SlothLlama answers
  from the sources, offline. An order kind this version doesn't know gets an "update the
  SlothLobster" message instead of a guess.
- **Better topic briefs**: filler such as "updates", "top news" or "etc." is left out of the
  news search, and only the last two days' stories come back.

New in 1.15:

- **Models for SlothLlama**: a Model order downloads a .gguf file from Hugging Face, checked
  against its published SHA-256, in ten-minute slices on Wi-Fi; SlothLlama's Models tab shows
  how far it's got and imports it.
  (1.41) **Newer model files**: the Lobster remembers each model it brought (repo, file,
  SHA-256, the repo's files then) and once a week reads each repo's file list again
  (`ModelUpdates`). A changed SHA-256 for your file, or a .gguf the repo didn't have, is told
  once, as a `model-update` catch that SlothLlama shows at the top of its Models page; nothing
  is downloaded until you tap Fetch it there, which sends an ordinary model order.
  (1.42) **Pinned to a commit**: an order reads the repository's latest commit on main first and
  then the file list and the files at that commit (`/tree/<commit>`, `/resolve/<commit>/…`), so
  what was checked is what's fetched. A notice carries its commit, author, date and title, and
  Fetch it orders exactly that commit (a `"revision"` in the order; only `main` or 40 hex is ever
  put in a URL). A repository whose latest commit is the one you brought isn't read further.

New in 1.45:

- **Overnight rates for SlothDesk**: a Markets order that says `rates` also brings SOFR, the
  effective fed funds rate, €STR and SONIA from FRED's CSVs (no key), each day checked as a real
  date and a rate within −5 to 25% (`Macro.OVERNIGHT`, `Macro.parseFred`).

New in 1.44.1:

- **Files kept whole**: the Lobster's saved state and kept catches are written to a `.tmp`,
  flushed to storage (fsync), then renamed into place (`core/Durable`), so a crash or power cut
  leaves the old file or the new one, never half of either.
- **CFTC rows checked harder**: lines over 16 KB are passed over as they stream by, never held
  (`Macro.boundedLines`); a row where a group's longs or shorts exceed the open interest has been
  read out of line and is dropped.

New in 1.44:

- **Markets for SlothDesk**: a `markets` order from SlothDesk › Markets fetches the Treasury's
  daily par curves (nominal and real) and the CFTC's yearly Commitments of Traders zips, and
  sends them back as a `slothmacro` file (android-project/docs/LOBSTER_MAILBOX.md). Zips are read
  in memory, one plain .txt or .csv entry, at most 96 MB uncompressed, never written to disk;
  positions are fetched Saturday to Monday unless it's a backfill. A newer daily order replaces
  the last.

New in 1.43 (groundwork, not scheduled yet):

- **Yields and positioning for SlothDesk**: `Macro` reads the US Treasury's daily par yield
  curves, nominal and real (one CSV a year from home.treasury.gov), and the CFTC's weekly
  Commitments of Traders (disaggregated for gold, silver, platinum, palladium and copper; Traders
  in Financial Futures for EUR, JPY, GBP, CHF, CAD, AUD and MXN), by contract code, not by name.
  Both are read as plain data, row-capped; a single 10-year series is already available
  through a Prices order (`fred:DGS10`, `fred:DFII10`).

New in 1.13.1:

- **FX and FRED that actually arrive**: FX pairs come from the Fed's daily noon rates on FRED
  (USDJPY, EURUSD, GBPUSD, AUDUSD, USDCHF, USDCAD, USDCNY: history to the 1970s or 1999, no key)
  when the order reaches back before 2020, where Tiingo's FX history starts; Tiingo serves the rest
  and stands in if FRED fails. FRED is asked under the Lobster's own name, and a request whose
  stream a site resets is tried once more over HTTP/1.1.

New in 1.13:

- **Prices for SlothDesk, any market**: a Prices order can now ask for crypto (`crypto:BTCUSD`,
  from Tiingo, every day of the week), any FX pair (`fx:EURUSD`), and any FRED series
  (`fred:DFII10`, no key); every bar comes with its daily high and low where the source has them.
  A new daily Prices order from the tablet replaces the old one.

New in 1.4:

- **Prices for SlothDesk**: SlothLlama's SlothDesk page sends a Prices order (once, or every day
  after the close); the Lobster fetches daily prices and sends them back as a sealed prices
  file. ETFs (GLD, SLV …) and USD/JPY come from **Tiingo** with your own free key
  (**Settings → Market data**); rates come from FRED and gold's volatility index from Cboe,
  with no key. Without a key, USD/JPY falls back to FRED's daily noon rate.

New in 1.3:

- **White or OLED black**: Settings → Look (or match the tablet). Same coral, readable in both.
  (1.22) **One look with SlothLlama**: the same greys (`ui/SharedLook.kt`, the same file in
  both apps), a page in a rounded sheet beside the rail instead of a line, the tab you're on in
  a soft coral pill, a white + for a new order (the Deck, with the cursor in the order box) and
  Settings at the rail's foot. On wide screens the Deck, Orders and Listen show two sheets side
  by side. **Compact rail** (Settings → Look) shows the icons without their names. Send, the
  main buttons and the radio's play button are white on OLED black, black on White.
  (1.32.1) Material's bodyLarge and bodySmall keep their line heights in the same unit (em): a
  text field's label blends one into the other, and mixing em with sp crashed every labelled
  field from 1.31 on (`scripts/check-shared-look.sh` checks).
  (1.31) **One type with SlothLlama**: the Lobster bundles Roboto (SIL Open Font License,
  `docs/fonts`) and sets SlothLlama's type scale and five corners, both from `SharedLook.kt`, so
  the two apps' letters, sizes and spacing match on every phone. Before, each phone drew the
  Lobster in its own font, with Material's letter spacing. Small print is 13 (it was 12); pills,
  buttons and chips are round.
- (1.47) **Toolchain**: as SlothLlama's (2.96): AGP 9.5.3, which compiles Kotlin itself, Gradle 9.9.4, Kotlin
  2.4.21, compile and target SDK 36, build-tools 36.0.0, JDK 17; Compose BOM 2025.11.01, lifecycle 2.10,
  core 1.16, `android.dependency.useConstraints=true`. Media3 1.5.1 and OkHttp 4.12 are unchanged. The
  screen check's sources are added with `kotlin.directories.add`, and each test class gets its own JVM.
- (1.46.9) **Sync files are replaced safely**: `Mailbox.write(…, replace = true)` writes the new
  snapshot whole before the old one goes, and clears a `.tmp` left by a write cut short.
- (1.46.8) **Robolectric's jars from a mirror**: `settings.gradle.kts` puts
  `maven-central.storage-download.googleapis.com/maven2` before `mavenCentral()`, for
  `org.robolectric:android-all-instrumented` only (the pinned SHA-256 is still checked).
- (1.46.7) **`LaterTests`** builds candidates as 1.26 keeps them (`others` with each outlet's
  article), so its check that the top pool keeps every outlet can pass.
- (1.46.6) **Mailbox reads stop at the limit**: `Mailbox.read` counts what it reads and gives up past
  the file limit, whatever size the folder's provider reports.
- (1.46.5) **Each thing once**: `Find.recent` (what Search shows before you type) drops orders that
  have a catch and repeats by name (FindTests); Listen's languages and styles are a sliding line
  each (`slidingRow`, Components).
- **Search everything** (1.23): the rail's search (on a phone, the Deck's) opens a sheet over the
  page that finds what the Lobster brought back, your orders, watches and stations, every word
  in any order, accents ignored; with nothing typed it shows the latest. A tap opens it where it
  lives. **The gear's menu** changes the look, the compact rail and pauses the Lobster in place.
  The Deck's order box is SlothLlama's writing box: the words on top, then paste, the kind of
  order (a chip that opens the five) and Send. Lists are quiet: no lines between rows, and the
  order shown beside the list is a filled block. Section names are plain words in grey.
  (1.23.1) The Deck's parts spread over a tall screen but stay at least 20 dp apart on a phone.
  (1.23.2) Like SlothLlama, the app keeps clear of the system bars and the keyboard but not of
  the camera's cutout at the side, so a phone on its side uses its full width.
  (1.24) Orders' form is the writing box too (`ui/WritingBox.kt`, shared with the Deck); the
  player's sleep timer is one segmented choice in a quiet card; the Log has no lines between
  entries. (1.32) Its padding and 17-point writing type are `SharedLook`'s, as in SlothLlama's
  chat box; Send waits in grey with a faint arrow, and the kind chip is a 44-point target.
- **A Deck that does more on one page**: give orders right there (research shows the searches it
  will run as you type), Today in numbers (brought back, watches, the next brief, search
  engines answering), the job in hand with Send now, and what's coming up. (1.46) The numbers are
  four across only when each gets 180 dp, else two by two; an order's line names its kind once
  (`core/OrderLine`: "Sports: nba", not "Sports · Sports: nba"; tested in OrderLineTests); the
  status dot is grey when awake, coral while diving (`StatusDot(busy)`), faint otherwise. (1.46.2)
  A coral tile (something new) has a faint coral edge.
- **Better pages for research**: every search's results are weighed together; original sources
  (public bodies, universities, journals, documentation, established news) come first, answer
  farms, paywalled document sites and index pages last, one page per site.
- **A proper settings gear**, labelled, in the rail.

New in 1.2:

- (1.46.3) **Regexes are checked for Android**: CI runs `android-project/scripts/check-regex.pl`
  over the Lobster (a bare `{` or `}` the JVM takes but Android's ICU engine refuses fails the
  build). 1.42 to 1.46.2 crashed on `Readable`'s stylesheet rule for this reason.
- (1.46.1) **The crash page**: after a crash, the next start opens on `ui/CrashFirst` (the error,
  Copy, Open the Lobster, Close) before the view model or any screen is made
  (`Diagnostics.unseen` / `markSeen`, the newest crash time kept in the `diagnostics` prefs).
- **Diagnostics**: Settings → Diagnostics shows the version, device, battery setting, recent
  problems from the Log and any crash, to copy into a bug report. Nothing is sent.
- **Updates with Obtainium**: each signed build is a GitHub release (`slothlobster-v…`).

## Setting it up

1. In SlothLlama, open the **Lobster** page, switch it on, choose a mailbox folder (for example
   `Documents/SlothMailbox`) and copy the **pairing code**.
2. In the SlothLobster: **Settings → Paste the code**, then **Mailbox folder → Choose** the same folder.
3. Leave **Stay awake** on so SlothLlama sees it as awake (a quiet notification shows while it is).
4. For the edition on time: **Settings → Diagnostics**, set **Battery use** to Unrestricted and
   allow **Alarms & reminders**. Without the second the paper still comes, a few minutes late.

On a phone, keep the same folder in sync with the tablet using Syncthing.

### Devices in step (1.16)

SlothLlama 1.89 keeps your notes the same on every device; the Lobster carries the sealed files.
In the Lobster: **Settings → Devices in step**, then one of:

- **Carry through Google Drive**: a hidden folder in your Drive that only the Lobster can see
  (Google's `drive.appdata` scope: nothing else in your Drive). Google requires a one-time setup,
  since the Lobster isn't on the Play Store:
  1. In the Google Cloud console, make a project, turn on the **Google Drive API**, and on the
     **OAuth consent screen** choose External, keep it in Testing, and add your Google account
     as a test user.
  2. Under **Clients**, create an **Android** client with the package name and SHA-1 the section
     shows (tap to copy). Release builds share one key, so one client serves all your devices.
  3. Back in the Lobster, switch Drive on and choose your account.
- **Carry through a folder**: for a device without Google's services, a folder that another app
  (Syncthing, say) keeps the same on your devices.

If the mailbox folder itself is already shared between your devices with Syncthing, SlothLlama
1.89.1 finds the other devices' files there with no carrying at all.

(1.18) With one Sloth Express on every device (SlothLlama 1.96), the device that prints the paper
also leaves its papers, sealed, as `<device>.press.sync`; the Lobster carries that file like the
others, and only when it changed (files are listed by time and size, and read only then).
(1.34) Handwritten notes' pages come the same way, as `<device>.ink.sync` (SlothLlama 2.35). The
other devices' Lobsters are sent their plans "quiet": they keep them, make no paper at its times
and no daily brief, set no alarm, and still make one when SlothLlama asks (Make one here).

(1.19) A section whose stories go to Later only (SlothLlama 1.97) no longer gives stories to the
top stories, so its best ones stay its own; a section going to the paper and Later names the
stories that went up to the top (`inTop`), so they reach Later too.

## Safety

- Every mailbox file is sealed with AES-256-GCM using the pairing key, which is kept wrapped by
  the Android Keystore. The format is in `android-project/docs/LOBSTER_MAILBOX.md`.
- HTTPS only. It refuses addresses on your own network (router, other apps on the device).
- Pages are read as text only. Nothing in a page or an order is ever run as a command.
- (1.38) Text a page hides from its readers (`hidden`, `aria-hidden`, or an inline style of
  display none, visibility hidden, opacity 0 or no font size) never reaches a clean copy, so
  words meant only for a model don't travel. A request follows at most five redirects, each
  checked for a public address. Searches built from headlines take plain words only (no dots,
  no operators, no exclusions, nothing over 24 characters), and only ever go to Google News.
  (1.42) Also text hidden by the page's own stylesheet: a class that a `<style>` rule hides
  (`display: none`, `font-size: 0`, clipped to nothing…; plain class selectors only, read as
  text and never applied) and the usual screen-reader classes (`sr-only`, `visually-hidden`…).
  HTML comments never reach a clean copy (only text nodes are read).
- The radio (1.21) plays only HTTPS streams, through the same connection as everything else
  (public addresses only, redirects stay on HTTPS), with Media3's own players. Its service isn't
  exported; the notification, lock screen and headphones may only press its buttons, and it
  only ever plays stations you picked in the Lobster (a request from outside can't name an
  address). Station logos aren't fetched. Radio Browser learns which station you play unless you
  switch that off (Settings → Listen).
- Covers are decoded and re-drawn as plain JPEGs before they're sent on; anything that isn't a
  picture of a sane size is dropped. So are the papers' lead pictures (and SlothLlama draws them
  again before keeping them).
- Opening a story for SlothLlama: only an app signed with your key can ask (a signature-level
  permission, `app.slothlobster.permission.HAND_OFF`), and only for a link the Lobster itself
  brought in a paper or brief. The tab's buttons go back only to SlothLlama by its exact name,
  which in turn takes them only from an app holding the same permission. The Dev builds pair with
  each other, and since they're signed with the public debug key, so could anyone's: install the
  release builds. Since 1.12.1 the Lobster also checks that the installed SlothLlama is signed with
  its own key before adding the tab's buttons that go back to it (and SlothLlama does the same
  before handing the Lobster anything), so a look-alike under either app's name gets nothing.
- An edition plan is plain data: feed and page links (HTTPS, public sites only), news searches and
  numbers, checked and capped before it's kept. A listing page is read for its links to the same
  site; nothing on it is run. (1.17) A section's words are only matched, never run: each is checked
  to be letters, digits and a few marks (a stem's `*` at the end), at most 40 characters, and a
  Google News edition must be plain language and country codes before it goes into a link.
  (1.25) Pack feeds go through the same https and public-host check as every source, are kept
  only for sections the plan has, and are capped per section and in all; a feed test reads one
  such link and sends back only its name, counts and a few titles.
- The edition's alarm (1.14) reaches only the Lobster's own receiver, which no other app can call
  (not exported), through an immutable intent that carries nothing: the plan is read from the
  Lobster's own storage. The exact alarm is Android's "Alarms & reminders" switch, yours to turn
  on or off; the Lobster never asks for the always-on kind (`USE_EXACT_ALARM`), and CI refuses it.
- Models (1.15): only from huggingface.co, only a repository and plain .gguf paths in it (no
  `..`, no other site, no split parts), on an unmetered network, up to 40 GB. A file is kept only
  if its size, its GGUF header and its SHA-256 match what Hugging Face's file list publishes;
  otherwise it's deleted. Model files sit plain in `models/` (they're public files); the sealed
  catch carries their SHA-256, so SlothLlama can tell if one was swapped.
- Devices in step (1.16): the Lobster moves SlothLlama's snapshots without being able to read
  them; they're sealed by SlothLlama with a key that never reaches the Lobster. It moves only
  files named like a snapshot (16 hex characters and `.sync`), at most 16 MB each, between the
  mailbox's `sync/` folder and your route. Drive is reached only at www.googleapis.com, with
  the `drive.appdata` scope (the app's own hidden folder; it can't see the rest of your Drive),
  and Google's sign-in on the device holds the account: the Lobster keeps no password or token.
- No backups of its data, no tracking, no account. CI checks it asks for no other permissions.
- Orders older than 14 days, or taken before, are ignored, so old order files can't be replayed.
- The pairing code is wiped from the clipboard once it's pasted (SlothLlama marks it sensitive).
- The Tiingo key is sealed by its own Android Keystore key, sent only to api.tiingo.com in a
  header (never in a link, so never in the Log), and wiped from the clipboard once saved. The
  OpenAlex key (1.20) is kept the same way and sent only to api.openalex.org; a key being typed
  stays in memory, out of the state Android saves for the app.
- Papers (1.20) downloads only the PDF links OpenAlex or arXiv give, over HTTPS to public sites,
  at most 12 MB a paper and 150 MB an order, and keeps a file only if it really starts as a PDF.
  Nothing it downloads is opened or run here. arXiv is asked as the Lobster, three seconds apart.
- Builds only read the repo, and every third-party build step is pinned to an exact commit.
- Install the **release** build (signed with your own key from GitHub Secrets). The "Dev" build
  is signed with the public debug key in this repo, so anyone could make an APK that installs
  over it as an update and reads its data.

## Building

GitHub Actions builds it (`.github/workflows/lobster.yml`) whenever `lobster-app/` changes, signed
with the same key as SlothLlama. It is a separate Gradle build, so SlothLlama's APK never contains
any of its network code. The mark is `art/sloth-lobster.svg`. (1.45.1) It packs 64-bit ARM code only
(`abiFilters`), like SlothLlama, so the strict APK check sees one copy of its one native library.

(1.33) **The screen check** (`app/src/screens/java/.../ScreenCheck.kt`, the `screens` job) starts
the real Lobster on the JVM (Robolectric, its two Android jars checked against pinned SHA-256s) with no data, opens each tab, Settings and Search
everything, sideways and upright, and types into a labelled field in both themes. A crash fails
the job and the release waits for it (the APK artifact is still built); the pages are kept as
pictures in the lobster-screen-check artifact. Pages open through a debug-only intent
(`MainActivity.ACTION_SCREEN_CHECK`, behind `BuildConfig.DEBUG`). `LobsterApp` is a WorkManager
`Configuration.Provider`, so WorkManager starts on demand where Android's start-up provider
hasn't run (Robolectric doesn't run it). To release anyway, run the
workflow by hand with "Release even if the screen check fails" ticked. It runs through
`.github/scripts/gradle-check.sh` (a refused download is tried again and reported as such, never
as a crash) and keeps its own Gradle cache. Lint (the `lint` job, which doesn't hold a release)
prints every error in its log and summary (1.43.1); WorkManager starts on demand from `LobsterApp`
(the manifest removes androidx.startup's WorkManagerInitializer); SCHEDULE_EXACT_ALARM carries `tools:ignore="ProtectedPermissions"`,
as lint misses that the user can grant it (an app-op). Locally:
`gradle :app:testDebugUnitTest -PscreenCheck --tests 'app.slothlobster.ScreenCheck*'`.
