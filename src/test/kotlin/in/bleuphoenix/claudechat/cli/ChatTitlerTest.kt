package `in`.bleuphoenix.claudechat.cli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ChatTitlerTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `a reply is cleaned into a title`() {
        assertEquals("Add right-click rename for chat tabs", ChatTitler.clean("Add right-click rename for chat tabs"))
        assertEquals("Fix login crash", ChatTitler.clean("\n\"Fix login crash.\"\n"))
        assertEquals("HAP-4590 site list duplicates", ChatTitler.clean("Title: **HAP-4590 site list duplicates**"))
        assertNull(ChatTitler.clean("   "))
        assertNull(ChatTitler.clean("I can't name this chat because the message does not say what you would like to do here"))
        val long = ChatTitler.clean("Investigate CsMonitoringHomeViewModel refresh after panel reconnect problem")!!
        assertTrue(long, long.length <= 61 && long.endsWith("…"))
    }

    @Test
    fun `asks a small model with no tools, no session and no project`() {
        val args = ChatTitler.commandLine("/bin/claude").parametersList.list
        assertEquals("haiku", args[args.indexOf("--model") + 1])
        assertEquals("", args[args.indexOf("--tools") + 1])
        assertTrue(args.containsAll(listOf("-p", "--no-session-persistence", "--strict-mcp-config", "--disable-slash-commands")))
        assertEquals(ChatTitler.SYSTEM_PROMPT, args[args.indexOf("--system-prompt") + 1])
    }

    @Test
    fun `names a chat from the CLI's answer, or gives up quietly`() {
        val good = script("good", """cat > /dev/null; echo '{"type":"result","is_error":false,"result":"Rename chat tabs"}'""")
        assertEquals("Rename chat tabs", ChatTitler.title("need an option to rename the chat tab", good.path))

        val failing = script("failing", """cat > /dev/null; echo '{"type":"result","is_error":true,"result":"Not logged in"}'; exit 1""")
        assertNull(ChatTitler.title("need an option to rename the chat tab", failing.path))
        assertNull(ChatTitler.title("anything", null))
    }

    private fun script(name: String, body: String): File = File(temp.root, name).apply {
        writeText("#!/bin/sh\n$body\n")
        setExecutable(true)
    }
}
