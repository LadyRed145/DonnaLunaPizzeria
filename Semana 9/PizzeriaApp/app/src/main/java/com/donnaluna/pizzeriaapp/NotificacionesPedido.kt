package com.donnaluna.pizzeriaapp

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import modelo.EstadoPedido
import persistencia.AvancePersistido
import servicios.ResultadoAvance
import java.util.UUID

/** Un aviso contiene exclusivamente identificadores y el estado confirmado, sin datos personales. */
internal data class AvisoPedido(val id: Int, val uuid: UUID, val estado: EstadoPedido) {
    init { require(id > 0 && estado in setOf(EstadoPedido.EN_CAMINO, EstadoPedido.ENTREGADO)) }
    val clave: String get() = "pedido:$uuid:${estado.name}"
    val texto: String get() = if (estado == EstadoPedido.EN_CAMINO) "Tu pedido está en camino." else "Tu pedido fue entregado."

    companion object {
        fun desde(avance: AvancePersistido): AvisoPedido? {
            val pedido = avance.pedido ?: return null
            if (avance.resultado != ResultadoAvance.ACTUALIZADO ||
                pedido.estado !in setOf(EstadoPedido.EN_CAMINO, EstadoPedido.ENTREGADO)) return null
            return AvisoPedido(pedido.id, pedido.identificadorPersistente, pedido.estado)
        }

        fun leer(intent: Intent?): AvisoPedido? {
            if (intent == null || intent.action != ServicioAvisosPedido.ACCION) return null
            return runCatching {
                AvisoPedido(intent.getIntExtra("pedido", 0),
                    UUID.fromString(requireNotNull(intent.getStringExtra("uuid"))),
                    EstadoPedido.valueOf(requireNotNull(intent.getStringExtra("estado"))))
            }.getOrNull()
        }
    }
}

/** Resultado de publicación: diferencia falta de permiso, duplicados y errores de entrega al sistema. */
internal enum class ResultadoAviso { PUBLICADO, DUPLICADO, SIN_PERMISO, NO_PUBLICADO }

/** Gestiona el canal, el destino interno y la deduplicación de avisos locales. */
internal object NotificacionesPedido {
    const val CANAL = "estados_pedido"
    const val ID = 401
    const val PREFS = "avisos_pedidos"

    fun crearCanal(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            requireNotNull(context.getSystemService(NotificationManager::class.java)).createNotificationChannel(
                NotificationChannel(CANAL, "Estados de pedidos", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Avisos de pedidos en camino y entregados"
                })
        }
    }

    fun construir(context: Context, aviso: AvisoPedido): Notification {
        val abrir = Intent(context, RepartoActivity::class.java)
            .setData(Uri.parse("donnaluna-interno://pedido/${aviso.uuid}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val destino = PendingIntent.getActivity(context, 0, abrir,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(context, CANAL)
            .setSmallIcon(R.drawable.ic_aviso_pedido)
            .setContentTitle("Donna Luna · Pedido #${aviso.id}")
            .setContentText(aviso.texto)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(destino)
            .build()
    }

    /** Se invoca exclusivamente desde el ejecutor serial del Service. */
    @SuppressLint("MissingPermission") // Comprobación explícita antes de publicar.
    fun publicar(context: Context, aviso: AvisoPedido): ResultadoAviso {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(aviso.clave, false)) return ResultadoAviso.DUPLICADO
        crearCanal(context)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return ResultadoAviso.SIN_PERMISO
        val manager = requireNotNull(context.getSystemService(NotificationManager::class.java))
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled() ||
            (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(CANAL)?.importance == NotificationManager.IMPORTANCE_NONE)) {
            return ResultadoAviso.SIN_PERMISO
        }
        manager.notify(aviso.clave, ID, construir(context, aviso))
        // Identificador estable y onlyAlertOnce limitan duplicados incluso si falla la marca local.
        return if (prefs.edit().putBoolean(aviso.clave, true).commit()) ResultadoAviso.PUBLICADO else ResultadoAviso.NO_PUBLICADO
    }
}
