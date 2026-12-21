package com.donnaluna.pizzeriaapp

import android.content.res.Configuration
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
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

/** Mismo flujo real en modo claro y oscuro, sobre la Activity de producción. */
@RunWith(AndroidJUnit4::class)
class RegresionTemasTest {
    val compose = createAndroidComposeRule<MainActivity>()

    // La sesión de Application sobrevive a las Activities: cada caso necesita sus propios datos.
    // La regla exterior inyecta la sesión ANTES de abrir la Activity y la restaura al cerrarla.
    private val aislamiento = object : ExternalResource() {
        private lateinit var aplicacion: DonnaLunaApplication
        private lateinit var base: DonnaBaseDatos
        private lateinit var nombre: String
        private var anterior: JornadaOperativa? = null

        override fun before() {
            aplicacion = InstrumentationRegistry.getInstrumentation()
                .targetContext.applicationContext as DonnaLunaApplication
            anterior = aplicacion.operativaPrueba
            nombre = "prueba_ui_${UUID.randomUUID()}.db"
            base = DonnaBaseDatos.abrir(aplicacion, nombre)
            aplicacion.operativaPrueba = runBlocking {
                JornadaOperativa.abrir(JornadaRoom(AlmacenSesionRoom(base.sesionDao()), ampliarCatalogo = true))
            }
        }

        override fun after() {
            aplicacion.operativaPrueba = anterior
            base.close()
            aplicacion.deleteDatabase(nombre)
        }
    }

