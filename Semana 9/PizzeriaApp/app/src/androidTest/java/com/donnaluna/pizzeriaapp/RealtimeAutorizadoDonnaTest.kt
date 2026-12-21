package com.donnaluna.pizzeriaapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import remoto.SenalRealtimeDonna

/** Prueba optativa contra una cuenta de demostración previamente iniciada.
 * No recibe credenciales, ni crea usuarios, ni altera pedidos reales.
 */
@RunWith(AndroidJUnit4::class)
class RealtimeAutorizadoDonnaTest {
    @Test fun suscripcion_real_con_sesion_autorizada() = runBlocking {
        val app=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as DonnaLunaApplication
        val perfil=checkNotNull(app.auth.restaurar()) { "Inicia sesión con la cuenta de demostración antes de ejecutar esta prueba." }
        val pedidos=withTimeout(25_000) { app.portal.observar(perfil,"Pedidos").first { it==SenalRealtimeDonna.CONECTADO } }
        assertEquals(SenalRealtimeDonna.CONECTADO,pedidos)
        val avisos=withTimeout(25_000) { app.portal.observar(perfil,"Avisos").first { it==SenalRealtimeDonna.CONECTADO } }
        assertEquals(SenalRealtimeDonna.CONECTADO,avisos)
        // REST se consulta con la misma sesión y sus políticas de acceso.
        app.portal.pedidos(perfil); app.portal.avisos(perfil)
        Unit
    }
}
