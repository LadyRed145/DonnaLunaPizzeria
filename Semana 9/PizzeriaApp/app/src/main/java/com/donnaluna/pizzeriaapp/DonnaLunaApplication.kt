package com.donnaluna.pizzeriaapp

import android.app.Application
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import persistencia.AlmacenSesionRoom
import persistencia.DonnaBaseDatos
import persistencia.JornadaOperativa
import persistencia.JornadaRoom
import remoto.AutenticacionDonna
import remoto.PortalDonna
import remoto.ClienteSupabaseDonna
import remoto.OperacionesRemotasRoom
import remoto.RepositorioDonnaRemoto

/** Contenedor por proceso; la primera lectura se realiza fuera del hilo principal. */
class DonnaLunaApplication : Application() {
    private val base by lazy { DonnaBaseDatos.abrir(this) }
    // El adaptador remoto se inicializa sólo cuando se utiliza; la jornada local sigue intacta.
    private val operacionesRemotas by lazy { OperacionesRemotasRoom.abrir(this) }
    internal val remoto by lazy { RepositorioDonnaRemoto(ClienteSupabaseDonna(), operacionesRemotas.operaciones()) }
    internal val auth by lazy { AutenticacionDonna(this) }
    internal val portal by lazy { PortalDonna(auth, remoto) }
    private val mutex = Mutex()
    private var operativa: JornadaOperativa? = null
    internal var operativaPrueba: JornadaOperativa? = null

    internal suspend fun obtenerJornada(): JornadaOperativa = mutex.withLock {
        operativaPrueba ?: operativa ?: JornadaOperativa.abrir(
            JornadaRoom(AlmacenSesionRoom(base.sesionDao()), ampliarCatalogo = true),
            alGuardar = { ContratoPedidos.notificar(this) },
            alAvanzar = { avance -> ServicioAvisosPedido.solicitar(this, avance) }).also { operativa = it }
    }
}
