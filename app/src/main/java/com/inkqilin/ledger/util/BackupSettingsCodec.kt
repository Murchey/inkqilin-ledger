package com.inkqilin.ledger.util

import org.json.JSONObject

/**
 * 备份设置快照的纯 JVM 编解码：
 * - [encodeSettings] / [decodeSettings] 对应可读的 app_settings.json，绝不含凭据与本机密文；
 * - [encodeSecrets] / [decodeSecrets] 对应仅写入加密包的 app_secrets.json，保存可迁移的明文凭据。
 */
object BackupSettingsCodec {
    const val SECRETS_VERSION = 1

    /** 凭据 / 本机 Keystore 密文键：不进入未加密设置，也不能从普通设置快照写入。 */
    val SECRET_DATASTORE_KEYS: Set<String> = setOf(
        "cos_secret_id",
        "cos_secret_key",
        "webdav_endpoint",
        "webdav_username",
        "webdav_password_ciphertext",
        "webdav_prefix",
        "ai_api_key",
        "ocr_api_key",
        "local_auto_password_ciphertext",
        "cloud_auto_password_ciphertext"
    )

    /** 运行状态键：由本机执行产生，不随快照覆盖。 */
    val RUNTIME_KEYS: Set<String> = setOf(
        "local_backup_last_run",
        "cloud_backup_last_run",
        "local_backup_status_v2",
        "cloud_backup_status_v2",
        "auto_backup_error"
    )

    /** 加密备份的 app_secrets.json 中可出现的逻辑凭据键。 */
    val SECRET_VALUE_KEYS: Set<String> = setOf(
        "cos_secret_id",
        "cos_secret_key",
        "webdav_endpoint",
        "webdav_username",
        "webdav_password",
        "webdav_prefix",
        "ai_api_key",
        "ocr_api_key",
        "local_auto_password",
        "cloud_auto_password"
    )

    /** 以原文保存的凭据键（与 DataStore 键同名）。 */
    val PLAIN_SECRET_KEYS: List<String> = listOf(
        "cos_secret_id",
        "cos_secret_key",
        "webdav_endpoint",
        "webdav_username",
        "webdav_prefix",
        "ai_api_key",
        "ocr_api_key"
    )

    const val WEBDAV_PASSWORD_SECRET = "webdav_password"
    const val LOCAL_AUTO_PASSWORD_SECRET = "local_auto_password"
    const val CLOUD_AUTO_PASSWORD_SECRET = "cloud_auto_password"

    /**
     * 把 DataStore 原始键值编码为旧版也能读取的 app_settings.json。
     * 凭据键、运行状态键会被剔除；备份计划字符串中的遗留明文口令会被清空。
     */
    fun encodeSettings(preferences: Map<String, Any?>): String {
        val json = JSONObject()
        preferences.toSortedMap().forEach { (name, value) ->
            if (value == null || name in SECRET_DATASTORE_KEYS || name in RUNTIME_KEYS) return@forEach
            val safeValue: Any = if (value is String && name.endsWith("_backup_schedule")) {
                BackupSchedule.decode(value).copy(autoPassword = "").encode()
            } else {
                value
            }
            val obj = JSONObject()
            when (safeValue) {
                is String -> { obj.put("t", "s"); obj.put("v", safeValue) }
                is Boolean -> { obj.put("t", "b"); obj.put("v", safeValue) }
                is Int -> { obj.put("t", "i"); obj.put("v", safeValue) }
                is Long -> { obj.put("t", "l"); obj.put("v", safeValue) }
                is Float -> {
                    require(safeValue.isFinite()) { "设置项 $name 不是有限数值，无法备份" }
                    obj.put("t", "f"); obj.put("v", safeValue.toDouble())
                }
                is Double -> {
                    require(safeValue.isFinite()) { "设置项 $name 不是有限数值，无法备份" }
                    obj.put("t", "d"); obj.put("v", safeValue)
                }
                else -> throw IllegalStateException("设置项 $name 类型 ${safeValue::class.java.simpleName} 无法备份")
            }
            json.put(name, obj)
        }
        return json.toString()
    }

    /** 严格解析设置快照；格式错误或混入凭据键时抛出，避免“恢复成功但少了数据”。 */
    fun decodeSettings(raw: String): Map<String, Any> = decodeSettings(raw, allowLegacyExcludedKeys = false)

    /** v1 backups historically included runtime keys; skip those only on manifest-less archives. */
    fun decodeSettings(raw: String, allowLegacyExcludedKeys: Boolean): Map<String, Any> {
        val json = JSONObject(raw)
        val result = linkedMapOf<String, Any>()
        val names = json.keys()
        while (names.hasNext()) {
            val name = names.next()
            val obj = json.getJSONObject(name)
            if (name in SECRET_DATASTORE_KEYS || name in RUNTIME_KEYS) {
                if (allowLegacyExcludedKeys) continue
                throw IllegalArgumentException("设置快照包含不允许还原的键：$name")
            }
            val type = obj.getString("t")
            result[name] = when (type) {
                "s" -> obj.getString("v")
                "b" -> obj.getBoolean("v")
                "i" -> obj.getInt("v")
                "l" -> obj.getLong("v")
                "f" -> obj.getDouble("v").toFloat()
                "d" -> obj.getDouble("v")
                else -> throw IllegalArgumentException("设置项 $name 类型未知：$type")
            }
        }
        return result
    }

    /** 加密包专用的可迁移凭据快照（只包含非空字符串）。 */
    fun encodeSecrets(values: Map<String, String>): String {
        val entries = JSONObject()
        values.toSortedMap().forEach { (name, value) ->
            require(name in SECRET_VALUE_KEYS) { "未知的凭据键：$name" }
            if (value.isNotEmpty()) entries.put(name, value)
        }
        return JSONObject().put("version", SECRETS_VERSION).put("values", entries).toString()
    }

    fun decodeSecrets(raw: String): Map<String, String> {
        val json = JSONObject(raw)
        val version = json.getInt("version")
        require(version == SECRETS_VERSION) { "不支持的凭据快照版本：$version" }
        val values = json.getJSONObject("values")
        val result = linkedMapOf<String, String>()
        val names = values.keys()
        while (names.hasNext()) {
            val name = names.next()
            require(name in SECRET_VALUE_KEYS) { "未知的凭据键：$name" }
            val value = values.getString(name)
            if (value.isNotEmpty()) result[name] = value
        }
        return result
    }
}
