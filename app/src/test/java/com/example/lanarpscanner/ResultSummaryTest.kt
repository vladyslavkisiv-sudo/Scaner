package com.example.lanarpscanner

import org.junit.Assert.assertEquals
import org.junit.Test

class ResultSummaryTest {
    @Test fun allVisible() = assertEquals("Всего устройств: 12", resultSummary(12, 12))
    @Test fun filtered() = assertEquals("Показано: 2 из 12", resultSummary(2, 12))
    @Test fun noMatches() = assertEquals("Показано: 0 из 12", resultSummary(0, 12))
}
