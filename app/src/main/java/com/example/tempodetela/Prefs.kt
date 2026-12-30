package com.example.tempodetela

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import java.time.LocalDate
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

    private fun sessionEditor(c: Context, minutes: Int, editor: android.content.SharedPreferences.Editor):
        android.content.SharedPreferences.Editor {
        val ms = minutes * 60_000L
        return editor
            .putBoolean("locked", false)
            .putBoolean("session", true)
            .putBoolean("challenge_expired_lock", false)
            .putLong("session_total_ms", ms)
            .putLong("end_elapsed", SystemClock.elapsedRealtime() + ms)
            .putLong("end_wall", System.currentTimeMillis() + ms)
            .putInt("boot", bootCount(c))
    }

    @Synchronized
    fun startSession(c: Context, minutes: Int) {
        sessionEditor(c, minutes, sp(c).edit()).apply()
    }

    fun sessionDurationMs(c: Context): Long = sp(c).getLong("session_total_ms", 0L)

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

    @Synchronized
    fun lockNow(c: Context, allowChallenges: Boolean = false) {
        sp(c).edit()
            .putBoolean("session", false)
            .putBoolean("locked", true)
            .putBoolean("challenge_expired_lock", allowChallenges)
            .apply()
    }

    /** Libera o celular e encerra qualquer sessão. */
    fun unlock(c: Context) {
        sp(c).edit().putBoolean("session", false).putBoolean("locked", false)
            .putBoolean("challenge_expired_lock", false).apply()
        clearFailures(c)
    }
    // ----------------------------------------------------------- desafios
    fun challengeConfig(c: Context): ChallengeConfig {
        val p = sp(c)
        val defaults = ChallengeSubject.values().map { it.name }.toSet()
        val names = p.getStringSet("challenge_subjects", defaults) ?: defaults
        return ChallengeConfig(
            enabled = p.getBoolean("challenge_enabled", false),
            level = p.getInt("challenge_level", 1).coerceIn(0, 2),
            reward = p.getInt("challenge_reward", 5).coerceIn(1, 30),
            dailyLimit = p.getInt("challenge_daily_limit", 15).coerceIn(0, 60),
            subjects = ChallengeSubject.values().filter { it.name in names }.toSet()
        )
    }

    @Synchronized
    fun saveChallengeConfig(c: Context, config: ChallengeConfig) {
        sp(c).edit()
            .putBoolean("challenge_enabled", config.enabled)
            .putInt("challenge_level", config.level.coerceIn(0, 2))
            .putInt("challenge_reward", config.reward.coerceIn(1, 30))
            .putInt("challenge_daily_limit", config.dailyLimit.coerceIn(0, 60))
            .putStringSet("challenge_subjects", config.subjects.map { it.name }.toSet())
            .apply()
    }

    private fun today(): Long = LocalDate.now().toEpochDay()

    fun bonusUsedToday(c: Context): Int {
        val p = sp(c)
        return BonusRules.usedToday(today(), p.getLong("challenge_day", Long.MIN_VALUE),
            p.getInt("challenge_bonus_used", 0))
    }

    fun challengeOffered(c: Context): Boolean =
        isLocked(c) && sp(c).getBoolean("challenge_expired_lock", false) &&
            challengeConfig(c).enabled

    fun challengeRewardAvailable(c: Context): Int =
        if (challengeOffered(c)) BonusRules.available(challengeConfig(c), bonusUsedToday(c)) else 0

    /** Consome o bônus e inicia a sessão no mesmo editor; não encerra o serviço de proteção. */
    @Synchronized
    fun grantChallengeReward(c: Context, subject: ChallengeSubject): Int {
        if (!challengeOffered(c)) return 0
        val config = challengeConfig(c)
        if (subject !in config.subjects) return 0
        val p = sp(c)
        val date = today()
        val recordedDay = p.getLong("challenge_day", Long.MIN_VALUE)
        val used = BonusRules.usedToday(date, recordedDay, p.getInt("challenge_bonus_used", 0))
        val minutes = BonusRules.available(config, used)
        if (minutes <= 0) return 0
        // Não reinicia a cota se o calendário voltar para uma data anterior.
        sessionEditor(c, minutes, p.edit())
            .putLong("challenge_day", maxOf(date, recordedDay))
            .putInt("challenge_bonus_used", used + minutes)
            .apply()
        return minutes
    }
}
