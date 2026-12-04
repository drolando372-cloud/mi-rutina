package com.drolando.mirutina

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Toda la lógica de la app, sin nada de Android, para poder probarla. */
object Reglas {
    /** El día de la rutina va de 5 a.m. a 5 a.m., así una vuelta a las 2 a.m. cuenta para ese día. */
    private const val INICIO_DIA = 5

    var zona: ZoneId = ZoneId.systemDefault()

    fun local(ms: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), zona)
    fun fecha(ms: Long): LocalDate = local(ms).minusHours(INICIO_DIA.toLong()).toLocalDate()
    private fun minutoDelDia(ms: Long) = local(ms).let { it.hour * 60 + it.minute }

    /** Terminar entre la 1 a.m. y las 5 a.m. (o más tarde, al día siguiente) es cierre tardío. */
    fun esTarde(fin: Long, dia: LocalDate): Boolean = !local(fin).isBefore(dia.plusDays(1).atTime(1, 0))

    /** Protege contra cambios manuales de hora comparando con el reloj interno. */
    fun horaCoherente(pared: Long, reloj: Long, arranque: Int, antes: Ahora?): Long {
        if (antes == null || antes.arranque != arranque || reloj < antes.reloj) return pared
        val esperada = antes.hora + (reloj - antes.reloj)
        return if (kotlin.math.abs(pared - esperada) > 5 * 60_000) esperada else pared
    }

    fun esTrabajo(d: Datos, f: LocalDate): Boolean =
        d.excepciones[f.toString()] ?: d.perfil.dias[f.dayOfWeek.value - 1]

    fun lunes(f: LocalDate): LocalDate = f.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun ayerTarde(d: Datos, f: LocalDate): Boolean = d.dias[f.minusDays(1).toString()]?.cierreTardio == true

    private fun anclas(p: Perfil, trabajo: Boolean): List<Tipo> = buildList {
        add(Tipo.PASEO_DESPERTAR)
        if (trabajo && p.paseos == 3) add(Tipo.PASEO_ANTES)
        add(if (trabajo) Tipo.PASEO_VOLVER else Tipo.PASEO_TARDE)
        addAll(listOf(Tipo.DESAYUNO, Tipo.COMIDA, Tipo.CENA, Tipo.SUENO))
    }

    private fun ejerciciosHechos(d: Datos, f: LocalDate): Int = d.dias.values.count { dia ->
        val x = LocalDate.parse(dia.fecha)
        !x.isBefore(lunes(f)) && x.isBefore(f) && dia.items.any { it.tipo == Tipo.EJERCICIO && it.estado == Estado.HECHO }
    }

    private fun crear(d: Datos, f: LocalDate, ahora: Ahora): Dia {
        val trabajo = esTrabajo(d, f)
        val plan = d.planes[f.toString()] ?: Plan()
        val tarde = ayerTarde(d, f)
        val bloques = plan.bloques.toMutableList()
        if (bloques.none { it.tipo == Tipo.EJERCICIO } && ejerciciosHechos(d, f) < d.perfil.ejercicioVeces) {
            bloques.add(0, Item(Tipo.EJERCICIO))
        }
        return Dia(
            fecha = f.toString(),
            trabajo = trabajo,
            items = anclas(d.perfil, trabajo).map { Item(it) } +
                bloques.map { if (it.tipo == Tipo.EJERCICIO) it.copy(opcional = tarde) else it },
            desperto = ahora.hora,
            prioridad = plan.prioridad
        )
    }

    /** Se llama al abrir la app: crea el día de hoy y cierra los días olvidados. */
    fun abrirHoy(d: Datos, ahora: Ahora): Datos {
        // Con un trabajo abierto no se toca nada hasta que el usuario responda.
        if (d.dias.values.any { it.abierto != null }) return d
        val f = fecha(ahora.hora)
        var dias = d.dias.mapValues { (clave, dia) ->
            if (LocalDate.parse(clave).isBefore(f) && dia.estado != EstadoDia.CERRADO) cerrar(dia) else dia
        }
        if (f.toString() !in dias) dias = dias + (f.toString() to crear(d.copy(dias = dias), f, ahora))
        return d.copy(dias = dias)
    }

    /** El día en pantalla: el que tiene trabajo abierto o, si no, el de hoy. */
    fun actual(d: Datos, ahora: Ahora): Dia? =
        d.dias.values.firstOrNull { it.abierto != null } ?: d.dias[fecha(ahora.hora).toString()]

    private fun poner(d: Datos, dia: Dia, evento: String?, ahora: Ahora): Datos {
        val eventos = if (evento == null) d.eventos else d.eventos + Evento(evento, ahora.hora, ahora.reloj, dia.fecha)
        return d.copy(dias = d.dias + (dia.fecha to dia), eventos = eventos.takeLast(3000))
    }

    /** Ventana de una comida en milisegundos; null si hoy no tiene hora fija. */
    fun ventana(d: Datos, dia: Dia, tipo: Tipo): Pair<Long, Long>? {
        val p = d.perfil
        val f = LocalDate.parse(dia.fecha)
        val tarde = ayerTarde(d, f)
        fun hora(min: Int) = f.atStartOfDay().plusMinutes(min.toLong()).atZone(zona).toInstant().toEpochMilli()
        return when (tipo) {
            Tipo.DESAYUNO -> if (tarde) null else dia.desperto?.let { it to it + p.desayunoTras * 60_000L }
            Tipo.COMIDA -> {
                val corrido = if (tarde) 90 else 0
                hora(p.comidaDesde + corrido) to hora(p.comidaHasta + corrido)
            }
            Tipo.CENA -> {
                val vuelta = if (dia.trabajo && dia.abierto == null) dia.tramos.lastOrNull()?.fin else null
                // La cena es "al volver" si volviste por la noche.
                if (vuelta != null && vuelta >= hora(p.cenaDesde)) vuelta to vuelta + 90 * 60_000L
                else hora(p.cenaDesde) to hora(p.cenaHasta)
            }
            else -> null
        }
    }

    fun marcar(d: Datos, fecha: String, id: String, estado: Estado, ahora: Ahora, minutos: Int = 0): Datos {
        val dia = d.dias[fecha] ?: return d
        if (dia.estado == EstadoDia.CERRADO) return d
        val item = dia.items.firstOrNull { it.id == id } ?: return d
        val dentro = if (item.tipo.esComida && estado == Estado.HECHO) {
            ventana(d, dia, item.tipo)?.let { ahora.hora in it.first..it.second } ?: true
        } else null
        val nuevo = item.copy(estado = estado, minutos = minutos, enVentana = dentro)
        return poner(
            d, dia.copy(estado = EstadoDia.EN_CURSO, items = dia.items.map { if (it.id == id) nuevo else it }),
            "${item.tipo}:$estado", ahora
        )
    }

    fun motivo(d: Datos, fecha: String, id: String, texto: String): Datos {
        val dia = d.dias[fecha] ?: return d
        return d.copy(dias = d.dias + (fecha to dia.copy(items = dia.items.map { if (it.id == id) it.copy(motivo = texto) else it })))
    }

    fun desperte(d: Datos, fecha: String, ahora: Ahora): Datos {
        val dia = d.dias[fecha] ?: return d
        return poner(d, dia.copy(desperto = ahora.hora, estado = EstadoDia.EN_CURSO), "DESPERTAR", ahora)
    }

    fun paseoAntesPendiente(dia: Dia): Item? =
        dia.items.firstOrNull { it.tipo == Tipo.PASEO_ANTES && it.estado == Estado.PENDIENTE }

    /** Empezar sin el paseo previo no se bloquea: queda como saltado. */
    fun empezar(d: Datos, fecha: String, ahora: Ahora): Datos {
        var dia = d.dias[fecha] ?: return d
        if (dia.abierto != null || dia.estado == EstadoDia.CERRADO) return d
        paseoAntesPendiente(dia)?.let { paseo ->
            dia = dia.copy(items = dia.items.map {
                if (it.id == paseo.id) it.copy(estado = Estado.SALTADO, motivo = "Empecé a trabajar") else it
            })
        }
        val tramo = Tramo(ahora.hora, ahora.reloj, ahora.arranque)
        return poner(d, dia.copy(estado = EstadoDia.EN_CURSO, tramos = dia.tramos + tramo), "TRABAJO_INICIO", ahora)
    }

    fun duracion(t: Tramo, ahora: Ahora): Long = when {
        t.fin != null -> t.duracion
        t.arranque == ahora.arranque && ahora.reloj >= t.inicioReloj -> ahora.reloj - t.inicioReloj
        else -> (ahora.hora - t.inicio).coerceAtLeast(0L) // el celular se reinició
    }

    fun trabajado(dia: Dia, ahora: Ahora): Long = dia.tramos.sumOf { duracion(it, ahora) }

    fun terminar(d: Datos, fecha: String, ahora: Ahora): Datos {
        val dia = d.dias[fecha] ?: return d
        val t = dia.abierto ?: return d
        val cerrado = t.copy(fin = ahora.hora, finReloj = ahora.reloj, duracion = duracion(t, ahora))
        val tarde = dia.cierreTardio || esTarde(ahora.hora, LocalDate.parse(fecha))
        return poner(
            d, dia.copy(tramos = dia.tramos.map { if (it.id == t.id) cerrado else it }, cierreTardio = tarde),
            "TRABAJO_FIN", ahora
        )
    }

    /** Sube o baja un bloque flexible dentro del día. */
    fun mover(d: Datos, fecha: String, id: String, paso: Int): Datos {
        val dia = d.dias[fecha] ?: return d
        val bloques = dia.items.filter { !it.tipo.esAncla }.toMutableList()
        val i = bloques.indexOfFirst { it.id == id }
        val j = i + paso
        if (i < 0 || j !in bloques.indices) return d
        bloques[i] = bloques[j].also { bloques[j] = bloques[i] }
        return d.copy(dias = d.dias + (fecha to dia.copy(items = dia.items.filter { it.tipo.esAncla } + bloques)))
    }

    enum class Decision { MANTENER, MANANA, ELIMINAR }

    fun replanificar(d: Datos, fecha: String, decisiones: Map<String, Decision>, ahora: Ahora): Datos {
        val dia = d.dias[fecha] ?: return d
        if (dia.estado == EstadoDia.CERRADO) return d
        val siguiente = LocalDate.parse(fecha).plusDays(1).toString()
        var plan = d.planes[siguiente] ?: Plan()
        var movidos = 0
        val items = dia.items.mapNotNull { item ->
            val que = decisiones[item.id] ?: Decision.MANTENER
            when {
                que == Decision.MANTENER || item.estado != Estado.PENDIENTE -> item
                // Las anclas no se acumulan: quedan saltadas.
                item.tipo.esAncla -> item.copy(estado = Estado.SALTADO, motivo = "Replanificada")
                que == Decision.MANANA -> {
                    movidos++
                    plan = plan.copy(bloques = plan.bloques + item.copy(id = nuevoId(), opcional = false))
                    null
                }
                else -> null
            }
        }
        return poner(
            d.copy(planes = d.planes + (siguiente to plan)),
            dia.copy(items = items, movidos = dia.movidos + movidos), "REPLANIFICAR", ahora
        )
    }

    private fun cerrar(dia: Dia): Dia = dia.copy(
        estado = EstadoDia.CERRADO,
        items = dia.items.mapNotNull {
            when {
                it.estado != Estado.PENDIENTE -> it
                it.tipo.esAncla -> it.copy(estado = Estado.SALTADO)
                else -> null
            }
        }
    )

    fun paseoNochePendiente(dia: Dia): Item? = dia.items.firstOrNull {
        (it.tipo == Tipo.PASEO_VOLVER || it.tipo == Tipo.PASEO_TARDE) && it.estado == Estado.PENDIENTE
    }

    /** Cierra el día y deja la prioridad de mañana. Si es una tarea, aparece como bloque. */
    fun cerrarDia(
        d: Datos, fecha: String, prioridad: String, esTarea: Boolean, motivos: List<String>, ahora: Ahora
    ): Datos {
        val dia = d.dias[fecha] ?: return d
        val siguiente = LocalDate.parse(fecha).plusDays(1).toString()
        var plan = (d.planes[siguiente] ?: Plan()).copy(prioridad = prioridad)
        if (esTarea && prioridad.isNotBlank()) plan = plan.copy(bloques = plan.bloques + Item(Tipo.TAREA, prioridad))
        val base = terminar(d, fecha, ahora)
        return poner(
            base.copy(planes = base.planes + (siguiente to plan)),
            cerrar(base.dias.getValue(fecha)).copy(motivos = motivos), "CIERRE_DIA", ahora
        )
    }

    /** Cambia trabajo/descanso solo para una fecha. */
    fun excepcion(d: Datos, f: LocalDate, trabajo: Boolean): Datos {
        val excepciones =
            if (d.perfil.dias[f.dayOfWeek.value - 1] == trabajo) d.excepciones - f.toString()
            else d.excepciones + (f.toString() to trabajo)
        return rehacer(d.copy(excepciones = excepciones), f)
    }

    /** Ajusta las anclas de un día abierto conservando lo ya marcado. */
    private fun rehacer(d: Datos, f: LocalDate): Datos {
        val dia = d.dias[f.toString()] ?: return d
        if (dia.estado == EstadoDia.CERRADO || dia.abierto != null) return d
        val trabajo = esTrabajo(d, f)
        val antes = dia.items.associateBy { it.tipo }
        val items = anclas(d.perfil, trabajo).map { antes[it] ?: Item(it) } + dia.items.filter { !it.tipo.esAncla }
        return d.copy(dias = d.dias + (dia.fecha to dia.copy(trabajo = trabajo, items = items)))
    }

    /** Cambiar la plantilla afecta a hoy y al futuro, nunca a días anteriores. */
    fun guardarPerfil(d: Datos, p: Perfil, ahora: Ahora): Datos = rehacer(d.copy(perfil = p), fecha(ahora.hora))

    data class Semana(
        val horas: List<Long>,
        val tardios: List<Boolean>,
        val paseosHechos: Int,
        val paseosTotal: Int,
        val ejercicios: Int,
        val comidasDentro: Int,
        val comidasTotal: Int,
        val movidos: Int,
        val sugerencia: String
    )

    fun semana(d: Datos, f: LocalDate, ahora: Ahora): Semana {
        val dias = (0L..6L).map { d.dias[lunes(f).plusDays(it).toString()] }
        // Solo cuenta lo ya resuelto: lo pendiente de hoy no es un incumplimiento.
        val items = dias.filterNotNull().flatMap { it.items }.filter { it.estado != Estado.PENDIENTE }
        val paseos = items.filter { it.tipo.esPaseo }
        val comidas = items.filter { it.tipo.esComida }
        val dentro = comidas.count { it.enVentana == true }
        val tardios = dias.map { it?.cierreTardio == true }
        val nocheSaltada = paseos.count {
            (it.tipo == Tipo.PASEO_VOLVER || it.tipo == Tipo.PASEO_TARDE) && it.estado == Estado.SALTADO
        }
        val ejercicios = items.count { it.tipo == Tipo.EJERCICIO && it.estado == Estado.HECHO }
        val sugerencia = when {
            items.isEmpty() -> "Aún no hay datos esta semana."
            tardios.count { it } >= 3 ->
                "${tardios.count { it }} días cerraste después de la 1 a.m. La próxima semana, baja el ejercicio a ${(d.perfil.ejercicioVeces - 1).coerceAtLeast(1)} días."
            nocheSaltada >= 3 ->
                "El paseo de la noche se saltó $nocheSaltada veces. Prueba un paseo corto de 10 min en lugar de saltarlo."
            comidas.isNotEmpty() && dentro * 100 / comidas.size >= 80 ->
                "Cumpliste el ${dentro * 100 / comidas.size}% de comidas. Mantén las ventanas como están."
            comidas.isNotEmpty() -> "Varias comidas quedaron fuera de horario. Prueba ampliar las ventanas."
            else -> "Sigue registrando para ver patrones."
        }
        return Semana(
            horas = dias.map { dia -> dia?.let { trabajado(it, ahora) } ?: 0L },
            tardios = tardios,
            paseosHechos = paseos.count { it.estado == Estado.HECHO },
            paseosTotal = paseos.size,
            ejercicios = ejercicios,
            comidasDentro = dentro,
            comidasTotal = comidas.size,
            movidos = dias.sumOf { it?.movidos ?: 0 },
            sugerencia = sugerencia
        )
    }
}
