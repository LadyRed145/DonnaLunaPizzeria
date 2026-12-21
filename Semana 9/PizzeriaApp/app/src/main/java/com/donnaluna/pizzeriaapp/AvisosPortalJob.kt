package com.donnaluna.pizzeriaapp

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import remoto.FalloServidorDonna

/** Consulta duradera con red; nunca un servicio en bucle ni un temporizador exacto. */
class AvisosPortalJob : JobService() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
    private val trabajos=mutableMapOf<Int,Job>()
    override fun onStartJob(params: JobParameters): Boolean {
        trabajos[params.jobId]=scope.launch {
            var reintentar=false
            try { sincronizar() }
            catch(c: CancellationException){throw c}
            catch(_: remoto.SesionNoAutorizadaDonna){reintentar=false}
            catch(e: FalloServidorDonna){reintentar=e.codigoHttp>=500||e.codigoHttp==429}
            catch(_:Exception){reintentar=true}
            finally {
                if(isActive) jobFinished(params,reintentar)
                trabajos.remove(params.jobId)
            }
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean {
        trabajos.remove(params.jobId)?.cancel()
        return true
    }
    override fun onDestroy(){scope.cancel();super.onDestroy()}

    private suspend fun sincronizar() = serial.withLock {
        if(!permitido(this)) return@withLock
        val app=application as DonnaLunaApplication
        val perfil=app.auth.restaurar() ?: return@withLock
        val avisos=app.portal.avisosNoLeidos(perfil).filterNot{it.leido}
        app.auth.sesion(perfil) // No entregar datos de una sesión revocada/cambiada.
        if(!permitido(this)) return@withLock
        val prefs=getSharedPreferences("avisos_portal_donna",MODE_PRIVATE)
        val clave=perfil.id.toString()
        val ids=avisos.mapTo(hashSetOf()) { it.id.toString() }
        val vistos=prefs.getStringSet(clave,emptySet()).orEmpty().filterTo(mutableSetOf()) { it in ids }
        val manager=requireNotNull(getSystemService(NotificationManager::class.java))
        if(Build.VERSION.SDK_INT>=26) {
            manager.createNotificationChannel(NotificationChannel(CANAL,"Pedidos y promociones",NotificationManager.IMPORTANCE_DEFAULT))
            if(manager.getNotificationChannel(CANAL)?.importance==NotificationManager.IMPORTANCE_NONE) return@withLock
        }
        val abrir=PendingIntent.getActivity(this,0,Intent(this,AccesoDonnaActivity::class.java),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        for(a in avisos.filter{it.id.toString() !in vistos}) {
            ensureActiveCompat()
            val n=NotificationCompat.Builder(this,CANAL).setSmallIcon(R.drawable.ic_aviso_pedido)
                .setContentTitle("Donna Luna Pizzería").setContentText("Tienes un nuevo aviso. Abre la aplicación para consultarlo.")
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(abrir).setAutoCancel(true).setOnlyAlertOnce(true).build()
            // Una misma etiqueta reemplaza el aviso previo incluso si la app se detiene antes del guardado.
            if(Build.VERSION.SDK_INT>=33 && ContextCompat.checkSelfPermission(this,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) return@withLock
            manager.notify("donna:"+a.id,1,n)
            vistos.add(a.id.toString())
        }
        withContext(Dispatchers.IO) { prefs.edit().putStringSet(clave,vistos).commit() }
        Unit
    }
    private suspend fun ensureActiveCompat(){currentCoroutineContext().ensureActive()}

    companion object {
        private const val CANAL="donna_portal_avisos"
        const val PERIODICO=91201
        const val INMEDIATO=91202
        private val serial=Mutex()
        fun permitido(c:Context):Boolean = NotificationManagerCompat.from(c).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT<33||ContextCompat.checkSelfPermission(c,Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
        fun programar(c:Context,inmediato:Boolean=false) {
            if(!permitido(c)) return
            val s=requireNotNull(c.getSystemService(JobScheduler::class.java))
            val clase=ComponentName(c,AvisosPortalJob::class.java)
            if(s.allPendingJobs.none{it.id==PERIODICO}) s.schedule(JobInfo.Builder(PERIODICO,clase)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15*60*1000L).setPersisted(true).build())
            if(inmediato && s.allPendingJobs.none{it.id==INMEDIATO}) s.schedule(JobInfo.Builder(INMEDIATO,clase)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build())
        }
        fun cancelar(c:Context) {
            requireNotNull(c.getSystemService(JobScheduler::class.java)).apply{cancel(PERIODICO);cancel(INMEDIATO)}
            // Sólo el canal remoto; conservar otras notificaciones de la aplicación.
            val m=requireNotNull(c.getSystemService(NotificationManager::class.java))
            m.activeNotifications.filter{it.tag?.startsWith("donna:")==true}.forEach{m.cancel(it.tag,it.id)}
        }
    }
}
