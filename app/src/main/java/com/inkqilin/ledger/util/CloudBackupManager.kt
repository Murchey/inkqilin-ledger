package com.inkqilin.ledger.util

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.system.Os
import android.util.Base64
import android.database.sqlite.SQLiteDatabaseCorruptException
import androidx.room.Room
import androidx.room.RoomDatabase
import com.inkqilin.ledger.data.migrations.RoomMigrations
import com.inkqilin.ledger.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** 个人账本云备份：导出 Room 库 zip → COS 私有桶 */
object CloudBackupManager {
    private const val DB_NAME = BackupEntries.DATABASE
    private const val SETTINGS_ENTRY = BackupEntries.SETTINGS
    private const val SECRETS_ENTRY = BackupEntries.SECRETS
    private const val MANIFEST_ENTRY = BackupEntries.MANIFEST
    private const val SAFETY_ARCHIVE_NAME = "ledger_safety_v2.zip"
    private const val SAFETY_KEY_NAME = "ledger_safety_v2.key"
    private const val SAFETY_BUNDLE_NAME = "ledger_safety.iqstate"
    private val operationMutex = Mutex()

    /** 串行化本地、云端、手动备份及恢复，避免同时复制数据库文件。 */
    suspend fun <T> withBackupOperation(block: suspend () -> T): T =
        operationMutex.withLock { block() }

    private fun prefixOf(config: CosConfig): String =
        config.prefix.trim().trimEnd('/').ifBlank { "backups/v1" }

