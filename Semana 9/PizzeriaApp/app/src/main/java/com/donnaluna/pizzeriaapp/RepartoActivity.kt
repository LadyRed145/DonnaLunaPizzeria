package com.donnaluna.pizzeriaapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.donnaluna.pizzeriaapp.ui.pantallas.PantallaGestionOperativa
import persistencia.JornadaOperativa

/** Destino interno que reutiliza la jornada persistente de Application. */
class RepartoActivity : JornadaActivity() {
    internal val monitorWifi by lazy { MonitorWifi(this) }

    override fun onStart() {
        super.onStart()
        monitorWifi.iniciar()
    }

    override fun onStop() {
        monitorWifi.detener()
        super.onStop()
    }

    private val solicitarPermiso = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun configurarAvisos() {
        NotificacionesPedido.crearCanal(this)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            solicitarPermiso.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val ajustes = if (Build.VERSION.SDK_INT >= 26) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            } else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            startActivity(ajustes)
        }
    }

    @Composable
    override fun Contenido(jornada: JornadaOperativa) {
        val wifi by monitorWifi.estado.collectAsState()
        PantallaGestionOperativa(jornada, reparto = true, alVolver = { finish() },
            configurarAvisos = ::configurarAvisos, estadoWifi = MonitorWifi.etiqueta(wifi))
    }
}
