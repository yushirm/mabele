package com.danilkinkin.buckwheat.backup

import org.json.JSONObject
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** An app from before there were locked backups says that it's from a newer one, and that's right. */
private const val LOCKED_FORMAT = 6

/** Makes guessing slow. What OWASP advises for this kind of key. */
private const val ROUNDS = 600_000
private const val MOST_ROUNDS = 5_000_000

/** It needs a password, or another one than it got. */
class LockedBackupException(val isWrong: Boolean) : Exception()

private fun key(password: String, salt: ByteArray, rounds: Int) = SecretKeySpec(
    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(PBEKeySpec(password.toCharArray(), salt, rounds, 256)).encoded,
    "AES",
)

private fun ByteArray.asText(): String = Base64.getEncoder().encodeToString(this)
private fun JSONObject.bytes(name: String): ByteArray = Base64.getDecoder().decode(getString(name))

/** Nobody can read it or change it without the password. AES with GCM, and a new salt every time. */
fun lockBackup(text: String, password: String): String {
    val random = SecureRandom()
    val salt = ByteArray(16).also { random.nextBytes(it) }
    val start = ByteArray(12).also { random.nextBytes(it) }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key(password, salt, ROUNDS), GCMParameterSpec(128, start))

    return JSONObject()
        .put("app", APP)
        .put("format", LOCKED_FORMAT)
        .put(
            "locked",
            JSONObject()
                .put("salt", salt.asText())
                .put("start", start.asText())
                .put("rounds", ROUNDS)
                .put("data", cipher.doFinal(text.toByteArray()).asText()),
        )
        .toString(2)
}

/** Gives back what isn't locked as it is. */
fun unlockBackup(text: String, password: String?): String {
    val json = runCatching { JSONObject(text) }.getOrNull() ?: return text
    if (json.optString("app") != APP || !json.has("locked")) return text
    if (json.getInt("format") > LOCKED_FORMAT) throw NewerBackupException()
    if (password == null) throw LockedBackupException(isWrong = false)

    try {
        val locked = json.getJSONObject("locked")
        // A file could ask for so many that the app never comes back
        val rounds = locked.getInt("rounds").also { require(it in 1..MOST_ROUNDS) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE, key(password, locked.bytes("salt"), rounds), GCMParameterSpec(128, locked.bytes("start")),
        )

        return String(cipher.doFinal(locked.bytes("data")))
    } catch (e: GeneralSecurityException) {
        // A file that was damaged looks the same
        throw LockedBackupException(isWrong = true)
    } catch (e: Exception) {
        throw NotABackupException(e)
    }
}
