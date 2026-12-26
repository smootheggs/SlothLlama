package app.localmind.assistant.domain.study

/**
 * (2.68) The grammar words of each corner language: particles, pronouns, articles, the copula,
 * the commonest prepositions and conjunctions. They are on every line of every story, so counting
 * them makes any text look mostly known; coverage leaves them out unless "Count grammar words" is
 * on, and they are never listed as new words to learn. Chinese entries are given in both scripts
 * where the two differ; French ones as dictionary forms, folded (lower case, no accents) by
 * whoever compares them.
 */
object GrammarWords {
    val MANDARIN: Set<String> = setOf(
        "的", "了", "是", "在", "我", "你", "您", "他", "她", "它", "我们", "我們", "你们", "你們", "他们", "他們", "她们", "她們", "它们", "它們",
        "这", "這", "那", "这个", "這個", "那个", "那個", "这些", "這些", "那些", "也", "就", "都", "还", "還", "和", "与", "與", "而", "但", "但是",
        "不", "没", "沒", "没有", "沒有", "有", "吗", "嗎", "呢", "吧", "啊", "着", "著", "过", "過", "把", "被", "对", "對", "从", "從", "给", "給",
        "让", "讓", "为", "為", "以", "之", "其", "个", "個", "地", "得", "又", "或", "所", "自己", "因为", "因為", "所以", "如果", "虽然", "雖然"
    )

    val CANTONESE: Set<String> = setOf(
        "嘅", "咗", "係", "喺", "唔", "我", "你", "佢", "我哋", "你哋", "佢哋", "呢", "嗰", "呢個", "嗰個", "啲", "都", "就", "同", "冇", "有",
        "噉", "咁", "咩", "囉", "喎", "呀", "啦", "吖", "嘞", "㗎", "嘛", "個", "緊", "過", "畀", "俾", "被", "將", "而", "但", "但係", "或者",
        "因為", "所以", "如果", "雖然", "自己", "亦", "仲", "又", "的", "了", "是", "在"
    )

    /** (2.69) Japanese, as JMdict writes them (kana and kanji forms both): any form of an entry counts. */
    val JAPANESE: Set<String> = setOf(
        "です", "だ", "である", "ます", "する", "為る", "いる", "居る", "ある", "有る", "在る", "なる", "成る", "こと", "事", "もの", "物",
        "よう", "様", "ため", "為", "これ", "それ", "あれ", "この", "その", "あの", "ここ", "そこ", "あそこ", "私", "わたし", "彼", "彼女",
        "から", "まで", "より", "など", "という", "って", "ない", "無い", "また", "もう", "まだ", "でも", "しかし", "そして", "ので", "のに",
        "けど", "けれど", "けれども", "だけ", "ほど", "くらい", "ぐらい", "について", "による", "として", "において", "とか", "ところ", "所"
    )

    val FRENCH: Set<String> = setOf(
        "le", "la", "les", "un", "une", "des", "du", "de", "au", "aux", "et", "ou", "mais", "donc", "car", "que", "qui", "quoi", "dont", "ce", "cet",
        "cette", "ces", "se", "il", "elle", "ils", "elles", "on", "je", "me", "te", "nous", "vous", "lui", "leur", "leurs", "ne", "pas", "plus",
        "dans", "par", "pour", "sur", "avec", "sans", "sous", "chez", "entre", "vers", "son", "sa", "ses", "mon", "ma", "mes", "ton", "ta", "tes",
        "notre", "nos", "votre", "vos", "etre", "avoir", "cela", "ca", "tout", "tous", "toute", "toutes", "aussi", "comme", "tres", "si"
    )
}
