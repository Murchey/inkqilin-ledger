package com.inkqilin.ledger.util

import android.content.Context
import com.inkqilin.ledger.service.AiApiMode
import com.inkqilin.ledger.widget.WidgetUpdater
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.dataStore by preferencesDataStore(name = "settings")

/** 主题预置色：亮色系偏明快，暗色系低饱和、减轻视觉疲劳 */
data class ThemeColorPreset(val name: String, val hex: String)

val BrightThemePresets = listOf(
    ThemeColorPreset("海蓝", "#007AFF"),
    ThemeColorPreset("晴蓝", "#2F74D0"),
    ThemeColorPreset("暖橙", "#D8873E"),
    ThemeColorPreset("珊瑚", "#D75B52"),
    ThemeColorPreset("藤紫", "#6B5CC4"),
    ThemeColorPreset("湖青", "#2A8A92")
)

/** 暗色预置：饱和度压低，长时间使用不易疲劳 */
val DarkThemePresets = listOf(
    ThemeColorPreset("墨绿", "#2E5C4A"),
    ThemeColorPreset("藏青", "#2C4864"),
    ThemeColorPreset("深青", "#2A5256"),
    ThemeColorPreset("黛紫", "#4E4262"),
    ThemeColorPreset("石墨", "#3F4854"),
    ThemeColorPreset("茶褐", "#5A4838")
)

/** 默认主题色（青松）：兼顾识别度与耐看度 */
const val DEFAULT_PRIMARY_COLOR_HEX = "#007AFF"
const val DEFAULT_INCOME_COLOR_HEX = "#22965A"
const val DEFAULT_EXPENSE_COLOR_HEX = "#D8793A"
/** 主页币种卡片默认底色：暗色预置行第一枚（青松暗） */
const val DEFAULT_HOME_CARD_COLOR_HEX = "#2E6B52"
const val DEFAULT_UPDATE_REPO = "Murchey/inkqinlin-ledger"
const val DEFAULT_GITHUB_REPO = "Murchey/inkqilin-ledger"

enum class ThemeMode {
    AUTO, LIGHT, DARK
}

enum class CloudBackupProvider(val label: String) {
    COS("腾讯云 COS"),
    WEBDAV("WebDAV")
}

enum class AppMode {
    BASIC, SMART
}

/** 智能版提供用户主动触发的收支分析。 */
const val SmartModeAvailable: Boolean = true

/** 把持久化的模式字符串收敛为当前可用的模式，非法值与已停用模式都回落基础版。 */
fun NormalizeAppMode(stored: String?): AppMode {
    if (!SmartModeAvailable) return AppMode.BASIC
    return try {
        stored?.let { AppMode.valueOf(it) } ?: AppMode.BASIC
    } catch (_: Exception) {
        AppMode.BASIC
    }
}

enum class AiDataRange(val label: String) {
    THIS_WEEK_AND_LAST("本周和上周"),
    TODAY_AND_YESTERDAY("本日和昨日"),
    THIS_MONTH_AND_LAST("本月和上月")
}

/**
 * 将用户输入规范化为 `owner/repo`。
 * 支持：owner/repo、https://host/owner/repo、https://host/owner/repo/releases 等。
 */
fun normalizeRepoPath(input: String, vararg hosts: String): String {
    var s = input.trim().trimEnd('/')
    if (s.isBlank()) return ""
    hosts.forEach { host ->
        s = s.removePrefix("https://$host/")
            .removePrefix("http://$host/")
            .removePrefix("https://www.$host/")
            .removePrefix("http://www.$host/")
    }
    s = s.substringBefore("/releases")
        .substringBefore("/tree")
        .substringBefore("/blob")
        .trim('/')
    val parts = s.split("/").filter { it.isNotBlank() }
    return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else s
}

fun normalizeGiteeRepo(input: String): String =
    normalizeRepoPath(input, "gitee.com")

fun normalizeGithubRepo(input: String): String =
    normalizeRepoPath(input, "github.com")

/** 一次设置快照：普通设置 JSON，以及仅加密备份才附带的凭据 JSON。 */
data class BackupSettingsPayload(val settingsJson: String, val secretsJson: String?)

