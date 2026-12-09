package com.miscuentas.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test fun formatsArgentinePesos() {
        assertEquals("$ 12.345", Money.format(1_234_500))
        assertEquals("$ 12.345,67", Money.format(1_234_567))
        assertEquals("$ 0", Money.format(0))
        assertEquals("$ 1.000.000,50", Money.format(100_000_050))
        assertEquals("-$ 50", Money.format(-5_000))
    }

    @Test fun parsesCommonInputs() {
        assertEquals(1_234_567L, Money.parse("$ 12.345,67"))
        assertEquals(1_234_567L, Money.parse("12345,67"))
        assertEquals(1_234_567L, Money.parse("12345.67"))
        assertEquals(1_234_567L, Money.parse("12,345.67"))
        assertEquals(150_000L, Money.parse("1.500"))
        assertEquals(150L, Money.parse("1,5"))
        assertEquals(150_000_000L, Money.parse("1.500.000"))
        assertEquals(2_000_00L, Money.parse("ARS 2000"))
        assertEquals(5_050L, Money.parse("50.5"))
        assertNull(Money.parse(""))
        assertNull(Money.parse("abc"))
    }

    @Test fun plainRoundTrip() {
        for (c in listOf(0L, 100L, 1_234_567L, 1_500_000L, 5L)) {
            assertEquals(c, Money.parse(Money.plain(c)))
        }
    }
}
