package com.donnaluna.pizzeriaapp

import android.content.Intent
import androidx.compose.runtime.Composable
import com.donnaluna.pizzeriaapp.ui.navegacion.PantallaDonnaLunaPremium
import persistencia.JornadaOperativa

/** Registro de clientes, selección y confirmación: conserva el borrador en esta Activity. */
class MainActivity : JornadaActivity() {
    @Composable
    override fun Contenido(jornada: JornadaOperativa) {
        PantallaDonnaLunaPremium(
            jornada.sesion, jornada,
            onAbrirPedidos = { startActivity(Intent(this, PedidosActivity::class.java)) },
            onAbrirReparto = { startActivity(Intent(this, RepartoActivity::class.java)) }
        )
    }
}