class ThemeManager(private val context: Context) {
    private val THEME_KEY = stringPreferencesKey("theme_mode")
    private val INCOME_COLOR_KEY = stringPreferencesKey("income_color")
    private val EXPENSE_COLOR_KEY = stringPreferencesKey("expense_color")
    private val RENQING_ENABLED_KEY = booleanPreferencesKey("renqing_enabled")
    private val MULTI_CURRENCY_ENABLED_KEY = booleanPreferencesKey("multi_currency_enabled")
    private val BANK_GUIDE_SEEN_KEY = booleanPreferencesKey("bank_accounts_guide_seen_v1")
    val bankGuideSeen = context.dataStore.data.map { it[BANK_GUIDE_SEEN_KEY] ?: false }
    suspend fun markBankGuideSeen() { context.dataStore.edit { it[BANK_GUIDE_SEEN_KEY] = true } }
    private val MONTHLY_BUDGET_KEY = doublePreferencesKey("monthly_budget")
    private val CHECK_UPDATE_ENABLED_KEY = booleanPreferencesKey("check_update_enabled")
    private val UPDATE_PROXY_URL_KEY = stringPreferencesKey("update_proxy_url")
    private val UPDATE_REPO_KEY = stringPreferencesKey("update_repo")
    private val GITHUB_REPO_KEY = stringPreferencesKey("github_repo")
    private val COS_SECRET_ID_KEY = stringPreferencesKey("cos_secret_id")
    private val COS_SECRET_KEY_KEY = stringPreferencesKey("cos_secret_key")
    private val COS_BUCKET_URL_KEY = stringPreferencesKey("cos_bucket_url")
    private val COS_PREFIX_KEY = stringPreferencesKey("cos_prefix")
    private val WEBDAV_ENDPOINT_KEY = stringPreferencesKey("webdav_endpoint")
    private val WEBDAV_USERNAME_KEY = stringPreferencesKey("webdav_username")
    private val WEBDAV_PASSWORD_KEY = stringPreferencesKey("webdav_password_ciphertext")
    private val WEBDAV_PREFIX_KEY = stringPreferencesKey("webdav_prefix")
    private val CUSTOM_PRIMARY_COLOR_KEY = stringPreferencesKey("custom_primary_color")
    private val AUTO_RECORD_ENABLED_KEY = booleanPreferencesKey("auto_record_enabled")
    private val OCR_ENABLED_KEY = booleanPreferencesKey("ocr_enabled")
    private val AI_API_KEY_KEY = stringPreferencesKey("ai_api_key")
    private val AI_BASE_URL_KEY = stringPreferencesKey("ai_base_url")
    private val AI_MODEL_KEY = stringPreferencesKey("ai_model")
    private val ALBUM_ENABLED_KEY = booleanPreferencesKey("album_enabled")
    private val OCR_API_KEY_KEY = stringPreferencesKey("ocr_api_key")
    private val OCR_BASE_URL_KEY = stringPreferencesKey("ocr_base_url")
    private val OCR_MODEL_KEY = stringPreferencesKey("ocr_model")
    private val RECENT_NOTES_KEY = stringPreferencesKey("recent_notes")
    private val APP_MODE_KEY = stringPreferencesKey("app_mode")
    private val AI_DATA_RANGE_KEY = stringPreferencesKey("ai_data_range")
    private val AI_LAST_ANALYSIS_DATE_KEY = longPreferencesKey("ai_last_analysis_date")
    private val AI_REPORT_RANGE_KEY = stringPreferencesKey("ai_report_range")
    private val AI_REPORT_TIME_KEY = longPreferencesKey("ai_report_time")
    val aiReportRange = context.dataStore.data.map { it[AI_REPORT_RANGE_KEY] }
    val aiReportTime = context.dataStore.data.map { it[AI_REPORT_TIME_KEY] }
    private val AI_SCORE_KEY = intPreferencesKey("ai_score")
    private val AI_SCORE_LABEL_KEY = stringPreferencesKey("ai_score_label")
    private val AI_SCORE_EXPLANATION_KEY = stringPreferencesKey("ai_score_explanation")
    private val AI_ALERTS_JSON_KEY = stringPreferencesKey("ai_alerts_json")
    private val AI_ANALYSIS_FAILED_KEY = booleanPreferencesKey("ai_analysis_failed")
    private val HOME_CARD_COLOR_KEY = stringPreferencesKey("home_card_color")
    private val HOME_BG_IMAGE_PATH_KEY = stringPreferencesKey("home_bg_image_path")
    private val HOME_BG_OPACITY_KEY = doublePreferencesKey("home_bg_opacity")
    private val HOME_TX_CARD_OPACITY_KEY = doublePreferencesKey("home_tx_card_opacity")
private val WIDGET_SHOW_AMOUNT_KEY = booleanPreferencesKey("widget_show_amount")
    private val WIDGET_QUICK_CATEGORIES_KEY = stringPreferencesKey("widget_quick_categories")
    private val HARMONY_COMPAT_ASKED_KEY = booleanPreferencesKey("harmony_compat_asked")
    private val HARMONY_COMPAT_MODE_KEY = booleanPreferencesKey("harmony_compat_mode")
    private val PRIVACY_ACCEPTED_KEY = booleanPreferencesKey("privacy_accepted")
    private val COLORS_PALETTE_MIGRATED_KEY = booleanPreferencesKey("colors_palette_migrated_2026_09")
    private val LOCAL_BACKUP_SCHEDULE_KEY = stringPreferencesKey("local_backup_schedule")
    private val CLOUD_BACKUP_SCHEDULE_KEY = stringPreferencesKey("cloud_backup_schedule")
    private val CLOUD_BACKUP_PROVIDER_KEY = stringPreferencesKey("cloud_backup_provider")
    private val LOCAL_BACKUP_LAST_RUN_KEY = longPreferencesKey("local_backup_last_run")
    private val CLOUD_BACKUP_LAST_RUN_KEY = longPreferencesKey("cloud_backup_last_run")
    private val AUTO_BACKUP_ERROR_KEY = stringPreferencesKey("auto_backup_error")
    private val LOCAL_BACKUP_STATUS_KEY = stringPreferencesKey("local_backup_status_v2")
    private val CLOUD_BACKUP_STATUS_KEY = stringPreferencesKey("cloud_backup_status_v2")
    private val LOCAL_AUTO_PASSWORD_KEY = stringPreferencesKey("local_auto_password_ciphertext")
    private val CLOUD_AUTO_PASSWORD_KEY = stringPreferencesKey("cloud_auto_password_ciphertext")

    /** 备份导出时必须排除的凭据 / 本机密文键（统一口径见 BackupSettingsCodec）。 */
    private val SENSITIVE_PREF_KEYS = BackupSettingsCodec.SECRET_DATASTORE_KEYS

    /** 运行时状态不随账本设置恢复，避免新设备显示旧设备的执行记录。 */
    private val BACKUP_RUNTIME_KEYS = BackupSettingsCodec.RUNTIME_KEYS

    private val localScheduleMutex = Mutex()
    private val cloudScheduleMutex = Mutex()
    private val secretStore = BackupSecretStore()

    /** 自动备份失败信息；首页弹窗提示后清除 */
    val autoBackupError: Flow<String?> = context.dataStore.data.map { p ->
        p[AUTO_BACKUP_ERROR_KEY]
    }

