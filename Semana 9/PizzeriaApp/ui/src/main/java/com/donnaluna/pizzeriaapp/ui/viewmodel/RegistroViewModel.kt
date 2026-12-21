package com.donnaluna.pizzeriaapp.ui.viewmodel

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.donnaluna.pizzeriaapp.ui.estado.DetallePedidoUi
import com.donnaluna.pizzeriaapp.ui.estado.aDetalleUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import modelo.EstadoPedido
import modelo.Pedido
import modelo.Producto
import persistencia.JornadaOperativa
import servicios.ConfirmacionPedido
import servicios.PromocionesService
import servicios.ResultadoAvance
import servicios.SolicitudPedido
import utils.Constantes
import utils.ErroresCliente
import utils.ErroresEntrega
import utils.esCantidadTotalValida
import utils.revisarDatosCliente
import utils.revisarEntrega
import java.time.LocalDate
import java.util.UUID

/** Estado del formulario y presentación de los resultados de las operaciones de pedido. */
class RegistroViewModel internal constructor(
    private val confirmarEnModelo: (SolicitudPedido) -> ConfirmacionPedido,
    private val avanzarEnModelo: (Int) -> ResultadoAvance,
    private val fechaActual: () -> LocalDate = { PromocionesService.fechaActual() },
    private val operativa: JornadaOperativa? = null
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
    private var ultimoPedido: Pedido? = operativa?.sesion?.ultimoPedido()
    internal var pedidoVisible by mutableStateOf<DetallePedidoUi?>(ultimoPedido?.aDetalleUi())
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


    internal val erroresEntrega: ErroresEntrega by derivedStateOf(structuralEqualityPolicy()) {
        revisarEntrega(zona, notas)
    }

    internal fun validarPasoEntrega(): Boolean {
        val error = erroresEntrega.primerError() ?: return true
        publicarAviso(error)
        return false
    }

    private fun validarSolicitud(cantidades: Map<Producto, Int>): Boolean {
        if (!validarPasoCliente() || !validarPasoEntrega()) return false
        if (!esCantidadTotalValida(cantidades.values)) {
            publicarAviso(Constantes.MENSAJE_CANTIDAD_TOTAL)
            return false
        }
        return true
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

    /** Evita doble envío mientras Room confirma el cambio. */
    internal var guardando by mutableStateOf(false)
        private set

    private fun solicitud(cantidades: Map<Producto, Int>) = SolicitudPedido(
        nombre, direccion, telefono, correo, cantidades.toMap(), notas, zona, actualizarPromocion()
    )

    // Conservar la clave si una operación falla: el mismo borrador no debe convertirse
    // accidentalmente en una compra nueva. La fecha se revalida en cada intento.
    private var confirmacionPendiente: SolicitudPedido? = null

    private fun prepararConfirmacion(cantidades: Map<Producto, Int>): SolicitudPedido {
        val nueva = solicitud(cantidades)
        val anterior = confirmacionPendiente
        val mismaSolicitud = anterior?.copy(fechaPromocion = null, identificadorConfirmacion = null) ==
            nueva.copy(fechaPromocion = null)
        return nueva.copy(identificadorConfirmacion =
            if (mismaSolicitud) requireNotNull(anterior?.identificadorConfirmacion) else UUID.randomUUID())
            .also { confirmacionPendiente = it }
    }

    private fun aplicarConfirmacion(resultado: ConfirmacionPedido) {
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
    }

    private fun aplicarAvance(resultado: ResultadoAvance, pedido: Pedido) {
        when (resultado) {
            ResultadoAvance.SIN_REPARTIDOR -> {
                publicarAviso("No hay repartidores disponibles. El pedido sigue listo.")
                return
            }
            ResultadoAvance.TERMINAL -> return
            ResultadoAvance.ACTUALIZADO -> Unit
        }
        ultimoPedido = pedido
        pedidoVisible = pedido.aDetalleUi()
        publicarAviso("Pedido #${pedido.id}: ${pedido.estado.descripcion}")
        revision++
    }

    // Camino en memoria para el dominio aislado y sus pruebas JVM.
    internal fun confirmarPedido(cantidades: Map<Producto, Int>): Boolean {
        if (guardando || !validarSolicitud(cantidades)) return false
        return confirmarEntrada(solicitud(cantidades))
    }

    private fun confirmarEntrada(entrada: SolicitudPedido): Boolean {
        return try {
            aplicarConfirmacion(confirmarEnModelo(entrada))
            true
        } catch (error: IllegalArgumentException) {
            publicarAviso(error.message ?: "El pedido no es válido."); false
        } catch (error: IllegalStateException) {
            publicarAviso(error.message ?: "No se pudo completar el pedido."); false
        }
    }

    internal fun avanzarEstado() {
        val pedido = ultimoPedido ?: return
        try { aplicarAvance(avanzarEnModelo(pedido.id), pedido) }
        catch (error: IllegalArgumentException) { publicarAviso(error.message ?: "Transición inválida.") }
        catch (error: IllegalStateException) { publicarAviso(error.message ?: "No se pudo actualizar el pedido.") }
    }

    internal fun solicitarConfirmacion(cantidades: Map<Producto, Int>, alConfirmar: () -> Unit) {
        if (guardando || !validarSolicitud(cantidades)) return
        val persistente = operativa
        val entrada = prepararConfirmacion(cantidades)
        if (persistente == null) {
            guardando = true
            try {
                if (confirmarEntrada(entrada)) {
                    alConfirmar()
                    confirmacionPendiente = null
                }
            } finally { guardando = false }
            return
        }
        ejecutarGuardado {
            aplicarConfirmacion(persistente.confirmar(entrada))
            alConfirmar()
            confirmacionPendiente = null
        }
    }

    internal fun solicitarAvance(alActualizar: () -> Unit) {
        if (guardando) return
        val persistente = operativa
        if (persistente == null) {
            val anterior = revision
            avanzarEstado()
            if (revision != anterior) alActualizar()
            return
        }
        val id = ultimoPedido?.id ?: return
        ejecutarGuardado {
            val cambio = persistente.avanzar(id)
            aplicarAvance(cambio.resultado, requireNotNull(cambio.pedido))
            if (cambio.resultado == ResultadoAvance.ACTUALIZADO) alActualizar()
        }
    }

    internal fun sincronizarPedidoPersistido() {
        val sesion = operativa?.sesion ?: return
        val actual = ultimoPedido?.id?.let(sesion::buscarPedido) ?: sesion.ultimoPedido()
        ultimoPedido = actual
        pedidoVisible = actual?.aDetalleUi()
    }

    private fun ejecutarGuardado(accion: suspend () -> Unit) {
        guardando = true
        viewModelScope.launch {
            try { accion() }
            catch (cancelada: CancellationException) { throw cancelada }
            catch (error: IllegalArgumentException) { publicarAviso(error.message ?: "Datos inválidos.") }
            catch (_: Exception) { publicarAviso("No se pudo guardar el cambio. Revisa la jornada antes de reintentar.") }
            finally { guardando = false }
        }
    }
}
