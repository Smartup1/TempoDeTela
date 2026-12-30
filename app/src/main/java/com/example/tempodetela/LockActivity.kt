package com.example.tempodetela

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Tela de bloqueio: só sai digitando a senha dos pais. */
@Suppress("DEPRECATION")
class LockActivity : Activity() {

    companion object {
        @Volatile var resumed = false
        /** Até quando (SystemClock.elapsedRealtime) o serviço NÃO deve voltar a cobrir a tela (chamada de emergência). */
        @Volatile var graceUntil = 0L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val pin = StringBuilder()
    private lateinit var dots: TextView
    private lateinit var msg: TextView
    private val keys = mutableListOf<Button>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        setContentView(buildUi())
        hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        if (!Prefs.isLocked(this)) {        // já foi liberado
            finish()
            return
        }
        resumed = true
        hideSystemBars()
        LockService.start(this)             // garante que o vigia continua rodando
        refreshLockout()
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    override fun onDestroy() {
        resumed = false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onBackPressed() {
        // o botão voltar não faz nada
    }

    // ------------------------------------------------------------------ tela
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(6), 0, dp(6)) }
        }

    private fun key(text: String, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            textSize = 24f
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(0xFF1F2937.toInt())
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(0, dp(64), 1f).apply {
                setMargins(dp(6), dp(6), dp(6), dp(6))
            }
            keys.add(this)
        }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(0xFF111827.toInt())
            setPadding(dp(24), dp(40), dp(24), dp(24))
        }
        root.addView(label("⏰", 54f, Color.WHITE))
        root.addView(label("Tempo esgotado", 28f, Color.WHITE, bold = true))
        msg = label("Digite a senha para liberar", 16f, 0xFF9CA3AF.toInt())
        root.addView(msg)
        dots = label("", 34f, Color.WHITE)
        root.addView(dots)
        updateDots()

        val pad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(dp(330), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "OK"))
        for (r in rows) {
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (k in r) {
                line.addView(
                    when (k) {
                        "⌫" -> key(k) { backspace() }
                        "OK" -> key(k) { submit() }
                        else -> key(k) { press(k) }
                    }
                )
            }
            pad.addView(line)
        }
        root.addView(pad)

        val emergency = Button(this).apply {
            text = "📞 Chamada de emergência"
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(0xFFB91C1C.toInt())
            setOnClickListener { emergencyCall() }
            layoutParams = LinearLayout.LayoutParams(dp(330), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, dp(18), 0, 0)
            }
        }
        root.addView(emergency)
        root.addView(label("Abre o discador por 45 segundos", 12f, 0xFF6B7280.toInt()))

        return ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(0xFF111827.toInt())
            addView(root)
        }
    }

    // ----------------------------------------------------------------- senha
    private fun updateDots() {
        dots.text = if (pin.isEmpty()) "· · · ·" else "●".repeat(pin.length).toCharArray().joinToString(" ")
    }

    private fun press(d: String) {
        if (Prefs.lockoutRemainingMs(this) > 0L) return
        if (pin.length < 8) {
            pin.append(d)
            updateDots()
        }
    }

    private fun backspace() {
        if (pin.isNotEmpty()) {
            pin.deleteCharAt(pin.length - 1)
            updateDots()
        }
    }

    private fun submit() {
        if (Prefs.lockoutRemainingMs(this) > 0L) return
        if (pin.length < 4) {
            msg.text = "Digite pelo menos 4 números"
            return
        }
        if (Prefs.checkPin(this, pin.toString())) {
            Prefs.unlock(this)
            LockService.stop(this)
            Toast.makeText(this, "Liberado ✔", Toast.LENGTH_SHORT).show()
            finish()
        } else {
            Prefs.registerFailure(this)
            pin.clear()
            updateDots()
            msg.text = "Senha incorreta"
            refreshLockout()
        }
    }

    // Depois de 5 erros seguidos o teclado fica travado por um tempo.
    private val lockoutTick = object : Runnable {
        override fun run() {
            val left = Prefs.lockoutRemainingMs(this@LockActivity)
            if (left > 0L) {
                msg.text = "Muitas tentativas. Aguarde ${(left + 999) / 1000}s"
                keys.forEach { it.isEnabled = false }
                handler.postDelayed(this, 500)
            } else {
                keys.forEach { it.isEnabled = true }
                if (msg.text.startsWith("Muitas")) msg.text = "Digite a senha para liberar"
            }
        }
    }

    private fun refreshLockout() {
        handler.removeCallbacks(lockoutTick)
        handler.post(lockoutTick)
    }

    private fun emergencyCall() {
        graceUntil = SystemClock.elapsedRealtime() + 45_000L
        try {
            startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            graceUntil = 0L
        }
    }
}
