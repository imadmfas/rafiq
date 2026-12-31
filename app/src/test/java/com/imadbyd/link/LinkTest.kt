package com.imadbyd.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkTest {
    @Test
    fun aCarsCodeBringsItsKeyAndNameAcross() {
        val car = Pairing(Pairing.newKey(), "سيارة عماد", "192.168.1.209")
        val read = Pairing.parse(car.toUri())!!
        assertEquals(car.id(), read.id())
        assertEquals("سيارة عماد", read.name)
        assertEquals("192.168.1.209", read.host)
        assertNotEquals(car.id(), Pairing(Pairing.newKey(), "", "").id())
    }

    @Test
    fun otherCodesAreNotCars() {
        for (other in listOf("https://example.com", "imadbyd://add?k=12", "نص", "")) assertNull(Pairing.parse(other))
    }

    @Test
    fun onlyTheRightKeyAndDirectionOpenAMessage() {
        val key = Pairing.newKey()
        val sealed = Envelope.seal(key, Envelope.TO_CAR, "شغل المكيف")
        assertEquals("شغل المكيف", Envelope.open(key, Envelope.TO_CAR, sealed))
        assertNull(Envelope.open(key, Envelope.TO_PHONE, sealed))
        assertNull(Envelope.open(Pairing.newKey(), Envelope.TO_CAR, sealed))
        assertNull(Envelope.open(key, Envelope.TO_CAR, sealed.also { it[20] = (it[20].toInt() xor 1).toByte() }))
    }
}
