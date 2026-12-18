package com.personal.cleandeck.data.scanner

import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class WhatsAppBackupFile(
    val fileKey: String,
    val fileName: String,
    val lastModifiedMillis: Long,
    val sizeBytes: Long
)

object WhatsAppBackupRules {
    private val datedBackupRegex = Regex(
        """^msgstore-(\d{4}-\d{2}-\d{2})(?:\.(\d+))?\.db\.crypt\d+(?:\..*)?$""",
        RegexOption.IGNORE_CASE
    )
    private val activeBackupRegex = Regex(
        """^msgstore\.db\.crypt\d+$""",
        RegexOption.IGNORE_CASE
    )

    fun isBackupFileName(fileName: String): Boolean {
        return activeBackupRegex.matches(fileName) || datedBackupRegex.matches(fileName)
    }

    fun parseBackupEpochDay(fileName: String): Long? {
        val match = datedBackupRegex.matchEntire(fileName) ?: return null
        val dateStr = match.groupValues[1]
        return runCatching {
            LocalDate.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE).toEpochDay()
        }.getOrNull()
    }

    fun parseBackupSequence(fileName: String): Int {
        val match = datedBackupRegex.matchEntire(fileName) ?: return 0
        return match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
    }

    /**
     * Identifies the fileKey of the most recent local backup that must be locked by default.
     * Priority:
     * 1. Active un-dated `msgstore.db.crypt14/15` (if multiple, newest lastModified).
     * 2. Otherwise the dated `msgstore-YYYY-MM-DD...` with the latest parsed date (tie-broken by sequence and lastModified).
     */
    fun findMostRecentBackupKey(backups: List<WhatsAppBackupFile>): String? {
        if (backups.isEmpty()) return null

        val activeOnes = backups.filter { activeBackupRegex.matches(it.fileName) }
        if (activeOnes.isNotEmpty()) {
            return activeOnes.maxByOrNull { it.lastModifiedMillis }?.fileKey
        }

        return backups.maxWithOrNull(
            compareBy<WhatsAppBackupFile>(
                { parseBackupEpochDay(it.fileName) ?: Long.MIN_VALUE },
                { parseBackupSequence(it.fileName) },
                { it.lastModifiedMillis }
            )
        )?.fileKey
    }
}
