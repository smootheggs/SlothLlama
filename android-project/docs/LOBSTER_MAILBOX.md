# The SlothLobster mailbox (version 1)

SlothLlama never goes online. The **SlothLobster** is a separate app that does: it researches,
fetches and watches things, and brings back what it finds. The two only share a **folder**: on
the same tablet, or synced between the tablet and a phone with Syncthing. This file is the
contract a Lobster app has to follow.

## The folder

```
<mailbox>/
  orders/          SlothLlama writes one file per order: <millis>-<id8>.order
  catch/           the Lobster writes one file per result: <millis>-<id8>.catch
  status.lobster   the Lobster's heartbeat, rewritten about once a minute
  models/          (1.67 / 1.15) model files the Lobster downloaded, plain .gguf, for SlothLlama to import
  STOP             while this (empty, unencrypted) file exists, the Lobster pauses
```

- **Each message is its own new file and is never edited.** Two devices syncing the folder then
  can't overwrite each other.
- **Write under a temporary name, then rename** (`x.catch.tmp` → `x.catch`). Files ending in
  `.tmp` are ignored.
- The Lobster **removes an order file when it takes the job** (that's how SlothLlama shows
  "With the Lobster"). SlothLlama removes a catch file once it has been filed or dismissed.
- Nothing else is ever written to the folder. The one exception to "sealed" is `models/`: model
  files are public, too big to seal, and checked by the SHA-256 in their sealed catch instead.

## Encryption

Every file except `STOP` is AES-256-GCM encrypted with a 32-byte key the two apps share:

```
"SLM1" (4 bytes) | nonce (12 random bytes) | ciphertext + 16-byte tag
associated data: "slothlobster-v1:" + type      type = order | catch | status
```

The **pairing code** shown on SlothLlama's Lobster page is that key in base64url without padding
(43 characters; the spaces shown are only for reading). A file that doesn't decrypt is ignored.
Because the type is authenticated, a catch can't be passed off as an order or the reverse.

## Order (SlothLlama → Lobster), JSON

```json
{ "v": 1, "id": "uuid", "kind": "research", "text": "…", "depth": "quick",
  "deliver": "library", "createdAt": 1763452800000 }
```

- `kind`: `research` (a question to look into), `papers` (1.20: free research papers, see below), `fetch` (a link to bring back for offline
  reading), `watch` (something to keep an eye on), `brief` (a regular round-up), `ask` (anything else),
  `prices` (1.4: daily prices for SlothDesk; see below)
- `depth`: `quick`, or `deep` (may run overnight)
- `deliver`: where the user wants the catch filed: `library`, `notes` or `chat` (a hint; the user decides)
  - `later` (1.6, fetch orders only): the page comes back as a catch of kind `later`, which
    SlothLlama files straight onto its Later shelf instead of showing it in the catch
- `queries` (optional, since 1.1): for `research`, up to 5 searches to run instead of the question
  itself, e.g. planned by SlothLlama. A Lobster that doesn't know the field ignores it.

**Read from the text by the Lobster (1.1):** "every Monday at 7", "daily", "every morning" or
"weekly" make a research or brief order repeat (it runs at once, then on that schedule; the
Lobster lists it under Orders → Repeating). For a watch, words after the link such as "for Berlin,
remote" become the words to watch for.

## Catch (Lobster → SlothLlama), JSON

```json
{ "v": 1, "id": "uuid", "orderId": "uuid or null", "kind": "document",
  "title": "…", "text": "markdown", "sources": [{ "title": "…", "url": "https://…" }],
  "createdAt": 1763452800000, "fileName": "paper.pdf", "fileBase64": "…" }
```

