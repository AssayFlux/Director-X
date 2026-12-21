package com.directorx.editor.engine

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.io.OutputStream

fun readUtf8WithByteLimit(input: InputStream, maxBytes: Long): String {
    val buffer = ByteArrayOutputStream()
    copyWithLimit(input, buffer, maxBytes)
    val bytes = buffer.toByteArray()
    val content = if (
        bytes.size >= 3 &&
        bytes[0] == 0xEF.toByte() &&
        bytes[1] == 0xBB.toByte() &&
        bytes[2] == 0xBF.toByte()
    ) {
        bytes.copyOfRange(3, bytes.size)
    } else {
        bytes
    }
    return try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(content))
            .toString()
    } catch (error: CharacterCodingException) {
        throw IOException("Input is not valid UTF-8 text", error)
    }
}

fun copyWithLimit(
    input: InputStream,
    output: OutputStream,
    maxBytes: Long
): Long {
    require(maxBytes >= 0L) { "maxBytes must be non-negative" }

    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var totalBytes = 0L

    while (true) {
        val read = input.read(buffer)
        if (read == -1) break

        totalBytes += read
        if (totalBytes > maxBytes) {
            throw IOException("Input exceeds byte limit of $maxBytes")
        }

        output.write(buffer, 0, read)
    }

    return totalBytes
}
