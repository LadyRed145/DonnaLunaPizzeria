package com.donnaluna.pizzeriaapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import remoto.AutenticacionDonna
import remoto.FalloServidorDonna
import java.util.UUID
import android.content.Intent
import android.net.Uri
import remoto.RecuperacionPkceDonna
import android.content.ComponentName

@RunWith(AndroidJUnit4::class)
class AccesoPortalDonnaTest {
    @Test fun launcher_remoto_y_jornada_anterior_no_exportada() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(ctx.packageName)
        val destino=ctx.packageManager.resolveActivity(intent,0)
        assertEquals(AccesoDonnaActivity::class.java.name,destino?.activityInfo?.name)
        val info=ctx.packageManager.getActivityInfo(ComponentName(ctx,MainActivity::class.java),0)
        assertFalse(info.exported)
    }
    @Test fun pkce_s256_vector_rfc_y_destino_registrado() {
        val verificador="dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", RecuperacionPkceDonna.desafio(verificador))
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val i=Intent(Intent.ACTION_VIEW,Uri.parse(RecuperacionPkceDonna.REDIRECT+"?code=12345678"))
            .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(ctx.packageName)
        assertEquals(AccesoDonnaActivity::class.java.name,ctx.packageManager.resolveActivity(i,0)?.activityInfo?.name)
    }
    @Test fun servicio_background_solo_acepta_enlace_del_sistema() {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val info=ctx.packageManager.getServiceInfo(ComponentName(ctx,AvisosPortalJob::class.java),0)
        assertEquals("android.permission.BIND_JOB_SERVICE",info.permission)
    }
    @Test fun servidor_rechaza_credenciales_inexistentes() = runBlocking {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        try {
            AutenticacionDonna(ctx).ingresar("no-existe-${UUID.randomUUID()}@example.invalid","DonnaNoExiste123!")
            fail("El servidor aceptó credenciales inexistentes")
        } catch(e: FalloServidorDonna) { assertTrue(e.codigoHttp in listOf(400,401,403)) }
    }
}
