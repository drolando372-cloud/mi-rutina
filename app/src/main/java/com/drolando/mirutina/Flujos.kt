package com.drolando.mirutina

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*

@Composable
fun Replanificar(dia: Dia, alCerrar: () -> Unit, alConfirmar: (Map<String, Reglas.Decision>) -> Unit) {
    var decisiones by remember { mutableStateOf(emptyMap<String, Reglas.Decision>()) }
    val pendientes = dia.items.filter { it.estado == Estado.PENDIENTE }
    Ventana("Replanificar", alCerrar, "Confirmar", { alConfirmar(decisiones) }) {
        if (pendientes.isEmpty()) Text("No queda nada pendiente.")
        pendientes.forEach { item ->
            val elegida = decisiones[item.id] ?: Reglas.Decision.MANTENER
            Text(item.titulo, color = Texto)
            Row {
                listOf(
                    Reglas.Decision.MANTENER to "Mantener",
                    Reglas.Decision.MANANA to "Mañana",
                    Reglas.Decision.ELIMINAR to "Eliminar"
                ).forEach { (decision, nombre) ->
                    TextButton({ decisiones = decisiones + (item.id to decision) }) {
                        Text(nombre, color = if (elegida == decision) Verde else Gris)
                    }
                }
            }
        }
        Text("Las anclas no se acumulan: si las mueves o eliminas, quedan como saltadas y mañana salen normales.", color = Gris)
    }
}

@Composable
fun CerrarDia(d: Datos, dia: Dia, ahora: Ahora, cambiar: Cambiar, alCerrar: () -> Unit) {
    val noche = Reglas.paseoNochePendiente(dia)
    var paso by remember { mutableStateOf(if (noche != null) 0 else 1) }
    var prioridad by remember { mutableStateOf("") }
    var tarea by remember { mutableStateOf("") }
    var motivos by remember { mutableStateOf(emptySet<String>()) }

    fun marcarNoche(estado: Estado) {
        noche?.let { p -> cambiar { x, a -> Reglas.marcar(x, dia.fecha, p.id, estado, a) } }
        paso = 1
    }

    when (paso) {
        0 -> Ventana(
            "¿Se saltó el paseo de la noche?", alCerrar,
            "Sí, se saltó", { marcarNoche(Estado.SALTADO) },
            "No, se hizo", { marcarNoche(Estado.HECHO) }
        ) { Text("No quedó registrado.") }

        1 -> Ventana("1 de 3 · Resumen", alCerrar, "Siguiente", { paso = 2 }) {
            Text("Trabajo: ${lapso(Reglas.trabajado(dia, ahora))}" +
                if (dia.trabajo) " de ${lapso(d.perfil.metaDia * 60_000L)}" else "")
            val paseos = dia.items.filter { it.tipo.esPaseo }
            Text("Paseos: ${paseos.count { it.estado == Estado.HECHO }} de ${paseos.size}")
            val ejercicio = dia.items.firstOrNull { it.tipo == Tipo.EJERCICIO }
            Text("Ejercicio: " + when {
                ejercicio == null -> "no tocaba"
                ejercicio.estado == Estado.HECHO -> "hecho"
                ejercicio.opcional -> "opcional, no hecho"
                else -> "saltado"
            })
            val comidas = dia.items.filter { it.tipo.esComida && it.estado == Estado.HECHO }
            Text("Comidas: ${comidas.count { it.enVentana == true }} en horario, ${comidas.count { it.enVentana == false }} fuera")
            if (dia.abierto != null) Text("Al cerrar el día también se termina el trabajo abierto.", color = Ambar)
        }

        2 -> Ventana("2 de 3 · ¿Lo mínimo para mañana?", alCerrar, "Siguiente", { paso = 3 }) {
            listOf("Paseo al despertar", "Trabajar al menos 4 h", "Ejercicio ${d.perfil.ejercicioMin} min").forEach {
                Opcion(it, prioridad == it) { prioridad = it; tarea = "" }
            }
            OutlinedTextField(tarea, { tarea = it; prioridad = "" }, label = { Text("O escribe una tarea") })
        }

        else -> Ventana("3 de 3 · ¿Qué te quitó tiempo?", alCerrar, "Cerrar el día", {
            val propia = tarea.trim()
            cambiar { x, a ->
                Reglas.cerrarDia(x, dia.fecha, propia.ifEmpty { prioridad }, propia.isNotEmpty(), motivos.toList(), a)
            }
            alCerrar()
        }) {
            Text("Opcional", color = Gris)
            listOf("Celular / redes", "Cansancio", "Trabajo hasta tarde", "Imprevisto", "No planeé").forEach {
                Opcion(it, it in motivos) { motivos = if (it in motivos) motivos - it else motivos + it }
            }
        }
    }
}
