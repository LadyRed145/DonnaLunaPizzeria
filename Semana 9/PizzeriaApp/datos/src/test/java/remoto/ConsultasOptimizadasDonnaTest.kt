package remoto

import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ConsultasOptimizadasDonnaTest {
    private val sesion=SesionSupabaseDonna(UUID.randomUUID(),"jwt-prueba")
    private suspend fun url(c: ConsultaDonna): String {
        var resultado=""
        val cliente=ClienteSupabaseDonna(TransporteHttp { p->resultado=p.url;RespuestaHttp(200,"[]") })
        cliente.consultar(sesion,c,limite=100,desplazamiento=100)
        return resultado
    }
    @Test fun pedidos_y_clientes_descartan_archivados_en_servidor() = runBlocking {
        assertTrue(url(ConsultaDonna.PEDIDOS).contains("eliminado_en=is.null"))
        assertTrue(url(ConsultaDonna.CLIENTES).contains("eliminado_en=is.null"))
        assertTrue(url(ConsultaDonna.PEDIDOS).contains("offset=100"))
    }
    @Test fun trabajo_background_pide_solo_avisos_no_leidos() = runBlocking {
        assertTrue(url(ConsultaDonna.AVISOS_NO_LEIDOS).contains("leido_en=is.null"))
        assertFalse(url(ConsultaDonna.AVISOS).contains("leido_en=is.null"))
    }
    @Test fun catalogo_y_repartidores_solo_activos() = runBlocking {
        listOf(ConsultaDonna.PRODUCTOS,ConsultaDonna.VARIANTES,ConsultaDonna.REPARTIDORES).forEach {
            assertTrue(url(it).contains("activo=eq.true"))
        }
        assertFalse(url(ConsultaDonna.INGREDIENTES).contains("stock"))
    }
}
