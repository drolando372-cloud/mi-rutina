package com.drolando.mirutina

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

private val NOMBRES = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")

@Composable
fun PantallaSemana(d: Datos, ahora: Ahora, cambiar: Cambiar) {
    var atras by remember { mutableStateOf(0L) }
    val hoy = Reglas.fecha(ahora.hora)
    val lunes = Reglas.lunes(hoy).minusWeeks(atras)
    val s = Reglas.semana(d, lunes, ahora)
    // La línea marca el objetivo diario.
    val tope = maxOf(s.horas.maxOrNull() ?: 0L, d.perfil.metaDia * 60_000L).coerceAtLeast(1L)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton({ atras++ }) { Text("‹") }
            Text("Semana del ${fechaLarga(lunes)}", Modifier.weight(1f), color = Texto)
            if (atras > 0) TextButton({ atras-- }) { Text("›") }
        }
        Tarjeta {
            Titulo("HORAS DE TRABAJO")
            Text("${lapso(s.horas.sum())} / ${lapso(d.perfil.metaSemana * 60_000L)}", color = Verde, fontSize = 28.sp)
            Box(Modifier.fillMaxWidth().height(130.dp)) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.horas.forEach { ms ->
                        Box(
                            Modifier.weight(1f).fillMaxHeight((ms.toFloat() / tope).coerceIn(0.01f, 1f))
                                .background(Verde, RoundedCornerShape(4.dp))
                        )
                    }
                }
                Box(
                    Modifier.align(Alignment.BottomStart)
                        .padding(bottom = (130f * d.perfil.metaDia * 60_000L / tope).coerceAtMost(128f).dp)
                        .fillMaxWidth().height(2.dp).background(Ambar)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NOMBRES.forEachIndexed { i, n ->
                    Text(n + if (s.tardios[i]) " •" else "", Modifier.weight(1f), color = Gris, fontSize = 12.sp)
                }
            }
            Text("Línea: objetivo diario. Punto: cierre tardío.", color = Gris, fontSize = 12.sp)
        }
        Tarjeta {
            val porciento = if (s.comidasTotal > 0) "${s.comidasDentro * 100 / s.comidasTotal}%" else "—"
            Text("Paseos: ${s.paseosHechos} de ${s.paseosTotal}", color = Texto, fontSize = 22.sp)
            Text("Ejercicio: ${s.ejercicios} de ${d.perfil.ejercicioVeces}", color = Texto, fontSize = 22.sp)
            Text("Comidas en horario: $porciento", color = Texto, fontSize = 22.sp)
            Text("Movidos a mañana: ${s.movidos}", color = Texto, fontSize = 22.sp)
        }
        Tarjeta { Titulo("SUGERENCIA"); Text(s.sugerencia, color = Ambar) }

        if (atras == 0L) Tarjeta {
            Titulo("EXCEPCIONES DE ESTA SEMANA")
            (0L..6L).forEach { i ->
                val f: LocalDate = lunes.plusDays(i)
                val trabajo = d.dias[f.toString()]?.takeIf { f.isBefore(hoy) }?.trabajo ?: Reglas.esTrabajo(d, f)
                val cerrado = f.isBefore(hoy) || d.dias[f.toString()]?.let { it.estado == EstadoDia.CERRADO || it.abierto != null } == true
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${NOMBRES[i.toInt()]} ${f.dayOfMonth}: ${if (trabajo) "Trabajo" else "Descanso"}" +
                            if (f.toString() in d.excepciones) " (excepción)" else "",
                        Modifier.weight(1f), color = Texto
                    )
                    Switch(trabajo, { nuevo -> cambiar { x, _ -> Reglas.excepcion(x, f, nuevo) } }, enabled = !cerrado)
                }
            }
        }
    }
}
