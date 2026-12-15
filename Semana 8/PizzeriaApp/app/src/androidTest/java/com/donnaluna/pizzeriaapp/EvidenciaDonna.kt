package com.donnaluna.pizzeriaapp

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Captura únicamente durante la auditoría de entrega, no durante regresiones ordinarias. */
internal object EvidenciaDonna {
    fun capturar(nombre: String) {
        val args = InstrumentationRegistry.getArguments()
        val id = args.getString("evidenciaDonna") ?: return
        val perfil = args.getString("perfilDonna") ?: "normal"
        val tema = args.getString("temaEsperado") ?: "sistema"
        require(id.matches(Regex("[A-Za-z0-9_-]+")) && perfil.matches(Regex("[A-Za-z0-9_-]+")))
        require(nombre.matches(Regex("[A-Za-z0-9_-]+")) && tema.matches(Regex("[A-Za-z0-9_-]+")))
        val inst = InstrumentationRegistry.getInstrumentation()
        inst.waitForIdleSync()
        val carpeta = File(inst.targetContext.filesDir, "evidencia_donna_$id")
        check(carpeta.isDirectory || carpeta.mkdirs())
        val imagen = requireNotNull(inst.uiAutomation.takeScreenshot()) { "No se pudo capturar la pantalla" }
        try {
            File(carpeta, "${perfil}_${tema}_$nombre.png").outputStream().use {
                check(imagen.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { imagen.recycle() }
    }
}
