package com.doxaiz.netoptimizer.core.shizuku

import org.junit.Assert.*
import org.junit.Test
import java.io.Reader
import java.io.StringReader

class ShizukuStatusOutputTest {
    @Test fun acceptsShortOutputAndRejectsMoreThan512Characters() {
        val output = "Restrict background status: enabled\n"
        assertEquals(output, ShizukuStatusOutput.read(StringReader(output)))
        assertEquals("x".repeat(512), ShizukuStatusOutput.read(StringReader("x".repeat(512))))
        assertNull(ShizukuStatusOutput.read(StringReader("x".repeat(513))))
        assertEquals("", ShizukuStatusOutput.read(StringReader("")))
    }

    @Test fun readerThatDoesNotProgressIsUnknown() {
        val stalled = object : Reader() {
            override fun read(cbuf: CharArray, off: Int, len: Int) = 0
            override fun close() = Unit
        }
        assertNull(ShizukuStatusOutput.read(stalled))
    }
}
