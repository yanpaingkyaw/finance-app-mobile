package com.ypk.financetracker.data.backup

import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupSerializer @Inject constructor() {

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = false
        encodeDefaults = true
        prettyPrint = true
    }

    fun encode(backup: BackupDto): String = json.encodeToString(BackupDto.serializer(), backup)

    fun decode(raw: String): BackupDto = json.decodeFromString(BackupDto.serializer(), raw)

    fun encodeData(data: BackupDataDto): String =
        json.encodeToString(BackupDataDto.serializer(), data)

    fun decodeData(raw: String): BackupDataDto =
        json.decodeFromString(BackupDataDto.serializer(), raw)
}
