package app.slothlobster.jobs

import android.os.PowerManager
import app.slothlobster.BuildConfig
import app.slothlobster.core.Delivered
import app.slothlobster.core.From
import app.slothlobster.core.Job
import app.slothlobster.core.JobState
import app.slothlobster.core.EngineHealth
import app.slothlobster.core.Repeat
import app.slothlobster.core.Lobster
import app.slothlobster.core.SourceState
import app.slothlobster.core.Store
import app.slothlobster.core.Watch
import app.slothlobster.mailbox.LobsterCatch
import app.slothlobster.mailbox.LobsterSource
import app.slothlobster.mailbox.LobsterStatus
import app.slothlobster.mailbox.FetchProgress
import app.slothlobster.mailbox.OrderKind
import app.slothlobster.mailbox.PaperInfo
import app.slothlobster.run.EditionAlarm
import app.slothlobster.run.LobsterService
import app.slothlobster.run.Notifier
import app.slothlobster.web.FeedItem
import app.slothlobster.web.Feeds
import app.slothlobster.web.Hit
import app.slothlobster.web.Readable
import app.slothlobster.web.Search
import app.slothlobster.web.Web
import app.slothlobster.web.WebException
import app.slothlobster.web.WikiArticle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/** A job was cancelled, or the Lobster was paused (then it goes back in the queue). */
private class Stopped(val requeue: Boolean, val keepSources: Boolean = false) : Exception()

/** What a job brings back. */
private class Outcome(val catch: LobsterCatch, val preview: String, val subtitle: String)

/** Where a page saved for later goes, and the catch kind SlothLlama shelves under Later. */
private const val LATER = "later"

/**
 * The Lobster's work: take orders from the mailbox, run them one at a time, check watched pages,
 * make the daily brief and keep the heartbeat going. Every job is one SlothLlama could name;
 * nothing in an order or on a page is ever run as a command.
 */
class Engine(private val lobster: Lobster) {

    private val store: Store get() = lobster.store
    private val mailbox get() = lobster.mailbox

    private val passLock = Mutex()
    private val statusLock = Mutex()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    @Volatile private var briefRequested = false
    @Volatile private var workingId: String? = null
    /** (1.15) A model being downloaded, for the heartbeat. */
    @Volatile private var fetching: FetchProgress? = null
    /** Jobs that put themselves back this round (a model download's turn), left for the next one. */
    private val resting = java.util.Collections.synchronizedSet(HashSet<String>())
    /** (1.20) When arXiv was last asked, for its 3-second gap. */
    @Volatile private var lastArxivAt = 0L

    /** Something new to do: wakes the awake service, or runs a pass now if it isn't running. */
    fun poke() {
        wake.trySend(Unit)
        if (!LobsterService.running) lobster.scope.launch { pass() }
    }

    fun requestBrief() {
        briefRequested = true
        poke()
    }

    /** For the awake service: waits until poked, or [ms] at most. */
    suspend fun nap(ms: Long) {
        withTimeoutOrNull(ms) { wake.receive() }
    }

    /**
     * One round of work. If a round is already going, this one is skipped (it'll see the news),
     * unless [wait]: then it waits for that round and runs its own after it.
     *
     * (1.14) The tablet is held awake for the round (a partial wake lock, released at the end and
     * after [WAKE_MS] at most): asleep, the awake service's timers stop, so without it a round
     * started by the 15-minute check or the edition's alarm could stall halfway.
     */
    suspend fun pass(wait: Boolean = false) {
        if (wait) passLock.lock() else if (!passLock.tryLock()) return
        val awake = holdAwake()
        try {
            takeOrders()
            lobster.refreshLive()
            heartbeat()
            if (lobster.isPaused()) return
            val offline = lobster.offlineReason()
            lobster.setLive { it.copy(waitingFor = offline) }
            if (offline != null) return
            // (1.16) SlothLlama's devices in step: sealed files out and in, before the jobs.
            runCatching { lobster.carrier.carry() }.onFailure { e ->
                if (e is kotlinx.coroutines.CancellationException) throw e
                store.log("problem", "Couldn't carry devices in step", e.message.orEmpty())
            }
            checkRepeats()
            // (1.30) The ticker's prices first: a few requests, before any long job.
            maybeQuotes()
            resting.clear()
            while (!lobster.isPaused()) {
                val next = store.value.jobs.filter { it.state == JobState.QUEUED && it.id !in resting }.minByOrNull { it.createdAt } ?: break
                work(next)
                takeOrders()
            }
            if (!lobster.isPaused()) checkWatches()
            // With an edition plan from SlothLlama, the paper takes the brief's place.
            if (!lobster.isPaused() && !maybeEdition()) maybeBrief()
            // (1.29) Between papers, a look for breaking headlines when one is due.
            if (!lobster.isPaused()) maybeBreaking()
            // (1.40) Once a week, whether the models it brought have newer files.
            if (!lobster.isPaused()) maybeModelUpdates()
        } finally {
            lobster.setLive { it.copy(lastPass = System.currentTimeMillis(), workingId = null) }
            runCatching { lobster.refreshLive() }
            heartbeat()
            // The next edition's alarm, for a plan just sent, a retry just set, or a day just turned.
            runCatching { EditionAlarm.arm(lobster.context) }
            runCatching { awake?.let { if (it.isHeld) it.release() } }
            passLock.unlock()
        }
    }

    /**
     * A round that holds the tablet awake and runs in the Lobster's own scope, for the 15-minute
     * check and the edition's alarm: waits for a round already going, then runs one. Cancelling
     * the caller (Android stopping a job) doesn't cut the round short.
     */
    suspend fun passAwake() {
        lobster.scope.launch { pass(wait = true) }.join()
    }

    private fun holdAwake(): PowerManager.WakeLock? = runCatching {
        lobster.context.getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SlothLobster:pass")
            ?.apply { setReferenceCounted(false); acquire(WAKE_MS) }
    }.getOrNull()

    // --- mailbox ---

    private fun takeOrders() {
        if (!mailbox.isReady()) return
        val orders = runCatching { mailbox.takeOrders() }.getOrElse {
            store.log("problem", "Couldn't read the mailbox", it.message.orEmpty())
            return
        }
        lobster.setLive { it.copy(lastSync = System.currentTimeMillis()) }
        val known = store.value.jobs.mapNotNull { it.orderId }.toSet() + store.value.seenOrders
        val now = System.currentTimeMillis()
        for (order in orders) {
            if (order.id in known) continue
            store.update { it.copy(seenOrders = it.seenOrders + order.id) }
            // A kind this version doesn't know (sent by a newer SlothLlama): say so instead of guessing.
            if (OrderKind.entries.none { it.id == order.kind }) {
                val note = LobsterCatch(
                    id = UUID.randomUUID().toString(),
                    orderId = order.id,
                    kind = "message",
                    title = "Update the SlothLobster",
                    text = "This SlothLobster (${BuildConfig.VERSION_NAME}) doesn't know \"${order.kind.take(20)}\" orders yet. " +
                        "Update it (Obtainium), then send the order again.\n\nYour order: ${order.text.take(300)}",
                    createdAt = System.currentTimeMillis()
                )
                deliver(note, null, "Needs an update")
                store.log("problem", "An order kind this version doesn't know", order.kind.take(20))
                continue
            }
            // Only fresh orders: an old order file put back in the folder is ignored.
            if (order.createdAt < now - MAX_ORDER_AGE_MS || order.createdAt > now + Store.DAY_MS) {
                store.log("problem", "Ignored an out-of-date order", "${OrderKind.of(order.kind).label}: ${order.text.take(80)}")
                continue
            }
            // "every Monday at 7 …" makes it a repeating order: it runs now, then on schedule.
            // Watches repeat by themselves, and a covers order is a list of books ("every day" may be a title).
            val rule = if (OrderKind.of(order.kind) in setOf(OrderKind.WATCH, OrderKind.COVERS, OrderKind.EDITION, OrderKind.EDITION_TRY, OrderKind.MODEL, OrderKind.FEED_TEST)) null else Repeats.parse(order.text)
            // (1.17) An edition's settings or a section to try are JSON and must arrive whole: they may be longer.
            val limit = if (OrderKind.of(order.kind) in setOf(OrderKind.EDITION, OrderKind.EDITION_TRY)) Editions.MAX_PLAN_CHARS else 4_000
            val text = (if (rule != null) Repeats.strip(order.text) else order.text).take(limit)
            val repeatId = rule?.let { UUID.randomUUID().toString() }
            val job = Job(
                id = UUID.randomUUID().toString(),
                orderId = order.id,
                from = From.TABLET,
                kind = order.kind,
                text = text,
                deep = order.depth == "deep",
                deliver = order.deliver,
                createdAt = System.currentTimeMillis(),
                queries = order.queries.map { it.take(200) }.take(Plans.MAX_SEARCHES),
                repeatId = repeatId
            )
            store.update { s ->
                // (1.13) One daily prices order from the tablet: a newer one replaces the last,
                // so SlothDesk can add what its rules need without two runs a day.
                // (1.44) The same for SlothDesk's Markets order.
                val kept = if (rule != null && (OrderKind.of(order.kind) == OrderKind.PRICES || OrderKind.of(order.kind) == OrderKind.MARKETS))
                    s.repeats.filterNot { it.kind == order.kind && it.from == From.TABLET } else s.repeats
                val repeats = if (rule == null || repeatId == null) kept else kept + Repeat(
                    id = repeatId, kind = order.kind, text = text, deep = job.deep, from = From.TABLET,
                    everyDays = rule.everyDays, weekday = rule.weekday, hour = rule.hour, minute = rule.minute,
                    createdAt = now, lastRunDay = Repeats.dayKey(Calendar.getInstance())
                )
                s.copy(jobs = listOf(job) + s.jobs, repeats = repeats)
            }
            store.log("mailbox", "Took an order from SlothLlama", "${OrderKind.of(order.kind).label}: ${text.take(80)}")
            if (rule != null) store.log("order", "Set to repeat", "${OrderKind.of(order.kind).label} · ${rule.describe()}")
        }
    }

    /** Queues each repeating order that's due (once a day at most). */
    private fun checkRepeats() {
        val now = Calendar.getInstance()
        val day = Repeats.dayKey(now)
        for (r in store.value.repeats) {
            if (!r.enabled || !Repeats.due(r.everyDays, r.weekday, r.hour, r.minute, r.lastRunDay, now)) continue
            val job = Job(
                id = UUID.randomUUID().toString(),
                from = r.from,
                kind = r.kind,
                text = r.text,
                deep = r.deep,
                createdAt = System.currentTimeMillis(),
                repeatId = r.id
            )
            store.update { s -> s.copy(jobs = listOf(job) + s.jobs) }
            store.updateRepeat(r.id) { it.copy(lastRunDay = day) }
            store.log("order", "Repeating order is due", "${OrderKind.of(r.kind).label}: ${r.text.take(80)}")
        }
    }

    /** Writes the heartbeat SlothLlama reads (awake, busy or paused, and the job in hand). */
    suspend fun heartbeat(state: String? = null) = statusLock.withLock {
        runCatching {
            if (!mailbox.isReady()) return@runCatching
            val s = store.value
            val working = workingId?.let { id -> s.jobs.find { it.id == id } }
            val status = LobsterStatus(
                state = state ?: when {
                    lobster.isPaused() -> "paused"
                    working != null -> "busy"
                    else -> "awake"
                },
                at = System.currentTimeMillis(),
                version = BuildConfig.VERSION_NAME,
                working = working?.let { "${verb(it.kind)}: ${it.text.take(60)}" },
                queue = s.jobs.count { it.state == JobState.QUEUED },
                edition = EditionClock.statusLine(s.settings.editionMiss, Calendar.getInstance(), ::clock),
                fetch = fetching
            )
            mailbox.writeStatus(status)
            lobster.setLive { it.copy(lastSync = status.at) }
        }
    }

    // --- jobs ---

