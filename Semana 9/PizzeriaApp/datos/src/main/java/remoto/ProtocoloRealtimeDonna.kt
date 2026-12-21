package remoto

import org.json.JSONArray
import org.json.JSONObject

enum class SenalRealtimeDonna { CONECTADO, CAMBIO }
enum class MensajeRealtimeDonna { IGNORAR, UNIDO, CAMBIO, ERROR, HEARTBEAT }

/** Protocolo Phoenix JSON 1.0; los mensajes recibidos nunca se convierten en datos de UI. */
object ProtocoloRealtimeDonna {
    fun mensaje(topic: String, evento: String, ref: String, payload: JSONObject = JSONObject()): String =
        JSONObject().put("topic",topic).put("event",evento).put("ref",ref)
            .put("join_ref",if(topic=="phoenix") JSONObject.NULL else "1")
            .put("payload",payload).toString()

    private fun combinaciones(tablas: Set<String>) =
        tablas.flatMap { tabla -> listOf("INSERT","UPDATE").map { evento -> tabla to evento } }.toSet()

    fun unir(topic: String, tablas: Set<String>, jwt: String): String {
        require(tablas.isNotEmpty() && tablas.all { it in setOf("pedidos","pedido_eventos","notificaciones") })
        require(jwt.isNotBlank())
        val cambios=JSONArray()
        combinaciones(tablas).forEach { (tabla,evento) ->
            cambios.put(JSONObject().put("event",evento).put("schema","public").put("table",tabla))
        }
        val config=JSONObject().put("broadcast",JSONObject().put("ack",false).put("self",false))
            .put("presence",JSONObject().put("enabled",false))
            .put("postgres_changes",cambios).put("private",false)
        return mensaje(topic,"phx_join","1",JSONObject().put("config",config).put("access_token",jwt))
    }

    fun recibir(texto: String, topic: String, tablas: Set<String>, unido: Boolean, heartbeat: String?): MensajeRealtimeDonna =
        runCatching {
            if (texto.length>2_097_152) return@runCatching MensajeRealtimeDonna.ERROR
            val m=JSONObject(texto)
            val evento=m.optString("event")
            val canal=m.optString("topic")
            val p=m.optJSONObject("payload") ?: JSONObject()
            if (canal=="phoenix" && evento=="phx_reply" && heartbeat!=null && m.optString("ref")==heartbeat)
                return@runCatching if (p.optString("status")=="ok") MensajeRealtimeDonna.HEARTBEAT else MensajeRealtimeDonna.ERROR
            if(canal!=topic) return@runCatching MensajeRealtimeDonna.IGNORAR
            if(evento in setOf("phx_error","phx_close") || evento=="system" && p.optString("status")=="error")
                return@runCatching MensajeRealtimeDonna.ERROR
            if(evento=="phx_reply" && m.optString("ref")=="1" && !unido) {
                val lista=p.optJSONObject("response")?.optJSONArray("postgres_changes")
                val recibidos=mutableSetOf<Pair<String,String>>()
                if(lista!=null) for(i in 0 until lista.length()) {
                    val fila=lista.optJSONObject(i) ?: continue
                    if(fila.optString("schema")=="public" && fila.has("id")) recibidos.add(fila.optString("table") to fila.optString("event"))
                }
                return@runCatching if(p.optString("status")=="ok" && recibidos==combinaciones(tablas))
                    MensajeRealtimeDonna.UNIDO else MensajeRealtimeDonna.ERROR
            }
            if(unido && evento=="postgres_changes") {
                val d=p.optJSONObject("data")
                if(d!=null && d.optString("schema")=="public" && d.optString("table") in tablas && d.optString("type") in setOf("INSERT","UPDATE"))
                    return@runCatching MensajeRealtimeDonna.CAMBIO
            }
            MensajeRealtimeDonna.IGNORAR
        }.getOrDefault(MensajeRealtimeDonna.IGNORAR)
}
