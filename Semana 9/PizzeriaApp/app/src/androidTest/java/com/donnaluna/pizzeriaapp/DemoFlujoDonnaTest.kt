package com.donnaluna.pizzeriaapp

import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import remoto.*
import java.util.UUID

/**
 * Recorrido académico optativo contra las cuentas ficticias reales.
 * No es parte de la matriz ordinaria: crea un pedido de demo y usa existencias ficticias.
 * Cada paso que modifica estado se confirma leyendo la respuesta persistida desde el portal.
 */
@RunWith(AndroidJUnit4::class)
class DemoFlujoDonnaTest {
    @get:Rule val compose = createAndroidComposeRule<AccesoDonnaActivity>()
    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val app get() = inst.targetContext.applicationContext as DonnaLunaApplication
    private val pausa get() = InstrumentationRegistry.getArguments().getString("pausaDemo")?.toLongOrNull()?.coerceIn(0L,15L) ?: 6L
    private val esperaCron get() = InstrumentationRegistry.getArguments().getString("esperaCron")?.toLongOrNull()?.coerceIn(0L,300L) ?: 80L

    private fun etapa(texto: String, captura: String? = null, esperar: Boolean = true) {
        inst.sendStatus(2, Bundle().apply { putString("stream","\nDEMO: $texto\n") })
        compose.waitForIdle()
        captura?.let { EvidenciaDonna.capturar(it) }
        if (esperar) SystemClock.sleep(pausa*1000)
    }
    private fun esperarTexto(texto: String) {
        compose.waitUntil(40_000) { compose.onAllNodesWithText(texto).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun esperarTag(tag: String) {
        compose.waitUntil(40_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun habilitado(matcher: SemanticsMatcher) {
        compose.waitUntil(40_000) {
            runCatching { compose.onNode(matcher).assertIsEnabled(); true }.getOrDefault(false)
        }
    }
    private fun clickTexto(texto: String, scroll: Boolean = false) {
        esperarTexto(texto)
        habilitado(hasText(texto))
        val n=compose.onNodeWithText(texto)
        if(scroll)n.performScrollTo()
        n.performClick()
        compose.waitForIdle()
    }
    private fun clickTag(tag: String, scroll: Boolean = false) {
        esperarTag(tag)
        habilitado(hasTestTag(tag))
        val n=compose.onNodeWithTag(tag)
        if(scroll)n.performScrollTo()
        n.performClick()
        compose.waitForIdle()
    }
    private fun campo(etiqueta: String, valor: String) {
        val n=compose.onNodeWithTag("campo-$etiqueta")
        n.performScrollTo().performTextReplacement(valor)
        compose.activity.runOnUiThread {
            val focus=compose.activity.currentFocus
            if (focus!=null) compose.activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                ?.hideSoftInputFromWindow(focus.windowToken,0)
        }
        compose.waitForIdle()
        SystemClock.sleep(300)
    }
    private fun seleccionar(etiqueta: String, opcion: String, parcial: Boolean = false, card: String? = null) {
        val matcher=hasTestTag("selector-$etiqueta").let { if(card==null) it else it and hasAnyAncestor(hasTestTag(card)) }
        compose.onNode(matcher).performScrollTo().performClick()
        val elegido=compose.onNodeWithText(opcion,substring=parcial)
        if (!runCatching { elegido.assertIsDisplayed(); true }.getOrDefault(false)) elegido.performScrollTo()
        elegido.performClick()
        compose.waitForIdle()
    }
    private fun salirSiHaySesion() {
        compose.waitUntil(45_000) {
            compose.onAllNodesWithTag("portal-salir").fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodesWithText("Bienvenida a Donna Luna").fetchSemanticsNodes().isNotEmpty()
        }
        if(compose.onAllNodesWithTag("portal-salir").fetchSemanticsNodes().isNotEmpty())clickTag("portal-salir",true)
        esperarTexto("Bienvenida a Donna Luna")
    }
    private var demoMostrada=false
    private val accesos=mutableMapOf<RolDonna,Int>()
    private fun acceder(rol: RolDonna): PerfilDonna {
        salirSiHaySesion()
        clickTag("demo-expandir",true)
        if (rol == RolDonna.PERSONAL && !demoMostrada) {
            compose.onNodeWithTag("demo-CLIENTE").performScrollTo()
            etapa("Tres accesos rápidos exclusivos para el evaluador","accesos_demo")
            demoMostrada=true
        }
        clickTag("demo-${rol.name}",true)
        esperarTexto("✦ ${rol.nombre} · Conexión remota")
        habilitado(hasTestTag("portal-salir"))
        val perfil=runBlocking { requireNotNull(app.auth.restaurar()) }
        assertEquals(rol,perfil.rol)
        val n=(accesos[rol] ?: 0)+1
        accesos[rol]=n
        etapa("Acceso real como ${rol.nombre}","acceso_${rol.name.lowercase()}_$n")
        return perfil
    }
    private fun tab(nombre: String) = clickTag("tab-$nombre",true)
    private fun datos(p: PerfilDonna)=runBlocking { app.portal.cargar(p) }
    private fun esperaPedido(p: PerfilDonna, id: UUID, estado: String? = null): PedidoPortal {
        val fin=SystemClock.elapsedRealtime()+40_000
        while(SystemClock.elapsedRealtime()<fin) {
            val v=runBlocking { app.portal.pedidos(p) }.firstOrNull { it.id==id }
            if(v!=null && (estado==null || v.estado==estado))return v
            SystemClock.sleep(500)
        }
        error("No se confirmó el pedido de demostración en el servidor.")
    }
    private fun buscarPedido(p: PedidoPortal) {
        tab("Pedidos")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        campo("Buscar número, cliente o dirección",p.numero.toString())
        val tag="pedido-${p.id}"
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(tag))
        esperarTag(tag)
    }
    private fun dentroPedido(p: PedidoPortal, texto: String) {
        val matcher=hasText(texto) and hasAnyAncestor(hasTestTag("pedido-${p.id}"))
        compose.onNode(matcher).performScrollTo().performClick()
        compose.waitForIdle()
    }
    private fun confirmacionServidor() {
        esperarTexto("Operación confirmada por el servidor.")
        habilitado(hasTestTag("portal-salir"))
    }
    private fun confirmar() {
        clickTexto("Confirmar")
        confirmacionServidor()
    }
    private fun estado(perfil: PerfilDonna,p: PedidoPortal,nuevo: String): PedidoPortal {
        buscarPedido(p)
        dentroPedido(p,nuevo.replace("_"," "))
        confirmar()
        return esperaPedido(perfil,p.id,nuevo)
    }
    private fun abrirDetalle(p: PedidoPortal) {
        buscarPedido(p)
        dentroPedido(p,"Detalle e historial")
        esperarTexto("Historial")
        habilitado(hasText("Cerrar"))
    }

    private fun buscarCliente(c: ClientePortal) {
        tab("Clientes")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        campo("Buscar nombre, teléfono o preferencia",c.nombre)
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("cliente-${c.id}"))
    }
    private fun dentroCliente(c: ClientePortal, texto: String) {
        compose.onNode(hasText(texto) and hasAnyAncestor(hasTestTag("cliente-${c.id}")))
            .performScrollTo().performClick()
        compose.waitForIdle()
    }
    private fun crudCliente(p: PerfilDonna) {
        // Sólo se crea/edita/archiva un registro nuevo, nunca la ficha del cliente de demo.
        val nombre="Cliente Temporal "+UUID.randomUUID().toString().filter(Char::isLetter).take(10).ifBlank { "Prueba" }
        tab("Clientes")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        clickTexto("Registrar cliente",true)
        campo("Nombre*",nombre)
        campo("Dirección*","Calle Ficticia 456")
        campo("Preferencias","Margarita")
        clickTexto("Guardar")
        confirmacionServidor()
        var c=datos(p).clientes.single { it.nombre==nombre }
        buscarCliente(c)
        etapa("CRUD clientes: alta y consulta de registro ficticio","cliente_creado")
        dentroCliente(c,"Editar")
        campo("Preferencias","Margarita sin cebolla")
        clickTexto("Guardar")
        confirmacionServidor()
        c=datos(p).clientes.single { it.id==c.id }
        assertEquals("Margarita sin cebolla",c.preferencias)
        buscarCliente(c)
        etapa("CRUD clientes: preferencias editadas","cliente_editado")
        dentroCliente(c,"Archivar")
        confirmar()
        assertTrue(datos(p).clientes.none { it.id==c.id })
        etapa("CRUD clientes: archivo confirmado de registro temporal","cliente_archivado")
    }
    private fun crearPedido(p: PerfilDonna,c: ClientePortal,nota: String,mostrar: Boolean): PedidoPortal {
        tab("Pedidos")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        clickTexto("Nuevo pedido",true)
        campo("Listo en (minutos)","20")
        campo("Entrega en (minutos)","30")
        if(mostrar) {
            etapa("Preparación 20 min y entrega 30 min, estimaciones independientes","tiempos")
            campo("Entrega en (minutos)","10")
            esperarTexto("La entrega no puede ser anterior a la preparación. Revisa los minutos.")
            etapa("Validación: entrega anterior a preparación rechazada","tiempos_invalidos")
            campo("Entrega en (minutos)","30")
        }
        seleccionar("Cliente",c.nombre)
        seleccionar("Zona","Costa")
        campo("Notas",nota)
        seleccionar("Categoría","PIZZA")
        seleccionar("Producto","Margarita · MEDIANA · CLP",true)
        campo("Cantidad","1")
        clickTexto("Agregar / actualizar producto",true)
        if(mostrar)etapa("Categoría pizza, tamaño mediano, cantidad y cálculo remoto","catalogo")
        clickTexto("Confirmar pedido")
        confirmacionServidor()
        val pedido=datos(p).pedidos.single { it.cliente==c.id && it.notas==nota }
        assertEquals("EN_PREPARACION",pedido.estado)
        assertTrue(FechasPortalDonna.tiemposValidos(pedido.preparacion,pedido.entrega))
        assertTrue(pedido.preparacion.isNotBlank() && pedido.entrega.isNotBlank())
        return pedido
    }

    @Test fun flujo_completo_tres_roles() {
        assumeTrue("Recorrido remoto sólo bajo autorización explícita", InstrumentationRegistry.getArguments().getString("permitirDemoRemota") == "true")
        // El APK de demostración debe coincidir con la configuración provisionada.
        val asset=inst.targetContext.assets.open("cuentas_donna_demo.json").bufferedReader().use { JSONObject(it.readText()) }
        assertEquals(3,asset.getJSONArray("cuentas").length())
        salirSiHaySesion()
        clickTexto("Olvidé mi contraseña",true)
        esperarTexto("Recupera tu contraseña")
        etapa("Recuperación PKCE: pantalla de solicitud; no se envía correo a cuentas ficticias","recuperacion")
        clickTexto("Volver al inicio de sesión",true)
        var personal=acceder(RolDonna.PERSONAL)
        val base=datos(personal)
        val cliente=base.clientes.single { it.nombre=="Cliente EFT Demo" }
        val driver=base.repartidores.single { it.nombre=="Repartidor EFT Demo" }
        check(base.pedidos.none { it.repartidor==driver.id && it.estado in setOf("EN_PREPARACION","LISTO","EN_CAMINO") }) {
            "El repartidor demo ya tiene un pedido activo. Finalízalo antes de repetir la demostración."
        }
        val nota="EFT demo "+UUID.randomUUID().toString().take(8)
        tab("Inicio")
        etapa("Inicio del portal de personal","inicio")
        tab("Clientes")
        campo("Buscar nombre, teléfono o preferencia",cliente.nombre)
        etapa("Clientes: búsqueda y organización por nombre","clientes")
        crudCliente(personal)
        var pedido=crearPedido(personal,cliente,nota,true)
        abrirDetalle(pedido)
        etapa("Pedido #${pedido.numero}: receta, tamaño e historial de creación","detalle")
        clickTexto("Editar pedido")
        campo("Notas",nota+" editado")
        campo("Listo en (minutos)","15")
        campo("Entrega en (minutos)","25")
        clickTexto("Confirmar pedido")
        confirmacionServidor()
        pedido=esperaPedido(personal,pedido.id,"EN_PREPARACION")
        assertEquals(nota+" editado",pedido.notas)
        buscarPedido(pedido)
        seleccionar("Repartidor","Repartidor EFT Demo · Costa",card="pedido-${pedido.id}")
        confirmar()
        pedido=esperaPedido(personal,pedido.id,"EN_PREPARACION")
        assertEquals(driver.id,pedido.repartidor)
        etapa("Pedido editado y asignado al repartidor de demostración","asignado")
        pedido=estado(personal,pedido,"LISTO")
        etapa("Preparación finalizada: estado LISTO confirmado","listo")
        val reparto=acceder(RolDonna.REPARTIDOR)
        pedido=esperaPedido(reparto,pedido.id,"LISTO")
        assertTrue(datos(reparto).clientes.isEmpty())
        pedido=estado(reparto,pedido,"EN_CAMINO")
        etapa("Repartidor autorizado: pedido EN CAMINO","reparto")
        val clientePerfil=acceder(RolDonna.CLIENTE)
        pedido=esperaPedido(clientePerfil,pedido.id,"EN_CAMINO")
        abrirDetalle(pedido)
        etapa("Cliente: consulta de su pedido e historial actualizado","historial_cliente")
        clickTexto("Cerrar")
        tab("Avisos")
        val titulo="Donna Luna · Pedido #${pedido.numero}"
        val avisos=runBlocking { app.portal.avisos(clientePerfil) }
        assertTrue(avisos.any { it.titulo==titulo && it.mensaje.contains("en camino") })
        etapa("Aviso automático de cambio de estado, recibido por el cliente","aviso_camino")
        // Cron real: no inventamos un aviso si el servidor aún no lo ha generado.
        val limite=SystemClock.elapsedRealtime()+esperaCron*1000
        var recordatorio=false
        do {
            recordatorio=runBlocking { app.portal.avisos(clientePerfil) }.any {
                it.titulo=="Tu pedido se acerca" && it.mensaje.contains("Pedido #${pedido.numero}:")
            }
            if(!recordatorio && SystemClock.elapsedRealtime()<limite)SystemClock.sleep(3000)
        } while(!recordatorio && SystemClock.elapsedRealtime()<limite)
        if(recordatorio){
            clickTexto("Actualizar",true)
            esperarTexto("Tu pedido se acerca")
            etapa("Recordatorio automático real de entrega próxima confirmado","recordatorio_real")
        } else etapa("Recordatorio aún no emitido por el cron; consultar la prueba SQL de condiciones y deduplicación.",esperar=false)
        val repartoFinal=acceder(RolDonna.REPARTIDOR)
        pedido=estado(repartoFinal,pedido,"ENTREGADO")
        etapa("Entrega confirmada por el repartidor","entregado")
        // Archivar otro pedido de preparación comprueba el CRUD completo y conserva
        // el historial del pedido entregado para la cuenta de cliente.
        personal=acceder(RolDonna.PERSONAL)
        buscarPedido(esperaPedido(personal,pedido.id,"ENTREGADO"))
        etapa("Personal: pedido entregado, opción Archivar y filtros de gestión","cierre_personal")
        val temporal=crearPedido(personal,cliente,nota+" archivo",false)
        buscarPedido(temporal)
        dentroPedido(temporal,"Archivar")
        confirmar()
        assertTrue(runBlocking { app.portal.pedidos(personal) }.none { it.id==temporal.id })
        etapa("CRUD pedidos: baja lógica de pedido temporal confirmada; se conserva el entregado.","pedido_archivado")
        val clienteFinal=acceder(RolDonna.CLIENTE)
        pedido=esperaPedido(clienteFinal,pedido.id,"ENTREGADO")
        abrirDetalle(pedido)
        etapa("Cliente: historial final de la entrega","historial_final")
        clickTexto("Cerrar")
        tab("Avisos")
        val entregado=runBlocking { app.portal.avisos(clienteFinal) }.firstOrNull { it.titulo==titulo && it.mensaje.contains("fue entregado") }
        assertNotNull(entregado)
        etapa("Aviso de entrega y promociones cuando están vigentes","avisos_final")
        // La Activity pasa realmente al segundo plano antes de pedir al JobScheduler
        // la ejecución puntual. No se afirma que sea una entrega periódica espontánea.
        if (AvisosPortalJob.permitido(app)) {
            fun shell(cmd: String): String = ParcelFileDescriptor.AutoCloseInputStream(inst.uiAutomation.executeShellCommand(cmd)).use { it.readBytes().toString(Charsets.UTF_8) }
            clickTexto("Activar avisos del dispositivo",true)
            shell("input keyevent KEYCODE_HOME")
            SystemClock.sleep(1200)
            shell("cmd jobscheduler run -f com.donnaluna.pizzeriaapp 91201")
            val manager=requireNotNull(app.getSystemService(android.app.NotificationManager::class.java))
            val tag="donna:"+requireNotNull(entregado).id
            val fin=SystemClock.elapsedRealtime()+15_000
            while(manager.activeNotifications.none { it.tag==tag } && SystemClock.elapsedRealtime()<fin)SystemClock.sleep(300)
            if(manager.activeNotifications.any { it.tag==tag }) {
                inst.sendStatus(2,Bundle().apply { putString("stream","\nDEMO: notificación Android real comprobada tras mover la Activity al segundo plano y ejecutar el JobScheduler.\n") })
                val lista=shell("cmd notification list")
                if(lista.isNotBlank() && lista.lineSequence().filter(String::isNotBlank).all { it.contains("com.donnaluna.pizzeriaapp") }) {
                    shell("cmd statusbar expand-notifications")
                    SystemClock.sleep(1800)
                    EvidenciaDonna.capturar("aviso_android")
                    SystemClock.sleep(pausa*1000)
                    shell("cmd statusbar collapse")
                }
            } else inst.sendStatus(2,Bundle().apply { putString("stream","\nDEMO: aviso Android no visible en la comprobación puntual; revisar permisos/canal.\n") })
        }
        inst.sendStatus(2,Bundle().apply {
            putString("stream","\nDEMO CONFIRMADO: pedido #${pedido.numero}, tres roles, CRUD real de clientes y pedidos, historial y avisos. Próxima entrega: ${if(recordatorio) "confirmada" else "pendiente de cron"} .\n")
        })
    }
}
