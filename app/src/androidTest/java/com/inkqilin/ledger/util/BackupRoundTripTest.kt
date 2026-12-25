package com.inkqilin.ledger.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inkqilin.ledger.data.AlbumPhoto
import com.inkqilin.ledger.data.AppDatabase
import com.inkqilin.ledger.data.Transaction
import com.inkqilin.ledger.data.TransactionType
import com.inkqilin.ledger.service.AiApiMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * 真机 / 模拟器端到端回归：真实 Room + DataStore + Android Keystore + 私有文件。
 * 覆盖加密完整备份、明文备份内容边界、整包恢复、安全副本回滚、篡改拒绝。
 */
@RunWith(AndroidJUnit4::class)
class BackupRoundTripTest {
    private fun zipEntries(bytes: ByteArray): Map<String, ByteArray> {
        val out = linkedMapOf<String, ByteArray>()
        ZipInputStream(bytes.inputStream()).use { zis ->
            while (true) {
                val entry: ZipEntry = zis.nextEntry ?: break
                if (!entry.isDirectory) out[entry.name] = zis.readBytes()
                zis.closeEntry()
            }
        }
        return out
    }

    private fun pattern(size: Int, seed: Int): ByteArray =
        ByteArray(size) { i -> ((i * seed + 7) % 251).toByte() }

    @Test
    fun completeBackupRestoreAndSafetyRollbackAreLossless() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tm = ThemeManager(context)
        val marker = "backup-marker-" + UUID.randomUUID()
        val photoName = "IMG_roundtrip_" + UUID.randomUUID().toString().take(8) + ".jpg"
        val bgName = "home_bg_image_1760000000123"
        val albumDir = File(context.filesDir, "album_photos").apply { mkdirs() }
        val photo = File(albumDir, photoName)
        val bg = File(context.filesDir, bgName)
        val originalPhoto = pattern(96 * 1024, 31)
        val originalBg = pattern(48 * 1024, 17)
        photo.writeBytes(originalPhoto)
        bg.writeBytes(originalBg)

        val originalCos = CosConfig("AK-test-id", "SK-test-key", "https://bucket-123.cos.ap-guangzhou.myqcloud.com", "ledger-custom")
        val originalWebDav = WebDavConfig("https://dav.example.test/ledger", "dav-user", "dav-password-秘密", "nested/prefix")
        val originalLocalSchedule = BackupSchedule(BackupFrequency.DAILY, deletePreviousAuto = false, autoPassword = "local-auto-secret")
        val originalCloudSchedule = BackupSchedule(BackupFrequency.WEEKLY, weekday = 4, autoPassword = "cloud-auto-secret")

        // 1) 在真实数据库中造一条可识别的账单与相册记录
        val db = AppDatabase.getDatabase(context)
        val tx = Transaction(amount = 888.88, category = "备份测试", note = marker, date = 1760000000456L, type = TransactionType.EXPENSE, currency = "USD")
        db.transactionDao().insertTransaction(tx)
        db.albumPhotoDao().insertPhoto(AlbumPhoto(uri = photoName, note = marker, createdAt = 1760000000789L))

        // 2) 写入主题、预算、记账月、AI/OCR、云配置、自动备份计划和图片类设置
        tm.setThemeMode(ThemeMode.DARK)
        tm.setIncomeColor("#112233")
        tm.setExpenseColor("#445566")
        tm.setMonthlyBudget(4321.5)
        tm.setMonthStartDay(5)
        tm.setAlbumEnabled(true)
        tm.setAutoRecordEnabled(true)
        tm.setCustomPrimaryColor("#123456")
        tm.setHomeBgOpacity(0.61f)
        tm.setHomeTxCardOpacity(0.77f)
        tm.setCloudBackupProvider(CloudBackupProvider.WEBDAV)
        tm.setCosConfig(originalCos)
        tm.setWebDavConfig(originalWebDav)
        tm.saveApiConfig(false, "sk-ai-secret-abc", "https://ai.example.test/v1", "model-ai", AiApiMode.RESPONSES)
        tm.saveApiConfig(true, "sk-ocr-secret-xyz", "https://ocr.example.test/v1", "model-ocr", AiApiMode.ANTHROPIC)
        tm.setLocalBackupSchedule(originalLocalSchedule)
        tm.setCloudBackupSchedule(originalCloudSchedule)
        tm.setHomeBgImagePath(bg.absolutePath)
        tm.setAutoBackupError("runtime-old")
        tm.markLocalBackupRun(111L)

