package com.donnaluna.pizzeriaapp.ui.remoto

import android.content.Context
import org.json.JSONObject
import remoto.RolDonna

/** Accesos públicos y revocables del APK académico. No se incluye el asset en Release. */
internal class CuentaDemoDonna(val rol: RolDonna, val correo: String, val clave: String)

internal object CuentasDemoDonna {
    fun leer(contexto: Context): List<CuentaDemoDonna> = runCatching {
        val json = contexto.assets.open("cuentas_donna_demo.json").bufferedReader().use { it.readText() }
        val cuentas = JSONObject(json).getJSONArray("cuentas")
        (0 until cuentas.length()).map { i ->
            val c = cuentas.getJSONObject(i)
            CuentaDemoDonna(RolDonna.valueOf(c.getString("rol")), c.getString("correo"), c.getString("clave"))
        }.also {
            require(it.size == 3 && it.map { c -> c.rol }.toSet() == setOf(RolDonna.CLIENTE, RolDonna.PERSONAL, RolDonna.REPARTIDOR))
        }
    }.getOrDefault(emptyList())
}
