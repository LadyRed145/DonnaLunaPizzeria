package com.donnaluna.pizzeriaapp

import android.content.res.Configuration
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Mismo flujo real en modo claro y oscuro, sobre la Activity de producción. */
@RunWith(AndroidJUnit4::class)
class RegresionTemasTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun preparar() {
        // Las animaciones de producción son finitas. El reloj automático
        // permite completar también los desplazamientos animados de las pruebas.
        compose.mainClock.autoAdvance = true
        val esperado = InstrumentationRegistry.getArguments().getString("temaEsperado")
        if (esperado != null) {
            val actual = compose.activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            assertEquals("Tema real de la Activity", if (esperado == "oscuro")
                Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO, actual)
        }
        esperarTexto("Datos completados: 0 de 4")
    }

    private fun esperarTexto(texto: String) {
        compose.waitUntil(timeoutMillis = 20_000L) {

            compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun abrir(destino: String) {
        compose.onNodeWithContentDescription("Abrir menú de navegación").performClick()
        esperarTexto(destino)
        compose.onNodeWithText(destino).performClick()

    }

    private fun editar(etiqueta: String, valor: String) {
        compose.onNode(hasSetTextAction() and hasText(etiqueta))
            .performScrollTo().performTextReplacement(valor)

    }

    private fun progreso(valor: Float) {
        compose.onAllNodes(SemanticsMatcher.expectValue(
            SemanticsProperties.ProgressBarRangeInfo,
            ProgressBarRangeInfo(valor, 0f..1f)
        )).assertCountEquals(1)
    }

    @Test
    fun cliente_valida_y_actualiza_progreso() {
        progreso(0f)
        abrir("Pizzas y productos")
        esperarTexto("Datos del cliente")
        progreso(0f)
        editar("Nombre *", "Camila Torres")
        esperarTexto("Datos completados: 1 de 4")
        progreso(0.25f)
        editar("Dirección *", "Calle del Mar 123")
        editar("Teléfono (opcional)", "912345678")
        editar("Correo (opcional)", "camila@ejemplo.cl")
        esperarTexto("Datos completados: 4 de 4")
        progreso(1f)
        editar("Nombre *", "123")
        esperarTexto("Datos completados: 3 de 4")
        progreso(0.75f)
        editar("Nombre *", "Camila Torres")
        esperarTexto("Datos completados: 4 de 4")
        abrir("Pizzas y productos")
        esperarTexto("Elige tus pizzas")
        abrir("Clientes")
        esperarTexto("Datos completados: 4 de 4")
        progreso(1f)
    }

    @Test
    fun panel_resumen_actualizacion_y_pestanas() {
        abrir("Panel de gestión")
        esperarTexto("Último pedido: Sin pedidos registrados · 0 de 4 etapas")
        progreso(0f)
        compose.onNodeWithText("Actualizar").performScrollTo().performClick()
        esperarTexto("Resumen actualizado.")
        esperarTexto("Último pedido: Sin pedidos registrados · 0 de 4 etapas")
        progreso(0f)
        compose.onNodeWithText("Jornada").performScrollTo().performClick()
        esperarTexto("Reporte del día")
        compose.onNodeWithText("Stock").performScrollTo().performClick()
        esperarTexto("Inventario disponible")
        abrir("Clientes")
        esperarTexto("Datos completados: 0 de 4")
        abrir("Panel de gestión")
        esperarTexto("Último pedido: Sin pedidos registrados · 0 de 4 etapas")
        progreso(0f)
    }

    /** Comprueba el recorrido real de View -> ViewModel -> Model -> Panel. */
    @Test
    fun pedido_real_actualiza_panel_y_avanza_hasta_entregado() {
        editar("Nombre *", "Camila Torres")
        editar("Dirección *", "Calle del Mar 123")
        abrir("Pizzas y productos")
        esperarTexto("Elige tus pizzas")
        // Buscar por semántica, sin depender de un índice ni esperar 1 s virtual.
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("pizza-agregar-Italiana"))
        compose.onNodeWithTag("pizza-agregar-Italiana").performClick()

        abrir("Pedidos y entrega")
        esperarTexto("Entrega y confirmación")
        esperarTexto("Promociones semanales")
        esperarTexto("Lunes a miércoles · 15%")
        esperarTexto("Viernes a domingo · 18%")
        compose.onNodeWithText("Confirmar pedido").performScrollTo().performClick()
        esperarTexto("Pedido #1001")
        esperarTexto("Cliente: Camila Torres")
        listOf("Listo", "En camino", "Entregado").forEach { estado ->
            compose.onNodeWithText("Avanzar estado del pedido").performScrollTo().performClick()
            esperarTexto("Estado: $estado")
        }
        esperarTexto("Estado: Entregado")
        compose.onNodeWithText("Jornada").performScrollTo().performClick()
        esperarTexto("Reporte del día")
        esperarTexto("#1001 · Camila Torres · Entregado")
    }
}
