package com.donnaluna.pizzeriaapp

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log
import persistencia.AvancePersistido
import java.util.concurrent.Executors

/** Trabajo breve iniciado por una operación de usuario, sin polling ni Service permanente. */
class ServicioAvisosPedido : Service() {
    private val ejecutor = Executors.newSingleThreadExecutor()

    companion object {
        internal const val ACCION = "com.donnaluna.pizzeriaapp.AVISO_PEDIDO"
        @Volatile internal var observarPrueba: ((AvisoPedido, ResultadoAviso) -> Unit)? = null

        internal fun intent(context: Context, aviso: AvisoPedido) = Intent(context, ServicioAvisosPedido::class.java)
            .setAction(ACCION).putExtra("pedido", aviso.id).putExtra("uuid", aviso.uuid.toString())
            .putExtra("estado", aviso.estado.name)

        internal fun solicitar(context: Context, avance: AvancePersistido) {
            val aviso = AvisoPedido.desde(avance) ?: return
            try { context.startService(intent(context, aviso)) }
            catch (e: RuntimeException) {
                // Android puede impedir iniciar un servicio si la app ya pasó a segundo plano.
                // La transacción de negocio permanece confirmada y no se reporta como fallida.
                Log.w("DonnaAvisos", "No se pudo iniciar el servicio de avisos", e)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val aviso = AvisoPedido.leer(intent)
        ejecutor.execute {
            try {
                if (aviso != null) {
                    val resultado = try { NotificacionesPedido.publicar(this, aviso) }
                    catch (e: RuntimeException) {
                        Log.w("DonnaAvisos", "No se pudo emitir el aviso", e)
                        ResultadoAviso.NO_PUBLICADO
                    }
                    observarPrueba?.invoke(aviso, resultado)
                }
            } finally {
                stopSelfResult(startId)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        ejecutor.shutdown()
        super.onDestroy()
    }
}
