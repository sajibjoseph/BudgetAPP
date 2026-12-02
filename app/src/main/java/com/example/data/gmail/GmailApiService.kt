package com.example.data.gmail

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GmailProfileResponse(
    @Json(name = "emailAddress") val emailAddress: String? = null
)

@JsonClass(generateAdapter = true)
data class GmailMessageListResponse(
    @Json(name = "messages") val messages: List<GmailMessageRef>? = null,
    @Json(name = "resultSizeEstimate") val resultSizeEstimate: Int? = null
)

@JsonClass(generateAdapter = true)
data class GmailMessageRef(
    @Json(name = "id") val id: String,
    @Json(name = "threadId") val threadId: String? = null
)

@JsonClass(generateAdapter = true)
data class GmailMessageDetail(
    @Json(name = "id") val id: String,
    @Json(name = "snippet") val snippet: String? = null,
    @Json(name = "internalDate") val internalDate: String? = null,
    @Json(name = "payload") val payload: GmailPayload? = null
)

@JsonClass(generateAdapter = true)
data class GmailPayload(
    @Json(name = "mimeType") val mimeType: String? = null,
    @Json(name = "headers") val headers: List<GmailHeader>? = null,
    @Json(name = "body") val body: GmailBody? = null,
    @Json(name = "parts") val parts: List<GmailPayload>? = null
)

@JsonClass(generateAdapter = true)
data class GmailHeader(
    @Json(name = "name") val name: String,
    @Json(name = "value") val value: String
)

@JsonClass(generateAdapter = true)
data class GmailBody(
    @Json(name = "data") val data: String? = null,
    @Json(name = "size") val size: Int? = null
)

interface GmailApiService {

    @GET("gmail/v1/users/me/profile")
    suspend fun getProfile(
        @Header("Authorization") bearerToken: String
    ): GmailProfileResponse

    @GET("gmail/v1/users/me/messages")
    suspend fun listMessages(
        @Header("Authorization") bearerToken: String,
        @Query("q") query: String,
        @Query("maxResults") maxResults: Int = 35
    ): GmailMessageListResponse

    @GET("gmail/v1/users/me/messages/{id}")
    suspend fun getMessage(
        @Header("Authorization") bearerToken: String,
        @Path("id") messageId: String,
        @Query("format") format: String = "full"
    ): GmailMessageDetail

    companion object {
        const val GMAIL_READONLY_SCOPE = "https://www.googleapis.com/auth/gmail.readonly"
        const val FINANCIAL_SEARCH_QUERY =
            "(statement OR \"credit card\" OR \"payment due\" OR \"minimum due\" OR \"balance due\" OR debited OR credited OR \"transaction alert\" OR \"card ending\" OR \"direct deposit\" OR receipt) newer_than:90d"

        fun create(): GmailApiService {
            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
            val okHttp = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
            return Retrofit.Builder()
                .baseUrl("https://gmail.googleapis.com/")
                .client(okHttp)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(GmailApiService::class.java)
        }
    }
}
