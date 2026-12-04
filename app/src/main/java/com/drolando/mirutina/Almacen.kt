package com.drolando.mirutina

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Guarda todo en un archivo privado del celular. */
class Almacen(private val context: Context) {
    private val archivo = AtomicFile(File(context.filesDir, "rutina.json"))
    private val reloj = context.getSharedPreferences("reloj", Context.MODE_PRIVATE)

    fun ahora(): Ahora {
        val arranque = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        val interno = SystemClock.elapsedRealtime()
        val antes = if (reloj.contains("hora")) {
            Ahora(reloj.getLong("hora", 0), reloj.getLong("reloj", 0), reloj.getInt("arranque", 0))
        } else null
        val hora = Reglas.horaCoherente(System.currentTimeMillis(), interno, arranque, antes)
        reloj.edit().putLong("hora", hora).putLong("reloj", interno).putInt("arranque", arranque).apply()
        return Ahora(hora, interno, arranque)
    }

    fun cargar(): Datos {
        if (!archivo.baseFile.exists()) return Datos()
        return try {
            leer(JSONObject(String(archivo.readFully())))
        } catch (e: Exception) {
            // Si el archivo se daña, se conserva una copia antes de empezar de cero.
            archivo.baseFile.copyTo(File(context.filesDir, "rutina-danada-${System.currentTimeMillis()}.json"))
            Datos()
        }
    }

    fun guardar(d: Datos) {
        val salida = archivo.startWrite()
        try {
            salida.write(escribir(d).toString().toByteArray())
            archivo.finishWrite(salida)
        } catch (e: Exception) {
            archivo.failWrite(salida)
        }
    }

    private fun <T> lista(a: JSONArray?, f: (Int) -> T): List<T> = if (a == null) emptyList() else List(a.length(), f)
    private fun objetos(a: JSONArray?) = lista(a) { a!!.getJSONObject(it) }
    private fun claves(o: JSONObject?) = o?.keys()?.asSequence()?.toList() ?: emptyList()
    private fun largo(o: JSONObject, k: String): Long? = if (o.has(k)) o.getLong(k) else null

    private fun item(i: Item) = JSONObject().put("id", i.id).put("tipo", i.tipo.name).put("titulo", i.titulo)
        .put("estado", i.estado.name).put("motivo", i.motivo).put("minutos", i.minutos)
        .put("opcional", i.opcional).apply { i.enVentana?.let { put("enVentana", it) } }

    private fun item(o: JSONObject) = Item(
        Tipo.valueOf(o.getString("tipo")), o.getString("titulo"), Estado.valueOf(o.getString("estado")),
        o.optString("motivo"), o.optInt("minutos"), o.optBoolean("opcional"),
        if (o.has("enVentana")) o.getBoolean("enVentana") else null, o.getString("id")
    )

    private fun escribir(d: Datos): JSONObject {
        val p = d.perfil
        val perfil = JSONObject().put("id", p.id).put("dias", JSONArray(p.dias))
            .put("metaDia", p.metaDia).put("metaSemana", p.metaSemana).put("paseos", p.paseos)
            .put("ejercicioVeces", p.ejercicioVeces).put("ejercicioMin", p.ejercicioMin)
            .put("desayunoTras", p.desayunoTras).put("comidaDesde", p.comidaDesde).put("comidaHasta", p.comidaHasta)
            .put("cenaDesde", p.cenaDesde).put("cenaHasta", p.cenaHasta).put("sueno", p.sueno)
            .put("noMasTrabajo", p.noMasTrabajo).put("diaRevision", p.diaRevision)
        val dias = JSONObject()
        d.dias.forEach { (f, x) ->
            dias.put(f, JSONObject().put("id", x.id).put("trabajo", x.trabajo).put("estado", x.estado.name)
                .put("items", JSONArray(x.items.map { item(it) }))
                .put("tramos", JSONArray(x.tramos.map { t ->
                    JSONObject().put("id", t.id).put("inicio", t.inicio).put("inicioReloj", t.inicioReloj)
                        .put("arranque", t.arranque).put("duracion", t.duracion)
                        .apply { t.fin?.let { put("fin", it) }; t.finReloj?.let { put("finReloj", it) } }
                }))
                .apply { x.desperto?.let { put("desperto", it) } }
                .put("cierreTardio", x.cierreTardio).put("prioridad", x.prioridad)
                .put("motivos", JSONArray(x.motivos)).put("movidos", x.movidos))
        }
        val planes = JSONObject()
        d.planes.forEach { (f, x) ->
            planes.put(f, JSONObject().put("prioridad", x.prioridad).put("bloques", JSONArray(x.bloques.map { item(it) })))
        }
        val eventos = JSONArray(d.eventos.map {
            JSONObject().put("id", it.id).put("tipo", it.tipo).put("hora", it.hora).put("reloj", it.reloj).put("fecha", it.fecha)
        })
        return JSONObject().put("perfil", perfil).put("dias", dias).put("planes", planes)
            .put("excepciones", JSONObject(d.excepciones)).put("eventos", eventos)
    }

    private fun leer(o: JSONObject): Datos {
        val p = o.getJSONObject("perfil")
        val semana = p.getJSONArray("dias")
        val perfil = Perfil(
            List(7) { semana.getBoolean(it) }, p.getInt("metaDia"), p.getInt("metaSemana"), p.getInt("paseos"),
            p.getInt("ejercicioVeces"), p.getInt("ejercicioMin"), p.getInt("desayunoTras"), p.getInt("comidaDesde"),
            p.getInt("comidaHasta"), p.getInt("cenaDesde"), p.getInt("cenaHasta"), p.getInt("sueno"),
            p.getInt("noMasTrabajo"), p.getInt("diaRevision"), p.getString("id")
        )
        val dj = o.getJSONObject("dias")
        val dias = claves(dj).associateWith { f ->
            val x = dj.getJSONObject(f)
            Dia(
                f, x.getBoolean("trabajo"), EstadoDia.valueOf(x.getString("estado")),
                objetos(x.getJSONArray("items")).map { item(it) },
                objetos(x.getJSONArray("tramos")).map {
                    Tramo(it.getLong("inicio"), it.getLong("inicioReloj"), it.getInt("arranque"),
                        largo(it, "fin"), largo(it, "finReloj"), it.getLong("duracion"), it.getString("id"))
                },
                largo(x, "desperto"), x.getBoolean("cierreTardio"), x.optString("prioridad"),
                lista(x.optJSONArray("motivos")) { x.getJSONArray("motivos").getString(it) },
                x.optInt("movidos"), x.getString("id")
            )
        }
        val pj = o.optJSONObject("planes")
        val planes = claves(pj).associateWith { f ->
            val x = pj!!.getJSONObject(f)
            Plan(objetos(x.getJSONArray("bloques")).map { item(it) }, x.optString("prioridad"))
        }
        val ej = o.optJSONObject("excepciones")
        val excepciones = claves(ej).associateWith { ej!!.getBoolean(it) }
        val eventos = objetos(o.optJSONArray("eventos")).map {
            Evento(it.getString("tipo"), it.getLong("hora"), it.getLong("reloj"), it.getString("fecha"), it.getString("id"))
        }
        return Datos(perfil, dias, excepciones, planes, eventos)
    }
}
