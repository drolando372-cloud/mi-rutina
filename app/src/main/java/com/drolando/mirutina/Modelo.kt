package com.drolando.mirutina

import java.util.UUID

fun nuevoId(): String = UUID.randomUUID().toString()

enum class Tipo(val titulo: String, val esAncla: Boolean) {
    PASEO_DESPERTAR("Paseo al despertar", true),
    PASEO_ANTES("Paseo antes de salir", true),
    PASEO_VOLVER("Paseo al volver", true),
    PASEO_TARDE("Paseo de tarde/noche", true),
    DESAYUNO("Desayuno", true),
    COMIDA("Comida", true),
    CENA("Cena", true),
    SUENO("Sueño", true),
    EJERCICIO("Ejercicio", false),
    TAREA("Tarea", false);

    val esPaseo get() = name.startsWith("PASEO")
    val esComida get() = this == DESAYUNO || this == COMIDA || this == CENA
}

enum class Estado { PENDIENTE, HECHO, SALTADO }
enum class EstadoDia { PLANIFICADO, EN_CURSO, CERRADO }

data class Item(
    val tipo: Tipo,
    val titulo: String = tipo.titulo,
    val estado: Estado = Estado.PENDIENTE,
    val motivo: String = "",
    val minutos: Int = 0,
    val opcional: Boolean = false,
    val enVentana: Boolean? = null,
    val id: String = nuevoId()
)

/** Un tramo de trabajo. "reloj" es el reloj interno, que no cambia al mover la hora. */
data class Tramo(
    val inicio: Long,
    val inicioReloj: Long,
    val arranque: Int,
    val fin: Long? = null,
    val finReloj: Long? = null,
    val duracion: Long = 0L,
    val id: String = nuevoId()
)

data class Evento(val tipo: String, val hora: Long, val reloj: Long, val fecha: String, val id: String = nuevoId())

data class Dia(
    val fecha: String,
    val trabajo: Boolean,
    val estado: EstadoDia = EstadoDia.PLANIFICADO,
    val items: List<Item> = emptyList(),
    val tramos: List<Tramo> = emptyList(),
    val desperto: Long? = null,
    val cierreTardio: Boolean = false,
    val prioridad: String = "",
    val motivos: List<String> = emptyList(),
    val movidos: Int = 0,
    val id: String = nuevoId()
) {
    val abierto get() = tramos.firstOrNull { it.fin == null }
}

/** Las horas del día se guardan como minutos desde la medianoche. */
data class Perfil(
    val dias: List<Boolean> = listOf(true, true, true, true, true, false, false),
    val metaDia: Int = 360,
    val metaSemana: Int = 1800,
    val paseos: Int = 3,
    val ejercicioVeces: Int = 3,
    val ejercicioMin: Int = 20,
    val desayunoTras: Int = 60,
    val comidaDesde: Int = 12 * 60,
    val comidaHasta: Int = 15 * 60,
    val cenaDesde: Int = 19 * 60,
    val cenaHasta: Int = 22 * 60,
    val sueno: Int = 23 * 60,
    val noMasTrabajo: Int = 22 * 60,
    val diaRevision: Int = 7,
    val id: String = nuevoId()
)

/** Lo que quedó preparado para una fecha futura. */
data class Plan(val bloques: List<Item> = emptyList(), val prioridad: String = "")

data class Datos(
    val perfil: Perfil = Perfil(),
    val dias: Map<String, Dia> = emptyMap(),
    val excepciones: Map<String, Boolean> = emptyMap(),
    val planes: Map<String, Plan> = emptyMap(),
    val eventos: List<Evento> = emptyList()
)

/** Momento actual: hora de pared (ya protegida), reloj interno y número de arranque. */
data class Ahora(val hora: Long, val reloj: Long, val arranque: Int)
