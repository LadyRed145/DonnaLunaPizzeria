package com.donnaluna.pizzeriaapp.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import persistencia.JornadaOperativa
import servicios.PedidoSesion
import servicios.ResultadoAvance

/** Observa la jornada única y delega toda escritura a la operación persistente. */
internal class GestionOperativaViewModel(private val operativa: JornadaOperativa) : ViewModel() {
    val estado = operativa.sesion.estado
    var guardando by mutableStateOf(false)
        private set
    var aviso by mutableStateOf<String?>(null)
        private set

    fun avanzar(pedido: PedidoSesion) {
        if (guardando) return
        guardando = true
        aviso = null
        viewModelScope.launch {
            try {
                val avance = operativa.avanzarSiEstado(pedido.id, pedido.estado)
                aviso = when (avance?.resultado) {
                    ResultadoAvance.ACTUALIZADO -> null
                    ResultadoAvance.SIN_REPARTIDOR -> "No hay repartidores disponibles."
                    ResultadoAvance.TERMINAL -> "El pedido ya está finalizado."
                    null -> "El pedido cambió. Revisa su estado actualizado."
                }
            } catch (cancelada: CancellationException) {
                throw cancelada
            } catch (_: Exception) {
                aviso = "No se pudo guardar el cambio. Revisa el estado e inténtalo nuevamente."
            } finally {
                guardando = false
            }
        }
    }
}
