package com.donnaluna.pizzeriaapp.ui.viewmodel

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.compose.runtime.mutableIntStateOf
import modelo.EstadoPedido
import modelo.Pedido
import com.donnaluna.pizzeriaapp.ui.estado.DetallePedidoUi
import com.donnaluna.pizzeriaapp.ui.estado.aDetalleUi
import modelo.Producto
import servicios.ConfirmacionPedido
import servicios.ResultadoAvance
import servicios.SolicitudPedido
import utils.ErroresCliente
import java.time.LocalDate
import servicios.PromocionesService
import utils.revisarDatosCliente

/** Estado del formulario y presentación de los resultados de las operaciones de pedido. */
class RegistroViewModel internal constructor(
    private val confirmarEnModelo: (SolicitudPedido) -> ConfirmacionPedido,
    private val avanzarEnModelo: (Int) -> ResultadoAvance,
    private val fechaActual: () -> LocalDate = { PromocionesService.fechaActual() }
) : ViewModel() {
    var nombre by mutableStateOf("")
        private set
    var direccion by mutableStateOf("")
        private set
    var telefono by mutableStateOf("")
        private set
    var correo by mutableStateOf("")
        private set
    private var telefonoOmitido by mutableStateOf(false)
    private var correoOmitido by mutableStateOf(false)

    internal fun editarTelefonoCliente(valor: String) {
        telefonoOmitido = false
        telefono = valor
    }

    internal fun editarCorreoCliente(valor: String) {
        correoOmitido = false
        correo = valor
    }

    internal fun aceptarTelefonoCliente() {
        telefonoOmitido = telefono.isBlank()
    }

    internal fun aceptarCorreoCliente() {
        correoOmitido = correo.isBlank()
    }

    // Opcionales vacíos cuentan solo cuando el usuario confirma que los omite.
    internal fun camposClienteRevisados(errores: ErroresCliente = erroresCliente): Int =
        (if (errores.nombre == null) 1 else 0) +
        (if (errores.direccion == null) 1 else 0) +
        (if (errores.telefono == null && (telefono.isNotBlank() || telefonoOmitido)) 1 else 0) +
        (if (errores.correo == null && (correo.isNotBlank() || correoOmitido)) 1 else 0)
    var notas by mutableStateOf("")
        private set
    var zona by mutableStateOf("Centro")
        private set
    var fechaPromocion by mutableStateOf(fechaActual())
        private set
    internal val porcentajePromocion: Int?
        get() = PromocionesService.porcentajePara(fechaPromocion)
    internal val pizzasPromocion: String by lazy {
        PromocionesService.detectarProductosAnotados().map { it.nombre }.sorted().joinToString(", ")
    }

    /** Actualiza la vista y devuelve la misma fecha que se enviará al modelo. */
    internal fun actualizarPromocion(): LocalDate = fechaActual().also { fechaPromocion = it }
    var aviso by mutableStateOf("Bienvenida a Donna Luna. Completa tus datos para comenzar.")
        private set
    private var ultimoPedido: Pedido? = null
    internal var pedidoVisible by mutableStateOf<DetallePedidoUi?>(null)
        private set
    // La animación depende de un estado explícito, nunca del texto mostrado.
    internal var confirmacionPedidoVisible by mutableStateOf(false)
        private set
    var revision by mutableIntStateOf(0)
        private set
    var mostrarErroresCliente by mutableStateOf(false)
        private set

    // Reutiliza el resultado hasta que cambie un campo; las lecturas siguen siendo reactivas.
    internal val erroresCliente: ErroresCliente by derivedStateOf(structuralEqualityPolicy()) {
        revisarDatosCliente(nombre, direccion, telefono, correo)
    }


    fun editarNombre(valor: String) { nombre = valor }
    fun editarDireccion(valor: String) { direccion = valor }
    fun editarNotas(valor: String) { notas = valor }
    fun seleccionarZona(valor: String) { zona = valor }
    internal fun publicarAviso(valor: String) {
        aviso = valor
        confirmacionPedidoVisible = false
    }

    fun validarPasoCliente(): Boolean {
        mostrarErroresCliente = true
        val error = erroresCliente.primerError()
        if (error != null) {
            publicarAviso(error)
            return false
        }
        aceptarTelefonoCliente()
        aceptarCorreoCliente()
        return true
    }

    /** Delega la confirmación al modelo y publica su resultado para la vista. */
    internal fun confirmarPedido(cantidades: Map<Producto, Int>): Boolean {

        // Volver a leer el reloj evita aplicar una promoción vencida al cruzar medianoche.
        val fecha = actualizarPromocion()

        try {
            val resultado = confirmarEnModelo(SolicitudPedido(
                nombre, direccion, telefono, correo, cantidades, notas, zona, fecha
            ))
            val pedido = resultado.pedido
            val mensaje = if (pedido.estado == EstadoPedido.RECHAZADO) {
                "Pedido #${pedido.id} rechazado: faltan " +
                    resultado.faltantes.entries.joinToString { "${it.key} (${it.value})" }
            } else {
                "Pedido #${pedido.id} confirmado. " +
                    (if (pedido.repartidor == null) "Esperando repartidor."
                    else "Repartidor: ${pedido.repartidor?.nombre}.")
            }
            ultimoPedido = pedido
            pedidoVisible = pedido.aDetalleUi()
            publicarAviso(mensaje)
            confirmacionPedidoVisible = pedido.estado != EstadoPedido.RECHAZADO
            mostrarErroresCliente = false
            revision++
            return true
        } catch (error: IllegalArgumentException) {
            publicarAviso(error.message ?: "El pedido no es válido.")
        } catch (error: IllegalStateException) {
            publicarAviso(error.message ?: "No se pudo completar el pedido.")
        }
        return false
    }

    /** Delega las transiciones y la reserva del repartidor al modelo de dominio. */
    internal fun avanzarEstado() {
        val pedido = ultimoPedido ?: return
        try {
            when (avanzarEnModelo(pedido.id)) {
                ResultadoAvance.SIN_REPARTIDOR -> {
                    publicarAviso("No hay repartidores disponibles. El pedido sigue listo.")
                    return
                }
                ResultadoAvance.TERMINAL -> return
                ResultadoAvance.ACTUALIZADO -> Unit
            }
            pedidoVisible = pedido.aDetalleUi()
            publicarAviso("Pedido #${pedido.id}: ${pedido.estado.descripcion}")
            revision++
        } catch (error: IllegalArgumentException) {
            publicarAviso(error.message ?: "Transición inválida.")
        } catch (error: IllegalStateException) {
            publicarAviso(error.message ?: "No se pudo actualizar el pedido.")
        }
    }
}
