package com.zeus.core.data.datastore

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.zeus.core.domain.model.ZeusSettings
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf

/**
 * True binary Protocol Buffers DataStore Serializer backed by kotlinx-serialization-protobuf.
 * Replaces SharedPreferences completely.
 */
@OptIn(ExperimentalSerializationApi::class)
object ZeusSettingsSerializer : Serializer<ZeusSettings> {
    override val defaultValue: ZeusSettings = ZeusSettings()

    override suspend fun readFrom(input: InputStream): ZeusSettings {
        val bytes = input.readBytes()
        if (bytes.isEmpty()) return defaultValue
        return try {
            ProtoBuf.decodeFromByteArray<ZeusSettings>(bytes)
        } catch (e: Exception) {
            throw CorruptionException("Cannot read ZeusSettings protobuf.", e)
        }
    }

    override suspend fun writeTo(t: ZeusSettings, output: OutputStream) {
        output.write(ProtoBuf.encodeToByteArray(t))
    }
}
