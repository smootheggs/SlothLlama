# SlothLlama design kit

The rules the Home, Personas, Lobster, SlothDesk and SlothBooks pages follow. Keep new screens to them.

## Three kinds of card

- **Hero**: one per screen, for the thing that matters now (the newest catch, the strategy
  shown in full, New chat). It may have one filled button.
- **Row**: for lists. A mark or icon, one line of title, one line of detail, and ⋯ for
  everything else. A tap does the main thing (open, read, show).
- **Tile**: for grids (personas, your things). A tap is the main action; edits live in ⋯.

## Rules

- One filled button per card. Everything else is a quiet text action, ⋯, or a long press that
  also has a menu line (long presses aren't discoverable on their own).
- Status as marks, not sentences: the six questions as dots, practice dots, a coloured status dot, ✓ / ✕ rings.
  Say it in words for TalkBack (`contentDescription`), not on screen.
- Two columns from about 600 dp wide (grids), and two panes from 840 dp (`WIDE`).
- Sections are at least 32 dp apart (Home's pages: 20–48 dp, spread to the screen); a section
  label sits 14 dp above its content. When a page is taller than the screen it scrolls; gaps
  never shrink below their minimum to fit.
- Touch targets are at least 44–48 dp, even when the mark inside is small.
- (2.18) Anything that acts on a tap says so to TalkBack: a clickable carries a role (a button,
  unless it's a switch or a choice), and an icon-only control has a label.
- (2.18) Corners come from SlothShapes (4, 8, 12, 16, round); the ratchet counts any other.
  (2.19) A pill, chip or round button is SlothShapes.Round, not a radius of half its height.
- (2.19) Both apps set the same type and corners, from SharedLook: Roboto bundled in each, no
  letter spacing but on capitals labels, small print 13. Rail and tab-bar labels stay 12.
- (2.18) Line height follows the size: a Text that sets only its size gets 1.5× it (the theme's
  default is relative), so small print isn't spaced like body text. Large type sets its own.

## Navigation and chips

- (2.82) **Status bar icons**: a page with colours of its own (Atlas's White and Paper, the
  Reader's white page) sets them only where it is under the status bar, a phone held upright
  (`PageStatusBar`). Beside the rail the status bar is over the app's canvas, so they stay the app's.

- Tabs (SlothDesk's Strategies / Ideas / Calculators) are plain text with a short moss underline:
  navigation is quieter than any button.
- (2.85) **Tabs are `SlothTabs`** wherever a page has parts (SlothDesk, Music, the Reader's shelf,
  Flashcards, Notes' kinds): plain words, the moss underline. Pills and chips are for choices
  and filters within a part. A sideways row of chips is `slidingRow()` (faded where there's more).
- (2.94) **Writing on a PDF** is the notepad on the PDF's page: the same rail, row, pill and pens,
  with **Done** (primary) where the notepad has its menu, and no Paper. A page with your writing
  is marked "✎ your notes" in its top corner (accent on accent-soft, the label type).
- (2.93) **Notes' tags and smart folders** are chips over the list (a smart folder starts with
  ◎, a tag with #), or a **sidebar** (`NotesSidebar`, 200dp, the card colour) when the page is
  1,000 dp wide or more (2.95.2; it was 1,100, which a tablet on its side didn't reach), so the
  list keeps its width and the note has 400 dp at least. A note's **Linked** part sits
  at its foot under a line of counts (a tap folds it), links in the accent colour, small-caps labels.
- (2.85) **Coral marks outside text** on a chat's attachments, and anything that asks the Lobster.
- (2.87) **A page's room** (`room()`) is its width with the *window's* height, so the keyboard never
  turns two panes into one. (3.0.2) On a tablet the rail stays on every page, held either way; only full
  screen puts it away. `RailAside` is for a phone on its side with the keyboard up.
- (3.1.1) **A suggestion** is a card: what, its room in faint at the right, why in one sentence, then one moss button that does it (or shows you the cards), **Change**
  where there's something to choose, and **Not now**. What was done is a plain list with Undo: 320 dp at the right when wide, under the suggestions when narrow. On
  Today it's one line with the count in moss. An idea's question is set in serif at Display size, as words are large.
- (3.1) **Words picked on a page** are tinted blue, under your writing, with two blue handles below the line's ends. Their menu floats above them (below when
  there's no room), elevated and outlined, and waits until the finger lifts. Highlights use the pens' yellow, green, blue and red, multiplied over the page so the
  words stay black. In the list beside the page a highlight's bar is its colour and a quote's is grey. Wide, the list is 300 dp at the right; narrow, a sheet.
- (3.0.8) **How close** (`Closeness`): a short bar, 28 by 4 dp, fuller the nearer, never a number: it's a likeness, not a measurement. Read out as "very
  close", "close" or "somewhat close". What was found by words comes first and unmarked; what was found by meaning is under its own heading.
- (3.0.7) **Two versions of a text**: what's only in the one you're looking at is underlined on AccentSoft; what's only in the other is struck through in
  Danger on DangerSoft. Never by colour alone, and a line under it says which is which. Something deleted that can come back says how long it
  waits ("deleted today · 30 days left"); only deleting it for good asks first.
- (3.0.6) **A word as a chip** (`WordChip`): outlined in Control with Text; one that's only close in meaning is outlined in Border with Muted, and a
  line under the group says so (never by shade alone: TalkBack hears "close in meaning"). What a source says about a word, "(ugs.)", is Faint after it.
  A panel beside Write's page (find, then Words, then the inspector: one at a time) is 300 to 320 dp; on a narrow page it's under the editor at a
  fixed 45% of the height, so it doesn't jump, and gives way to the keyboard on a phone. A bar key that holds something open is moss while it does.
- (3.0.5) **The bar of marks** (`MarkBar`, `BarKey`) is the same in Write and Notes, over the keyboard; in Notes it takes the place of the note's
  actions while you're in its words. What finishes a word being typed is a row of chips just above it, never a menu over the text. The key that puts the
  keyboard away stays at the end, in sight, however narrow the page.
- (3.0.4) **Today's tiles** each have one shape: the name and where it's from on top, a line or two, and at the foot what a tap does, in the
  accent colour ("Open at p. 12"). The whole tile is the button; only the note's tile has parts of its own. An empty tile says so in
  quiet words and still leads somewhere. Sideways the page fills the height, the note beside a two by two; upright the note is across the top; a phone stacks them.
- (3.0.2) **A reply that says it read your things when nothing was read** has a line under it saying so, in the
  warning colour, with the way to look properly. What was looked up is shown by the app, never on the model's word.
- (2.87) **A reading page's bar** steps aside as you read on (`QuietBar`); four icons in it at most,
  the rest under the text or in a menu.
- (2.87) **Charts** are ruled at round values (`ChartAxis`), time runs in months, and a legend shows
  the line itself, dashes and all. Changes sit in a column of their own beside their values.
- (2.88) **Full screen** (`Immersive`) is for a page you make: Write's page, a handwritten
  note. It's one button (⛶), and you leave by Back or a button that stays on screen, never a
  gesture alone. Tools that must stay go on a **pill** (`FloatingPill`, in `ui/common`: elevated, outlined, round; the notepad's and the PDF reader's), at the
  top and clear of the camera cut-out, and it fades to 30% while you draw. It lasts for that
  page's visit, not as a setting. (2.90) Where you only read (a PDF), the pill fades after a
  few seconds and a tap brings it back.
- (2.87) **A page's one main action on a phone** may be a filled button at the bottom right (New
  note); then the bar doesn't have it too.
- Two chip styles only: quiet chips (outlined, soft moss when picked) for filters and choices,
  and the one filled moss button per card for the main action. A filled pill is never a tab.
- Text fields on one line have a fixed height (48 dp) and a hint smaller than typed text, so
  fields side by side line up.

## Home

(1.74, as it is in 2.82; the pages from 1.34 to 1.44, with a quiet row along the foot, are gone.)
Home is one page upright and two pages sideways (from 720 dp wide when wider than tall). Each
page's sections spread over the height, 20–48 dp apart, and scroll only if they can't fit.

- **Upright**: the date, the hello with its status line, New chat ("Ask anything") with your last
  chats (two on a phone, three beside it on a tablet), **Today**, the day's Chinese,
  **Favourites**, **Pinned**.
- **Sideways**: you on the left (the hello, chats, favourites, the day's Chinese), Today and
  Pinned on the right, a hairline between them.
- **Today fills itself** with the tiles that need you, from Learn, Know, The world and your
  tools; Pinned holds the tiles you chose. Edit shows only what can be arranged.
- **A place lights up when it needs you.** Unread news puts a moss count on The Sloth Express's
  icon and a moss outline round it; a catch does the same in coral on SlothLobster; cards due
  turn Flashcards moss; tickets to mark or ideas to review turn SlothDesk's line moss; (2.82) old
  prices turn it amber, without lighting the tile. Calm things share one quiet line under the
  hello, with a red dot when the backup failed.
- **Names**: plain on tiles, the rooms' own inside. Library opens SlothBooks (and What the llama
  reads, its last tab); News opens The Sloth Express; Markets opens SlothDesk.
- (2.83) **Your places** replaces Today and Pinned: pins in your order, lit in place; what needs
  you but isn't pinned first. On a phone: the last chat only, favourites on one sliding line
  (no notes), Your places, then the day's Chinese.
- (2.83) **The phone's bar** shows only on the places (Home, Chats, Learn, Know, the fifth); a
  page you went into has ← and the full height.
- (2.83) **The bubble's header** is its tab row: the tabs, ⤢ and ⋯ (the tab's own actions, the
  choice of tabs). A chat in it has no bar of its own.

## Colour

| Role | Where |
| --- | --- |
| Canvas, Card, Elevated | OLED black, then two steps up |
| Moss (`Accent`) | SlothLlama: the one main action, live numbers, "done" |
| Coral (`Lobster`) | Anything the Lobster brought or is doing; its Send button |
| Amber (`Warning`) | Prices, and stale data |
| Green / red (`Success` / `Danger`) | Questions answered yes / no, followed / not |

Colour means "needs you". Something healthy (a saved backup, marked tickets) is grey with at most
a small green dot; a page where everything is fine should be mostly grey. Icons stay neutral
(`Muted`) unless their colour carries meaning, and tiles don't carry chevrons: the whole tile is
the button.

A second line on a tile is for live information (2 items, Awake, Prices to 19 Nov), never a
description of what the tile is.

## Type

- Titles: the system sans, Medium, 18–22 sp. Section labels: 12 sp capitals, 1.4 sp tracking.
- Reading and the hero catch's headline: serif.
- Figures on the Desk: fixed-width digits (`fontFeatureSettings = "tnum"`) so columns line up.
- Chinese gets its own size (Settings → Chinese → Character size) and its romanization in a
  quieter colour beside or beneath it.

## Marks

The sloth on its llama for SlothLlama; coral for the Lobster. Small touches (a coffee, a lantern,
sleepy z's) are decoration: hidden from TalkBack and switchable in Settings → Home.

## The Sloth Express

- A masthead (the name, the motto in serif italics, a double rule, the dateline between rules),
  the markets strip, then the paper: top stories, the sections, the desk, the language corners.
  Wide: the news on the left, the desk and the corners on the right.
- A contents bar stays under the top bar: each part with its unread count, the part you're in
  picked, a tap to jump. Each section's head says what's unread and has "Mark read".
- Stories are separated by hairlines; a read story folds to its faint title. The bookmark sends it
  to Later through the Lobster.

## Atlas

- A map, not a street map: Equal Earth (equal-area, so areas measured on it are true), Natural
  Earth's seven map colours so neighbours never match. The sea is drawn (with the globe's edge
  and a 30° grid, 15° closer in), so countries never float on black.
- Three looks of its own, whatever the app's theme (1.35): **Night** (muted land on an ink-blue
  sea, moss for the picked country), **White** (pale land, flat and quick to read) and **Paper**
  (an old school atlas: cream land, sepia lettering, grey-green seas with two water lines along
  every coast, sepia-red for the picked country). The page's own colours follow the look.
- **Shaded relief** is a switch (on by default): Natural Earth's shaded relief, projected to
  Equal Earth, as light and shadow over the land, so mountains read in any look. It's an image
  of about 3 MB in the app, drawn only for the part in view.
- Lettering as an atlas sets it: countries in spaced serif capitals on a soft halo, oceans in
  spaced italics, seas in italics from a little closer, capitals as small rings. The picked
  country lifts (a soft glow and a firm line) and the rest dim a little; its subdivisions are
  dashed inside it. A scale bar for the middle of the view and the data's credit sit in the
  bottom corners.
- Labels thin out as you zoom out (Natural Earth's label rank decides) and never overlap; capitals
  appear from a little closer. English is always there: the card's title, the list's first column.
  The map's labels can switch to a tutor's language.
- Upright, the map takes the top half edge to edge and the card fills the rest: the picked
  country's (facts as small tiles, neighbours as pills to hop to, talk, quiz, open its page), or
  with nothing picked the world's (search, your places, the quizzes). Sideways, the card sits
  beside the map. "Open" gives the country its page:
  its own map of subdivisions, facts each with where they come from, neighbours to hop to, today's
  stories and your books set there, and the tutor of its language to talk about it with.
- Places in the edition and the Reader are quiet accent links ("Guangdong ›"). A country opens
  the Atlas on its card; a city or region (or a name more than one country has) opens on the
  place itself, pinned, with its own card: its name, what it is ("A city in California, United
  States"), a quiet "Why here" box when the name was a choice, and the way to the country's card.
- Your places (1.46) are never a bare switch. Two chips sit on the map's top corner, each with
  its mark and count ("Today's stories · 6", "Your books · 3"). Stories are round pins on the
  places themselves, books square ones at the country's label; each carries its name ("Los
  Angeles · 2", "Japan · 2 books") right of the mark, else left, else under it, else none, and
  the map's own lettering makes room for them. A tap docks a small card in the map's bottom
  corner (never over the pin): the headlines with "Read ›", and "Country card ›". With nothing
  picked, the world's card lists them: today's stories by place, your books where they're set.

## The Sloth Express (the edition)

- A paper, not a feed: the masthead's serif name over a small-capitals line (edition, day,
  stories, minutes to listen) and a double rule. Sideways, two pages: the news on the left (the
  markets strip, top stories, sections), the desk and the language corners on the right.
  Upright, one column.
- Stories are serif titles with one line of summary and faint small print (outlet, "3 outlets",
  "2 h"; Hacker News's points and comments). No links shown.
- Reading (1.45). A tap opens the clean text whenever the story has it, and marks it read: it's
  already on the tablet, so it opens at once and never waits on a browser. A story without it
  (Google News links, paywalls) says "· page" in its small print, and a tap opens its page in the
  browser's in-app tab, opened by the Lobster (SlothLlama stays offline); Back returns to the
  paper. The tab's toolbar button is Reload; its ⋮ adds Read it clean in SlothLlama and Save for
  later. The tab is full screen: a side-by-side tab would sit over the Lobster's hand-off, not the
  paper, so the paper beside it wouldn't answer touch (Android's split screen still puts them side
  by side). (1.43 and 1.44 opened the page first; pages stalled on first load in the tablet's
  browser, and turning off QUIC didn't help.)
- The clean text is the Reader's own page (text size, white page, read aloud, find, Ask, places),
  titled "Read clean", with the story's lead picture and "Open the page" / "Save for later" at the
  top and the end. Upright it has the screen; sideways it sits beside the paper, which goes to one
  column. An outlet can be set to open the page instead (the long-press menu, "A tap on … opens");
  the choice is per outlet, kept on the tablet, and starts as clean text.
- A long press opens the story's menu: Open the page, Read it clean (or "Page only:" and why),
  Save for later, Ask about it in a chat, Show it on the Atlas, Mark as read or unread, and what a
  tap on this outlet opens. Upright a sheet from the bottom; sideways a popover beside the row.
- The bookmark saves for later: at once when the clean text is here (it goes gold), otherwise the
  Lobster fetches the article.
- The markets strip is worked out on the tablet from SlothDesk's prices: last close and the move,
  muted, with ▲ ▼ rather than red and green.
- The desk is one card per desk persona (the Trader to start; any persona can be seated). Its notes
  are written in a chat from a card of the edition's headlines and prices, and kept on the edition
  with "Keep on today's desk"; they're marked model-written, not advice.
- Language corners are quiet: a badge (普 粵 日 Fr De Es It), the source, the story. Chinese has its
  reading over each word (Pinyin or Jyutping), 简 / 繁 word by word, faint underlines for words
  above your level, and a tap looks a word up. Key words come from the dictionary and the word lists,
  never a model. "Talk it over" opens the language's partner with the story.

## SlothBooks

- Shelf, Papers and Insights are text tabs, like SlothDesk's. Sideways, the list sits beside the
  picked book's card; upright, a tap opens the card.
- **Reading now** is the shelf's hero (filled); books are rows with a small spine mark (no
  covers: the app is offline) and a status mark: ○ to read, ◐ reading, ● read.
- A card goes catalogue, **You**, **Gist**, **On your shelf too**, **Recall**, with one filled
  button, Talk it through. Your words lead; anything the model wrote carries a faint mark saying
  where it came from ("general knowledge, not the text"). A novel's gist stays folded until you
  mark it Read.
- Counts on Insights are worked out in code and say so.
- The shelves row comes first: default shelves (can't be removed), a hairline, then yours and
  "+ New shelf" (dashed). A picked shelf of yours shows its ⋯ (rename, remove).
- Group by and the view switch (list, small covers, large covers) sit on one line under it;
  once books scroll under them, a hairline and a short fade mark the edge.
  Group headers stay pinned while you scroll. Stacks and copies keep a long shelf short.
- Made covers: the title in serif and the author on a dark colour by genre, so the grid never
  has holes; a real cover replaces it when there is one.

## Music

- One page under Learn with six tabs: Tuner, Metronome, Chords, Scales, Songbook, Ear. (2.82) They
  are the page's tabs (plain words, the moss underline), so pills are left for the choices inside.
  Each tab is a few cards; the big number (the note, the tempo) is serif, moss when it's right.
- The tuner's needle: ticks every 5 cents (in the faint grey, for contrast), the centre in moss; the needle's bar is amber when off
  and moss within 5 cents. The words say which way to go ("tighten a little", "push the mouthpiece
  in"), never just a number.
- Chord boxes are drawn from the shape (strings up, frets across, × and ○ above the nut, the fret
  number beside a shape up the neck), so every chord has them. Tapping one plays it.
- The songbook shows chords over their words as pairs that wrap together, so a narrow screen
  never splits a chord from its word. Section names are small moss capitals.

## Sports

- Pills for Games and Tables, then the leagues you follow, greyed. Games are rows:
  the time, "Lakers at Warriors" (the away side first for American leagues; "Arsenal v Chelsea"
  for football), the score, or the model's favourite and its chance.
- A game's page reads top down: the two sides with their records and form, what goes in
  (ratings, your factors, the expected margin), the games played out (a histogram of margins, the
  home side's wins in moss, the spread dashed), then model and market as paired bars, the model's
  in moss over the market's in grey. Football has the score grid instead, darker for likelier.
- The Lobster's coral appears only where the Lobster acts: "Ask the Lobster". Results credit
  their sources at the foot of the page.
