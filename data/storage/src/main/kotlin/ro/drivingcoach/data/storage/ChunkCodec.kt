package ro.drivingcoach.data.storage

import ro.drivingcoach.core.domain.DrivingEvent
import ro.drivingcoach.core.domain.EventType
import ro.drivingcoach.core.domain.GapReason
import ro.drivingcoach.core.domain.MissingReason
import ro.drivingcoach.core.domain.Observation
import ro.drivingcoach.core.domain.Origin
import ro.drivingcoach.core.domain.Reading
import ro.drivingcoach.core.domain.Signal
import ro.drivingcoach.core.domain.Telemetry
import ro.drivingcoach.core.domain.Tick
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest

// Encoding 1. Sequence is the checkpoint's firstSequence plus the zero-based record index.
// The original sensor/receive tick and optional send tick preserve latency without clock conversion.
object ChunkCodec {
    const val VERSION = 1

    private fun bytes(write: DataOutputStream.() -> Unit): ByteArray =
        ByteArrayOutputStream().also { DataOutputStream(it).use(write) }.toByteArray()

    fun encode(rows: List<Observation>) =
        bytes {
            require(rows.size <= 1025)
            writeInt(rows.size)
            for (row in rows) {
                writeUTF(row.source)
                writeLong(row.sent?.nanos ?: -1)
                writeUTF(row.ecuAlias.orEmpty())
                writeUTF(row.quality.orEmpty())
                writeLong(row.telemetry.at.nanos)
                when (val item = row.telemetry) {
                    is Telemetry.Gap -> {
                        writeBoolean(true)
                        writeUTF(item.reason.name)
                        writeLong(item.dropped)
                    }
                    is Telemetry.Sample -> {
                        writeBoolean(false)
                        writeUTF(item.signal.name)
                        writeUTF(item.signal.unit)
                        writeUTF(item.origin.name)
                        writeBoolean(item.reading is Reading.Measured)
                        when (val reading = item.reading) {
                            is Reading.Measured -> writeDouble(reading.value)
                            is Reading.Missing -> writeUTF(reading.reason.name)
                        }
                    }
                }
            }
        }

    fun decode(chunk: ChunkEntity): List<Observation> {
        require(chunk.encoding == VERSION && chunk.payload.size <= 524288)
        return DataInputStream(ByteArrayInputStream(chunk.payload)).use {
            with(it) {
                val count = readInt()
                require(count in 0..1025)
                List(count) {
                    val source = readUTF()
                    val sent = readLong().takeUnless { it == -1L }?.let(::Tick)
                    val ecu = readUTF().ifEmpty { null }
                    val quality = readUTF().ifEmpty { null }
                    val at = Tick(readLong())
                    val item =
                        if (readBoolean()) {
                            Telemetry.Gap(at, GapReason.valueOf(readUTF()), readLong())
                        } else {
                            val signal = Signal.valueOf(readUTF())
                            require(signal.unit == readUTF())
                            val origin = Origin.valueOf(readUTF())
                            val reading =
                                if (readBoolean()) {
                                    Reading.Measured(
                                        readDouble(),
                                    )
                                } else {
                                    Reading.Missing(MissingReason.valueOf(readUTF()))
                                }
                            Telemetry.Sample(at, signal, origin, reading)
                        }
                    Observation(source, item, sent, ecu, quality)
                }.also { require(available() == 0) }
            }
        }
    }

    fun evidence(event: DrivingEvent) =
        bytes {
            require(event.id.length <= 128)
            writeInt(VERSION)
            writeUTF(event.id)
            writeUTF(event.type.name)
            writeLong(event.startNanos)
            writeLong(event.endNanos)
            writeDouble(event.peak)
            writeDouble(event.peakSpeedKmh)
            writeDouble(event.minSpeedKmh)
            writeBoolean(event.highIntensity)
            writeInt(event.mergedEpisodes)
        }

    fun decodeEvent(row: EventEntity): DrivingEvent =
        DataInputStream(ByteArrayInputStream(row.evidence)).use { input ->
            with(input) {
                require(readInt() == VERSION)
                DrivingEvent(
                    readUTF(),
                    EventType.valueOf(readUTF()),
                    readLong(),
                    readLong(),
                    readDouble(),
                    readDouble(),
                    readDouble(),
                    readBoolean(),
                    readInt(),
                ).also { require(available() == 0) }
            }
        }

    fun checksum(
        cursor: CheckpointEntity,
        chunk: ChunkEntity,
        gaps: List<GapEntity>,
        events: List<EventEntity>,
    ): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(
            bytes {
                writeUTF(cursor.tripId)
                writeLong(cursor.segment)
                writeLong(cursor.batch)
                writeLong(cursor.atNanos)
                writeLong(cursor.firstSequence)
                writeLong(cursor.nextSequence)
                writeLong(cursor.measured)
                writeLong(cursor.missing)
                writeLong(cursor.dropped)
                writeLong(cursor.eventCount)
                writeInt(chunk.encoding)
                writeInt(gaps.size)
                for (gap in gaps) {
                    writeInt(gap.position)
                    writeUTF(gap.source)
                    writeLong(gap.fromNanos)
                    writeLong(gap.untilNanos ?: -1)
                    writeUTF(gap.reason)
                    writeLong(gap.dropped ?: -1)
                    writeBoolean(gap.uncertain)
                }
                writeInt(events.size)
                for (event in events) {
                    writeInt(event.position)
                    writeInt(event.evidence.size)
                    write(event.evidence)
                }
            },
        )
        return digest.digest(chunk.payload)
    }
}
