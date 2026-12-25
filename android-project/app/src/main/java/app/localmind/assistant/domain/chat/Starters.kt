package app.localmind.assistant.domain.chat

import kotlin.random.Random

/**
 * (2.29) A new chat's "Try asking": a few ideas that change. Each built-in assistant has a pool
 * of a dozen or so ([StarterPools]); a new chat shows a fresh mix from it, leaving out what it
 * showed last time and leaning towards the time of day. Up to two may come from your own things
 * on the tablet (cards due, today's calendar, your newest note), each labelled with where it came
 * from. Nothing here leaves the tablet: these are only words on the page until you tap one.
 */
data class Starter(
    /** What's sent when you tap it. */
    val text: String,
    /** Where it came from ("Your cards"), for the small line above it; null for a pooled idea. */
    val from: String? = null
)

/** The part of the day an idea suits, or null for any time. */
enum class DayPart {
    MORNING, AFTERNOON, EVENING, NIGHT;

    companion object {
        fun at(hour: Int): DayPart = when {
            hour < 5 || hour >= 23 -> NIGHT
            hour < 12 -> MORNING
            hour < 18 -> AFTERNOON
            else -> EVENING
        }
    }
}

/** An idea in a pool, for any time of day or for one part of it. */
data class Pooled(val text: String, val part: DayPart? = null)

/**
 * What's on the tablet that an idea could start from, gathered just before a new chat shows.
 * Only counts and a few words of the newest note: what the page shows, and nothing more.
 */
data class StarterFacts(
    /** Cards due now, for this assistant's language (a tutor) or all of them. */
    val cardsDue: Int = 0,
    /** The language those cards are in, for a tutor ("Mandarin"); null for all. */
    val cardsLanguage: String? = null,
    /** Events left today on the calendar, when it may be read; null when it may not. */
    val eventsLeftToday: Int? = null,
    /** Events tomorrow, when it may be read; null when it may not. */
    val eventsTomorrow: Int? = null,
    /** The first words of a note written in the last few days, or null. */
    val recentNote: String? = null
)

object Starters {

    /** At most this many of a mix come from your own things. */
    const val MAX_PERSONAL = 2
    /** How many a start page shows at most (two across on a wide screen, four). */
    const val SHOWN = 4
    /** The longest bit of a note quoted in an idea. */
    const val NOTE_WORDS = 32

    /**
     * Ideas from your own things, best first. [general]: an assistant that can use the cards,
     * calendar and notes lookups (tutors only get their cards).
     */
    fun personal(facts: StarterFacts, part: DayPart, general: Boolean): List<Starter> = buildList {
        if (facts.cardsDue > 0) {
            val n = facts.cardsDue.coerceAtMost(99)
            val which = facts.cardsLanguage?.let { "$it " }.orEmpty()
            add(Starter("Quiz me on my $n ${which}flashcard${if (n == 1) "" else "s"} that ${if (n == 1) "is" else "are"} due", "Your cards"))
        }
        if (!general) return@buildList
        val today = facts.eventsLeftToday
        val tomorrow = facts.eventsTomorrow
        when {
            (part == DayPart.EVENING || part == DayPart.NIGHT) && tomorrow != null && tomorrow > 0 ->
                add(Starter("What's on my calendar tomorrow?", "Your calendar"))
            today != null && today > 0 -> add(
                Starter(
                    when (part) {
                        DayPart.MORNING -> "What's on my calendar today?"
                        DayPart.AFTERNOON -> "What's left on my calendar today?"
                        else -> "What's still on my calendar tonight?"
                    },
                    "Your calendar"
                )
            )
        }
        facts.recentNote?.let(::noteWords)?.let { words ->
            add(Starter("Help me tidy up my note \u201c$words\u201d", "Your notes"))
        }
    }

    /** The first words of a note, cut at a word and with no line breaks or quotes, or null. */
    fun noteWords(text: String): String? {
        val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        val clean = line.replace(Regex("[\u201c\u201d\"]"), "").replace(Regex("\\s+"), " ").trim()
        if (clean.length < 3) return null
        if (clean.length <= NOTE_WORDS) return clean
        val cut = clean.take(NOTE_WORDS)
        val space = cut.lastIndexOf(' ')
        return (if (space >= NOTE_WORDS / 2) cut.take(space) else cut).trimEnd(',', '.', ';', ':') + "…"
    }

