package com.example.misgastosmvp

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST

sealed class EstadoRed<out T> {
    object Inactivo : EstadoRed<Nothing>()
    object Cargando : EstadoRed<Nothing>()
    data class Exito<T>(val datos: T) : EstadoRed<T>()
    data class Error(val mensaje: String) : EstadoRed<Nothing>()
}

data class LoginRequest(val email: String, val password: String)
data class LoginResponse(val token: String)

interface GastosApi {
    @POST("posts")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("posts")
    suspend fun sincronizar(@Body gastos: List<Gasto>): Response<Unit>
}

object RetrofitClient {
    val api: GastosApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://jsonplaceholder.typicode.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GastosApi::class.java)
    }
}

object SeguridadYAlertas {
    fun validarInputs(texto: String, montoStr: String): Boolean {
        val monto = montoStr.toDoubleOrNull() ?: return false
        return texto.trim().isNotEmpty() && monto > 0.0
    }

    fun guardarTokenCifrado(context: Context, token: String) {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        val prefs = EncryptedSharedPreferences.create(
            context,
            "boveda_segura_gastos",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
        prefs.edit().putString("jwt_token", token).apply()
    }

    fun lanzarAlertaPresupuesto(context: Context, gastado: Double, limite: Double) {
        if (limite <= 0) return
        val porcentaje = (gastado / limite) * 100
        if (porcentaje >= 80.0) {
            val channelId = "alerta_presupuesto_id"
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(channelId, "Presupuesto", NotificationManager.IMPORTANCE_HIGH)
                manager.createNotificationChannel(channel)
            }
            val notif = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Alerta de Presupuesto")
                .setContentText("Has superado el 80% de tu presupuesto semanal (${porcentaje.toInt()}%).")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            manager.notify(1, notif)
        }
    }
}