    data class LocalExport(val bytes: ByteArray, val fileName: String, val size: Long) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is LocalExport) return false
            return fileName == other.fileName && size == other.size && bytes.contentEquals(other.bytes)
        }

        override fun hashCode(): Int {
            var result = bytes.contentHashCode()
            result = 31 * result + fileName.hashCode()
            result = 31 * result + size.hashCode()
            return result
        }
    }

    /** 备份数据库版本（采集快照时读取）。 */
    private fun databaseSchemaVersion(context: Context): Int = runCatching {
        AppDatabase.getDatabase(context).openHelper.writableDatabase.version
    }.getOrDefault(0)

    private fun appVersionInfo(context: Context): Pair<String, Long> = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val code = if (android.os.Build.VERSION.SDK_INT >= 28) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION") val legacy = info.versionCode.toLong()
            legacy
        }
        (info.versionName ?: "") to code
    }.getOrDefault("" to 0L)

    /** 通过 SQLite 事务读取逻辑快照，事务期间阻止并发写入，兼容最低 Android 版本。 */
    internal fun captureConsistentDatabase(context: Context): ByteArray {
        val source = AppDatabase.getDatabase(context).openHelper.writableDatabase
        val file = File.createTempFile("ledger_snapshot_", ".db", context.cacheDir)
        fun quote(name: String): String = "\"" + name.replace("\"", "\"\"") + "\""
        try {
            SQLiteDatabase.openDatabase(
                file.path, null, SQLiteDatabase.CREATE_IF_NECESSARY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            ).use { target ->
                source.beginTransactionNonExclusive()
                try {
                    target.beginTransaction()
                    try {
                        val tables = linkedMapOf<String, String>()
                        source.query("SELECT name, sql FROM sqlite_master WHERE type = 'table' AND sql IS NOT NULL ORDER BY name").use { cursor ->
                            while (cursor.moveToNext()) tables[cursor.getString(0)] = cursor.getString(1)
                        }
                        tables.filterKeys { !it.startsWith("sqlite_") }.forEach { (name, sql) ->
                            if (name == "android_metadata") target.execSQL("DROP TABLE IF EXISTS android_metadata")
                            target.execSQL(sql)
                        }
                        val copyOrder = tables.keys.filterNot { it.startsWith("sqlite_") } +
                            listOfNotNull("sqlite_sequence".takeIf(tables::containsKey))
                        copyOrder.forEach { name ->
                            val quoted = quote(name)
                            // AUTOINCREMENT may already have created sqlite_sequence while copying other tables.
                            target.execSQL("DELETE FROM $quoted")
                            source.query("SELECT * FROM $quoted").use { rows ->
                                val placeholders = List(rows.columnCount) { "?" }.joinToString(",")
                                target.compileStatement("INSERT INTO $quoted VALUES ($placeholders)").use { insert ->
                                    while (rows.moveToNext()) {
                                        insert.clearBindings()
                                        for (column in 0 until rows.columnCount) {
                                            val index = column + 1
                                            when (rows.getType(column)) {
                                                android.database.Cursor.FIELD_TYPE_NULL -> insert.bindNull(index)
                                                android.database.Cursor.FIELD_TYPE_INTEGER -> insert.bindLong(index, rows.getLong(column))
                                                android.database.Cursor.FIELD_TYPE_FLOAT -> insert.bindDouble(index, rows.getDouble(column))
                                                android.database.Cursor.FIELD_TYPE_BLOB -> insert.bindBlob(index, rows.getBlob(column))
                                                else -> insert.bindString(index, rows.getString(column))
                                            }
                                        }
                                        insert.executeInsert()
                                    }
                                }
                            }
                        }
                        source.query("SELECT sql FROM sqlite_master WHERE type IN ('index', 'view', 'trigger') AND sql IS NOT NULL ORDER BY type, name").use { cursor ->
                            while (cursor.moveToNext()) target.execSQL(cursor.getString(0))
                        }
                        target.version = source.version
                        target.setTransactionSuccessful()
                    } finally {
                        target.endTransaction()
                    }
                    source.setTransactionSuccessful()
                } finally {
                    source.endTransaction()
                }
            }
            return prepareRestoreDatabase(context, file.readBytes(), null)
        } finally {
            SQLiteDatabase.deleteDatabase(file)
        }
    }

    private fun zipEntryTimeFor(file: File): Long = file.lastModified().takeIf { it > 0L } ?: 0L

    /**
     * 构建 v2 备份 zip（尚未做整包密码加密）。
     * 内容：一致数据库快照、全部记账相册图片、首页背景图、普通设置、
     * 以及仅当 [encrypted] 为 true 时提供的可迁移凭据，最后附 SHA-256 清单。
     * 任一数据读取或设置导出失败都会中止备份，不再静默生成不完整备份。
     */
    private suspend fun buildBackupArchiveUnlocked(
        context: Context,
        encrypted: Boolean,
        auto: Boolean
    ): LocalExport = withContext(Dispatchers.IO) {
        val db = AppDatabase.getDatabase(context)
        db.openHelper.writableDatabase.query("PRAGMA quick_check").use { cursor ->
            if (!cursor.moveToFirst() || cursor.getString(0) != "ok") {
                error("数据库完整性检查失败，已取消备份")
            }
        }
        // captureConsistentDatabase holds one read transaction while enumerating every table,
        // so concurrent Room writers cannot produce a torn main/WAL snapshot.
        val snapshotDb = captureConsistentDatabase(context)

        val entries = linkedMapOf<String, ByteArray>()
        val entryTimes = mutableMapOf<String, Long>()
        entries[DB_NAME] = snapshotDb

        // 记账相册：全部私有图片，逐张入包；读取失败时让整个备份失败。
        val albumDir = File(context.filesDir, BackupEntries.ALBUM_PREFIX.removeSuffix("/"))
        albumDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name }?.forEach { f ->
            val entryName = BackupEntries.albumEntryName(f.name)
            entries[entryName] = f.readBytes()
            entryTimes[entryName] = zipEntryTimeFor(f)
        }
        // 首页背景图（filesDir/home_bg_image*），恢复时会把设置中的绝对路径重定位到本机。
        context.filesDir.listFiles()?.filter {
            it.isFile && (it.name == BackupEntries.HOME_BACKGROUND_FILE_PREFIX ||
                it.name.startsWith(BackupEntries.HOME_BACKGROUND_FILE_PREFIX + "_"))
        }?.sortedBy { it.name }?.forEach { f ->
            val entryName = BackupEntries.homeBackgroundEntryName(f.name)
            entries[entryName] = f.readBytes()
            entryTimes[entryName] = zipEntryTimeFor(f)
        }

        val payload = ThemeManager(context).exportBackupSettings(includeSecrets = encrypted)
        entries[SETTINGS_ENTRY] = payload.settingsJson.toByteArray(Charsets.UTF_8)
        if (encrypted) {
            val secretsJson = payload.secretsJson ?: error("加密备份未生成凭据快照")
            entries[BackupEntries.SECRETS] = secretsJson.toByteArray(Charsets.UTF_8)
        }

        val (appVersionName, appVersionCode) = appVersionInfo(context)
        val manifest = BackupManifest(
            formatVersion = BackupManifest.CURRENT_FORMAT_VERSION,
            createdAt = System.currentTimeMillis(),
            appVersionName = appVersionName,
            appVersionCode = appVersionCode,
            databaseVersion = databaseSchemaVersion(context),
            encrypted = encrypted,
            secretsIncluded = encrypted,
            entries = entries.mapValues { (_, bytes) ->
                BackupEntryInfo(size = bytes.size.toLong(), sha256 = BackupDigest.sha256Hex(bytes))
            }
        )
        entries[MANIFEST_ENTRY] = manifest.encode().toByteArray(Charsets.UTF_8)

        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            entries.forEach { (name, bytes) ->
                val zipEntry = ZipEntry(name)
                entryTimes[name]?.takeIf { it > 0L }?.let { zipEntry.time = it }
                zos.putNextEntry(zipEntry)
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date()) +
            "_" + UUID.randomUUID().toString().take(8)
        val fileName = when {
            auto && encrypted -> "auto_backup_${ts}_enc.zip"
            auto -> "auto_backup_$ts.zip"
            encrypted -> "ledger_${ts}_enc.zip"
            else -> "ledger_$ts.zip"
        }
        val raw = bos.toByteArray()
        LocalExport(raw, fileName, raw.size.toLong())
    }

    /**
     * 导出完整备份；若 [password] 非空则 AES-GCM 加密整包，并在加密包内附带可迁移凭据。
     * [auto] 为 true 时使用自动备份文件名（与手动备份区分）。
     */
    suspend fun exportDatabaseZip(
        context: Context,
        password: CharArray? = null,
        auto: Boolean = false
    ): LocalExport = withBackupOperation {
        exportDatabaseZipUnlocked(context, password, auto)
    }

    private suspend fun exportDatabaseZipUnlocked(
        context: Context,
        password: CharArray? = null,
        auto: Boolean = false
    ): LocalExport = withContext(Dispatchers.IO) {
        val encrypted = password != null && password.isNotEmpty()
        val rawZip = buildBackupArchiveUnlocked(context, encrypted, auto)
        if (!encrypted) {
            rawZip
        } else {
            val bytes = BackupCrypto.encrypt(rawZip.bytes, password!!)
            rawZip.copy(bytes = bytes, size = bytes.size.toLong())
        }
    }

    /** 上传备份到 COS；password 非空则加密 */
    suspend fun uploadBackup(
        context: Context,
        config: CosConfig,
        password: CharArray? = null,
        auto: Boolean = false
    ): CosObjectMeta {
        return withBackupOperation {
            val export = exportDatabaseZipUnlocked(context, password, auto)
            val key = "${prefixOf(config)}/${export.fileName}"
            CosClient.putObject(
                config = config,
                key = key,
                bytes = export.bytes,
                contentType = "application/octet-stream"
            )
            if (!CosClient.objectExists(config, key)) {
                error("云端备份上传后未找到对象")
            }
            CosObjectMeta(
                key = key,
                size = export.size,
                lastModified = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
            )
        }
    }

    /** 删除云端 auto_backup*（仅自动备份，不动手动备份） */
    suspend fun deletePreviousAutoCloudBackups(config: CosConfig, keepKey: String? = null): String? =
        withBackupOperation {
            val items = runCatching { listBackups(config) }
                .getOrElse { return@withBackupOperation "列出旧自动备份失败：${it.message ?: "未知错误"}" }
            val failures = items
                .filter {
                    it.key != keepKey && it.key.substringAfterLast('/').startsWith("auto_backup")
                }
                .mapNotNull { item ->
                    runCatching { deleteBackup(config, item.key) }
                        .exceptionOrNull()
                        ?.let { "${item.key.substringAfterLast('/')}：${it.message ?: "删除失败"}" }
                }
            failures.takeIf { it.isNotEmpty() }?.joinToString("；")
        }

    suspend fun uploadWebDavBackup(context: Context, config: WebDavConfig, password: CharArray? = null, auto: Boolean = false): WebDavObjectMeta {
        val export = exportDatabaseZip(context, password, auto)
        WebDavClient.putObject(config, export.fileName, export.bytes)
        return WebDavObjectMeta(export.fileName, export.size, SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date()))
    }

    suspend fun listWebDavBackups(config: WebDavConfig): List<WebDavObjectMeta> = WebDavClient.listObjects(config)

    suspend fun downloadAndRestoreWebDav(context: Context, config: WebDavConfig, name: String, password: CharArray? = null): Unit = withBackupOperation {
        withContext(Dispatchers.IO) {
            val raw = WebDavClient.getObject(config, name)
            val encryptedTransport = BackupCrypto.isEncrypted(raw)
            val zip = if (encryptedTransport) BackupCrypto.decrypt(raw, password ?: charArrayOf()) else raw
            restoreZipBytes(context, zip, encryptedTransport = encryptedTransport)
        }
    }

    suspend fun deleteWebDavBackup(config: WebDavConfig, name: String) = withBackupOperation { WebDavClient.deleteObject(config, name) }

    suspend fun deletePreviousAutoWebDavBackups(config: WebDavConfig, keepName: String? = null): String? {
        val items = runCatching { listWebDavBackups(config) }.getOrElse { return "列出旧自动备份失败：${it.message ?: "未知错误"}" }
        val failures = items.filter { it.path != keepName && it.path.startsWith("auto_backup") }.mapNotNull { item ->
            runCatching { WebDavClient.deleteObject(config, item.path) }.exceptionOrNull()?.let { item.path }
        }
        return failures.takeIf { it.isNotEmpty() }?.joinToString("、")
    }

    /** 列出云端备份 */
    suspend fun listBackups(config: CosConfig): List<CosObjectMeta> {
        return CosClient.listObjects(config, "${prefixOf(config)}/")
            .filter { it.key.endsWith(".zip") }
    }

    /**
     * 下载并恢复数据库；若为加密包须提供 [password]。
     */
    suspend fun downloadAndRestore(
        context: Context,
        config: CosConfig,
        key: String,
        password: CharArray? = null
    ): Unit = withBackupOperation {
        withContext(Dispatchers.IO) {
            val raw = CosClient.getObject(config, key)
            val encryptedTransport = BackupCrypto.isEncrypted(raw)
            val zipBytes = if (encryptedTransport) {
                BackupCrypto.decrypt(raw, password ?: charArrayOf())
            } else {
                raw
            }
            restoreZipBytes(context, zipBytes, encryptedTransport = encryptedTransport)
        }
    }

    /** 读取文件头判断是否加密备份 */
    fun isLocalBackupEncrypted(file: File): Boolean {
        if (!file.exists() || file.length() < 5) return false
        val header = ByteArray(5)
        file.inputStream().use { input ->
            var read = 0
            while (read < 5) {
                val n = input.read(header, read, 5 - read)
                if (n < 0) break
                read += n
            }
            if (read < 5) return false
        }
        return header[0] == 'I'.code.toByte() &&
            header[1] == 'Q'.code.toByte() &&
            header[2] == 'B'.code.toByte() &&
            header[3] == 'K'.code.toByte() &&
            header[4] == '1'.code.toByte()
    }

    private fun hasSqliteMagic(bytes: ByteArray): Boolean {
        // "SQLite format 3\0"
        val magic = byteArrayOf(
            0x53, 0x51, 0x4C, 0x69, 0x74, 0x65, 0x20, 0x66,
            0x6F, 0x72, 0x6D, 0x61, 0x74, 0x20, 0x33, 0x00
        )
        if (bytes.size < magic.size) return false
        for (i in magic.indices) {
            if (bytes[i] != magic[i]) return false
        }
        return true
    }

    /** 在临时数据库上合并备份 WAL、执行迁移和完整性检查。 */
    internal fun prepareRestoreDatabase(context: Context, main: ByteArray, wal: ByteArray?): ByteArray {
        require(main.size >= 100 && hasSqliteMagic(main)) { "备份数据库头无效" }
        val name = "restore_check_" + UUID.randomUUID()
        val file = context.getDatabasePath(name)
        try {
            file.parentFile?.mkdirs()
            file.writeBytes(main)
            if (wal != null && wal.isNotEmpty()) File(file.path + "-wal").writeBytes(wal)
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY) {
                throw SQLiteDatabaseCorruptException("备份数据库已损坏")
            }.use { source ->
                source.rawQuery("PRAGMA quick_check", null).use { cursor ->
                    check(cursor.moveToFirst() && cursor.getString(0) == "ok") { "备份数据库完整性检查失败" }
                }
                source.rawQuery("SELECT 1 FROM transactions LIMIT 1", null).use { it.moveToFirst() }
            }
            val database = Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, name)
                .addMigrations(*RoomMigrations.ALL)
                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                .build()
            try {
                database.openHelper.writableDatabase.query("PRAGMA quick_check").use { cursor ->
                    check(cursor.moveToFirst() && cursor.getString(0) == "ok") { "备份数据库完整性检查失败" }
                }
            } finally {
                database.close()
            }
            check(File(file.path + "-wal").length() == 0L) { "无法合并备份日志" }
            return file.readBytes()
        } finally {
            context.deleteDatabase(name)
        }
    }

    private data class RestoredFile(val bytes: ByteArray, val lastModified: Long)
    private data class ZipContents(val files: Map<String, ByteArray>, val times: Map<String, Long>)
    private data class ParsedRestore(
        val databaseBytes: ByteArray,
        val settings: Map<String, Any>,
        val secrets: Map<String, String>?,
        val fullSnapshot: Boolean,
        val albumPhotos: Map<String, RestoredFile>,
        val homeBackgrounds: Map<String, RestoredFile>
    )

    private fun readZipContents(zipBytes: ByteArray): ZipContents {
        val files = linkedMapOf<String, ByteArray>()
        val times = linkedMapOf<String, Long>()
        try {
            ZipInputStream(zipBytes.inputStream()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val name = entry.name
                        if (files.containsKey(name)) {
                            throw IllegalArgumentException("备份包包含重复条目：$name")
                        }
                        files[name] = zis.readBytes()
                        times[name] = entry.time
                    }
                    zis.closeEntry()
                }
            }
        } catch (e: IllegalArgumentException) {
            throw e
        } catch (e: Exception) {
            error("备份包无法解析，已取消恢复：${e.message}")
        }
        return ZipContents(files, times)
    }

    private fun decodeSettingsStrict(bytes: ByteArray): Map<String, Any> =
        try {
            BackupSettingsCodec.decodeSettings(bytes.toString(Charsets.UTF_8))
        } catch (e: Exception) {
            throw IllegalArgumentException("备份设置已损坏，已取消恢复：${e.message}", e)
        }

    /**
     * 在改动任何本机数据前完成全部校验：
     * - v2：清单格式、条目集合、大小与 SHA-256、整包加密标记、设置与凭据可解析；
     * - v1：沿用旧兼容路径（没有清单/凭据/背景图）；
     * - 数据库在临时文件合并 WAL、迁移并 quick_check。
     */
    private fun parseRestoreArchive(context: Context, zipBytes: ByteArray, encryptedTransport: Boolean): ParsedRestore {
        val zip = readZipContents(zipBytes)
        val files = zip.files
        val manifestBytes = files[MANIFEST_ENTRY]
        val fullSnapshot = manifestBytes != null
        var settings: Map<String, Any>
        var secrets: Map<String, String>? = null
        if (manifestBytes != null) {
            val manifest = try {
                BackupManifest.decode(manifestBytes.toString(Charsets.UTF_8))
            } catch (e: Exception) {
                throw IllegalArgumentException("备份清单无法解析，已取消恢复：${e.message}", e)
            }
            if (manifest.formatVersion > BackupManifest.CURRENT_FORMAT_VERSION) {
                throw IllegalArgumentException("备份来自更新版本的应用（格式 v${manifest.formatVersion}），请先升级应用再恢复")
            }
            if (manifest.encrypted != encryptedTransport) {
                throw IllegalArgumentException("备份加密标记不一致，已取消恢复")
            }
            if (manifest.secretsIncluded && !encryptedTransport) {
                throw IllegalArgumentException("该备份包含凭据但未加密，已拒绝恢复")
            }
            val payloadNames = files.keys - MANIFEST_ENTRY
            val missing = manifest.entries.keys - payloadNames
            val extra = payloadNames - manifest.entries.keys
            if (missing.isNotEmpty() || extra.isNotEmpty()) {
                throw IllegalArgumentException("备份包条目与清单不一致，已取消恢复（缺少：${missing.take(3).joinToString()}；多余：${extra.take(3).joinToString()}）")
            }
            manifest.entries.forEach { (name, info) ->
                if (!BackupEntries.isKnownPayloadEntry(name)) {
                    throw IllegalArgumentException("备份包含不支持的数据条目：$name，已取消恢复")
                }
                val bytes = files[name]
                    ?: throw IllegalArgumentException("备份缺少条目：$name，已取消恢复")
                if (bytes.size.toLong() != info.size || BackupDigest.sha256Hex(bytes) != info.sha256) {
                    throw IllegalArgumentException("备份条目校验失败，文件可能已损坏：$name")
                }
            }
            if (!manifest.secretsIncluded && files.containsKey(SECRETS_ENTRY)) {
                throw IllegalArgumentException("备份凭据标记不一致，已取消恢复")
            }
            val settingsBytes = files[SETTINGS_ENTRY]
                ?: throw IllegalArgumentException("备份缺少应用设置，已取消恢复")
            settings = decodeSettingsStrict(settingsBytes)
            if (manifest.secretsIncluded) {
                val secretBytes = files[SECRETS_ENTRY]
                    ?: throw IllegalArgumentException("备份缺少凭据快照，已取消恢复")
                secrets = try {
                    BackupSettingsCodec.decodeSecrets(secretBytes.toString(Charsets.UTF_8))
                } catch (e: Exception) {
                    throw IllegalArgumentException("备份凭据快照已损坏，已取消恢复", e)
                }
            }
        } else {
            // 旧版备份：没有清单、没有背景图、没有可迁移凭据；设置按旧规则合并。
            if (files.containsKey(SECRETS_ENTRY)) {
                throw IllegalArgumentException("未加密备份不能包含凭据快照，已取消恢复")
            }
            settings = files[SETTINGS_ENTRY]?.let { bytes ->
                try { BackupSettingsCodec.decodeSettings(bytes.toString(Charsets.UTF_8), allowLegacyExcludedKeys = true) }
                catch (e: Exception) { throw IllegalArgumentException("旧版备份设置无法解析：${e.message}", e) }
            } ?: emptyMap()
        }
        val mainDb = files[DB_NAME]
            ?: error("备份包中缺少 $DB_NAME，已取消恢复")
        if (mainDb.size < 100 || !hasSqliteMagic(mainDb)) {
            error("备份包中的数据库无效或已损坏，已取消恢复")
        }
        val validatedDb = try {
            prepareRestoreDatabase(context, mainDb, files["$DB_NAME-wal"])
        } catch (e: Exception) {
            throw IllegalArgumentException("备份损坏或数据库版本不兼容，已取消恢复", e)
        }
        val albumPhotos = linkedMapOf<String, RestoredFile>()
        val homeBackgrounds = linkedMapOf<String, RestoredFile>()
        files.forEach { (name, bytes) ->
            when {
                BackupEntries.isAlbumEntry(name) -> {
                    val fileName = name.removePrefix(BackupEntries.ALBUM_PREFIX)
                    albumPhotos[fileName] = RestoredFile(bytes, zip.times[name] ?: 0L)
                }
                BackupEntries.isHomeBackgroundEntry(name) -> {
                    val fileName = name.removePrefix(BackupEntries.HOME_BACKGROUND_PREFIX)
                    homeBackgrounds[fileName] = RestoredFile(bytes, zip.times[name] ?: 0L)
                }
                fullSnapshot && name != DB_NAME && name != "$DB_NAME-wal" &&
                    name != SETTINGS_ENTRY && name != SECRETS_ENTRY && name != MANIFEST_ENTRY -> {
                    throw IllegalArgumentException("备份包含无法识别的数据条目：$name，已取消恢复")
                }
            }
        }

        val normalizedSettings = settings.toMutableMap()
        val homePathKey = "home_bg_image_path"
        val savedHomePath = normalizedSettings[homePathKey] as? String
        if (fullSnapshot) {
            if (!savedHomePath.isNullOrBlank()) {
                val fileName = File(savedHomePath).name
                if (homeBackgrounds.containsKey(fileName)) {
                    // 设置里保存的是旧设备的绝对路径：重定位到本机私有目录。
                    normalizedSettings[homePathKey] = File(context.filesDir, fileName).absolutePath
                } else {
                    normalizedSettings.remove(homePathKey)
                }
            }
        } else if (!savedHomePath.isNullOrBlank() && !File(savedHomePath).exists()) {
            // 旧包没有背景图文件，保留本机原背景，不让失效路径覆盖。
            normalizedSettings.remove(homePathKey)
        }
        return ParsedRestore(
            databaseBytes = validatedDb,
            settings = normalizedSettings,
            secrets = secrets,
            fullSnapshot = fullSnapshot,
            albumPhotos = albumPhotos,
            homeBackgrounds = homeBackgrounds
        )
    }

    private fun preRestoreDir(context: Context): File =
        File(localBackupDir(context), "pre_restore").apply { mkdirs() }

    private fun writeAtomically(target: File, write: (java.io.FileOutputStream) -> Unit) {
        val parent = checkNotNull(target.parentFile)
        check(parent.isDirectory || parent.mkdirs()) { "无法创建目标目录" }
        val tmp = File.createTempFile(".ledger-", ".tmp", parent)
        try {
            tmp.outputStream().use { output ->
                write(output)
                output.fd.sync()
            }
            Os.rename(tmp.absolutePath, target.absolutePath)
        } finally {
            tmp.delete()
        }
    }

    private data class SafetyArchive(val bytes: ByteArray, val rawDatabaseFiles: Boolean)

    /** 保留损坏库的原始文件，健康备份仍可用于救灾。 */
    private suspend fun buildSafetyArchive(context: Context): SafetyArchive {
        // Preserve raw bytes before opening Room: SQLite corruption handling can remove the broken file.
        val originalDatabaseFiles = withContext(Dispatchers.IO) {
            listOf(DB_NAME, "$DB_NAME-wal", "$DB_NAME-shm", "$DB_NAME-journal").mapNotNull { name ->
                val file = context.getDatabasePath(name)
                if (file.isFile) name to file.readBytes() else null
            }.toMap()
        }
        return try {
            SafetyArchive(buildBackupArchiveUnlocked(context, encrypted = true, auto = false).bytes, false)
        } catch (validationFailure: Exception) {
            withContext(Dispatchers.IO) {
                val entries = linkedMapOf<String, ByteArray>().apply { putAll(originalDatabaseFiles) }
                val albumDir = File(context.filesDir, BackupEntries.ALBUM_PREFIX.removeSuffix("/"))
                albumDir.listFiles()?.filter { it.isFile }?.forEach { file ->
                    entries[BackupEntries.albumEntryName(file.name)] = file.readBytes()
                }
                context.filesDir.listFiles()?.filter { file ->
                    file.isFile && (file.name == BackupEntries.HOME_BACKGROUND_FILE_PREFIX ||
                        file.name.startsWith(BackupEntries.HOME_BACKGROUND_FILE_PREFIX + "_"))
                }?.forEach { file -> entries[BackupEntries.homeBackgroundEntryName(file.name)] = file.readBytes() }
                val payload = ThemeManager(context).exportBackupSettings(includeSecrets = true)
                entries[SETTINGS_ENTRY] = payload.settingsJson.toByteArray(Charsets.UTF_8)
                payload.secretsJson?.let { entries[SECRETS_ENTRY] = it.toByteArray(Charsets.UTF_8) }
                check(entries.isNotEmpty()) { "没有可创建安全副本的数据：${validationFailure.message}" }
                val output = ByteArrayOutputStream()
                ZipOutputStream(output).use { zip -> entries.forEach { (name, bytes) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                    zip.closeEntry()
                } }
                SafetyArchive(output.toByteArray(), true)
            }
        }
    }

    /**
     * 恢复前完整安全副本：与普通 v2 备份同构（含凭据），再用随机 256 位口令做整包加密。
     * 随机口令由 Android Keystore 加密后保存于私有目录，安全副本本身不落盘明文凭据。
     */
    private fun createSafetyArchive(context: Context) {
        val safetyArchive = kotlinx.coroutines.runBlocking { buildSafetyArchive(context) }
        val randomBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val password = Base64.encodeToString(randomBytes, Base64.NO_WRAP).toCharArray()
        randomBytes.fill(0)
        val (keyCiphertext, encryptedZip) = try {
            BackupSecretStore().encrypt(String(password)) to BackupCrypto.encrypt(safetyArchive.bytes, password)
        } finally {
            password.fill('\u0000')
        }
        val dir = preRestoreDir(context)
        writeAtomically(File(dir, SAFETY_BUNDLE_NAME)) { output ->
            // 解锁信息和加密包原子提交，避免中断时两代副本错配。
            DataOutputStream(output).apply {
                writeUTF("IQSAFE2")
                writeUTF(keyCiphertext)
                writeBoolean(safetyArchive.rawDatabaseFiles)
                write(encryptedZip)
            }
        }
        // 完整安全副本已建立，旧版仅数据库副本可以清理。
        listOf(
            File(dir, SAFETY_ARCHIVE_NAME),
            File(dir, SAFETY_KEY_NAME),
            safetyBackupFile(context),
            File(safetyBackupFile(context).path + "-wal"),
            File(safetyBackupFile(context).path + "-shm")
        ).forEach { runCatching { it.delete() } }
    }

    /** 把已校验的完整状态写入本机。DB / 相册 / 背景图 / 设置全部写失败则抛出交由上层回滚。 */
    private fun commitRestorable(context: Context, state: ParsedRestore) {
        replaceDatabaseFiles(context, mapOf(DB_NAME to state.databaseBytes))
        val albumDir = File(context.filesDir, BackupEntries.ALBUM_PREFIX.removeSuffix("/"))
        if (state.fullSnapshot) {
            // v2 完整快照：相册与首页背景图都按备份时的集合精确替换（多出的本机文件一并移除）。
            replaceOwnedFiles(dir = albumDir, files = state.albumPhotos)
            replaceOwnedFiles(
                dir = context.filesDir,
                files = state.homeBackgrounds,
                owned = { name ->
                    name == BackupEntries.HOME_BACKGROUND_FILE_PREFIX ||
                        name.startsWith(BackupEntries.HOME_BACKGROUND_FILE_PREFIX + "_")
                }
            )
        } else {
            // 旧版备份只合入它确实带有的相册图片；没有背景图条目，不能删除本机背景。
            writeRestoredFiles(albumDir, state.albumPhotos)
        }
        kotlinx.coroutines.runBlocking {
            ThemeManager(context).restoreBackupSettings(state.settings, state.secrets, state.fullSnapshot)
        }
    }

    private fun isHomeBackgroundFile(name: String): Boolean =
        name == BackupEntries.HOME_BACKGROUND_FILE_PREFIX || name.startsWith(BackupEntries.HOME_BACKGROUND_FILE_PREFIX + "_")

    private fun replaceDatabaseFiles(context: Context, files: Map<String, ByteArray>) {
        AppDatabase.closeAndClear()
        com.inkqilin.ledger.data.repository.LedgerRepositories.clear()
        listOf(DB_NAME, "$DB_NAME-wal", "$DB_NAME-shm", "$DB_NAME-journal").forEach { name ->
            val file = context.getDatabasePath(name)
            val bytes = files[name]
            if (bytes != null) writeAtomically(file) { it.write(bytes) }
            else check(!file.exists() || file.delete()) { "无法移除旧数据库文件：$name" }
        }
    }

    private fun replaceOwnedFiles(
        dir: File,
        files: Map<String, RestoredFile>,
        owned: (String) -> Boolean = { true }
    ) {
        if (dir.exists()) checkNotNull(dir.listFiles()) { "无法读取目标目录：${dir.name}" }.forEach { existing ->
            // 只删除本函数拥有且匹配的名字；filesDir 下同时住着 backups / datastore 等目录，绝不能顺手清掉。
            if (existing.isFile && owned(existing.name) && existing.name !in files) {
                check(existing.delete()) { "无法移除旧文件：${existing.name}" }
            }
        }
        writeRestoredFiles(dir, files)
    }

    private fun writeRestoredFiles(dir: File, files: Map<String, RestoredFile>) {
        if (files.isEmpty()) return
        check(dir.isDirectory || dir.mkdirs()) { "无法创建目标目录：${dir.name}" }
        files.forEach { (name, file) ->
            if (!BackupEntries.isPlainFileName(name)) error("备份包含非法文件名：$name")
            val target = File(dir, name)
            writeAtomically(target) { it.write(file.bytes) }
            if (file.lastModified > 0L) target.setLastModified(file.lastModified)
        }
    }

    private fun applyRestoreZip(context: Context, zipBytes: ByteArray, encryptedTransport: Boolean, createSafety: Boolean) {
        val state = parseRestoreArchive(context, zipBytes, encryptedTransport)
        if (createSafety) {
            try {
                createSafetyArchive(context)
            } catch (e: Exception) {
                throw IllegalStateException("无法创建恢复前安全副本，已取消恢复：${e.message}", e)
            }
        }
        try {
            commitRestorable(context, state)
        } catch (e: Exception) {
            if (!createSafety) throw e
            try {
                restoreFromSafetyArchive(context, allowRawRollback = true)
            } catch (rollbackError: Exception) {
                throw IllegalStateException("恢复写入失败且回滚失败：${e.message}；回滚错误：${rollbackError.message}", e)
            }
            throw IllegalStateException("恢复写入失败，已回滚到恢复前：${e.message}", e)
        }
    }

    private fun restoreFromSafetyArchive(context: Context, allowRawRollback: Boolean = false) {
        val dir = preRestoreDir(context)
        val bundle = File(dir, SAFETY_BUNDLE_NAME)
        val (keyCiphertext, encryptedZip, raw) = if (bundle.isFile) {
            DataInputStream(bundle.inputStream().buffered()).use { input ->
                check(input.readUTF() == "IQSAFE2") { "无法识别安全副本格式" }
                val key = input.readUTF()
                val rawDatabaseFiles = input.readBoolean()
                Triple(key, input.readBytes(), rawDatabaseFiles)
            }
        } else {
            val archive = File(dir, SAFETY_ARCHIVE_NAME)
            val keyFile = File(dir, SAFETY_KEY_NAME)
            check(archive.isFile && keyFile.isFile) { "没有找到完整安全副本" }
            Triple(keyFile.readText(Charsets.UTF_8).trim(), archive.readBytes(), false)
        }
        check(!raw || allowRawRollback) { "此安全副本保存的是已损坏的原数据库，仅供此次恢复失败时回滚" }
        val password = BackupSecretStore().decrypt(keyCiphertext)
        if (password.isBlank()) error("安全副本密钥不可用，无法读取安全副本")
        val passwordChars = password.toCharArray()
        val zipBytes = try {
            BackupCrypto.decrypt(encryptedZip, passwordChars)
        } finally {
            passwordChars.fill('\u0000')
        }
        if (raw) restoreRawSafetyArchive(context, zipBytes)
        else applyRestoreZip(context, zipBytes, encryptedTransport = true, createSafety = false)
    }

    private fun restoreRawSafetyArchive(context: Context, zipBytes: ByteArray) {
        val zip = readZipContents(zipBytes)
        val settings = decodeSettingsStrict(zip.files.getValue(SETTINGS_ENTRY)).toMutableMap()
        val secrets = BackupSettingsCodec.decodeSecrets(zip.files.getValue(SECRETS_ENTRY).toString(Charsets.UTF_8))
        val photos = zip.files.filterKeys(BackupEntries::isAlbumEntry).map { (name, bytes) ->
            name.removePrefix(BackupEntries.ALBUM_PREFIX) to RestoredFile(bytes, zip.times[name] ?: -1L)
        }.toMap()
        val backgrounds = zip.files.filterKeys(BackupEntries::isHomeBackgroundEntry).map { (name, bytes) ->
            name.removePrefix(BackupEntries.HOME_BACKGROUND_PREFIX) to RestoredFile(bytes, zip.times[name] ?: -1L)
        }.toMap()
        replaceDatabaseFiles(context, zip.files)
        replaceOwnedFiles(File(context.filesDir, "album_photos"), photos)
        replaceOwnedFiles(context.filesDir, backgrounds, ::isHomeBackgroundFile)
        kotlinx.coroutines.runBlocking { ThemeManager(context).restoreBackupSettings(settings, secrets, true) }
    }

    /**
     * 用备份 zip 替换本机全部应用数据与设置。
     * v2 包先做清单与 SHA-256 校验；任何写入前先生成完整安全副本，写入失败自动回滚。
     * [encryptedTransport] 标记调用方是否已用备份密码解开整包加密。
     */
    fun restoreZipBytes(context: Context, zipBytes: ByteArray, encryptedTransport: Boolean = false) {
        if (zipBytes.isEmpty()) error("备份内容为空，已取消恢复")
        applyRestoreZip(context, zipBytes, encryptedTransport, createSafety = true)
    }

    /** 删除云端对象，并确认远端已不存在 */
    suspend fun deleteBackup(config: CosConfig, key: String) {
        CosClient.deleteObject(config, key)
        val stillThere = runCatching { CosClient.objectExists(config, key) }.getOrDefault(true)
        if (stillThere) {
            error("云端对象删除后仍存在，请检查存储桶是否开启了版本控制")
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    // ── 本地备份（应用私有目录，卸载会丢失；可再导出到系统文件） ──

    fun localBackupDir(context: Context): File =
        File(context.filesDir, "backups").apply { mkdirs() }

    /** 生成备份写入应用私有 backups 目录；password 非空则加密 */
    suspend fun createLocalBackup(
        context: Context,
        password: CharArray? = null,
        auto: Boolean = false
    ): File =
        withBackupOperation {
            val export = exportDatabaseZipUnlocked(context, password, auto)
            withContext(Dispatchers.IO) {
                val target = File(localBackupDir(context), export.fileName)
                writeAtomically(target) { it.write(export.bytes) }
                target
            }
        }

    /** 自动备份文件（文件名以 auto_backup 开头） */
    fun listAutoLocalBackups(context: Context): List<File> =
        listLocalBackups(context).filter { it.name.startsWith("auto_backup") }

    /** 删除上一次自动备份（仅 auto_backup*，不动手动备份） */
    suspend fun deletePreviousAutoLocalBackups(context: Context, keepFile: File? = null): String? =
        withBackupOperation {
            val files = runCatching { listAutoLocalBackups(context) }
                .getOrElse { return@withBackupOperation "列出旧自动备份失败：${it.message ?: "未知错误"}" }
            val failures = files
                .filter { keepFile == null || it.absolutePath != keepFile.absolutePath }
                .mapNotNull { file ->
                    runCatching { deleteLocalBackup(file) }
                        .getOrDefault(false)
                        .let { deleted -> if (deleted) null else "${file.name}：删除失败" }
                }
            failures.takeIf { it.isNotEmpty() }?.joinToString("；")
        }

    fun listLocalBackups(context: Context): List<File> {
        val dir = localBackupDir(context)
        return dir.listFiles { f -> f.isFile && (f.name.endsWith(".zip") || f.name.endsWith(".iqbackup")) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    /**
     * 从系统文件选择器 Uri 导入备份到本地列表。
     * 接受明文 zip（PK 开头）或应用加密包（IQBK1）。
     */
    suspend fun importBackupFromUri(
        context: Context,
        uri: android.net.Uri,
        displayName: String?
    ): File = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("无法读取所选文件")
        if (bytes.size < 32) error("文件过小，不是有效备份")

        val isZip = bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        val isEnc = BackupCrypto.isEncrypted(bytes)
        if (!isZip && !isEnc) {
            error("不是账本备份文件（需为 zip 或本应用加密包）")
        }
        // 明文 zip 再验一下能否当 zip 打开
        if (isZip) {
            runCatching {
                java.util.zip.ZipInputStream(bytes.inputStream()).use { zis ->
                    if (zis.nextEntry == null) error("zip 为空")
                }
            }.getOrElse { error("zip 无法解析：${it.message}") }
        }

        var name = displayName?.substringAfterLast('/')?.trim().orEmpty()
            .ifBlank { "imported_${System.currentTimeMillis()}" }
        if (!name.endsWith(".zip") && !name.endsWith(".iqbackup")) {
            name = if (isEnc) "${name}_enc.zip" else "$name.zip"
        }
        // 避免覆盖已有文件
        var target = File(localBackupDir(context), name)
        var seq = 1
        while (target.exists()) {
            val base = name.substringBeforeLast('.')
            val ext = name.substringAfterLast('.')
            target = File(localBackupDir(context), "${base}_$seq.$ext")
            seq++
        }
        writeAtomically(target) { it.write(bytes) }
        target
    }

    // ── 恢复前安全副本 / 救灾 ──

    /** 兼容旧版的仅数据库安全副本路径；新流程以完整加密 zip 安全副本为准。 */
    fun safetyBackupFile(context: Context): File =
        File(File(localBackupDir(context), "pre_restore"), "ledger_database_safety.db")

    fun hasSafetyCopy(context: Context): Boolean {
        val dir = File(localBackupDir(context), "pre_restore")
        val bundle = File(dir, SAFETY_BUNDLE_NAME)
        if (bundle.isFile && bundle.length() > 100L) {
            // bundle header: UTF magic, UTF keystore ciphertext, boolean raw-database marker.
            return runCatching {
                DataInputStream(bundle.inputStream().buffered()).use { input ->
                    input.readUTF() == "IQSAFE2" && input.readUTF().isNotBlank() && !input.readBoolean()
                }
            }.getOrDefault(false)
        }
        val archive = File(dir, SAFETY_ARCHIVE_NAME)
        val key = File(dir, SAFETY_KEY_NAME)
        if (archive.isFile && archive.length() > 100L && key.isFile && key.length() > 0L) return true
        val legacy = safetyBackupFile(context)
        return legacy.isFile && legacy.length() > 100L
    }

    /**
     * 用恢复前安全副本还原完整应用状态（数据库 / 相册 / 背景图 / 设置与凭据）。
     * 完整安全副本不会在还原时被覆盖，方便再次回滚；旧版仅数据库副本仍按旧方式救灾。
     */
    suspend fun restoreFromSafetyCopy(context: Context) = withBackupOperation {
        withContext(Dispatchers.IO) {
            val archive = File(preRestoreDir(context), SAFETY_ARCHIVE_NAME)
            val key = File(preRestoreDir(context), SAFETY_KEY_NAME)
            val bundle = File(preRestoreDir(context), SAFETY_BUNDLE_NAME)
            if (bundle.isFile || (archive.isFile && key.isFile)) {
                val raw = if (bundle.isFile) runCatching {
                    DataInputStream(bundle.inputStream().buffered()).use { input ->
                        check(input.readUTF() == "IQSAFE2") { "无法识别安全副本格式" }
                        input.readUTF()
                        input.readBoolean()
                    }
                }.getOrDefault(true) else false
                check(!raw) { "该安全副本来自损坏数据库，仅能在恢复失败时自动回滚，不能手动覆盖当前应用" }
                restoreFromSafetyArchive(context)
            } else {
                val safety = safetyBackupFile(context)
                if (!safety.exists()) error("没有找到恢复前安全副本")
                val bytes = safety.readBytes()
                if (bytes.size < 100 || !hasSqliteMagic(bytes)) {
                    error("安全副本不是有效 SQLite，无法恢复")
                }
                val wal = File(safety.path + "-wal").takeIf(File::isFile)?.readBytes()
                val validated = prepareRestoreDatabase(context, bytes, wal)
                replaceDatabaseFiles(context, mapOf(DB_NAME to validated))
            }
        }
    }

    /** 调试/救灾：列出备份相关目录下的文件名 */
    fun describeLocalBackupFiles(context: Context): String {
        val dir = localBackupDir(context)
        val pre = File(dir, "pre_restore")
        val zips = listLocalBackups(context).joinToString { it.name }
        val pres = (pre.listFiles()?.joinToString { "${it.name}(${it.length()})" } ?: "无")
        val db = context.getDatabasePath(DB_NAME)
        val dbInfo = if (db.exists()) "${db.length()} bytes" else "不存在"
        return "当前库: $dbInfo\n本地 zip: ${zips.ifBlank { "无" }}\n安全副本目录: $pres"
    }

    suspend fun restoreLocalBackup(context: Context, file: File, password: CharArray? = null) =
        withBackupOperation {
            withContext(Dispatchers.IO) {
                if (!file.exists()) error("本地备份文件不存在")
                val raw = file.readBytes()
                val encryptedTransport = BackupCrypto.isEncrypted(raw)
                val zipBytes = if (encryptedTransport) {
                    BackupCrypto.decrypt(raw, password ?: charArrayOf())
                } else {
                    raw
                }
                restoreZipBytes(context, zipBytes, encryptedTransport = encryptedTransport)
            }
        }

    /**
     * 彻底删除本地备份：先用零字节覆写文件内容，再 unlink。
     * 注意：闪存/系统快照层面无法保证物理抹除，但可显著降低普通恢复难度。
     */
    fun deleteLocalBackup(file: File): Boolean {
        if (!file.exists()) return true
        return try {
            val length = file.length()
            if (length > 0L) {
                java.io.RandomAccessFile(file, "rw").use { raf ->
                    raf.seek(0L)
                    val chunk = ByteArray(1024 * 256)
                    var written = 0L
                    while (written < length) {
                        val n = minOf(chunk.size.toLong(), length - written).toInt()
                        raf.write(chunk, 0, n)
                        written += n
                    }
                    raf.fd.sync()
                }
            }
            val deleted = file.delete()
            deleted && !file.exists()
        } catch (_: Exception) {
            runCatching { file.delete() }
            !file.exists()
        }
    }

    /** 把本地备份 zip 字节写到 SAF 选择的 Uri */
    fun copyLocalBackupToUri(context: Context, file: File, uri: android.net.Uri): Boolean {
        return runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            } != null
        }.getOrDefault(false)
    }
}
