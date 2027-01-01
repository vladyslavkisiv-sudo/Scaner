package com.example.lanarpscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InputValidationTest {

    @Test
    fun validHostsAccepted() {
        assertTrue(InputValidation.isValidHost("192.168.1.1"))
        assertTrue(InputValidation.isValidHost("10.0.0.254"))
        assertTrue(InputValidation.isValidHost("google.com"))
        assertTrue(InputValidation.isValidHost("my-router.local"))
        assertTrue(InputValidation.isValidHost("::1"))
        assertTrue(InputValidation.isValidHost("fe80::1"))
    }

    @Test
    fun invalidAndFlagInjectionHostsRejected() {
        assertFalse(InputValidation.isValidHost(""))
        assertFalse(InputValidation.isValidHost("   "))
        assertFalse(InputValidation.isValidHost("-f"))
        assertFalse(InputValidation.isValidHost("-i 0.1 192.168.1.1"))
        assertFalse(InputValidation.isValidHost("192.168.1.999"))
        assertFalse(InputValidation.isValidHost("host; rm -rf /"))
        assertFalse(InputValidation.isValidHost("example.com/path"))
        assertFalse(InputValidation.isValidHost(":: bad"))
    }

    @Test
    fun portRangeValidationWorks() {
        assertTrue(InputValidation.isValidPort(22))
        assertTrue(InputValidation.isValidPort(65535))
        assertFalse(InputValidation.isValidPort(0))
        assertFalse(InputValidation.isValidPort(70000))
        assertFalse(InputValidation.isValidPort(null))

        assertTrue(InputValidation.isValidPortRange(1, 1024))
        assertTrue(InputValidation.isValidPortRange(22, 22))
        assertFalse(InputValidation.isValidPortRange(1024, 1))
        assertFalse(InputValidation.isValidPortRange(0, 80))
        assertFalse(InputValidation.isValidPortRange(80, 70000))
    }

    @Test
    fun ssdpLocationRequiresExactSenderHostAndHttpScheme() {
        assertTrue(InputValidation.isAllowedSsdpLocation("http://192.168.1.1:49152/desc.xml", "192.168.1.1"))
        assertTrue(InputValidation.isAllowedSsdpLocation("http://192.168.1.50/rootDesc.xml", "192.168.1.50"))
        assertFalse(InputValidation.isAllowedSsdpLocation("http://evil.example.com/desc.xml", "192.168.1.1"))
        assertFalse(InputValidation.isAllowedSsdpLocation("http://192.168.1.2/desc.xml", "192.168.1.1"))
        assertFalse(InputValidation.isAllowedSsdpLocation("https://192.168.1.1/desc.xml", "192.168.1.1"))
        assertFalse(InputValidation.isAllowedSsdpLocation("file:///etc/passwd", "192.168.1.1"))
    }

    @Test
    fun resultSummaryFormatsCounts() {
        assertEquals("Всего устройств: 12", InputValidation.resultSummary(12, 12))
        assertEquals("Показано: 2 из 12", InputValidation.resultSummary(2, 12))
        assertEquals("Показано: 0 из 12", InputValidation.resultSummary(0, 12))
    }

    @Test
    fun ansiStripAndTerminalBufferAppendCleanly() {
        val raw = "\u001B[01;32muser@host\u001B[00m:\u001B[01;34m~\u001B[00m$ "
        assertEquals("user@host:~$ ", InputValidation.stripAnsi(raw))

        val lines1 = InputValidation.appendTerminalChunk(emptyList(), raw)
        assertEquals(listOf("user@host:~$ "), lines1)

        val lines2 = InputValidation.appendTerminalChunk(lines1, "ls\r\nfile1.txt\r\nuser@host:~$ ")
        assertEquals(listOf("user@host:~$ ls", "file1.txt", "user@host:~$ "), lines2)
    }
}
