package com.donnaluna.pizzeriaapp

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import kotlinx.coroutines.runBlocking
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

/** Comprueba el contrato de enlaces locales, Intents y exposición mínima de información. */
@RunWith(AndroidJUnit4::class)
class EnlacesDonnaTest {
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
            nombre = "prueba_enlaces_${UUID.randomUUID()}.db"
            base = DonnaBaseDatos.abrir(app, nombre)
            jornada = runBlocking { JornadaOperativa.abrir(JornadaRoom(AlmacenSesionRoom(base.sesionDao()))) }
            app.operativaPrueba = jornada
        }
        override fun after() {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                listOf(Stage.RESUMED, Stage.STARTED, Stage.PAUSED, Stage.STOPPED).flatMap {
                    ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it)
                }.distinct().filterIsInstance<SeguimientoActivity>().forEach { it.finish() }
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
    private fun crearPedido() = runBlocking {
        jornada.confirmar(SolicitudPedido("Cliente Privado", "Calle Privada 123", "", "",
            mapOf(CatalogoPizzas.margarita to 1), "", "Centro")).pedido
    }
    private fun abrir(uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(compose.activity.packageName)
        assertNull(intent.component)
        assertEquals(SeguimientoActivity::class.java.name, intent.resolveActivity(compose.activity.packageManager)?.className)
        InstrumentationRegistry.getInstrumentation().runOnMainSync { compose.activity.startActivity(intent) }
        esperar("Seguimiento de pedido")
    }
    @Test fun valida_uri_y_accion_sin_aceptar_variantes() {
        val id = UUID.randomUUID()
        val uri = EnlacesPedido.uri(id)
        assertEquals(id, EnlacesPedido.leer(Intent(Intent.ACTION_VIEW, uri)))
        assertNull(EnlacesPedido.leer(Intent(Intent.ACTION_SEND, uri)))
        listOf("$uri?admin=true", "$uri#fragmento", "$uri/", "donnaluna://seguimiento/pedido/1001",
            "https://seguimiento/pedido/$id", "donnaluna://otro/pedido/$id").forEach {
            assertNull(EnlacesPedido.leer(Intent(Intent.ACTION_VIEW, Uri.parse(it))))
        }
    }
    @Suppress("DEPRECATION")
    @Test fun compartir_usa_chooser_y_no_divulga_datos_privados() {
        val pedido = crearPedido()
        val fila = jornada.sesion.estado.value.pedidos.single { it.id == pedido.id }
        val chooser = EnlacesPedido.compartir(fila)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val envio = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, envio.action)
        assertEquals("text/plain", envio.type)
        assertNull(envio.component)
        assertNull(envio.`package`)
        val texto = envio.getStringExtra(Intent.EXTRA_TEXT)!!
        assertTrue(texto.contains(EnlacesPedido.uri(pedido.identificadorPersistente).toString()))
        assertFalse(texto.contains("Cliente Privado"))
        assertFalse(texto.contains("Calle Privada"))
    }
    @Test fun enlace_implicito_muestra_solo_estado_y_rechaza_token_desconocido() {
        esperar("Una luna. Mil sabores.")
        compose.onNodeWithTag("inicio-nuevo-pedido").performScrollTo().performClick()
        esperar("Datos del cliente")
        val pedido = crearPedido()
        abrir(EnlacesPedido.uri(pedido.identificadorPersistente))
        esperar("Pedido #${pedido.id}")
        esperar("Estado: En preparación")
        compose.onNodeWithText("Cliente Privado", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Calle Privada", substring = true).assertDoesNotExist()
        runBlocking { jornada.avanzar(pedido.id) }
        esperar("Estado: Listo")
        compose.onNodeWithText("Cerrar seguimiento").performClick()
        esperar("Datos del cliente")
        abrir(EnlacesPedido.uri(UUID.randomUUID()))
        esperar("Enlace inválido o pedido no disponible en esta instalación.")
        compose.onNodeWithText("Pedido #${pedido.id}").assertDoesNotExist()
        assertEquals(1, jornada.sesion.estado.value.pedidos.size)
    }
}