        // 3) 生成一份加密备份与一份明文备份
        val password = "StrongPass123".toCharArray()
        val encryptedFile = CloudBackupManager.createLocalBackup(context, password)
        val plainFile = CloudBackupManager.createLocalBackup(context, null)
        assertTrue(CloudBackupManager.isLocalBackupEncrypted(encryptedFile))
        assertFalse(CloudBackupManager.isLocalBackupEncrypted(plainFile))

        // 明文包：包含完整 v2 结构但不含任何凭据 / 口令 / 自动备份口令
        val plainEntries = zipEntries(plainFile.readBytes())
        assertNotNull(plainEntries[BackupEntries.MANIFEST])
        assertNotNull(plainEntries[BackupEntries.SETTINGS])
        assertNotNull(plainEntries[BackupEntries.albumEntryName(photoName)])
        assertNotNull(plainEntries[BackupEntries.homeBackgroundEntryName(bgName)])
        assertNull(plainEntries[BackupEntries.SECRETS])
        val plainSettingsText = plainEntries[BackupEntries.SETTINGS]!!.toString(Charsets.UTF_8)
        listOf("SK-test-key", "AK-test-id", "dav-password", "dav-user", "dav.example.test", "sk-ai-secret-abc", "sk-ocr-secret-xyz", "local-auto-secret", "cloud-auto-secret").forEach {
            assertFalse("明文备份不得泄露：$it", plainSettingsText.contains(it))
        }
        val plainManifest = BackupManifest.decode(plainEntries[BackupEntries.MANIFEST]!!.toString(Charsets.UTF_8))
        assertEquals(BackupManifest.CURRENT_FORMAT_VERSION, plainManifest.formatVersion)
        assertFalse(plainManifest.encrypted)
        assertFalse(plainManifest.secretsIncluded)
        assertEquals(plainEntries.keys - BackupEntries.MANIFEST, plainManifest.entries.keys)
        plainManifest.entries.forEach { (name, info) ->
            val bytes = plainEntries[name]!!
            assertEquals(info.size, bytes.size.toLong())
            assertEquals(info.sha256, BackupDigest.sha256Hex(bytes))
        }
        assertArrayEquals(originalPhoto, plainEntries[BackupEntries.albumEntryName(photoName)])
        assertArrayEquals(originalBg, plainEntries[BackupEntries.homeBackgroundEntryName(bgName)])

        // 加密包：整包 AES-GCM，解密后额外带可迁移凭据快照（明文逻辑值）且不含本机 Keystore 密文键
        val encryptedEntries = zipEntries(BackupCrypto.decrypt(encryptedFile.readBytes(), password))
        val encryptedManifest = BackupManifest.decode(encryptedEntries[BackupEntries.MANIFEST]!!.toString(Charsets.UTF_8))
        assertTrue(encryptedManifest.encrypted)
        assertTrue(encryptedManifest.secretsIncluded)
        val secretsJson = encryptedEntries[BackupEntries.SECRETS]!!.toString(Charsets.UTF_8)
        val exportedSecrets = BackupSettingsCodec.decodeSecrets(secretsJson)
        assertEquals("AK-test-id", exportedSecrets["cos_secret_id"])
        assertEquals("SK-test-key", exportedSecrets["cos_secret_key"])
        assertEquals("dav-password-秘密", exportedSecrets["webdav_password"])
        assertEquals("https://dav.example.test/ledger", exportedSecrets["webdav_endpoint"])
        assertEquals("dav-user", exportedSecrets["webdav_username"])
        assertEquals("nested/prefix", exportedSecrets["webdav_prefix"])
        assertEquals("sk-ai-secret-abc", exportedSecrets["ai_api_key"])
        assertEquals("sk-ocr-secret-xyz", exportedSecrets["ocr_api_key"])
        assertEquals("local-auto-secret", exportedSecrets["local_auto_password"])
        assertEquals("cloud-auto-secret", exportedSecrets["cloud_auto_password"])
        assertFalse(secretsJson.contains("ciphertext"))