    private suspend fun work(job: Job) {
        workingId = job.id
        lobster.setLive { it.copy(workingId = job.id) }
        store.updateJob(job.id) { it.copy(state = JobState.WORKING, startedAt = System.currentTimeMillis(), sendNow = false) }
        heartbeat()
        try {
            val outcome = when (OrderKind.of(job.kind)) {
                OrderKind.RESEARCH -> research(job)
                OrderKind.FETCH -> fetch(job)
                OrderKind.WATCH -> watchOrder(job)
                OrderKind.BRIEF -> briefOrder(job)
                // No model here: a question is researched, and SlothLlama answers from what comes back.
                OrderKind.ASK -> research(job)
                OrderKind.PRICES -> prices(job)
                OrderKind.COVERS -> covers(job)
                OrderKind.EDITION -> editionOrder(job)
                OrderKind.EDITION_TRY -> tryOrder(job)
                OrderKind.FEED_TEST -> feedTest(job)
                OrderKind.SPORTS -> sports(job)
                OrderKind.WORLD -> worldOrder(job)
                OrderKind.MARKETS -> marketsOrder(job)
                OrderKind.MODEL -> modelOrder(job)
                OrderKind.PAPERS -> papers(job)
            }
            checkpoint(job.id)
            val catch = forLater(job, outcome.catch)
            val sent = deliver(catch, job.id, outcome.subtitle)
            store.updateJob(job.id) {
                it.copy(
                    state = JobState.DONE,
                    finishedAt = System.currentTimeMillis(),
                    resultTitle = outcome.catch.title,
                    resultPreview = outcome.preview.take(4_000),
                    note = if (sent) null else "Kept here: there's no mailbox to send it to yet"
                )
            }
            // Saving for later is meant to be quiet: no notification for each article.
            // Saving the edition's settings is quiet too.
            if (catch.kind != LATER && catch.kind != EDITION_PLAN_KIND && catch.kind != EDITION_TRY_KIND && catch.kind != FEED_TEST_KIND) notify(outcome.catch.title, outcome.subtitle)
        } catch (e: Stopped) {
            if (e.requeue) {
                store.updateJob(job.id) { it.copy(state = JobState.QUEUED, sources = if (e.keepSources) it.sources else emptyList()) }
                resting += job.id
            }
        } catch (e: CancellationException) {
            store.updateJob(job.id) { it.copy(state = JobState.QUEUED, sources = emptyList()) }
            throw e
        } catch (e: Exception) {
            val why = friendly(e)
            store.updateJob(job.id) { it.copy(state = JobState.STOPPED, note = why, finishedAt = System.currentTimeMillis()) }
            store.log("problem", "Couldn't finish: ${verb(job.kind)}", why)
            if (job.deliver == LATER) saveUnreadable(job, why)
            else if (job.from == From.TABLET) tellSlothLlama(job, "The Lobster couldn't do this", why)
        } finally {
            workingId = null
            lobster.setLive { it.copy(workingId = null) }
        }
    }

    /** Throws if the job was cancelled, or the Lobster paused (then the job waits for later). */
    private fun checkpoint(jobId: String) {
        val job = store.value.jobs.find { it.id == jobId }
        if (job == null || job.state == JobState.STOPPED) throw Stopped(requeue = false)
        if (lobster.isPaused()) throw Stopped(requeue = true)
    }

    private fun setSources(jobId: String, sources: List<SourceState>) {
        store.updateJob(jobId) { it.copy(sources = sources) }
    }

    private fun markSource(jobId: String, url: String, state: String) {
        store.updateJob(jobId) { j -> j.copy(sources = j.sources.map { if (it.url == url) it.copy(state = state) else it }) }
    }

