package com.example.tempodetela

import android.Manifest
import android.animation.ObjectAnimator
import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.Spinner
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Painel dos pais — visual moderno com cartões, anel de progresso e chips. */
class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var content: LinearLayout
    private var selectedMinutes = 30
    private var customField: EditText? = null
    private var timerText: TextView? = null
    private var ring: ProgressRing? = null
    private var lastState: String? = null

    private val uiPrefs by lazy { getSharedPreferences("tempodetela_ui", Context.MODE_PRIVATE) }

    private val refresher = object : Runnable {
        override fun run() {
            updateTimer()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(32))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFFEFF6FF.toInt(), 0xFFF9FAFB.toInt(), 0xFFF3F4F6.toInt())
            )
            addView(content)
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        if (Prefs.isLocked(this)) {
            LockService.start(this)
            startActivity(Intent(this, LockActivity::class.java))
        }
        render()
        handler.post(refresher)
    }

    override fun onPause() {
        handler.removeCallbacks(refresher)
        super.onPause()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        render()
    }

    // ============================================================ helpers
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun title(text: String) = TextView(this).apply {
        this.text = text; textSize = 22f; setTextColor(0xFF111827.toInt())
        setTypeface(typeface, Typeface.BOLD); setPadding(0, 0, 0, dp(4))
    }

    private fun section(text: String) = TextView(this).apply {
        this.text = text; textSize = 16f; setTextColor(0xFF111827.toInt())
        setTypeface(typeface, Typeface.BOLD); setPadding(0, 0, 0, dp(8))
    }

    private fun body(text: String, color: Int = 0xFF374151.toInt()) = TextView(this).apply {
        this.text = text; textSize = 14f; setTextColor(color)
        setPadding(0, dp(2), 0, dp(2)); setLineSpacing(dp(3).toFloat(), 1.0f)
    }
    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(20))
        background = GradientDrawable().apply {
            cornerRadius = dp(24).toFloat()
            setColor(Color.WHITE)
            setStroke(dp(1), 0xFFE5E7EB.toInt())
        }
        elevation = dp(2).toFloat()
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(8), 0, dp(8)) }
    }

    private fun button(text: String, bg: Int, fg: Int, weight: Float = 0f, onClick: () -> Unit): TextView {
        val tv = TextView(this).apply {
            this.text = text; textSize = 15f; gravity = Gravity.CENTER
            setTextColor(fg); setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            isClickable = true; isFocusable = true
            setOnClickListener { v ->
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            }
        }
        val shape = GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setColor(bg)
        }
        tv.background = RippleDrawable(
            ColorStateList.valueOf(Color.argb(60, 255, 255, 255)), shape, null
        )
        tv.layoutParams = if (weight > 0f) {
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight).apply {
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
        } else {
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, dp(6), 0, dp(6)) }
        }
        return tv
    }

    private fun chip(text: String, selected: Boolean, onClick: () -> Unit): TextView {
        val tv = TextView(this).apply {
            this.text = text; textSize = 14f; gravity = Gravity.CENTER
            setTextColor(if (selected) Color.WHITE else 0xFF374151.toInt())
            setTypeface(typeface, if (selected) Typeface.BOLD else Typeface.NORMAL)
            isClickable = true; isFocusable = true
            setPadding(dp(8), dp(12), dp(8), dp(12))
            setOnClickListener { v ->
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            }
        }
        val shape = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(if (selected) 0xFF2563EB.toInt() else Color.WHITE)
            setStroke(dp(1), if (selected) 0xFF2563EB.toInt() else 0xFFD1D5DB.toInt())
        }
        tv.background = RippleDrawable(
            ColorStateList.valueOf(Color.argb(50, 0, 0, 0)), shape, null
        )
        tv.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(dp(4), dp(4), dp(4), dp(4))
        }
        return tv
    }

    private fun numberField(hint: String, secret: Boolean): EditText = EditText(this).apply {
        this.hint = hint
        inputType = if (secret) {
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        } else {
            InputType.TYPE_CLASS_NUMBER
        }
        textSize = 15f
        setTextColor(0xFF111827.toInt())
        setHintTextColor(0xFF9CA3AF.toInt())
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(0xFFF9FAFB.toInt())
            setStroke(dp(1), 0xFFD1D5DB.toInt())
        }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(0, dp(6), 0, dp(6)) }
    }

    private fun minutesLabel(m: Int): String = when {
        m < 60 -> "$m min"
        m % 60 == 0 -> "${m / 60} h"
        else -> "${m / 60} h ${m % 60} min"
    }

    // ============================================================ telas
    private fun render() {
        val state = when {
            !Prefs.hasPin(this) -> "setup"
            Prefs.remainingMs(this) != null -> "running"
            else -> "idle"
        }
        val stateChanged = state != lastState
        lastState = state

        content.removeAllViews()
        timerText = null
        customField = null
        ring = null

        content.addView(buildHeader())

        when (state) {
            "setup" -> renderSetup()
            "running" -> renderRunning()
            else -> renderIdle()
        }

        if (stateChanged) {
            content.alpha = 0f
            content.translationY = dp(16).toFloat()
            content.animate()
                .alpha(1f).translationY(0f)
                .setDuration(300)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun buildHeader(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), dp(4), dp(4), dp(16))

        addView(TextView(this@MainActivity).apply {
            text = "⏰"
            textSize = 40f
            gravity = Gravity.CENTER
            setPadding(0, 0, dp(12), 0)
        })

        val col = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this@MainActivity).apply {
            text = "Tempo de Tela"
            textSize = 24f
            setTextColor(0xFF111827.toInt())
            setTypeface(typeface, Typeface.BOLD)
        })
        col.addView(TextView(this@MainActivity).apply {
            text = "Controle parental inteligente"
            textSize = 13f
            setTextColor(0xFF6B7280.toInt())
        })
        addView(col)
    }

    private fun renderSetup() {
        content.addView(card().apply {
            addView(title("Crie sua senha"))
            addView(body("Uma senha de 4 a 8 números. Ela será pedida quando o tempo acabar.", 0xFF6B7280.toInt()))
            val a = numberField("Nova senha", true)
            val b = numberField("Repita a senha", true)
            addView(a); addView(b)
            addView(button("Salvar senha", 0xFF2563EB.toInt(), Color.WHITE) {
                val p1 = a.text.toString(); val p2 = b.text.toString()
                when {
                    p1.length !in 4..8 -> toast("A senha precisa ter de 4 a 8 números")
                    p1 != p2 -> toast("As senhas não são iguais")
                    else -> {
                        Prefs.setPin(this@MainActivity, p1)
                        toast("Senha criada. Guarde-a bem!")
                        render()
                    }
                }
            })
        })
    }

    private fun renderIdle() {
        content.addView(body("Escolha quanto tempo a criança pode usar. Ao acabar, a tela trava. Se os pais habilitarem desafios, a criança poderá conquistar minutos extras.", 0xFF6B7280.toInt()).apply {
            setPadding(dp(4), dp(4), dp(4), dp(4))
        })

        content.addView(card().apply {
            addView(section("Duração da sessão"))
            listOf(15, 30, 45, 60, 90, 120).chunked(3).forEach { group ->
                val line = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
                group.forEach { m ->
                    line.addView(chip(minutesLabel(m), m == selectedMinutes) {
                        selectedMinutes = m
                        render()
                    })
                }
                addView(line)
            }
            val custom = numberField("Outro valor (em minutos)", false)
            customField = custom
            addView(custom)
            addView(button("▶  Iniciar sessão", 0xFF16A34A.toInt(), Color.WHITE) { startSession() })
        })

        content.addView(card().apply {
            addView(section("Desafios educativos"))
            val config = Prefs.challengeConfig(this@MainActivity)
            if (config.enabled) {
                addView(body("Ativos • ${ChallengeBank.levels[config.level]}"))
                addView(body("${config.reward} min por desafio • até ${config.dailyLimit} min extras por dia"))
                addView(body("Bônus utilizado hoje: ${Prefs.bonusUsedToday(this@MainActivity)} min"))
            } else {
                addView(body("A criança poderá ganhar minutos extras respondendo perguntas. Funciona sem internet."))
            }
            addView(button("Configurar desafios", 0xFF2563EB.toInt(), Color.WHITE) {
                askPin("Senha dos pais") { showChallengeSettings() }
            })
        })

        content.addView(card().apply {
            addView(section("Permissões"))
            addView(body("Faça uma vez para o bloqueio funcionar perfeitamente.", 0xFF6B7280.toInt()))

            permissionRow(this, "Exibir sobre outros apps",
                Settings.canDrawOverlays(this@MainActivity), "Permitir") {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
            }

            if (Build.VERSION.SDK_INT >= 33) {
                permissionRow(this, "Notificações",
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
                    "Permitir") { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) }
            }

            val power = getSystemService(PowerManager::class.java)
            permissionRow(this, "Sem economia de bateria",
                power.isIgnoringBatteryOptimizations(packageName), "Permitir") {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")))
            }

            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val admin = ComponentName(this@MainActivity, AdminReceiver::class.java)
            permissionRow(this, "Proteção contra desinstalação",
                dpm.isAdminActive(admin), "Ativar") {
                startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Impede que o app seja desinstalado sem antes desativar este administrador."))
            }
        })

        content.addView(card().apply {
            addView(section("Senha"))
            addView(button("Alterar senha", 0xFFF3F4F6.toInt(), 0xFF111827.toInt()) {
                askPin("Digite a senha atual") { showChangePin() }
            })
        })
    }

    private fun permissionRow(parent: LinearLayout, text: String, ok: Boolean, action: String, onClick: () -> Unit) {
        parent.addView(TextView(this).apply {
            this.text = (if (ok) "✓  " else "⚠  ") + text
            textSize = 14f
            setTextColor(if (ok) 0xFF15803D.toInt() else 0xFFB45309.toInt())
            setTypeface(typeface, if (ok) Typeface.NORMAL else Typeface.BOLD)
            setPadding(0, dp(10), 0, dp(4))
        })
        if (!ok) parent.addView(button(action, 0xFFF3F4F6.toInt(), 0xFF111827.toInt()) { onClick() })
    }

    private fun renderRunning() {
        val container = card()
        container.addView(TextView(this).apply {
            text = "TEMPO RESTANTE"
            textSize = 11f
            letterSpacing = 0.15f
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(0xFF6B7280.toInt())
            setTypeface(typeface, Typeface.BOLD)
        })

        val ringContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(240), dp(240)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                setMargins(0, dp(12), 0, dp(12))
            }
        }
        val r = ProgressRing(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        ring = r
        ringContainer.addView(r)

        val t = TextView(this).apply {
            textSize = 34f
            gravity = Gravity.CENTER
            setTextColor(0xFF111827.toInt())
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            ).apply { gravity = Gravity.CENTER }
        }
        timerText = t
        ringContainer.addView(t)
        container.addView(ringContainer)

        container.addView(TextView(this).apply {
            text = "Sessão ativa"
            textSize = 13f
            gravity = Gravity.CENTER_HORIZONTAL
            setTextColor(0xFF16A34A.toInt())
            setTypeface(typeface, Typeface.BOLD)
        })
        content.addView(container)

        updateTimer()

        content.addView(button("🔒  Bloquear agora", 0xFFF59E0B.toInt(), Color.WHITE) {
            Prefs.lockNow(this)
            LockService.start(this)
            startActivity(Intent(this, LockActivity::class.java))
        })

        content.addView(button("Encerrar sessão", 0xFFE5E7EB.toInt(), 0xFF111827.toInt()) {
            askPin("Digite a senha para encerrar") {
                Prefs.unlock(this)
                LockService.stop(this)
                toast("Sessão encerrada")
                render()
            }
        })
    }

    // ============================================================ ações
    private fun startSession() {
        val typed = customField?.text?.toString()?.trim().orEmpty()
        val minutes = if (typed.isNotEmpty()) (typed.toIntOrNull() ?: 0) else selectedMinutes
        if (minutes !in 1..720) { toast("Informe um tempo entre 1 e 720 minutos"); return }
        if (!Settings.canDrawOverlays(this)) {
            toast("Antes, permita \"Exibir sobre outros apps\"")
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")))
            return
        }
        uiPrefs.edit().putLong("session_total_ms", minutes * 60_000L).apply()
        Prefs.startSession(this, minutes)
        LockService.start(this)
        toast("Sessão de ${minutesLabel(minutes)} iniciada")
        render()
    }

    private fun updateTimer() {
        val label = timerText ?: return
        if (Prefs.isLocked(this)) {
            startActivity(Intent(this, LockActivity::class.java))
            return
        }
        val rem = Prefs.remainingMs(this)
        if (rem == null) { render(); return }
        val s = (rem.coerceAtLeast(0L) + 999) / 1000
        label.text = String.format("%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)

        val total = Prefs.sessionDurationMs(this).takeIf { it > 0L }
            ?: uiPrefs.getLong("session_total_ms", 0L)
        ring?.let { r ->
            if (total > 0) r.progress = (rem.toFloat() / total).coerceIn(0f, 1f)
            r.color = when {
                rem < 60_000L -> 0xFFEF4444.toInt()
                rem < 300_000L -> 0xFFF59E0B.toInt()
                else -> 0xFF2563EB.toInt()
            }
        }

        if (rem in 1..60_000L) {
            label.animate().scaleX(1.06f).scaleY(1.06f).setDuration(400).withEndAction {
                label.animate().scaleX(1f).scaleY(1f).setDuration(400).start()
            }.start()
        }
    }

    private fun askPin(title: String, onOk: () -> Unit) {
        val input = numberField("Senha", true)
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(input)
            .setPositiveButton("OK") { _, _ ->
                if (Prefs.lockoutRemainingMs(this) > 0L) {
                    toast("Muitas tentativas. Aguarde um pouco.")
                } else if (Prefs.checkPin(this, input.text.toString())) {
                    Prefs.clearFailures(this)
                    onOk()
                } else {
                    Prefs.registerFailure(this)
                    toast("Senha incorreta")
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun showChallengeSettings() {
        val config = Prefs.challengeConfig(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        val enabled = CheckBox(this).apply {
            text = "Permitir desafios ao terminar a sessão"
            isChecked = config.enabled
        }
        box.addView(enabled)
        box.addView(body("Faixa de idade"))
        val level = Spinner(this)
        level.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, ChallengeBank.levels)
        level.setSelection(config.level)
        box.addView(level)
        box.addView(body("Matérias permitidas"))
        val choices = ChallengeSubject.values().map { subject ->
            subject to CheckBox(this).apply {
                text = subject.label
                isChecked = subject in config.subjects
            }
        }
        choices.forEach { box.addView(it.second) }
        box.addView(body("Minutos por desafio de 3 acertos (1–30)"))
        val reward = numberField("Minutos extras", false).apply { setText(config.reward.toString()) }
        box.addView(reward)
        box.addView(body("Limite de bônus por dia (0–60)"))
        val limit = numberField("Limite diário", false).apply { setText(config.dailyLimit.toString()) }
        box.addView(limit)
        box.addView(body("Bloqueios manuais continuam exigindo a senha dos pais."))
        val scroll = ScrollView(this).apply { addView(box) }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Configuração dos desafios")
            .setView(scroll)
            .setPositiveButton("Salvar", null)
            .setNegativeButton("Cancelar", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val minutes = reward.text.toString().toIntOrNull()
                val daily = limit.text.toString().toIntOrNull()
                val subjects = choices.filter { it.second.isChecked }.map { it.first }.toSet()
                if (minutes == null || minutes !in 1..30 || daily == null || daily !in 0..60) {
                    toast("Informe minutos por desafio de 1 a 30 e limite diário de 0 a 60")
                } else if (enabled.isChecked && subjects.isEmpty()) {
                    toast("Selecione ao menos uma matéria")
                } else {
                    Prefs.saveChallengeConfig(this, ChallengeConfig(
                        enabled.isChecked, level.selectedItemPosition, minutes, daily, subjects
                    ))
                    dialog.dismiss()
                    render()
                }
            }
        }
        dialog.show()
    }

    private fun showChangePin() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val a = numberField("Nova senha (4 a 8 números)", true)
        val b = numberField("Repita a nova senha", true)
        box.addView(a); box.addView(b)
        AlertDialog.Builder(this)
            .setTitle("Nova senha")
            .setView(box)
            .setPositiveButton("Salvar") { _, _ ->
                val p1 = a.text.toString()
                when {
                    p1.length !in 4..8 -> toast("A senha precisa ter de 4 a 8 números")
                    p1 != b.text.toString() -> toast("As senhas não são iguais")
                    else -> {
                        Prefs.setPin(this, p1)
                        toast("Senha alterada")
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}

/** Anel de progresso circular com gradiente sweep. */
class ProgressRing @JvmOverloads constructor(
    context: Context, attrs: android.util.AttributeSet? = null
) : View(context, attrs) {

    var progress: Float = 1f
        set(value) { field = value.coerceIn(0f, 1f); invalidate() }

    var color: Int = 0xFF2563EB.toInt()
        set(value) { field = value; updateShader(); invalidate() }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        this.color = 0xFFE5E7EB.toInt()
    }
    private val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val rect = RectF()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val size = minOf(w, h).toFloat()
        val stroke = size * 0.09f
        bgPaint.strokeWidth = stroke
        fgPaint.strokeWidth = stroke
        val pad = stroke / 2 + 2
        rect.set(pad, pad, size - pad, size - pad)
        updateShader()
    }

    private fun updateShader() {
        val size = minOf(width, height).toFloat()
        if (size <= 0f) return
        val cx = size / 2f; val cy = size / 2f
        val r = Color.red(color); val g = Color.green(color); val b = Color.blue(color)
        val light = Color.rgb(
            (r + (255 - r) * 0.35f).toInt(),
            (g + (255 - g) * 0.35f).toInt(),
            (b + (255 - b) * 0.35f).toInt()
        )
        fgPaint.shader = SweepGradient(cx, cy,
            intArrayOf(color, light, color),
            floatArrayOf(0f, 0.5f, 1f))
    }

    override fun onDraw(canvas: Canvas) {
        val offsetX = (width - minOf(width, height)) / 2f
        val offsetY = (height - minOf(width, height)) / 2f
        canvas.save()
        canvas.translate(offsetX, offsetY)
        canvas.drawArc(rect, -90f, 360f, false, bgPaint)
        if (progress > 0f) {
            canvas.drawArc(rect, -90f, 360f * progress, false, fgPaint)
        }
        canvas.restore()
    }
}