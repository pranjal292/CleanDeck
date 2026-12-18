package com.personal.cleandeck

import com.personal.cleandeck.data.scanner.WhatsAppBackupFile
import com.personal.cleandeck.data.scanner.WhatsAppBackupRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppBackupRulesTest {

    @Test
    fun backupRegexRecognizesCrypt14AndCrypt15Files() {
        assertTrue(WhatsAppBackupRules.isBackupFileName("msgstore.db.crypt14"))
        assertTrue(WhatsAppBackupRules.isBackupFileName("msgstore.db.crypt15"))
        assertTrue(WhatsAppBackupRules.isBackupFileName("msgstore-2026-12-18.1.db.crypt14"))
        assertTrue(WhatsAppBackupRules.isBackupFileName("msgstore-2026-12-01.db.crypt15"))

        assertFalse(WhatsAppBackupRules.isBackupFileName("wa.db.crypt14"))
        assertFalse(WhatsAppBackupRules.isBackupFileName("notes.txt"))
        assertFalse(WhatsAppBackupRules.isBackupFileName("IMG-20261218-WA0001.jpg"))
    }

    @Test
    fun locksActiveCrypt15BackupOverOlderDatedBackups() {
        val backups = listOf(
            WhatsAppBackupFile("/db/msgstore-2026-12-10.1.db.crypt14", "msgstore-2026-12-10.1.db.crypt14", 1000L, 50_000L),
            WhatsAppBackupFile("/db/msgstore-2026-12-17.1.db.crypt14", "msgstore-2026-12-17.1.db.crypt14", 2000L, 55_000L),
            WhatsAppBackupFile("/db/msgstore.db.crypt15", "msgstore.db.crypt15", 1500L, 60_000L)
        )
        assertEquals("/db/msgstore.db.crypt15", WhatsAppBackupRules.findMostRecentBackupKey(backups))
    }

    @Test
    fun locksLatestDatedBackupByDateAndSequenceWhenNoActiveBackupExists() {
        val backups = listOf(
            WhatsAppBackupFile("/db/msgstore-2026-12-10.1.db.crypt14", "msgstore-2026-12-10.1.db.crypt14", 5000L, 50_000L),
            WhatsAppBackupFile("/db/msgstore-2026-12-18.1.db.crypt14", "msgstore-2026-12-18.1.db.crypt14", 3000L, 55_000L),
            WhatsAppBackupFile("/db/msgstore-2026-12-18.2.db.crypt14", "msgstore-2026-12-18.2.db.crypt14", 2500L, 56_000L)
        )
        assertEquals("/db/msgstore-2026-12-18.2.db.crypt14", WhatsAppBackupRules.findMostRecentBackupKey(backups))
    }
}