        // 4) 把当前应用改成完全不同的状态（M）：删数据、换主题、改配置、清空口令
        val live = AppDatabase.getDatabase(context)
        // Room 的 @Insert 不回填原对象的 id；必须取数据库里的真实行再按主键删除。
        val persistedTx = live.transactionDao().getAllTransactions().first().first { it.note == marker }
        live.transactionDao().deleteTransaction(persistedTx)
        live.albumPhotoDao().getAllPhotosOnce().filter { it.note == marker }.forEach { live.albumPhotoDao().deletePhotoById(it.id) }
        photo.delete()
        bg.delete()
        val junkPhoto = File(albumDir, "junk_after_backup.jpg").apply { writeBytes(pattern(123, 3)) }
        val junkBg = File(context.filesDir, "home_bg_image_1999999999999").apply { writeBytes(pattern(77, 5)) }
        tm.setHomeBgImagePath(null)
        tm.setThemeMode(ThemeMode.LIGHT)
        tm.setIncomeColor("#000001")
        tm.setExpenseColor("#000002")
        tm.setMonthlyBudget(1.0)
        tm.setMonthStartDay(1)
        tm.setAlbumEnabled(false)
        tm.setAutoRecordEnabled(false)
        tm.setCustomPrimaryColor(null)
        tm.setHomeBgOpacity(0.2f)
        tm.setHomeTxCardOpacity(0.3f)
        tm.setCosConfig(CosConfig("mutated-id", "mutated-key", "https://mutated.cos.ap-guangzhou.myqcloud.com", "mutated-prefix"))
        tm.setWebDavConfig(WebDavConfig("https://mutated.example.test", "mutated-user", "mutated-password", "mutated-prefix"))
        tm.saveApiConfig(false, "mutated-ai", "https://mutated.ai.test/v1", "mutated-ai-model", AiApiMode.OPENAI)
        tm.saveApiConfig(true, "mutated-ocr", "https://mutated.ocr.test/v1", "mutated-ocr-model", AiApiMode.OPENAI)
        tm.setCloudBackupProvider(CloudBackupProvider.COS)
        tm.setLocalBackupSchedule(BackupSchedule(BackupFrequency.OFF, autoPassword = "mutated-local-auto"))
        tm.setCloudBackupSchedule(BackupSchedule(BackupFrequency.OFF, autoPassword = "mutated-cloud-auto"))
        // 运行状态属于本机：恢复时不能被旧快照覆盖
        tm.setAutoBackupError("runtime-from-mutated-state")
        tm.markLocalBackupRun(777777L)

        // 5) 还原加密备份（O），验证数据库 / 文件 / 全部设置与凭据
        CloudBackupManager.restoreLocalBackup(context, encryptedFile, "StrongPass123".toCharArray())

