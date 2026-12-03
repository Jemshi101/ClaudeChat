package `in`.bleuphoenix.claudechat.cli

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.openapi.diagnostic.logger
import `in`.bleuphoenix.claudechat.edit.InlineEditRunner
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * Names a chat from its first message, as the terminal does: the CLI writes its own titles (`ai-title`) only in
 * interactive sessions, not in the stream-json ones the chat runs. A one-shot `claude -p` on a small model, with no
 * tools, no session and no project instructions, so it's quick and cheap.
 */
object ChatTitler {

    private val LOG = logger<ChatTitler>()

    const val MODEL = "haiku"
    private const val TIMEOUT_SECONDS = 45L
    private const val MAX_MESSAGE_CHARS = 2_000
    private const val MAX_TITLE_CHARS = 60

    const val SYSTEM_PROMPT =
        "You name chats between a developer and a coding assistant. Reply with only the title: 2 to 6 words in " +
            "sentence case that say what the developer wants done, keeping names of files, classes, tickets or " +
            "features. No quotes, no markdown, no full stop."

    fun prompt(message: String): String =
        "Name this chat from the developer's first message:\n\n" + message.trim().take(MAX_MESSAGE_CHARS)

    fun commandLine(executable: String): GeneralCommandLine =
        // Run outside the project so no CLAUDE.md is read: only the message matters for a name.
        InlineEditRunner.commandLine(executable, System.getProperty("java.io.tmpdir"), MODEL)
            .withParameters("--system-prompt", SYSTEM_PROMPT, "--disable-slash-commands")

    /** A title from the model's [reply], or null when it isn't one (empty, an error, a whole paragraph). */
    fun clean(reply: String): String? {
        val line = reply.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        val title = line
            .removePrefix("Title:").removePrefix("title:")
            .trim()
            .trim('"', '\'', '`', '*', '#', ' ', '“', '”')
            .trimEnd('.', '!', ':', ';', ',')
            .replace(Regex("\\s+"), " ")
            .trim()
        if (title.isEmpty() || title.split(' ').size > 12) return null
        return if (title.length <= MAX_TITLE_CHARS) title else title.take(MAX_TITLE_CHARS).substringBeforeLast(' ') + "…"
    }

    /** A name for a chat that starts with [message], or null when Claude couldn't give one. Blocks; call off the EDT. */
    fun title(message: String, executable: String? = ClaudeCli.findExecutable()): String? {
        if (executable == null || message.isBlank()) return null
        return runCatching {
            val process = commandLine(executable).createProcess()
            try {
                process.outputStream.use { it.write(prompt(message).toByteArray(StandardCharsets.UTF_8)) }
                val output = StringBuilder()
                val reader = Thread {
                    process.inputStream.bufferedReader(StandardCharsets.UTF_8).use { output.append(it.readText()) }
                }.apply { isDaemon = true; start() }
                if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) return null
                reader.join(2_000)
                val stderr = process.errorStream.bufferedReader().readText()
                clean(InlineEditRunner.reply(output.toString(), process.exitValue(), stderr, "No title"))
            } finally {
                if (process.isAlive) process.destroy()
            }
        }.onFailure { LOG.info("Couldn't name the chat: ${it.message}") }.getOrNull()
    }
}
