package com.donnaluna.pizzeriaapp.ui.remoto

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import remoto.*
import java.io.IOException
import java.util.UUID

internal enum class FaseAcceso { LOGIN, RECUPERAR, ESPERAR_ENLACE, NUEVA }

/** Coordina sesión, consultas, mutaciones y seguimiento; la UI no accede a REST directamente. */
internal class PortalDonnaViewModel(private val auth: AutenticacionDonna, private val portal: PortalDonna) : ViewModel() {
    var perfil by mutableStateOf<PerfilDonna?>(null)
        private set
    var datos by mutableStateOf(DatosPortal())
        private set
    var fase by mutableStateOf(FaseAcceso.LOGIN)
        private set
    var ocupado by mutableStateOf(false)
        private set
    var mensaje by mutableStateOf("")
        private set
    var detalle by mutableStateOf<DetallePortal?>(null)
        private set
    var pedidoDetalle by mutableStateOf<UUID?>(null)
        private set
    var seguimientoConError by mutableStateOf(false)
        private set
    private var versionSolicitud=0L
    private var versionSeguimiento=0L
    var enTiempoReal by mutableStateOf(false)
        private set

    init { lanzar { perfil = auth.restaurar(); perfil?.let { datos = portal.cargar(it) } } }

    private fun lanzar(accion: suspend () -> Unit) {
        if (ocupado) return
        ocupado = true
        versionSolicitud++
        mensaje = ""
        viewModelScope.launch {
            try { accion() } catch (cancelada: CancellationException) { throw cancelada }
            catch (_: SesionNoAutorizadaDonna) { invalidarSesion() }
            catch (e: FalloServidorDonna) {
                mensaje = when (e.codigoNegocio) {
                    "REVISION_DESACTUALIZADA" -> "Otro usuario actualizó el registro. Revisa los datos nuevos."
                    "STOCK_INSUFICIENTE" -> "No hay existencias suficientes."
                    "REPARTIDOR_NO_DISPONIBLE" -> "El repartidor ya está ocupado."
                    "CLIENTE_CON_PEDIDOS_ACTIVOS" -> "El cliente tiene pedidos activos."
                    "SIN_REPARTIDOR" -> "No hay repartidor disponible."
                    else -> when {
                        e.codigoSql == "23505" -> "El registro ya existe o está archivado. Actualiza los datos; solicita ayuda al personal si es tu perfil."
                        e.codigoSql in setOf("23502","23503","23514","22001","22007","22P02") -> "Los datos no cumplen las reglas del servidor. Revísalos e intenta nuevamente."
                        else -> when(e.codigoHttp) {
                        400,401,403 -> if (perfil == null) "No fue posible verificar las credenciales o el enlace. Revísalos." else "Operación rechazada. Revisa los datos o tu acceso."
                        429 -> "Demasiados intentos. Espera antes de volver a intentar."
                        else -> "El servicio remoto no está disponible. Intenta nuevamente."
                        }
                    }
                }
            } catch (_: IOException) { mensaje = "No se pudo comunicar con el servidor. Revisa tu conexión." }
            catch (_: Exception) { mensaje = "No se pudo completar la acción. Actualiza o inicia sesión nuevamente." }
            finally { ocupado = false }
        }
    }
    private suspend fun invalidarSesion() {
        perfil=null;datos=DatosPortal();detalle=null;pedidoDetalle=null;fase=FaseAcceso.LOGIN
        mensaje="Esta sesión ya no está autorizada. Inicia sesión nuevamente."
        try { auth.descartarSesion() }
        catch(c: CancellationException) { throw c }
        catch(_: Exception) { /* no restaurar información privada en la interfaz */ }
    }
    fun restaurar() = lanzar { perfil = auth.restaurar(); perfil?.let { datos = portal.cargar(it) } }
    fun ingresar(correo: String, clave: String) = lanzar {
        perfil = auth.ingresar(correo,clave)
        perfil?.let { datos = portal.cargar(it) }
    }
    fun cambiarFase(nueva: FaseAcceso) {
        if (ocupado) return
        if (nueva==FaseAcceso.LOGIN && fase!=FaseAcceso.LOGIN)
            lanzar { auth.cancelarRecuperacion(); fase=nueva }
        else { fase=nueva; mensaje="" }
    }
    fun enviarEnlace(correo: String) = lanzar {
        auth.solicitarRecuperacion(correo); fase=FaseAcceso.ESPERAR_ENLACE
        mensaje="Si la cuenta está autorizada, recibirás un enlace. Ábrelo en este mismo dispositivo."
    }
    fun recibirEnlace(codigo: String) = lanzar {
        auth.comprobarEnlace(codigo)
        perfil=null; datos=DatosPortal(); detalle=null; pedidoDetalle=null
        fase=FaseAcceso.NUEVA
        mensaje="Enlace confirmado. Elige tu nueva contraseña."
    }
    fun nuevaClave(clave: String) = lanzar { auth.cambiarClave(clave); fase=FaseAcceso.LOGIN; mensaje="Contraseña actualizada. Inicia sesión con tu nueva clave." }
    fun salir() = lanzar {
        // Eliminar inmediatamente los datos visibles incluso si falla el logout remoto.
        perfil=null; datos=DatosPortal(); detalle=null; pedidoDetalle=null; fase=FaseAcceso.LOGIN
        auth.cerrar()
        mensaje="Sesión cerrada."
    }
    fun actualizar() = lanzar { perfil?.let { datos=portal.cargar(it) } }
    /**
     * Un observador por vista visible; combina señales en una sola lectura.
     * Si Realtime no confirma la suscripción, REST continúa automáticamente.
     */
    suspend fun seguir(vista: String) = coroutineScope {
        val p=perfil ?: return@coroutineScope
        if(PoliticaSeguimientoDonna.tablas(vista).isEmpty()) return@coroutineScope
        val version=++versionSeguimiento
        val senales=Channel<Unit>(Channel.CONFLATED)
        enTiempoReal=false
        val conexion=launch {
            var fallos=0
            while(perfil==p) {
                try {
                    portal.observar(p,vista).collect { senal ->
                        if(version!=versionSeguimiento) return@collect
                        if(senal==SenalRealtimeDonna.CONECTADO) { enTiempoReal=true;fallos=0 }
                        senales.trySend(Unit)
                    }
                } catch(c: CancellationException) { throw c }
                catch(_: Exception) { /* REST sigue disponible sin el canal */ }
                finally {
                    if(version==versionSeguimiento) enTiempoReal=false
                    senales.trySend(Unit)
                }
                delay(PoliticaSeguimientoDonna.reconexion(fallos++))
            }
        }
        try {
            var fallos=0
            // Conciliar de inmediato al volver a una pantalla, no esperar cinco segundos.
            while(perfil==p && version==versionSeguimiento) {
                sincronizarSeguimiento(vista,forzarDetalle=true)
                fallos=if(seguimientoConError) (fallos+1).coerceAtMost(3) else 0
                if(fallos>0) delay(PoliticaSeguimientoDonna.intervalo(false,fallos-1))
                else withTimeoutOrNull(PoliticaSeguimientoDonna.intervalo(enTiempoReal)) { senales.receive() }
                delay(250) // ráfagas de cambios de pedido+evento → una consulta
                while(senales.tryReceive().isSuccess) { /* descartar duplicados */ }
            }
        } finally {
            conexion.cancel()
            senales.close()
            if(version==versionSeguimiento) enTiempoReal=false
        }
    }
    /** Sólo consulta la vista activa; no refresca el catálogo ni repite mutaciones. */
    suspend fun sincronizarSeguimiento(vista: String, forzarDetalle: Boolean = false) {
        val p=perfil ?: return
        if(ocupado || vista !in listOf("Pedidos","Avisos")) return
        val version=versionSolicitud
        try {
            if(vista=="Pedidos") {
                val nuevos=portal.pedidos(p)
                if(version==versionSolicitud && perfil==p && !ocupado) {
                    val id=pedidoDetalle
                    val anterior=datos.pedidos.firstOrNull { it.id==id }
                    val actual=nuevos.firstOrNull { it.id==id }
                    // No avanzar la lista si falla el detalle: la próxima consulta debe reintentar.
                    val actualizado=if(id!=null && actual!=null && (anterior!=actual || forzarDetalle)) portal.detalle(p,id) else null
                    if(version==versionSolicitud && perfil==p && !ocupado) {
                        datos=datos.copy(pedidos=nuevos)
                        if(id!=null && pedidoDetalle==id) {
                            if(actual==null) cerrarDetalle()
                            else if(actualizado!=null) detalle=actualizado
                        }
                    }
                }
            } else {
                val nuevos=portal.avisos(p)
                if(version==versionSolicitud && perfil==p && !ocupado) datos=datos.copy(avisos=nuevos)
            }
            if(version==versionSolicitud && perfil==p && !ocupado) seguimientoConError=false
        } catch(c: CancellationException) { throw c }
        catch(_: SesionNoAutorizadaDonna) {
            if(version==versionSolicitud && perfil==p && !ocupado) invalidarSesion()
        }
        catch(_: Exception) {
            if(version==versionSolicitud && perfil==p && !ocupado) seguimientoConError=true
        }
    }
    fun verDetalle(id: UUID) = lanzar {
        val p=perfil ?: return@lanzar
        detalle=null; pedidoDetalle=null
        detalle=portal.detalle(p,id); pedidoDetalle=id
    }
    fun cerrarDetalle() { detalle=null; pedidoDetalle=null }

