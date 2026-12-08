package com.donnaluna.pizzeriaapp.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import servicios.ResumenJornada
import repositorios.PedidoRepository
import repositorios.ProductoRepository
import com.donnaluna.pizzeriaapp.ui.estado.PanelUi
import com.donnaluna.pizzeriaapp.ui.estado.EstadoResumenDonna
import com.donnaluna.pizzeriaapp.ui.estado.ResumenInicio

/** Estado de navegación, panel y carga del resumen de la sesión. */
class MainViewModel internal constructor(
    private val dispatcherResumen: CoroutineDispatcher,
    private val consultarResumen: () -> ResumenJornada,
    private val pedidos: PedidoRepository,
    private val productos: ProductoRepository
) : ViewModel() {
    var pagina by mutableIntStateOf(0)
        private set
    var panelVista by mutableIntStateOf(0)
        private set

    fun mostrarPagina(destino: Int) {
        if (destino in 0..3) pagina = destino
    }

    fun seleccionarPanel(destino: Int) {
        if (destino in 0..2) panelVista = destino
    }

    internal fun pedidoRegistrado() {
        publicarResumen(EstadoResumenDonna.GENERANDO)
        mostrarPagina(3)
        seleccionarPanel(0)
    }

    internal var panel by mutableStateOf(leerPanel())
        private set

    internal fun actualizarPanel() { panel = leerPanel() }

    private fun leerPanel(): PanelUi {
        val pendientes = pedidos.pendientes()
        val completados = pedidos.completados()
        val rechazados = pedidos.rechazados()
        return PanelUi(pedidos.cantidadRegistrada(), pendientes.size, completados.size,
            rechazados.size, (pendientes + completados + rechazados).map {
                "#${it.id} · ${it.cliente.nombre} · ${it.estado.descripcion}"
            }, productos.stockInicial, productos.consultarExistencias().toMap())
    }

    private val _resumen = MutableLiveData(ResumenInicio(0, 0, null))
    val resumen: LiveData<ResumenInicio> = _resumen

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
                    val datos = consultarResumen()
                    ResumenInicio(datos.totalClientes, datos.totalPedidos, datos.ultimoCliente)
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

}
