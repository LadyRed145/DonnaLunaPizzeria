package com.donnaluna.pizzeriaapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Solo acepta el evento Wi-Fi; lee el estado del sistema, no los extras recibidos. */
internal class ReceptorWifi(private val actualizar: () -> Unit) : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == WifiManager.WIFI_STATE_CHANGED_ACTION) actualizar()
    }
}

/** Registro limitado al ciclo visible de reparto; no escribe pedidos ni usa la red. */
internal class MonitorWifi(contexto: Context) {
    private val contexto = contexto.applicationContext
    private val wifi = contexto.applicationContext.getSystemService(WifiManager::class.java)
    private val _estado = MutableStateFlow(WifiManager.WIFI_STATE_UNKNOWN)
    val estado = _estado.asStateFlow()
    private val _eventos = MutableStateFlow(0L)
    val eventos = _eventos.asStateFlow()
    var registrado = false
        private set
    private val receptor = ReceptorWifi {
        if (registrado) {
            actualizar()
            _eventos.value += 1L
        }
    }

    private fun actualizar() {
        _estado.value = wifi?.wifiState ?: WifiManager.WIFI_STATE_UNKNOWN
    }

    // Iniciar y detener exclusivamente en el hilo principal de la Activity.
    fun iniciar() {
        if (registrado) return
        // Evento protegido del sistema. No se confía en información de los extras.
        ContextCompat.registerReceiver(contexto, receptor,
            IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION), ContextCompat.RECEIVER_EXPORTED)
        registrado = true
        actualizar()
    }

    fun detener() {
        if (!registrado) return
        registrado = false
        contexto.unregisterReceiver(receptor)
    }

    companion object {
        fun etiqueta(estado: Int): String = when (estado) {
            WifiManager.WIFI_STATE_ENABLED -> "Wi-Fi activado"
            WifiManager.WIFI_STATE_DISABLED -> "Wi-Fi desactivado"
            WifiManager.WIFI_STATE_ENABLING -> "Wi-Fi activándose"
            WifiManager.WIFI_STATE_DISABLING -> "Wi-Fi desactivándose"
            else -> "Estado Wi-Fi no disponible"
        }
    }
}