    suspend fun setAutoBackupError(message: String) {
        context.dataStore.edit { it[AUTO_BACKUP_ERROR_KEY] = message }
    }

    suspend fun clearAutoBackupError() {
        context.dataStore.edit { it.remove(AUTO_BACKUP_ERROR_KEY) }
    }

    private suspend fun rawPreferenceMap(): Map<String, Any> =
        context.dataStore.data.first().asMap().entries.associate { it.key.name to it.value }

    /** 导出普通应用设置为 JSON（用于备份包 app_settings.json）；**不包含任何凭据** */
    suspend fun exportSettingsJson(): String =
        BackupSettingsCodec.encodeSettings(rawPreferenceMap())

    /**
     * 生成一次原子读取的设置快照。
     * [includeSecrets] 只在整包已做 AES-GCM 加密时为 true：此时额外返回可迁移的明文凭据，
     * 由备份层放进加密包内的 app_secrets.json；未加密备份永远拿不到凭据。
     */
    suspend fun exportBackupSettings(includeSecrets: Boolean): BackupSettingsPayload {
        val preferences = context.dataStore.data.first()
        val raw = preferences.asMap().entries.associate { it.key.name to it.value }
        val settingsJson = BackupSettingsCodec.encodeSettings(raw)
        val secretsJson = if (includeSecrets) {
            BackupSettingsCodec.encodeSecrets(collectPortableSecrets(raw))
        } else {
            null
        }
        return BackupSettingsPayload(settingsJson, secretsJson)
    }

    /** 解密本机 Keystore 保护的凭据，转换成换机后仍可重新加密写入的明文逻辑值。 */
    private fun collectPortableSecrets(raw: Map<String, Any>): Map<String, String> {
        val result = linkedMapOf<String, String>()
        BackupSettingsCodec.PLAIN_SECRET_KEYS.forEach { name ->
            val value = raw[name] as? String
            if (value != null) result[name] = value
        }
        val webDavPassword = secretStore.decrypt(raw[WEBDAV_PASSWORD_KEY.name] as? String)
        if (webDavPassword.isNotEmpty()) {
            result[BackupSettingsCodec.WEBDAV_PASSWORD_SECRET] = webDavPassword
        }
        val localAuto = decodeSchedule(
            raw[LOCAL_BACKUP_SCHEDULE_KEY.name] as? String,
            raw[LOCAL_AUTO_PASSWORD_KEY.name] as? String
        ).autoPassword
        if (localAuto.isNotEmpty()) result[BackupSettingsCodec.LOCAL_AUTO_PASSWORD_SECRET] = localAuto
        val cloudAuto = decodeSchedule(
            raw[CLOUD_BACKUP_SCHEDULE_KEY.name] as? String,
            raw[CLOUD_AUTO_PASSWORD_KEY.name] as? String
        ).autoPassword
        if (cloudAuto.isNotEmpty()) result[BackupSettingsCodec.CLOUD_AUTO_PASSWORD_SECRET] = cloudAuto
        return result
    }

    /**
     * 把 [settings]（已解码的非凭据设置）与可选 [secrets] 写回 DataStore。
     * - [fullSnapshot] = true：备份来自 v2 完整快照，先移除快照中不存在的普通设置键，保证版本级还原；
     * - [fullSnapshot] = false：旧版 app_settings.json 走合并，避免旧包缺键时清掉本机开关；
     * - [secrets] != null：加密包已恢复出可迁移凭据，先清掉本机旧凭据再用本机 Keystore 重新加密。
     *   未加密 / 旧版包没有凭据，保留本机已有凭据（新设备则需用户重新填写）。
     * 运行状态键（备份时间、状态、错误）始终由本机维护，不随快照覆盖。
     */
    suspend fun restoreBackupSettings(
        settings: Map<String, Any>,
        secrets: Map<String, String>?,
        fullSnapshot: Boolean
    ) {
        val webDavCipher = secrets?.get(BackupSettingsCodec.WEBDAV_PASSWORD_SECRET)
            ?.takeIf { it.isNotEmpty() }?.let { secretStore.encrypt(it) }
        val localAutoCipher = secrets?.get(BackupSettingsCodec.LOCAL_AUTO_PASSWORD_SECRET)
            ?.takeIf { it.isNotEmpty() }?.let { secretStore.encrypt(it) }
        val cloudAutoCipher = secrets?.get(BackupSettingsCodec.CLOUD_AUTO_PASSWORD_SECRET)
            ?.takeIf { it.isNotEmpty() }?.let { secretStore.encrypt(it) }
        context.dataStore.edit { p ->
            if (fullSnapshot) {
                val removeKeys = p.asMap().keys.filter {
                    it.name !in SENSITIVE_PREF_KEYS && it.name !in BACKUP_RUNTIME_KEYS
                }
                removeBackupPreferences(p, removeKeys)
            }
            settings.forEach { (name, value) ->
                if (name in SENSITIVE_PREF_KEYS || name in BACKUP_RUNTIME_KEYS) return@forEach
                putBackupPreference(p, name, value)
            }
            if (secrets != null) {
                val oldSecretKeys = p.asMap().keys.filter { it.name in SENSITIVE_PREF_KEYS }
                removeBackupPreferences(p, oldSecretKeys)
                BackupSettingsCodec.PLAIN_SECRET_KEYS.forEach { name ->
                    val value = secrets[name]
                    if (value != null) p[stringPreferencesKey(name)] = value
                }
                if (webDavCipher != null) p[WEBDAV_PASSWORD_KEY] = webDavCipher
                if (localAutoCipher != null) p[LOCAL_AUTO_PASSWORD_KEY] = localAutoCipher
                if (cloudAutoCipher != null) p[CLOUD_AUTO_PASSWORD_KEY] = cloudAutoCipher
            }
        }
    }

