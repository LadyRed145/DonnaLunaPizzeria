package remoto

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

/** Solicitud interna sin representación textual de credenciales o datos personales. */
internal class PeticionHttp(
    val metodo: String,
    val url: String,
    val cabeceras: Map<String, String>,
    val cuerpo: String? = null
)

internal class RespuestaHttp(val codigo: Int, val cuerpo: String)
internal fun interface TransporteHttp {
    suspend fun ejecutar(peticion: PeticionHttp): RespuestaHttp
}

internal class TransporteHttpsDonna : TransporteHttp {
    override suspend fun ejecutar(peticion: PeticionHttp): RespuestaHttp = withContext(Dispatchers.IO) {
        val url = URL(peticion.url)
        require(url.protocol == "https" && url.host == URL(ConfiguracionDonnaRemota.URL).host)
        val conexion = url.openConnection() as HttpURLConnection
        try {
            conexion.requestMethod = peticion.metodo
            conexion.connectTimeout = 12_000
            conexion.readTimeout = 20_000
            conexion.instanceFollowRedirects = false // Nunca reenviar un JWT a otro destino.
            conexion.useCaches = false
            peticion.cabeceras.forEach { (nombre, valor) -> conexion.setRequestProperty(nombre, valor) }
            peticion.cuerpo?.let { cuerpo ->
                conexion.doOutput = true
                val bytes = cuerpo.toByteArray(StandardCharsets.UTF_8)
                conexion.setFixedLengthStreamingMode(bytes.size)
                conexion.outputStream.use { it.write(bytes) }
            }
            val codigo = conexion.responseCode
            val flujo = if (codigo in 200..299) conexion.inputStream else conexion.errorStream
            RespuestaHttp(codigo, flujo?.use(::leerLimitado).orEmpty())
        } finally {
            conexion.disconnect()
        }
    }

    private fun leerLimitado(entrada: InputStream): String {
        val salida = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val cantidad = entrada.read(buffer)
            if (cantidad == -1) break
            if (salida.size() + cantidad > 2 * 1024 * 1024) throw IOException("Respuesta demasiado grande")
            salida.write(buffer, 0, cantidad)
        }
        return salida.toString(StandardCharsets.UTF_8.name())
    }
}

/** El token se mantiene en memoria y jamás forma parte de los registros de mutaciones. */
class SesionSupabaseDonna(val usuarioId: UUID, internal val accessToken: String) {
    init {
        require(accessToken.isNotBlank() && accessToken.none { it == '\r' || it == '\n' })
    }
}

class FalloServidorDonna(val codigoHttp: Int, val codigoNegocio: String?, val codigoSql: String? = null) :
    IOException("Error remoto HTTP $codigoHttp" + (codigoNegocio?.let { ": $it" } ?: ""))

enum class TipoOperacionDonna(val codigo: String) {
    CLIENTE_CREAR("cliente_crear"),
    CLIENTE_ACTUALIZAR("cliente_actualizar"),
    CLIENTE_ARCHIVAR("cliente_archivar"),
    PEDIDO_CREAR("pedido_crear"),
    PEDIDO_EDITAR("pedido_editar"),
    PEDIDO_ESTADO("pedido_estado"),
    PEDIDO_ASIGNAR("pedido_asignar"),
    PEDIDO_ARCHIVAR("pedido_archivar"),
    AVISO_LEER("aviso_leer")
}

/** Una misma intención siempre conserva UUID y JSON exactos hasta conocer su resultado. */
class ComandoRemotoDonna internal constructor(
    val usuarioId: UUID,
    val clave: UUID,
    val tipo: TipoOperacionDonna,
    internal val datosJson: String
) {
    init {
        require(datosJson.length <= 65_536 && datosJson.startsWith("{") && datosJson.endsWith("}"))
    }

    internal fun cuerpoRpc(): String =
        """{"p_clave":"$clave","p_operacion":"${tipo.codigo}","p_datos":$datosJson}"""
}