        val restoredTx = AppDatabase.getDatabase(context).transactionDao().getAllTransactions().first().firstOrNull { it.note == marker }
        assertNotNull("账单记录必须无损还原", restoredTx)
        assertEquals(888.88, restoredTx!!.amount, 0.0)
        assertEquals("USD", restoredTx.currency)
        assertEquals("备份测试", restoredTx.category)
        assertEquals(1760000000456L, restoredTx.date)
        val restoredAlbumRows = AppDatabase.getDatabase(context).albumPhotoDao().getAllPhotosOnce()
        assertTrue(restoredAlbumRows.any { it.uri == photoName && it.note == marker && it.createdAt == 1760000000789L })
        assertArrayEquals("相册图片字节应完全一致", originalPhoto, photo.readBytes())
        assertFalse("恢复应移除快照外的新增图片", junkPhoto.exists())
        assertArrayEquals("首页背景图字节应完全一致", originalBg, bg.readBytes())
        assertFalse("恢复应移除快照外的新增背景图", junkBg.exists())

        assertEquals(ThemeMode.DARK, tm.themeMode.first())
        assertEquals("#112233", tm.incomeColor.first())
        assertEquals("#445566", tm.expenseColor.first())
        assertEquals(4321.5, tm.monthlyBudget.first(), 0.0)
        assertEquals(5, tm.monthStartDay.first())
        assertEquals(true, tm.albumEnabled.first())
        assertEquals(true, tm.autoRecordEnabled.first())
        assertEquals("#123456", tm.customPrimaryColor.first())
        assertEquals(0.61f, tm.homeBgOpacity.first(), 0.0001f)
        assertEquals(0.77f, tm.homeTxCardOpacity.first(), 0.0001f)
        assertEquals(bg.absolutePath, tm.homeBgImagePath.first())
        assertEquals(CloudBackupProvider.WEBDAV, tm.cloudBackupProvider.first())
        assertEquals(originalCos, tm.cosConfig.first())
        assertEquals("完整恢复 WebDAV（含解密后重新加密的密码）", originalWebDav, tm.webDavConfig.first())
        assertEquals("sk-ai-secret-abc", tm.aiApiKey.first())
        assertEquals("https://ai.example.test/v1", tm.aiBaseUrl.first())
        assertEquals("model-ai", tm.aiModel.first())
        assertEquals(AiApiMode.RESPONSES, tm.aiApiMode.first())
        assertEquals("sk-ocr-secret-xyz", tm.ocrApiKey.first())
        assertEquals("https://ocr.example.test/v1", tm.ocrBaseUrl.first())
        assertEquals("model-ocr", tm.ocrModel.first())
        assertEquals(AiApiMode.ANTHROPIC, tm.ocrApiMode.first())
        assertEquals("本地自动备份计划与口令", originalLocalSchedule, tm.localBackupSchedule.first())
        assertEquals("云端自动备份计划与口令", originalCloudSchedule, tm.cloudBackupSchedule.first())
        assertEquals("运行状态不随快照覆盖", 777777L, tm.localBackupLastRun.first())
        assertEquals("运行错误不随快照覆盖", "runtime-from-mutated-state", tm.autoBackupError.first())

        // 6) 安全副本也是完整状态：还原后再次改动，再从安全副本恢复，应回到恢复前的 M
        assertTrue(CloudBackupManager.hasSafetyCopy(context))
        tm.setIncomeColor("#ABCDEF")
        tm.setMonthlyBudget(9.0)
        File(albumDir, photoName).delete()
        val safetyJunkPhoto = File(albumDir, "junk_after_restore.jpg").apply { writeBytes(pattern(41, 9)) }
        AppDatabase.getDatabase(context).transactionDao().getAllTransactions().first().firstOrNull { it.note == marker }?.let {
            AppDatabase.getDatabase(context).transactionDao().deleteTransaction(it)
        }
        CloudBackupManager.restoreFromSafetyCopy(context)

