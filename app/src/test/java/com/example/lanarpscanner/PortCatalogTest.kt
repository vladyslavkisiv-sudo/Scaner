package com.example.lanarpscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortCatalogTest {

    @Test
    fun formatsKnownAndUnknownPorts() {
        assertEquals("SSH", PortCatalog.serviceName(22))
        assertEquals("22 · SSH", PortCatalog.formatPort(22))
        assertEquals("TCP", PortCatalog.serviceName(49999))
        assertEquals("49999", PortCatalog.formatPort(49999))
    }

    @Test
    fun buildsWebUrlsCorrectly() {
        assertTrue(PortCatalog.isWebPort(80))
        assertTrue(PortCatalog.isWebPort(443))
        assertTrue(PortCatalog.isWebPort(8443))
        assertFalse(PortCatalog.isWebPort(22))

        assertEquals("http://192.168.1.1", PortCatalog.webUrl("192.168.1.1", 80))
        assertEquals("https://192.168.1.1", PortCatalog.webUrl("192.168.1.1", 443))
        assertEquals("https://192.168.1.1:8443", PortCatalog.webUrl("192.168.1.1", 8443))
        assertEquals("http://192.168.1.1:8080", PortCatalog.webUrl("192.168.1.1", 8080))
    }
}