- `kind`: `document`, `note`, `message`, `alert`, `prices` (1.4) or `later` (1.6: an article saved
  for later; when the page couldn't be read, its text says why and gives the link)
- `orderId`: the order it answers; leave it out for things the Lobster sends on its own (a brief, an alert)
- `fileName` / `fileBase64`: optional, for a fetched PDF, EPUB or HTML page (keep files under 15 MB)
- `paper` (1.20): optional, with a paper's PDF from a Papers order: its catalogue card (see below)
- Research should list its **sources**; claims should rest on at least three of them.

## Prices for SlothDesk (1.4)

SlothDesk sends a `prices` order whose text names the series and the first day, e.g.
`Prices for SlothDesk: GLD SLV USDJPY DTB3 JP3M GVZ from 2008-01-01` (with `every day at 18:30`
once, to make it repeat). The Lobster answers with a catch of kind `prices`, a Markdown summary
as its text and `fileName` `slothdesk-prices.json`, whose content is:

```json
{ "format": "slothdesk-prices", "v": 1, "made_at": "2026-11-19T23:30:00Z", "made_by": "SlothLobster 1.4.0",
  "series": {
    "GLD":  { "kind": "bars", "source": "tiingo", "adjusted": true, "dates": ["2008-01-02", "…"],
              "open": [84.86, "…"], "close": [85.20, "…"] },
    "DTB3": { "kind": "rate", "freq": "daily", "source": "fred:DTB3", "dates": ["…"], "values": [0.0322, "…"] },
    "JP3M": { "kind": "rate", "freq": "monthly", "source": "fred:IR3TIB01JPM156N", "dates": ["…"], "values": ["…"] },
    "GVZ":  { "kind": "vol", "freq": "daily", "source": "cboe:GVZ", "dates": ["…"], "values": [0.18, "…"] } } }
```

- `bars`: adjusted daily open and close; `rate`: decimal (3.22% is 0.0322), dated as the source
  dates it (SlothDesk applies the publication lag); `vol`: a volatility index as a decimal.
- From SlothLlama 1.50 and SlothLobster 1.13: `bars` may carry `"high"` and `"low"` lists (kept
  only when they fit each day's open and close); a `"series"` kind holds any other series (FRED's,
  divided by 100 like a rate, with `freq` daily, weekly or monthly; SlothDesk uses each value from
  when it was published). The order can type a name: `crypto:BTCUSD` (Tiingo crypto, every day of
  the week), `fx:EURUSD` (weekdays: the Fed's noon rate on FRED for the majors before 2020, Tiingo FX
  from 2020, when its history starts) or `fred:DFII10` (any FRED series); plain names are
  as before. An order names at most 24 series. A newer repeating Prices order from the tablet
  replaces the last, so SlothDesk can add what its rules need to the daily one.
- The Colab notebook writes the same file (`export_prices`) and reads it (`load_bundle`), so the
  tablet and Colab can run on identical data.
- SlothDesk checks every row (dates, positive prices, rates and vols in range, frozen feeds,
  40% one-day jumps), takes the series in and removes the catch. It never runs anything in it.

## Covers for SlothBooks (SlothLlama 1.31, SlothLobster 1.7)

SlothBooks sends `covers` orders (the order box never offers them). The text is a head and one
line per book, tab-separated, under 4,000 characters (a big shelf goes as several orders):

```
SlothBooks covers
choices: 1
3f2a9c1e8b7d	The Count of Monte Cristo	Alexandre Dumas
```

`choices: 1` asks for one cover each (the whole shelf); `choices: 3` for up to three to choose
from (one book). The id is the start of the book's id; titles and authors are all that's searched.
The Lobster looks each book up on Open Library (search by title and author, then
covers.openlibrary.org by cover id), then Google Books, one book a second, and answers in catches
of kind `covers` with `fileName` `slothbooks-covers.json`, about 20 books each:

```json
{ "format": "slothbooks-covers", "v": 1, "mode": "set",
  "covers": [ { "id": "3f2a9c1e8b7d", "source": "Open Library", "images": ["<base64 JPEG>"] } ],
  "missing": ["9c0d…"] }
```

- Every picture is re-drawn by the Lobster (at most 300×450, JPEG) and again by SlothLlama before
  it's kept; only JPEG, PNG or WebP of a sane size are taken. Covers are kept in SlothLlama's
  private storage, not in backups, and the catch is removed.
- `set` gives a book its cover, but never over a photo you chose or a cover from the book's own
  file; `pick` keeps up to three for you to choose on the card. `missing` marks books with no cover found.
- The Lobster keeps no copy of covers on its own shelf.

## The edition (SlothLlama 1.32, SlothLobster 1.8)

The edition's settings go as an `edition` order (never offered in the order box) whose text is
the plan as JSON, under 4,000 characters, or 16,000 for SlothLobster 1.17 and later (SlothLlama
refuses to send a longer one rather than cut it short):

```json
{ "format": "slothexpress-plan", "v": 1, "on": true,
  "times": [ { "name": "Morning", "h": 7, "m": 0 } ], "weekends": true, "top": 3,
  "sections": [ { "name": "Markets", "sources": ["search: gold OR silver OR LBMA"], "count": 4 } ],
  "corners": [ { "lang": "zh", "name": "Mandarin", "sources": ["https://easymandarin.news/en", "top"], "count": 2, "topic": "" } ],
  "lift": ["gold"], "mute": [], "now": false, "sentAt": 1795158000000 }
```

- A source is an https feed or page link, `search: words` (a Google News search in the section's
  or corner's language) or `top` (Google News's top stories for the language's region). A page
  that isn't a feed is read for its links to the same site that look like articles (the biggest
  group of them, in page order): that's how Easy Mandarin News, which has no feed, is read.
- The Lobster checks the plan (times, at most 12 sections (10 before 1.17) and 8 corners of known languages, six
  sources each, counts capped, words trimmed, links through the same https check as fetches),
  keeps it, and answers with a catch of kind `edition-plan` ("Edition settings saved"), or with
  `now`, the first edition. While the plan is on, it replaces the daily brief.
- At the latest of the plan's times passed today that hasn't been made (one paper after a long
  sleep, not three), the Lobster reads the sections (muted words out, lifted ones first, feeds
  taken in turn), pulls out as top stories those two or more outlets carry, reads each corner's
  stories whole (Pinyin printed beside the characters taken out, the source's English kept line by
  line), and sends a catch of kind `edition`: a plain Markdown copy in `text`, the paper in
  `fileName` `sloth-express.json`:

```json
{ "format": "slothexpress-edition", "v": 1, "id": "…", "name": "Morning", "made": 1795158000000,
  "top": [ { "title": "…", "url": "https://…", "outlet": "BBC", "at": 0, "summary": "…",
             "meta": "", "outlets": 3, "also": ["NPR", "Reuters"], "paras": [] } ],
  "sections": [ { "name": "Tech", "stories": [ { "title": "…", "meta": "60 points · 12 comments" } ] } ],
  "corners": [ { "lang": "zh", "name": "Mandarin", "source": "Easy Mandarin News",
                 "stories": [ { "title": "香港天气转凉", "paras": [ { "t": "…", "en": "…" } ] } ] } ],
  "notes": ["Couldn't read rthk.hk: …"] }
```

- SlothLlama keeps the paper in its private storage (30 days; from 2.6, 7, 14, 30 or 90 as you
  choose), removes the catch, and checks it
  on the way in: known format, sizes capped, links only https. Nothing in it is run.
- A top story read clean carries its article in `paras`. A paragraph with `"aside": true` (1.13.3)
  is a line the page put around the article: a byline, a date, a caption, a link to another
  story. SlothLlama folds those in the reader and leaves them out of chats; it never drops them.
- A page saved for later (a `later` catch, 1.13.4) carries the same lines in its Markdown, each
  starting `%%aside%% `. The Lobster takes that mark out of the page's own words first, so only it
  can write one.

### Sections that say what they're about (SlothLlama 1.95, SlothLobster 1.17)

SlothLlama works out what a section is about (a country or region from the Atlas, words, or a
followed story) into words, and sends them with the section. The plan may then be up to 16,000
characters; only fields that differ from their defaults are sent, `format` and `v` always first.

```json
{ "name": "Venezuela", "count": 4,
  "search": ["Venezuela", "Caracas"], "news": ["es-419|VE|es-419"],
  "match": ["Venezuela", "Venezuelan", "venezolan*", "Caracas", "Maracaibo"], "atLeast": 1,
  "narrow": [], "never": ["Gran Hermano"], "lift": [], "inSummary": false, "days": 2,
  "perOutlet": 2, "neverFrom": ["Daily Rumour"], "to": "paper", "until": 0 }
```

- `search`: words for a headline search (`intitle:… OR intitle:…`, eight words a search, two
  searches at most) in each Google News edition in `news`, written `hl|gl|ceid-language` and
  checked to be plain codes; none means US English. `days` (1–7) is how far back it looks.
- Every story the section's sources bring is then judged, in this order: an outlet left out (the
  plan's `muteOutlets` or the section's `neverFrom`), a muted word, a round-up (SlothLobster 1.28:
  one of the plan's `roundups` words in the headline, or two semicolons or more), a `never` word
  (headline or summary), then `match` in the headline (or the summary too, with `inSummary`): `atLeast` of
  them, then one of `narrow` when given. Words are whole words, accents and case ignored; a word
  ending in `*` is a stem (four letters or more before it); Chinese, Japanese and Korean words
  are found inside the text. A section without `match` keeps what's left, as before.
- The same story from several outlets is told once (the version with a summary, then the newest,
  with the others in `also`); words common to the day's headlines don't make two stories one.
  `perOutlet` caps one outlet's share; `lift` (and the plan's) puts stories first.
