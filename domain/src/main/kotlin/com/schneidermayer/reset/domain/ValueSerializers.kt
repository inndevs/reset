package com.schneidermayer.reset.domain

import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

internal abstract class StringSerializer<T : Any>(name: String, private val parse: (String) -> T) : KSerializer<T> {
    override val descriptor = PrimitiveSerialDescriptor(name, PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: T) = encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): T = parse(decoder.decodeString())
}

/** Rejects ids that UUID.fromString would silently accept in a non-canonical form. */
internal object UuidSerializer : StringSerializer<UUID>("UUID", { text ->
    UUID.fromString(text).also { require(text.equals(it.toString(), ignoreCase = true)) }
})

internal object InstantSerializer : StringSerializer<Instant>("Instant", { Instant.parse(it) })

internal object DecimalSerializer : StringSerializer<BigDecimal>("Decimal", { it.toBigDecimal() })

internal object DurationSerializer : StringSerializer<Duration>("Duration", { Duration.parse(it) })
