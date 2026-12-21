package remoto

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow

/** RLS del servidor es la autoridad; el rol local sólo controla qué acciones mostrar. */
class PortalDonna(private val auth: AutenticacionDonna, private val repo: RepositorioDonnaRemoto) {
    private fun JSONObject.txt(k: String) = if (isNull(k)) "" else optString(k)
    private fun JSONObject.uuid(k: String) = UUID.fromString(getString(k))
    private suspend fun filas(s: SesionSupabaseDonna, consulta: ConsultaDonna, id: UUID? = null): List<JSONObject> =
        withContext(Dispatchers.Default) {
            // La consulta aplica filtros de servidor y una clave de orden estable.
            // La deduplicación protege las claves LazyColumn si cambia una página durante la lectura.
            val resultado = linkedMapOf<String,JSONObject>()
            var offset = 0
            while (true) {
                val pagina = JSONArray(repo.consultar(s, consulta, id, 100, offset))
                for (i in 0 until pagina.length()) {
                    val fila=pagina.getJSONObject(i)
                    resultado[fila.getString("id")]=fila
                }
                if (pagina.length() < 100) break
                offset += pagina.length()
                check(offset < 10_000) { "Demasiados resultados; consulta acotada necesaria" }
            }
            resultado.values.toList()
        }

    suspend fun cargar(perfil: PerfilDonna): DatosPortal = coroutineScope {
        val s = auth.sesion(perfil)
        // Son lecturas independientes: no bloquear unas por otras ni el hilo de UI.
        val clientes = async(Dispatchers.Default) {
            if(perfil.rol != RolDonna.REPARTIDOR) filas(s,ConsultaDonna.CLIENTES)
                .filter { it.isNull("eliminado_en") }.map { ClientePortal(it.uuid("id"),it.getLong("revision"),
                    it.txt("nombre"),it.txt("telefono"),it.txt("correo"),it.txt("direccion"),it.txt("preferencias_compra")) }
            else emptyList()
        }
        val pedidos = async(Dispatchers.Default) { pedidosSesion(s) }
        val catalogo = async(Dispatchers.Default) {
            if(perfil.rol.personal) {
                val productos = async { filas(s,ConsultaDonna.PRODUCTOS).filter { it.getBoolean("activo") }.associateBy { it.uuid("id") } }
                val variantes = filas(s,ConsultaDonna.VARIANTES)
                val nombres = productos.await()
                variantes.filter { it.getBoolean("activo") && nombres.containsKey(it.uuid("producto_id")) }.map {
                    VariantePortal(it.uuid("id"), listOf(nombres.getValue(it.uuid("producto_id")).txt("nombre"),
                        it.txt("tamano")).joinToString(" · "), it.txt("precio"),
                        nombres.getValue(it.uuid("producto_id")).txt("categoria"))
                }.sortedBy { it.nombre }
            } else emptyList()
        }
        val repartidores=async(Dispatchers.Default) {
            if(perfil.rol.personal) filas(s,ConsultaDonna.REPARTIDORES).filter { it.getBoolean("activo") }
                .map { RepartidorPortal(it.uuid("id"),it.txt("nombre"),it.txt("zona")) } else emptyList()
        }
        val avisos=async(Dispatchers.Default) { avisosSesion(s) }
        val pendientes=repo.pendientes(s).map { it.clave }
        DatosPortal(clientes.await(),pedidos.await(),catalogo.await(),repartidores.await(),avisos.await(),pendientes)
    }
    private suspend fun pedidosSesion(s: SesionSupabaseDonna) = withContext(Dispatchers.Default) {
        filas(s,ConsultaDonna.PEDIDOS).filter { it.isNull("eliminado_en") }.map {
            PedidoPortal(it.uuid("id"),it.getLong("revision"),it.getLong("numero"),it.uuid("cliente_id"),
                it.txt("estado"),it.txt("zona"),it.txt("direccion_entrega"),it.txt("notas"),it.txt("total"),
                it.txt("repartidor_id").takeIf(String::isNotBlank)?.let(UUID::fromString),it.txt("entrega_estimada_en"),it.txt("preparacion_estimada_en"))
        }
    }
    suspend fun pedidos(perfil: PerfilDonna): List<PedidoPortal> = pedidosSesion(auth.sesion(perfil))
    private suspend fun avisosSesion(s: SesionSupabaseDonna, soloNuevos: Boolean = false) = withContext(Dispatchers.Default) {
        filas(s,if(soloNuevos) ConsultaDonna.AVISOS_NO_LEIDOS else ConsultaDonna.AVISOS).map {
            AvisoPortal(it.uuid("id"),it.txt("titulo"),it.txt("mensaje"),it.txt("creado_en"),!it.isNull("leido_en"))
        }
    }
    suspend fun avisos(perfil: PerfilDonna): List<AvisoPortal> = avisosSesion(auth.sesion(perfil))
    suspend fun avisosNoLeidos(perfil: PerfilDonna): List<AvisoPortal> = avisosSesion(auth.sesion(perfil),true)
    fun observar(perfil: PerfilDonna, vista: String): Flow<SenalRealtimeDonna> =
        RealtimeDonna.observar(PoliticaSeguimientoDonna.tablas(vista)) { auth.sesion(perfil) }