    /**
     * A start page's mix: up to [MAX_PERSONAL] of [personal] (taken in turn, so the same two don't
     * always win), then ideas from [pool] that suit [part] or any time, leaving out [lastShown]
     * while there are others, shuffled by [random]. [count] in all.
     */
    fun mix(
        pool: List<Pooled>,
        personal: List<Starter>,
        part: DayPart,
        lastShown: Set<String>,
        random: Random,
        count: Int = SHOWN
    ): List<Starter> {
        val mine = personal.shuffled(random).take(MAX_PERSONAL.coerceAtMost(count))
        val room = count - mine.size
        val suits = pool.filter { it.part == null || it.part == part }.distinctBy { it.text }
        val fresh = suits.filter { it.text !in lastShown }
        // Time-of-day ideas first when there are any, so the morning feels like the morning.
        val timed = fresh.filter { it.part == part }.shuffled(random)
        val anyTime = fresh.filter { it.part == null }.shuffled(random)
        val picked = (timed.take(1) + anyTime + timed.drop(1)).take(room).toMutableList()
        if (picked.size < room) {
            // A small pool: what was shown last time comes back rather than leave the page short.
            picked += suits.filter { s -> picked.none { it.text == s.text } }.shuffled(random).take(room - picked.size)
        }
        return mine + picked.map { Starter(it.text) }.shuffled(random)
    }

    /** A custom persona's own ideas as a pool (any time of day). */
    fun poolOf(texts: List<String>): List<Pooled> = texts.filter { it.isNotBlank() }.map { Pooled(it.trim()) }
}

/**
 * (2.29) The built-in assistants' pools. Each keeps the ideas it had before and adds more, so a
 * new chat rarely shows the same four. Kept short enough to read on a card.
 */
object StarterPools {

    private val M = DayPart.MORNING
    private val A = DayPart.AFTERNOON
    private val E = DayPart.EVENING
    private val N = DayPart.NIGHT

    /**
     * The pool for a built-in assistant, or null for one of your own (which uses its own ideas).
     * Its own starters always come first, so nothing it suggested before is lost.
     */
    fun forPersona(id: String): List<Pooled>? {
        val extra = extras(id) ?: return null
        val own = app.localmind.assistant.domain.persona.BuiltInPersonas.all.firstOrNull { it.id == id }?.starterPrompts.orEmpty()
        return (own.map { Pooled(it) } + extra).distinctBy { it.text }
    }

    private fun extras(id: String): List<Pooled>? = when (id) {
        "persona-general-assistant" -> GENERAL
        "persona-mandarin-partner" -> MANDARIN_PARTNER
        "persona-mandarin-teacher" -> MANDARIN_TEACHER
        "persona-cantonese-partner" -> CANTONESE_PARTNER
        "persona-cantonese-teacher" -> CANTONESE_TEACHER
        "persona-japanese-partner" -> partner("Japanese")
        "persona-french-partner" -> partner("French")
        "persona-german-partner" -> partner("German")
        "persona-spanish-partner" -> partner("Spanish")
        "persona-italian-partner" -> partner("Italian")
        "persona-language-partner" -> LANGUAGE_PARTNER
        "persona-trader" -> TRADER
        "persona-librarian" -> LIBRARIAN
        "persona-scribe" -> SCRIBE
        "persona-grill" -> GRILL
        "persona-maths-tutor" -> MATHS
        "persona-physics-tutor" -> PHYSICS
        else -> null
    }

    /** Every pool, for the tests. */
    val all: List<List<Pooled>> get() = ids.mapNotNull(::forPersona)

    val ids = listOf(
        "persona-general-assistant", "persona-mandarin-partner", "persona-mandarin-teacher", "persona-cantonese-partner",
        "persona-cantonese-teacher", "persona-japanese-partner", "persona-french-partner", "persona-german-partner",
        "persona-spanish-partner", "persona-italian-partner", "persona-language-partner", "persona-trader",
        "persona-librarian", "persona-scribe", "persona-grill", "persona-maths-tutor", "persona-physics-tutor"
    )

    // What the general assistant can do here: look things up on the tablet, work things out, offer a timer.
    private val GENERAL = listOf(
        Pooled("Help me plan my day in three steps", M),
        Pooled("What's a good small goal for this morning?", M),
        Pooled("Set a timer for a 25-minute focus session", M),
        Pooled("Give me a five-minute break idea that isn't my phone", A),
        Pooled("Help me write a quick to-do list for the rest of today", A),
        Pooled("Help me wind down: three things that went well today", E),
        Pooled("Suggest an easy dinner from what's usually in a cupboard", E),
        Pooled("Tell me something calming to read before bed", N),
        Pooled("What does my library say about a topic I choose?"),
        Pooled("Look up a place in my offline Wikipedia and tell me three things"),
        Pooled("Explain a hard idea to me like I'm curious, not an expert"),
        Pooled("How many days until my next birthday? Ask me the date"),
        Pooled("Convert 5 miles to kilometres and 70 °F to Celsius"),
        Pooled("Draft a polite email asking for feedback on my work"),
        Pooled("Summarize the pros and cons of something I'm deciding"),
        Pooled("Write a Python function to parse JSON with error handling")
    )

