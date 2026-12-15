package com.donnaluna.pizzeriaapp

import android.content.Intent
import android.net.Uri
import servicios.PedidoSesion
import java.util.UUID

/** Enlace local de lectura. No admite IDs secuenciales, parámetros ni destinos arbitrarios. */
object EnlacesPedido {
    private const val PREFIJO = "donnaluna://seguimiento/pedido/"
    private val patron = Regex("donnaluna://seguimiento/pedido/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

    fun uri(id: UUID): Uri = Uri.parse(PREFIJO + id.toString())

    fun leer(intent: Intent): UUID? {
        if (intent.action != Intent.ACTION_VIEW) return null
        val texto = intent.dataString ?: return null
        if (!patron.matches(texto)) return null
        return UUID.fromString(texto.removePrefix(PREFIJO))
    }

    fun compartir(pedido: PedidoSesion): Intent {
        val mensaje = "Donna Luna · Pedido #${pedido.id}\nEstado: ${pedido.estado.descripcion}\n" +
            "Seguimiento local (requiere la misma jornada de Donna Luna): ${uri(pedido.identificadorPersistente)}"
        val envio = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, mensaje)
        }
        return Intent.createChooser(envio, "Compartir seguimiento")
    }
}
