package com.example.tempodetela

import android.animation.ObjectAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Tela de bloqueio — teclado circular, dots animados e feedback tátil. */
@Suppress("DEPRECATION")
class LockActivity : Activity() {

    companion object {
        @Volatile var resumed = false
        @Volatile var graceUntil = 0L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val pin = StringBuilder()
    private lateinit var dots: TextView
    private lateinit var msg: TextView
    private lateinit var lockIcon: TextView
    private lateinit var keypadContainer: LinearLayout
    private val keys = mutableListOf<TextView>()
    private lateinit var challengeButton: Button
    private var challengeDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) setShowWhenLocked(true)
        else window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)

        setContentView(buildUi())
        hideSystemBars()
        startPulse(lockIcon)
    }

    override fun onResume() {
        super.onResume()
        if (!Prefs.isLocked(this)) { finish(); return }
        resumed = true
        hideSystemBars()
        LockService.start(this)
        refreshLockout()
        refreshChallengeButton()
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    override fun onDestroy() {
        resumed = false
        handler.removeCallbacksAndMessages(null)
        challengeDialog?.dismiss()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onBackPressed() { /* bloqueado */ }

    // -------------------------------------------------------------- helpers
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

    private fun startPulse(view: View) {
        ObjectAnimator.ofFloat(view, "scaleX", 1f, 1.08f).apply {
            duration = 1800
            repeatMode = ObjectAnimator.REVERSE
            repeatCount = ObjectAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        ObjectAnimator.ofFloat(view, "scaleY", 1f, 1.08f).apply {
            duration = 1800
            repeatMode = ObjectAnimator.REVERSE
            repeatCount = ObjectAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(48), dp(24), dp(24))
        }

        lockIcon = TextView(this).apply {
            text = "🔒"
            textSize = 56f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        }
        root.addView(lockIcon)

        root.addView(TextView(this).apply {
            text = "Tempo esgotado"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
        })

        msg = TextView(this).apply {
            text = "Digite a senha para liberar"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xFF9CA3AF.toInt())
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(msg)

        challengeButton = Button(this).apply {
            text = "Conquistar minutos extras"
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0xFF047857.toInt())
            }
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(16), 0, dp(4)) }
            setOnClickListener { chooseChallenge() }
        }
        root.addView(challengeButton)
        refreshChallengeButton()

        dots = TextView(this).apply {
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            letterSpacing = 0.3f
            setPadding(0, dp(20), 0, dp(20))
        }
        root.addView(dots)
        updateDots()

        keypadContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("⌫", "0", "OK")
        )
        for (r in rows) {
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_HORIZONTAL
            }
            for (k in r) {
                val isOK = k == "OK"
                line.addView(circleKey(k, isOK) {
                    when (k) {
                        "⌫" -> backspace()
                        "OK" -> submit()
                        else -> press(k)
                    }
                })
            }
            keypadContainer.addView(line)
        }
        root.addView(keypadContainer)

        val emergency = TextView(this).apply {
            text = "📞  Chamada de emergência"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(20), dp(14), dp(20), dp(14))
            isClickable = true; isFocusable = true
            setOnClickListener { v ->
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                emergencyCall()
            }
        }
        val shape = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(0xFFB91C1C.toInt())
        }
        emergency.background = RippleDrawable(
            ColorStateList.valueOf(Color.argb(70, 255, 255, 255)), shape, null
        )
        emergency.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(20), dp(24), dp(20), 0) }
        root.addView(emergency)

        root.addView(TextView(this).apply {
            text = "Abre o discador por 45 segundos"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(0xFF6B7280.toInt())
            setPadding(0, dp(8), 0, 0)
        })

        return ScrollView(this).apply {
            isFillViewport = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF0F172A.toInt(), 0xFF1E1B4B.toInt(), 0xFF0F172A.toInt())
            )
            addView(root)
        }
    }

    private fun circleKey(text: String, isOK: Boolean, onClick: () -> Unit): TextView {
        val tv = TextView(this).apply {
            this.text = text
            textSize = if (isOK) 16f else 24f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, if (isOK) Typeface.BOLD else Typeface.NORMAL)
            isClickable = true; isFocusable = true
            setOnClickListener { v ->
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).withEndAction {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                }.start()
                onClick()
            }
        }
        val shape = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (isOK) setColor(0xFF16A34A.toInt())
            else { setColor(0xFF1F2937.toInt()); setStroke(dp(1), 0xFF374151.toInt()) }
        }
        tv.background = RippleDrawable(
            ColorStateList.valueOf(Color.argb(70, 255, 255, 255)), shape, null
        )
        tv.layoutParams = LinearLayout.LayoutParams(dp(70), dp(70)).apply {
            setMargins(dp(8), dp(8), dp(8), dp(8))
        }
        keys.add(tv)
        return tv
    }

    // -------------------------------------------------------------- senha
    private fun updateDots() {
        dots.text = if (pin.isEmpty()) "· · · ·"
        else "●".repeat(pin.length).toCharArray().joinToString(" ")
    }

    private fun press(d: String) {
        if (Prefs.lockoutRemainingMs(this) > 0L) return
        if (pin.length < 8) {
            pin.append(d)
            updateDots()
            dots.animate().scaleX(1.1f).scaleY(1.1f).setDuration(80).withEndAction {
                dots.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }.start()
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
            shake()
            refreshLockout()
        }
    }

    private fun shake() {
        ObjectAnimator.ofFloat(keypadContainer, "translationX",
            0f, 25f, -25f, 25f, -25f, 15f, -15f, 6f, -6f, 0f
        ).apply {
            duration = 500
            interpolator = AccelerateDecelerateInterpolator()
        }.start()
    }

    private val lockoutTick = object : Runnable {
        override fun run() {
            val left = Prefs.lockoutRemainingMs(this@LockActivity)
            if (left > 0L) {
                msg.text = "Muitas tentativas. Aguarde ${(left + 999) / 1000}s"
                keys.forEach { it.isEnabled = false; it.alpha = 0.4f }
                handler.postDelayed(this, 500)
            } else {
                keys.forEach { it.isEnabled = true; it.alpha = 1f }
                if (msg.text.startsWith("Muitas")) msg.text = "Digite a senha para liberar"
            }
        }
    }

    private fun refreshLockout() {
        handler.removeCallbacks(lockoutTick)
        handler.post(lockoutTick)
    }

    // ---------------------------------------------------------- desafios educativos
    private fun refreshChallengeButton() {
        if (!::challengeButton.isInitialized) return
        val offer = Prefs.challengeOffered(this)
        val minutes = Prefs.challengeRewardAvailable(this)
        challengeButton.visibility = if (offer) View.VISIBLE else View.GONE
        challengeButton.text = if (minutes > 0) "🏆  Conquistar +$minutes min" else "Bônus diário esgotado"
        // Mantém o botão consultável se o dia mudar enquanto a tela estiver aberta.
        challengeButton.alpha = if (minutes > 0) 1f else 0.6f
    }

    private fun chooseChallenge() {
        val minutes = Prefs.challengeRewardAvailable(this)
        if (minutes <= 0) {
            refreshChallengeButton()
            Toast.makeText(this, "Sem minutos extras disponíveis. Peça ajuda aos pais.", Toast.LENGTH_SHORT).show()
            return
        }
        val config = Prefs.challengeConfig(this)
        val subjects = ChallengeSubject.values().filter { it in config.subjects }
        if (subjects.isEmpty()) return
        challengeDialog = AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("Escolha um desafio")
            .setItems(subjects.map { it.label + " · +" + minutes + " min" }.toTypedArray()) { _, index ->
                runChallenge(subjects[index], config.level)
            }
            .setNegativeButton("Voltar", null)
            .show()
    }

    private fun runChallenge(subject: ChallengeSubject, level: Int) {
        if (Prefs.challengeRewardAvailable(this) <= 0) return
        var correct = 0
        var completed = false
        val seen = mutableSetOf<String>()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        val scroll = ScrollView(this).apply { addView(box) }
        val dialog = AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle(subject.label)
            .setView(scroll)
            .setNegativeButton("Voltar", null)
            .create()

        fun label(text: String, size: Float, bold: Boolean = false): TextView =
            TextView(this@LockActivity).apply {
                this.text = text
                textSize = size
                setTextColor(0xFF111827.toInt())
                if (bold) setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(8), 0, dp(8))
            }

        fun finishChallenge() {
            if (completed) return
            completed = true
            val reward = Prefs.grantChallengeReward(this, subject)
            dialog.dismiss()
            if (reward > 0) {
                // O serviço continua ativo e passa a monitorar a nova sessão.
                LockService.start(this)
                Toast.makeText(this, "Parabéns! Você ganhou $reward minutos extras.", Toast.LENGTH_LONG).show()
                finish()
            } else {
                refreshChallengeButton()
                Toast.makeText(this, "Bônus indisponível. O bloqueio continua ativo.", Toast.LENGTH_LONG).show()
            }
        }

        fun showQuestion() {
            if (completed) return
            val question = ChallengeBank.next(subject, level, seen)
            seen.add(question.prompt)
            box.removeAllViews()
            scroll.scrollTo(0, 0)
            box.addView(label("Acertos: $correct de ${ChallengeBank.REQUIRED_CORRECT}", 14f))
            box.addView(label(question.prompt, 22f, true))
            var answered = false
            val buttons = mutableListOf<Button>()
            question.choices.forEach { option ->
                val answer = Button(dialog.context).apply {
                    text = option
                    isAllCaps = false
                    textSize = 16f
                    minimumHeight = dp(48)
                    setOnClickListener {
                        if (answered || completed) return@setOnClickListener
                        answered = true
                        buttons.forEach { it.isEnabled = false }
                        val right = option == question.answer
                        if (right) correct++
                        if (correct >= ChallengeBank.REQUIRED_CORRECT) {
                            finishChallenge()
                        } else {
                            box.addView(label(
                                if (right) "Muito bem! Continue."
                                else "Boa tentativa! A resposta é: ${question.answer}.",
                                15f, true
                            ))
                            box.addView(Button(dialog.context).apply {
                                text = "Próxima pergunta"
                                isAllCaps = false
                                setOnClickListener { showQuestion() }
                            })
                        }
                    }
                }
                buttons.add(answer)
                box.addView(answer)
            }
        }

        dialog.setOnDismissListener { refreshChallengeButton() }
        challengeDialog = dialog
        showQuestion()
        dialog.show()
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