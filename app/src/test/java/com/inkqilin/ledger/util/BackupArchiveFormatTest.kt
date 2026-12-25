package com.inkqilin.ledger.util

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupArchiveFormatTest {
    @Test fun settingsSnapshotRoundTripsEverySupportedTypeAndDropsCredentials() {
        val original = mapOf(
            "theme_mode" to ThemeMode.DARK.name,
            "monthly_budget" to 12345.67,
            "month_start_day" to 15,
            "ai_last_analysis_date" to 1_760_000_000_123L,
            "home_bg_opacity" to 0.65f,
            "album_enabled" to true,
            "cloud_backup_provider" to CloudBackupProvider.WEBDAV.name,
            "home_bg_image_path" to "/data/user/0/com.inkqilin.ledger/files/home_bg_image_1",
            "local_backup_schedule" to "DAILY|2|1|1|legacy-inline-password",
            "cos_secret_id" to "cos-id-secret",
            "cos_secret_key" to "cos-key-secret",
            "webdav_endpoint" to "https://dav.example.test",
            "webdav_username" to "dav-user",
            "webdav_prefix" to "private-ledger",
            "webdav_password_ciphertext" to "encrypted-dav-password",
            "ai_api_key" to "sk-ai-secret",
            "ocr_api_key" to "sk-ocr-secret",
            "local_auto_password_ciphertext" to "encrypted-auto-password",
            "cloud_auto_password_ciphertext" to "encrypted-cloud-password",
            "local_backup_last_run" to 123L,
            "cloud_backup_last_run" to 456L,
            "local_backup_status_v2" to "runtime-status",
            "cloud_backup_status_v2" to "runtime-status",
            "auto_backup_error" to "runtime-error"
        )

        val encoded = BackupSettingsCodec.encodeSettings(original)
        val raw = encoded
        BackupSettingsCodec.SECRET_DATASTORE_KEYS.forEach { assertFalse("凭据键 $it 不得进入普通设置", raw.contains(it)) }
        BackupSettingsCodec.RUNTIME_KEYS.forEach { assertFalse("运行键 $it 不得进入普通设置", raw.contains(it)) }
        assertFalse(raw.contains("legacy-inline-password"))
        assertFalse(raw.contains("cos-key-secret"))

        val decoded = BackupSettingsCodec.decodeSettings(encoded)
        assertEquals(ThemeMode.DARK.name, decoded["theme_mode"])
        assertEquals(12345.67, decoded["monthly_budget"] as Double, 0.0)
        assertEquals(15, decoded["month_start_day"])
        assertEquals(1_760_000_000_123L, decoded["ai_last_analysis_date"])
        assertEquals(0.65f, decoded["home_bg_opacity"] as Float, 0f)
        assertEquals(true, decoded["album_enabled"])
        assertEquals(CloudBackupProvider.WEBDAV.name, decoded["cloud_backup_provider"])
        assertEquals("/data/user/0/com.inkqilin.ledger/files/home_bg_image_1", decoded["home_bg_image_path"])
        val schedule = BackupSchedule.decode(decoded["local_backup_schedule"] as String)
        assertEquals(BackupFrequency.DAILY, schedule.frequency)
        assertEquals("", schedule.autoPassword)
        assertEquals(original.keys.size - BackupSettingsCodec.SECRET_DATASTORE_KEYS.size - BackupSettingsCodec.RUNTIME_KEYS.size, decoded.size)
    }

    @Test fun settingsDecoderRejectsInjectedCredentialRuntimeOrUnknownType() {
        val injected = JSONObject().put("ai_api_key", JSONObject().put("t", "s").put("v", "injected")).toString()
        try { BackupSettingsCodec.decodeSettings(injected); fail("ordinary settings must not carry credentials") }
        catch (expected: IllegalArgumentException) { assertTrue(expected.message!!.contains("ai_api_key")) }
        val runtime = JSONObject().put("local_backup_last_run", JSONObject().put("t", "l").put("v", 99L)).toString()
        try { BackupSettingsCodec.decodeSettings(runtime); fail("runtime keys must not be restored") }
        catch (expected: IllegalArgumentException) { }
        val badType = JSONObject().put("theme_mode", JSONObject().put("t", "x").put("v", "DARK")).toString()
        try { BackupSettingsCodec.decodeSettings(badType); fail("unknown type must fail") }
        catch (expected: IllegalArgumentException) { }
    }

    @Test fun secretsSnapshotKeepsPortableLogicalCredentialsOnly() {
        val secrets = mapOf(
            "cos_secret_id" to "id",
            "cos_secret_key" to "key",
            "webdav_password" to "dav-plain-password",
            "webdav_endpoint" to "https://dav.example.test",
            "webdav_username" to "user",
            "webdav_prefix" to "ledger",
            "ai_api_key" to "sk-ai",
            "ocr_api_key" to "sk-ocr",
            "local_auto_password" to "auto-local",
            "cloud_auto_password" to "auto-cloud",
            "cloud_auto_password_ciphertext" to ""
        ).filterValues { it.isNotEmpty() }
        val encoded = BackupSettingsCodec.encodeSecrets(secrets)
        assertEquals(secrets, BackupSettingsCodec.decodeSecrets(encoded))
        assertFalse(encoded.contains("ciphertext"))
    }

    @Test fun secretsCodecRejectsUnknownKeysAndVersions() {
        val unknown = JSONObject().put("version", 1).put("values", JSONObject().put("evil_key", "x")).toString()
        try { BackupSettingsCodec.decodeSecrets(unknown); fail("unknown secret key must fail") }
        catch (expected: IllegalArgumentException) { }
        val future = JSONObject().put("version", 2).put("values", JSONObject()).toString()
        try { BackupSettingsCodec.decodeSecrets(future); fail("future secret schema must fail") }
        catch (expected: IllegalArgumentException) { }
    }

    @Test fun manifestRoundTripsAndDigestMatchesKnownSha256() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            BackupDigest.sha256Hex("abc".toByteArray(Charsets.UTF_8))
        )
        val manifest = BackupManifest(
            formatVersion = BackupManifest.CURRENT_FORMAT_VERSION,
            createdAt = 1_760_000_000_000L,
            appVersionName = "1.8.2",
            appVersionCode = 20261220L,
            databaseVersion = 23,
            encrypted = true,
            secretsIncluded = true,
            entries = mapOf(
                BackupEntries.DATABASE to BackupEntryInfo(4096L, BackupDigest.sha256Hex(ByteArray(4096))),
                BackupEntries.albumEntryName("IMG_1.jpg") to BackupEntryInfo(3L, BackupDigest.sha256Hex(byteArrayOf(1, 2, 3))),
                BackupEntries.homeBackgroundEntryName("home_bg_image_2") to BackupEntryInfo(1L, BackupDigest.sha256Hex(byteArrayOf(9)))
            )
        )
        assertEquals(manifest, BackupManifest.decode(manifest.encode()))
    }

    @Test fun archiveEntryNamesBlockTraversalAndUnknownKinds() {
        assertTrue(BackupEntries.isAlbumEntry("album_photos/IMG_20260101.jpg"))
        assertTrue(BackupEntries.isHomeBackgroundEntry("home_background/home_bg_image_1760000000"))
        assertTrue(BackupEntries.isHomeBackgroundEntry("home_background/home_bg_image"))
        assertFalse(BackupEntries.isAlbumEntry("album_photos/../evil"))
        assertFalse(BackupEntries.isAlbumEntry("album_photos/nested/IMG.jpg"))
        assertFalse(BackupEntries.isAlbumEntry("album_photos\\IMG.jpg"))
        assertFalse(BackupEntries.isHomeBackgroundEntry("home_background/other.jpg"))
        assertFalse(BackupEntries.isHomeBackgroundEntry("home_background/home_bg_image/../../evil"))
        assertFalse(BackupEntries.isKnownPayloadEntry("shared_prefs/evil.xml"))
        assertTrue(BackupEntries.isKnownPayloadEntry(BackupEntries.DATABASE))
        assertTrue(BackupEntries.isKnownPayloadEntry(BackupEntries.SETTINGS))
        assertTrue(BackupEntries.isKnownPayloadEntry(BackupEntries.SECRETS))
    }
}