enum class ConsultaDonna(val tabla: String, internal val columnas: String, internal val orden: String?, internal val condicion: String? = null) {
    PERFIL("perfiles", "id,rol,activo", null),
    CLIENTES("clientes", "id,usuario_id,nombre,telefono,correo,direccion,preferencias_compra,eliminado_en,revision", "nombre.asc,id.asc", "eliminado_en=is.null"),
    PEDIDOS("pedidos", "id,numero,cliente_id,repartidor_id,estado,zona,direccion_entrega,notas,subtotal,descuento_volumen,descuento_promocion,total,creado_en,actualizado_en,entrega_estimada_en,preparacion_estimada_en,eliminado_en,revision", "creado_en.desc,id.asc", "eliminado_en=is.null"),
    ITEMS("pedido_items", "id,pedido_id,variante_id,producto_nombre,categoria,tamano,cantidad,precio_unitario,ingredientes", "id.asc"),
    EVENTOS("pedido_eventos", "id,pedido_id,tipo,estado_anterior,estado_nuevo,ocurrido_en", "ocurrido_en.desc,id.asc"),
    AVISOS("notificaciones", "id,pedido_id,tipo,titulo,mensaje,creado_en,leido_en", "creado_en.desc,id.asc"),
    AVISOS_NO_LEIDOS("notificaciones", "id,pedido_id,tipo,titulo,mensaje,creado_en,leido_en", "creado_en.desc,id.asc", "leido_en=is.null"),
    PRODUCTOS("productos", "id,nombre,categoria,activo", "nombre.asc,id.asc", "activo=eq.true"),
    VARIANTES("variantes_producto", "id,producto_id,tamano,precio,activo", "id.asc", "activo=eq.true"),
    REPARTIDORES("repartidores", "id,nombre,zona,activo", "nombre.asc,id.asc", "activo=eq.true"),
    INGREDIENTES("ingredientes", "id,nombre", "nombre.asc,id.asc")
}

class DiagnosticoBackendDonna(val saludHttp: Int, val accesoAnonimoHttp: Int) {
    val proteccionConfirmada: Boolean get() = saludHttp in 200..299 && (accesoAnonimoHttp == 401 || accesoAnonimoHttp == 403)
}

/**
 * Adaptador REST sobre HTTPS nativo. Sin contraseñas ni service_role en el APK.
 * No realiza reintentos automáticos: el repositorio conserva el comando y su misma clave.
 */
class ClienteSupabaseDonna internal constructor(private val transporte: TransporteHttp) {
    constructor() : this(TransporteHttpsDonna())

    private fun peticion(metodo: String, ruta: String, sesion: SesionSupabaseDonna?, cuerpo: String? = null): PeticionHttp {
        val cabeceras = linkedMapOf("apikey" to ConfiguracionDonnaRemota.CLAVE_PUBLICABLE, "Accept" to "application/json")
        sesion?.let { cabeceras["Authorization"] = "Bearer ${it.accessToken}" }
        if (cuerpo != null) cabeceras["Content-Type"] = "application/json; charset=utf-8"
        return PeticionHttp(metodo, ConfiguracionDonnaRemota.URL + ruta, cabeceras, cuerpo)
    }

    private suspend fun solicitar(peticion: PeticionHttp): String {
        val respuesta = transporte.ejecutar(peticion)
        if (respuesta.codigo !in 200..299) {
            // Nunca se incluye el cuerpo completo del error: podría contener información privada.
            val negocio = if (respuesta.cuerpo.isBlank()) null else runCatching {
                JSONObject(respuesta.cuerpo).optString("message")
                    .takeIf { it.matches(Regex("[A-Z][A-Z0-9_]{2,80}")) }
            }.getOrNull()
            val sql = runCatching { JSONObject(respuesta.cuerpo).optString("code")
                .takeIf { it.matches(Regex("[0-9A-Z]{5}")) } }.getOrNull()
            throw FalloServidorDonna(respuesta.codigo, negocio, sql)
        }
        return respuesta.cuerpo
    }

    suspend fun consultar(sesion: SesionSupabaseDonna, consulta: ConsultaDonna, id: UUID? = null,
                          limite: Int = 100, desplazamiento: Int = 0): String {
        require(limite in 1..100 && desplazamiento >= 0)
        val parametros = mutableListOf("select=" + codificar(consulta.columnas), "limit=$limite", "offset=$desplazamiento")
        consulta.orden?.let { parametros += "order=" + codificar(it) }
        consulta.condicion?.let { parametros += it }
        id?.let { parametros += (if (consulta == ConsultaDonna.ITEMS || consulta == ConsultaDonna.EVENTOS) "pedido_id" else "id") + "=eq.$it" }
        return solicitar(peticion("GET", "/rest/v1/${consulta.tabla}?${parametros.joinToString("&")}", sesion))
    }

    internal suspend fun enviar(sesion: SesionSupabaseDonna, comando: ComandoRemotoDonna): String {
        require(sesion.usuarioId == comando.usuarioId) { "La operación pertenece a otra cuenta" }
        return solicitar(peticion("POST", "/rest/v1/rpc/donna_operar", sesion, comando.cuerpoRpc()))
    }

    /** Prueba de conectividad no destructiva: salud del gateway y rechazo del acceso anónimo. */
    suspend fun diagnosticar(): DiagnosticoBackendDonna {
        val salud = transporte.ejecutar(peticion("GET", "/auth/v1/health", null))
        val anonimo = transporte.ejecutar(peticion("GET", "/rest/v1/pedidos?select=id&limit=1", null))
        return DiagnosticoBackendDonna(salud.codigo, anonimo.codigo)
    }

    private fun codificar(valor: String): String = URLEncoder.encode(valor, StandardCharsets.UTF_8.name())
}
