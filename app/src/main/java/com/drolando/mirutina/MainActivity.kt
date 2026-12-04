package com.drolando.mirutina

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private lateinit var almacen: Almacen
    private var datos by mutableStateOf(Datos())
    private var ahora by mutableStateOf(Ahora(0, 0, 0))
    private var preguntarTrabajo by mutableStateOf(false)

    private fun cambiar(f: (Datos, Ahora) -> Datos) {
        ahora = almacen.ahora()
        datos = f(datos, ahora)
        almacen.guardar(datos)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        almacen = Almacen(applicationContext)
        datos = almacen.cargar()
        // Si la app se cerró con un trabajo abierto, se pregunta.
        preguntarTrabajo = savedInstanceState == null && datos.dias.values.any { it.abierto != null }
        cambiar { d, a -> Reglas.abrirHoy(d, a) }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Verde, background = Fondo, surface = Fondo)) {
                Surface(Modifier.fillMaxSize(), color = Fondo) { Principal() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        cambiar { d, a -> Reglas.abrirHoy(d, a) }
    }

    @Composable
    private fun Principal() {
        var vista by remember { mutableStateOf("Hoy") }
        LaunchedEffect(Unit) {
            var vueltas = 0
            while (true) {
                delay(1000)
                ahora = almacen.ahora()
                // Cambio de día con la app abierta.
                if (++vueltas % 60 == 0) cambiar { d, a -> Reglas.abrirHoy(d, a) }
            }
        }
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("Hoy", "Semana", "Ajustes").forEach {
                    TextButton({ vista = it }) { Text(it, color = if (vista == it) Verde else Gris) }
                }
            }
            when (vista) {
                "Semana" -> PantallaSemana(datos, ahora, ::cambiar)
                "Ajustes" -> PantallaAjustes(datos.perfil) { p ->
                    cambiar { d, a -> Reglas.guardarPerfil(d, p, a) }
                    vista = "Hoy"
                }
                else -> PantallaHoy(datos, ahora, ::cambiar)
            }
        }

        val abierto = datos.dias.values.firstOrNull { it.abierto != null }
        if (preguntarTrabajo && abierto != null) {
            Ventana(
                "Trabajo abierto", { preguntarTrabajo = false },
                "Cerrarlo ahora", {
                    cambiar { d, a -> Reglas.terminar(d, abierto.fecha, a) }
                    preguntarTrabajo = false
                },
                "Sigue en curso", { preguntarTrabajo = false }
            ) {
                Text("Tienes un trabajo abierto desde las ${hora(abierto.abierto!!.inicio)} (según tu teléfono). ¿Sigue en curso o lo cierras ahora?")
            }
        }
    }
}