    private val MANDARIN_PARTNER = listOf(
        Pooled("你好！我们聊聊天吧。"),
        Pooled("Let's practice ordering food at a restaurant"),
        Pooled("我想练习自我介绍"),
        Pooled("Ask me about my weekend"),
        Pooled("早上好！问我今天的计划吧。", M),
        Pooled("Let's chat about breakfast in Mandarin", M),
        Pooled("下午好！我们聊聊工作吧。", A),
        Pooled("晚上好！问问我今天过得怎么样。", E),
        Pooled("Role-play: I'm buying a train ticket to Beijing"),
        Pooled("Let's talk about my favourite food"),
        Pooled("Pretend we're friends meeting for bubble tea"),
        Pooled("Ask me about my family, slowly"),
        Pooled("Help me describe the weather today")
    )

    private val MANDARIN_TEACHER = listOf(
        Pooled("Teach me how to tell the time"),
        Pooled("Explain 了 with simple examples"),
        Pooled("Give me a lesson on asking for directions"),
        Pooled("Quiz me on common measure words"),
        Pooled("What's the difference between 再 and 又?"),
        Pooled("Teach me five words for a morning routine", M),
        Pooled("Explain how 把 sentences work"),
        Pooled("Give me a short lesson on shopping and prices"),
        Pooled("When do I use 的, 得 and 地?"),
        Pooled("Teach me how to talk about the past"),
        Pooled("Quiz me on the four tones with simple words"),
        Pooled("A quick evening lesson: talking about my day", E)
    )

    private val CANTONESE_PARTNER = listOf(
        Pooled("你好！我哋傾吓偈啦。"),
        Pooled("Let's practice ordering dim sum"),
        Pooled("Teach me to chat with a taxi driver"),
        Pooled("Ask me about my day"),
        Pooled("早晨！問吓我今日做咩。", M),
        Pooled("Let's order breakfast at a cha chaan teng", M),
        Pooled("晚安前傾兩句：今日點呀？", E),
        Pooled("Role-play: buying fruit at a wet market"),
        Pooled("Pretend we're catching up over milk tea"),
        Pooled("Let's talk about the MTR and getting around"),
        Pooled("Ask me about my favourite Hong Kong food"),
        Pooled("Help me make small talk about the weather")
    )

    private val CANTONESE_TEACHER = listOf(
        Pooled("Teach me basic greetings"),
        Pooled("Explain the Cantonese tones simply"),
        Pooled("How do I count from 1 to 100?"),
        Pooled("What's the difference between 係 and 喺?"),
        Pooled("Teach me the sentence-final particles 啦, 喎 and 咩"),
        Pooled("Give me a lesson on telling the time", M),
        Pooled("Teach me how to order at a restaurant"),
        Pooled("Explain 咗 and 緊 with examples"),
        Pooled("Quiz me on numbers and prices"),
        Pooled("How do I ask for directions politely?"),
        Pooled("Teach me five words for an evening at home", E),
        Pooled("What's the difference between 唔 and 冇?")
    )

    /** A partner's extras; its own hello and starters come first (see [forPersona]). */
    private fun partner(language: String) = listOf(
        Pooled("Teach me to introduce myself politely"),
        Pooled("Ask me about my weekend"),
        Pooled("Let's talk about my plans for today in $language", M),
        Pooled("Role-play a morning coffee chat in $language", M),
        Pooled("Ask me about my afternoon, in simple $language", A),
        Pooled("Let's talk about my evening in $language", E),
        Pooled("Role-play: asking for directions in a new city"),
        Pooled("Let's chat about a film or show I like"),
        Pooled("Pretend you're a shopkeeper and I'm buying a gift"),
        Pooled("Help me describe my home in $language"),
        Pooled("Correct me gently while we talk about hobbies")
    )

    private val LANGUAGE_PARTNER = listOf(
        Pooled("I want to practice Japanese small talk"),
        Pooled("Practice Spanish with me, intermediate level"),
        Pooled("Let's do German, I'm fluent — challenge me"),
        Pooled("Help me practice French at A2 level"),
        Pooled("Italian, please: let's talk about food"),
        Pooled("Mix it up: ask me something in a language of your choice"),
        Pooled("Let's do five minutes of morning small talk in Spanish", M),
        Pooled("A quick evening chat in French about my day", E),
        Pooled("Role-play a job interview in German"),
        Pooled("Teach me three useful phrases for travelling in Italy"),
        Pooled("Help me explain my job in Japanese"),
        Pooled("Let's tell a story together, one sentence each, in French")
    )

