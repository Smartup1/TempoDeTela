package com.example.tempodetela

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Depois de reiniciar o celular, volta a bloquear se estava bloqueado ou com sessão em andamento. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Prefs.isLocked(context) || Prefs.sessionActive(context)) {
            try {
                LockService.start(context)
            } catch (e: Exception) {
                // sem permissão para iniciar agora; abrir o app resolve
            }
        }
    }
}
