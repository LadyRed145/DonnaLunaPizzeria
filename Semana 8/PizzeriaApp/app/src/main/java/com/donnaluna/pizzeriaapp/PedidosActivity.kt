package com.donnaluna.pizzeriaapp

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.compose.runtime.Composable
import com.donnaluna.pizzeriaapp.ui.pantallas.PantallaGestionOperativa
import persistencia.JornadaOperativa

/** Destino interno que reutiliza la jornada persistente de Application. */
class PedidosActivity : JornadaActivity() {
    @Composable
    override fun Contenido(jornada: JornadaOperativa) {
        PantallaGestionOperativa(jornada, reparto = false, alVolver = { finish() },
            compartirPedido = { pedido ->
                try { startActivity(EnlacesPedido.compartir(pedido)) }
                catch (_: ActivityNotFoundException) {
                    Toast.makeText(this, "No hay aplicaciones para compartir.", Toast.LENGTH_SHORT).show()
                }
            })
    }
}