    private fun removeBackupPreferences(
        p: MutablePreferences,
        keys: Collection<androidx.datastore.preferences.core.Preferences.Key<*>>
    ) {
        @Suppress("UNCHECKED_CAST")
        keys.forEach { key ->
            p.remove(key as androidx.datastore.preferences.core.Preferences.Key<Any>)
        }
    }

    private fun putBackupPreference(p: MutablePreferences, name: String, value: Any) {
        when (value) {
            is String -> p[stringPreferencesKey(name)] = value
            is Boolean -> p[booleanPreferencesKey(name)] = value
            is Int -> p[intPreferencesKey(name)] = value
            is Long -> p[longPreferencesKey(name)] = value
            is Float -> p[floatPreferencesKey(name)] = value
            is Double -> p[doublePreferencesKey(name)] = value
            else -> throw IllegalArgumentException("设置项 $name 类型不支持：${value::class.java.simpleName}")
        }
    }

    /** 从旧版 app_settings.json 合并恢复非凭据设置（不 clear，不碰本机凭据）。 */
    suspend fun importSettingsJson(raw: String) {
        val decoded = BackupSettingsCodec.decodeSettings(raw, allowLegacyExcludedKeys = true)
        context.dataStore.edit { p ->
            decoded.forEach { (name, value) ->
                if (name in SENSITIVE_PREF_KEYS || name in BACKUP_RUNTIME_KEYS) return@forEach
                putBackupPreference(p, name, value)
            }
        }
    }

    val localBackupSchedule: Flow<BackupSchedule> = context.dataStore.data.map { p ->
        decodeSchedule(p[LOCAL_BACKUP_SCHEDULE_KEY], p[LOCAL_AUTO_PASSWORD_KEY])
    }

    val cloudBackupSchedule: Flow<BackupSchedule> = context.dataStore.data.map { p ->
        decodeSchedule(p[CLOUD_BACKUP_SCHEDULE_KEY], p[CLOUD_AUTO_PASSWORD_KEY])
    }

    val localBackupLastRun: Flow<Long> = context.dataStore.data.map { p ->
        p[LOCAL_BACKUP_LAST_RUN_KEY] ?: 0L
    }

    val cloudBackupLastRun: Flow<Long> = context.dataStore.data.map { p ->
        p[CLOUD_BACKUP_LAST_RUN_KEY] ?: 0L
    }

    val localBackupStatus: Flow<AutoBackupStatus> = context.dataStore.data.map { p ->
        AutoBackupStatus.decode(p[LOCAL_BACKUP_STATUS_KEY])
    }

    val cloudBackupStatus: Flow<AutoBackupStatus> = context.dataStore.data.map { p ->
        AutoBackupStatus.decode(p[CLOUD_BACKUP_STATUS_KEY])
    }

    suspend fun setLocalBackupSchedule(schedule: BackupSchedule) {
        context.dataStore.edit { writeSchedule(it, LOCAL_BACKUP_SCHEDULE_KEY, LOCAL_AUTO_PASSWORD_KEY, schedule) }
    }

    suspend fun setCloudBackupSchedule(schedule: BackupSchedule) {
        context.dataStore.edit { writeSchedule(it, CLOUD_BACKUP_SCHEDULE_KEY, CLOUD_AUTO_PASSWORD_KEY, schedule) }
    }

    /**
     * 读-改-写串行更新，避免并发改不同字段时互相覆盖（导致输入框光标回跳/丢字）。
     */
    suspend fun updateLocalBackupSchedule(transform: (BackupSchedule) -> BackupSchedule) {
        localScheduleMutex.withLock {
            val preferences = context.dataStore.data.first()
            val current = decodeSchedule(preferences[LOCAL_BACKUP_SCHEDULE_KEY], preferences[LOCAL_AUTO_PASSWORD_KEY])
            val updated = transform(current)
            context.dataStore.edit {
                writeSchedule(it, LOCAL_BACKUP_SCHEDULE_KEY, LOCAL_AUTO_PASSWORD_KEY, updated)
            }
        }
    }

    suspend fun updateCloudBackupSchedule(transform: (BackupSchedule) -> BackupSchedule) {
        cloudScheduleMutex.withLock {
            val preferences = context.dataStore.data.first()
            val current = decodeSchedule(preferences[CLOUD_BACKUP_SCHEDULE_KEY], preferences[CLOUD_AUTO_PASSWORD_KEY])
            val updated = transform(current)
            context.dataStore.edit {
                writeSchedule(it, CLOUD_BACKUP_SCHEDULE_KEY, CLOUD_AUTO_PASSWORD_KEY, updated)
            }
        }
    }

    suspend fun markLocalBackupRun(timeMs: Long = System.currentTimeMillis()) {
        context.dataStore.edit { it[LOCAL_BACKUP_LAST_RUN_KEY] = timeMs }
    }

    suspend fun markCloudBackupRun(timeMs: Long = System.currentTimeMillis()) {
        context.dataStore.edit { it[CLOUD_BACKUP_LAST_RUN_KEY] = timeMs }
    }

    suspend fun markBackupAttempt(target: AutoBackupTarget, timeMs: Long = System.currentTimeMillis()) {
        updateBackupStatus(target) { it.copy(lastAttemptAt = timeMs) }
    }

    suspend fun markBackupSuccess(
        target: AutoBackupTarget,
        fileName: String,
        size: Long,
        cleanupWarning: String? = null,
        timeMs: Long = System.currentTimeMillis()
    ) {
        updateBackupStatus(target) {
            it.copy(
                lastAttemptAt = timeMs,
                lastSuccessAt = timeMs,
                lastSuccessName = fileName,
                lastSuccessSize = size,
                lastErrorAt = 0L,
                lastError = null,
                cleanupWarning = cleanupWarning
            )
        }
    }

