package com.linex.app.core

import java.io.ByteArrayOutputStream
import java.io.StringReader
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ShellSessionTest {
    @Test fun queuedCommandsAreWrittenInOrderAndClosedWithTheSession() {
        val shell = ShellSession()
        assertTrue(shell.send("cd /root"))
        assertTrue(shell.send("echo hello"))
        assertFalse(shell.send("bad\u0000command"))
        assertFalse(shell.send("x".repeat(8193)))
        shell.close()
        assertFalse(shell.send("extra"))
        val stdin = ByteArrayOutputStream()
        runBlocking { shell.attach(this, stdin, StringReader("hello\n")) }
        assertEquals("cd /root\necho hello\n", stdin.toString().replace("\r\n", "\n"))
        assertTrue(shell.output.value.endsWith("hello\n"))
    }

    @Test fun outputIsBoundedAndHandlesPromptsWithoutNewlines() {
        val shell = ShellSession()
        runBlocking { shell.attach(this, ByteArrayOutputStream(), StringReader("x".repeat(100000) + "Continue? ")) }
        assertEquals(32768, shell.output.value.length)
        assertTrue(shell.output.value.endsWith("Continue? "))
        shell.clear()
        assertEquals("", shell.output.value)
    }
}
