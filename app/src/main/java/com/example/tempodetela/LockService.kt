package com.example.tempodetela

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.widget.Toast

/**
 * Serviço em primeiro plano: conta o tempo da sessão e, quando acaba, mantém a tela de bloqueio
 * sempre na frente (se a criança sair dela, ela volta em menos de 1 segundo).
 */
class LockService : Service() {

    companion object {
        private const val CHANNEL = "sessao"
        private const val NOTIF_ID = 1

        fun start(c: Context) {
            c.startForegroundService(Intent(c, LockService::class.java))
        }

        fun stop(c: Context) {
            c.stopService(Intent(c, LockService::class.java))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastLaunch = 0L
    private var warned5 = false
    private var warned1 = false
    private var shownLocked: Boolean? = null

    private val tick = object : Runnable {
        override fun run() {
            try {
                onTick()
            } catch (e: Exception) {
                // nunca deixa o relógio parar
            }
            handler.postDelayed(this, 500)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        shownLocked = null
        val rem = Prefs.remainingMs(this)
        warned5 = rem != null && rem <= 5 * 60_000L
        warned1 = rem != null && rem <= 60_000L
        showNotification()
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    // ---------------------------------------------------------------- relógio
    private fun onTick() {
        if (Prefs.isLocked(this)) {
            if (shownLocked != true) {
                shownLocked = true
                showNotification()
            }
            ensureLockScreen()
            return
        }
        val rem = Prefs.remainingMs(this)
        if (rem == null) {          // sessão encerrada ou celular liberado
            stopSelf()
            return
        }
        if (rem <= 0L) {
            Prefs.lockNow(this, allowChallenges = true)
            shownLocked = true
            showNotification()
            ensureLockScreen()
            return
        }
        if (shownLocked != false) {
            shownLocked = false
            showNotification()
        }
        if (rem <= 5 * 60_000L && !warned5) {
            warned5 = true
            Toast.makeText(this, "Faltam 5 minutos", Toast.LENGTH_LONG).show()
        }
        if (rem <= 60_000L && !warned1) {
            warned1 = true
            Toast.makeText(this, "Falta 1 minuto", Toast.LENGTH_LONG).show()
        }
    }

    /** Traz a tela de bloqueio para a frente, exceto durante ligação ou a pausa da chamada de emergência. */
    private fun ensureLockScreen() {
        val power = getSystemService(PowerManager::class.java)
        if (!power.isInteractive) return                          // tela apagada: espera acender
        if (LockActivity.resumed) return
        val now = SystemClock.elapsedRealtime()
        if (now < LockActivity.graceUntil) return                 // discador de emergência liberado
        val audio = getSystemService(AudioManager::class.java)
        if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_RINGTONE) return
        if (now - lastLaunch < 700) return
        lastLaunch = now
        val intent = Intent(this, LockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        startActivity(intent)
    }

    // ------------------------------------------------------------ notificação
    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Sessão de uso", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun showNotification() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val locked = Prefs.isLocked(this)
        val target = if (locked) LockActivity::class.java else MainActivity::class.java
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, target), PendingIntent.FLAG_IMMUTABLE
        )
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setOngoing(true)
            .setContentIntent(open)
        if (locked) {
            builder.setContentTitle("Celular bloqueado")
                .setContentText(if (Prefs.challengeRewardAvailable(this) > 0) "Conquiste minutos extras ou peça a senha aos pais" else "Digite a senha para liberar")
        } else {
            val rem = (Prefs.remainingMs(this) ?: 0L).coerceAtLeast(0L)
            builder.setContentTitle("Sessão em andamento")
                .setContentText("O celular bloqueia quando o tempo acabar")
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(System.currentTimeMillis() + rem)
        }
        return builder.build()
    }
}
