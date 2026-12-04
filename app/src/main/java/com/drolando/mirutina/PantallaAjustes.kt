package com.drolando.mirutina

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val SEMANA = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")

@Composable
private fun Ajuste(nombre: String, valor: String, menos: () -> Unit, mas: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(nombre, color = Gris)
            Text(valor, color = Texto)
        }
        OutlinedButton(menos) { Text("−") }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(mas) { Text("+") }
    }
}

@Composable
fun PantallaAjustes(inicial: Perfil, alGuardar: (Perfil) -> Unit) {
    var p by remember { mutableStateOf(inicial) }
    fun reloj(v: Int) = ((v % 1440) + 1440) % 1440

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Tarjeta {
            Titulo("DÍAS DE TRABAJO")
            SEMANA.forEachIndexed { i, nombre ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$nombre: ${if (p.dias[i]) "Trabajo" else "Descanso"}", Modifier.weight(1f), color = Texto)
                    Switch(p.dias[i], { v -> p = p.copy(dias = p.dias.toMutableList().also { it[i] = v }) })
                }
            }
        }
        Tarjeta {
            Titulo("OBJETIVOS")
            Ajuste("Horas por día", lapso(p.metaDia * 60_000L),
                { p = p.copy(metaDia = (p.metaDia - 30).coerceAtLeast(30)) }, { p = p.copy(metaDia = (p.metaDia + 30).coerceAtMost(960)) })
            Ajuste("Horas por semana", lapso(p.metaSemana * 60_000L),
                { p = p.copy(metaSemana = (p.metaSemana - 60).coerceAtLeast(60)) }, { p = p.copy(metaSemana = (p.metaSemana + 60).coerceAtMost(6000)) })
            Ajuste("Paseos por día de trabajo", "${p.paseos}", { p = p.copy(paseos = 2) }, { p = p.copy(paseos = 3) })
            Ajuste("Ejercicio por semana", "${p.ejercicioVeces} veces",
                { p = p.copy(ejercicioVeces = (p.ejercicioVeces - 1).coerceAtLeast(0)) }, { p = p.copy(ejercicioVeces = (p.ejercicioVeces + 1).coerceAtMost(7)) })
            Ajuste("Duración del ejercicio", "${p.ejercicioMin} min",
                { p = p.copy(ejercicioMin = (p.ejercicioMin - 5).coerceAtLeast(5)) }, { p = p.copy(ejercicioMin = (p.ejercicioMin + 5).coerceAtMost(120)) })
        }
        Tarjeta {
            Titulo("HORARIOS")
            Ajuste("Desayuno: hasta tanto después de despertar", "${p.desayunoTras} min",
                { p = p.copy(desayunoTras = (p.desayunoTras - 15).coerceAtLeast(15)) }, { p = p.copy(desayunoTras = (p.desayunoTras + 15).coerceAtMost(240)) })
            Ajuste("Comida desde", horaDelDia(p.comidaDesde),
                { p = p.copy(comidaDesde = reloj(p.comidaDesde - 30)) }, { p = p.copy(comidaDesde = reloj(p.comidaDesde + 30)) })
            Ajuste("Comida hasta", horaDelDia(p.comidaHasta),
                { p = p.copy(comidaHasta = reloj(p.comidaHasta - 30)) }, { p = p.copy(comidaHasta = reloj(p.comidaHasta + 30)) })
            Ajuste("Cena desde", horaDelDia(p.cenaDesde),
                { p = p.copy(cenaDesde = reloj(p.cenaDesde - 30)) }, { p = p.copy(cenaDesde = reloj(p.cenaDesde + 30)) })
            Ajuste("Cena hasta", horaDelDia(p.cenaHasta),
                { p = p.copy(cenaHasta = reloj(p.cenaHasta - 30)) }, { p = p.copy(cenaHasta = reloj(p.cenaHasta + 30)) })
            Ajuste("Hora de dormir", horaDelDia(p.sueno),
                { p = p.copy(sueno = reloj(p.sueno - 30)) }, { p = p.copy(sueno = reloj(p.sueno + 30)) })
            Ajuste("No más trabajo desde", horaDelDia(p.noMasTrabajo),
                { p = p.copy(noMasTrabajo = reloj(p.noMasTrabajo - 30)) }, { p = p.copy(noMasTrabajo = reloj(p.noMasTrabajo + 30)) })
            Ajuste("Día de revisión semanal", SEMANA[p.diaRevision - 1],
                { p = p.copy(diaRevision = (p.diaRevision + 5) % 7 + 1) }, { p = p.copy(diaRevision = p.diaRevision % 7 + 1) })
        }
        Button({ alGuardar(p) }, Modifier.fillMaxWidth().height(52.dp)) { Text("Guardar") }
    }
}
