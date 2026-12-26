package com.example.expensetracking.core.data

import com.example.expensetracking.core.data.backup.BackupCodec
import com.example.expensetracking.core.data.backup.NotABackupException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.GeneralSecurityException

class BackupCodecTest {
    private val data = """{"transactions":[{"amount":125050,"note":"HDFC Food"}]}""".toByteArray()

    @Test
    fun roundTrip() {
        val file = BackupCodec.encrypt(data, "correct horse".toCharArray(), iterations = 10_000)
        assertArrayEquals(data, BackupCodec.decrypt(file, "correct horse".toCharArray()))
        // The file never contains the plain text.
        check(!String(file, Charsets.ISO_8859_1).contains("HDFC"))
    }

    @Test
    fun wrongPasswordFails() {
        val file = BackupCodec.encrypt(data, "right".toCharArray(), iterations = 10_000)
        assertThrows(GeneralSecurityException::class.java) { BackupCodec.decrypt(file, "wrong".toCharArray()) }
    }

    @Test
    fun tamperedFileFails() {
        val file = BackupCodec.encrypt(data, "pw".toCharArray(), iterations = 10_000)
        file[file.size - 1] = (file[file.size - 1].toInt() xor 1).toByte()
        assertThrows(GeneralSecurityException::class.java) { BackupCodec.decrypt(file, "pw".toCharArray()) }
        // Changing the header (e.g. iteration count) is detected too.
        val other = BackupCodec.encrypt(data, "pw".toCharArray(), iterations = 10_000)
        other[8] = (other[8].toInt() xor 1).toByte()
        assertThrows(Exception::class.java) { BackupCodec.decrypt(other, "pw".toCharArray()) }
    }

    @Test
    fun randomFileIsNotABackup() {
        assertThrows(NotABackupException::class.java) { BackupCodec.decrypt(ByteArray(100) { 7 }, "pw".toCharArray()) }
    }
}
