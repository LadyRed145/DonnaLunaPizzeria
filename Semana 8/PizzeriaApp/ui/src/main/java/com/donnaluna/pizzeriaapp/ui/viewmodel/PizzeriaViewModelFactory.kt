package com.donnaluna.pizzeriaapp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import persistencia.JornadaOperativa
import servicios.PromocionesService
import servicios.SesionPizzeria
import java.time.LocalDate

/** Punto de composición: los tres ViewModels reciben la misma sesión local. */
internal class PizzeriaViewModelFactory(
    private val sesion: SesionPizzeria,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val fechaActual: () -> LocalDate = { PromocionesService.fechaActual() },
    private val operativa: JornadaOperativa? = null
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
        create(modelClass)

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        GestionOperativaViewModel::class.java -> GestionOperativaViewModel(
            requireNotNull(operativa) { "La gestión requiere una jornada persistente" })
        MainViewModel::class.java -> MainViewModel(dispatcher, sesion::consultarResumen,
            sesion.pedidos, sesion.productos, { sesion.estado.value })
        RegistroViewModel::class.java -> RegistroViewModel(sesion::confirmarPedido, sesion::avanzarEstado, fechaActual, operativa)
        ConsultaViewModel::class.java -> ConsultaViewModel(sesion.productos) { sesion.estado.value.existencias }
        else -> throw IllegalArgumentException("ViewModel no soportado: ${modelClass.name}")
    } as T
}
