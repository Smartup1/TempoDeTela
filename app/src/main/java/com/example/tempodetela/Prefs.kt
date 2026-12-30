package com.example.tempodetela

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Guarda a senha (só o hash) e o estado da sessão. */
object Prefs {
    private const val FILE = "tempo_de_tela"

    private fun sp(c: Context) =
        c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- senha
    fun hasPin(c: Context): Boolean = sp(c).contains("pin_hash")

    private fun hash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun setPin(c: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        sp(c).edit()
            .putString("pin_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("pin_hash", Base64.encodeToString(hash(pin, salt), Base64.NO_WRAP))
            .putInt("fails", 0)
            .putLong("lockout_until", 0L)
            .apply()
    }

    fun checkPin(c: Context, pin: String): Boolean {
        val p = sp(c)
        val saltText = p.getString("pin_salt", null) ?: return false
        val hashText = p.getString("pin_hash", null) ?: return false
        val salt = Base64.decode(saltText, Base64.NO_WRAP)
        val expected = Base64.decode(hashText, Base64.NO_WRAP)
        return MessageDigest.isEqual(expected, hash(pin, salt))
    }

    // ------------------------------------------- tentativas erradas (espera)
    fun lockoutRemainingMs(c: Context): Long =
        (sp(c).getLong("lockout_until", 0L) - System.currentTimeMillis()).coerceAtLeast(0L)

    /** Conta uma senha errada. A cada 5 erros seguidos o teclado trava (30 s, 1 min, 2 min... até 5 min). */
    fun registerFailure(c: Context) {
        val p = sp(c)
        val fails = p.getInt("fails", 0) + 1
        val editor = p.edit().putInt("fails", fails)
        if (fails % 5 == 0) {
            val level = (fails / 5 - 1).coerceAtMost(4)
            val wait = minOf(30_000L * (1L shl level), 300_000L)
            editor.putLong("lockout_until", System.currentTimeMillis() + wait)
        }
        editor.apply()
    }

    fun clearFailures(c: Context) {
        sp(c).edit().putInt("fails", 0).putLong("lockout_until", 0L).apply()
    }

    // --------------------------------------------------------------- sessão
    fun isLocked(c: Context): Boolean = sp(c).getBoolean("locked", false)

    fun sessionActive(c: Context): Boolean = sp(c).getBoolean("session", false)

    private fun bootCount(c: Context): Int =
        Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, 0)

    fun startSession(c: Context, minutes: Int) {
        val ms = minutes * 60_000L
        sp(c).edit()
            .putBoolean("locked", false)
            .putBoolean("session", true)
            .putLong("end_elapsed", SystemClock.elapsedRealtime() + ms)
            .putLong("end_wall", System.currentTimeMillis() + ms)
            .putInt("boot", bootCount(c))
            .apply()
    }

    /** Milissegundos que faltam, ou null se não há sessão em andamento.
     *  Usa o relógio interno (não muda se mexerem na hora do aparelho); após reiniciar, usa a hora do sistema. */
    fun remainingMs(c: Context): Long? {
        val p = sp(c)
        if (!p.getBoolean("session", false)) return null
        return if (p.getInt("boot", -1) == bootCount(c)) {
            p.getLong("end_elapsed", 0L) - SystemClock.elapsedRealtime()
        } else {
            p.getLong("end_wall", 0L) - System.currentTimeMillis()
        }
    }

    fun lockNow(c: Context) {
        sp(c).edit().putBoolean("session", false).putBoolean("locked", true).apply()
    }

    /** Libera o celular e encerra qualquer sessão. */
    fun unlock(c: Context) {
        sp(c).edit().putBoolean("session", false).putBoolean("locked", false).apply()
        clearFailures(c)
    }
}