    suspend fun markBackupFailure(
        target: AutoBackupTarget,
        message: String,
        timeMs: Long = System.currentTimeMillis()
    ) {
        updateBackupStatus(target) {
            it.copy(lastAttemptAt = timeMs, lastErrorAt = timeMs, lastError = message)
        }
    }

    /** 首次启动时将旧版计划字符串里的明文口令迁移到 Android Keystore。 */
    suspend fun migrateAutoBackupSecrets() {
        context.dataStore.edit { preferences ->
            migrateScheduleSecret(preferences, LOCAL_BACKUP_SCHEDULE_KEY, LOCAL_AUTO_PASSWORD_KEY)
            migrateScheduleSecret(preferences, CLOUD_BACKUP_SCHEDULE_KEY, CLOUD_AUTO_PASSWORD_KEY)
        }
    }

    private fun decodeSchedule(raw: String?, encryptedPassword: String?): BackupSchedule {
        val decoded = BackupSchedule.decode(raw)
        val securePassword = secretStore.decrypt(encryptedPassword)
        return decoded.copy(autoPassword = securePassword.ifBlank { decoded.autoPassword })
    }

    private fun writeSchedule(
        preferences: MutablePreferences,
        scheduleKey: androidx.datastore.preferences.core.Preferences.Key<String>,
        passwordKey: androidx.datastore.preferences.core.Preferences.Key<String>,
        schedule: BackupSchedule
    ) {
        preferences[scheduleKey] = schedule.copy(autoPassword = "").encode()
        if (schedule.autoPassword.isBlank()) {
            preferences.remove(passwordKey)
        } else {
            preferences[passwordKey] = secretStore.encrypt(schedule.autoPassword)
        }
    }

    private fun migrateScheduleSecret(
        preferences: MutablePreferences,
        scheduleKey: androidx.datastore.preferences.core.Preferences.Key<String>,
        passwordKey: androidx.datastore.preferences.core.Preferences.Key<String>
    ) {
        val raw = preferences[scheduleKey] ?: return
        val decoded = BackupSchedule.decode(raw)
        if (decoded.autoPassword.isBlank()) return
        if (preferences[passwordKey].isNullOrBlank()) {
            preferences[passwordKey] = secretStore.encrypt(decoded.autoPassword)
        }
        preferences[scheduleKey] = decoded.copy(autoPassword = "").encode()
    }

    private suspend fun updateBackupStatus(
        target: AutoBackupTarget,
        transform: (AutoBackupStatus) -> AutoBackupStatus
    ) {
        val key = if (target == AutoBackupTarget.LOCAL) LOCAL_BACKUP_STATUS_KEY else CLOUD_BACKUP_STATUS_KEY
        context.dataStore.edit { preferences ->
            val current = AutoBackupStatus.decode(preferences[key])
            preferences[key] = transform(current).encode()
        }
    }

    /**
     * 配色方案改版：升级到本版时重置一次为新默认色；标记后今后版本不再重置。
     * 仅清空用户自定义色（主题色/主页卡片色）并写回新收支默认色。
     */
    suspend fun migrateColorPaletteOnce() {
        context.dataStore.edit { preferences ->
            if (preferences[COLORS_PALETTE_MIGRATED_KEY] == true) return@edit
            preferences.remove(CUSTOM_PRIMARY_COLOR_KEY)
            preferences[HOME_CARD_COLOR_KEY] = DEFAULT_HOME_CARD_COLOR_HEX
            preferences[INCOME_COLOR_KEY] = DEFAULT_INCOME_COLOR_HEX
            preferences[EXPENSE_COLOR_KEY] = DEFAULT_EXPENSE_COLOR_HEX
            preferences[COLORS_PALETTE_MIGRATED_KEY] = true
        }
    }

