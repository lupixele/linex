package com.linex.app.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.io.OutputStream
import java.io.Reader

/** One persistent shell per launch. Neither commands nor terminal output enter the diagnostic logs. */
class ShellSession internal constructor() {
    private val input = Channel<String>(capacity = 8)
    private val transcript = MutableStateFlow("")
    val output = transcript.asStateFlow()

    fun send(line: String): Boolean =
        line.length <= 8192 && '\u0000' !in line && input.trySend(line).isSuccess

    @Synchronized fun clear() { transcript.value = "" }

    @Synchronized private fun append(text: String) {
        transcript.value = (transcript.value + text).takeLast(32768)
    }

    internal fun attach(scope: CoroutineScope, stdin: OutputStream, stdout: Reader) {
        scope.launch {
            try {
                stdin.bufferedWriter().use { writer ->
                    for (line in input) {
                        append("\n$ $line\n")
                        writer.write(line)
                        writer.write("\n")
                        writer.flush()
                    }
                }
            } catch (_: IOException) {
                append("\nShell input closed.\n")
            } finally { input.close() }
        }
        scope.launch {
            try {
                stdout.use { reader ->
                    val chars = CharArray(4096)
                    while (true) {
                        val count = reader.read(chars)
                        if (count < 0) break
                        append(String(chars, 0, count))
                    }
                }
            } catch (_: IOException) {
                append("\nShell output closed.\n")
            } finally { input.close() }
        }
    }

    internal fun close() { input.close() }
}
