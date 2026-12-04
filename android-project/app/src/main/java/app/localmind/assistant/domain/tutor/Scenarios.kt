package app.localmind.assistant.domain.tutor

/**
 * (1.92) Scenario practice: a short scene with a tutor playing the other person (a waiter, a
 * landlord, an interviewer), your corrections still marked ✏️ so the mistake log keeps them, and
 * "Finish" for a feedback card. The scene starts as a message you can read and edit before you
 * send it: nothing is hidden from you, and nothing is sent until you tap send.
 */
data class Scenario(
    val id: String,
    val title: String,
    /** Who you are and who the tutor plays. */
    val you: String,
    val them: String,
    /** What you're trying to get done. */
    val goal: String
)

/** A language to practise a scene in: its tutor, and the city the scene is set in. */
data class SceneLanguage(val code: String, val label: String, val personaId: String, val city: String)

object Scenarios {
    const val FINISH = "Finish"

    val LANGUAGES = listOf(
        SceneLanguage("zh", "Mandarin", "persona-mandarin-partner", "Beijing"),
        SceneLanguage("yue", "Cantonese", "persona-cantonese-partner", "Hong Kong"),
        SceneLanguage("ja", "Japanese", "persona-japanese-partner", "Tokyo"),
        SceneLanguage("fr", "French", "persona-french-partner", "Paris"),
        SceneLanguage("de", "German", "persona-german-partner", "Frankfurt"),
        SceneLanguage("es", "Spanish", "persona-spanish-partner", "Madrid"),
        SceneLanguage("it", "Italian", "persona-italian-partner", "Rome")
    )

    val ALL = listOf(
        Scenario("food", "Ordering food", "a customer at a busy local restaurant", "the waiter", "order two dishes and a drink, ask what's spicy, and pay"),
        Scenario("landlord", "A call with the landlord", "a tenant phoning about a broken water heater", "the landlord", "explain the problem and agree a day for the repair"),
        Scenario("interview", "A job interview", "a candidate for an operations role", "the interviewer", "introduce yourself, describe a past project, and ask one question about the team"),
        Scenario("directions", "Asking the way", "a visitor who is a little lost", "a passer-by", "find the nearest metro station and how long it takes to walk there"),
        Scenario("doctor", "At the doctor's", "a patient with a sore throat and a fever", "the doctor", "describe how you feel, since when, and understand what to take"),
        Scenario("market", "At the market", "a shopper buying fruit", "the stallholder", "ask prices, bargain politely, and buy three kinds of fruit"),
        Scenario("hotel", "Checking in", "a guest arriving at a hotel", "the receptionist", "check in, ask about breakfast, and ask for a quieter room"),
        Scenario("bank", "At the bank", "a customer opening an account", "the bank clerk", "say what account you need and what papers you have")
    )

    fun language(code: String): SceneLanguage = LANGUAGES.firstOrNull { it.code == code } ?: LANGUAGES.first()

    /**
     * The opening message for [s] in [l]: set the scene, keep turns short, keep correcting with ✏️,
     * and on "Finish", a feedback card. Written to the tutor in English so any level can read it.
     */
    fun opening(s: Scenario, l: SceneLanguage): String = """
        Let's practise a scene in ${l.label}, set in ${l.city}. I'm ${s.you}; you play ${s.them}. My goal: ${s.goal}.
        Stay in the role and speak ${l.label} at my level, in short turns, one or two sentences each, and wait for my answers.
        Keep correcting me as usual, with a "✏️" line when I make a mistake.
        When I write "$FINISH", step out of the scene and give me a short feedback card: one line on what went well, up to three things to fix (each as "Fix:" with the better way to say it), and five useful phrases from the scene with their meanings.
        Start the scene now with your first line.
    """.trimIndent()
}
