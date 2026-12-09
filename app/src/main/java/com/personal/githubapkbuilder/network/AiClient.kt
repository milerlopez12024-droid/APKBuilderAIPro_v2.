package com.personal.githubapkbuilder.network

import com.personal.githubapkbuilder.data.AiProvider
import com.personal.githubapkbuilder.domain.ProjectFile
import com.personal.githubapkbuilder.domain.ZipPrePatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(240, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val systemInstructions = """
        Eres un Ingeniero Senior de Android (Kotlin 2.0 + Jetpack Compose Material 3).
        Tu tarea es generar o parchar un proyecto Android 100% compilable para Gradle 8.9 (Kotlin DSL .kts), compileSdk = 35, minSdk = 26, Java 21.
        OBLIGATORIO incluir en la lista 'files':
        - settings.gradle.kts
        - build.gradle.kts
        - gradle.properties
        - app/build.gradle.kts (con buildFeatures { compose = true })
        - app/src/main/AndroidManifest.xml (con FileProvider usando android:authorities="''}{applicationId}.provider")
        - app/src/main/res/values/strings.xml
        - app/src/main/res/drawable/ic_launcher_background.xml
        - app/src/main/res/drawable/ic_launcher_foreground.xml
        - app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml
        - .github/workflows/build_apk.yml
        - Código fuente Kotlin completo en app/src/main/java/...

        IMPORTANTE: Asegúrate de que las comillas y barras invertidas dentro de "content" estén válidamente escapadas para JSON estándar.
        Responde ÚNICAMENTE con un JSON válido (sin markdown ni texto fuera del JSON) con este formato exacto:
        {
          "app_name": "NombreApp",
          "files": [
            {"path": "settings.gradle.kts", "content": "..."},
            {"path": "app/build.gradle.kts", "content": "..."}
          ]
        }
    """.trimIndent()

    suspend fun generateOrPatchProject(
        provider: AiProvider,
        apiKey: String,
        prompt: String,
        baseZipFiles: List<ProjectFile> = emptyList()
    ): Result<Pair<String, List<ProjectFile>>> = withContext(Dispatchers.IO) {
        try {
            if (apiKey.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Configura tu API Key de " + provider.displayName))
            }

            val fullUserPrompt = buildString {
                append("INSTRUCCIÓN DEL USUARIO:\n")
                append(prompt)
                append("\n")
                if (baseZipFiles.isNotEmpty()) {
                    append("\nARCHIVOS DEL PROYECTO BASE A PARCHAR/MODIFICAR:\n")
                    baseZipFiles.take(35).forEach { file ->
                        append("--- FILE: ")
                        append(file.path)
                        append(" ---\n")
                        append(file.content)
                        append("\n")
                    }
                }
            }

            val rawResponse = when (provider) {
                AiProvider.GEMINI -> callGemini(apiKey, fullUserPrompt)
                AiProvider.OPENAI -> callOpenAiCompatible(
                    host = "api." + "openai.com",
                    pathSegments = listOf("v1", "chat", "completions"),
                    model = provider.defaultModel,
                    apiKey = apiKey,
                    userPrompt = fullUserPrompt
                )
                AiProvider.GROQ -> callOpenAiCompatible(
                    host = "api." + "groq.com",
                    pathSegments = listOf("openai", "v1", "chat", "completions"),
                    model = provider.defaultModel,
                    apiKey = apiKey,
                    userPrompt = fullUserPrompt
                )
            }.getOrElse { return@withContext Result.failure(it) }

            val cleanJson = extractJsonObject(rawResponse)
            val rootObj = JSONObject(cleanJson)
            val appName = rootObj.optString("app_name", "GeneratedApp").ifBlank { "GeneratedApp" }
            val filesArray = rootObj.getJSONArray("files")

            val rawProjectFiles = mutableListOf<ProjectFile>()
            for (i in 0 until filesArray.length()) {
                val item = filesArray.getJSONObject(i)
                val path = item.getString("path")
                val content = item.getString("content")
                rawProjectFiles.add(ProjectFile(path, content))
            }

            val uniqueSuffix = (System.currentTimeMillis() % 100000).toString()
            val patchedFiles = ZipPrePatcher.patchAndValidate(rawProjectFiles, uniqueSuffix)
                .getOrElse { return@withContext Result.failure(it) }

            Result.success(appName to patchedFiles)
        } catch (e: Exception) {
            Result.failure(Exception("Error procesando proyecto IA: " + e.message, e))
        }
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        val sliced = if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
        // Reparar escapes inválidos como "\ " o "\$" que suelen aparecer en comentarios/strings Kotlin
        return sliced.replace(Regex("""\\([^"\\/bfnrtu])"""), "$1")
    }

    private fun callGemini(apiKey: String, userPrompt: String): Result<String> {
        val url = HttpUrl.Builder()
            .scheme("https")
            .host("generativelanguage." + "googleapis.com")
            .addPathSegments("v1beta/models/gemini-3.8-flash:generateContent")
            .addQueryParameter("key", apiKey)
            .build()

        val bodyJson = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject { put("text", systemInstructions) })
                })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", userPrompt) })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", 0.2)
                put("responseMimeType", "application/json")
            })
        }.toString()

        val req = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(req).execute().use { res ->
            val str = res.body?.string() ?: ""
            if (!res.isSuccessful) return Result.failure(Exception("Gemini HTTP " + res.code + ": " + str))
            val root = json.parseToJsonElement(str).jsonObject
            val text = root["candidates"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")?.jsonObject
                ?.get("parts")?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("text")?.jsonPrimitive?.content
                ?: return Result.failure(Exception("Respuesta vacía de Gemini"))
            return Result.success(text)
        }
    }

    private fun callOpenAiCompatible(
        host: String,
        pathSegments: List<String>,
        model: String,
        apiKey: String,
        userPrompt: String
    ): Result<String> {
        val urlBuilder = HttpUrl.Builder()
            .scheme("https")
            .host(host)
        pathSegments.forEach { urlBuilder.addPathSegment(it) }
        val url = urlBuilder.build()

        val bodyJson = buildJsonObject {
            put("model", model)
            put("temperature", 0.2)
            put("response_format", buildJsonObject { put("type", "json_object") })
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "system")
                    put("content", systemInstructions)
                })
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }.toString()

        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer " + apiKey)
            .post(bodyJson.toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(req).execute().use { res ->
            val str = res.body?.string() ?: ""
            if (!res.isSuccessful) return Result.failure(Exception("API HTTP " + res.code + ": " + str))
            val root = json.parseToJsonElement(str).jsonObject
            val text = root["choices"]?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("message")?.jsonObject
                ?.get("content")?.jsonPrimitive?.content
                ?: return Result.failure(Exception("Respuesta vacía del modelo"))
            return Result.success(text)
        }
    }
}
