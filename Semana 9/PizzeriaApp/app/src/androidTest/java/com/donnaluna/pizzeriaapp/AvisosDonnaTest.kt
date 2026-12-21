package com.donnaluna.pizzeriaapp

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import modelo.EstadoPedido
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import persistencia.AlmacenSesionRoom
import persistencia.DonnaBaseDatos
import persistencia.JornadaOperativa
import persistencia.JornadaRoom
import servicios.CatalogoPizzas
import servicios.SolicitudPedido
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Verifica privacidad, permisos y publicación sin avisos duplicados. */
@RunWith(AndroidJUnit4::class)
class AvisosDonnaTest {
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as DonnaLunaApplication

    @Test fun avisos_solo_despues_de_transiciones_confirmadas() = runBlocking {
        val nombre = "prueba_avisos_${UUID.randomUUID()}.db"
        val base = DonnaBaseDatos.abrir(app, nombre)
        try {
            val avisos = mutableListOf<AvisoPedido>()
            val jornada = JornadaOperativa.abrir(JornadaRoom(AlmacenSesionRoom(base.sesionDao()))) { avance ->
                AvisoPedido.desde(avance)?.let { avisos.add(it) }
            }
            val pedido = jornada.confirmar(SolicitudPedido("Cliente Prueba", "Calle Mar 123", "", "",
                mapOf(CatalogoPizzas.margarita to 1), "", "Centro")).pedido
            jornada.avanzarSiEstado(pedido.id, EstadoPedido.EN_PREPARACION)
            assertTrue(avisos.isEmpty())
            jornada.avanzarSiEstado(pedido.id, EstadoPedido.LISTO)
            assertNull(jornada.avanzarSiEstado(pedido.id, EstadoPedido.LISTO))
            jornada.avanzar(pedido.id)
            jornada.avanzar(pedido.id)
            assertEquals(listOf(EstadoPedido.EN_CAMINO, EstadoPedido.ENTREGADO), avisos.map { it.estado })
            assertTrue(avisos.all { it.uuid == pedido.identificadorPersistente && it.id == pedido.id })
            assertNotEquals(avisos[0].clave, avisos[1].clave)
            val recuperada = JornadaRoom(AlmacenSesionRoom(base.sesionDao())).cargar()
            assertEquals(EstadoPedido.ENTREGADO, recuperada.sesion.buscarPedido(pedido.id)?.estado)
        } finally { base.close(); app.deleteDatabase(nombre) }
    }

    @Test fun contrato_canal_intent_y_privacidad() {
        val aviso = AvisoPedido(1001, UUID.randomUUID(), EstadoPedido.EN_CAMINO)
        val intent = ServicioAvisosPedido.intent(app, aviso)
        assertEquals(aviso, AvisoPedido.leer(intent))
        assertEquals(ServicioAvisosPedido::class.java.name, intent.component?.className)
        assertNull(AvisoPedido.leer(Intent()))
        assertNull(AvisoPedido.leer(intent.putExtra("estado", "LISTO")))
        val info = app.packageManager.getServiceInfo(ComponentName(app, ServicioAvisosPedido::class.java), 0)
        assertFalse(info.exported)
        NotificacionesPedido.crearCanal(app)
        val notificacion = NotificacionesPedido.construir(app, aviso)
        assertTrue(notificacion.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("1001"))
        assertEquals("Tu pedido está en camino.", notificacion.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertNotNull(notificacion.contentIntent)
        if (Build.VERSION.SDK_INT >= 26) {
            assertEquals(NotificacionesPedido.CANAL, notificacion.channelId)
            assertNotNull(requireNotNull(app.getSystemService(NotificationManager::class.java)).getNotificationChannel(NotificacionesPedido.CANAL))
        }
    }

    @Test fun servicio_real_respeta_permiso_y_no_duplica() {
        val aviso = AvisoPedido(9001, UUID.randomUUID(), EstadoPedido.ENTREGADO)
        val resultados = LinkedBlockingQueue<ResultadoAviso>()
        val manager = requireNotNull(app.getSystemService(NotificationManager::class.java))
        val prefs = app.getSharedPreferences(NotificacionesPedido.PREFS, Context.MODE_PRIVATE)
        NotificacionesPedido.crearCanal(app)
        val autorizado = (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(app,
            Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(app).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 26 || manager.getNotificationChannel(NotificacionesPedido.CANAL)?.importance != NotificationManager.IMPORTANCE_NONE)
        // La matriz dirigida exige la rama solicitada; la regresión ordinaria conserva ambas opciones.
        InstrumentationRegistry.getArguments().getString("permisoEsperado")?.let { esperado ->
            require(esperado in setOf("concedido", "denegado"))
            assertEquals("Configuración efectiva de notificaciones", esperado == "concedido", autorizado)
        }
        ServicioAvisosPedido.observarPrueba = { recibido, resultado -> if (recibido == aviso) resultados.offer(resultado) }
        try {
            ActivityScenario.launch(RepartoActivity::class.java).use { escenario ->
                escenario.onActivity { it.startService(ServicioAvisosPedido.intent(it, aviso)) }
                val primero = resultados.poll(15, TimeUnit.SECONDS)
                assertNotNull(primero)
                if (autorizado) {
                    assertEquals(ResultadoAviso.PUBLICADO, primero)
                    val limite = SystemClock.elapsedRealtime() + 5000L
                    while (manager.activeNotifications.none { it.tag == aviso.clave && it.id == NotificacionesPedido.ID } &&
                        SystemClock.elapsedRealtime() < limite) Thread.sleep(100)
                    assertTrue(manager.activeNotifications.any { it.tag == aviso.clave && it.id == NotificacionesPedido.ID })
                    if (InstrumentationRegistry.getArguments().getString("evidenciaDonna") != null) {
                        val automatizacion = InstrumentationRegistry.getInstrumentation().uiAutomation
                        fun ejecutar(comando: String) {
                            android.os.ParcelFileDescriptor.AutoCloseInputStream(automatizacion.executeShellCommand(comando)).use { it.readBytes() }
                        }
                        try {
                            ejecutar("cmd statusbar expand-notifications")
                            // No guardar una cortina vacía: confirmar que el título del aviso QA es visible.
                            fun contieneAviso(nodo: android.view.accessibility.AccessibilityNodeInfo?): Boolean {
                                if (nodo == null) return false
                                if (nodo.text?.toString()?.contains("Donna Luna · Pedido #9001") == true) return true
                                return (0 until nodo.childCount).any { contieneAviso(nodo.getChild(it)) }
                            }
                            val finCaptura = SystemClock.elapsedRealtime() + 5000
                            var visible = false
                            while (!visible && SystemClock.elapsedRealtime() < finCaptura) {
                                SystemClock.sleep(250)
                                visible = contieneAviso(automatizacion.rootInActiveWindow)
                            }
                            if (visible) EvidenciaDonna.capturar("09_servicio_notificacion")
                        } finally { ejecutar("cmd statusbar collapse") }
                    }
                    escenario.onActivity { it.startService(ServicioAvisosPedido.intent(it, aviso)) }
                    assertEquals(ResultadoAviso.DUPLICADO, resultados.poll(15, TimeUnit.SECONDS))
                } else {
                    assertEquals(ResultadoAviso.SIN_PERMISO, primero)
                    assertFalse(prefs.getBoolean(aviso.clave, false))
                }
            }
        } finally {
            ServicioAvisosPedido.observarPrueba = null
            manager.cancel(aviso.clave, NotificacionesPedido.ID)
            prefs.edit().remove(aviso.clave).commit()
        }
    }
}
