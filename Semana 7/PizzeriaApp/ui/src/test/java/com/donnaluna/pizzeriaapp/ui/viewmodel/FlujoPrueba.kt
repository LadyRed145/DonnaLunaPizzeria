package com.donnaluna.pizzeriaapp.ui.viewmodel

import com.donnaluna.pizzeriaapp.ui.navegacion.FlujoPizzeria
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import servicios.SesionPizzeria
import java.time.LocalDate

/** Cada prueba utiliza una sesión independiente y los mismos contratos de producción. */
internal class FlujoPrueba(
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    fechaActual: () -> LocalDate = { LocalDate.of(2026, 12, 10) }
) {
    val sesion = SesionPizzeria()
    private val fabrica = PizzeriaViewModelFactory(sesion, dispatcher, fechaActual)
    val main = fabrica.create(MainViewModel::class.java)
    val registro = fabrica.create(RegistroViewModel::class.java)
    val consulta = fabrica.create(ConsultaViewModel::class.java)
    val flujo = FlujoPizzeria(main, registro, consulta)
}
