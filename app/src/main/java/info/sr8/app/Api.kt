package info.sr8.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class ApiError(val code: Int, message: String) : Exception(message)

object Api {
    suspend fun request(
        endpoint: String,
        action: String,
        body: JSONObject? = null,
        token: String? = Session.current?.token,
    ): JSONObject = withContext(Dispatchers.IO) {
        val conn = URL(BuildConfig.API_BASE + endpoint + "?action=" + action).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("Accept", "application/json")
            if (token != null) conn.setRequestProperty("X-Auth-Token", token)
            if (body != null) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            val json = try { JSONObject(text) } catch (e: Exception) { JSONObject() }
            if (code >= 400 || json.has("error")) {
                throw ApiError(code, json.optString("error").ifBlank { "Помилка сервера ($code)" })
            }
            json
        } catch (e: IOException) {
            throw ApiError(0, "Немає з'єднання з сервером")
        } finally {
            conn.disconnect()
        }
    }

    suspend fun client(action: String, body: JSONObject? = null) = request("client.php", action, body)
    suspend fun admin(action: String, body: JSONObject? = null) = request("admin.php", action, body)
}