- Each paper section then says what it did: `looked`, `wanted`, `folded`, `days`, and up to 30
  titles it `left` out with why (`{ "title", "outlet", "url", "why" }`); each story says `why` it's
  in (`"headline: gold · lifted: Fed"`).
- `to` (`paper`, `both`, `later`) is where SlothLlama puts the section's stories; `until` ends a
  followed story's section. An older Lobster ignores all of this and reads `sources` as before.
- (SlothLobster 1.19) A `later` section gives no stories to the top stories, so its best ones
  aren't pulled up to the front page and away from Later. A `both` section's stories that did go
  up are named in its paper section's `inTop` (links, or titles without one), so SlothLlama puts
  those on Later too.
- (SlothLlama 1.97) Only the device whose own Lobster made the paper puts stories on Later: a
  story read clean goes at once; one that wasn't read yet is fetched with a `fetch` order to
  `later` (four a paper at most); a page the Lobster couldn't read is left in the paper. A link
  already on Later, even archived, is never added again. Later travels to your other devices
  with devices in step, as it already does.

**Round-ups (SlothLlama 2.11, SlothLobster 1.28).** The plan's `roundups` lists the words that mark
a headline as a round-up of several stories ("week in review", "friday briefing", "revue de
presse", "新闻速览"; up to 240, each up to 60 characters, matched like section words, in the
headline only). A round-up is left out of every section (listed under it as "a round-up: …"), of
a top story's articles and candidates, and of the corners. SlothLlama sends the words only to a
Lobster of 1.28 or newer, and none when you keep round-ups; it folds them away in papers printed
before, and never gives them to the meaning model or the writer.

