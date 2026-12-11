package com.rate.calculator.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** A problem talking to GitHub that is worth showing to the user as-is. */
class GistException(message: String, val code: Int = 0) : Exception(message)

data class GistFile(val name: String, val content: String)

/**
 * Minimal GitHub gist API: read one file, write one file.
 *   GET   /gists/{id}
 *   PATCH /gists/{id}   {"files": {"<name>": {"content": "..."}}}
 * Network errors surface as IOException; API errors as [GistException].
 */
class GistClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
) {

    /**
     * Reads [preferredName] from the gist. If the gist has no file of that name
     * but exactly one file, that file is used (its real name is in the result).
     */
    suspend fun fetch(gistId: String, token: String, preferredName: String): GistFile =
        withContext(Dispatchers.IO) {
            val body = call(request(gistId, token).get().build())
            val files = runCatching { Json.parseToJsonElement(body).jsonObject["files"]?.jsonObject }.getOrNull()
                ?: throw GistException("Unexpected reply from GitHub")
            if (files.isEmpty()) throw GistException("The gist has no files")

            val name = when {
                preferredName in files -> preferredName
                files.size == 1 -> files.keys.first()
                else -> throw GistException(
                    "No file named \"$preferredName\" in the gist. Files there: ${files.keys.joinToString()}",
                )
            }
            val file = files.getValue(name).jsonObject
            val truncated = file["truncated"]?.jsonPrimitive?.booleanOrNull == true
            val inline = file["content"]?.jsonPrimitive?.contentOrNull
            val content = if (!truncated && inline != null) inline else {
                val raw = file["raw_url"]?.jsonPrimitive?.contentOrNull
                    ?: throw GistException("Couldn't read \"$name\" from the gist")
                call(Request.Builder().url(raw).header("Authorization", "Bearer $token").get().build())
            }
            GistFile(name, content)
        }

    suspend fun push(gistId: String, token: String, fileName: String, content: String) {
        withContext(Dispatchers.IO) {
            val json = buildJsonObject {
                putJsonObject("files") { putJsonObject(fileName) { put("content", content) } }
            }.toString()
            call(request(gistId, token).patch(json.toRequestBody("application/json".toMediaType())).build())
        }
    }

    private fun request(gistId: String, token: String) = Request.Builder()
        .url("https://api.github.com/gists/$gistId")
        .header("Accept", "application/vnd.github+json")
        .header("Authorization", "Bearer $token")
        .header("X-GitHub-Api-Version", "2022-11-28")

    private fun call(request: Request): String =
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw GistException(describe(response.code, text), response.code)
            text
        }

    private fun describe(code: Int, body: String): String {
        val apiMessage = runCatching {
            (Json.parseToJsonElement(body) as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        val base = when (code) {
            401 -> "GitHub rejected the token. It may be wrong or expired"
            403 -> "GitHub denied access (the token may lack the gist permission, or you hit a rate limit)"
            404 -> "Gist not found. Check the gist ID, and that the token has the gist permission"
            else -> "GitHub error"
        }
        return "$base ($code)" + (apiMessage?.let { ": $it" } ?: "")
    }
}
