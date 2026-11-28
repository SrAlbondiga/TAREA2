package com.example.misgastosmvp

import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    var autenticado by remember { mutableStateOf(false) }
                    if (!autenticado) {
                        PantallaLogin(
                            activity = this,
                            onLoginExitoso = { autenticado = true }
                        )
                    } else {
                        PantallaGastos()
                    }
                }
            }
        }
    }
}

@Composable
fun PantallaLogin(activity: FragmentActivity, onLoginExitoso: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("usuario@correo.com") }
    var password by remember { mutableStateOf("123456") }
    var estado by remember { mutableStateOf<EstadoRed<String>>(EstadoRed.Inactivo) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Control de Gastos", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Correo") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Contraseña") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                if (email.isBlank() || password.isBlank()) {
                    estado = EstadoRed.Error("Completa todos los campos")
                    return@Button
                }
                scope.launch {
                    estado = EstadoRed.Cargando
                    try {
                        val res = RetrofitClient.api.login(LoginRequest(email, password))
                        if (res.isSuccessful) {
                            SeguridadYAlertas.guardarTokenCifrado(context, "jwt_token_seguro_2026")
                            estado = EstadoRed.Exito("OK")
                            onLoginExitoso()
                        } else {
                            estado = EstadoRed.Error("Error del servidor: ${res.code()}")
                        }
                    } catch (e: Exception) {
                        estado = EstadoRed.Error("Sin conexión: ${e.message}")
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Iniciar Sesión")
        }

        Spacer(Modifier.height(8.dp))

        OutlinedButton(
            onClick = {
                val executor = ContextCompat.getMainExecutor(activity)
                val prompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        onLoginExitoso()
                    }
                })
                val info = BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Acceso Biométrico")
                    .setSubtitle("Usa tu huella para entrar")
                    .setNegativeButtonText("Cancelar")
                    .build()
                prompt.authenticate(info)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Entrar con Huella Digital")
        }

        Spacer(Modifier.height(12.dp))
        when (val s = estado) {
            is EstadoRed.Cargando -> CircularProgressIndicator()
            is EstadoRed.Error -> Text(s.mensaje, color = MaterialTheme.colorScheme.error)
            else -> {}
        }
    }
}

@Composable
fun PantallaGastos() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { AppDatabase.getDatabase(context) }
    val dao = db.gastoDao()

    var descripcion by remember { mutableStateOf("") }
    var monto by remember { mutableStateOf("") }
    var listaGastos by remember { mutableStateOf<List<Gasto>>(emptyList()) }
    var catIdDefault by remember { mutableStateOf(1) }
    val presupuestoSemanal = 1000.0

    LaunchedEffect(Unit) {
        val id = dao.insertarCategoria(Categoria(nombre = "General", colorHex = "#4CAF50")).toInt()
        catIdDefault = id
        dao.insertarPresupuesto(Presupuesto(categoriaId = id, montoLimite = presupuestoSemanal, mes = "Noviembre"))
        listaGastos = dao.obtenerGastos()
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Mis Gastos (Presupuesto: $$presupuestoSemanal)", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))

        val totalGastado = listaGastos.sumOf { it.monto }
        val restante = (presupuestoSemanal - totalGastado).coerceAtLeast(0.0)
        AndroidView(
            factory = { ctx -> PieChart(ctx) },
            update = { chart ->
                val entries = listOf(
                    PieEntry(totalGastado.toFloat(), "Gastado"),
                    PieEntry(restante.toFloat(), "Disponible")
                )
                val dataSet = PieDataSet(entries, "").apply {
                    colors = listOf(Color.RED, Color.GREEN)
                    valueTextSize = 12f
                }
                chart.data = PieData(dataSet)
                chart.description.isEnabled = false
                chart.invalidate()
            },
            modifier = Modifier.fillMaxWidth().height(160.dp)
        )

        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = descripcion, onValueChange = { descripcion = it }, label = { Text("Concepto del gasto") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(value = monto, onValueChange = { monto = it }, label = { Text("Monto ($)") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (!SeguridadYAlertas.validarInputs(descripcion, monto)) {
                        Toast.makeText(context, "Ingresa concepto y monto válido", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    scope.launch {
                        dao.insertarGasto(Gasto(descripcion = descripcion, monto = monto.toDouble(), fecha = System.currentTimeMillis(), categoriaId = catIdDefault))
                        listaGastos = dao.obtenerGastos()
                        val nuevoTotal = dao.obtenerTotalGastado() ?: 0.0
                        SeguridadYAlertas.lanzarAlertaPresupuesto(context, nuevoTotal, presupuestoSemanal)
                        descripcion = ""
                        monto = ""
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("Agregar") }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        try {
                            RetrofitClient.api.sincronizar(listaGastos)
                            Toast.makeText(context, "Sincronizado con la nube", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, "Error al sincronizar", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("Sincronizar") }
        }

        Spacer(Modifier.height(12.dp))
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(listaGastos) { gasto ->
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(gasto.descripcion, style = MaterialTheme.typography.titleMedium)
                            Text("$${gasto.monto}")
                        }
                        Row {
                            TextButton(onClick = {
                                scope.launch {
                                    dao.actualizarGasto(gasto.copy(monto = gasto.monto + 10.0))
                                    listaGastos = dao.obtenerGastos()
                                }
                            }) { Text("+$10") }
                            TextButton(onClick = {
                                scope.launch {
                                    dao.eliminarGasto(gasto)
                                    listaGastos = dao.obtenerGastos()
                                }
                            }) { Text("Borrar") }
                        }
                    }
                }
            }
        }
    }
}