**Ready by the time (SlothLlama 2.12, SlothLobster 1.29).** A paper says when gathering began
(`started`, beside `made`). The Lobster keeps the last five gathering times; with the plan's
`"early": true` each timed paper, and its alarm, starts that long before its time (the middle of
the five plus two minutes, at most 30 minutes, ten before there are any; never before midnight).

**Breaking headlines (SlothLlama 2.12, SlothLobster 1.29).** The plan's `breaking` is `{ "on",
"outlets" (3–10), "withinMin" (30, 60 or 120), "everyMin" (15, 30 or 60), "about" ("any" or
"sections"), "notify", "quietFrom", "quietTo" (minutes of the day) }`. When a look is due (in the
Lobster's round), it reads Google News's top stories for English and up to two corners in German,
French, Spanish or Italian; up to three stories each, published within `withinMin` and not a
round-up, muted, from an outlet left out, in a paper already or sent before, are searched for by
their words (`when:1h`); the outlets that told the same story within the time are counted. One
with `outlets` or more goes as a catch of kind `breaking` whose file `sloth-breaking.json` is `{
"format": "slothexpress-breaking", "v": 1, "id", "at", "outlets", "withinMin", "story" }` (the
story as in a paper, with up to 12 articles, the lead and two read clean). Its notice opens
SlothLlama's Express (only when SlothLlama is signed with the same key). Only the story's words
are remembered, so it isn't sent twice. SlothLlama keeps breaking stories two days (`breaking.json`
beside the papers) and shows the newest as a banner for half a day, until dismissed.

**The ticker (SlothLlama 2.13, SlothLobster 1.30).** The plan's `ticker` is `{ "symbols" (up to 20:
US tickers such as "GLD", "fx:EURUSD", "crypto:BTCUSD"), "everyMin" (5, 10 or 15), "allDay" }`.
When a look is due (in the Lobster's round: every 30 seconds while it stays awake, else every 15
minutes), the Lobster asks Tiingo with the key it keeps, in a header: `iex/?tickers=…` for the US
tickers (`tngoLast`, `prevClose`, `high`, `low`), `tiingo/fx/top?tickers=…` for FX (the mid), and
`tiingo/crypto/prices?tickers=…&startDate=<today UTC>&resampleFreq=15min` for crypto. US tickers
and FX are looked at in US market hours (09:30 to 16:00 New York, weekdays) unless `allDay`;
crypto always. It leaves `quotes.lobster` at the mailbox's top, sealed with the pairing key
(type `quotes`) and overwritten each time: `{ "format": "slothexpress-quotes", "v": 1, "at",
"source", "quotes": [ { "symbol", "last", "ref", "refIs", "high", "low", "at", "points": [[ms,
price], …] } ], "problem" }`. `ref` is yesterday's close for a US ticker, the first price seen
that day for FX, and the day's first open (midnight UTC) for crypto; `points` are that day's looks
(120 at most). A symbol that doesn't answer keeps its last quote. With no symbols the file goes.

**Quiet (SlothLlama 1.96, SlothLobster 1.18).** A plan with `"quiet": true` is kept, but the
Lobster makes no edition at its times, sets no alarm for them and makes no daily brief: another
of your devices prints the paper. An edition asked for (`now`) is still made.

**Try it.** An `edition-try` order (never offered in the order box) carries one section to make
now: `{ "format": "slothexpress-try", "v": 1, "ref": "s-…", "section": { … }, "lift": [],
"mute": [], "muteOutlets": [], "roundups": [] }`. The Lobster reads its sources without leaving out stories already
in a paper, judges them as above without reading them clean or remembering them, and answers with
a catch of kind `edition-try` whose file `sloth-try.json` is `{ "format": "slothexpress-try", "v": 1,
"ref", "name", "made", "stories", "left", "looked", "folded", "spare", "notes" }`. SlothLlama shows
it on the section's page and keeps it only while it runs; `ref` (letters, digits and `-`) says which
section asked.

### The Express as data: packs, outlets, the top stories (SlothLlama 2.6, SlothLobster 1.25)

Sources, outlets and the rules for the top stories are settings, sent in the plan, so none of
them needs a new build. Three plan fields are new; an older Lobster ignores them:

```json
{ "top": 7, "topAtLeast": 2,
  "headlineOnly": ["Financial Times"],
  "pool": [ { "u": "https://hongkongfp.com/feed/", "s": "Hong Kong and China" } ] }