        assertEquals("安全副本必须包含设置", ThemeMode.LIGHT, tm.themeMode.first())
        assertEquals("安全副本必须包含设置", "#000001", tm.incomeColor.first())
        assertEquals(1.0, tm.monthlyBudget.first(), 0.0)
        assertEquals("安全副本必须包含凭据", "mutated-id", tm.cosConfig.first().secretId)
        assertEquals("安全副本必须包含凭据", "mutated-key", tm.cosConfig.first().secretKey)
        assertEquals(WebDavConfig("https://mutated.example.test", "mutated-user", "mutated-password", "mutated-prefix"), tm.webDavConfig.first())
        assertEquals("mutated-ai", tm.aiApiKey.first())
        assertEquals("mutated-ocr", tm.ocrApiKey.first())
        assertEquals(BackupFrequency.OFF, tm.localBackupSchedule.first().frequency)
        assertEquals("安全副本必须包含自动备份口令", "mutated-local-auto", tm.localBackupSchedule.first().autoPassword)
        assertEquals("mutated-cloud-auto", tm.cloudBackupSchedule.first().autoPassword)
        assertEquals("mutated-ai-model", tm.aiModel.first())
        assertTrue("安全副本应恢复恢复前存在的图片", junkPhoto.exists())
        assertFalse("安全副本应移除恢复后新增的图片", safetyJunkPhoto.exists())
        assertFalse("安全副本对应恢复前已删除的相册文件", photo.exists())
        assertTrue("安全副本应恢复恢复前存在的背景图", junkBg.exists())
        assertNull(tm.homeBgImagePath.first())
        assertTrue(AppDatabase.getDatabase(context).transactionDao().getAllTransactions().first().none { it.note == marker })

        // 7) 明文备份仍可恢复普通数据与非凭据设置，同时保留本机已有凭据（不把它们清掉或写入明文包）
        CloudBackupManager.restoreLocalBackup(context, plainFile, null)
        assertEquals(ThemeMode.DARK, tm.themeMode.first())
        assertEquals("#112233", tm.incomeColor.first())
        assertEquals(4321.5, tm.monthlyBudget.first(), 0.0)
        assertNotNull(AppDatabase.getDatabase(context).transactionDao().getAllTransactions().first().firstOrNull { it.note == marker })
        assertArrayEquals(originalPhoto, photo.readBytes())
        assertArrayEquals(originalBg, bg.readBytes())
        assertEquals(bg.absolutePath, tm.homeBgImagePath.first())
        assertFalse("明文恢复不得移除本机凭据", tm.cosConfig.first().secretId.isEmpty())
        assertEquals("mutated-key", tm.cosConfig.first().secretKey)
        assertEquals("mutated-password", tm.webDavConfig.first().password)
        assertEquals("mutated-ai", tm.aiApiKey.first())
        assertEquals("mutated-ocr", tm.ocrApiKey.first())
        assertEquals("明文恢复仍还原计划本身", BackupFrequency.DAILY, tm.localBackupSchedule.first().frequency)
        assertEquals("本机自动备份口令在明文恢复时保留", "mutated-local-auto", tm.localBackupSchedule.first().autoPassword)
        assertEquals("mutated-cloud-auto", tm.cloudBackupSchedule.first().autoPassword)

