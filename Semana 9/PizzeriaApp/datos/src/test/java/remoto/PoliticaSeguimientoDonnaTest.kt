package remoto

import org.junit.Assert.*
import org.junit.Test

class PoliticaSeguimientoDonnaTest {
    @Test fun solo_vistas_autorizadas_solicitan_tablas_necesarias() {
        assertEquals(setOf("pedidos","pedido_eventos"),PoliticaSeguimientoDonna.tablas("Pedidos"))
        assertEquals(setOf("notificaciones"),PoliticaSeguimientoDonna.tablas("Avisos"))
        assertTrue(PoliticaSeguimientoDonna.tablas("Clientes").isEmpty())
    }
    @Test fun conciliacion_activa_y_respaldo() {
        assertEquals(30_000L,PoliticaSeguimientoDonna.intervalo(true))
        assertEquals(5_000L,PoliticaSeguimientoDonna.intervalo(false))
    }
    @Test fun reintentos_acotados_sin_bucle_agresivo() {
        assertEquals(2_000L,PoliticaSeguimientoDonna.reconexion(0))
        assertEquals(30_000L,PoliticaSeguimientoDonna.reconexion(100))
        assertEquals(10_000L,PoliticaSeguimientoDonna.intervalo(true,1))
        assertEquals(40_000L,PoliticaSeguimientoDonna.intervalo(false,100))
    }
    @Test fun etiqueta_no_afirma_realtime_sin_confirmacion() {
        assertTrue(PoliticaSeguimientoDonna.mensaje(true,false,false).contains("tiempo real"))
        assertFalse(PoliticaSeguimientoDonna.mensaje(false,false,false).contains("tiempo real"))
        assertTrue(PoliticaSeguimientoDonna.mensaje(true,true,true).contains("datos anteriores"))
    }
}
