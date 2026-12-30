package com.example.tempodetela

import android.app.admin.DeviceAdminReceiver

/** Só existe para o app poder virar "administrador do dispositivo": isso impede desinstalar o app
 *  sem antes desativar o administrador em Configurações. */
class AdminReceiver : DeviceAdminReceiver()
