package com.donnaluna.pizzeriaapp

import android.content.Intent
import android.net.wifi.WifiManager
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Comprueba el filtro del evento Wi-Fi y el registro asociado al ciclo de vida. */
@RunWith(AndroidJUnit4::class)
class ReceptorWifiDonnaTest {
    private val instrumento = InstrumentationRegistry.getInstrumentation()
    private val contexto = instrumento.targetContext.applicationContext

    @Test fun filtro_ignora_acciones_ajenas_y_extras() {
        var llamadas = 0
        val receptor = ReceptorWifi { llamadas++ }
        receptor.onReceive(contexto, Intent("donna.prueba.ajena"))
        receptor.onReceive(contexto, Intent())
        assertEquals(0, llamadas)
        receptor.onReceive(contexto, Intent(WifiManager.WIFI_STATE_CHANGED_ACTION)
            .putExtra(WifiManager.EXTRA_WIFI_STATE, -1234))
        assertEquals(1, llamadas)
    }

    @Test fun registro_idempotente_y_estado_inicial_real() {
        instrumento.runOnMainSync {
            val monitor = MonitorWifi(contexto)
            val wifi = requireNotNull(contexto.getSystemService(WifiManager::class.java))
            try {
                monitor.iniciar()
                monitor.iniciar()
                assertTrue(monitor.registrado)
                assertEquals(wifi.wifiState, monitor.estado.value)
                assertTrue(MonitorWifi.etiqueta(monitor.estado.value).isNotBlank())
            } finally {
                monitor.detener()
                monitor.detener()
            }
            assertFalse(monitor.registrado)
        }
    }

    @Test fun reparto_registra_y_libera_receptor_segun_ciclo_de_vida() {
        ActivityScenario.launch(RepartoActivity::class.java).use { escenario ->
            escenario.onActivity { assertTrue(it.monitorWifi.registrado) }
            escenario.moveToState(Lifecycle.State.CREATED)
            escenario.onActivity { assertFalse(it.monitorWifi.registrado) }
            escenario.moveToState(Lifecycle.State.RESUMED)
            escenario.onActivity { assertTrue(it.monitorWifi.registrado) }
        }
    }
}
