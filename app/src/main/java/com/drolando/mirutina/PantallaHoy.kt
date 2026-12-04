package com.drolando.mirutina

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

typealias Cambiar = ((Datos, Ahora) -> Datos) -> Unit

@Composable
fun PantallaHoy(d: Datos, ahora: Ahora, cambiar: Cambiar) {
    val dia = Reglas.actual(d, ahora) ?: return
    val fecha = LocalDate.parse(dia.fecha)
    val cerrado = dia.estado == EstadoDia.CERRADO
    val tarde = Reglas.ayerTarde(d, fecha)
    var cerrando by remember { mutableStateOf(false) }
    var replanificando by remember { mutableStateOf(false) }
    var avisoPaseo by remember { mutableStateOf(false) }
    var motivoDe by remember { mutableStateOf<Item?>(null) }

    fun empezar() = cambiar { x, a -> Reglas.empezar(x, dia.fecha, a) }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // a) Cabecera
            if (tarde) Tarjeta { Text("Ayer cerraste tarde; hoy las anclas están corridas.", color = Ambar) }
            Text(fechaLarga(fecha), color = Gris)
            Text(
                if (dia.trabajo) "Día de trabajo" else "Día de descanso",
                color = Verde, fontSize = 32.sp, fontWeight = FontWeight.Bold
            )
            val trabajado = Reglas.trabajado(dia, ahora)
            if (dia.trabajo) {
                Text("${lapso(trabajado)} / ${lapso(d.perfil.metaDia * 60_000L)}", color = Texto, fontSize = 18.sp)
                LinearProgressIndicator(
                    progress = { (trabajado / (d.perfil.metaDia * 60_000f)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (fecha.dayOfWeek.value == d.perfil.diaRevision) {
                Text("Hoy toca revisión: mira la pestaña Semana.", color = Ambar)
            }
            if (dia.prioridad.isNotBlank()) Tarjeta {
                Titulo("PRIORIDAD DE HOY")
                Text(dia.prioridad, color = Ambar, fontSize = 18.sp)
            }
            if (cerrado) Tarjeta { Text("Día cerrado. Descansa.", color = Verde) }
            if (!cerrado) TextButton({ cambiar { x, a -> Reglas.desperte(x, dia.fecha, a) } }) {
                Text("Me desperté ahora" + (dia.desperto?.let { " (registrado ${hora(it)})" } ?: ""))
            }

            // b) Anclas
            Titulo("ANCLAS DEL DÍA")
            var anclas = dia.items.filter { it.tipo.esAncla }
            if (tarde) anclas = anclas.sortedBy {
                when (it.tipo) { Tipo.PASEO_DESPERTAR -> 0; Tipo.DESAYUNO -> 1; else -> 2 }
            }
            anclas.forEach { item ->
                val vuelta = item.tipo == Tipo.PASEO_VOLVER
                val volvio = dia.abierto == null && dia.tramos.isNotEmpty()
                val deMadrugada = vuelta && volvio && Reglas.local(dia.tramos.last().fin!!).hour < 5
                val detalle = when (item.tipo) {
                    Tipo.PASEO_ANTES -> "Antes de empezar a trabajar"
                    Tipo.PASEO_VOLVER -> if (volvio) "Ya puedes hacerlo" else "Se activa al terminar de trabajar"
                    Tipo.PASEO_TARDE -> "Sin hora fija"
                    Tipo.SUENO -> "Objetivo: ${horaDelDia(d.perfil.sueno)}"
                    Tipo.DESAYUNO, Tipo.COMIDA, Tipo.CENA ->
                        Reglas.ventana(d, dia, item.tipo)?.let { "${hora(it.first)} – ${hora(it.second)}" } ?: "Sin hora fija"
                    else -> "Al despertar"
                }
                Tarjeta {
                    Text(if (deMadrugada) "Paseo de cierre (a esta hora)" else item.titulo, color = Texto, fontSize = 18.sp)
                    Text(if (deMadrugada) "No tiene que ser largo" else detalle, color = Gris, fontSize = 13.sp)
                    when {
                        item.estado == Estado.PENDIENTE && !cerrado -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    { cambiar { x, a -> Reglas.marcar(x, dia.fecha, item.id, Estado.HECHO, a) } },
                                    Modifier.weight(1f).height(52.dp)
                                ) { Text("Hecho") }
                                OutlinedButton(
                                    { cambiar { x, a -> Reglas.marcar(x, dia.fecha, item.id, Estado.SALTADO, a) } },
                                    Modifier.weight(1f).height(52.dp)
                                ) { Text("Saltar") }
                            }
                            if (deMadrugada) Row {
                                listOf(10, 20, 30).forEach { min ->
                                    TextButton({ cambiar { x, a -> Reglas.marcar(x, dia.fecha, item.id, Estado.HECHO, a, min) } }) {
                                        Text("$min min")
                                    }
                                }
                            }
                        }
                        else -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when (item.estado) {
                                    Estado.HECHO -> "✓ Hecho" + (if (item.minutos > 0) " (${item.minutos} min)" else "") +
                                        (if (item.enVentana == false) " · fuera de horario" else "")
                                    Estado.SALTADO -> "Saltado" + (if (item.motivo.isNotBlank()) ": ${item.motivo}" else "")
                                    else -> "Pendiente"
                                },
                                Modifier.weight(1f), color = if (item.estado == Estado.HECHO) Verde else Ambar
                            )
                            if (item.estado == Estado.SALTADO) TextButton({ motivoDe = item }) { Text("Motivo") }
                            if (!cerrado) TextButton({
                                cambiar { x, a -> Reglas.marcar(x, dia.fecha, item.id, Estado.PENDIENTE, a) }
                            }) { Text("Deshacer") }
                        }
                    }
                }
            }

            // c) Bloques flexibles: máximo 3
            Titulo("BLOQUES FLEXIBLES")
            if (dia.trabajo) Tarjeta {
                val abierto = dia.abierto
                Text("Trabajo Uber", color = Texto, fontSize = 18.sp)
                if (abierto != null) {
                    val s = Reglas.duracion(abierto, ahora) / 1000
                    Text("%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60), color = Verde, fontSize = 36.sp)
                    Text("Desde las ${hora(abierto.inicio)} (según tu teléfono)", color = Gris, fontSize = 13.sp)
                    val limite = fecha.atStartOfDay().plusMinutes(d.perfil.noMasTrabajo.toLong())
                    if (Reglas.local(ahora.hora).isAfter(limite)) {
                        Text("Pasaste tu hora de “no más trabajo”.", color = Ambar)
                    }
                    Button({ cambiar { x, a -> Reglas.terminar(x, dia.fecha, a) } }, Modifier.fillMaxWidth().height(52.dp)) {
                        Text("Terminar")
                    }
                } else if (!cerrado) {
                    Button(
                        { if (Reglas.paseoAntesPendiente(dia) != null) avisoPaseo = true else empezar() },
                        Modifier.fillMaxWidth().height(52.dp)
                    ) { Text("Empezar a trabajar") }
                }
            }
            val bloques = dia.items.filter { !it.tipo.esAncla }
            val visibles = bloques.take(if (dia.trabajo) 2 else 3)
            visibles.forEachIndexed { i, item ->
                Tarjeta {
                    val nombre = if (item.tipo == Tipo.EJERCICIO) "Ejercicio ${d.perfil.ejercicioMin} min" else item.titulo
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(nombre + if (item.opcional) " (opcional)" else "", Modifier.weight(1f), color = Texto, fontSize = 18.sp)
                        if (!cerrado && i > 0) TextButton({ cambiar { x, _ -> Reglas.mover(x, dia.fecha, item.id, -1) } }) { Text("▲") }
                        if (!cerrado && i < visibles.lastIndex) TextButton({ cambiar { x, _ -> Reglas.mover(x, dia.fecha, item.id, 1) } }) { Text("▼") }
                    }
                    if (item.estado == Estado.HECHO) {
                        Text("✓ Hecho" + if (item.minutos > 0) " (${item.minutos} min)" else "", color = Verde)
                    }
                    if (!cerrado) {
                        if (item.estado == Estado.PENDIENTE) Row {
                            val opciones = if (item.tipo == Tipo.EJERCICIO) listOf(20, 30) else listOf(0)
                            opciones.forEach { min ->
                                Button(
                                    { cambiar { x, a -> Reglas.marcar(x, dia.fecha, item.id, Estado.HECHO, a, min) } },
                                    Modifier.padding(end = 8.dp)
                                ) { Text(if (min > 0) "Hecho $min min" else "Hecho") }
                            }
                        } else TextButton({ cambiar { x, a -> Reglas.marcar(x, dia.fecha, item.id, Estado.PENDIENTE, a) } }) {
                            Text("Deshacer")
                        }
                    }
                }
            }
            if (bloques.size > visibles.size) Text("Hay ${bloques.size - visibles.size} más; revísalos en Replanificar.", color = Gris)
        }

        // d) Barra inferior fija
        if (!cerrado) Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton({ replanificando = true }, Modifier.weight(1f).height(52.dp)) { Text("Replanificar") }
            Button({ cerrando = true }, Modifier.weight(1f).height(52.dp)) { Text("Cerrar día") }
        }
    }

    if (avisoPaseo) Ventana(
        "Paseo pendiente", { avisoPaseo = false },
        "Ya lo hice", {
            Reglas.paseoAntesPendiente(dia)?.let { p -> cambiar { x, a -> Reglas.marcar(x, dia.fecha, p.id, Estado.HECHO, a) } }
            empezar()
            avisoPaseo = false
        },
        "Empezar igual", { empezar(); avisoPaseo = false }
    ) { Text("No has marcado el paseo antes de salir. Si empiezas igual, queda como saltado.") }

    motivoDe?.let { item ->
        var texto by remember(item.id) { mutableStateOf(item.motivo) }
        Ventana("¿Por qué se saltó?", { motivoDe = null }, "Guardar", {
            cambiar { x, _ -> Reglas.motivo(x, dia.fecha, item.id, texto.trim()) }
            motivoDe = null
        }) { OutlinedTextField(texto, { texto = it }, label = { Text("Opcional") }) }
    }

    if (replanificando) Replanificar(dia, { replanificando = false }) { decisiones ->
        cambiar { x, a -> Reglas.replanificar(x, dia.fecha, decisiones, a) }
        replanificando = false
    }

    if (cerrando) CerrarDia(d, dia, ahora, cambiar) { cerrando = false }
}
