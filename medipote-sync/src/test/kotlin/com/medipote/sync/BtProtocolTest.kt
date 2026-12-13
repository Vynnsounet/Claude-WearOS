package com.medipote.sync

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BtProtocolTest {
    private class Phone(var known: Set<String> = emptySet()) : BtPhoneHandler {
        val hellos = mutableListOf<Char>()
        val actions = mutableListOf<WatchAction>()
        var snapshot: String? = "{\"state\":1}"
        var pet: ByteArray? = byteArrayOf(1, 2, 3)
        var failOn: String? = null
        override fun onHello(hello: Char) { hellos += hello }
        override fun onAction(action: WatchAction): Boolean {
            if (action.id == failOn) error("disk full")
            actions += action
            return action.id !in known
        }
        override fun snapshotJson() = snapshot
        override fun petPng() = pet
    }

    private class Watch : BtWatchSink {
        var snapshot: String? = null
        var pet: ByteArray? = null
        val confirmed = mutableListOf<String>()
        override fun onSnapshot(json: String) { snapshot = json }
        override fun onPet(png: ByteArray) { pet = png }
        override fun onConfirmed(actionId: String) { confirmed += actionId }
    }

    private fun action(id: String) = WatchAction(id, WatchAction.WATER, "2026-11-12T08:00:00", value = 1.0)

    private fun exchange(phone: Phone, watch: Watch, hello: Char, pending: List<WatchAction>): Boolean {
        val request = ByteArrayOutputStream().also { BtWatchSide.request(it, hello, pending) }.toByteArray()
        val response = ByteArrayOutputStream()
        BtPhoneSide.serve(ByteArrayInputStream(request), response, phone)
        return BtWatchSide.readResponse(ByteArrayInputStream(response.toByteArray()), watch)
    }

    @Test
    fun `a whole exchange hands over the actions, and gives back the state and the picture`() {
        val phone = Phone()
        val watch = Watch()
        assertTrue(exchange(phone, watch, WatchSync.HELLO_REMINDERS_EXTRA, listOf(action("a"), action("b"))))
        assertEquals(listOf(WatchSync.HELLO_REMINDERS_EXTRA), phone.hellos)
        assertEquals(listOf("a", "b"), phone.actions.map { it.id })
        assertEquals(listOf("a", "b"), watch.confirmed)
        assertEquals("{\"state\":1}", watch.snapshot)
        assertArrayEquals(byteArrayOf(1, 2, 3), watch.pet)
    }

    @Test
    fun `an action the phone already knew is still confirmed so the watch stops sending it`() {
        val phone = Phone(known = setOf("a"))
        val watch = Watch()
        exchange(phone, watch, '1', listOf(action("a")))
        assertEquals(listOf("a"), watch.confirmed)
    }

    @Test
    fun `an action the phone could not record is not confirmed, so it is sent again next time`() {
        val phone = Phone().apply { failOn = "b" }
        val watch = Watch()
        exchange(phone, watch, '1', listOf(action("a"), action("b")))
        assertEquals(listOf("a"), watch.confirmed)
    }

    @Test
    fun `without anything to say the watch still gets the state`() {
        val watch = Watch()
        assertTrue(exchange(Phone(), watch, '0', emptyList()))
        assertEquals("{\"state\":1}", watch.snapshot)
    }

    @Test
    fun `a phone with no state yet sends no state`() {
        val watch = Watch()
        assertTrue(exchange(Phone().apply { snapshot = null; pet = null }, watch, '0', emptyList()))
        assertNull(watch.snapshot)
        assertNull(watch.pet)
    }

    @Test
    fun `a response cut short is reported as incomplete`() {
        val watch = Watch()
        val response = ByteArrayOutputStream().also {
            BtProtocol.write(it, BtProtocol.SNAPSHOT, "{}")
        }.toByteArray()
        assertFalse(BtWatchSide.readResponse(ByteArrayInputStream(response), watch))
    }

    @Test
    fun `frames the phone does not know are ignored`() {
        val phone = Phone()
        val request = ByteArrayOutputStream().also {
            BtProtocol.write(it, 'Z'.code.toByte(), "from the future")
            BtWatchSide.request(it, '1', listOf(action("a")))
        }.toByteArray()
        BtPhoneSide.serve(ByteArrayInputStream(request), ByteArrayOutputStream(), phone)
        assertEquals(1, phone.actions.size)
    }

    @Test
    fun `nonsense lengths are refused`() {
        val bad = byteArrayOf('S'.code.toByte(), 0x7f, 0, 0, 0)
        try {
            BtProtocol.read(ByteArrayInputStream(bad))
            fail("should refuse")
        } catch (_: IOException) {
        }
        val negative = byteArrayOf('S'.code.toByte(), -1, -1, -1, -1)
        try {
            BtProtocol.read(ByteArrayInputStream(negative))
            fail("should refuse")
        } catch (_: IOException) {
        }
    }

    @Test
    fun `a large picture goes through whole`() {
        val phone = Phone().apply { pet = ByteArray(300_000) { (it % 251).toByte() } }
        val watch = Watch()
        exchange(phone, watch, '0', emptyList())
        assertArrayEquals(phone.pet, watch.pet)
    }
}
