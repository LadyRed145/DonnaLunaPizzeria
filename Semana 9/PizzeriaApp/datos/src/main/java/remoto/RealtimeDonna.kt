package remoto

import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

/** Un socket por vista visible. Sólo se propagan señales sin información privada. */
internal object RealtimeDonna {
    private val cliente by lazy {
        OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .connectTimeout(10,TimeUnit.SECONDS).pingInterval(20,TimeUnit.SECONDS).build()
    }

    fun observar(tablas: Set<String>, sesion: suspend () -> SesionSupabaseDonna): Flow<SenalRealtimeDonna> = callbackFlow {
        require(tablas.isNotEmpty())
        val tokenInicial=sesion().accessToken
        val topic="realtime:donna-"+UUID.randomUUID()
        val unido=AtomicBoolean(false)
        val confirmacion=CompletableDeferred<Unit>()
        val heartbeat=AtomicReference<String?>(null)
        val url=ConfiguracionDonnaRemota.URL.replaceFirst("https://","wss://")+
            "/realtime/v1/websocket?apikey="+ConfiguracionDonnaRemota.CLAVE_PUBLICABLE+"&vsn=1.0.0"
        val request=Request.Builder().url(url).build()
        val socket=cliente.newWebSocket(request,object:WebSocketListener(){
            override fun onOpen(webSocket: WebSocket,response: Response) {
                if(!webSocket.send(ProtocoloRealtimeDonna.unir(topic,tablas,tokenInicial))) close(IOException("Realtime no disponible"))
            }
            override fun onMessage(webSocket: WebSocket,text: String) {
                when(ProtocoloRealtimeDonna.recibir(text,topic,tablas,unido.get(),heartbeat.get())) {
                    MensajeRealtimeDonna.UNIDO -> {
                        unido.set(true)
                        confirmacion.complete(Unit)
                        trySend(SenalRealtimeDonna.CONECTADO)
                    }
                    MensajeRealtimeDonna.CAMBIO -> trySend(SenalRealtimeDonna.CAMBIO)
                    MensajeRealtimeDonna.HEARTBEAT -> heartbeat.set(null)
                    MensajeRealtimeDonna.ERROR -> close(IOException("Canal no disponible"))
                    MensajeRealtimeDonna.IGNORAR -> Unit
                }
            }
            override fun onClosing(webSocket: WebSocket,code: Int,reason: String) {
                webSocket.close(1000,null)
                close(IOException("Canal desconectado"))
            }
            override fun onClosed(webSocket: WebSocket,code: Int,reason: String) { close() }
            override fun onFailure(webSocket: WebSocket,t: Throwable,response: Response?) {
                close(IOException("Conexión Realtime no disponible"))
            }
        })
        val vigilancia=launch {
            if(withTimeoutOrNull(10_000){confirmacion.await()}==null) {
                close(IOException("Sin confirmación del canal"));return@launch
            }
            var ref=2L
            var ciclos=0
            var jwt=tokenInicial
            while(true) {
                delay(20_000)
                if(heartbeat.get()!=null) { close(IOException("Heartbeat sin respuesta"));return@launch }
                val id=(ref++).toString()
                heartbeat.set(id)
                if(!socket.send(ProtocoloRealtimeDonna.mensaje("phoenix","heartbeat",id))) {
                    close(IOException("Heartbeat no enviado"));return@launch
                }
                // Renovación/validación de perfil cada cuatro minutos; REST también valida en cada conciliación.
                if(++ciclos%12==0) {
                    val actual=sesion().accessToken
                    if(actual!=jwt) {
                        jwt=actual
                        if(!socket.send(ProtocoloRealtimeDonna.mensaje(topic,"access_token",(ref++).toString(),JSONObject().put("access_token",jwt)))) {
                            close(IOException("Token no renovado"));return@launch
                        }
                    }
                }
            }
        }
        awaitClose { vigilancia.cancel();socket.cancel() }
    }
}