    suspend fun detalle(perfil: PerfilDonna, id: UUID): DetallePortal = coroutineScope {
        val s = auth.sesion(perfil)
        val nombres = async(Dispatchers.Default) {
            if(perfil.rol.personal) filas(s,ConsultaDonna.INGREDIENTES).associate { it.txt("id") to it.txt("nombre") }
            else emptyMap()
        }
        val items = async(Dispatchers.Default) { filas(s,ConsultaDonna.ITEMS,id) }
        val eventos = async(Dispatchers.Default) { filas(s,ConsultaDonna.EVENTOS,id)
            .map { EventoPortal(it.txt("tipo"),it.txt("estado_nuevo"),it.txt("ocurrido_en")) } }
        val lineas=withContext(Dispatchers.Default) {
            val mapa=nombres.await()
            items.await().map { item ->
                val receta=item.optJSONObject("ingredientes")
                val ingredientes=receta?.keys()?.asSequence()?.mapNotNull { clave ->
                    mapa[clave]?.let { nombre -> nombre+" ("+(receta?.optInt(clave) ?: 0)+")" }
                }?.sorted()?.toList().orEmpty()
                LineaPortal(item.uuid("variante_id"),item.txt("producto_nombre")+" · "+item.txt("tamano"),
                    item.getInt("cantidad"),item.txt("precio_unitario"),ingredientes)
            }
        }
        DetallePortal(lineas,eventos.await())
    }
    private suspend fun operar(perfil: PerfilDonna, tipo: TipoOperacionDonna, datos: JSONObject): String {
        val s = auth.sesion(perfil)
        check(repo.pendientes(s).isEmpty()) { "Hay una operación pendiente. Reinténtala antes de enviar otra." }
        val comando = repo.preparar(s,tipo,datos)
        return repo.ejecutar(s,comando.clave)
    }
    suspend fun reintentar(perfil: PerfilDonna, clave: UUID): String = repo.ejecutar(auth.sesion(perfil),clave)
    suspend fun guardarCliente(perfil: PerfilDonna,c: BorradorCliente,anterior: ClientePortal?): String {
        require((perfil.rol.personal || perfil.rol == RolDonna.CLIENTE) && ValidacionPortal.cliente(c))
        val datos = JSONObject().put("nombre",c.nombre.trim()).put("telefono",c.telefono.trim())
            .put("correo",c.correo.trim()).put("direccion",c.direccion.trim()).put("preferencias_compra",c.preferencias.trim())
        return if (anterior == null) operar(perfil,TipoOperacionDonna.CLIENTE_CREAR,datos.put("propio",!perfil.rol.personal))
            else operar(perfil,TipoOperacionDonna.CLIENTE_ACTUALIZAR,datos.put("id",anterior.id.toString()).put("revision",anterior.revision))
    }
    suspend fun archivarCliente(perfil: PerfilDonna,c: ClientePortal): String {
        require(perfil.rol.personal)
        return operar(perfil,TipoOperacionDonna.CLIENTE_ARCHIVAR,revision(c.id,c.revision))
    }
    suspend fun guardarPedido(perfil: PerfilDonna,p: BorradorPedido,anterior: PedidoPortal?): String {
        require(perfil.rol.personal && ValidacionPortal.pedido(p))
        val lineas = JSONArray()
        p.lineas.toSortedMap(compareBy { it.toString() }).forEach { (id,cantidad) ->
            lineas.put(JSONObject().put("variante_id",id.toString()).put("cantidad",cantidad))
        }
        val datos = JSONObject().put("zona",p.zona).put("direccion_entrega",p.direccion.trim()).put("notas",p.notas.trim())
            .put("lineas",lineas).put("entrega_estimada_en",if (p.entrega.isBlank()) JSONObject.NULL else p.entrega)
            .put("preparacion_estimada_en",if (p.preparacion.isBlank()) JSONObject.NULL else p.preparacion)
        return if (anterior == null) operar(perfil,TipoOperacionDonna.PEDIDO_CREAR,datos.put("cliente_id",p.cliente.toString()))
        else operar(perfil,TipoOperacionDonna.PEDIDO_EDITAR,datos.put("id",anterior.id.toString()).put("revision",anterior.revision))
    }
    suspend fun estado(perfil: PerfilDonna,p: PedidoPortal,nuevo: String): String {
        require(nuevo in ValidacionPortal.estados(perfil.rol,p.estado))
        return operar(perfil,TipoOperacionDonna.PEDIDO_ESTADO,revision(p.id,p.revision).put("estado",nuevo))
    }
    suspend fun asignar(perfil: PerfilDonna,p: PedidoPortal,repartidor: UUID?): String {
        require(perfil.rol.personal && p.estado in listOf("EN_PREPARACION","LISTO"))
        return operar(perfil,TipoOperacionDonna.PEDIDO_ASIGNAR,revision(p.id,p.revision).put("repartidor_id",repartidor?.toString() ?: JSONObject.NULL))
    }
    suspend fun archivarPedido(perfil: PerfilDonna,p: PedidoPortal): String {
        require(perfil.rol.personal && p.estado !in listOf("LISTO","EN_CAMINO"))
        return operar(perfil,TipoOperacionDonna.PEDIDO_ARCHIVAR,revision(p.id,p.revision))
    }
    suspend fun leerAviso(perfil: PerfilDonna,a: AvisoPortal): String =
        operar(perfil,TipoOperacionDonna.AVISO_LEER,JSONObject().put("id",a.id.toString()))
    private fun revision(id: UUID,rev: Long) = JSONObject().put("id",id.toString()).put("revision",rev)
}
