package dev.rishi.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RulesTest {
    @Test fun kinds() {
        assertEquals(Kind.NONE, kindOf("com.spotify.music", "transport", true, false, false))
        assertEquals(Kind.LIVE, kindOf("in.swiggy.android", null, true, false, false))
        assertEquals(Kind.LIVE, kindOf("com.android.vending", "progress", true, true, false))
        assertEquals(Kind.LIVE, kindOf("com.samsung.android.dialer", "call", true, false, true))
        assertEquals(Kind.NONE, kindOf("android", "sys", true, false, false))
        assertEquals(Kind.MESSAGE, kindOf("com.whatsapp", "msg", false, false, false))
        assertEquals(Kind.MESSAGE, kindOf("org.thoughtcrime.securesms", null, false, false, false))
        assertEquals(Kind.MESSAGE, kindOf("com.instagram.android", "msg", false, false, false))
        assertEquals(Kind.POP, kindOf("com.instagram.android", "social", false, false, false))
        assertEquals(Kind.POP, kindOf("com.application.zomato", null, false, false, false))
    }

    @Test fun eta() {
        assertEquals("8 min", eta("Arriving in 8 mins"))
        assertEquals("12 min", eta("Rider is 12 minutes away"))
        assertEquals("1 min", eta("1 min to go"))
        assertNull(eta("Order placed"))
        assertNull(eta("Paid ₹500 to Mintu")) // "Mintu" must not match "min"
    }

    @Test fun hold() {
        assertEquals(6_000L, holdMs("ok"))
        assertEquals(14_000L, holdMs("x".repeat(500)))
    }

    @Test fun accentFallback() {
        assertEquals(0xFF1ED760.toInt(), accent("com.spotify.music", 0))
        assertEquals(0xFF123456.toInt(), accent("some.app", 0xFF123456.toInt()))
        assertEquals(0xFFFFFFFF.toInt(), accent("some.app", 0xFF000000.toInt()))
    }
}
