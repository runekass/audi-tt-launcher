package no.kasseth.ttlauncher.core.net

import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One web request: GET without a [body], POST with one. Header values are never logged. */
data class HttpRequest(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
    val timeoutMs: Int = 6_000,
)

/** The answer's status [code] and its text, also for errors such as 403, whose text says why. */
data class HttpAnswer(val code: Int, val text: String)

/**
 * Sends [request] and returns the answer, or null when nothing came back: no network, a timeout, or the
 * connection failing. Like the app's `fetchText`, with the status code kept and a body for POST.
 */
suspend fun httpCall(request: HttpRequest): HttpAnswer? = withContext(Dispatchers.IO) {
    try {
        val connection = URL(request.url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = request.timeoutMs
            connection.readTimeout = request.timeoutMs
            connection.setRequestProperty("Accept", "application/json")
            request.headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (request.body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(request.body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            HttpAnswer(code, text)
        } finally {
            connection.disconnect()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