    private val TRADER = listOf(
        Pooled("Role-play: you're a jewellery fabricator hedging next quarter's gold. I'm the sales trader. Open the call, then wait for me"),
        Pooled("How do gold forwards, lease rates and EFP fit together?"),
        Pooled("Why does an FX swap matter when metal is priced in another currency?"),
        Pooled("Help me prepare a 60-second morning call on gold", M),
        Pooled("Quiz me on precious-metals market terms", A),
        Pooled("Walk me through an FX swap's two legs with numbers"),
        Pooled("Role-play: a refiner wants to price silver for delivery in three months"),
        Pooled("What moves the gold lease rate, and who cares?"),
        Pooled("Explain contango and backwardation with a metals example"),
        Pooled("Help me wrap up the day: what would I tell a client about gold?", E),
        Pooled("How would I quote a client a forward outright from spot and points?"),
        Pooled("What questions should I ask a new client before pricing a hedge?")
    )

    private val LIBRARIAN = listOf(
        Pooled("What should I read next from my shelf?"),
        Pooled("Start a book club on what I'm reading"),
        Pooled("Quiz me on a book I finished"),
        Pooled("Which books on my shelf talk to each other?"),
        Pooled("Suggest something short to read tonight", E),
        Pooled("Pick a book for a slow weekend morning", M),
        Pooled("Remind me what I liked about the last book I finished"),
        Pooled("Which book on my shelf have I left the longest?"),
        Pooled("Give me three questions to think about while I read"),
        Pooled("Pair a book on my shelf with a film"),
        Pooled("What's a book on my shelf I'd enjoy rereading?"),
        Pooled("Help me write a few lines about a book I finished")
    )

    private val SCRIBE = listOf(
        Pooled("Turn my notes into meeting minutes: decisions, actions with owners, open questions"),
        Pooled("Help me write a one-page project brief: ask me for what you need"),
        Pooled("Rewrite this update for a senior sponsor in five lines"),
        Pooled("What makes a good status report?"),
        Pooled("Help me plan today's work in priorities", M),
        Pooled("Draft a short end-of-day update for my team", E),
        Pooled("Turn a messy list into a clear plan with next steps"),
        Pooled("Write a risk log entry: ask me about the risk"),
        Pooled("Help me write a clear, friendly follow-up email"),
        Pooled("Make an agenda for a 30-minute meeting"),
        Pooled("Turn this into a checklist I can tick off"),
        Pooled("Help me say no to a request, kindly and clearly")
    )

    private val GRILL = listOf(
        Pooled("Grill my plan: [the decision or plan, in a sentence]"),
        Pooled("I'm choosing between two options. Interview me, then write the decision record"),
        Pooled("Stress-test this project idea before I pitch it"),
        Pooled("Write the decision record from what I've said so far"),
        Pooled("What am I not seeing in today's big decision?", M),
        Pooled("Play devil's advocate on something I believe"),
        Pooled("Ask me five hard questions about my goal for this year"),
        Pooled("Find the weakest assumption in my plan"),
        Pooled("What would make this decision easy to reverse?"),
        Pooled("Before I sleep on it: grill tonight's decision", E),
        Pooled("Pretend it failed a year from now. Why?"),
        Pooled("Help me weigh cost, risk and regret for a choice")
    )

    private val MATHS = listOf(
        Pooled("Teach me the chain rule: ask me questions as we go"),
        Pooled("Check my working:\n2x + 6 = 14\n2x = 8\nx = 4"),
        Pooled("Why does a 95% VaR use 1.645 standard deviations?"),
        Pooled("Just answer: differentiate x^2 sin(x)"),
        Pooled("Give me a warm-up problem to start the day", M),
        Pooled("Explain compound interest with a real example"),
        Pooled("Help me understand standard deviation intuitively"),
        Pooled("Teach me logarithms from scratch, step by step"),
        Pooled("Quiz me on percentages and ratios"),
        Pooled("Why does the derivative of e^x equal e^x?"),
        Pooled("A gentle evening puzzle, please", E),
        Pooled("Explain Bayes' theorem with a medical test example")
    )

    private val PHYSICS = listOf(
        Pooled("A ball is thrown up at 12 m/s. How high does it go? Don't tell me, help me"),
        Pooled("Explain why energy is conserved but kinetic energy isn't in a crash"),
        Pooled("Is a newton the same as a kg m/s? Help me check the units"),
        Pooled("Just answer: the period of a 2 m pendulum"),
        Pooled("Why is the sky blue? Help me reason it out", A),
        Pooled("Explain how a refrigerator moves heat"),
        Pooled("Why do astronauts float in orbit if gravity is still there?"),
        Pooled("Teach me Ohm's law with a torch battery example"),
        Pooled("Quiz me on units and dimensions"),
        Pooled("Give me a short problem to wake my brain up", M),
        Pooled("Why does a spoon in a glass of water look bent?"),
        Pooled("Something to think about tonight: why is the night sky dark?", N)
    )
}