    fun guardarCliente(c: BorradorCliente, anterior: ClientePortal?) = mutar { portal.guardarCliente(it,c,anterior) }
    fun archivarCliente(c: ClientePortal) = mutar { portal.archivarCliente(it,c) }
    fun guardarPedido(p: BorradorPedido, anterior: PedidoPortal?) = mutar { portal.guardarPedido(it,p,anterior) }
    fun estado(p: PedidoPortal,nuevo: String) = mutar { portal.estado(it,p,nuevo) }
    fun asignar(p: PedidoPortal,id: UUID?) = mutar { portal.asignar(it,p,id) }
    fun archivarPedido(p: PedidoPortal) = mutar { portal.archivarPedido(it,p) }
    fun leer(a: AvisoPortal) = mutar { portal.leerAviso(it,a) }
    fun reintentar(id: UUID) = mutar { portal.reintentar(it,id) }

    private fun mutar(accion: suspend (PerfilDonna) -> String) = lanzar {
        val p=perfil ?: return@lanzar
        try {
            val respuesta=org.json.JSONObject(accion(p))
            mensaje=if(respuesta.optString("estado")=="RECHAZADO")
                "Pedido registrado como rechazado. Revisa existencias o el motivo del rechazo."
            else "Operación confirmada por el servidor."
        }
        finally {
            // Incluso ante timeout, volver a consultar la bitácora para mostrar el reintento seguro.
            try { datos=portal.cargar(p) }
            catch (cancelada: CancellationException) { throw cancelada }
            catch (_: Exception) { mensaje="Actualiza los datos antes de continuar." }
            detalle=null; pedidoDetalle=null
        }
    }
}
