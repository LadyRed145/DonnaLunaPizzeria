package persistencia

import modelo.CategoriaProducto
import modelo.Cliente
import modelo.EstadoPedido
import modelo.Pedido
import modelo.Producto
import modelo.PromocionPedido
import modelo.Repartidor
import org.json.JSONArray
import org.json.JSONObject
import repositorios.PedidoRepository
import repositorios.ProductoRepository
import servicios.CatalogoDonna
import servicios.CatalogoPizzas
import servicios.InventarioService
import servicios.JornadaService
import servicios.RegistroClientesService
import servicios.RepartidorService
import servicios.SesionPizzeria
import utils.Constantes
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

/** Formato privado versionado. Conserva precios y promociones históricos, no solo sus nombres. */
internal object CodificadorJornada {
    const val VERSION = 1

    fun codificar(clientes: List<Cliente>, pedidos: List<Pedido>, registro: PedidoRepository,
                  inventario: ProductoRepository, repartidores: List<Repartidor>): String = JSONObject().apply {
        put("clientes", arreglo(clientes, ::clienteJson))
        put("pedidos", arreglo(pedidos) { pedidoJson(it, registro.zonaDePedido(it.id)) })
        put("catalogo", arreglo(inventario.menu, ::productoJson))
        put("stockInicial", inventario.stockInicial)
        put("existencias", JSONObject(inventario.consultarExistencias()))
        put("repartidores", arreglo(repartidores) { r -> JSONObject().apply {
            put("nombre", r.nombre); put("contacto", r.contacto); put("zona", r.zona)
            put("disponible", r.disponible)
        } })
    }.toString()

    fun restaurar(version: Int, contenido: String, ampliarCatalogo: Boolean = false): SesionPizzeria {
        require(version == VERSION) { "Versión de jornada no compatible" }
        val datos = JSONObject(contenido)
        val clientes = RegistroClientesService()
        datos.getJSONArray("clientes").objetos().forEach {
            require(clientes.registrar(cliente(it))) { "Cliente duplicado" }
        }
        val catalogo = datos.getJSONArray("catalogo").objetos().map(::producto)
        require(catalogo.isNotEmpty() && catalogo.distinct().size == catalogo.size)
        val inicial = datos.getInt("stockInicial")
        val stock = datos.getJSONObject("existencias")
        val existencias = stock.keys().asSequence().associateWith(stock::getLong)
        val anterior = InventarioService(inicial, catalogo)
        anterior.restaurarExistencias(existencias)
        val inventario = if (ampliarCatalogo) {
            // Solo se admite la migración conocida de las cinco pizzas originales.
            require(catalogo == CatalogoPizzas.menu && catalogo.zip(CatalogoPizzas.menu).all { (a, b) ->
                a.nombre == b.nombre && a.precio.compareTo(b.precio) == 0 && a.ingredientes == b.ingredientes
            }) { "Catálogo anterior no reconocido; no se modificó la jornada" }
            InventarioService(inicial, catalogo + CatalogoDonna.menu.filterNot { it in catalogo }).also {
                it.restaurarExistencias(it.consultarExistencias() + existencias)
            }
        } else anterior
        val filasRepartidor = datos.getJSONArray("repartidores").objetos()
        val repartidores = RepartidorService(filasRepartidor.map {
            Repartidor(it.getString("nombre"), it.getString("contacto"), it.getString("zona"))
        })
        val porNombre = repartidores.disponibles.associateBy { it.nombre }
        val filas = datos.getJSONArray("pedidos").objetos().map { fila ->
            val cantidades = linkedMapOf<Producto, Int>()
            fila.getJSONArray("cantidades").objetos().forEach {
                require(cantidades.put(producto(it.getJSONObject("producto")), it.getInt("cantidad")) == null)
            }
            val promo = fila.optJSONObject("promocion")?.let {
                PromocionPedido(LocalDate.parse(it.getString("fecha")), it.getInt("porcentaje"),
                    it.getJSONArray("elegibles").objetos().map(::producto).toSet())
            }
            val pedido = Pedido(fila.getInt("id"), cliente(fila.getJSONObject("cliente")), cantidades,
                notas = fila.textoOpcional("notas"), promocion = promo,
                identificadorPersistente = UUID.fromString(fila.getString("uuid")))
            require(clientes.registros().contains(pedido.cliente)) { "Cliente de pedido no registrado" }
            FilaPedido(pedido, EstadoPedido.valueOf(fila.getString("estado")),
                fila.textoOpcional("zona"), fila.textoOpcional("repartidor"))
        }.sortedBy { it.pedido.id }
        require(filas.map { it.pedido.id } == filas.indices.map { Constantes.ID_INICIAL_PEDIDOS + it }) {
            "Secuencia de pedidos inválida"
        }
        require(filas.map { it.pedido.identificadorPersistente }.distinct().size == filas.size) {
            "Identificador persistente duplicado"
        }
        // Los pedidos terminales liberaron su repartidor históricamente. Restaurarlos primero
        // evita interferir con las reservas vigentes aunque compartan el mismo repartidor.
        val orden = filas.sortedBy { if (it.estado == EstadoPedido.ENTREGADO ||
            it.estado == EstadoPedido.RECHAZADO) 0 else 1 }
        orden.forEach { fila ->
            val p = fila.pedido
            fila.repartidor?.let { p.asignarRepartidor(requireNotNull(porNombre[it])) }
            when (fila.estado) {
                EstadoPedido.EN_PREPARACION -> Unit
                EstadoPedido.RECHAZADO -> p.cambiarEstado(EstadoPedido.RECHAZADO)
                EstadoPedido.LISTO -> p.cambiarEstado(EstadoPedido.LISTO)
                EstadoPedido.EN_CAMINO, EstadoPedido.ENTREGADO -> {
                    p.cambiarEstado(EstadoPedido.LISTO)
                    requireNotNull(p.repartidor).entregarPedido(p)
                    if (fila.estado == EstadoPedido.ENTREGADO) p.cambiarEstado(EstadoPedido.ENTREGADO)
                }
            }
        }
        filasRepartidor.forEach {
            require(porNombre.getValue(it.getString("nombre")).disponible == it.getBoolean("disponible")) {
                "Reserva de repartidor inconsistente"
            }
        }
        val jornada = JornadaService()
        filas.forEach { jornada.registrar(it.pedido, it.zona) }
        return SesionPizzeria(clientes, inventario, jornada, repartidores)
    }

