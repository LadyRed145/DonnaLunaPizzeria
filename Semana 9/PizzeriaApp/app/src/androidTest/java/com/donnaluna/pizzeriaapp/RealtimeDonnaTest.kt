package com.donnaluna.pizzeriaapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONArray
import org.json.JSONObject
import remoto.MensajeRealtimeDonna
import remoto.ProtocoloRealtimeDonna

@RunWith(AndroidJUnit4::class)
class RealtimeDonnaTest {
    private val topic="realtime:donna-test"
    private val tablas=setOf("pedidos","pedido_eventos")
    private fun respuesta(unida:Boolean=true): JSONObject {
        val lista=JSONArray()
        if(unida) tablas.forEach { t -> listOf("INSERT","UPDATE").forEach { e ->
            lista.put(JSONObject().put("id",lista.length()+1).put("schema","public").put("event",e).put("table",t))
        } }
        return JSONObject().put("status","ok").put("response",JSONObject().put("postgres_changes",lista))
    }
    private fun recibir(evento:String,datos:JSONObject,canal:String=topic,ref:String="1",unido:Boolean=true,heartbeat:String?=null) =
        ProtocoloRealtimeDonna.recibir(ProtocoloRealtimeDonna.mensaje(canal,evento,ref,datos),topic,tablas,unido,heartbeat)
    @Test fun join_autenticado_con_tablas_y_eventos_limitados() {
        val join=JSONObject(ProtocoloRealtimeDonna.unir(topic,tablas,"JWT_FICTICIO"))
        assertEquals("phx_join",join.getString("event"))
        val p=join.getJSONObject("payload")
        assertEquals("JWT_FICTICIO",p.getString("access_token"))
        val cambios=p.getJSONObject("config").getJSONArray("postgres_changes")
        assertEquals(4,cambios.length())
        for(i in 0 until cambios.length()) {
            val c=cambios.getJSONObject(i)
            assertTrue(c.getString("table") in tablas)
            assertTrue(c.getString("event") in setOf("INSERT","UPDATE"))
        }
    }
    @Test fun solo_ack_completo_activa_realtime() {
        assertEquals(MensajeRealtimeDonna.UNIDO,recibir("phx_reply",respuesta(),unido=false))
        assertEquals(MensajeRealtimeDonna.ERROR,recibir("phx_reply",respuesta(false),unido=false))
        assertEquals(MensajeRealtimeDonna.IGNORAR,recibir("phx_reply",respuesta(),ref="2",unido=false))
    }
    @Test fun eventos_validos_son_senales_y_no_filas() {
        val d=JSONObject().put("schema","public").put("table","pedidos").put("type","UPDATE")
            .put("record",JSONObject().put("dato","no se consume"))
        val p=JSONObject().put("data",d)
        assertEquals(MensajeRealtimeDonna.CAMBIO,recibir("postgres_changes",p))
        assertEquals(MensajeRealtimeDonna.IGNORAR,recibir("postgres_changes",p,unido=false))
        assertEquals(MensajeRealtimeDonna.IGNORAR,recibir("postgres_changes",p,canal="realtime:otro"))
    }
    @Test fun ignora_tablas_y_borrados_no_suscritos() {
        val d=JSONObject().put("schema","public").put("table","notificaciones").put("type","UPDATE")
        val p=JSONObject().put("data",d)
        assertEquals(MensajeRealtimeDonna.IGNORAR,recibir("postgres_changes",p))
        d.put("table","pedidos").put("type","DELETE")
        assertEquals(MensajeRealtimeDonna.IGNORAR,recibir("postgres_changes",p))
        d.put("type","UPDATE").put("schema","private")
        assertEquals(MensajeRealtimeDonna.IGNORAR,recibir("postgres_changes",p))
    }
    @Test fun heartbeat_y_errores_del_canal() {
        assertEquals(MensajeRealtimeDonna.HEARTBEAT,recibir("phx_reply",JSONObject().put("status","ok"),"phoenix","7",heartbeat="7"))
        assertEquals(MensajeRealtimeDonna.IGNORAR,recibir("phx_reply",JSONObject().put("status","ok"),"phoenix","8",heartbeat="7"))
        assertEquals(MensajeRealtimeDonna.ERROR,recibir("phx_error",JSONObject()))
        assertEquals(MensajeRealtimeDonna.ERROR,recibir("system",JSONObject().put("status","error")))
    }
}
