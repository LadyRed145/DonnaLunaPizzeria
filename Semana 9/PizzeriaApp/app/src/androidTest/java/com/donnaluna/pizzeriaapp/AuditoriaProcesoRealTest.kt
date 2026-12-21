package com.donnaluna.pizzeriaapp

import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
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
import kotlinx.coroutines.runBlocking
import modelo.EstadoPedido
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Auditoría explícita: usa la base normal del AVD, nunca una sesión de prueba inyectada. */
@RunWith(AndroidJUnit4::class)
class AuditoriaProcesoRealTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val marcador = "Prueba Donna PJADLILJ"
    private val argumentos get() = InstrumentationRegistry.getArguments()

    private fun esperar(texto: String) {
        try {
            compose.waitUntil(timeoutMillis = 20_000L) {
                compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: Exception) {
            throw AssertionError("No apareció en pantalla: $texto", e)
        }
    }

    private fun abrir(destino: String) {
        compose.onNodeWithContentDescription("Abrir menú de navegación").performClick()
        esperar(destino)
        compose.onNodeWithText(destino).performClick()
    }

    private fun editar(etiqueta: String, valor: String) {
        compose.onNode(hasSetTextAction() and hasText(etiqueta))
            .performScrollTo().performTextReplacement(valor)
    }

    private fun jornada(): persistencia.JornadaOperativa {
        assumeTrue("Auditoría de escritura solo bajo autorización explícita", argumentos.getString("auditoriaReal") == "SI")
        val aplicacion = compose.activity.application as DonnaLunaApplication
        assertNull("No debe existir una sesión de prueba inyectada", aplicacion.operativaPrueba)
        esperar("Datos del cliente")
        return runBlocking { aplicacion.obtenerJornada() }
    }

    @Test fun confirmar_y_avanzar_en_base_real() {
        val sesion = jornada().sesion
        val coincidencias = sesion.estado.value.pedidos.filter { it.cliente == marcador }
        assertTrue("No se crearán duplicados", coincidencias.size <= 1)
        if (coincidencias.isEmpty()) {
            editar("Nombre *", marcador)
            editar("Dirección *", "Calle Prueba 123")
            abrir("Pizzas y productos")
            esperar("Elige tus pizzas")
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("pizza-agregar-Italiana"))
            compose.onNodeWithTag("pizza-agregar-Italiana").performClick()
            abrir("Pedidos y entrega")
            esperar("Entrega y confirmación")
            compose.onNodeWithText("Confirmar pedido").performScrollTo().performClick()
            esperar("Cliente: $marcador")
        } else {
            assertEquals("El pedido de auditoría debe ser el último para operarlo en el panel", coincidencias.single().id, sesion.ultimoPedido()?.id)
            abrir("Panel de gestión")
            esperar("Cliente: $marcador")
        }
        val pedido = requireNotNull(sesion.ultimoPedido())
        assertEquals(marcador, pedido.cliente.nombre)
        if (pedido.estado == EstadoPedido.EN_PREPARACION) {
            esperar("Avanzar estado del pedido")
            compose.onNodeWithText("Avanzar estado del pedido").performScrollTo().performClick()
        }
        esperar("Estado: Listo")
        val actualizado = requireNotNull(sesion.buscarPedido(pedido.id))
        assertEquals(EstadoPedido.LISTO, actualizado.estado)
        assertEquals(pedido.identificadorPersistente, actualizado.identificadorPersistente)
        assertEquals(1, sesion.estado.value.pedidos.count { it.cliente == marcador })
    }

    @Test fun recuperar_en_proceso_nuevo() {
        val sesion = jornada().sesion
        val id = requireNotNull(argumentos.getString("pedidoId")).toInt()
        val uuid = requireNotNull(argumentos.getString("pedidoUuid"))
        val pedido = requireNotNull(sesion.buscarPedido(id))
        assertEquals(marcador, pedido.cliente.nombre)
        assertEquals(uuid, pedido.identificadorPersistente.toString())
        assertEquals(EstadoPedido.LISTO, pedido.estado)
        assertEquals(1, sesion.estado.value.pedidos.count { it.cliente == marcador })
        abrir("Panel de gestión")
        esperar("Pedido #$id")
        esperar("Cliente: $marcador")
        esperar("Estado: Listo")
        compose.onNodeWithText("Jornada").performScrollTo().performClick()
        esperar("#$id · $marcador · Listo")
    }
}
