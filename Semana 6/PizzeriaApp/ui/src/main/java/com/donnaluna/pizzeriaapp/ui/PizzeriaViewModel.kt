package com.donnaluna.pizzeriaapp.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import modelo.Cliente
import modelo.EstadoPedido
import modelo.Pedido
import modelo.Producto
import servicios.CatalogoPizzas
import servicios.InventarioService
import servicios.JornadaService
import servicios.PromocionesService
import servicios.RegistroClientesService
import servicios.RepartidorService
import utils.Constantes
import utils.ErroresCliente
import utils.esCantidadTotalValida
import utils.formatearTelefono
import utils.parsearFecha
import utils.revisarDatosCliente

/** Estado reactivo de la sesión; el modelo y la lógica permanecen en :datos y :utilidades. */
data class ResumenInicio(val totalClientes: Int, val totalPedidos: Int, val ultimoCliente: String?)

/** Estados observables de la carga real del resumen. */
internal enum class EstadoResumenDonna(val mensaje: String, val enCurso: Boolean = false) {
    PENDIENTE("Resumen pendiente de carga."),
    CARGANDO("Cargando datos de clientes y pedidos…", true),
    GENERANDO("Generando resumen del pedido…", true),
    ACTUALIZANDO("Actualizando resumen de actividad…", true),
    LISTO("Resumen actualizado."),
    ERROR("No se pudo cargar el resumen. Puedes reintentar.")
}