```

- `top` may be up to 8 (6 before 1.25). `topAtLeast` (2–5) is how many different outlets a top
  story needs.
- `headlineOnly` (60 at most): outlets whose stories are never read clean. They stay a headline
  and a link, with `pageOnly` saying why. SlothLlama sends it from your outlet table, which also
  keeps where an outlet is from and its language (built in for well-known outlets, and never a
  rating). What a tap opens and the outlets left out stay where they were (`tapPage`,
  `muteOutlets`).
- `pool`: feeds from your source packs, each for one section by its name. The Lobster keeps
  those whose section is in the plan and whose link passes its https check, each once a section,
  16 a section and 240 in all; a section with only pack feeds is kept. It reads them after the
  section's own links (which keep their own allowance of 8), and judges their stories by the
  section's rules like any other. Every link of the paper is now read four at a time.
- With pack feeds the plan may be up to 64,000 characters for SlothLobster 1.25. SlothLlama sends
  `pool` only once the Lobster has said it is 1.25 or newer, and keeps an older one to 16,000.
- A pack is kept on the tablet in the Express's settings (and travels with devices in step). It
  comes from feeds you add one at a time ("Your feeds"), an OPML file, Kagi News's community list
  (`kite_feeds.json`, MIT licence, credited with the pack) or a pack saved as a file:
  `{ "format": "slothexpress-pack", "v": 1, "name", "credit", "categories": [ { "name", "lang",
  "feeds": [ { "u", "n" } ] } ] }`. A file's categories are sent to your sections by you; only
  those feeds are kept (400 a pack, 12 packs). Files are read as text and JSON within bounds (4 MB);
  OPML is read by its outline tags alone, with no DTD or entities beyond XML's own.

### Every outlet's article, and searches for coverage (SlothLlama 2.7, SlothLobster 1.26)

A story told by several outlets carries each other outlet's own article in `articles`: an
`EdStory` of its own (title, link, outlet, time, summary, `paras` when read clean, `pageOnly`),
the first that outlet gave, never with a picture or `articles` of its own. A top story has up to
24, a section's story up to 8. `outlets` and `also` count and name them as before, so an older
SlothLlama reads the paper as it did.

- Each top story is searched for by up to four of its headline's words (names and the longest
  words not common in the day's headlines; none for a headline in Chinese, Japanese or Korean) in
  Google News, two days back. A result that tells the same story (the same word test as the
  sections), from an outlet the story doesn't have and that isn't left out, becomes another article.
- After the top stories and the sections are read clean, the time left reads up to three more
  articles of each top story (their own pages; Google News links open only in a browser). At most
  66 pages a paper, within the same eight minutes.
- SlothLlama keeps them within bounds (24 a story, links https only, no pictures) and finds an
  article by its key or link as it finds a story: the Reader opens its clean copy, Later saves it
  (the Lobster fetches one that came without), the hand-off opens its page. Articles aren't counted
  as the paper's stories. From the outlet table it works out a story's countries and languages
  (an outlet it doesn't know counts as an outlet only).

### The same story across languages (SlothLlama 2.8, SlothLobster 1.27)

The plan's `coverage` lists up to four Google News editions (`hl|gl|lang`, checked like a
section's). For each top story the Lobster searches each of them, two days back, for up to three
of its headline's names (capitalised words past the first, acronyms, numbers; months and days
left out; none for a headline in Chinese, Japanese or Korean), and keeps up to four results an
edition, twelve a story, from outlets the story doesn't have and that aren't left out, in `maybe`.
They aren't judged there (their words aren't the headline's) and change nothing else: SlothLlama
confirms them or leaves them out.

- SlothLlama keeps candidates as headlines and links only (12 a story). With the meaning model
  (EmbeddingGemma, fetched through a `model` order and checked by its published SHA-256, then run
  offline on the CPU), each news story and candidate gets a vector from `task: clustering | query:`
  and its headline (with the start of its summary). In paper order, a story joins the first
  group whose lead it matches; a candidate joins its own story's group. A match is a similarity of
  0.80 (0.86 strict, 0.74 loose) with a name the two headlines share, or 0.05 more without one.
- The joins are kept beside the paper (`joins` in the saved paper: the lead's key, the members'
  and confirmed candidates' keys, and why each joined) and laid over it when it's shown, so the
  paper itself never changes and a new setting joins it again. A member leaves its section and
  becomes one of the lead's articles, marked "joined by meaning 0.86 · Lagarde".
- Summaries (SlothLlama 2.9 and 2.10: what we know, where accounts differ, context, timeline,
  impact) are written, checked and kept on the tablet beside the paper (`briefs`); nothing about
  them goes through the mailbox. A whole story saved to Later is one Markdown text kept under its
  lead's link with `#story`.

