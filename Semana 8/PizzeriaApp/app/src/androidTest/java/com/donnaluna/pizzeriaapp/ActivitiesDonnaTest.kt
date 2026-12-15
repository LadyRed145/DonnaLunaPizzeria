package com.donnaluna.pizzeriaapp

import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import kotlinx.coroutines.runBlocking
import modelo.EstadoPedido
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import persistencia.AlmacenSesionRoom
import persistencia.DonnaBaseDatos
import persistencia.JornadaOperativa
import persistencia.JornadaRoom
import servicios.CatalogoPizzas
import servicios.SolicitudPedido
import java.util.UUID

/** Pruebas de navegación entre Activities y consistencia de la jornada compartida. */
@RunWith(AndroidJUnit4::class)
class ActivitiesDonnaTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var jornada: JornadaOperativa
    private val aislamiento = object : ExternalResource() {
        private lateinit var app: DonnaLunaApplication
        private lateinit var base: DonnaBaseDatos
        private lateinit var nombre: String
        private var anterior: JornadaOperativa? = null
        override fun before() {
            app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as DonnaLunaApplication
            anterior = app.operativaPrueba
            nombre = "prueba_activities_${UUID.randomUUID()}.db"
            base = DonnaBaseDatos.abrir(app, nombre)
            jornada = runBlocking { JornadaOperativa.abrir(JornadaRoom(AlmacenSesionRoom(base.sesionDao()))) }
            app.operativaPrueba = jornada
        }
        override fun after() {
            // Cerrar destinos secundarios incluso si una aserción interrumpió el recorrido.
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                listOf(Stage.RESUMED, Stage.STARTED, Stage.PAUSED, Stage.STOPPED).flatMap {
                    ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it)
                }.distinct().filter { it is PedidosActivity || it is RepartoActivity }.forEach { it.finish() }
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            app.operativaPrueba = anterior
            base.close()
            app.deleteDatabase(nombre)
        }
    }
    @get:Rule val reglas: RuleChain = RuleChain.outerRule(aislamiento).around(compose)

    private fun esperar(texto: String) {
        compose.waitUntil(timeoutMillis = 20_000L) {
            compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty()
        }
    }
    private fun abrir(destino: String, clase: Class<out JornadaActivity>) {
        compose.onNodeWithContentDescription("Abrir menú de navegación").performClick()
        esperar(destino)
        compose.onNodeWithText(destino).performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 20_000L) {
            var encontrado = false
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                encontrado = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .any { it.javaClass == clase && it.intent.component?.className == clase.name }
            }
            encontrado
        }
    }
    private fun volver() {
        compose.waitUntil(timeoutMillis = 20_000L) {
            compose.onAllNodes(hasText("Volver") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Volver").performClick()
        esperar("Datos del cliente")
    }
    private fun avanzar(id: Int) {
        val etiqueta = "gestion-avanzar-$id"
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(etiqueta))
        compose.waitUntil(timeoutMillis = 20_000L) {
            compose.onAllNodes(hasTestTag(etiqueta) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(etiqueta).performScrollTo().performClick()
    }
    private fun crearPedido(): Int = runBlocking {
        jornada.confirmar(SolicitudPedido("Camila Torres", "Calle del Mar 123", "", "",
            mapOf(CatalogoPizzas.margarita to 1), "", "Centro")).pedido.id
    }

    @org.junit.Before fun abrirCliente() {
        esperar("Una luna. Mil sabores.")
        compose.onNodeWithTag("inicio-nuevo-pedido").performScrollTo().performClick()
        esperar("Datos del cliente")
    }

    @Test fun intents_explicitos_comparten_pedido_y_repartidor() {
        esperar("Datos del cliente")
        val id = crearPedido()
        abrir("Gestionar pedidos", PedidosActivity::class.java)
        esperar("Gestión de pedidos")
        esperar("Estado: En preparación")
        EvidenciaDonna.capturar("07_pedidos")
        avanzar(id)
        esperar("Estado: Listo")
        volver()
        abrir("Gestionar reparto", RepartoActivity::class.java)
        esperar("Gestión de reparto")
        esperar("Estado: Listo")
        avanzar(id)
        esperar("Estado: En camino")
        EvidenciaDonna.capturar("08_reparto")
        avanzar(id)
        esperar("Estado: Entregado")
        assertEquals(EstadoPedido.ENTREGADO, jornada.sesion.buscarPedido(id)?.estado)
        volver()
    }

    @Test fun volver_desde_activity_conserva_borrador() {
        esperar("Datos del cliente")
        compose.onNode(hasSetTextAction() and hasText("Nombre *"))
            .performScrollTo().performTextReplacement("Camila Torres")
        esperar("Datos completados: 1 de 4")
        abrir("Gestionar pedidos", PedidosActivity::class.java)
        esperar("No hay pedidos para mostrar.")
        volver()
        esperar("Datos completados: 1 de 4")
        esperar("Camila Torres")
    }

    @Test fun estado_obsoleto_no_avanza_dos_veces() {
        esperar("Datos del cliente")
        val id = crearPedido()
        runBlocking {
            assertNotNull(jornada.avanzarSiEstado(id, EstadoPedido.EN_PREPARACION))
            assertNull(jornada.avanzarSiEstado(id, EstadoPedido.EN_PREPARACION))
        }
        assertEquals(EstadoPedido.LISTO, jornada.sesion.buscarPedido(id)?.estado)
    }
}
