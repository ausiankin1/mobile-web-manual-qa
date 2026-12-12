package com.example.qatracker

import com.example.qatracker.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.MultipartBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

data class Expense(
    val id: Int,
    val title: String,
    val amount: Double,
    val category: String,
    val latitude: Double?,
    val longitude: Double?,
    @Json(name = "spent_on") val spentOn: String,
    @Json(name = "receipt_url") val receiptUrl: String?,
    @Json(name = "created_at") val createdAt: String,
)

data class ExpenseRequest(
    val title: String,
    val amount: Double,
    val category: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
)

data class Summary(
    val total: Double,
    val count: Int,
    @Json(name = "by_category") val byCategory: Map<String, Double>,
)

data class Task(
    val id: Int,
    val title: String,
    val done: Boolean,
    @Json(name = "created_at") val createdAt: String,
)

data class TaskRequest(val title: String)

data class TaskPatch(val done: Boolean)

interface ApiService {
    @GET("api/expenses")
    suspend fun getExpenses(): Response<List<Expense>>

    @GET("api/summary")
    suspend fun getSummary(): Response<Summary>

    @POST("api/expenses")
    suspend fun createExpense(@Body body: ExpenseRequest): Response<Expense>

    @DELETE("api/expenses/{id}")
    suspend fun deleteExpense(@Path("id") id: Int): Response<Unit>

    @Multipart
    @POST("api/expenses/{id}/receipt")
    suspend fun uploadReceipt(@Path("id") id: Int, @Part file: MultipartBody.Part): Response<Expense>

    @GET("api/tasks")
    suspend fun getTasks(): Response<List<Task>>

    @POST("api/tasks")
    suspend fun createTask(@Body body: TaskRequest): Response<Task>

    @PATCH("api/tasks/{id}")
    suspend fun patchTask(@Path("id") id: Int, @Body body: TaskPatch): Response<Task>

    @DELETE("api/tasks/{id}")
    suspend fun deleteTask(@Path("id") id: Int): Response<Unit>
}

object ApiClient {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

    private val http = OkHttpClient.Builder()
        .callTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
        .build()

    val service: ApiService = Retrofit.Builder()
        .baseUrl(BuildConfig.BASE_URL)
        .client(http)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(ApiService::class.java)
}
