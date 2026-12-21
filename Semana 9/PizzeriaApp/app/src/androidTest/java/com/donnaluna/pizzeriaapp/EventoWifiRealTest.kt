package com.donnaluna.pizzeriaapp

import android.net.wifi.WifiManager
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Auditoría separada: cambia temporalmente el Wi-Fi únicamente en el emulador. */
@RunWith(AndroidJUnit4::class)
class EventoWifiRealTest {
    @get:Rule val compose = createAndroidComposeRule<RepartoActivity>()
    private val instrumento = InstrumentationRegistry.getInstrumentation()
    private val wifi = requireNotNull(instrumento.targetContext.applicationContext.getSystemService(WifiManager::class.java))

    private fun cambiar(estado: Int) {
        val comando = if (estado == WifiManager.WIFI_STATE_ENABLED) "svc wifi enable" else "svc wifi disable"
        ParcelFileDescriptor.AutoCloseInputStream(instrumento.uiAutomation.executeShellCommand(comando)).use {
            it.readBytes()
        }
    }

    @Test fun evento_wifi_real_actualiza_interfaz_y_restaura_estado() {
        val monitor = compose.activity.monitorWifi
        compose.waitUntil(20_000L) {
            wifi.wifiState in setOf(WifiManager.WIFI_STATE_ENABLED, WifiManager.WIFI_STATE_DISABLED) &&
                monitor.estado.value == wifi.wifiState
        }
        val original = wifi.wifiState
        val destino = if (original == WifiManager.WIFI_STATE_ENABLED) WifiManager.WIFI_STATE_DISABLED else WifiManager.WIFI_STATE_ENABLED
        try {
            val antes = monitor.eventos.value
            cambiar(destino)
            compose.waitUntil(30_000L) {
                wifi.wifiState == destino && monitor.estado.value == destino && monitor.eventos.value > antes
            }
            compose.waitUntil(20_000L) { compose.onAllNodes(androidx.compose.ui.test.hasTestTag("estado-wifi")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("estado-wifi").assertTextEquals("${MonitorWifi.etiqueta(destino)} · Pedidos locales")
            EvidenciaDonna.capturar("10_evento_wifi_real")
        } finally {
            cambiar(original)
            compose.waitUntil(30_000L) { wifi.wifiState == original && monitor.estado.value == original }
        }
        compose.onNodeWithTag("estado-wifi").assertTextEquals("${MonitorWifi.etiqueta(original)} · Pedidos locales")
    }
}