    private suspend fun research(job: Job): Outcome {
        val (question, searches) = Plans.searches(job.text, job.queries)
        if (question.isBlank()) throw WebException("The order has no question")
        val read = ArrayList<Pair<SourceState, String>>()

        store.log("search", "Searched Wikipedia", question)
        val wiki = runCatching { Search.wikipedia(question, if (job.deep) 2 else 1) }.getOrElse {
            store.log("problem", "Wikipedia didn't answer", friendly(it))
            emptyList<WikiArticle>()
        }
        wiki.forEach { a ->
            store.log("wiki", "Read Wikipedia", a.title)
            read += SourceState(a.title, a.url, "Wikipedia", "done") to a.text
        }
        setSources(job.id, read.map { it.first })
        checkpoint(job.id)

        // Every search's results go into one pool, and the best pages across them are read
        // (see Picks): one per site, original sources first, answer farms and index pages last.
        val total = if (job.deep) 7 else 4
        val per = Plans.perSearch(total, searches.size)
        val pool = ArrayList<Picks.Candidate>()
        searches.forEachIndexed { i, q ->
            checkpoint(job.id)
            val (engine, found) = runCatching { Search.web(q, per + 4, engineOrder(), ::recordEngine) }.getOrElse {
                store.log("problem", "Web search didn't answer", friendly(it))
                "" to emptyList<Hit>()
            }
            if (engine.isNotEmpty()) store.log("search", "Searched $engine", q)
            found.forEachIndexed { position, hit -> pool += Picks.Candidate(hit, i, position) }
        }
        // Wikipedia was already read above, so its pages don't take a place here.
        val hits = Picks.rank(if (wiki.isEmpty()) pool else pool.filterNot { Picks.site(it.hit.url).endsWith("wikipedia.org") }, question, total)
        setSources(job.id, read.map { it.first } + hits.map { SourceState(it.title, it.url, Web.site(it.url)) })

        for (hit in hits) {
            checkpoint(job.id)
            if (store.value.jobs.find { it.id == job.id }?.sendNow == true) break
            markSource(job.id, hit.url, "reading")
            heartbeat()
            try {
                val page = Web.get(hit.url)
                val text = when {
                    page.isHtml -> Readable.extract(page.text, page.url).text
                    page.mime.startsWith("text/") -> page.text
                    else -> throw WebException("not a web page (${page.mime})")
                }.take(PER_SOURCE)
                if (text.length < 200) throw WebException("almost nothing readable on the page")
                store.log("page", "Opened page", page.url)
                markSource(job.id, hit.url, "done")
                read += SourceState(hit.title, page.url, Web.site(page.url), "done") to text
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                markSource(job.id, hit.url, "failed")
                store.log("problem", "Couldn't read a page", "${Web.site(hit.url)}: ${friendly(e)}")
            }
        }
        if (read.isEmpty()) throw WebException("Found nothing readable for this question")

        val text = buildString {
            append("# ").append(question).append("\n\n")
            if (searches.size > 1 || searches.firstOrNull() != question) {
                append("Searches: ").append(searches.joinToString(" · ")).append("\n\n")
            }
            append("_Gathered by the SlothLobster on ").append(today()).append(" from ").append(read.size)
            append(if (read.size == 1) " source" else " sources")
            append(". Not summarised yet: ask SlothLlama to read it and answer, citing the sources by number._\n\n")
            read.forEachIndexed { i, (source, body) ->
                append("## [").append(i + 1).append("] ").append(source.title).append("\n\n")
                append("Source: ").append(source.url).append("\n\n")
                append(body.trim()).append("\n\n")
            }
        }
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = "document",
            title = "Research · " + question.take(80),
            text = text,
            sources = read.map { LobsterSource(it.first.title, it.first.url) },
            createdAt = System.currentTimeMillis()
        )
        val preview = read.mapIndexed { i, (s, _) -> "[${i + 1}] ${s.title} — ${s.where}" }.joinToString("\n")
        return Outcome(catch, preview, "${read.size} sources")
    }

    private suspend fun fetch(job: Job): Outcome {
        val link = Web.firstLink(job.text) ?: throw WebException("There's no link in this order")
        val url = Web.safeUrl(link) ?: throw WebException("The Lobster won't open that link: $link")
        setSources(job.id, listOf(SourceState(Web.site(url), url, Web.site(url), "reading")))
        val page = Web.get(url)
        store.log("page", "Fetched", page.url)
        markSource(job.id, url, "done")
        val isFile = page.mime == "application/pdf" || page.mime == "application/epub+zip" ||
            page.url.substringBefore('?').let { it.endsWith(".pdf", true) || it.endsWith(".epub", true) }
        val catch = when {
            isFile -> {
                val name = fileName(page.url, if (page.mime == "application/epub+zip") "epub" else "pdf")
                LobsterCatch(
                    id = UUID.randomUUID().toString(),
                    orderId = job.orderId,
                    kind = "document",
                    title = name,
                    text = "Fetched **$name** (${size(page.bytes.size)}) from ${page.url}",
                    sources = listOf(LobsterSource(name, page.url)),
                    createdAt = System.currentTimeMillis(),
                    fileName = name,
                    fileBase64 = Base64.getEncoder().encodeToString(page.bytes)
                )
            }
            page.isHtml -> {
                val readable = Readable.extract(page.text, page.url)
                // A page for the Later shelf is read like a story in the paper (1.13.4): the page's own
                // headline once, and its links, dates and captions marked so SlothLlama folds them.
                val body = if (job.deliver == LATER) Clean.laterText(readable) ?: readable.text else readable.text
                LobsterCatch(
                    id = UUID.randomUUID().toString(),
                    orderId = job.orderId,
                    kind = "document",
                    title = readable.title.take(120),
                    text = "# ${readable.title}\n\nSource: ${page.url}\n\n$body",
                    sources = listOf(LobsterSource(readable.title, page.url)),
                    createdAt = System.currentTimeMillis()
                )
            }
            page.mime.startsWith("text/") -> LobsterCatch(
                id = UUID.randomUUID().toString(),
                orderId = job.orderId,
                kind = "document",
                title = Web.site(page.url),
                text = "Source: ${page.url}\n\n" + page.text.take(200_000),
                sources = listOf(LobsterSource(Web.site(page.url), page.url)),
                createdAt = System.currentTimeMillis()
            )
            else -> throw WebException("It's a ${page.mime.ifBlank { "kind of" }} file, which SlothLlama can't read")
        }
        val words = catch.text.split(Regex("\\s+")).size
        val subtitle = if (catch.fileName != null) "File · ${size(page.bytes.size)}" else "Fetched · ${"%,d".format(words)} words"
        return Outcome(catch, catch.text.take(1_500), subtitle)
    }

    private suspend fun watchOrder(job: Job): Outcome {
        val link = Regex("""https?://\S+""").find(job.text)?.value?.trimEnd('.', ',', ';', ':')?.let(Web::safeUrl)
        val target = link ?: Watches.topicFrom(job.text)
        if (target.isBlank()) throw WebException("The order doesn't say what to watch")
        val first = Watch(
            id = UUID.randomUUID().toString(),
            target = target,
            title = if (link != null) Web.site(link) else "News · $target",
            createdAt = System.currentTimeMillis(),
            keywords = if (link != null) Watches.keywordsFrom(job.text) else emptyList(),
            orderId = job.orderId
        )
        val seen = look(first)
        val watch = first.copy(
            title = seen.title, lastChecked = System.currentTimeMillis(), headings = seen.headings,
            lastLines = seen.lines, lastHash = Changes.hash(seen.lines)
        )
        val title = watch.title
        store.update { it.copy(watches = listOf(watch) + it.watches) }
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = "message",
            title = "Watching · $title",
            text = "The SlothLobster is now watching **$title** and checks it every ${watch.everyHours} hours. " +
                (if (watch.keywords.isNotEmpty()) "It only looks at lines that mention ${watch.keywords.joinToString(", ")}. " else "") +
                "When it changes, an alert comes to the mailbox.\n\nSource: ${watchUrl(watch)}",
            sources = listOf(LobsterSource(title, watchUrl(watch))),
            createdAt = System.currentTimeMillis()
        )
        return Outcome(catch, "Watching $title, every ${watch.everyHours} hours.", "Now watching")
    }

    /** SlothDesk's daily prices: public data services only, the Tiingo key sent in a header. */
    private suspend fun prices(job: Job): Outcome {
        val (asks, since) = Prices.asks(job.text)
        if (asks.isEmpty()) throw WebException("The order doesn't name any prices to fetch")
        val names = asks.map { it.name }
        setSources(job.id, names.map { SourceState(it, "", "prices", "reading") })
        val g = Prices.gatherAsks(asks, since, lobster.tiingoKey(), BuildConfig.VERSION_NAME) { name, what ->
            store.log("prices", name, what)
        }
        setSources(job.id, names.map { SourceState(it, "", "prices", if (it in g.bundle.series) "done" else "failed") })
        val last = g.bundle.series.values.maxOf { it.dates.last() }
        val summary = Prices.summary(g)
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = "prices",
            title = "Prices to $last",
            text = summary,
            createdAt = System.currentTimeMillis(),
            fileName = "slothdesk-prices.json",
            fileBase64 = Base64.getEncoder().encodeToString(Prices.encode(g.bundle).toByteArray(Charsets.UTF_8))
        )
        return Outcome(catch, summary, "${g.bundle.series.size} series for SlothDesk")
    }

    /** Results and fixtures for SlothLlama's Sports page: ESPN's public scoreboard and Jolpica-F1 only. */
    private suspend fun sports(job: Job): Outcome {
        val (leagues, since) = Sports.request(job.text)
        if (leagues.isEmpty()) throw WebException("The order doesn't name any leagues (nba, nfl, epl, f1…)")
        val names = leagues.map { Sports.LEAGUES.getValue(it).third }
        setSources(job.id, names.map { SourceState(it, "", "sports", "reading") })
        val g = Sports.gather(leagues, since, BuildConfig.VERSION_NAME) { name, what -> store.log("sports", name, what) }
        setSources(job.id, leagues.map { id -> val n = Sports.LEAGUES.getValue(id).third; SourceState(n, "", "sports", if (id in g.bundle.leagues) "done" else "failed") })
        val summary = Sports.summary(g)
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = "sports",
            title = "Results · " + g.bundle.leagues.values.joinToString(", ") { it.name },
            text = summary,
            createdAt = System.currentTimeMillis(),
            fileName = "slothsports.json",
            fileBase64 = Base64.getEncoder().encodeToString(Sports.encode(g.bundle).toByteArray(Charsets.UTF_8))
        )
        return Outcome(catch, summary, "Results for Sports")
    }

    /**
     * (1.44) Yields and positioning for SlothDesk's Markets page: the US Treasury's daily par
     * curves (nominal and real) and the CFTC's Commitments of Traders, read as numbers only.
     */
    private suspend fun marketsOrder(job: Job): Outcome {
        val ask = Macro.request(job.text) ?: throw WebException("The order doesn't say what to fetch (yields, positions, rates)")
        val g = Macro.gather(ask, BuildConfig.VERSION_NAME) { what, how -> store.log("markets", what, how) }
        setSources(job.id, (g.fetched.map { SourceState(it, "", "markets", "done") } + g.failed.map { SourceState(it.first, "", "markets", "failed") }))
        if (g.fetched.isEmpty() && g.failed.isNotEmpty()) throw WebException("Nothing could be fetched: ${g.failed.first().second}")
        val summary = Macro.summary(g)
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = "markets",
            title = "Markets · " + listOfNotNull(
                g.bundle.yields.lastOrNull()?.let { "yields to ${it.date}" },
                g.bundle.positions.takeIf { it.isNotEmpty() }?.let { p -> "positions to ${p.maxOf { it.date }}" },
                g.bundle.overnight.takeIf { it.isNotEmpty() }?.let { "overnight rates" }
            ).ifEmpty { listOf("nothing new") }.joinToString(", "),
            text = summary,
            createdAt = System.currentTimeMillis(),
            fileName = "slothmacro.json",
            fileBase64 = Base64.getEncoder().encodeToString(Macro.encode(g.bundle).toByteArray(Charsets.UTF_8))
        )
        return Outcome(catch, summary, "Markets for SlothDesk")
    }

    /** The crowd's prices for SlothLlama's World page: Polymarket's and Kalshi's public market data only. */
    private suspend fun worldOrder(job: Job): Outcome {
        val refs = World.request(job.text)
        if (refs.isEmpty()) throw WebException("The order doesn't name any markets (polymarket:<slug> or kalshi:<TICKER>)")
        setSources(job.id, refs.map { SourceState(it, "", "world", "reading") })
        val g = World.gather(refs, BuildConfig.VERSION_NAME) { ref, what -> store.log("world", ref, what) }
        val got = g.bundle.markets.map { it.ref }.toSet()
        setSources(job.id, refs.map { SourceState(it, "", "world", if (it in got) "done" else "failed") })
        val summary = World.summary(g)
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = "world",
            title = "The crowd · ${g.bundle.markets.size} market${if (g.bundle.markets.size == 1) "" else "s"}",
            text = summary,
            createdAt = System.currentTimeMillis(),
            fileName = "slothworld.json",
            fileBase64 = Base64.getEncoder().encodeToString(World.encode(g.bundle).toByteArray(Charsets.UTF_8))
        )
        return Outcome(catch, summary, "Prices for World")
    }

    /**
     * Covers for SlothBooks: each book looked up by title and author, a second apart (Open Library
     * asks apps to go gently), sent back in batches so the shelf fills in as it goes.
     */
    private suspend fun covers(job: Job): Outcome {
        val (choices, asks) = Covers.parse(job.text)
        if (asks.isEmpty()) throw WebException("The order doesn't list any books")
        val mode = if (choices > 1) "pick" else "set"
        setSources(job.id, listOf(SourceState("Open Library, then Google Books", "https://openlibrary.org", "${asks.size} books", "reading")))
        var found = mutableListOf<CoverFound>()
        var missing = mutableListOf<String>()
        var foundAll = 0
        var missingAll = 0
        fun batch(): LobsterCatch = LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = COVERS_KIND,
            title = "Covers · ${found.size + missing.size} books",
            text = "Covers for SlothBooks: ${found.size} found" + if (missing.isNotEmpty()) ", ${missing.size} not found." else ".",
            createdAt = System.currentTimeMillis(),
            fileName = "slothbooks-covers.json",
            fileBase64 = Base64.getEncoder().encodeToString(Covers.encode(CoverBatch(mode = mode, covers = found, missing = missing)).toByteArray(Charsets.UTF_8))
        )
        for ((i, ask) in asks.withIndex()) {
            checkpoint(job.id)
            val f = try {
                Covers.find(ask, choices)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                store.log("problem", "No cover for ${ask.title.take(60)}", friendly(e))
                null
            }
            if (f != null) found += f else missing += ask.id
            if (found.size + missing.size >= COVER_BATCH && i < asks.lastIndex) {
                deliver(batch(), job.id, "covers")
                foundAll += found.size
                missingAll += missing.size
                found = mutableListOf()
                missing = mutableListOf()
            }
            kotlinx.coroutines.delay(COVER_PAUSE_MS)
        }
        foundAll += found.size
        missingAll += missing.size
        setSources(job.id, listOf(SourceState("Open Library, then Google Books", "https://openlibrary.org", "${asks.size} books", "done")))
        val summary = "$foundAll covers found" + if (missingAll > 0) ", $missingAll not found" else ""
        return Outcome(batch(), summary, "$foundAll covers for SlothBooks")
    }

    /**
     * (1.20) Papers: asks OpenAlex (with the user's key, in a header) and/or arXiv, then brings each
     * paper's free PDF, one catch per paper so SlothBooks fills in as it goes, and a summary at the
     * end. Only the PDF links an index gives are fetched, and a file is kept only if it really is a
     * PDF. Papers brought before are skipped, unless the order names one paper.
     */
    private suspend fun papers(job: Job): Outcome {
        val ask = Papers.parse(job.text)
        val key = lobster.openAlexKey()
        val plan = Papers.plan(ask, key != null)
        plan.problem?.let { throw WebException(it) }
        val label = if (ask.single) (ask.doi ?: "arXiv ${ask.arxivId}") else ask.topic
        setSources(job.id, plan.use.map { SourceState(it.label, if (it == PaperIndex.OPENALEX) "https://openalex.org" else "https://arxiv.org", "Searching", "reading") })
        // Enough candidates for papers without a free copy, but never a crawl.
        val want = if (ask.single) 1 else minOf(50, maxOf(10, ask.count * 3))
        val lists = plan.use.map { index ->
            checkpoint(job.id)
            when (index) {
                PaperIndex.OPENALEX -> {
                    val body = try {
                        Web.get(Papers.openAlexUrl(ask, want), asBrowser = false, maxBytes = API_BYTES,
                            headers = mapOf("Authorization" to "Bearer ${key.orEmpty()}", "Accept" to "application/json")).text
                    } catch (e: WebException) {
                        throw WebException(Papers.openAlexTrouble(e.message))
                    }
                    store.log("papers", "Asked OpenAlex", label.take(80))
                    Papers.parseOpenAlex(body)
                }
                else -> {
                    arxivTurn()
                    val body = Web.get(Papers.arxivUrl(ask, want), asBrowser = false, maxBytes = API_BYTES).text
                    store.log("papers", "Asked arXiv", label.take(80))
                    try { Papers.parseArxiv(body) } catch (e: IllegalArgumentException) { throw WebException(e.message.orEmpty()) }
                }
            }
        }
        val all = Papers.merge(lists)
        if (all.isEmpty()) {
            val where = plan.use.joinToString(" or ") { it.label }
            throw WebException(if (ask.single) "$where doesn't know $label" else "$where found no free papers on \"${ask.topic.take(80)}\". Fewer or broader words may find more.")
        }
        val sentBefore = store.value.sentPapers.toHashSet()
        val (old, fresh) = if (ask.single) Pair(emptyList<FoundPaper>(), all) else all.partition { p -> Papers.keys(p).any { it in sentBefore } }
        val brought = mutableListOf<FoundPaper>()
        val missing = mutableListOf<Pair<FoundPaper, String>>()
        var single: LobsterCatch? = null
        setSources(job.id, emptyList())
        // Tried in order until enough have come; papers without a free copy don't stop the rest.
        val tries = if (ask.single) 1 else ask.count * 2 + 3
        var bytes = 0L
        for (p in fresh.take(tries)) {
            checkpoint(job.id)
            if (brought.size >= ask.count) break
            // A ceiling for one order, whatever the papers weigh: the rest can come in another.
            if (bytes >= MAX_ORDER_BYTES) break
            if (store.value.jobs.find { it.id == job.id }?.sendNow == true) break
            val where = Papers.line(p)
            store.updateJob(job.id) { j -> j.copy(sources = j.sources + SourceState(p.title.take(200), p.landing, where, "reading")) }
            val (file, why) = paperPdf(p)
            if (file == null) {
                missing += p to why
                store.updateJob(job.id) { j -> j.copy(sources = j.sources.map { if (it.url == p.landing && it.state == "reading") it.copy(where = "$where · no free copy", state = "failed") else it }) }
                continue
            }
            val catch = paperCatch(job, p, file, more = !ask.single)
            bytes += file.second.size
            brought += p
            store.update { s -> s.copy(sentPapers = (s.sentPapers + Papers.keys(p)).distinct().takeLast(MAX_SENT_PAPERS)) }
            store.updateJob(job.id) { j -> j.copy(sources = j.sources.map { if (it.url == p.landing && it.state == "reading") it.copy(where = "$where · ${size(file.second.size)}", state = "done") else it }) }
            if (ask.single) single = catch else deliver(catch, job.id, "Paper · ${size(file.second.size)}")
        }
        if (ask.single) {
            single?.let { return Outcome(it, it.text.take(1_500), "Paper · ${it.paper?.index.orEmpty()}") }
            val (p, why) = missing.firstOrNull() ?: throw WebException("Stopped before the paper was fetched")
            throw WebException("No free copy of \"${p.title.take(100)}\": $why. ${p.landing}")
        }
        val text = Papers.summary(ask, brought, missing.take(MAX_MISSING_LISTED), old.size, plan.note)
        val nothing = brought.isEmpty() && missing.isEmpty()
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = if (nothing) "message" else "document",
            title = (if (nothing) "No new papers · " else "Papers · ") + ask.topic.take(90),
            text = text,
            sources = (brought + missing.map { it.first }).map { LobsterSource(it.title.take(200), it.landing) },
            createdAt = System.currentTimeMillis()
        )
        val subtitle = buildList {
            add(if (brought.size == 1) "1 paper" else "${brought.size} papers")
            if (missing.isNotEmpty()) add("${missing.size} with no free copy")
            if (old.isNotEmpty() && brought.isEmpty()) add("${old.size} already brought")
        }.joinToString(" · ")
        return Outcome(catch, text, subtitle)
    }

    /**
     * A paper's PDF: each link the index gave, in turn, until one is really a PDF under the size cap.
     * arXiv is asked as the Lobster (it asks apps to say who they are, and to wait 3 seconds); other
     * hosts as a browser, as Fetch does. Returns the link and the bytes, or why there's none.
     */
    private suspend fun paperPdf(p: FoundPaper): Pair<Pair<String, ByteArray>?, String> {
        if (p.pdfLinks.isEmpty()) return null to "no free PDF is listed for it"
        var why = "no free PDF is listed for it"
        for (link in p.pdfLinks.take(3)) {
            val url = Web.safeUrl(link) ?: continue
            val arxiv = Web.site(url).endsWith("arxiv.org")
            if (arxiv) arxivTurn() else kotlinx.coroutines.delay(PAPER_PAUSE_MS)
            try {
                val page = Web.get(url, asBrowser = !arxiv)
                if (Papers.isPdf(page.bytes)) {
                    store.log("papers", "Brought a paper", "${p.title.take(60)} · ${Web.site(page.url)}")
                    return (page.url to page.bytes) to ""
                }
                why = "its link gives a web page, not the PDF (${Web.site(url)})"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                why = friendly(e).replaceFirstChar { it.lowercase() }
            }
        }
        return null to why
    }

    /** One paper as a catch: the PDF, a card in Markdown, and its catalogue details for SlothBooks. */
    private fun paperCatch(job: Job, p: FoundPaper, file: Pair<String, ByteArray>, more: Boolean): LobsterCatch {
        val (url, bytes) = file
        val name = Papers.fileName(p)
        return LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = "document",
            title = p.title.take(200),
            text = Papers.card(p, url),
            sources = listOf(LobsterSource(p.title.take(200), p.landing), LobsterSource(name, url)),
            createdAt = System.currentTimeMillis(),
            fileName = name,
            fileBase64 = Base64.getEncoder().encodeToString(bytes),
            paper = PaperInfo(
                title = p.title.take(300),
                authors = p.authors.take(30).map { it.take(100) },
                year = p.year,
                venue = p.venue.take(200),
                doi = p.doi.orEmpty().take(200),
                arxiv = p.arxivId.orEmpty().take(40),
                cites = p.cites,
                abstract = p.abstract,
                link = p.landing.take(500),
                index = p.index,
                category = p.category.take(40),
                more = more
            )
        )
    }

    /** arXiv asks for about 3 seconds between calls: waits for its turn. */
    private suspend fun arxivTurn() {
        val wait = lastArxivAt + ARXIV_GAP_MS - System.currentTimeMillis()
        if (wait > 0) kotlinx.coroutines.delay(wait)
        lastArxivAt = System.currentTimeMillis()
    }

    private suspend fun briefOrder(job: Job): Outcome {
        val links = Regex("""https?://\S+""").findAll(job.text).map { it.value }.mapNotNull(Web::safeUrl).toList()
        val topic = job.text.replace(Regex("""https?://\S+"""), "")
            .replace(Regex("""^(?:a\s+|the\s+)?(?:brief|briefing|round-?up|news)\s+(?:on|about|of)\s+""", RegexOption.IGNORE_CASE), "")
            .trim()
        // "Precious metals market updates, top news, prices, etc." searches as "precious metals market":
        // filler words only narrow a news search. Recent stories only.
        val feeds = links.ifEmpty { listOf(Feeds.newsSearch(Feeds.newsQuery(topic).ifBlank { "world news" }, days = 2)) }
        val (text, sources) = gatherBrief(feeds, perFeed = if (links.isEmpty()) 10 else 5, skipSeen = job.repeatId != null)
        val title = "Brief · " + (topic.ifBlank { "your feeds" }).take(80)
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = "document",
            title = title,
            text = "# $title\n\n_${today()}_\n\n$text",
            sources = sources,
            createdAt = System.currentTimeMillis()
        )
        return Outcome(catch, text.take(1_500), "${sources.size} headlines")
    }

    // --- search engines ---

    /** Engines that have been failing go last; the rest keep their usual order. */
    private fun engineOrder(): List<String> {
        val health = store.value.engines
        return Search.ENGINES.sortedBy { minOf(health[it]?.failsInRow ?: 0, 3) }
    }

    private fun recordEngine(name: String, ok: Boolean) {
        val before = store.value.engines[name] ?: EngineHealth()
        val now = System.currentTimeMillis()
        val after = if (ok) before.copy(lastOk = now, failsInRow = 0) else before.copy(lastFailed = now, failsInRow = before.failsInRow + 1)
        store.update { it.copy(engines = it.engines + (name to after)) }
        if (!ok && after.failsInRow == 3) store.log("problem", "$name has stopped answering searches", "Tried 3 times in a row; the other engines are used first")
        if (ok && before.failsInRow >= 3) store.log("search", "$name is answering again")
    }

    // --- watches ---

    private suspend fun checkWatches() {
        val now = System.currentTimeMillis()
        val due = store.value.watches.filter { it.enabled && now - it.lastChecked >= it.everyHours * HOUR_MS }
        for (watch in due) {
            if (lobster.isPaused()) return
            try {
                val seen = look(watch)
                val title = seen.title
                val lines = seen.lines
                val hash = Changes.hash(lines)
                val checkedAt = System.currentTimeMillis()
                if (watch.lastHash.isEmpty() || hash == watch.lastHash) {
                    store.updateWatch(watch.id) {
                        it.copy(title = title, lastChecked = checkedAt, lastHash = hash, lastLines = lines, failures = 0, headings = seen.headings)
                    }
                    store.log("watch", "Checked a watched page", "$title · no change")
                    continue
                }
                val change = Changes.between(watch.lastLines, lines, watch.isTopic)
                store.updateWatch(watch.id) {
                    it.copy(
                        title = title, lastChecked = checkedAt, lastHash = hash, lastLines = lines, failures = 0, headings = seen.headings,
                        lastChange = if (change.isEmpty) it.lastChange else checkedAt,
                        added = if (change.isEmpty) it.added else change.added,
                        removed = if (change.isEmpty) it.removed else change.removed
                    )
                }
                if (change.isEmpty) {
                    store.log("watch", "Checked a watched page", "$title · only small changes")
                    continue
                }
                store.log("watch", "Watch found a change", title)
                val catch = LobsterCatch(
                    id = UUID.randomUUID().toString(),
                    orderId = watch.orderId,
                    kind = "alert",
                    title = "$title changed",
                    text = Changes.describe(change, watchUrl(watch)),
                    sources = listOf(LobsterSource(title, watchUrl(watch))),
                    createdAt = System.currentTimeMillis()
                )
                val subtitle = when {
                    change.added.isNotEmpty() && change.removed.isNotEmpty() -> "${change.added.size} new, ${change.removed.size} gone"
                    change.added.isNotEmpty() -> "${change.added.size} new"
                    else -> "${change.removed.size} gone"
                }
                deliver(catch, null, subtitle)
                notify(catch.title, subtitle)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                store.updateWatch(watch.id) { it.copy(lastChecked = System.currentTimeMillis(), failures = it.failures + 1) }
                store.log("problem", "Couldn't check a watched page", "${watch.title}: ${friendly(e)}")
            }
        }
    }

    /** What a look at a watched page or topic found. */
    private class Look(val title: String, val lines: List<String>, val headings: List<String>)

    /**
     * The watched thing now: a page's text (only the chosen part, if one is set), or a topic's
     * headlines; then only the lines with the chosen words, if any.
     */
    private suspend fun look(watch: Watch): Look {
        if (watch.isTopic) {
            val page = Web.get(Feeds.newsSearch(watch.target))
            store.log("feed", "Read news headlines", watch.target)
            val feed = Feeds.parse(page.text, watch.target)
            val lines = feed.items.map { it.title }.filter { Watches.matches(it, watch.keywords) }
            return Look("News · ${watch.target}", Changes.normalise(lines), emptyList())
        }
        val page = Web.get(watch.target)
        store.log("page", "Opened a watched page", page.url)
        if (!page.isHtml) {
            val lines = page.text.lines().filter { Watches.matches(it, watch.keywords) }
            return Look(Web.site(page.url), Changes.normalise(lines), emptyList())
        }
        val readable = Readable.extract(page.text, page.url)
        var lines = readable.lines
        if (watch.section.isNotBlank()) {
            lines = Watches.section(lines, watch.section) ?: run {
                store.log("problem", "A watched part wasn't found", "\"${watch.section}\" is no longer on ${Web.site(page.url)}; watching the whole page")
                lines
            }
        }
        lines = lines.filter { Watches.matches(it, watch.keywords) }
        return Look(readable.title.take(80), Changes.normalise(lines), Watches.headings(readable.lines))
    }

    private fun watchUrl(watch: Watch) = if (watch.isTopic) Feeds.newsSearch(watch.target) else watch.target

    // --- brief ---

    private suspend fun maybeBrief() {
        val settings = store.value.settings
        val now = Calendar.getInstance()
        val day = dayKey(now)
        val due = settings.briefOn && settings.feeds.isNotEmpty() && settings.lastBriefDay != day &&
            now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE) >= settings.briefHour * 60 + settings.briefMinute
        if (!due && !briefRequested) return
        briefRequested = false
        // A brief asked for by hand doesn't use up the day's scheduled one.
        if (due) store.update { it.copy(settings = it.settings.copy(lastBriefDay = day)) }
        try {
            val (text, sources) = gatherBrief(settings.feeds, perFeed = 5, groups = settings.feedGroups, skipSeen = true)
            val hour = now.get(Calendar.HOUR_OF_DAY)
            val name = when {
                hour < 12 -> "Morning brief"
                hour < 18 -> "Afternoon brief"
                else -> "Evening brief"
            }
            val catch = LobsterCatch(
                id = UUID.randomUUID().toString(),
                kind = "document",
                title = "$name · ${today()}",
                text = "# $name\n\n_${today()}_\n\n$text",
                sources = sources,
                createdAt = System.currentTimeMillis()
            )
            store.log("brief", name, "${sources.size} headlines")
            deliver(catch, null, "${sources.size} headlines")
            notify(catch.title, "${sources.size} headlines")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            store.log("problem", "Couldn't make the brief", friendly(e))
        }
    }

    /**
     * Headlines from each feed, in Markdown, with the links as sources; arranged under the feeds'
     * [groups] when they have them. With [skipSeen], headlines sent in an earlier brief are left out.
     */
    private suspend fun gatherBrief(
        feeds: List<String>,
        perFeed: Int,
        groups: Map<String, String> = emptyMap(),
        skipSeen: Boolean = false
    ): Pair<String, List<LobsterSource>> {
        val sources = ArrayList<LobsterSource>()
        val seen = if (skipSeen) store.value.sentHeadlines.toHashSet() else HashSet()
        val sections = LinkedHashMap<String, StringBuilder>()
        var answered = 0
        // Ungrouped feeds first, then each group in the order its first feed appears.
        val ordered = feeds.sortedBy { if (groups[it].isNullOrBlank()) 0 else 1 }
        for (url in ordered) {
            if (lobster.isPaused()) break
            try {
                val page = Web.get(url)
                val feed = Feeds.parse(page.text, Web.site(url))
                answered++
                store.log("feed", "Read a feed", feed.title)
                val items = feed.items.filter { item -> key(item.link, item.title) !in seen }.take(perFeed)
                if (items.isEmpty()) continue
                val group = groups[url].orEmpty()
                val out = sections.getOrPut(group) { StringBuilder() }
                out.append(if (group.isBlank()) "## " else "### ").append(feed.title).append("\n\n")
                for (item in items) {
                    out.append("- ")
                    val title = Editions.linkText(item.title)
                    if (item.link.isNotBlank()) out.append('[').append(title).append("](").append(item.link).append(')')
                    else out.append(title)
                    val small = item.summary.ifBlank { item.meta }
                    if (small.isNotBlank() && small != item.title) out.append(" — ").append(small)
                    out.append('\n')
                    seen += key(item.link, item.title)
                    if (item.link.isNotBlank()) sources += LobsterSource(item.title, item.link)
                }
                out.append('\n')
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                store.log("problem", "Couldn't read a feed", "${Web.site(url)}: ${friendly(e)}")
            }
        }
        if (answered == 0) throw WebException("None of the feeds answered")
        if (skipSeen) {
            val keys = sources.map { key(it.url, it.title) }
            store.update { it.copy(sentHeadlines = it.sentHeadlines + keys) }
        }
        val text = buildString {
            sections.forEach { (group, body) ->
                if (group.isNotBlank()) append("## ").append(group).append("\n\n")
                append(body)
            }
        }.trim()
        return text.ifBlank { "Nothing new since the last brief." } to sources
    }

    // --- the edition ---

    /**
     * Makes the edition when one of the plan's times has come, or one was asked for. True while
     * SlothLlama's plan is on (then the old brief doesn't run).
     *
     * (1.14) An edition counts as made only once it's made and sent. A try that fails (no answer
     * from the sources, a connection that drops) is tried again every 15 to 60 minutes until four
     * hours after its time; then it's given up for the day, with a notice saying why. A try cut
     * short by the pause, or by Android stopping the Lobster, isn't counted.
     */
    private suspend fun maybeEdition(): Boolean {
        val plan = store.value.settings.edition?.takeIf { it.on } ?: return false
        val now = Calendar.getInstance()
        // (1.29) Ready by the time: started early by how long the last papers took.
        val lead = EditionClock.leadMs(plan, store.value.settings.editionTook)
        val time = Editions.due(plan, now, store.value.settings.editionsMade, lead)
        val key = time?.let { EditionClock.key(now, it) }
        val asked = briefRequested
        if (time == null && !asked) return true
        // A retry waits for its time, unless an edition was asked for by hand.
        if (key != null && EditionClock.waiting(store.value.settings.editionMiss, key, now.timeInMillis) && !asked) return true
        briefRequested = false
        val name = time?.name ?: "Edition"
        try {
            val started = System.currentTimeMillis()
            val catch = makeEdition(plan, name, null)
            val line = editionLine(catch)
            store.log("brief", catch.title, line)
            deliver(catch, null, line)
            // (1.29) How long it took, for starting the next one early enough.
            val took = System.currentTimeMillis() - started
            store.update { it.copy(settings = it.settings.copy(editionTook = EditionClock.took(it.settings.editionTook, took))) }
            if (time != null) {
                val keys = Editions.madeKeys(plan, now, time)
                store.update {
                    it.copy(settings = it.settings.copy(
                        editionsMade = (it.settings.editionsMade + keys).distinct().takeLast(MAX_EDITION_KEYS),
                        editionMiss = null
                    ))
                }
            } else if (store.value.settings.editionMiss?.gaveUp == true) {
                // An extra edition made by hand takes the place of the one that didn't come out.
                store.update { it.copy(settings = it.settings.copy(editionMiss = null)) }
            }
            notify(catch.title, line)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val why = friendly(e)
            if (time == null || key == null) {
                store.log("problem", "Couldn't make the edition", why)
            } else if (lobster.isPaused()) {
                store.log("problem", "${Editions.label(name)} waits for the Lobster to be switched back on", why)
            } else {
                editionFailed(plan, now, time, key, why)
            }
        }
        return true
    }

    /** A timed edition's try failed: the next try, or (when it's too late) given up with a notice. */
    private fun editionFailed(plan: EditionPlan, now: Calendar, time: EditionTime, key: String, why: String) {
        val miss = EditionClock.failed(store.value.settings.editionMiss, key, time.name, now, time, why)
        val label = Editions.label(time.name)
        if (miss.gaveUp) {
            val keys = Editions.madeKeys(plan, now, time)
            store.update {
                it.copy(settings = it.settings.copy(
                    editionsMade = (it.settings.editionsMade + keys).distinct().takeLast(MAX_EDITION_KEYS),
                    editionMiss = miss
                ))
            }
            val tries = if (miss.tries == 1) "1 try" else "${miss.tries} tries"
            store.log("problem", "$label didn't come out", "$why · $tries; the next comes at its usual time")
            notify("$label didn't come out", "$why. Make one from SlothLlama's Express, or wait for the next.")
        } else {
            store.update { it.copy(settings = it.settings.copy(editionMiss = miss)) }
            store.log("problem", "Couldn't make the $label yet", "$why · trying again at ${clock(miss.nextAt)}")
        }
    }

    private fun clock(ms: Long): String = SimpleDateFormat("HH:mm", Locale.ENGLISH).format(Date(ms))

    /** SlothLlama's plan for the edition: kept here; with "now", the first edition comes straight back. */
    private suspend fun editionOrder(job: Job): Outcome {
        val plan = runCatching { Editions.parsePlan(job.text) }
            .getOrElse { throw WebException("The edition settings couldn't be read (${it.message?.take(120)})") }
        store.update { it.copy(settings = it.settings.copy(edition = plan)) }
        val line = planLine(plan)
        store.log("brief", "Edition settings from SlothLlama", line)
        if (plan.on && plan.now) {
            val catch = makeEdition(plan, "Edition", job.orderId)
            return Outcome(catch, catch.text.take(1_500), editionLine(catch))
        }
        val note = LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = EDITION_PLAN_KIND,
            title = "Edition settings saved",
            text = line,
            createdAt = System.currentTimeMillis()
        )
        return Outcome(note, line, "Settings saved")
    }

    private fun planLine(plan: EditionPlan): String = if (!plan.on) "The edition is off" else
        (if (plan.quiet) "Another device prints the paper · " else "") +
            plan.times.joinToString(", ") { "${it.name} %02d:%02d".format(it.h, it.m) } +
            " · ${plan.sections.size} sections · ${plan.corners.size} language corners" +
            (if (plan.pool.isNotEmpty()) " · ${plan.pool.size} pack feeds" else "") +
            (if (plan.coverage.isNotEmpty()) " · coverage in ${plan.coverage.size} more editions" else "") + if (plan.weekends) "" else " · weekdays"

    private fun editionLine(catch: LobsterCatch) = "${catch.sources.size} stories"

    /** The section or corner's source as a link: a feed or page, a news search, or the region's top stories. */
    private fun sourceUrl(source: String, lang: String): String = when {
        source == "top" -> Feeds.topStories(lang)
        source.startsWith("search:") -> Feeds.newsSearch(Feeds.newsQuery(source.substringAfter(':').trim()), days = 2, lang = lang)
        else -> source
    }

    /**
     * (1.17) Every link a section reads: its own sources, then a headline search for its words in
     * each of its Google News editions (the US English one if it names none). At most [MAX_SECTION_READS].
     */
    private fun sectionUrls(s: EditionSection, pack: List<String> = emptyList()): List<String> {
        val searches = Sift.headlineSearches(s.search).flatMap { q ->
            s.news.ifEmpty { listOf(DEFAULT_NEWS) }.mapNotNull { ed -> Feeds.headlineSearch(q, s.days, ed) }
        }
        val own = (s.sources.map { sourceUrl(it, "en") } + searches).distinct().take(MAX_SECTION_READS)
        // (1.25) Pack feeds come after the section's own links, with their own allowance.
        return own + pack.filter { it !in own }.distinct().take(Editions.MAX_POOL_PER_SECTION)
    }

    /** Who published an item: its own outlet, the story's site for Hacker News, or the feed's name. */
    private fun outletOf(feedTitle: String, item: FeedItem): String = when {
        item.outlet.isNotBlank() -> item.outlet
        item.meta.isNotBlank() && item.link.isNotBlank() -> Web.site(item.link)
        else -> feedTitle
    }

    /**
     * What a paper (or a try) reads, each link once: a feed, or a page listing stories for sites
     * without one. What couldn't be read goes in [notes].
     */
    /**
     * (1.40) [tracked]: the paper's own feeds and pages, whose fetches are kept for FeedHealth; one
     * set aside is still read (so it can show it's well) but brings nothing.
     */
    private inner class Reading(val notes: MutableList<String> = ArrayList(), val tracked: Set<String> = emptySet()) {
        private val read = HashMap<String, Pair<String, List<FeedItem>>?>()
        var answered = 0
        /** (1.25) Links may be read a few at a time ([prefetch]): what's shared is changed under this. */
        private val lock = Mutex()

        /**
         * (1.25) Reads [urls] [PARALLEL_READS] at a time, so a paper with pack feeds doesn't take a
         * minute a dozen feeds; [source] then answers from what was read.
         */
        suspend fun prefetch(urls: List<Pair<String, Int>>) = coroutineScope {
            val gate = Semaphore(PARALLEL_READS)
            // Each link once, with the most stories any section wants from it (a page without a feed lists that many).
            urls.groupBy({ it.first }, { it.second }).map { (u, wants) -> async { gate.withPermit { source(u, wants.max()) } } }.awaitAll()
        }

        suspend fun source(url: String, want: Int): Pair<String, List<FeedItem>>? {
            lock.withLock { if (read.containsKey(url)) return read[url] }
            if (lobster.isPaused()) return null
            var fetch: FeedHealth.Fetch? = null
            val got = try {
                val page = Web.get(url)
                val feed = Feeds.parse(page.text, Web.site(page.url))
                lock.withLock { answered++ }
                val result = if (feed.items.isNotEmpty() || !page.isHtml) {
                    store.log("feed", "Read a feed", feed.title)
                    feed.title to feed.items
                } else {
                    // A page without a feed: the stories it links to.
                    store.log("page", "Read a page of stories", page.url)
                    val name = org.jsoup.Jsoup.parse(page.text).title().substringBefore(" - ").substringBefore(" | ").trim().take(60)
                    name.ifBlank { Web.site(page.url) } to Editions.listing(page.text, page.url, want * 3)
                }
                if (url in tracked) {
                    val (top, share) = FeedHealth.linkTopOf(result.second.map { it.link })
                    fetch = FeedHealth.Fetch(System.currentTimeMillis(), true, result.second.size, FeedHealth.hostOf(page.url), FeedHealth.markersIn(page.text), top, share)
                }
                result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lock.withLock { notes += "Couldn't read ${Web.site(url)}: ${friendly(e)}" }
                store.log("problem", "Couldn't read a source", "${Web.site(url)}: ${friendly(e)}")
                if (url in tracked) fetch = FeedHealth.Fetch(System.currentTimeMillis(), false)
                null
            }
            val aside = fetch?.let { noteHealth(url, it) }
            val kept = if (aside != null) {
                lock.withLock { notes += "Left out ${Web.site(url)} for now: ${aside.detail}" }
                null
            } else got
            lock.withLock { read[url] = kept }
            return kept
        }

        /**
         * A section's stories from all its links (and (1.25) its pack feeds), taken in turn, each once;
         * [seen] ones left out.
         */
        suspend fun section(s: EditionSection, seen: Set<String>, pack: List<String> = emptyList()): List<Pair<String, FeedItem>> {
            val lists = sectionUrls(s, pack).mapNotNull { source(it, s.count) }.map { (t, items) ->
                items.filter { key(it.link, it.title) !in seen }.map { outletOf(t, it) to it }
            }
            return Editions.interleave(lists).distinctBy { key(it.second.link, it.second.title) }
        }
    }

    /**
     * (1.40) A paper feed's fetch kept, its health read again, and whether it's set aside now
     * (a new reason is logged once). The log keeps the last two weeks of the [FeedHealth.MAX_FEEDS]
     * feeds read most recently.
     */
    private fun noteHealth(url: String, fetch: FeedHealth.Fetch): FeedHealth.Aside? {
        var now: FeedHealth.Aside? = null
        var fresh = false
        store.update { s ->
            val log = FeedHealth.record(s.feedLog[url].orEmpty(), fetch)
            val was = s.feedAside[url]
            val next = FeedHealth.next(was, FeedHealth.assess(url, log, fetch.at), fetch)
            now = next
            fresh = next != null && was?.why != next.why
            val logs = (s.feedLog + (url to log)).entries.sortedByDescending { it.value.lastOrNull()?.at ?: 0L }
                .take(FeedHealth.MAX_FEEDS).associate { it.key to it.value }
            s.copy(feedLog = logs, feedAside = if (next == null) s.feedAside - url else s.feedAside + (url to next))
        }
        val aside = now
        if (fresh && aside != null) store.log("problem", "Set a feed aside", "${Web.site(url)}: ${aside.detail}")
        return aside
    }

    /** (1.40) A feed let back in by hand: set aside no more, and its log starts again. */
    fun releaseFeed(url: String) {
        store.update { s -> s.copy(feedAside = s.feedAside - url, feedLog = s.feedLog - url) }
    }

    /**
     * (1.40) A feed read now, for the Feed health page: its fetch kept and judged as in a paper.
     * (Not [testFeed], the feed-test order for SlothLlama's sources page, which keeps nothing.)
     */
    suspend fun readFeedNow(url: String): FeedHealth.Aside? {
        val fetch = try {
            val page = Web.get(url)
            val feed = Feeds.parse(page.text, Web.site(page.url))
            val items = if (feed.items.isNotEmpty() || !page.isHtml) feed.items else Editions.listing(page.text, page.url, 60)
            val (top, share) = FeedHealth.linkTopOf(items.map { it.link })
            FeedHealth.Fetch(System.currentTimeMillis(), true, items.size, FeedHealth.hostOf(page.url), FeedHealth.markersIn(page.text), top, share)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            store.log("problem", "Couldn't read a source", "${Web.site(url)}: ${friendly(e)}")
            FeedHealth.Fetch(System.currentTimeMillis(), false)
        }
        return noteHealth(url, fetch)
    }

    /** A section's own rules, ready to judge with. */
    private fun rulesOf(s: EditionSection) = Rules(s.match, s.atLeast, s.narrow, s.never, s.lift, s.inSummary, s.neverFrom)

    /**
     * The paper: each section's sources read (feeds, headline searches, or a page listing stories),
     * each story judged by its section's rules (Sift), the same story told once, stories several
     * outlets carry pulled out as the top stories, and each language corner's biggest stories
     * brought back whole. Each section says what it looked at and what it left out, and why.
     */
    private suspend fun makeEdition(plan: EditionPlan, name: String, orderId: String?): LobsterCatch {
        val now = System.currentTimeMillis()
        // (1.40) The paper's own feeds and pages are watched (FeedHealth); searches aren't.
        val liveNow = plan.sections.filter { it.until == 0L || it.until > now }
        val tracked = (liveNow.flatMap { s -> s.sources.map { sourceUrl(it, "en") } } + plan.sections.flatMap { Editions.poolFor(plan, it) } +
            plan.corners.flatMap { c -> c.sources.map { sourceUrl(it, c.lang) } }).filter { it.startsWith("https://") }.toSet()
        val reading = Reading(tracked = tracked)
        val notes = reading.notes
        val seen = store.value.sentHeadlines.toHashSet()
        val mute = plan.mute.map(Sift::word)
        val muteOutlets = plan.muteOutlets.map { Sift.fold(it).trim() }.toSet()
        val lift = plan.lift.map(Sift::word)
        // (1.28) Round-ups of several stories are left out wherever stories are picked.
        val roundups = plan.roundups.map(Sift::word)
        fun oneStory(item: FeedItem) = Sift.roundup(item.title, roundups) == null

        // A followed story's section ends at its time.
        val live = plan.sections.filter { it.until == 0L || it.until > now }
        // (1.25) Every section's links and pack feeds read first, a few at a time.
        val packs = live.map { Editions.poolFor(plan, it) }
        reading.prefetch(live.flatMapIndexed { i, s -> sectionUrls(s, packs[i]).map { it to s.count } })
        val found = live.mapIndexed { i, s -> reading.section(s, seen, packs[i]) }
        val common = Sift.common(found.flatten().map { Editions.words(it.second.title) })
        val sifted = live.mapIndexed { i, s -> Editions.sift(found[i], rulesOf(s), s.perOutlet, mute, muteOutlets, lift, common, roundups) }

        // Top stories: from what each section kept, the stories two or more outlets told.
        // (1.19) A "Later only" section's stories never go up to the front page.
        val pool = Editions.topPool(live, sifted)
        val groups = Editions.topStories(pool, plan.top, common, plan.topAtLeast)
        val used = groups.flatten().map { key(it.second.link, it.second.title) }.toSet()
        // (1.26) Each top story searched for by its own words, so the paper shows how widely it's
        // carried: every outlet that told the same story adds its article.
        val queries = groups.map { g -> Editions.coverageQuery(Editions.topStory(g).title, common) }
        val searches = queries.map { q -> q?.let { Feeds.newsSearch(Feeds.newsQuery(it), days = 2, lang = "en") } }
        reading.prefetch(searches.filterNotNull().map { it to COVERAGE_WANT })
        val widened = groups.mapIndexed { i, g ->
            val story = Editions.topStory(g)
            val found = searches[i]?.let { reading.source(it, COVERAGE_WANT) } ?: return@mapIndexed story
            Editions.widen(story, found.second.filter(::oneStory).map { outletOf(found.first, it) to it }, common, muteOutlets)
        }
        // (1.27) And by its names in the other languages' editions you chose: candidates only,
        // for SlothLlama to confirm by meaning (their words aren't the headline's).
        val abroad = widened.map { st ->
            val names = Editions.coverageNames(st.title) ?: return@map emptyList()
            plan.coverage.mapNotNull { ed -> Feeds.headlineSearch(names, 2, ed) }
        }
        reading.prefetch(abroad.flatten().map { it to MAYBE_WANT })
        val top = widened.mapIndexed { i, st ->
            abroad[i].fold(st) { acc, url ->
                val found = reading.source(url, MAYBE_WANT) ?: return@fold acc
                Editions.maybes(acc, found.second.filter(::oneStory).take(MAYBE_PER_EDITION).map { outletOf(found.first, it) to it }, muteOutlets)
            }
        }
        val sections = live.mapIndexed { i, s ->
            val sf = sifted[i]
            EdSection(
                s.name,
                sf.kept.filter { key(it.item.link, it.item.title) !in used }.take(s.count).map { it.story() },
                looked = sf.looked, wanted = s.count, folded = sf.folded,
                days = if (s.search.isNotEmpty()) s.days else 0,
                left = sf.left,
                // (1.19) Its stories that went up to the top, so SlothLlama still puts them on Later.
                inTop = if (s.to == "both") sf.kept.take(s.count).filter { key(it.item.link, it.item.title) in used }
                    .map { it.item.link.ifBlank { it.item.title }.take(300) } else emptyList()
            )
        }

        val corners = plan.corners.map { c ->
            val lists = c.sources.mapNotNull { reading.source(sourceUrl(it, c.lang), c.count) }
            // A corner's first source leads; the others (often "top") only fill in if it comes up short.
            val pool2 = lists.flatMap { (t, items) -> items.filter { key(it.link, it.title) !in seen && oneStory(it) }.map { outletOf(t, it) to it } }
                .distinctBy { key(it.second.link, it.second.title) }
            val picked = Editions.preferTopic(Editions.arrange(pool2, emptyList(), plan.mute) { it.second }, c.topic) { it.second }.take(c.count)
            val stories = picked.map { (outlet, item) -> cornerStory(outlet, item, c.lang, notes) }
            EdCorner(c.lang, c.name, lists.firstOrNull()?.first.orEmpty(), stories)
        }
        if (reading.answered == 0) throw WebException("None of the edition's sources answered")

        // Every news story read clean with the paper, so it opens on the tablet at once, offline.
        val tally = CleanTally(System.currentTimeMillis() + CLEAN_BUDGET_MS, plan)
        val leads = top.map { readClean(it, tally) }
        val cleanSections = sections.map { sec -> sec.copy(stories = sec.stories.map { readClean(it, tally) }) }
        // (1.26) Then, with the time left, a few more of each top story's articles: from other
        // outlets, their own pages first (a Google News link opens only in a browser).
        val cleanTop = leads.map { st ->
            val pick = st.articles.withIndex()
                .filter { (_, a) -> a.url.startsWith("https://") && !Web.site(a.url).endsWith("news.google.com") }
                .take(EXTRA_CLEAN_PER_STORY).map { it.index }.toSet()
            if (pick.isEmpty()) st else st.copy(articles = st.articles.mapIndexed { i, a -> if (i in pick) readClean(a, tally, withPicture = false) else a })
        }
        if (tally.clean + tally.pageOnly > 0) {
            store.log("page", "Read the paper's stories clean", "${tally.clean} clean · ${tally.pageOnly} page only")
        }

        val made = System.currentTimeMillis()
        val edition = EditionOut(
            id = UUID.randomUUID().toString(), name = name, made = made, started = now,
            top = cleanTop, sections = cleanSections, corners = corners, notes = notes.distinct().take(20)
        )
        val stories = Editions.stories(edition)
        store.update { it.copy(sentHeadlines = it.sentHeadlines + stories.map { s -> key(s.url, s.title) }) }
        val title = "${Editions.label(name)} · ${today()}"
        return LobsterCatch(
            id = edition.id,
            orderId = orderId,
            kind = EDITION_KIND,
            title = title,
            text = Editions.markdown(edition, today()).take(MAX_EDITION_TEXT),
            sources = stories.filter { it.url.isNotBlank() }.map { LobsterSource(it.title, it.url) },
            createdAt = made,
            fileName = Editions.FILE_NAME,
            fileBase64 = Base64.getEncoder().encodeToString(Editions.encode(edition).toByteArray(Charsets.UTF_8))
        )
    }

    /**
     * (1.29) Breaking headlines between papers. When a look is due: each language's top stories
     * page read; its fresh stories (see Breaking.candidates) searched for by their words in the
     * last hour or so; a story enough outlets told in that time goes to SlothLlama as a `breaking`
     * catch, its lead and two of its articles read clean, with a notice unless it's quiet hours.
     * At most one is sent a look. Nothing is remembered but its words, so it isn't sent twice; it
     * still goes into the next paper if it's a top story then.
     */
    private suspend fun maybeBreaking() {
        val plan = store.value.settings.edition ?: return
        val now = System.currentTimeMillis()
        if (!Breaking.due(plan, store.value.settings.breakingLook, now)) return
        if (!mailbox.isReady()) return
        store.update { it.copy(settings = it.settings.copy(breakingLook = now)) }
        val b = plan.breaking
        val withinMs = b.withinMin * 60_000L
        try {
            val reading = Reading()
            val mute = plan.mute.map(Sift::word)
            val muteOutlets = plan.muteOutlets.map { Sift.fold(it).trim() }.toSet()
            val roundups = plan.roundups.map(Sift::word)
            val inPaper = store.value.sentHeadlines.toHashSet()
            val sent = store.value.breakingSent
            val live = plan.sections.filter { it.until == 0L || it.until > now }
            for (lang in Breaking.langs(plan)) {
                val top = reading.source(Feeds.topStories(lang), 40) ?: continue
                val items = top.second.map { outletOf(top.first, it) to it }
                val common = Sift.common(items.map { Editions.words(it.second.title) })
                val picks = Breaking.candidates(items, now, withinMs, sent, inPaper, mute, muteOutlets, roundups, common)
                    .filter { (outlet, item) ->
                        // "Only your sections": one of them would keep it.
                        b.about != Breaking.SECTIONS || live.any { s -> Sift.judge(item, outlet, rulesOf(s), mute, muteOutlets, roundups).kept }
                    }
                for ((outlet, item) in picks) {
                    val q = Editions.coverageQuery(item.title, common) ?: continue
                    val hours = ((b.withinMin + 59) / 60).coerceAtLeast(1)
                    val found = reading.source(Feeds.newsSearch(Feeds.newsQuery(q), lang = lang, hours = hours), 40) ?: continue
                    val (story, outlets) = Breaking.counted(
                        Editions.story(outlet, item), found.second.map { outletOf(found.first, it) to it }, now, withinMs, common, muteOutlets, roundups
                    )
                    if (!Breaking.breaking(b, outlets)) continue
                    sendBreaking(plan, story, outlets, now)
                    return
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            store.log("problem", "Couldn't look for breaking headlines", friendly(e))
        }
    }

    /**
     * (1.30) The ticker: when a look is due (Quotes.due), Tiingo asked for the US tickers (IEX), FX
     * and crypto, three requests at most, with your key in a header; what comes back is laid over
     * today's looks and left in the mailbox (quotes.lobster), overwritten each time. A symbol that
     * doesn't answer keeps its last price; a problem is said in the file, so SlothLlama shows why.
     */
    private suspend fun maybeQuotes() {
        val plan = store.value.settings.edition?.ticker
        if (plan == null || plan.symbols.isEmpty()) {
            if (store.value.quotes != null) {
                store.update { it.copy(quotes = null) }
                runCatching { mailbox.writeQuotes(null) }
            }
            return
        }
        val now = System.currentTimeMillis()
        val symbols = Quotes.due(plan, store.value.settings.quotesLook, now)
        if (symbols.isEmpty() || !mailbox.isReady()) return
        store.update { it.copy(settings = it.settings.copy(quotesLook = now)) }
        val key = lobster.tiingoKey()
        val fresh = ArrayList<Quote>()
        var problem = if (key == null) "needs a Tiingo key (SlothLobster settings, Market data)" else ""
        if (key != null) {
            suspend fun rows(url: String?): kotlinx.serialization.json.JsonArray? {
                url ?: return null
                return try {
                    val page = Web.get(url, asBrowser = false, headers = mapOf("Authorization" to "Token $key", "Content-Type" to "application/json"))
                    kotlinx.serialization.json.Json.parseToJsonElement(page.text) as? kotlinx.serialization.json.JsonArray
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    problem = friendly(e)
                    null
                }
            }
            rows(Quotes.iexUrl(symbols))?.let { fresh += Quotes.parseIex(it) }
            rows(Quotes.fxUrl(symbols))?.let { fresh += Quotes.parseFx(it) }
            rows(Quotes.cryptoUrl(symbols, now))?.let { fresh += Quotes.parseCrypto(it) }
        }
        val out = Quotes.merge(store.value.quotes, fresh, plan.symbols, now, problem)
        store.update { it.copy(quotes = out) }
        runCatching { mailbox.writeQuotes(out) }.onFailure { store.log("problem", "Couldn't leave the ticker's prices", it.message.orEmpty()) }
        if (problem.isNotEmpty()) store.log("problem", "The ticker's prices", problem)
    }

    private suspend fun sendBreaking(plan: EditionPlan, story: EdStory, outlets: Int, now: Long) {
        val b = plan.breaking
        // Read clean like a paper's story, so it opens on the tablet at once: the lead, two more.
        val tally = CleanTally(System.currentTimeMillis() + BREAKING_CLEAN_MS, plan)
        val lead = readClean(story, tally)
        val pick = lead.articles.withIndex()
            .filter { (_, a) -> a.url.startsWith("https://") && !Web.site(a.url).endsWith("news.google.com") }
            .take(2).map { it.index }.toSet()
        val clean = lead.copy(articles = lead.articles.mapIndexed { i, a -> if (i in pick) readClean(a, tally, withPicture = false) else a })
        val out = BreakingOut(id = UUID.randomUUID().toString(), at = now, outlets = outlets, withinMin = b.withinMin, story = clean)
        val title = "Breaking · $outlets outlets"
        val catch = LobsterCatch(
            id = out.id, orderId = null, kind = BREAKING_KIND, title = title, text = clean.title.take(240),
            sources = (listOf(clean) + clean.articles).filter { it.url.isNotBlank() }.take(8).map { LobsterSource(it.title, it.url) },
            createdAt = now, fileName = Breaking.FILE_NAME,
            fileBase64 = Base64.getEncoder().encodeToString(Editions.encodeBreaking(out).toByteArray(Charsets.UTF_8))
        )
        store.update { it.copy(breakingSent = (it.breakingSent + Breaking.key(clean.title)).takeLast(Breaking.MAX_SENT)) }
        val line = "${clean.title.take(120)} · $outlets outlets in ${b.withinMin} min"
        store.log("brief", "Breaking", line)
        deliver(catch, null, line)
        val c = java.util.Calendar.getInstance()
        val minute = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
        if (b.notify && !Breaking.quiet(b, minute)) Notifier.breaking(lobster.context, title, clean.title.take(200))
    }

    /**
     * (1.25) A feed tested from the Express's sources page: read now, and what came back said
     * plainly (its name, how many stories, the newest, a few titles, whether one reads clean), so
     * you know it works before a paper relies on it. Nothing is kept. The answer is JSON.
     */
    private suspend fun feedTest(job: Job): Outcome {
        val asked = job.text.trim().lineSequence().firstOrNull().orEmpty().trim().take(500)
        val result = try {
            testFeed(asked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Said in the answer, so the sources page stops waiting and tells you why.
            FeedTestResult(url = asked, problem = (if (e is WebException) e.message else friendly(e)).orEmpty().take(160).ifBlank { "It didn't answer" })
        }
        store.log("feed", "Tested a feed", "${result.name.ifBlank { Web.site(result.url) }} · ${result.problem.ifBlank { "${result.items} stories" }}")
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(), orderId = job.orderId, kind = FEED_TEST_KIND,
            title = "Feed tested: ${result.name.ifBlank { Web.site(result.url) }.take(60)}", text = Editions.encodeFeedTest(result),
            createdAt = System.currentTimeMillis()
        )
        return Outcome(catch, result.problem.ifBlank { "${result.items} stories" }, result.problem.ifBlank { "${result.items} stories" })
    }

    private suspend fun testFeed(asked: String): FeedTestResult {
        val url = Web.safeUrl(asked) ?: throw WebException("That isn't a link the Lobster can read (it needs https)")
        val page = Web.get(url)
        val feed = Feeds.parse(page.text, Web.site(page.url))
        val isFeed = feed.items.isNotEmpty() || !page.isHtml
        val name: String
        val items: List<FeedItem>
        if (isFeed) {
            name = feed.title
            items = feed.items
        } else {
            name = org.jsoup.Jsoup.parse(page.text).title().substringBefore(" - ").substringBefore(" | ").trim().take(60).ifBlank { Web.site(page.url) }
            items = Editions.listing(page.text, page.url, 15)
        }
        // One story read clean, as a paper would, to say whether its stories open here.
        val first = items.firstOrNull { it.link.startsWith("https://") }
        val clean = first?.let { readClean(Editions.story(outletOf(name, it), it), CleanTally(System.currentTimeMillis() + 40_000)) }
        return FeedTestResult(
            url = url, name = name.take(80), kind = if (isFeed) "feed" else "page", items = items.size,
            newest = items.maxOfOrNull { it.at } ?: 0, titles = items.take(3).map { it.title.take(160) },
            outlets = items.take(30).map { outletOf(name, it).take(60) }.distinctBy { it.lowercase() }.take(6),
            clean = clean != null && clean.pageOnly.isEmpty() && clean.paras.isNotEmpty(),
            why = clean?.pageOnly.orEmpty().take(160)
        )
    }

    /**
     * (1.17) "Try it" from SlothLlama's section settings: the section made now, from what its
     * sources have today (stories already in a paper included, so there's something to judge),
     * without reading the stories or remembering them. The answer is an "edition-try" catch.
     */
    private suspend fun tryOrder(job: Job): Outcome {
        val t = runCatching { Editions.parseTry(job.text) }
            .getOrElse { throw WebException("The section couldn't be read (${it.message?.take(120)})") }
        val reading = Reading()
        val items = reading.section(t.section, emptySet())
        if (reading.answered == 0) throw WebException("None of the section's sources answered")
        val common = Sift.common(items.map { Editions.words(it.second.title) })
        val sf = Editions.sift(
            items, rulesOf(t.section), t.section.perOutlet, t.mute.map(Sift::word),
            t.muteOutlets.map { Sift.fold(it).trim() }.toSet(), t.lift.map(Sift::word), common, t.roundups.map(Sift::word)
        )
        val shown = sf.kept.take(t.section.count)
        val out = TryOut(
            ref = t.ref, name = t.section.name, made = System.currentTimeMillis(),
            stories = shown.map { it.story() }, left = sf.left, looked = sf.looked, folded = sf.folded,
            spare = (sf.kept.size - shown.size).coerceAtLeast(0), notes = reading.notes.distinct().take(10)
        )
        val line = "${shown.size} kept · ${sf.left.size} left out · ${sf.looked} looked at"
        store.log("brief", "Tried a section: ${t.section.name}", line)
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = EDITION_TRY_KIND,
            title = "Try it: ${t.section.name}",
            text = line,
            createdAt = out.made,
            fileName = Editions.TRY_FILE,
            fileBase64 = Base64.getEncoder().encodeToString(Editions.encodeTry(out).toByteArray(Charsets.UTF_8))
        )
        return Outcome(catch, line, line)
    }

    /** How the clean reading is going: stories read, page only, and the time it must stop by. */
    private class CleanTally(val deadline: Long, val plan: EditionPlan? = null) {
        var tried = 0
        var clean = 0
        var pageOnly = 0
    }

    /**
     * A news story read clean: the article's text (as the reader boils it down) and its lead
     * picture, or why it can only be read on its page (a Google News link, a paywall, a site that
     * didn't answer). One page at a time, with a pause, within the paper's time budget.
     */
    private suspend fun readClean(story: EdStory, tally: CleanTally, withPicture: Boolean = true): EdStory {
        // (1.25) Your outlet table says to keep this outlet's stories as headlines.
        if (tally.plan != null && Editions.headlineOnly(tally.plan, story.outlet)) {
            tally.pageOnly++
            return story.copy(pageOnly = WHY_HEADLINE_ONLY)
        }
        Clean.before(story.url)?.let { why ->
            tally.pageOnly++
            return story.copy(pageOnly = why)
        }
        if (lobster.isPaused() || System.currentTimeMillis() > tally.deadline || tally.tried >= MAX_CLEAN_STORIES) {
            tally.pageOnly++
            return story.copy(pageOnly = Clean.WHY_TIME)
        }
        tally.tried++
        val read = try {
            kotlinx.coroutines.delay(STORY_PAUSE_MS)
            withTimeoutOrNull(CLEAN_STORY_MS) {
                val page = Web.get(story.url)
                if (!page.isHtml) return@withTimeoutOrNull story.copy(pageOnly = Clean.WHY_NOT_PAGE)
                val paras = Readable.extract(page.text, page.url).let { Clean.paras(it.lines, story.title, it.asides) }
                val shut = Clean.shut(paras)
                if (shut != null) return@withTimeoutOrNull story.copy(pageOnly = shut)
                // (1.26) A story's other articles go without: only the story's own picture is shown.
                val picUrl = if (withPicture) Clean.leadPicture(page.text, page.url) else null
                // A picture that won't come is no reason to lose the text (but a timeout still stops the story).
                val pic = picUrl?.let { u ->
                    try {
                        Clean.redraw(Web.get(u, maxBytes = Clean.MAX_PIC_BYTES).bytes)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        null
                    }
                }
                store.log("page", "Read a story clean", page.url + if (pic != null) " · with its picture" else "")
                story.copy(paras = paras, pic = pic?.let { Base64.getEncoder().encodeToString(it) }.orEmpty())
            } ?: story.copy(pageOnly = "the site took too long to answer")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            story.copy(pageOnly = "the site didn't answer (${friendly(e)})")
        }
        if (read.pageOnly.isEmpty()) tally.clean++ else tally.pageOnly++
        return read
    }

    /** A corner story read whole (Google News links only open in a browser, so they stay headlines). */
    private suspend fun cornerStory(outlet: String, item: FeedItem, lang: String, notes: MutableList<String>): EdStory {
        val plain = Editions.story(outlet, item)
        if (item.link.isBlank() || Web.site(item.link) == "news.google.com" || lobster.isPaused()) return plain
        return try {
            kotlinx.coroutines.delay(STORY_PAUSE_MS)
            val page = Web.get(item.link)
            if (!page.isHtml) return plain
            val readable = Readable.extract(page.text, page.url)
            store.log("page", "Read a corner story", page.url)
            if (lang == "zh" || lang == "yue") {
                val zhTitle = Editions.chineseTitle(readable.lines)
                val paras = Editions.chineseParas(readable.lines).let { p -> if (zhTitle != null && p.firstOrNull()?.t == zhTitle) p.drop(1) else p }
                val ownTitle = zhTitle != null && item.title.none { it in '\u3400'..'\u9FFF' }
                plain.copy(
                    title = if (ownTitle) zhTitle!! else plain.title,
                    summary = if (ownTitle && plain.summary.isBlank()) item.title.take(300) else plain.summary,
                    paras = paras
                )
            } else {
                plain.copy(paras = Editions.paras(readable.lines))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            notes += "Couldn't read a story on ${Web.site(item.link)}: ${friendly(e)}"
            plain
        }
    }

    /** A headline's identity for "already sent": its link, or its title when it has none. */
    private fun key(link: String, title: String): String = link.ifBlank { title }.trim().lowercase().take(300)

    // --- delivery ---

    /** Puts the catch in the mailbox and remembers it. False if there's no mailbox to put it in. */
    private fun deliver(catch: LobsterCatch, jobId: String?, subtitle: String): Boolean {
        // Covers are for SlothBooks only: no copy is kept on the Lobster's own shelf.
        // Neither is an edition's settings note.
        if (catch.kind != COVERS_KIND && catch.kind != EDITION_PLAN_KIND && catch.kind != EDITION_TRY_KIND && catch.kind != FEED_TEST_KIND && catch.kind != MODEL_KIND && catch.kind != MODEL_LIST_KIND && catch.kind != MODEL_UPDATE_KIND) lobster.shelf.keep(catch)
        val name = runCatching { mailbox.deliver(catch) }.getOrElse {
            store.log("problem", "Couldn't write to the mailbox", it.message.orEmpty())
            null
        }
        if (name != null) store.log("mailbox", "Sent to the mailbox", catch.title)
        store.update {
            it.copy(delivered = listOf(Delivered(catch.id, catch.title, catch.kind, System.currentTimeMillis(), name, jobId, subtitle)) + it.delivered)
        }
        lobster.shelf.prune(store.value.delivered.map { it.id }.toSet())
        lobster.refreshLive()
        return name != null
    }

    /**
     * A page saved for later goes to SlothLlama's Later shelf rather than the catch. Files (PDFs,
     * books) stay ordinary catches: the Later shelf is for articles.
     */
    private fun forLater(job: Job, catch: LobsterCatch): LobsterCatch =
        if (job.deliver == LATER && job.kind == OrderKind.FETCH.id && catch.kind == "document" && catch.fileBase64 == null) catch.copy(kind = LATER) else catch

    /** A link saved for later that couldn't be read still reaches the shelf, with why and the link. */
    private fun saveUnreadable(job: Job, why: String) {
        val link = Web.firstLink(job.text).orEmpty()
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = LATER,
            title = Web.site(link).ifBlank { "A saved link" },
            text = "The Lobster couldn't bring back a readable copy of this page ($why). " +
                "Some sites need a sign-in or only work in a browser.\n\nThe link: $link",
            sources = if (link.isBlank()) emptyList() else listOf(LobsterSource(Web.site(link), link)),
            createdAt = System.currentTimeMillis()
        )
        deliver(catch, job.id, "Saved for later · no readable copy")
    }

    /** A short message back to SlothLlama about one of its orders (so it doesn't wait forever). */
    fun tellSlothLlama(job: Job, title: String, text: String) {
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(),
            orderId = job.orderId,
            kind = "message",
            title = title,
            text = "$text\n\nYour order: ${job.text.take(300)}",
            createdAt = System.currentTimeMillis()
        )
        deliver(catch, job.id, "Message")
    }

    private fun notify(title: String, text: String) {
        if (store.value.settings.notify) Notifier.brought(lobster.context, title, text)
    }

    // --- words ---

    // --- models (1.15) ---

    /**
     * A GGUF model from Hugging Face for SlothLlama. Only huggingface.co is asked (its file list,
     * then the file), only on Wi-Fi (or another unmetered network), ten minutes at a time so the
     * other jobs and the edition still get their turn; it carries on where it stopped. Each file
     * is checked against the SHA-256 Hugging Face publishes and must start like a GGUF file; one
     * that doesn't match is deleted. With no file named, the repository's .gguf files go back
     * to choose from.
     */
    private suspend fun modelOrder(job: Job): Outcome {
        val ask = ModelFetch.parse(job.text)
            ?: throw WebException("Name a Hugging Face repository, then the .gguf file: owner/repo file.gguf")
        if (!mailbox.isReady()) throw WebException("Models go to SlothLlama through the mailbox: pair the two apps first")
        // (1.42) One commit for the list and the files: the one the order names, else main's latest.
        val commit = ask.revision?.takeIf { it != "main" } ?: runCatching {
            ModelFetch.parseLatestCommit(Web.get(ModelFetch.commitsUrl(ask.repo), asBrowser = false, maxBytes = 2L * 1024 * 1024).text)?.id
        }.getOrNull().also { if (it == null) store.log("model", "Fetching at main", "${ask.repo}: Hugging Face didn't give its latest commit") }
        val rev = commit ?: "main"
        val tree = ModelFetch.parseTree(Web.get(ModelFetch.treeUrl(ask.repo, rev), asBrowser = false, maxBytes = 8L * 1024 * 1024).text)
        if (tree.isEmpty()) throw WebException("Hugging Face lists no files for ${ask.repo} (is it public, and spelled right?)")
        if (ask.file == null) {
            val files = ModelFetch.ggufs(tree)
            if (files.isEmpty()) throw WebException("${ask.repo} has no single-file .gguf models (models split into parts aren't fetched yet)")
            val text = "The .gguf files in ${ask.repo}:\n\n" + files.joinToString("\n") { "- ${it.path} (${ModelFetch.progress(it.size, 0)})${if (it.vision) " · vision" else ""}" }
            val catch = LobsterCatch(
                id = UUID.randomUUID().toString(), orderId = job.orderId, kind = MODEL_LIST_KIND,
                title = "Models in ${ask.repo}", text = text, createdAt = System.currentTimeMillis(),
                fileName = "model-list.json",
                fileBase64 = Base64.getEncoder().encodeToString(ModelFetch.encode(ModelFetch.Listing(ask.repo, files)).toByteArray(Charsets.UTF_8))
            )
            return Outcome(catch, text, "${files.size} files")
        }
        val wanted = listOfNotNull(ask.file to ModelFetch.MODEL, ask.vision?.let { it to ModelFetch.VISION })
        val entries = wanted.map { (path, role) ->
            val e = tree.firstOrNull { it.path == path } ?: throw WebException("$path isn't in ${ask.repo}")
            val sha = e.sha256 ?: throw WebException("Hugging Face publishes no SHA-256 for $path, so it can't be checked")
            if (e.size <= 0 || e.size > ModelFetch.MAX_BYTES) throw WebException("$path is too big to bring (${ModelFetch.progress(e.size, 0)})")
            ModelFetch.ReadyFile(ModelFetch.localName(path), path, e.size, sha, role)
        }
        val deadline = System.currentTimeMillis() + MODEL_SLICE_MS
        for (f in entries) {
            checkpoint(job.id)
            if (mailbox.modelLength(f.name) == f.size) {
                // Already brought (an order sent again): checked again before it counts.
                if (sha256Of(f.name, part = false) == f.sha256) continue
                mailbox.deleteModel(f.name, part = false)
            }
            var from = mailbox.modelPartLength(f.name).coerceAtMost(f.size)
            if (from < f.size) {
                if (!unmetered()) {
                    store.updateJob(job.id) { it.copy(note = "Waiting for Wi-Fi: ${f.name}, ${ModelFetch.progress(from, f.size)}") }
                    throw Stopped(requeue = true, keepSources = true)
                }
                var lastNote = 0L
                var lastBeat = 0L
                val result = try {
                    mailbox.openModelPart(f.name, append = from > 0).use { out ->
                        Web.download(ModelFetch.fileUrl(ask.repo, f.path, rev), from, maxBytes = f.size, sink = { b, n ->
                            out.write(b, 0, n)
                            from += n
                            val now = System.currentTimeMillis()
                            fetching = FetchProgress(f.name, from, f.size)
                            if (now - lastNote > 5_000) {
                                lastNote = now
                                setSources(job.id, listOf(SourceState(f.name, "https://huggingface.co/${ask.repo}", ModelFetch.progress(from, f.size), "reading")))
                            }
                            if (now - lastBeat > 30_000) {
                                lastBeat = now
                                lobster.scope.launch { heartbeat() }
                            }
                        }, keepGoing = {
                            System.currentTimeMillis() < deadline && !lobster.isPaused() &&
                                store.value.jobs.find { it.id == job.id }?.state == JobState.WORKING && unmetered()
                        }, allowHost = ModelFetch::isHuggingFace)
                    }
                } catch (e: app.slothlobster.web.RangeIgnored) {
                    mailbox.deleteModel(f.name, part = true)
                    store.updateJob(job.id) { it.copy(note = "Starting ${f.name} again") }
                    throw Stopped(requeue = true, keepSources = true)
                } finally {
                    fetching = null
                }
                if (!result.complete) {
                    val now = store.value.jobs.find { it.id == job.id }
                    if (now == null || now.state == JobState.STOPPED) {
                        // Cancelled: the half-file goes too.
                        mailbox.deleteModel(f.name, part = true)
                        throw Stopped(requeue = false)
                    }
                    checkpoint(job.id)
                    store.updateJob(job.id) { it.copy(note = "${f.name}: ${ModelFetch.progress(from, f.size)}, carrying on next round") }
                    throw Stopped(requeue = true, keepSources = true)
                }
            }
            // The whole file, checked: its size, that it starts like a GGUF file, and its SHA-256.
            val head = runCatching { mailbox.openModel(f.name, part = true).use { s -> ByteArray(4).also { var r = 0; while (r < 4) { val n = s.read(it, r, 4 - r); if (n < 0) break; r += n } } } }.getOrNull()
            val sha = sha256Of(f.name, part = true)
            if (mailbox.modelPartLength(f.name) != f.size || head == null || String(head, Charsets.US_ASCII) != "GGUF" || sha != f.sha256) {
                mailbox.deleteModel(f.name, part = true)
                throw WebException("${f.name} didn't match what Hugging Face publishes, so it was deleted")
            }
            mailbox.finishModel(f.name)
            store.log("model", "Checked a model", "${f.name}: SHA-256 matches Hugging Face")
        }
        // (1.40) Remembered for the weekly look for a newer file, with the files the repository has now.
        val main0 = entries.first()
        val seenNow = tree.map { it.path }.filter(ModelFetch::validPath).toSet()
        store.update { s -> s.copy(brought = ModelUpdates.remember(s.brought, ModelUpdates.Brought(ask.repo, main0.path, main0.sha256, seenNow, commit.orEmpty()))) }
        val ready = ModelFetch.Ready(ask.repo, entries, commit.orEmpty())
        val main = entries.first()
        val text = "${main.name} (${ModelFetch.progress(main.size, 0)}) from ${ask.repo} is in the mailbox's models folder, " +
            "and its SHA-256 matches the one Hugging Face publishes." +
            (entries.getOrNull(1)?.let { " With it: ${it.name}, for photos." } ?: "") + " Import it on SlothLlama's Models page."
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(), orderId = job.orderId, kind = MODEL_KIND,
            title = "Model ready: ${main.name}", text = text, createdAt = System.currentTimeMillis(),
            sources = listOf(LobsterSource("Hugging Face · ${ask.repo}", "https://huggingface.co/${ask.repo}")),
            fileName = "model.json",
            fileBase64 = Base64.getEncoder().encodeToString(ModelFetch.encode(ready).toByteArray(Charsets.UTF_8))
        )
        return Outcome(catch, text, ModelFetch.progress(main.size, 0))
    }

    /**
     * (1.40) Once a week: each model it brought, its repository's file list read again (the same
     * small listing a model order reads); a changed file or a new .gguf is told once, as a
     * "model-update" catch for SlothLlama's Models page. Nothing is downloaded: you choose.
     */
    private suspend fun maybeModelUpdates() {
        val s = store.value
        val now = System.currentTimeMillis()
        if (s.brought.isEmpty() || now - s.modelCheckAt < ModelUpdates.CHECK_EVERY_MS || !mailbox.isReady()) return
        store.update { it.copy(modelCheckAt = now) }
        val told = s.modelNoticed.toHashSet()
        val updates = ArrayList<ModelUpdates.Update>()
        val seenNow = HashMap<String, Set<String>>()
        for (repo in s.brought.map { it.repo }.distinct().take(ModelUpdates.MAX_REPOS)) {
            if (lobster.isPaused()) return
            // (1.42) The latest commit first: unchanged since we brought it, nothing to read; else
            // the list at that commit, and its author, date and title go on the card.
            val latest = runCatching {
                ModelFetch.parseLatestCommit(Web.get(ModelFetch.commitsUrl(repo), asBrowser = false, maxBytes = 2L * 1024 * 1024).text)
            }.getOrNull()
            if (latest != null && s.brought.filter { it.repo == repo }.all { it.commit == latest.id }) continue
            val tree = try {
                ModelFetch.parseTree(Web.get(ModelFetch.treeUrl(repo, latest?.id ?: "main"), asBrowser = false, maxBytes = 8L * 1024 * 1024).text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                store.log("problem", "Couldn't look for newer model files", "$repo: ${friendly(e)}")
                continue
            }
            if (tree.isEmpty()) continue
            seenNow[repo] = tree.map { it.path }.filter(ModelFetch::validPath).toSet()
            s.brought.filter { it.repo == repo }.forEach { b ->
                updates += ModelUpdates.check(b, tree).filter { ModelUpdates.key(it) !in told }
                    .map { u -> if (latest == null) u else u.copy(commit = latest.id, by = latest.by, at = latest.at, title = latest.title) }
            }
        }
        val fresh = updates.distinctBy(ModelUpdates::key)
        store.update { st ->
            st.copy(
                modelNoticed = (st.modelNoticed + fresh.map(ModelUpdates::key)).takeLast(ModelUpdates.MAX_NOTICED),
                // New files are told once: they join what the repository is known to have.
                brought = st.brought.map { b -> seenNow[b.repo]?.let { b.copy(seen = b.seen + it) } ?: b }
            )
        }
        if (fresh.isEmpty()) {
            store.log("model", "Looked for newer model files", "Nothing new in ${seenNow.size} repositories")
            return
        }
        val notice = ModelUpdates.Notice(now, fresh)
        val title = if (fresh.size == 1) "A newer model file: ${fresh[0].path.substringAfterLast('/')}" else "${fresh.size} newer model files"
        val text = fresh.joinToString("\n") { u ->
            when (u.kind) {
                ModelUpdates.Kind.CHANGED -> "- ${u.repo}: ${u.path} was replaced on Hugging Face (its SHA-256 changed)."
                ModelUpdates.Kind.NEW -> "- ${u.repo}: ${u.path} is new since you brought ${u.yours.substringAfterLast('/')}."
            }
        } + "\n\nNothing was downloaded. Fetch one from SlothLlama's Models page if you want it."
        val catch = LobsterCatch(
            id = UUID.randomUUID().toString(), orderId = null, kind = MODEL_UPDATE_KIND, title = title, text = text, createdAt = now,
            sources = fresh.map { it.repo }.distinct().map { LobsterSource("Hugging Face · $it", "https://huggingface.co/$it") },
            fileName = ModelUpdates.FILE_NAME,
            fileBase64 = Base64.getEncoder().encodeToString(ModelUpdates.encode(notice).toByteArray(Charsets.UTF_8))
        )
        store.log("model", "Found newer model files", title)
        deliver(catch, null, title)
    }

    private fun sha256Of(name: String, part: Boolean): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        mailbox.openModel(name, part).use { s ->
            val buf = ByteArray(1 shl 20)
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Wi-Fi or another network that doesn't charge by the byte. */
    private fun unmetered(): Boolean {
        val cm = lobster.context.getSystemService(android.net.ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun friendly(e: Throwable): String = when (e) {
        is WebException -> e.message.orEmpty()
        is java.net.UnknownHostException -> e.message?.takeIf { "private" in it } ?: "Couldn't find the site (no connection?)"
        is java.net.SocketTimeoutException -> "The site took too long to answer"
        is javax.net.ssl.SSLException -> "The site's secure connection didn't check out"
        else -> e.message?.take(160) ?: e.javaClass.simpleName
    }

    private fun today(): String = SimpleDateFormat("EEE d MMM yyyy", Locale.ENGLISH).format(Date())

    private fun dayKey(c: Calendar) = "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))

    private fun fileName(url: String, ext: String): String {
        val last = url.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/')
        val clean = last.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
        return if (clean.endsWith(".$ext", ignoreCase = true)) clean else "${clean.ifBlank { "document" }}.$ext"
    }

    private fun size(bytes: Int): String =
        if (bytes >= 1024 * 1024) "%.1f MB".format(bytes / 1024.0 / 1024.0) else "${bytes / 1024} KB"

    companion object {
        private const val PER_SOURCE = 6_000
        private const val MAX_ORDER_AGE_MS = 14 * Store.DAY_MS
        private const val COVERS_KIND = "covers"
        /** (1.15) A model ready in the mailbox's models folder (model.json says which and its SHA-256). */
        const val MODEL_KIND = "model"
        /** (1.15) A repository's .gguf files, for SlothLlama to choose from. */
        const val MODEL_LIST_KIND = "model-list"
        /** (1.40) A model it brought has a newer file on Hugging Face (ModelUpdates); only a notice. */
        const val MODEL_UPDATE_KIND = "model-update"
        /** A model download's turn before others get theirs; it carries on in the next round. */
        private const val MODEL_SLICE_MS = 10L * 60 * 1000
        /** The catch kind of an edition, and of the note saying its settings were saved. */
        const val EDITION_KIND = "edition"
        const val EDITION_PLAN_KIND = "edition-plan"
        /** (1.17) The answer to "Try it": one section, made now. */
        const val EDITION_TRY_KIND = "edition-try"
        /** (1.25) What a feed answered when tested from the Express's sources page. */
        const val FEED_TEST_KIND = "feed-test"
        /** (1.29) A breaking headline between papers. */
        const val BREAKING_KIND = "breaking"
        /** Reading a breaking story clean: a minute at most. */
        private const val BREAKING_CLEAN_MS = 60_000L
        /** (1.17) The Google News edition a section's headline search uses when it names none. */
        private const val DEFAULT_NEWS = "en-US|US|en"
        /** The links one section may read: its sources and its searches together. */
        private const val MAX_SECTION_READS = 8
        /** (1.25) Links read at once while gathering a paper. */
        private const val PARALLEL_READS = 4
        const val WHY_HEADLINE_ONLY = "headline only, as your outlet table asks"
        /** Books per covers catch: about 1 MB each. */
        private const val COVER_BATCH = 20
        private const val COVER_PAUSE_MS = 1_000L
        /** (1.20) Papers: a second between other sites' PDFs, three for arXiv, as it asks. */
        private const val PAPER_PAUSE_MS = 1_000L
        private const val ARXIV_GAP_MS = 3_100L
        private const val API_BYTES = 6L * 1024 * 1024
        private const val MAX_SENT_PAPERS = 3_000
        private const val MAX_MISSING_LISTED = 10
        private const val MAX_ORDER_BYTES = 150L * 1024 * 1024
        private const val STORY_PAUSE_MS = 400L
        /** Reading the paper's stories clean stops after this long, and after this many pages. */
        private const val CLEAN_BUDGET_MS = 8L * 60 * 1000
        private const val CLEAN_STORY_MS = 25_000L
        private const val MAX_CLEAN_STORIES = 66
        /** (1.26) Articles read clean for each top story besides its lead, when there's time. */
        private const val EXTRA_CLEAN_PER_STORY = 3
        /** (1.26) Results read from each top story's search for coverage. */
        private const val COVERAGE_WANT = 30
        /** (1.27) Results read from each other-language search, and kept from each as candidates. */
        private const val MAYBE_WANT = 10
        private const val MAYBE_PER_EDITION = 4
        private const val MAX_EDITION_KEYS = 24
        /** The longest a round holds the tablet awake (an edition takes up to about ten minutes). */
        private const val WAKE_MS = 20L * 60 * 1000
        private const val MAX_EDITION_TEXT = 40_000
        const val HOUR_MS = 60L * 60 * 1000

        fun verb(kind: String): String = when (OrderKind.of(kind)) {
            OrderKind.RESEARCH -> "Researching"
            OrderKind.FETCH -> "Fetching"
            OrderKind.WATCH -> "Setting up a watch"
            OrderKind.BRIEF -> "Making a brief"
            OrderKind.ASK -> "Researching"
            OrderKind.PRICES -> "Fetching prices"
            OrderKind.COVERS -> "Finding book covers"
            OrderKind.EDITION -> "Making the edition"
            OrderKind.EDITION_TRY -> "Trying a section"
            OrderKind.FEED_TEST -> "Testing a feed"
            OrderKind.SPORTS -> "Fetching results"
            OrderKind.WORLD -> "Reading the markets"
            OrderKind.MARKETS -> "Fetching yields and positions"
            OrderKind.MODEL -> "Fetching a model"
            OrderKind.PAPERS -> "Finding papers"
        }
    }
}