    @get:Rule
    val reglas: RuleChain = RuleChain.outerRule(aislamiento).around(compose)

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
        esperarTexto("Una luna. Mil sabores.")
        compose.onNodeWithTag("inicio-nuevo-pedido").performScrollTo().performClick()
        esperarTexto("Datos completados: 0 de 4")
    }

    private fun esperarTexto(texto: String) {
        compose.waitUntil(timeoutMillis = 20_000L) {

            compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Primero revelar la fila dentro del scroll vertical, luego su pestaña horizontal. */
    private fun abrirPestanaPanel(titulo: String) {
        val fila = compose.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange) and
                hasAnyDescendant(hasText(titulo))
        )
        fila.performScrollTo()
        compose.waitForIdle()
        compose.onNodeWithText(titulo).performScrollTo().assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(titulo).assertIsSelected()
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
        esperarTexto("Menú Donna Luna")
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
        abrirPestanaPanel("Jornada")
        esperarTexto("Reporte del día")
        abrirPestanaPanel("Stock")
        esperarTexto("Inventario disponible")
        abrir("Clientes")
        esperarTexto("Datos completados: 0 de 4")
        abrir("Panel de gestión")
        esperarTexto("Último pedido: Sin pedidos registrados · 0 de 4 etapas")
        progreso(0f)
    }

    /** Recrear una Activity no debe reiniciar pedidos ni inventario del proceso. */
    @Test
    fun sesion_de_aplicacion_conserva_pedido_al_recrear_activity() {
        val actividadAnterior = compose.activity
        val aplicacion = actividadAnterior.application as DonnaLunaApplication
        val jornada = requireNotNull(aplicacion.operativaPrueba)
        val sesion = jornada.sesion
        val pedido = runBlocking {
            jornada.confirmar(SolicitudPedido(
                "Camila Torres", "Calle del Mar 123", "", "",
                mapOf(CatalogoPizzas.margarita to 1), "", "Centro"
            )).pedido
        }
        val stock = sesion.productos.consultarExistencias()
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        assertNotSame(actividadAnterior, compose.activity)
        esperarTexto("Datos completados: 0 de 4")
        val nuevaSesion = requireNotNull((compose.activity.application as DonnaLunaApplication).operativaPrueba).sesion
        assertSame(sesion, nuevaSesion)
        assertSame(pedido, nuevaSesion.pedidos.buscar(pedido.id))
        assertEquals(1, nuevaSesion.consultarResumen().totalPedidos)
        assertEquals(stock, nuevaSesion.productos.consultarExistencias())
    }

    /** Un cambio de otra entrada al modelo se refleja sin pulsar Actualizar. */
    @Test
    fun jornada_observa_cambios_externos_a_su_viewmodel() {
        abrir("Panel de gestión")
        esperarTexto("Último pedido: Sin pedidos registrados · 0 de 4 etapas")
        abrirPestanaPanel("Jornada")
        esperarTexto("Aún no hay pedidos en esta jornada.")
        val jornada = requireNotNull((compose.activity.application as DonnaLunaApplication).operativaPrueba)
        val id = runBlocking {
            jornada.confirmar(SolicitudPedido(
                "Camila Torres", "Calle del Mar 123", "", "",
                mapOf(CatalogoPizzas.margarita to 1), "", "Centro"
            )).pedido.id
        }
        esperarTexto("#$id · Camila Torres · En preparación")
        runBlocking { jornada.avanzar(id) }
        esperarTexto("#$id · Camila Torres · Listo")
    }

    /** Comprueba el recorrido real de View -> ViewModel -> Model -> Panel. */
    @Test
    fun pedido_real_actualiza_panel_y_avanza_hasta_entregado() {
        editar("Nombre *", "Camila Torres")
        editar("Dirección *", "Calle del Mar 123")
        if (InstrumentationRegistry.getArguments().getString("evidenciaDonna") != null) {
            compose.waitForIdle()
            compose.onNode(hasSetTextAction() and hasText("Calle del Mar 123")).performScrollTo().assertIsDisplayed()
        }
        EvidenciaDonna.capturar("02_cliente")
        abrir("Pizzas y productos")
        esperarTexto("Menú Donna Luna")
        // Buscar por semántica, sin depender de un índice ni esperar 1 s virtual.
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("pizza-agregar-Italiana"))
        compose.onNodeWithTag("pizza-agregar-Italiana").performClick()

        // Esperar la actualización de la cantidad antes de guardar la imagen.
        compose.waitForIdle()
        compose.onNodeWithTag("producto-quitar-Italiana").assertIsEnabled()
        EvidenciaDonna.capturar("03_menu")
        abrir("Pedidos y entrega")
        esperarTexto("Entrega y confirmación")
        esperarTexto("Promociones semanales")
        esperarTexto("Lunes a miércoles · 15%")
        esperarTexto("Viernes a domingo · 18%")
        EvidenciaDonna.capturar("04_entrega")
        compose.onNodeWithText("Confirmar pedido").performScrollTo().performClick()
        esperarTexto("Pedido #1001")
        esperarTexto("Cliente: Camila Torres")
        EvidenciaDonna.capturar("05_confirmacion")
        listOf("Listo", "En camino", "Entregado").forEach { estado ->
            esperarTexto("Avanzar estado del pedido")
            compose.onNodeWithText("Avanzar estado del pedido").performScrollTo().performClick()
            esperarTexto("Estado: $estado")
        }
        esperarTexto("Estado: Entregado")
        abrirPestanaPanel("Jornada")
        esperarTexto("Reporte del día")
        esperarTexto("#1001 · Camila Torres · Entregado")
        compose.onNodeWithText("Reporte del día").performScrollTo()
        EvidenciaDonna.capturar("06_jornada")
    }
    @Test
    fun inicio_real_y_navegacion_validada() {
        abrir("Inicio")
        esperarTexto("Una luna. Mil sabores.")
        compose.onAllNodesWithText("✦ Explora Donna Luna").assertCountEquals(0)
        EvidenciaDonna.capturar("01_inicio")
        compose.onNodeWithTag("inicio-nuevo-pedido").performScrollTo().performClick()
        esperarTexto("Datos del cliente")
        abrir("Pizzas y productos")
        esperarTexto("Datos del cliente")
        compose.onAllNodesWithText("Menú Donna Luna").assertCountEquals(0)
    }

    @Test
    fun menu_por_categorias_conserva_seleccion_y_confirma_pedido_mixto() {
        editar("Nombre *", "Camila Torres")
        editar("Dirección *", "Calle del Mar 123")
        abrir("Pizzas y productos")
        esperarTexto("Menú Donna Luna")
        fun pulsar(tag: String) {
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(tag))
            compose.onNodeWithTag(tag).performClick()
        }
        pulsar("pizza-agregar-Italiana")
        pulsar("categoria-CAFE")
        pulsar("producto-agregar-Espresso")
        pulsar("categoria-GASEOSA")
        pulsar("producto-agregar-Sprite")
        pulsar("categoria-BATIDO")
        pulsar("producto-agregar-Batido de frutilla")
        pulsar("categoria-JUGO")
        pulsar("producto-agregar-Jugo de piña")
        pulsar("categoria-DONNA")
        pulsar("producto-agregar-Donna de manjar")
        pulsar("categoria-PIZZA")
        abrir("Pedidos y entrega")
        esperarTexto("Entrega y confirmación")
        compose.onNodeWithText("Confirmar pedido").performScrollTo().performClick()
        esperarTexto("Pedido #1001")
        val sesion = requireNotNull((compose.activity.application as DonnaLunaApplication).operativaPrueba).sesion
        val pedido = requireNotNull(sesion.buscarPedido(1001))
        assertEquals(6L, pedido.cantidadProductos)
        assertEquals(1L, pedido.cantidadPizzas)
        assertEquals(setOf("Italiana", "Espresso", "Sprite", "Batido de frutilla", "Jugo de piña", "Donna de manjar"),
            pedido.productos.map { it.nombre }.toSet())
    }

    @Test
    fun controles_catalogo_accesibles_y_reversibles() {
        editar("Nombre *", "Camila Torres")
        editar("Dirección *", "Calle del Mar 123")
        abrir("Pizzas y productos")
        esperarTexto("Menú Donna Luna")
        fun verificar(nombre: String, tagAgregar: String) {
            val tagQuitar = "producto-quitar-$nombre"
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(tagAgregar))
            compose.onNodeWithTag("producto-visual-$nombre").assertExists()
            compose.onNodeWithContentDescription("Quitar una unidad de $nombre").assertIsNotEnabled()
            compose.onNodeWithContentDescription("Agregar una unidad de $nombre").assertIsEnabled().performClick()
            compose.onNodeWithTag(tagQuitar).assertIsEnabled().performClick()
            compose.onNodeWithTag(tagQuitar).assertIsNotEnabled()
        }
        verificar("Italiana", "pizza-agregar-Italiana")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("categoria-DONNA"))
        compose.onNodeWithTag("categoria-DONNA").performClick()
        verificar("Donna de chocolate", "producto-agregar-Donna de chocolate")
    }

    @Test
    fun carrusel_inicio_recorre_seis_especialidades_y_regresa() {
        abrir("Inicio")
        esperarTexto("Una luna. Mil sabores.")
        // La reproducción está activa al entrar; la pausamos para probar los controles manuales.
        compose.onNodeWithTag("inicio-auto").performScrollTo().performClick()
        val nombres = listOf("Margarita", "Cappuccino", "Sprite", "Batido de frutilla", "Jugo de naranja", "Donna de manjar")
        for ((indice, nombre) in nombres.withIndex()) {
            esperarPaginaInicio(indice)
            compose.onAllNodes(hasTestTag("inicio-siguiente")).assertCountEquals(1)
            compose.onNodeWithTag("inicio-producto-$nombre").assertExists()
            compose.onNodeWithTag("inicio-siguiente").performScrollTo().performClick()
        }
        esperarPaginaInicio(0)
        compose.onNodeWithTag("inicio-anterior").performScrollTo().performClick()
        esperarPaginaInicio(5)
        compose.onNodeWithTag("inicio-producto-Donna de manjar").assertExists()
        compose.onNodeWithTag("inicio-nuevo-pedido").performScrollTo().performClick()
        esperarTexto("Datos del cliente")
    }

    private fun esperarPaginaInicio(indice: Int) {
        compose.waitUntil(timeoutMillis = 20_000L) {
            compose.onAllNodes(hasTestTag("inicio-pagina-$indice")).fetchSemanticsNodes().size == 1
        }
    }

    @Test
    fun carrusel_avanza_solo_desde_inicio_y_permite_pausar() {
        abrir("Inicio")
        esperarPaginaInicio(0)
        compose.onNodeWithText("Pausar").assertExists()
        esperarPaginaInicio(1)
        compose.onNodeWithTag("inicio-auto").performScrollTo().performClick()
        compose.onNodeWithText("Reproducir").assertExists()
        compose.onAllNodes(hasTestTag("inicio-siguiente")).assertCountEquals(1)
        compose.onNodeWithTag("inicio-producto-Cappuccino").assertExists()
    }

    @Test
    fun carrusel_pausa_real_reanuda_y_cierra_el_ciclo_automatico() {
        abrir("Inicio")
        esperarPaginaInicio(0)
        compose.onNodeWithTag("inicio-auto").performScrollTo().performClick()
        compose.onNodeWithText("Reproducir").assertExists()
        esperarPaginaInicio(0)
        // Mayor que ambos intervalos: una pausa efectiva no puede avanzar en este lapso.
        android.os.SystemClock.sleep(5200L)
        compose.onNodeWithTag("inicio-pagina-0").assertExists()
        compose.onNodeWithText("Reproducir").assertExists()
        compose.onNodeWithTag("inicio-anterior").performScrollTo().performClick()
        esperarPaginaInicio(5)
        compose.onNodeWithTag("inicio-auto").performScrollTo().performClick()
        esperarPaginaInicio(0)
        compose.onNodeWithText("Pausar").assertExists()
        compose.onAllNodes(hasTestTag("inicio-siguiente")).assertCountEquals(1)
    }

    @Test
    fun imagenes_locales_individuales_para_las_dieciocho_especialidades() {
        val recursos = compose.activity.resources
        val paquete = compose.activity.packageName
        val nombres = listOf("espresso", "cappuccino", "cola", "cola_zero", "fanta", "sprite",
            "batido_frutilla", "batido_chocolate", "batido_vainilla", "batido_platano",
            "jugo_naranja", "jugo_pina", "jugo_mango", "jugo_frutilla",
            "donna_chocolate", "donna_vainilla", "donna_frambuesa", "donna_manjar")
        val ids = nombres.map { recursos.getIdentifier("donna_$it", "drawable", paquete) }
        assertEquals(18, ids.distinct().size)
        ids.forEach { id ->
            org.junit.Assert.assertTrue(id != 0)
            val bitmap = android.graphics.BitmapFactory.decodeResource(recursos, id)
            org.junit.Assert.assertNotNull(bitmap)
            assertEquals(384, bitmap.width)
            assertEquals(384, bitmap.height)
            bitmap.recycle()
        }
    }

    @Test
    fun entrega_notas_invalidas_bloquean_confirmacion_y_permiten_corregir() {
        editar("Nombre *", "Camila Torres")
        editar("Dirección *", "Calle del Mar 123")
        abrir("Pizzas y productos")
        esperarTexto("Menú Donna Luna")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("pizza-agregar-Italiana"))
        compose.onNodeWithTag("pizza-agregar-Italiana").performClick()
        abrir("Pedidos y entrega")
        esperarTexto("Entrega y confirmación")
        editar("Notas para el pedido (opcional)", "x".repeat(301))
        esperarTexto("Las notas admiten hasta 300 caracteres.")
        compose.onNodeWithText("Confirmar pedido").performScrollTo().assertIsNotEnabled()
        val jornada = requireNotNull((compose.activity.application as DonnaLunaApplication).operativaPrueba)
        assertEquals(0, jornada.sesion.consultarResumen().totalPedidos)
        editar("Notas para el pedido (opcional)", "Sin cortar")
        esperarTexto("10/300")
        compose.onNodeWithText("Confirmar pedido").performScrollTo().assertIsEnabled().performClick()
        esperarTexto("Pedido #1001")
        assertEquals(1, jornada.sesion.consultarResumen().totalPedidos)
    }
    @Test
    fun stock_compartido_bloquea_suma_y_se_libera_al_quitar() {
        val jornada = requireNotNull((compose.activity.application as DonnaLunaApplication).operativaPrueba)
        runBlocking {
            jornada.confirmar(SolicitudPedido("Ana Torres", "Calle del Mar 123", "", "",
                mapOf(CatalogoPizzas.hawaiana to 19), "", "Centro"))
        }
        editar("Nombre *", "Camila Torres")
        editar("Dirección *", "Calle del Mar 123")
        abrir("Pizzas y productos")
        esperarTexto("Menú Donna Luna")
        fun buscar(tag: String) = compose.onNode(hasScrollToIndexAction())
            .performScrollToNode(hasTestTag(tag))
        fun pulsar(tag: String) {
            buscar(tag)
            compose.onNodeWithTag(tag).performClick()
        }
        pulsar("pizza-agregar-Hawaiana")
        pulsar("categoria-JUGO")
        buscar("producto-agregar-Jugo de piña")
        compose.onNodeWithTag("producto-agregar-Jugo de piña").assertIsNotEnabled()
        compose.onNodeWithTag("stock-insuficiente-Jugo de piña").assertExists()
        pulsar("categoria-PIZZA")
        pulsar("producto-quitar-Hawaiana")
        pulsar("categoria-JUGO")
        buscar("producto-agregar-Jugo de piña")
        compose.onNodeWithTag("producto-agregar-Jugo de piña").assertIsEnabled().performClick()
        assertEquals(1L, jornada.sesion.estado.value.existencias.getValue("Piña"))
        abrir("Pedidos y entrega")
        esperarTexto("Entrega y confirmación")
        compose.onNodeWithText("Confirmar pedido").performScrollTo().performClick()
        esperarTexto("Pedido #1002")
        assertEquals(0L, jornada.sesion.estado.value.existencias.getValue("Piña"))
    }

}
