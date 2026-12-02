package com.example.data.translate

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GoogleTranslateRequest(
    @Json(name = "q") val queries: List<String>,
    @Json(name = "target") val target: String,
    @Json(name = "source") val source: String? = null,
    @Json(name = "format") val format: String = "text"
)

@JsonClass(generateAdapter = true)
data class GoogleTranslateResponse(
    @Json(name = "data") val data: GoogleTranslateData?
)

@JsonClass(generateAdapter = true)
data class GoogleTranslateData(
    @Json(name = "translations") val translations: List<GoogleTranslateItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GoogleTranslateItem(
    @Json(name = "translatedText") val translatedText: String,
    @Json(name = "detectedSourceLanguage") val detectedSourceLanguage: String? = null
)

interface GoogleTranslateApi {
    @POST("language/translate/v2")
    suspend fun translateBatch(
        @Query("key") apiKey: String,
        @Body body: GoogleTranslateRequest
    ): GoogleTranslateResponse
}

class GoogleTranslateFallbackClient {
    private val api: GoogleTranslateApi by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()

        Retrofit.Builder()
            .baseUrl("https://translation.googleapis.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(GoogleTranslateApi::class.java)
    }

    fun isConfigured(): Boolean {
        val key = BuildConfig.GOOGLE_TRANSLATE_API_KEY
        return key.isNotBlank() && key != "YOUR_GOOGLE_TRANSLATE_API_KEY"
    }

    suspend fun translateTexts(
        texts: List<String>,
        sourceLang: String?,
        targetLang: String
    ): List<GoogleTranslateItem> {
        if (!isConfigured()) {
            throw IllegalStateException(
                "Chưa cấu hình GOOGLE_TRANSLATE_API_KEY trong Secrets của AI Studio."
            )
        }
        val cleanedSource = sourceLang?.takeIf { it.isNotBlank() && it != "auto" && it != "und" }
        val response = api.translateBatch(
            apiKey = BuildConfig.GOOGLE_TRANSLATE_API_KEY,
            body = GoogleTranslateRequest(
                queries = texts,
                target = targetLang,
                source = cleanedSource
            )
        )
        return response.data?.translations ?: emptyList()
    }
}
