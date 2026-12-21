package remoto

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.util.UUID

class RepositorioDonnaRemotoTest {
    private class DaoMemoria : OperacionRemotaDao {
        private val filas = linkedMapOf<String, OperacionRemotaLocal>()
        override suspend fun insertar(operacion: OperacionRemotaLocal): Long =
            if (filas.putIfAbsent(operacion.clave, operacion) == null) 1L else -1L
        override suspend fun buscar(clave: String): OperacionRemotaLocal? = filas[clave]
        override suspend fun pendientes(usuario: String): List<OperacionRemotaLocal> =
            filas.values.filter { it.usuarioId == usuario && it.resultadoJson == null }
        override suspend fun eliminarRechazada(clave: String, usuario: String): Int {
            val fila = filas[clave] ?: return 0
            if (fila.usuarioId != usuario || fila.resultadoJson != null) return 0
            filas.remove(clave)
            return 1
        }
        override suspend fun completar(clave: String, usuario: String, resultado: String): Int {
            val fila = filas[clave] ?: return 0
            if (fila.usuarioId != usuario || fila.resultadoJson != null) return 0
            filas[clave] = fila.copy(resultadoJson = resultado)
            return 1
        }
    }

    private val sesion = SesionSupabaseDonna(UUID.randomUUID(), "jwt-ficticio")
    private val json = """{"id":"pedido-ficticio","revision":1}"""

    @Test fun clave_y_payload_persisten_antes_de_llamar_al_servidor() = runBlocking {
        val dao = DaoMemoria()
        val clave = UUID.randomUUID()
        val cliente = ClienteSupabaseDonna(TransporteHttp { error("No debe enviar durante preparación") })
        val repo = RepositorioDonnaRemoto(cliente, dao)
        val comando = repo.prepararSerializado(sesion, TipoOperacionDonna.PEDIDO_ESTADO, json, clave)
        assertEquals(clave, comando.clave)
        assertEquals(json, dao.buscar(clave.toString())?.datosJson)
        assertEquals(1, repo.pendientes(sesion).size)
    }

    @Test fun reintento_tras_perder_red_reutiliza_mismo_cuerpo_y_guarda_respuesta() = runBlocking {
        val peticiones = mutableListOf<PeticionHttp>()
        val dao = DaoMemoria()
        val cliente = ClienteSupabaseDonna(TransporteHttp {
            peticiones += it
            if (peticiones.size == 1) throw IOException("red simulada")
            RespuestaHttp(200, """{"id":"pedido-confirmado","revision":2}""")
        })
        val repo = RepositorioDonnaRemoto(cliente, dao)
        val clave = UUID.randomUUID()
        repo.prepararSerializado(sesion, TipoOperacionDonna.PEDIDO_ESTADO, json, clave)
        try { repo.ejecutar(sesion, clave); fail("Se esperaba fallo de red") }
        catch (_: IOException) { assertEquals(1, repo.pendientes(sesion).size) }
        // Simula volver a construir el repositorio tras reiniciar el proceso.
        val reconstruido = RepositorioDonnaRemoto(cliente, dao)
        val respuesta = reconstruido.ejecutar(sesion, clave)
        assertEquals(peticiones[0].cuerpo, peticiones[1].cuerpo)
        assertTrue(peticiones[0].cuerpo.orEmpty().contains(clave.toString()))
        assertEquals(respuesta, reconstruido.ejecutar(sesion, clave))
        assertEquals(2, peticiones.size)
        assertTrue(reconstruido.pendientes(sesion).isEmpty())
    }

    @Test fun no_permite_cambiar_payload_ni_cuenta_para_una_clave_existente() = runBlocking {
        val repo = RepositorioDonnaRemoto(ClienteSupabaseDonna(TransporteHttp { error("No enviar") }), DaoMemoria())
        val clave = UUID.randomUUID()
        repo.prepararSerializado(sesion, TipoOperacionDonna.PEDIDO_ESTADO, json, clave)
        try {
            repo.prepararSerializado(sesion, TipoOperacionDonna.PEDIDO_ESTADO, """{"revision":2}""", clave)
            fail("Aceptó carga distinta")
        } catch (_: IllegalArgumentException) { }
        val otra = SesionSupabaseDonna(UUID.randomUUID(), "otro-jwt")
        try { repo.ejecutar(otra, clave); fail("Aceptó otra cuenta") }
        catch (_: IllegalArgumentException) { }
        assertTrue(repo.pendientes(otra).isEmpty())
        assertEquals(1, repo.pendientes(sesion).size)
    }

    @Test fun consultas_usan_https_api_key_y_jwt_no_service_role() = runBlocking {
        var ultima: PeticionHttp? = null
        val cliente = ClienteSupabaseDonna(TransporteHttp { ultima = it; RespuestaHttp(200, "[]") })
        assertEquals("[]", cliente.consultar(sesion, ConsultaDonna.PEDIDOS, limite = 20))
        val p = requireNotNull(ultima)
        assertTrue(p.url.startsWith(ConfiguracionDonnaRemota.URL + "/rest/v1/pedidos?"))
        assertEquals("Bearer jwt-ficticio", p.cabeceras["Authorization"])
        assertTrue(p.cabeceras["apikey"].orEmpty().startsWith("sb_publishable_"))
        assertEquals("GET", p.metodo)
    }

    @Test fun solicitud_rechazada_no_marca_operacion_completada() = runBlocking {
        val repo = RepositorioDonnaRemoto(ClienteSupabaseDonna(TransporteHttp { RespuestaHttp(409, "") }), DaoMemoria())
        val clave = UUID.randomUUID()
        repo.prepararSerializado(sesion, TipoOperacionDonna.PEDIDO_ESTADO, json, clave)
        try { repo.ejecutar(sesion, clave); fail("Esperaba error HTTP") }
        catch (e: FalloServidorDonna) { assertEquals(409, e.codigoHttp) }
        assertEquals(1, repo.pendientes(sesion).size)
    }

    @Test fun diagnostico_exige_salud_y_rechazo_anonimo() = runBlocking {
        val solicitudes = mutableListOf<PeticionHttp>()
        val cliente = ClienteSupabaseDonna(TransporteHttp {
            solicitudes += it
            RespuestaHttp(if (it.url.endsWith("/health")) 200 else 403, "")
        })
        assertTrue(cliente.diagnosticar().proteccionConfirmada)
        assertTrue(solicitudes.all { !it.cabeceras.containsKey("Authorization") })
        assertFalse(DiagnosticoBackendDonna(200, 402).proteccionConfirmada)
        assertFalse(DiagnosticoBackendDonna(200, 200).proteccionConfirmada)
    }
}
