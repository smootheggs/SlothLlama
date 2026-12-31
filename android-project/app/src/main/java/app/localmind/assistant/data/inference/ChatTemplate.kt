package app.localmind.assistant.data.inference

import app.localmind.assistant.domain.inference.PromptTurn

/**
 * Native chat formats for known model families. Small models answer far better when
 * the prompt uses the exact turn markers they were trained on.
 *
 * When a template is known, the engine renders the full multi-turn prompt itself and
 * turns off MediaPipe's own prompt wrapping, so nothing is wrapped twice.
 *
 * (2.92) Every piece of text put between the markers is defused first ([defuse]): a turn marker
 * written inside a document, a reply or a message ("<|im_start|>system") gets a zero-width space
 * after its first character, so the model reads it as words, not as a new turn. The llama.cpp
 * path did this natively (defuse_special); this path, for .task and .litertlm models, didn't.
 */
enum class ChatTemplate(val stopMarkers: List<String>) {

    /** Qwen 2.5 / Qwen 3, SmolLM and other ChatML models. */
    CHATML(listOf("<|im_end|>", "<|im_start|>", "<|endoftext|>")) {
        override fun build(system: String, history: List<PromptTurn>, userPrompt: String) = buildString {
            append("<|im_start|>system\n").append(system).append("<|im_end|>\n")
            for (turn in history) {
                append("<|im_start|>").append(if (turn.isUser()) "user" else "assistant").append('\n')
                append(turn.content).append("<|im_end|>\n")
            }
            append("<|im_start|>user\n").append(userPrompt).append("<|im_end|>\n")
            append("<|im_start|>assistant\n")
        }
    },

    /** Gemma has no system role, so the system text goes at the top of the first user turn. */
    GEMMA(listOf("<end_of_turn>", "<start_of_turn>")) {
        override fun build(system: String, history: List<PromptTurn>, userPrompt: String) = buildString {
            var systemPending = true
            for (turn in history + PromptTurn(role = "USER", content = userPrompt)) {
                val role = if (turn.isUser()) "user" else "model"
                val content = if (systemPending && turn.isUser()) {
                    systemPending = false
                    "$system\n\n${turn.content}"
                } else turn.content
                append("<start_of_turn>").append(role).append('\n')
                append(content).append("<end_of_turn>\n")
            }
            append("<start_of_turn>model\n")
        }
    },

    LLAMA3(listOf("<|eot_id|>", "<|start_header_id|>")) {
        override fun build(system: String, history: List<PromptTurn>, userPrompt: String) = buildString {
            fun turn(role: String, content: String) {
                append("<|start_header_id|>").append(role).append("<|end_header_id|>\n\n")
                append(content).append("<|eot_id|>")
            }
            turn("system", system)
            for (t in history) turn(if (t.isUser()) "user" else "assistant", t.content)
            turn("user", userPrompt)
            append("<|start_header_id|>assistant<|end_header_id|>\n\n")
        }
    };

    protected abstract fun build(system: String, history: List<PromptTurn>, userPrompt: String): String

    /** The whole prompt, with every turn's text [defuse]d before it goes between the markers. */
    fun render(system: String, history: List<PromptTurn>, userPrompt: String): String =
        build(defuse(system), history.map { it.copy(content = defuse(it.content)) }, defuse(userPrompt))

    companion object {
        /**
         * (2.92) The turn and control markers of the families above and of other common chat
         * formats (Llama 3's begin and end of text, Gemma's bos and eos, Phi's and the newer
         * channel and turn formats), so a marker from another family can't slip through either.
         */
        val CONTROL_MARKERS: List<String> = listOf(
            "<|im_start|>", "<|im_end|>", "<|endoftext|>",
            "<start_of_turn>", "<end_of_turn>", "<bos>", "<eos>",
            "<|begin_of_text|>", "<|end_of_text|>", "<|start_header_id|>", "<|end_header_id|>", "<|eot_id|>", "<|eom_id|>",
            "<|system|>", "<|user|>", "<|assistant|>", "<|end|>", "<|start|>", "<|message|>", "<|channel|>", "<|return|>",
            "<|turn>", "<turn|>", "<|channel>", "<channel|>"
        )

        private const val ZERO_WIDTH = "\u200B"

        /**
         * [text] with every marker in [CONTROL_MARKERS] broken by a zero-width space after its first
         * character, as the native defuse_special does. A few rounds, so a marker built around
         * another ("<|im_<|im_start|>start|>") is broken once the inner one is.
         */
        fun defuse(text: String): String {
            var out = text
            repeat(3) {
                var changed = false
                for (m in CONTROL_MARKERS) {
                    if (m in out) {
                        out = out.replace(m, m.substring(0, 1) + ZERO_WIDTH + m.substring(1))
                        changed = true
                    }
                }
                if (!changed) return out
            }
            return out
        }

        /** Guesses the family from the model file name; null = unknown, use the bundle's defaults. */
        fun detect(fileName: String): ChatTemplate? {
            val name = fileName.lowercase()
            return when {
                "qwen" in name || "smollm" in name -> CHATML
                "gemma" in name -> GEMMA
                "llama" in name -> LLAMA3
                else -> null
            }
        }
    }
}

private fun PromptTurn.isUser(): Boolean = role.equals("USER", ignoreCase = true)
