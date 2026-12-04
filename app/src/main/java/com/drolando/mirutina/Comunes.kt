package com.drolando.mirutina

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val Fondo = Color(0xFF101418)
val Panel = Color(0xFF1A2027)
val Verde = Color(0xFF4FD1A5)
val Ambar = Color(0xFFF2C46D)
val Texto = Color(0xFFEDF1F4)
val Gris = Color(0xFF93A0AC)

private val es = Locale("es", "CO")
fun fechaLarga(f: LocalDate): String =
    f.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", es)).replaceFirstChar { it.uppercase() }
fun hora(ms: Long): String = Reglas.local(ms).format(DateTimeFormatter.ofPattern("h:mm a", es))
fun horaDelDia(min: Int): String =
    java.time.LocalTime.of(min / 60 % 24, min % 60).format(DateTimeFormatter.ofPattern("h:mm a", es))
fun lapso(ms: Long): String {
    val m = ms / 60000
    return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
}

@Composable
fun Tarjeta(color: Color = Panel, contenido: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(color, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), content = contenido
    )
}

@Composable
fun Titulo(texto: String) = Text(texto, color = Gris, fontSize = 13.sp, fontWeight = FontWeight.Bold)

/** Fila para elegir una opción o varias. */
@Composable
fun Opcion(texto: String, marcada: Boolean, alPulsar: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(marcada, { alPulsar() })
        TextButton(alPulsar) { Text(texto, color = Texto) }
    }
}

@Composable
fun Ventana(
    titulo: String, alCerrar: () -> Unit, boton: String, alAceptar: () -> Unit,
    otro: String = "Cancelar", alOtro: () -> Unit = alCerrar,
    contenido: @Composable ColumnScope.() -> Unit
) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(titulo) },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), content = contenido) },
        confirmButton = { TextButton(alAceptar) { Text(boton) } },
        dismissButton = { TextButton(alOtro) { Text(otro) } }
    )
}
