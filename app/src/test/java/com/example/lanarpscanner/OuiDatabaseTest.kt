package com.example.lanarpscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OuiDatabaseTest {

    @Test
    fun normalizesStandardAndCompactMacs() {
        assertEquals("AA:BB:CC:11:22:33", OuiDatabase.normalizeMac("aa-bb-cc-11-22-33"))
        assertEquals("AA:BB:CC:11:22:33", OuiDatabase.normalizeMac("aabbcc112233"))
        assertNull(OuiDatabase.normalizeMac("00:00:00:00:00:00"))
        assertNull(OuiDatabase.normalizeMac("FF:FF:FF:FF:FF:FF"))
        assertNull(OuiDatabase.normalizeMac("not-a-mac"))
    }

    @Test
    fun detectsLocallyAdministeredRandomizedMac() {
        assertTrue(OuiDatabase.isLocallyAdministered("02:11:22:33:44:55"))
        assertTrue(OuiDatabase.isLocallyAdministered("DA:A1:19:00:00:01"))
        assertFalse(OuiDatabase.isLocallyAdministered("00:0C:42:11:22:33"))
    }

    @Test
    fun resolvesKnownVendorsAndFallback() {
        assertEquals("MikroTik", OuiDatabase.lookupVendor("00:0c:42:aa:bb:cc"))
        assertEquals("Apple", OuiDatabase.lookupVendor("00:03:93:11:22:33"))
        assertEquals("Случайный MAC (приватность ОС)", OuiDatabase.lookupVendor("02:99:88:77:66:55"))
        assertEquals("Не определён", OuiDatabase.lookupVendor(null))
    }
}
