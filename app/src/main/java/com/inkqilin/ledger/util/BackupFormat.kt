package com.inkqilin.ledger.util

import org.json.JSONObject
import java.security.MessageDigest

/** 备份包条目命名与格式常量。纯 JVM，可单元测试。 */
object BackupEntries {
    const val DATABASE = "ledger_database"
    const val DATABASE_WAL = "ledger_database-wal"
    const val SETTINGS = "app_settings.json"
    const val SECRETS = "app_secrets.json"
    const val MANIFEST = "backup_manifest.json"
    const val ALBUM_PREFIX = "album_photos/"
    const val HOME_BACKGROUND_PREFIX = "home_background/"
    const val HOME_BACKGROUND_FILE_PREFIX = "home_bg_image"

    /** 只接受单层文件名，阻断 zip-slip 与目录条目混入。 */
    fun isPlainFileName(name: String): Boolean =
        name.isNotEmpty() && name != "." && name != ".." &&
            !name.contains('/') && !name.contains('\\') && !name.contains('\u0000')

    fun albumEntryName(fileName: String): String = ALBUM_PREFIX + fileName

    fun homeBackgroundEntryName(fileName: String): String = HOME_BACKGROUND_PREFIX + fileName

    fun isAlbumEntry(name: String): Boolean =
        name.startsWith(ALBUM_PREFIX) && isPlainFileName(name.removePrefix(ALBUM_PREFIX))

    fun isHomeBackgroundEntry(name: String): Boolean {
        if (!name.startsWith(HOME_BACKGROUND_PREFIX)) return false
        val fileName = name.removePrefix(HOME_BACKGROUND_PREFIX)
        return isPlainFileName(fileName) &&
            (fileName == HOME_BACKGROUND_FILE_PREFIX || fileName.startsWith(HOME_BACKGROUND_FILE_PREFIX + "_"))
    }

    /** 新格式包内允许的条目（清单自身单独校验）。 */
    fun isKnownPayloadEntry(name: String): Boolean =
        name == DATABASE || name == DATABASE_WAL || name == SETTINGS || name == SECRETS ||
            isAlbumEntry(name) || isHomeBackgroundEntry(name)
}

data class BackupEntryInfo(val size: Long, val sha256: String)

/**
 * v2 备份清单：记录包内每个条目的长度与 SHA-256，恢复前逐项校验。
 * 旧版（v1）备份没有清单，仍按兼容路径恢复。
 */
data class BackupManifest(
    val formatVersion: Int,
    val createdAt: Long,
    val appVersionName: String,
    val appVersionCode: Long,
    val databaseVersion: Int,
    val encrypted: Boolean,
    val secretsIncluded: Boolean,
    val entries: Map<String, BackupEntryInfo>
) {
    fun encode(): String {
        val entryObject = JSONObject()
        entries.toSortedMap().forEach { (name, info) ->
            entryObject.put(name, JSONObject().put("size", info.size).put("sha256", info.sha256))
        }
        return JSONObject()
            .put("formatVersion", formatVersion)
            .put("createdAt", createdAt)
            .put("appVersionName", appVersionName)
            .put("appVersionCode", appVersionCode)
            .put("databaseVersion", databaseVersion)
            .put("encrypted", encrypted)
            .put("secretsIncluded", secretsIncluded)
            .put("entries", entryObject)
            .toString()
    }

    companion object {
        const val CURRENT_FORMAT_VERSION = 2

        fun decode(raw: String): BackupManifest {
            val json = JSONObject(raw)
            val version = json.getInt("formatVersion")
            require(version >= 1) { "备份清单版本无效" }
            val entriesJson = json.getJSONObject("entries")
            val entries = linkedMapOf<String, BackupEntryInfo>()
            val names = entriesJson.keys()
            while (names.hasNext()) {
                val name = names.next()
                val item = entriesJson.getJSONObject(name)
                val size = item.getLong("size")
                val sha256 = item.getString("sha256")
                require(size >= 0L) { "备份清单条目长度无效：$name" }
                require(sha256.length == 64) { "备份清单摘要无效：$name" }
                entries[name] = BackupEntryInfo(size, sha256.lowercase())
            }
            return BackupManifest(
                formatVersion = version,
                createdAt = json.optLong("createdAt", 0L),
                appVersionName = json.optString("appVersionName", ""),
                appVersionCode = json.optLong("appVersionCode", 0L),
                databaseVersion = json.optInt("databaseVersion", 0),
                encrypted = json.optBoolean("encrypted", false),
                secretsIncluded = json.optBoolean("secretsIncluded", false),
                entries = entries
            )
        }
    }
}

object BackupDigest {
    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val value = b.toInt() and 0xff
            sb.append(HEX[value ushr 4]).append(HEX[value and 0x0f])
        }
        return sb.toString()
    }

    private const val HEX = "0123456789abcdef"
}
