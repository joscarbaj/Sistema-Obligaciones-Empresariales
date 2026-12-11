package hn.unicah.grupojd

import com.google.gson.Gson
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit

// Los nombres coinciden con los servicios originales de Electron / SQL Server.
data class Envelope<T>(val ok: Boolean, val datos: T?, val mensaje: String? = null)
data class ApiError(val mensaje: String?)
data class LoginRequest(val usuario: String, val password: String)
data class User(val id_usuario: Int, val nombre_usuario: String, val nombre_completo: String, val correo: String?)
data class Session(val token: String, val usuario: User)
data class Company(val id_empresa: Int, val codigo: String, val nombre: String, val nombre_comercial: String?, val rtn: String?, val rubro: String?, val direccion: String?, val telefono: String?, val correo: String?, val activo: Boolean)
data class Kind(val id_tipo_obligacion: Int, val nombre: String, val dias_alerta_default: Int)
data class Catalogs(val empresas: List<Company>, val tipos: List<Kind>, val usuarios: List<User>)
data class Summary(val empresas: Int, val activas: Int, val proximas: Int, val vencidas: Int, val atendidas: Int)
data class Obligation(
    val id_obligacion: Long, val id_empresa: Int = 0, val empresa: String? = null,
    val id_tipo_obligacion: Int = 0, val tipo_obligacion: String? = null,
    val codigo: String, val titulo: String, val descripcion: String? = null,
    val fecha_inicio: String? = null, val fecha_vencimiento: String,
    val dias_alerta: Int = 0, val monto_referencia: Double? = null,
    val responsable_usuario: Int? = null, val responsable: String? = null,
    val prioridad: String, val estado: String, val requiere_renovacion: Boolean = false,
    val dias_restantes: Int? = null
)
data class Dashboard(val resumen: Summary, val proximas: List<Obligation>)
data class ObligationInput(val id_empresa: Int, val id_tipo_obligacion: Int, val codigo: String, val titulo: String, val descripcion: String, val fecha_inicio: String, val fecha_vencimiento: String, val dias_alerta: Int, val monto_referencia: String?, val responsable_usuario: Int?, val prioridad: String, val requiere_renovacion: Boolean)
data class Saved(val id_obligacion: Long)
data class StateInput(val estado: String)
interface JdApi {
    @GET("api/health") suspend fun health(): Envelope<Map<String, String>>
    @POST("api/auth/login") suspend fun login(@Body request: LoginRequest): Envelope<Session>
    @POST("api/auth/logout") suspend fun logout(): Envelope<Map<String, Any>>
    @GET("api/dashboard") suspend fun dashboard(): Envelope<Dashboard>
    @GET("api/empresas") suspend fun companies(): Envelope<List<Company>>
    @GET("api/catalogos") suspend fun catalogs(): Envelope<Catalogs>
    @GET("api/obligaciones") suspend fun obligations(): Envelope<List<Obligation>>
    @POST("api/obligaciones") suspend fun create(@Body data: ObligationInput): Envelope<Saved>
    @PUT("api/obligaciones/{id}") suspend fun update(@Path("id") id: Long, @Body data: ObligationInput): Envelope<Saved>
    @PATCH("api/obligaciones/{id}/estado") suspend fun state(@Path("id") id: Long, @Body data: StateInput): Envelope<Saved>
}
class ApiClient(base: String) {
    @Volatile var token: String? = null
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder().apply { token?.let { header("Authorization", "Bearer $it") } }.build()
            chain.proceed(request)
        }.build()
    val api: JdApi = Retrofit.Builder().baseUrl(base.trim().trimEnd('/') + "/")
        .client(client).addConverterFactory(GsonConverterFactory.create()).build().create(JdApi::class.java)
}
fun <T> Envelope<T>.value(): T = if (ok && datos != null) datos else throw IllegalStateException(mensaje ?: "Respuesta inválida del servidor.")
fun readableError(e: Throwable): String = when (e) {
    is retrofit2.HttpException -> runCatching { Gson().fromJson(e.response()?.errorBody()?.string(), ApiError::class.java)?.mensaje }.getOrNull() ?: "Error HTTP ${e.code()}"
    is java.io.IOException -> "No se pudo conectar. Verifique la URL, la red y que la API esté ejecutándose."
    else -> e.message ?: "Ocurrió un error."
}
