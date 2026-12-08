package com.donnaluna.pizzeriaapp.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import servicios.SesionPizzeria
import servicios.PromocionesService
import java.time.LocalDate

/** Punto de composición: los tres ViewModels reciben la misma sesión local. */
internal class PizzeriaViewModelFactory(
    private val sesion: SesionPizzeria = SesionPizzeria(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val fechaActual: () -> LocalDate = { PromocionesService.fechaActual() }
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T =
        create(modelClass)

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        MainViewModel::class.java -> MainViewModel(dispatcher, sesion::consultarResumen,
            sesion.pedidos, sesion.productos)
        RegistroViewModel::class.java -> RegistroViewModel(sesion::confirmarPedido, sesion::avanzarEstado, fechaActual)
        ConsultaViewModel::class.java -> ConsultaViewModel(sesion.productos)
        else -> throw IllegalArgumentException("ViewModel no soportado: ${modelClass.name}")
    } as T
}
