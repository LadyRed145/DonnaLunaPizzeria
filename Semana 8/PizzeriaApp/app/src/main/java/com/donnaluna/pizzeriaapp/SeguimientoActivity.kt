package com.donnaluna.pizzeriaapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import persistencia.JornadaOperativa

/** Único destino externo de seguimiento; no permite consultar clientes ni mutar pedidos. */
class SeguimientoActivity : JornadaActivity() {
    @Composable
    override fun Contenido(jornada: JornadaOperativa) {
        val id = EnlacesPedido.leer(intent)
        val estado by jornada.sesion.estado.collectAsState()
        val pedido = id?.let { token -> estado.pedidos.firstOrNull { it.identificadorPersistente == token } }
        Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(Modifier.padding(24.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Seguimiento de pedido", style = MaterialTheme.typography.headlineSmall)
                if (pedido == null) {
                    Text("Enlace inválido o pedido no disponible en esta instalación.")
                } else {
                    Text("Pedido #${pedido.id}", style = MaterialTheme.typography.titleLarge)
                    Text("Estado: ${pedido.estado.descripcion}")
                }
                OutlinedButton(onClick = { finish() }) { Text("Cerrar seguimiento") }
            }
        }
    }
}
