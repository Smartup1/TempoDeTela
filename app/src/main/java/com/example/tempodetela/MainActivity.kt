package com.example.tempodetela

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Tela dos pais: cria a senha, escolhe o tempo e inicia/encerra a sessão. */
class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var content: LinearLayout
    private var selectedMinutes = 30
    private var customField: EditText? = null
    private var timerText: TextView? = null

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
            setPadding(dp(20), dp(28), dp(20), dp(28))
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(0xFFF3F4F6.toInt())
            addView(content)
        })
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

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        render()
    }

    // --------------------------------------------------------------- helpers
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun title(text: String) = TextView(this).apply {
        this.text = text
        textSize = 28f
        setTextColor(0xFF111827.toInt())
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, 0, 0, dp(12))
    }

    private fun section(text: String) = TextView(this).apply {
        this.text = text
        textSize = 18f
        setTextColor(0xFF111827.toInt())
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(20), 0, dp(6))
    }

    private fun body(text: String, color: Int = 0xFF374151.toInt()) = TextView(this).apply {
        this.text = text
        textSize = 15f
        setTextColor(color)
        setPadding(0, dp(2), 0, dp(2))
    }

    private fun button(text: String, bg: Int, fg: Int, weight: Float = 0f, onClick: () -> Unit): Button =
        Button(this).apply {
            this.text = text
            isAllCaps = false
            textSize = 16f
            setTextColor(fg)
            setBackgroundColor(bg)
            setOnClickListener { onClick() }
            layoutParams = if (weight > 0f) {
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight).apply {
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                }
            } else {
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, dp(6), 0, dp(6)) }
            }
        }

    private fun numberField(hint: String, secret: Boolean): EditText = EditText(this).apply {
        this.hint = hint
        inputType = if (secret) {
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        } else {
            InputType.TYPE_CLASS_NUMBER
        }
    }

    private fun minutesLabel(m: Int): String = when {
        m < 60 -> "$m min"
        m % 60 == 0 -> "${m / 60} h"
        else -> "${m / 60} h ${m % 60} min"
    }

    // ---------------------------------------------------------------- telas
    private fun render() {
        content.removeAllViews()
        timerText = null
        customField = null
        content.addView(title("Tempo de Tela"))
        when {
            !Prefs.hasPin(this) -> renderSetup()
            Prefs.remainingMs(this) != null -> renderRunning()
            else -> renderIdle()
        }
    }

    private fun renderSetup() {
        content.addView(body("Primeiro, crie a senha dos pais (de 4 a 8 números). Ela será pedida para liberar o celular quando o tempo acabar."))
        val a = numberField("Nova senha", true)
        val b = numberField("Repita a senha", true)
        content.addView(a)
        content.addView(b)
        content.addView(button("Salvar senha", 0xFF2563EB.toInt(), Color.WHITE) {
            val p1 = a.text.toString()
            val p2 = b.text.toString()
            when {
                p1.length !in 4..8 -> toast("A senha precisa ter de 4 a 8 números")
                p1 != p2 -> toast("As senhas não são iguais")
                else -> {
                    Prefs.setPin(this, p1)
                    toast("Senha criada. Guarde-a bem!")
                    render()
                }
            }
        })
    }

    private fun renderIdle() {
        content.addView(body("Escolha por quanto tempo a criança pode usar o celular. Quando o tempo acabar, a tela é bloqueada e só abre com a senha."))
        content.addView(section("Duração da sessão"))
        listOf(15, 30, 45, 60, 90, 120).chunked(3).forEach { group ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            group.forEach { m ->
                val selected = m == selectedMinutes
                line.addView(
                    button(
                        minutesLabel(m),
                        if (selected) 0xFF2563EB.toInt() else 0xFFE5E7EB.toInt(),
                        if (selected) Color.WHITE else Color.BLACK,
                        weight = 1f
                    ) {
                        selectedMinutes = m
                        render()
                    }
                )
            }
            content.addView(line)
        }
        val custom = numberField("Outro valor (em minutos)", false)
        customField = custom
        content.addView(custom)
        content.addView(button("▶  Iniciar sessão", 0xFF16A34A.toInt(), Color.WHITE) { startSession() })

        content.addView(section("Permissões (faça uma vez)"))
        permissionRow(
            "Exibir sobre outros apps (obrigatória)",
            Settings.canDrawOverlays(this),
            "Permitir"
        ) {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
        if (Build.VERSION.SDK_INT >= 33) {
            permissionRow(
                "Notificações (mostra o tempo restante)",
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
                "Permitir"
            ) { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) }
        }
        val power = getSystemService(PowerManager::class.java)
        permissionRow(
            "Sem economia de bateria (evita que o sistema feche o app)",
            power.isIgnoringBatteryOptimizations(packageName),
            "Permitir"
        ) {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            )
        }
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ComponentName(this, AdminReceiver::class.java)
        permissionRow(
            "Proteção contra desinstalação",
            dpm.isAdminActive(admin),
            "Ativar"
        ) {
            startActivity(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                    .putExtra(
                        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Impede que o app seja desinstalado sem antes desativar este administrador."
                    )
            )
        }

        content.addView(section("Senha"))
        content.addView(button("Alterar senha", 0xFFE5E7EB.toInt(), Color.BLACK) {
            askPin("Digite a senha atual") { showChangePin() }
        })
    }

    private fun renderRunning() {
        content.addView(body("A sessão termina em:"))
        val t = TextView(this).apply {
            textSize = 54f
            gravity = Gravity.CENTER
            setTextColor(0xFF111827.toInt())
            setPadding(0, dp(16), 0, dp(16))
        }
        timerText = t
        content.addView(t)
        updateTimer()
        content.addView(body("Quando chegar a zero, o celular bloqueia e só abre com a senha dos pais."))
        content.addView(button("🔒 Bloquear agora", 0xFFF59E0B.toInt(), Color.BLACK) {
            Prefs.lockNow(this)
            LockService.start(this)
            startActivity(Intent(this, LockActivity::class.java))
        })
        content.addView(button("Encerrar sessão (pede a senha)", 0xFFE5E7EB.toInt(), Color.BLACK) {
            askPin("Digite a senha para encerrar") {
                Prefs.unlock(this)
                LockService.stop(this)
                toast("Sessão encerrada")
                render()
            }
        })
    }

    private fun permissionRow(text: String, ok: Boolean, action: String, onClick: () -> Unit) {
        content.addView(body((if (ok) "✅ " else "⚠️ ") + text, if (ok) 0xFF15803D.toInt() else 0xFFB45309.toInt()))
        if (!ok) content.addView(button(action, 0xFFE5E7EB.toInt(), Color.BLACK) { onClick() })
    }

    // ---------------------------------------------------------------- ações
    private fun startSession() {
        val typed = customField?.text?.toString()?.trim().orEmpty()
        val minutes = if (typed.isNotEmpty()) (typed.toIntOrNull() ?: 0) else selectedMinutes
        if (minutes !in 1..720) {
            toast("Informe um tempo entre 1 e 720 minutos")
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            toast("Antes, permita \"Exibir sobre outros apps\"")
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
            return
        }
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
        if (rem == null) {
            render()
            return
        }
        val s = (rem.coerceAtLeast(0L) + 999) / 1000
        label.text = String.format("%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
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

    private fun showChangePin() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val a = numberField("Nova senha (4 a 8 números)", true)
        val b = numberField("Repita a nova senha", true)
        box.addView(a)
        box.addView(b)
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