**Test a feed.** A `feed-test` order (never offered in the order box) carries one link. The
Lobster reads it now, reads its first story as a paper would, keeps nothing, and answers with a
catch of kind `feed-test` whose text is `{ "format": "slothexpress-feedtest", "v": 1, "url",
"name", "kind" ("feed" or "page"), "items", "newest", "titles" (3), "outlets" (6), "clean", "why",
"problem" }`. A link it couldn't read comes back with `problem`, so SlothLlama stops waiting.

**The settings as a file.** SlothLlama can save the Express's settings as `{ "format":
"slothexpress-settings", "v": 1, "setup": { … } }` and open one again: it's kept within the same
bounds as settings from another device, and counts as not sent yet.

## Models for SlothLlama (SlothLlama 1.67, SlothLobster 1.15)

Order kind `model`, deliver `models`. The text is the repository, then the file, then an
optional vision file, separated by spaces (a `https://huggingface.co/…` link works for the first):

```
unsloth/Qwen3.5-4B-GGUF Qwen3.5-4B-Q4_K_M.gguf mmproj-F16.gguf
```

- The repository is `owner/name` (letters, digits, `.`, `_`, `-`); paths are up to three folders
  deep and end in `.gguf`, with no `.` or `..` parts and no split parts (`-00001-of-00003.gguf`).
  Both apps refuse anything else.