/** Coordina el flujo de pantallas y la sesión de negocio; las reglas viven en los módulos de dominio. */
class PizzeriaViewModel internal constructor(
    private val dispatcherResumen: CoroutineDispatcher
) : ViewModel() {
    constructor() : this(Dispatchers.Default)

    val inventario = InventarioService(Constantes.STOCK_INICIAL_INGREDIENTE)
    val registroClientes = RegistroClientesService()
    val repartidores = RepartidorService()
    val jornada = JornadaService()
    val menu: List<Producto> = CatalogoPizzas.menu
    val cantidades = mutableStateMapOf<Producto, Int>()

    var nombre by mutableStateOf("")
    var direccion by mutableStateOf("")
    var telefono by mutableStateOf("")
    var correo by mutableStateOf("")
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
    var zona by mutableStateOf("Centro")
    var usarPromocion by mutableStateOf(false)
    var fechaPromocion by mutableStateOf(Constantes.FECHA_PREDETERMINADA_PROMOCION)
    var aviso by mutableStateOf("Bienvenida a Donna Luna. Completa tus datos para comenzar.")
    var ultimoPedido by mutableStateOf<Pedido?>(null)
        private set
    var revision by mutableIntStateOf(0)
        private set
    var pagina by mutableIntStateOf(0)
    var panelVista by mutableIntStateOf(0)
    var mostrarErroresCliente by mutableStateOf(false)
    var mostrarErrorPizzas by mutableStateOf(false)
    var mostrarErrorFecha by mutableStateOf(false)

    // Validación calculada a partir del estado actual: no conserva errores obsoletos.
    internal val erroresCliente: ErroresCliente
        get() = revisarDatosCliente(nombre, direccion, telefono, correo)

    private val _resumen = MutableLiveData(ResumenInicio(0, 0, null))
    val resumen: LiveData<ResumenInicio> = _resumen

    // La lectura del resumen y el registro del pedido comparten este bloqueo breve.
    // Los demás cambios de UI y operaciones del pedido permanecen en el hilo principal.
    private val bloqueoResumen = Any()
    private var trabajoResumen: Job? = null
    internal var estadoResumen by mutableStateOf(EstadoResumenDonna.PENDIENTE)
        private set

    // Identidad de cada consulta y confirmación visual independiente de la carga real.
    internal var idCargaResumen by mutableLongStateOf(0L)
        private set
    private var idResumenPresentado by mutableLongStateOf(0L)
    internal val confirmacionResumenPendiente: Boolean
        get() = estadoResumen == EstadoResumenDonna.LISTO && idCargaResumen != idResumenPresentado

    internal fun marcarResumenPresentado(id: Long) {
        if (id == idCargaResumen && estadoResumen == EstadoResumenDonna.LISTO) {
            idResumenPresentado = id
        }
    }

    internal fun cargarResumenInicial() {
        if (estadoResumen == EstadoResumenDonna.PENDIENTE) {
            publicarResumen(EstadoResumenDonna.CARGANDO)
        }
    }

    internal fun actualizarResumen() {
        if (!estadoResumen.enCurso) publicarResumen(EstadoResumenDonna.ACTUALIZANDO)
    }

    /** Consulta real del módulo :datos; no contiene retrasos simulados. */
    private fun publicarResumen(estado: EstadoResumenDonna) {
        trabajoResumen?.cancel()
        idCargaResumen++
        estadoResumen = estado
        trabajoResumen = viewModelScope.launch {
            try {
                val nuevo = withContext(dispatcherResumen) {
                    synchronized(bloqueoResumen) {
                        ResumenInicio(
                            totalClientes = registroClientes.cantidadRegistrada(),
                            totalPedidos = jornada.cantidadRegistrada(),
                            ultimoCliente = registroClientes.ultimoClienteRegistrado()?.nombre
                        )
                    }
                }
                _resumen.value = nuevo
                estadoResumen = EstadoResumenDonna.LISTO
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (_: Exception) {
                // Conservar el último resumen válido y permitir reintentar.
                estadoResumen = EstadoResumenDonna.ERROR
            }
        }
    }

    fun totalPizzas() = cantidades.values.sum()

    /** La navegación utiliza la misma validación de cantidades que Pedido e Inventario. */
    internal fun seleccionPizzasValida(): Boolean = esCantidadTotalValida(cantidades.values)

    fun validarPasoCliente(): Boolean {
        mostrarErroresCliente = true
        val error = erroresCliente.primerError()
        if (error != null) {
            aviso = error
            return false
        }
        aceptarTelefonoCliente()
        aceptarCorreoCliente()
        return true
    }

    fun validarPasoPizzas(): Boolean {
        mostrarErrorPizzas = true
        if (!seleccionPizzasValida()) {
            aviso = Constantes.MENSAJE_CANTIDAD_TOTAL
            return false
        }
        return true
    }

    /** El Panel es de consulta; Entrega requiere cliente y selección válidos. */
    fun navegarA(destino: Int) {
        when (destino) {
            0, 3 -> pagina = destino // El panel es de consulta y no exige un pedido en curso.
            1 -> {
                if (pagina == 2 || validarPasoCliente()) pagina = 1
                else pagina = 0
            }
            2 -> {
                if (!validarPasoCliente()) { pagina = 0; return }
                if (!validarPasoPizzas()) { pagina = 1; return }
                pagina = 2
            }
        }
    }

    /** Valida, evalúa stock y registra el resultado antes de publicar el nuevo resumen. */
    fun confirmarPedido() {
        val nombreLimpio = nombre.trim()
        val direccionLimpia = direccion.trim()
        val telefonoLimpio = telefono.trim()
        val correoLimpio = correo.trim()

        if (!validarPasoCliente()) { pagina = 0; return }
        if (!validarPasoPizzas()) { pagina = 1; return }

        val promocion = if (usarPromocion) {
            val fecha = parsearFecha(fechaPromocion)
            if (fecha == null) {
                mostrarErrorFecha = true
                aviso = Constantes.MENSAJE_FECHA_INVALIDA
                return
            }
            mostrarErrorFecha = false
            PromocionesService.obtenerPromocion(fecha)
        } else null

        try {
            val pedido = synchronized(bloqueoResumen) {
                val cliente = Cliente(
                    nombreLimpio,
                    direccionLimpia,
                    if (telefonoLimpio.isBlank()) "No informado" else formatearTelefono(telefonoLimpio),
                    correoLimpio.takeIf { it.isNotEmpty() }
                )
                registroClientes.registrar(cliente)
                val pedido = Pedido(
                    id = Constantes.ID_INICIAL_PEDIDOS + jornada.cantidadRegistrada(),
                    cliente = cliente,
                    cantidades = cantidades.toMap(),
                    notas = notas.trim().takeIf { it.isNotEmpty() },
                    promocion = promocion
                )

                val evaluacion = inventario.confirmarPedido(pedido.cantidadesPorProducto)
                if (evaluacion.confirmado) {
                    repartidores.asignarMasCercano(zona)?.let { pedido.asignarRepartidor(it) }
                    aviso = "Pedido #${pedido.id} confirmado. " +
                        (if (pedido.repartidor == null) "Esperando repartidor."
                        else "Repartidor: ${pedido.repartidor?.nombre}.")
                } else {
                    pedido.cambiarEstado(EstadoPedido.RECHAZADO)
                    aviso = "Pedido #${pedido.id} rechazado: faltan " +
                        evaluacion.faltantes.entries.joinToString { "${it.key} (${it.value})" }
                }
                jornada.registrar(pedido, if (evaluacion.confirmado) zona else null)
                pedido
            }
            ultimoPedido = pedido
            cantidades.clear()
            mostrarErroresCliente = false
            mostrarErrorPizzas = false
            mostrarErrorFecha = false
            revision++
            publicarResumen(EstadoResumenDonna.GENERANDO)
            pagina = 3
            panelVista = 0
        } catch (error: IllegalArgumentException) {
            aviso = error.message ?: "El pedido no es válido."
        } catch (error: IllegalStateException) {
            aviso = error.message ?: "No se pudo completar el pedido."
        }
    }

    /** Delega las transiciones y la reserva del repartidor al modelo de dominio. */
    fun avanzarEstado() {
        val pedido = ultimoPedido ?: return
        try {
            when (pedido.estado) {
                EstadoPedido.EN_PREPARACION -> pedido.cambiarEstado(EstadoPedido.LISTO)
                EstadoPedido.LISTO -> {
                    if (pedido.repartidor == null) {
                        val zonaPedido = jornada.zonaDePedido(pedido.id) ?: "Centro"
                        repartidores.asignarMasCercano(zonaPedido)?.let { pedido.asignarRepartidor(it) }
                    }
                    val asignado = pedido.repartidor
                    if (asignado == null) {
                        aviso = "No hay repartidores disponibles. El pedido sigue listo."
                        return
                    }
                    asignado.entregarPedido(pedido)
                }
                EstadoPedido.EN_CAMINO -> pedido.cambiarEstado(EstadoPedido.ENTREGADO)
                EstadoPedido.ENTREGADO, EstadoPedido.RECHAZADO -> return
            }
            aviso = "Pedido #${pedido.id}: ${pedido.estado.descripcion}"
            revision++
        } catch (error: IllegalArgumentException) {
            aviso = error.message ?: "Transición inválida."
        } catch (error: IllegalStateException) {
            aviso = error.message ?: "No se pudo actualizar el pedido."
        }
    }


}
