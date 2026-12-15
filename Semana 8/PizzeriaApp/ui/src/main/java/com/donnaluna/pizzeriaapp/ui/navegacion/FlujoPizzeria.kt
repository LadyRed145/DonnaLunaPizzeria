package com.donnaluna.pizzeriaapp.ui.navegacion

import com.donnaluna.pizzeriaapp.ui.viewmodel.ConsultaViewModel
import com.donnaluna.pizzeriaapp.ui.viewmodel.MainViewModel
import com.donnaluna.pizzeriaapp.ui.viewmodel.RegistroViewModel

/** Coordina exclusivamente eventos entre pantallas; no posee estado ni repositorios. */
internal class FlujoPizzeria(
    private val main: MainViewModel,
    private val registro: RegistroViewModel,
    private val consulta: ConsultaViewModel
) {
    private fun validarPizzas(): Boolean {
        if (consulta.validarPasoPizzas()) return true
        registro.publicarAviso(consulta.errorSeleccion)
        return false
    }

    fun navegarA(destino: Int) {
        if (registro.guardando) return
        when (destino) {
            0, 3, 6 -> main.mostrarPagina(destino)
            1 -> main.mostrarPagina(if (main.pagina == 2 || registro.validarPasoCliente()) 1 else 0)
            2 -> {
                if (validarRegistroYSeleccion()) main.mostrarPagina(2)
            }
        }
    }

    private fun validarRegistroYSeleccion(): Boolean {
        if (!registro.validarPasoCliente()) {
            main.mostrarPagina(0)
            return false
        }
        if (!validarPizzas()) {
            main.mostrarPagina(1)
            return false
        }
        return true
    }

    fun confirmarPedido() {
        if (registro.guardando || !validarRegistroYSeleccion()) return
        registro.solicitarConfirmacion(consulta.cantidades) {
            consulta.limpiarSeleccion()
            main.actualizarPanel()
            main.pedidoRegistrado()
        }
    }

    fun avanzarEstado() {
        registro.solicitarAvance { main.actualizarPanel() }
    }
}