    /** 是否已同意隐私政策 */
    val privacyAccepted: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PRIVACY_ACCEPTED_KEY] ?: false
    }

    suspend fun setPrivacyAccepted() {
        context.dataStore.edit { preferences ->
            preferences[PRIVACY_ACCEPTED_KEY] = true
        }
    }

    /** 是否已完成「是否鸿蒙兼容环境」询问 */
    val harmonyCompatAsked: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[HARMONY_COMPAT_ASKED_KEY] ?: false
    }

    /** true = 鸿蒙/卓易通兼容模式：自动记账降级（通知监听不可用） */
    val harmonyCompatMode: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[HARMONY_COMPAT_MODE_KEY] ?: false
    }

    suspend fun setHarmonyCompatMode(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[HARMONY_COMPAT_MODE_KEY] = enabled
            preferences[HARMONY_COMPAT_ASKED_KEY] = true
        }
    }

    val widgetShowAmount: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[WIDGET_SHOW_AMOUNT_KEY] ?: true
    }

    val widgetQuickCategories: Flow<List<String>> = context.dataStore.data.map { preferences ->
        val raw = preferences[WIDGET_QUICK_CATEGORIES_KEY]
        if (raw.isNullOrBlank()) listOf("餐饮", "交通", "购物", "娱乐")
        else raw.split("|||").filter { it.isNotBlank() }
    }

    suspend fun setWidgetShowAmount(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[WIDGET_SHOW_AMOUNT_KEY] = enabled
        }
    }

    suspend fun setWidgetQuickCategories(categories: List<String>) {
        context.dataStore.edit { preferences ->
            if (categories.isEmpty()) preferences.remove(WIDGET_QUICK_CATEGORIES_KEY)
            else preferences[WIDGET_QUICK_CATEGORIES_KEY] =
                categories.filter { it.isNotBlank() }.joinToString("|||")
        }
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { preferences ->
        val mode = preferences[THEME_KEY] ?: ThemeMode.AUTO.name
        ThemeMode.valueOf(mode)
    }

    val incomeColor: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[INCOME_COLOR_KEY] ?: DEFAULT_INCOME_COLOR_HEX
    }

    val expenseColor: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[EXPENSE_COLOR_KEY] ?: DEFAULT_EXPENSE_COLOR_HEX
    }

    val renQingEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[RENQING_ENABLED_KEY] ?: false
    }

    val multiCurrencyEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[MULTI_CURRENCY_ENABLED_KEY] ?: false
    }

    val monthlyBudget: Flow<Double> = context.dataStore.data.map { preferences ->
        preferences[MONTHLY_BUDGET_KEY] ?: 0.0
    }

    val checkUpdateEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[CHECK_UPDATE_ENABLED_KEY] ?: true
    }

    /** 代理源 URL 前缀，默认使用 gh-proxy.org */
    val updateProxyUrl: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[UPDATE_PROXY_URL_KEY] ?: PROXY_SOURCES.first()
    }

    /** 更新检测仓库路径，格式 owner/repo 或完整 Gitee 地址 */
    val updateRepo: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[UPDATE_REPO_KEY]?.takeIf { it.isNotBlank() } ?: DEFAULT_UPDATE_REPO
    }

    /** GitHub 下载仓库路径，格式 owner/repo 或完整 GitHub 地址 */
    val githubRepo: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[GITHUB_REPO_KEY]?.takeIf { it.isNotBlank() } ?: DEFAULT_GITHUB_REPO
    }

    /** 缺少选择记录时沿用已有 COS 用户的默认目标。 */
    val cloudBackupProvider: Flow<CloudBackupProvider> = context.dataStore.data.map { preferences ->
        CloudBackupProvider.entries.firstOrNull { it.name == preferences[CLOUD_BACKUP_PROVIDER_KEY] }
            ?: CloudBackupProvider.COS
    }

    suspend fun setCloudBackupProvider(provider: CloudBackupProvider) {
        context.dataStore.edit { it[CLOUD_BACKUP_PROVIDER_KEY] = provider.name }
    }

    /** WebDAV 私有备份配置；密码由 Android Keystore 加密后写入 DataStore。 */
    val webDavConfig: Flow<WebDavConfig> = context.dataStore.data.map { p ->
        WebDavConfig(p[WEBDAV_ENDPOINT_KEY] ?: "", p[WEBDAV_USERNAME_KEY] ?: "", secretStore.decrypt(p[WEBDAV_PASSWORD_KEY]), p[WEBDAV_PREFIX_KEY]?.takeIf { it.isNotBlank() } ?: "backups/v1")
    }

    suspend fun setWebDavConfig(config: WebDavConfig) {
        context.dataStore.edit { p ->
            if (config.endpoint.isBlank()) p.remove(WEBDAV_ENDPOINT_KEY) else p[WEBDAV_ENDPOINT_KEY] = config.endpoint.trim()
            if (config.username.isBlank()) p.remove(WEBDAV_USERNAME_KEY) else p[WEBDAV_USERNAME_KEY] = config.username.trim()
            if (config.password.isBlank()) p.remove(WEBDAV_PASSWORD_KEY) else p[WEBDAV_PASSWORD_KEY] = secretStore.encrypt(config.password)
            if (config.prefix.isBlank()) p.remove(WEBDAV_PREFIX_KEY) else p[WEBDAV_PREFIX_KEY] = config.prefix.trim()
        }
    }

    /** 腾讯云 COS 私有备份配置 */
    val cosConfig: Flow<CosConfig> = context.dataStore.data.map { preferences ->
        CosConfig(
            secretId = preferences[COS_SECRET_ID_KEY] ?: "",
            secretKey = preferences[COS_SECRET_KEY_KEY] ?: "",
            bucketUrl = preferences[COS_BUCKET_URL_KEY] ?: "",
            prefix = preferences[COS_PREFIX_KEY]?.takeIf { it.isNotBlank() } ?: "backups/v1"
        )
    }

    suspend fun setCosConfig(config: CosConfig) {
        context.dataStore.edit { preferences ->
            if (config.secretId.isBlank()) preferences.remove(COS_SECRET_ID_KEY)
            else preferences[COS_SECRET_ID_KEY] = config.secretId.trim()
            if (config.secretKey.isBlank()) preferences.remove(COS_SECRET_KEY_KEY)
            else preferences[COS_SECRET_KEY_KEY] = config.secretKey.trim()
            if (config.bucketUrl.isBlank()) preferences.remove(COS_BUCKET_URL_KEY)
            else preferences[COS_BUCKET_URL_KEY] = config.bucketUrl.trim()
            if (config.prefix.isBlank()) preferences.remove(COS_PREFIX_KEY)
            else preferences[COS_PREFIX_KEY] = config.prefix.trim().ifBlank { "backups/v1" }
        }
    }

    val customPrimaryColor: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[CUSTOM_PRIMARY_COLOR_KEY]
    }

    val autoRecordEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[AUTO_RECORD_ENABLED_KEY] ?: false
    }

    val ocrEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[OCR_ENABLED_KEY] ?: false
    }

    val aiApiKey: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[AI_API_KEY_KEY] ?: ""
    }

    val aiBaseUrl: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[AI_BASE_URL_KEY] ?: "https://api.openai.com/v1"
    }

    val aiModel: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[AI_MODEL_KEY] ?: "gpt-4o"
    }

    private val aiApiModeKey = stringPreferencesKey("ai_api_mode")
    private val ocrApiModeKey = stringPreferencesKey("ocr_api_mode")
    private val monthStartDayKey = intPreferencesKey("month_start_day")

    val aiApiMode = context.dataStore.data.map { AiApiMode.fromStored(it[aiApiModeKey]) }
    val ocrApiMode = context.dataStore.data.map { AiApiMode.fromStored(it[ocrApiModeKey]) }
    val monthStartDay = context.dataStore.data.map { (it[monthStartDayKey] ?: 1).coerceIn(1, 31) }

    suspend fun saveApiConfig(ocr: Boolean, key: String, url: String, model: String, mode: AiApiMode) {
        context.dataStore.edit {
            it[if (ocr) OCR_API_KEY_KEY else AI_API_KEY_KEY] = key.trim()
            it[if (ocr) OCR_BASE_URL_KEY else AI_BASE_URL_KEY] = url.trim()
            it[if (ocr) OCR_MODEL_KEY else AI_MODEL_KEY] = model.trim()
            it[if (ocr) ocrApiModeKey else aiApiModeKey] = mode.name
        }
    }

    suspend fun setMonthStartDay(day: Int) {
        require(day in 1..31)
        context.dataStore.edit { it[monthStartDayKey] = day }
    }

    val albumEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[ALBUM_ENABLED_KEY] ?: false
    }

    val ocrApiKey: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[OCR_API_KEY_KEY] ?: ""
    }

    val ocrBaseUrl: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[OCR_BASE_URL_KEY] ?: "https://api.openai.com/v1"
    }

    val ocrModel: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[OCR_MODEL_KEY] ?: "gpt-4o"
    }

    val recentNotes: Flow<List<String>> = context.dataStore.data.map { preferences ->
        val notesStr = preferences[RECENT_NOTES_KEY] ?: ""
        if (notesStr.isBlank()) emptyList()
        else notesStr.split("|||").filter { it.isNotBlank() }
    }

    val appMode: Flow<AppMode> = context.dataStore.data.map { preferences ->
        NormalizeAppMode(preferences[APP_MODE_KEY])
    }

    val aiDataRange: Flow<AiDataRange> = context.dataStore.data.map { preferences ->
        val range = preferences[AI_DATA_RANGE_KEY] ?: AiDataRange.THIS_WEEK_AND_LAST.name
        try { AiDataRange.valueOf(range) } catch (_: Exception) { AiDataRange.THIS_WEEK_AND_LAST }
    }

    val aiLastAnalysisDate: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[AI_LAST_ANALYSIS_DATE_KEY] ?: 0L
    }

    val aiScore: Flow<Int?> = context.dataStore.data.map { preferences ->
        preferences[AI_SCORE_KEY]
    }

    val aiScoreLabel: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[AI_SCORE_LABEL_KEY] ?: ""
    }

    val aiScoreExplanation: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[AI_SCORE_EXPLANATION_KEY] ?: ""
    }

    val aiAlertsJson: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[AI_ALERTS_JSON_KEY] ?: ""
    }

    val aiAnalysisFailed: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[AI_ANALYSIS_FAILED_KEY] ?: false
    }

    val homeCardColor: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[HOME_CARD_COLOR_KEY]
    }

    /** 首页背景图本地文件绝对路径；null 表示未设置 */
    val homeBgImagePath: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[HOME_BG_IMAGE_PATH_KEY]?.takeIf { it.isNotBlank() }
    }

    /** 首页背景不透明度 0f–1f，默认 0.35 */
    val homeBgOpacity: Flow<Float> = context.dataStore.data.map { preferences ->
        ((preferences[HOME_BG_OPACITY_KEY] ?: 0.35).toFloat()).coerceIn(0.05f, 1f)
    }

    /** 首页账单条目卡片不透明度，默认 0.72 */
    val homeTxCardOpacity: Flow<Float> = context.dataStore.data.map { preferences ->
        ((preferences[HOME_TX_CARD_OPACITY_KEY] ?: 0.72).toFloat()).coerceIn(0.08f, 1f)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { preferences ->
            preferences[THEME_KEY] = mode.name
        }
        WidgetUpdater.refreshAll(context)
    }

    suspend fun setIncomeColor(color: String) {
        context.dataStore.edit { preferences ->
            preferences[INCOME_COLOR_KEY] = color
        }
    }

    suspend fun setExpenseColor(color: String) {
        context.dataStore.edit { preferences ->
            preferences[EXPENSE_COLOR_KEY] = color
        }
    }

    suspend fun setRenQingEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[RENQING_ENABLED_KEY] = enabled
        }
    }

    suspend fun setMultiCurrencyEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[MULTI_CURRENCY_ENABLED_KEY] = enabled
        }
    }

    suspend fun setMonthlyBudget(amount: Double) {
        context.dataStore.edit { preferences ->
            preferences[MONTHLY_BUDGET_KEY] = amount
        }
    }

    suspend fun setCheckUpdateEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[CHECK_UPDATE_ENABLED_KEY] = enabled
        }
    }

    suspend fun setUpdateProxyUrl(url: String) {
        context.dataStore.edit { preferences ->
            preferences[UPDATE_PROXY_URL_KEY] = url
        }
    }

    suspend fun setUpdateRepo(repo: String) {
        context.dataStore.edit { preferences ->
            val normalized = normalizeGiteeRepo(repo)
            if (normalized.isBlank()) {
                preferences.remove(UPDATE_REPO_KEY)
            } else {
                preferences[UPDATE_REPO_KEY] = normalized
            }
        }
    }

    suspend fun setGithubRepo(repo: String) {
        context.dataStore.edit { preferences ->
            val normalized = normalizeGithubRepo(repo)
            if (normalized.isBlank()) {
                preferences.remove(GITHUB_REPO_KEY)
            } else {
                preferences[GITHUB_REPO_KEY] = normalized
            }
        }
    }

    suspend fun setCustomPrimaryColor(colorHex: String?) {
        context.dataStore.edit { preferences ->
            if (colorHex == null) {
                preferences.remove(CUSTOM_PRIMARY_COLOR_KEY)
            } else {
                preferences[CUSTOM_PRIMARY_COLOR_KEY] = colorHex
            }
        }
    }

    suspend fun setAutoRecordEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[AUTO_RECORD_ENABLED_KEY] = enabled
        }
    }

    suspend fun setOcrEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[OCR_ENABLED_KEY] = enabled
        }
    }

    suspend fun setAiApiKey(apiKey: String) {
        context.dataStore.edit { preferences ->
            preferences[AI_API_KEY_KEY] = apiKey
        }
    }

    suspend fun setAiBaseUrl(baseUrl: String) {
        context.dataStore.edit { preferences ->
            preferences[AI_BASE_URL_KEY] = baseUrl
        }
    }

    suspend fun setAiModel(model: String) {
        context.dataStore.edit { preferences ->
            preferences[AI_MODEL_KEY] = model
        }
    }

    suspend fun setAlbumEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[ALBUM_ENABLED_KEY] = enabled
        }
    }

    suspend fun setOcrApiKey(apiKey: String) {
        context.dataStore.edit { preferences ->
            preferences[OCR_API_KEY_KEY] = apiKey
        }
    }

    suspend fun setOcrBaseUrl(baseUrl: String) {
        context.dataStore.edit { preferences ->
            preferences[OCR_BASE_URL_KEY] = baseUrl
        }
    }

    suspend fun setOcrModel(model: String) {
        context.dataStore.edit { preferences ->
            preferences[OCR_MODEL_KEY] = model
        }
    }

    suspend fun addRecentNote(note: String) {
        if (note.isBlank()) return
        context.dataStore.edit { preferences ->
            val current = preferences[RECENT_NOTES_KEY] ?: ""
            val notes = current.split("|||").filter { it.isNotBlank() }.toMutableList()
            notes.remove(note)
            notes.add(0, note)
            val trimmed = notes.take(5)
            preferences[RECENT_NOTES_KEY] = trimmed.joinToString("|||")
        }
    }

    suspend fun clearRecentNotes() {
        context.dataStore.edit { preferences ->
            preferences.remove(RECENT_NOTES_KEY)
        }
    }

    suspend fun setAppMode(mode: AppMode) {
        val stored = if (SmartModeAvailable) mode else AppMode.BASIC
        context.dataStore.edit { preferences ->
            preferences[APP_MODE_KEY] = stored.name
        }
    }

    suspend fun setAiDataRange(range: AiDataRange) {
        context.dataStore.edit { preferences ->
            preferences[AI_DATA_RANGE_KEY] = range.name
        }
    }

    suspend fun saveAiAnalysisResult(score: Int, scoreLabel: String, scoreExplanation: String, alertsJson: String, rangeLabel: String, generatedAt: Long) {
        context.dataStore.edit { preferences ->
            preferences[AI_REPORT_RANGE_KEY] = rangeLabel
            preferences[AI_REPORT_TIME_KEY] = generatedAt
            preferences[AI_SCORE_KEY] = score
            preferences[AI_SCORE_LABEL_KEY] = scoreLabel
            preferences[AI_SCORE_EXPLANATION_KEY] = scoreExplanation
            preferences[AI_ALERTS_JSON_KEY] = alertsJson
            preferences[AI_LAST_ANALYSIS_DATE_KEY] = System.currentTimeMillis()
            preferences[AI_ANALYSIS_FAILED_KEY] = false
        }
    }

    suspend fun markAiAnalysisFailed() {
        context.dataStore.edit { preferences ->
            preferences[AI_ANALYSIS_FAILED_KEY] = true
            preferences[AI_LAST_ANALYSIS_DATE_KEY] = System.currentTimeMillis()
        }
    }

    suspend fun clearAiAnalysisResult() {
        context.dataStore.edit { preferences ->
            preferences.remove(AI_REPORT_RANGE_KEY)
            preferences.remove(AI_REPORT_TIME_KEY)
            preferences.remove(AI_SCORE_KEY)
            preferences.remove(AI_SCORE_LABEL_KEY)
            preferences.remove(AI_SCORE_EXPLANATION_KEY)
            preferences.remove(AI_ALERTS_JSON_KEY)
            preferences.remove(AI_LAST_ANALYSIS_DATE_KEY)
            preferences.remove(AI_ANALYSIS_FAILED_KEY)
        }
    }

    suspend fun setHomeCardColor(colorHex: String?) {
        context.dataStore.edit { preferences ->
            if (colorHex == null) {
                preferences.remove(HOME_CARD_COLOR_KEY)
            } else {
                preferences[HOME_CARD_COLOR_KEY] = colorHex
            }
        }
    }

    suspend fun setHomeBgImagePath(path: String?) {
        context.dataStore.edit { preferences ->
            if (path.isNullOrBlank()) {
                preferences.remove(HOME_BG_IMAGE_PATH_KEY)
            } else {
                preferences[HOME_BG_IMAGE_PATH_KEY] = path
            }
        }
    }

    suspend fun setHomeBgOpacity(opacity: Float) {
        context.dataStore.edit { preferences ->
            preferences[HOME_BG_OPACITY_KEY] = opacity.coerceIn(0.05f, 1f).toDouble()
        }
    }

    suspend fun setHomeTxCardOpacity(opacity: Float) {
        context.dataStore.edit { preferences ->
            preferences[HOME_TX_CARD_OPACITY_KEY] = opacity.coerceIn(0.08f, 1f).toDouble()
        }
    }

    // ──── 个税税率配置 ────
    private val TAX_CONFIG_KEY = stringPreferencesKey("tax_config")

    val taxConfig: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[TAX_CONFIG_KEY] ?: ""
    }

    suspend fun setTaxConfig(configJson: String) {
        context.dataStore.edit { preferences ->
            preferences[TAX_CONFIG_KEY] = configJson
        }
    }
}
