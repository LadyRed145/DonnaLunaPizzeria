package remoto

import org.json.JSONObject
import java.util.UUID

/** Guarda la intención ANTES de enviar. Si la red falla, no pierde ni cambia la clave. */
class RepositorioDonnaRemoto(private val cliente: ClienteSupabaseDonna, private val dao: OperacionRemotaDao) {

    suspend fun preparar(sesion: SesionSupabaseDonna, tipo: TipoOperacionDonna, datos: JSONObject,
                         clave: UUID = UUID.randomUUID()): ComandoRemotoDonna =
        prepararSerializado(sesion, tipo, datos.toString(), clave)

    internal suspend fun prepararSerializado(sesion: SesionSupabaseDonna, tipo: TipoOperacionDonna,
                                            datosJson: String, clave: UUID): ComandoRemotoDonna {
        val comando = ComandoRemotoDonna(sesion.usuarioId, clave, tipo, datosJson)
        dao.insertar(OperacionRemotaLocal(clave.toString(), sesion.usuarioId.toString(), tipo.name,
            datosJson, System.currentTimeMillis()))
        val registrada = checkNotNull(dao.buscar(clave.toString()))
        require(registrada.usuarioId == sesion.usuarioId.toString() && registrada.tipo == tipo.name &&
            registrada.datosJson == datosJson) { "Clave reutilizada con otra cuenta, operación o solicitud" }
        return comando
    }

    suspend fun ejecutar(sesion: SesionSupabaseDonna, clave: UUID): String {
        val registrada = checkNotNull(dao.buscar(clave.toString())) { "Operación no preparada" }
        require(registrada.usuarioId == sesion.usuarioId.toString()) { "Operación de otra cuenta" }
        registrada.resultadoJson?.let { return it }
        val comando = ComandoRemotoDonna(sesion.usuarioId, clave, TipoOperacionDonna.valueOf(registrada.tipo), registrada.datosJson)
        // Ante errores o cancelación queda pendiente para reintento explícito con la misma clave.
        val respuesta = try { cliente.enviar(sesion, comando) } catch (e: FalloServidorDonna) {
            // Sólo fallos inequívocos de negocio (transacción revertida); lo ambiguo conserva su clave.
            if (RechazoOperacionDonna.esDefinitivo(e))
                dao.eliminarRechazada(clave.toString(), sesion.usuarioId.toString())
            throw e
        }
        require(respuesta.isNotBlank() && respuesta.trim().startsWith("{") && respuesta.trim().endsWith("}")) {
            "El servidor no devolvió una respuesta de operación válida"
        }
        dao.completar(clave.toString(), sesion.usuarioId.toString(), respuesta)
        val confirmada = checkNotNull(dao.buscar(clave.toString()))
        val resultado = checkNotNull(confirmada.resultadoJson)
        // En envíos simultáneos ambos retornan la primera respuesta confirmada.
        return resultado
    }

    suspend fun pendientes(sesion: SesionSupabaseDonna): List<ComandoRemotoDonna> =
        dao.pendientes(sesion.usuarioId.toString()).map {
            ComandoRemotoDonna(sesion.usuarioId, UUID.fromString(it.clave), TipoOperacionDonna.valueOf(it.tipo), it.datosJson)
        }

    suspend fun consultar(sesion: SesionSupabaseDonna, consulta: ConsultaDonna, id: UUID? = null,
                          limite: Int = 100, desplazamiento: Int = 0): String =
        cliente.consultar(sesion, consulta, id, limite, desplazamiento)

    suspend fun diagnosticar(): DiagnosticoBackendDonna = cliente.diagnosticar()
}