- **No file named**: the Lobster reads the repository's file list
  (`https://huggingface.co/api/models/{repo}/tree/main?recursive=true`) and sends a catch of kind
  `model-list` with `fileName: "model-list.json"`:
  `{ "repo": "…", "files": [{ "path": "…", "size": 2700000000, "vision": false }] }`
- **A file named**: it downloads `https://huggingface.co/{repo}/resolve/main/{path}` into
  `models/<name>.part` on unmetered networks only, in slices of ten minutes (resuming with a
  Range request), then checks the size, the `GGUF` magic and the SHA-256 from the file list
  (`lfs.oid`). A mismatch deletes the file. On success it's renamed to `models/<name>` and a catch
  of kind `model` follows with `fileName: "model.json"`:
  `{ "repo": "…", "files": [{ "name": "m.gguf", "path": "…", "size": …, "sha256": "64 hex", "role": "model" | "vision" }] }`
- SlothLlama shows these on its Models tab, not in the catch. **Import** copies each file in,
  computing its SHA-256 as it goes, and refuses it on a mismatch; then it removes the catch and
  the files. A `message` catch answering a model order (the Lobster couldn't do it) shows there
  too.
- While downloading, the status carries `fetch`: `{ "file": "m.gguf", "done": 2254857830,
  "total": 4939212390, "note": "" }`.

## Papers for SlothBooks (SlothLlama 2.2, SlothLobster 1.20)

Order kind `papers`. The text is plain words, as both apps' order boxes write them:

```
monetary policy and inflation expectations · 10 papers · since 2021 · OpenAlex and arXiv
"rough volatility" · 5 papers · arXiv
10.1257/aer.20131029 · OpenAlex
https://arxiv.org/abs/2310.01234
```

- The topic is what's left once the options are taken out: `N papers` or `top N` (1 to 20, 10 if
  not said; 1 means the best match), `since YYYY` or `YYYY-YYYY`, `newest first`, and where to look:
  `OpenAlex`, `arXiv`, or `OpenAlex and arXiv` (neither said: OpenAlex if the Lobster has a key,
  else arXiv). A phrase in double quotes is searched whole.
- A DOI, an arXiv link, `arXiv:2310.01234` or a bare arXiv number means that one paper. An arXiv
  DOI (`10.48550/arXiv.…`) is looked up on arXiv; any other DOI needs OpenAlex.
- OpenAlex is asked for free copies only (`is_oa:true`), title and abstract matching the topic,
  most cited first; it needs the user's own key, kept in the Lobster and sent only in a header.
  arXiv is asked through its API, most relevant first (newest when asked), three seconds apart.
- Only the PDF links the index gives are fetched, over HTTPS to public sites, at most 12 MB a
  paper and 150 MB an order; a file is kept only if it starts as a PDF.
- Each paper comes back as its own catch: kind `document`, the PDF in `fileName`/`fileBase64`, a
  Markdown card in `text`, its page and its PDF link in `sources`, and `paper`:

```json
{ "title": "Monetary Policy According to HANK", "authors": ["Greg Kaplan", "Benjamin Moll", "Giovanni L. Violante"],
  "year": 2018, "venue": "American Economic Review", "doi": "10.1257/aer.20160042", "arxiv": "",
  "cites": 2310, "abstract": "…", "link": "https://doi.org/10.1257/aer.20160042", "index": "OpenAlex",
  "category": "", "more": true }
```

  `more` is true when more catches follow for the same order; a topic order ends with a summary
  catch (kind `document`, or `message` when nothing new was found) listing what came, what had no
  free copy (with its abstract and link) and what was skipped. A one-paper order's only catch is
  the paper.
- SlothLlama keeps the PDF in Documents/SlothBooks/Papers and fills the paper's card from `paper`
  (title, authors, year, the abstract as its About line, citations, venue and DOI as its Notes). A
  paper already in Papers with its file isn't added again. The Lobster remembers what it has
  brought (DOIs, arXiv numbers, OpenAlex ids, titles), so a repeating order brings only new papers.

## Markets for SlothDesk (SlothLlama 2.67, SlothLobster 1.44; rates 2.69 / 1.45)

