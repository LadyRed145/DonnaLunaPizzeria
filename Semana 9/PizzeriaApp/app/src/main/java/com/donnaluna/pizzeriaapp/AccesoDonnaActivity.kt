package com.donnaluna.pizzeriaapp

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.donnaluna.pizzeriaapp.ui.remoto.PortalDonnaPantalla
import com.donnaluna.pizzeriaapp.ui.theme.DonnaLunaTheme
import remoto.PerfilDonna
import remoto.RecuperacionPkceDonna

/** Entrada pública de la EFT: la jornada anterior queda como regresión interna, no como bypass. */
class AccesoDonnaActivity : ComponentActivity() {
    private var ultimoPerfil: PerfilDonna?=null
    private var portalVisible by mutableStateOf(false)

    override fun onResume() { super.onResume(); portalVisible=true }
    override fun onPause() { portalVisible=false; super.onPause() }
    private var codigoRecuperacion by mutableStateOf<String?>(null)

    private fun recibirEnlace(intent: Intent) {
        if (intent.action != Intent.ACTION_VIEW) return
        codigoRecuperacion=RecuperacionPkceDonna.codigoDeEnlace(intent.dataString)
        // Nunca conservar el código dentro de la Intent ni imprimirlo en logs.
        setIntent(Intent(this, AccesoDonnaActivity::class.java))
        if(codigoRecuperacion==null) Toast.makeText(this,"Enlace inválido o expirado. Solicita otro desde Donna Luna.",Toast.LENGTH_LONG).show()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        recibirEnlace(intent)
    }
    private val permiso=registerForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if(concedido && ultimoPerfil!=null) {
            AvisosPortalJob.programar(this,true)
            Toast.makeText(this,"Avisos activados",Toast.LENGTH_SHORT).show()
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        recibirEnlace(intent)
        val app=application as DonnaLunaApplication
        setContent { DonnaLunaTheme { PortalDonnaPantalla(app.auth,app.portal,
            onSesion={p->
                val anterior=ultimoPerfil
                ultimoPerfil=p
                if(p==null) AvisosPortalJob.cancelar(this)
                else if(anterior!=p) AvisosPortalJob.programar(this,true)
            },
            onActivarAvisos={
                if(AvisosPortalJob.permitido(this)) {
                    AvisosPortalJob.programar(this,true)
                    Toast.makeText(this,"Avisos activados",Toast.LENGTH_SHORT).show()
                } else if(Build.VERSION.SDK_INT>=33) permiso.launch(Manifest.permission.POST_NOTIFICATIONS)
                else Toast.makeText(this,"Activa las notificaciones en ajustes del sistema",Toast.LENGTH_LONG).show()
            }, codigoRecuperacion=codigoRecuperacion, onConsumirEnlace={codigoRecuperacion=null}, portalVisible=portalVisible) } }
    }
}