        // 8) 篡改任何受保护条目都必须拒绝，且不改动当前数据
        val tampered = plainFile.readBytes()
        // 改一个字节的 ZIP 名称/数据不可靠，这里直接改条目字节并重新打包，保留旧清单。
        val tamperedEntries = linkedMapOf<String, ByteArray>()
        tamperedEntries.putAll(plainEntries)
        val albumEntryKey = BackupEntries.albumEntryName(photoName)
        tamperedEntries[albumEntryKey] = plainEntries[albumEntryKey]!!.also { it[0] = (it[0] + 1).toByte() }
        val tamperedZip = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(tamperedZip).use { zos ->
            tamperedEntries.forEach { (name, bytes) -> zos.putNextEntry(ZipEntry(name)); zos.write(bytes); zos.closeEntry() }
        }
        try {
            CloudBackupManager.restoreZipBytes(context, tamperedZip.toByteArray())
            fail("被篡改条目必须拒绝")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("校验失败"))
        }
        assertNotNull("拒绝损坏包后原数据不变", AppDatabase.getDatabase(context).transactionDao().getAllTransactions().first().firstOrNull { it.note == marker })
        assertArrayEquals("拒绝损坏包后原图片不变", originalPhoto, photo.readBytes())
        assertEquals("#112233", tm.incomeColor.first())
        assertTrue(tampered.isNotEmpty())
    }

    @Test
    fun legacyArchiveWithoutManifestStillRestoresWithoutDeletingExistingPhotosOrBackground() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tm = ThemeManager(context)
        val tag = UUID.randomUUID().toString().take(8)
        val marker = "legacy-marker-$tag"
        val albumDir = File(context.filesDir, "album_photos").apply { mkdirs() }
        val legacyPhoto = File(albumDir, "IMG_legacy_$tag.jpg")
        val currentOnlyPhoto = File(albumDir, "IMG_current_only_$tag.jpg")
        val backupBg = File(context.filesDir, "home_bg_image_legacy_$tag").apply { writeBytes(pattern(2048, 11)) }
        val currentBg = File(context.filesDir, "home_bg_image_current_$tag").apply { writeBytes(pattern(3072, 13)) }
        val originalPhoto = pattern(4096, 19)
        legacyPhoto.writeBytes(originalPhoto)

        val db = AppDatabase.getDatabase(context)
        val tx = Transaction(amount = 321.45, category = "旧包测试", note = marker, date = 1760000001111L, type = TransactionType.INCOME, currency = "CNY")
        db.transactionDao().insertTransaction(tx)
        db.albumPhotoDao().insertPhoto(AlbumPhoto(uri = legacyPhoto.name, note = marker, createdAt = 1760000002222L))
        tm.setIncomeColor("#A1B2C3")
        tm.setMonthlyBudget(2468.13)
        tm.setHomeBgImagePath(backupBg.absolutePath)

        // 用当前完整快照裁出旧版 v1 的条目集合：仅 DB / app_settings.json / album_photos，无清单、无背景图、无凭据、无 WAL。
        val exported = CloudBackupManager.exportDatabaseZip(context)
        val allEntries = zipEntries(exported.bytes)
        val legacyEntries = linkedMapOf<String, ByteArray>()
        allEntries.forEach { (name, bytes) ->
            if (name == BackupEntries.DATABASE || name == BackupEntries.SETTINGS || name.startsWith(BackupEntries.ALBUM_PREFIX)) {
                legacyEntries[name] = bytes
            }
        }
        val historical = org.json.JSONObject(legacyEntries.getValue(BackupEntries.SETTINGS).toString(Charsets.UTF_8))
        historical.put("local_backup_last_run", org.json.JSONObject().put("t", "l").put("v", 17L))
        historical.put("cloud_backup_last_run", org.json.JSONObject().put("t", "l").put("v", 18L))
        historical.put("auto_backup_error", org.json.JSONObject().put("t", "s").put("v", "historical"))
        legacyEntries[BackupEntries.SETTINGS] = historical.toString().toByteArray(Charsets.UTF_8)
        tm.markLocalBackupRun(1_760_000_002_333L)
        assertFalse(legacyEntries.containsKey(BackupEntries.MANIFEST))
        assertFalse(legacyEntries.containsKey(BackupEntries.SECRETS))
        val legacyZip = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(legacyZip).use { zos ->
            legacyEntries.forEach { (name, bytes) -> zos.putNextEntry(ZipEntry(name)); zos.write(bytes); zos.closeEntry() }
        }

        // 改成与旧包不同的状态：删掉旧包里的账单 / 图片，保留一张旧包没有的当前图片，并把背景换成一个旧包不知道的新路径。
        val persisted = AppDatabase.getDatabase(context).transactionDao().getAllTransactions().first().first { it.note == marker }
        AppDatabase.getDatabase(context).transactionDao().deleteTransaction(persisted)
        legacyPhoto.delete()
        currentOnlyPhoto.writeBytes(pattern(555, 7))
        backupBg.delete()
        tm.setIncomeColor("#FFFFFF")
        tm.setMonthlyBudget(0.1)
        tm.setHomeBgImagePath(currentBg.absolutePath)

        CloudBackupManager.restoreZipBytes(context, legacyZip.toByteArray())

        assertNotNull("旧包账单应恢复", AppDatabase.getDatabase(context).transactionDao().getAllTransactions().first().firstOrNull { it.note == marker })
        assertEquals("#A1B2C3", tm.incomeColor.first())
        assertEquals(2468.13, tm.monthlyBudget.first(), 0.0)
        assertArrayEquals("旧包相册图片应恢复", originalPhoto, legacyPhoto.readBytes())
        assertTrue("旧包没有的当前照片不能被误删", currentOnlyPhoto.exists())
        assertArrayEquals("旧包没有的当前照片内容需保持", pattern(555, 7), currentOnlyPhoto.readBytes())
        assertEquals("旧包无背景图时应保留当前背景路径", currentBg.absolutePath, tm.homeBgImagePath.first())
        assertArrayEquals("当前背景都不能被旧包恢复误删或改写", pattern(3072, 13), currentBg.readBytes())
        assertEquals(1_760_000_002_333L, tm.localBackupLastRun.first())
    }

    @Test
    fun validatedBackupCanRecoverAnUnreadableLiveDatabase() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val note = "recovery-" + UUID.randomUUID()
        AppDatabase.getDatabase(context).transactionDao().insertTransaction(
            Transaction(amount = 42.0, category = "恢复测试", note = note, date = 1_760_000_000_000L, type = TransactionType.EXPENSE)
        )
        val goodBackup = CloudBackupManager.exportDatabaseZip(context)
        AppDatabase.closeAndClear()
        com.inkqilin.ledger.data.repository.LedgerRepositories.clear()
        context.getDatabasePath(BackupEntries.DATABASE).writeBytes(ByteArray(4096) { 0x55 })
        CloudBackupManager.restoreZipBytes(context, goodBackup.bytes)
        val restored = AppDatabase.getDatabase(context).transactionDao().getAllTransactions().first()
        assertTrue(restored.any { it.note == note && it.amount == 42.0 })
    }

    @Test
    fun failedAttachmentWriteRollsBackDatabaseAndKeepsExistingFiles() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val marker = "rollback-" + UUID.randomUUID()
        val photoDir = File(context.filesDir, "album_photos").apply { mkdirs() }
        val occupied = File(photoDir, "collision-$marker").apply { mkdir() }
        val image = File(photoDir, "original-$marker.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        try {
            val beforeWrite = CloudBackupManager.exportDatabaseZip(context)
            AppDatabase.getDatabase(context).transactionDao().insertTransaction(
                Transaction(amount = 19.0, category = "回滚测试", note = marker, date = 1L, type = TransactionType.EXPENSE)
            )
            val candidate = java.io.ByteArrayOutputStream()
            java.util.zip.ZipOutputStream(candidate).use { zip ->
                zip.putNextEntry(ZipEntry(BackupEntries.DATABASE))
                zip.write(zipEntries(beforeWrite.bytes).getValue(BackupEntries.DATABASE))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry(BackupEntries.albumEntryName(occupied.name)))
                zip.write(byteArrayOf(9))
                zip.closeEntry()
            }
            try {
                CloudBackupManager.restoreZipBytes(context, candidate.toByteArray())
                fail("恢复应检测到文件名与现有目录冲突")
            } catch (expected: IllegalStateException) {
                assertTrue(expected.message.orEmpty().contains("已回滚到恢复前"))
            }
            assertTrue(AppDatabase.getDatabase(context).transactionDao().getAllTransactions().first().any { it.note == marker })
            assertTrue(occupied.isDirectory)
            assertArrayEquals(byteArrayOf(1, 2, 3), image.readBytes())
        } finally {
            occupied.delete()
            image.delete()
        }
    }
}
