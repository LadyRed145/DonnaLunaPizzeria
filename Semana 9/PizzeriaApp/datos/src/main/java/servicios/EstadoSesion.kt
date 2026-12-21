package servicios

import modelo.EstadoPedido
import java.math.BigDecimal

/** Proyección de lectura: no expone entidades mutables ni datos de contacto. */
data class PedidoSesion(
    val id: Int,
    val cliente: String,
    val estado: EstadoPedido,
    val zona: String?,
    val repartidor: String?,
    val total: BigDecimal,
    val identificadorPersistente: java.util.UUID
)

/** Proyección de reparto para la UI; omite el contacto personal. */
data class RepartidorSesion(val nombre: String, val zona: String, val disponible: Boolean)

/** Una fotografía coherente de la jornada, construida bajo el bloqueo de la sesión. */
data class EstadoSesion(
    val resumen: ResumenJornada,
    val pedidos: List<PedidoSesion>,
    val stockInicial: Int,
    val existencias: Map<String, Long>,
    val repartidores: List<RepartidorSesion>
)
