import com.drolando.mirutina.*
import java.time.*

fun ms(dia: Int, h: Int, m: Int = 0) =
    LocalDateTime.of(2026, 12, dia, h, m).atZone(ZoneId.of("America/Bogota")).toInstant().toEpochMilli()
fun t(dia: Int, h: Int, m: Int = 0) = Ahora(ms(dia, h, m), ms(dia, h, m), 1)

fun main() {
    Reglas.zona = ZoneId.of("America/Bogota")
    val vie = "2026-12-04"; val sab = "2026-12-05"
    var d = Reglas.abrirHoy(Datos(), t(4, 8))
    var dia = d.dias.getValue(vie)
    check(dia.trabajo && dia.items.count { it.tipo.esPaseo } == 3)
    check(dia.items.any { it.tipo == Tipo.EJERCICIO })
    // empezar sin el paseo previo lo salta, no bloquea
    d = Reglas.empezar(d, vie, t(4, 15, 20))
    check(d.dias.getValue(vie).items.first { it.tipo == Tipo.PASEO_ANTES }.estado == Estado.SALTADO)
    // de madrugada sigue siendo el mismo día
    check(Reglas.actual(Reglas.abrirHoy(d, t(5, 2)), t(5, 2))!!.fecha == vie)
    d = Reglas.terminar(d, vie, t(5, 2, 20))
    dia = d.dias.getValue(vie)
    check(dia.cierreTardio && Reglas.trabajado(dia, t(5, 3)) == 11 * 3600_000L)
    // replanificar: el bloque pasa a mañana, el ancla queda saltada
    val ej = dia.items.first { it.tipo == Tipo.EJERCICIO }
    val paseo = dia.items.first { it.tipo == Tipo.PASEO_VOLVER }
    d = Reglas.replanificar(d, vie, mapOf(ej.id to Reglas.Decision.MANANA, paseo.id to Reglas.Decision.MANANA), t(5, 2, 30))
    check(d.dias.getValue(vie).movidos == 1)
    check(d.dias.getValue(vie).items.first { it.id == paseo.id }.estado == Estado.SALTADO)
    d = Reglas.cerrarDia(d, vie, "Llamar al banco", true, listOf("Cansancio"), t(5, 2, 40))
    check(d.dias.getValue(vie).items.none { it.estado == Estado.PENDIENTE })
    d = Reglas.abrirHoy(d, t(5, 10))
    dia = d.dias.getValue(sab)
    check(!dia.trabajo && dia.items.none { it.tipo == Tipo.PASEO_ANTES || it.tipo == Tipo.PASEO_VOLVER })
    check(dia.items.any { it.tipo == Tipo.PASEO_TARDE })
    check(dia.items.count { it.tipo == Tipo.PASEO_VOLVER } == 0 && dia.items.count { it.tipo.esAncla && it.tipo.esPaseo } == 2)
    check(dia.items.first { it.tipo == Tipo.EJERCICIO }.opcional)
    check(dia.items.any { it.titulo == "Llamar al banco" } && dia.prioridad == "Llamar al banco")
    check(Reglas.ventana(d, dia, Tipo.DESAYUNO) == null)
    check(Reglas.ventana(d, dia, Tipo.COMIDA)!!.first == ms(5, 13, 30))
    // excepción solo para esa fecha
    d = Reglas.excepcion(d, LocalDate.parse(sab), true)
    check(d.dias.getValue(sab).trabajo && !Reglas.esTrabajo(d, LocalDate.parse("2026-12-12")))
    d = Reglas.excepcion(d, LocalDate.parse(sab), false)
    check(d.excepciones.isEmpty())
    // cambiar la hora del celular no altera la hora registrada
    val antes = Ahora(ms(5, 10), 1000, 1)
    check(Reglas.horaCoherente(ms(5, 20), 61_000, 1, antes) == ms(5, 10, 1))
    check(Reglas.horaCoherente(ms(5, 20), 500, 2, antes) == ms(5, 20))
    val s = Reglas.semana(d, LocalDate.parse(sab), t(5, 12))
    check(s.paseosTotal == 3 && s.horas[4] == 11 * 3600_000L) { s.toString() }
    println("TODAS LAS PRUEBAS PASAN")
}
