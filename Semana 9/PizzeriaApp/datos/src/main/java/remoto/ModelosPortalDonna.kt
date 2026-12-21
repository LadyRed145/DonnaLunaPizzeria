package remoto

import java.util.UUID

/** Modelos de presentación del portal, separados de la jornada Room histórica. */
data class ClientePortal(val id: UUID, val revision: Long, val nombre: String, val telefono: String,
    val correo: String, val direccion: String, val preferencias: String)
/** Una opción comercial: producto, tamaño y precio del catálogo remoto. */
data class VariantePortal(val id: UUID, val nombre: String, val precio: String, val categoria: String)
/** Repartidor disponible para asignación por personal autorizado. */
data class RepartidorPortal(val id: UUID, val nombre: String, val zona: String)
/** Resumen del pedido con revisión optimista y fecha estimada. */
data class PedidoPortal(val id: UUID, val revision: Long, val numero: Long, val cliente: UUID,
    val estado: String, val zona: String, val direccion: String, val notas: String, val total: String,
    val repartidor: UUID?, val entrega: String, val preparacion: String = "")
/** Detalle de producto y receta histórica almacenada con el pedido. */
data class LineaPortal(val variante: UUID, val nombre: String, val cantidad: Int, val precio: String,
    val ingredientes: List<String> = emptyList())
/** Evento de historial generado por el servidor. */
data class EventoPortal(val tipo: String, val estado: String, val fecha: String)
/** Notificación visible para la cuenta y su estado de lectura. */
data class AvisoPortal(val id: UUID, val titulo: String, val mensaje: String, val fecha: String, val leido: Boolean)
/** Agrega las líneas y el historial de un único pedido. */
data class DetallePortal(val lineas: List<LineaPortal>, val eventos: List<EventoPortal>)
/** Instantánea de entidades autorizadas y operaciones por reintentar. */
data class DatosPortal(val clientes: List<ClientePortal> = emptyList(), val pedidos: List<PedidoPortal> = emptyList(),
    val variantes: List<VariantePortal> = emptyList(), val repartidores: List<RepartidorPortal> = emptyList(),
    val avisos: List<AvisoPortal> = emptyList(), val pendientes: List<UUID> = emptyList())
/** Entrada editable de cliente antes de validar y enviar. */
data class BorradorCliente(val nombre: String, val telefono: String, val correo: String, val direccion: String, val preferencias: String)
/** Entrada de pedido; cantidades agrupadas por variante para evitar duplicados. */
data class BorradorPedido(val cliente: UUID, val zona: String, val direccion: String, val notas: String,
    val lineas: Map<UUID,Int>, val entrega: String = "", val preparacion: String = "")