    private data class FilaPedido(val pedido: Pedido, val estado: EstadoPedido,
                                  val zona: String?, val repartidor: String?)

    private fun clienteJson(c: Cliente) = JSONObject().apply {
        put("nombre", c.nombre); put("direccion", c.direccion); put("telefono", c.telefono)
        put("correo", c.correo ?: JSONObject.NULL)
    }
    private fun cliente(o: JSONObject) = Cliente(o.getString("nombre"), o.getString("direccion"),
        o.getString("telefono"), o.textoOpcional("correo"))
    private fun productoJson(p: Producto) = JSONObject().apply {
        put("nombre", p.nombre); put("precio", p.precio.toPlainString())
        put("categoria", p.categoria.name); put("ingredientes", JSONObject(p.ingredientes))
    }
    private fun producto(o: JSONObject): Producto {
        val ingredientes = o.getJSONObject("ingredientes")
        return Producto(o.getString("nombre"), BigDecimal(o.getString("precio")),
            ingredientes.keys().asSequence().associateWith(ingredientes::getInt),
            CategoriaProducto.valueOf(o.getString("categoria")))
    }
    private fun pedidoJson(p: Pedido, zona: String?) = JSONObject().apply {
        put("id", p.id); put("uuid", p.identificadorPersistente.toString())
        put("cliente", clienteJson(p.cliente)); put("estado", p.estado.name)
        put("notas", p.notas ?: JSONObject.NULL); put("zona", zona ?: JSONObject.NULL)
        put("repartidor", p.repartidor?.nombre ?: JSONObject.NULL)
        put("cantidades", arreglo(p.cantidadesPorProducto.entries.toList()) { (prod, cantidad) ->
            JSONObject().put("producto", productoJson(prod)).put("cantidad", cantidad)
        })
        put("promocion", p.promocion?.let { promo -> JSONObject().apply {
            put("fecha", promo.fecha.toString()); put("porcentaje", promo.porcentaje)
            put("elegibles", arreglo(promo.productosElegibles.toList(), ::productoJson))
        } } ?: JSONObject.NULL)
    }
    private fun JSONObject.textoOpcional(clave: String): String? =
        if (get(clave) == JSONObject.NULL) null else getString(clave)
    private fun JSONArray.objetos(): List<JSONObject> = (0 until length()).map(::getJSONObject)
    private fun <T> arreglo(datos: List<T>, transformar: (T) -> JSONObject): JSONArray =
        JSONArray().apply { datos.forEach { put(transformar(it)) } }
}
