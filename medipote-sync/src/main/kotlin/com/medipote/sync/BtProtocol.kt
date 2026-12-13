package com.medipote.sync

import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * The direct Bluetooth link between the phone and the watch (RFCOMM), for watches that cannot be
 * linked through Google's data layer. No server, no Internet: the watch opens a short connection
 * to the phone, says hello, hands over what was done on the wrist, and receives the current state.
 *
 * One exchange = a request (watch → phone) then a response (phone → watch), each a list of frames
 * ending with [BtProtocol.END]. A frame is: one type byte, a 4-byte big-endian length, the payload.
 */
object BtProtocol {
    /** The service the phone listens on. Fixed, so the watch finds it without any pairing code. */
    val SERVICE_UUID: UUID = UUID.fromString("6d3d1f0a-5b0e-4c1f-9a53-4d65646950f1")
    const val SERVICE_NAME = "MédiPote"

    const val HELLO: Byte = 'H'.code.toByte()
    const val ACTION: Byte = 'A'.code.toByte()
    const val SNAPSHOT: Byte = 'S'.code.toByte()
    const val PET: Byte = 'P'.code.toByte()
    const val ACK: Byte = 'K'.code.toByte()
    const val END: Byte = 'E'.code.toByte()

    /** A snapshot or a picture of the companion is far below this; anything bigger is refused. */
    const val MAX_FRAME = 2 * 1024 * 1024

    class Frame(val type: Byte, val payload: ByteArray) {
        val text: String get() = payload.toString(Charsets.UTF_8)
    }

    fun write(out: OutputStream, type: Byte, payload: ByteArray = ByteArray(0)) {
        require(payload.size <= MAX_FRAME) { "frame too large" }
        val n = payload.size
        out.write(byteArrayOf(type, (n ushr 24).toByte(), (n ushr 16).toByte(), (n ushr 8).toByte(), n.toByte()))
        out.write(payload)
    }

    fun write(out: OutputStream, type: Byte, text: String) = write(out, type, text.toByteArray(Charsets.UTF_8))

    /** The next frame; throws [EOFException] when the other side closed, [IOException] when it sends nonsense. */
    fun read(input: InputStream): Frame {
        val data = DataInputStream(input)
        val type = data.readByte()
        val n = data.readInt()
        if (n < 0 || n > MAX_FRAME) throw IOException("bad frame length $n")
        val payload = ByteArray(n)
        data.readFully(payload)
        return Frame(type, payload)
    }
}

/** What the phone does with what the watch says. */
interface BtPhoneHandler {
    /** The watch said hello: [hello] is its payload char (see [WatchSync.HELLO_REMINDERS]). */
    fun onHello(hello: Char)

    /** Records an action; false when it was already known. Either way the watch can forget it. */
    fun onAction(action: WatchAction): Boolean

    /** The current state to hand to the watch, null when there is none yet. */
    fun snapshotJson(): String?

    fun petPng(): ByteArray?
}

/** What the watch does with what the phone says. */
interface BtWatchSink {
    fun onSnapshot(json: String)
    fun onPet(png: ByteArray)

    /** The phone recorded this action. */
    fun onConfirmed(actionId: String)
}

object BtPhoneSide {
    /** Answers one request read from [input], writing the response to [output]. Returns the number of actions handled. */
    fun serve(input: InputStream, output: OutputStream, handler: BtPhoneHandler): Int {
        var handled = 0
        val acks = ArrayList<String>()
        while (true) {
            val frame = BtProtocol.read(input)
            when (frame.type) {
                BtProtocol.HELLO -> handler.onHello(frame.payload.firstOrNull()?.toInt()?.toChar() ?: '0')
                BtProtocol.ACTION -> {
                    val action = WatchSync.decodeAction(frame.text)
                    if (action != null) {
                        runCatching { handler.onAction(action) }.onSuccess { acks += action.id; handled++ }
                    }
                }
                BtProtocol.END -> break
                // Anything unknown is ignored: a newer watch can say more than this phone understands.
            }
        }
        acks.forEach { BtProtocol.write(output, BtProtocol.ACK, it) }
        handler.snapshotJson()?.let { BtProtocol.write(output, BtProtocol.SNAPSHOT, it) }
        handler.petPng()?.let { BtProtocol.write(output, BtProtocol.PET, it) }
        BtProtocol.write(output, BtProtocol.END)
        output.flush()
        return handled
    }
}

object BtWatchSide {
    /** Writes the request: hello, then every action still waiting for the phone. */
    fun request(output: OutputStream, hello: Char, pending: List<WatchAction>) {
        BtProtocol.write(output, BtProtocol.HELLO, byteArrayOf(hello.code.toByte()))
        pending.forEach { BtProtocol.write(output, BtProtocol.ACTION, WatchSync.encode(it)) }
        BtProtocol.write(output, BtProtocol.END)
        output.flush()
    }

    /** Reads the response; returns true when it was complete (ended by [BtProtocol.END]). */
    fun readResponse(input: InputStream, sink: BtWatchSink): Boolean {
        while (true) {
            val frame = try {
                BtProtocol.read(input)
            } catch (_: EOFException) {
                return false
            }
            when (frame.type) {
                BtProtocol.ACK -> sink.onConfirmed(frame.text)
                BtProtocol.SNAPSHOT -> sink.onSnapshot(frame.text)
                BtProtocol.PET -> sink.onPet(frame.payload)
                BtProtocol.END -> return true
            }
        }
    }
}
