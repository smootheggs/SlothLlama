package app.localmind.assistant

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * (1.99) "Look up in Wikipedia" in the text-selection menu of other apps. It only forwards the
 * selected words to SlothLlama's Wikipedia, which opens the article of that name, or else shows
 * where the words are mentioned. Read from your Kiwix files; nothing goes online.
 */
class WikiLookupActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent?.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
        if (text.isNotEmpty()) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(MainActivity.ACTION_WIKI)
                    .putExtra(MainActivity.EXTRA_ASK_TEXT, text.take(MAX_CHARS))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
        finish()
    }

    private companion object {
        /** A title or a few words: more than this isn't something to look up. */
        const val MAX_CHARS = 200
    }
}
