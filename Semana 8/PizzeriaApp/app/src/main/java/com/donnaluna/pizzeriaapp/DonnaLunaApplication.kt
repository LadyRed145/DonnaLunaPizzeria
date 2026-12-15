package com.donnaluna.pizzeriaapp

import android.app.Application
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import persistencia.AlmacenSesionRoom
import persistencia.DonnaBaseDatos
import persistencia.JornadaOperativa
import persistencia.JornadaRoom

/** Contenedor por proceso; la primera lectura se realiza fuera del hilo principal. */
class DonnaLunaApplication : Application() {
    private val base by lazy { DonnaBaseDatos.abrir(this) }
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