SlothDesk › Markets sends a `markets` order: `Markets for SlothDesk: yields positions rates from 2023-01-01`
once (three years of history), then `Markets for SlothDesk: yields positions rates every day at 07:10`
(a newer daily one replaces the last, as for prices). A Lobster before 1.45 ignores `rates`. The
Lobster fetches, over HTTPS only:

- `yields`: the US Treasury's daily par yield curve and par real yield curve, one CSV per year
  (home.treasury.gov), each column found by its header ("1 Mo", "10 Yr");
- `positions`: the CFTC's yearly Commitments of Traders files (cftc.gov): the disaggregated report
  for gold 088691, silver 084691, platinum 076651, palladium 075651 and copper 085692, and Traders in
  Financial Futures for EUR 099741, JPY 097741, GBP 096742, CHF 092741, CAD 090741, AUD 232741 and
  MXN 095741. Each zip (at most 12 MB) is read in memory: the first entry that is a plain `.txt` or
  `.csv` name (no folders, no `..`), streamed line by line, uncompressed at most 96 MB, at most 4
  entries looked at; nothing is written to disk. A daily order fetches positions from Saturday to
  Monday only (CFTC publishes on Fridays); a backfill always does. At most four years back.
  (1.44.1) Lines over 16 KB are passed over unread; a row whose group exceeds the open interest is
  dropped.
- `rates` (1.45): four overnight rates from FRED's CSV (fred.stlouisfed.org, no key): `SOFR`,
  `EFFR` (effective fed funds), `ESTR` (FRED `ECBESTRVOLWGTTRMDMNRT`) and `SONIA` (`IUDSOIA`), each
  day a real date and a rate within −5 to 25%; FRED's "." (no data) is left out.

The catch is kind `markets`, file `slothmacro.json`:

```json
{"format": "slothmacro", "v": 1, "made_at": "2026-12-26T13:10:00Z", "made_by": "SlothLobster 1.44.0",
 "yields": [{"date": "2026-12-24", "rates": {"1M": 4.30, "2Y": 3.80, "10Y": 4.21, "30Y": 4.55}}],
 "real":   [{"date": "2026-12-24", "rates": {"5Y": 1.55, "10Y": 1.85, "30Y": 2.20}}],
 "positions": [{"code": "088691", "date": "2026-12-22", "openInterest": 520000,
                "groups": {"Managed money": {"long": 210000, "short": 20000}}}],
 "overnight": [{"name": "SOFR", "dates": ["2026-12-23", "2026-12-24"], "values": [3.61, 3.58]}]}
```

SlothLlama checks every row (`Markets.parse`): dates must be real ISO dates, tenors from the
Treasury's list, rates within −5 to 25%, codes from the list above, groups from the two reports'
names, counts within 0 to 100 million, (2.68) no group above the open interest, (2.69) overnight
rates by the four names above, as many dates as values; anything else is dropped. Files over 8 MB
are refused. (2.69) Gold's ratios to silver and platinum aren't in this file: they come from the
Prices order's `fx:XAUUSD`, `fx:XAGUSD` and `fx:XPTUSD` (Tiingo FX, from 2020, with the Tiingo key).

## Status (Lobster → SlothLlama), JSON

```json
{ "v": 1, "state": "awake", "at": 1763452800000, "version": "1.0", "working": "Researching: …", "queue": 2 }
```

`state`: `awake`, `busy`, `paused` or `asleep`. SlothLlama treats a status older than three
minutes as asleep.

`edition` (SlothLobster 1.14, optional): one line about today's edition when it hasn't come out,
such as `"Morning edition is late: None of the edition's sources answered. Trying again at 07:45"`
or `"Morning edition didn't come out: …"`. Absent once the edition is sent. SlothLlama shows it as
plain text, on one line, at most 200 characters, and only from a status written today.

## Rules for the Lobster

1. Only take orders that decrypt with the key. Never run shell commands from an order; map
   each `kind` to a job you wrote yourself.
2. Anything risky (sending, buying, booking, trading) needs the user's approval **in the Lobster**,
   never just an order.
3. Treat web pages as data: hidden instructions in them are not orders.
4. Honour `STOP`.

## Rules for SlothLlama (as built)

- Shows the catch and files it only when the user taps Library, Notes or Chat.
- Quotes the catch as reference material in chats, like documents and library passages.
- Keeps the key out of its backups.
