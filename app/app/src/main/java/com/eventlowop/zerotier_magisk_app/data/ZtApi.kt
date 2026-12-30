package com.eventlowop.zerotier_magisk_app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import android.system.Os
import android.system.OsConstants

sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>
    data object NoToken : ApiResult<Nothing>
    data object Unreachable : ApiResult<Nothing>
    data class HttpError(val code: Int) : ApiResult<Nothing>
}

/** Only talks to the daemon's loopback HTTP API; never exposes a proxy or redirect fallback. */
class ZtApi(private val home: File) {
    private val base = URL("http://127.0.0.1:9993")

    private fun token(): String? = try {
        File(home, "run/authtoken").readText().trim().takeIf { it.isNotEmpty() && it.length <= 256 }
    } catch (_: IOException) {
        null
    }

    suspend fun request(method: String, path: String, body: String? = null): ApiResult<Any?> =
        withContext(Dispatchers.IO) {
            val secret = token() ?: return@withContext ApiResult.NoToken
            val conn = try {
                // URL.openConnection() uses the base URL's path; resolve the
                // requested API path instead of issuing every request to "/".
                URL(base, path).openConnection() as HttpURLConnection
            } catch (_: IOException) {
                return@withContext ApiResult.Unreachable
            }
            try {
                conn.requestMethod = method
                conn.connectTimeout = 2500
                conn.readTimeout = 3000
                conn.instanceFollowRedirects = false
                conn.useCaches = false
                conn.setRequestProperty("X-ZT1-Auth", secret)
                conn.setRequestProperty("Accept", "application/json")
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(body.toByteArray()) }
                }
                val code = conn.responseCode
                if (code !in 200..299) return@withContext ApiResult.HttpError(code)
                val text = (if (code == 204) null else conn.inputStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (text.isBlank()) return@withContext ApiResult.Success(null)
                ApiResult.Success(parseJson(text))
            } catch (_: IOException) {
                ApiResult.Unreachable
            } catch (_: org.json.JSONException) {
                ApiResult.HttpError(conn.responseCode.coerceAtLeast(0))
            } finally {
                conn.disconnect()
            }
        }

    private fun parseJson(text: String): Any? {
        val trimmed = text.trimStart()
        return if (trimmed.startsWith("[")) {
            val list = JSONArray(trimmed)
            List(list.length()) { index -> jsonValue(list.get(index)) }
        } else {
            val obj = JSONObject(trimmed)
            obj.keys().asSequence().associateWith { key -> jsonValue(obj.get(key)) }
        }
    }

    private fun jsonValue(value: Any?): Any? = when (value) {
        null, JSONObject.NULL -> null
        is JSONObject -> value.keys().asSequence().associateWith { jsonValue(value.get(it)) }
        is JSONArray -> List(value.length()) { jsonValue(value.get(it)) }
        else -> value
    }

    suspend fun command(command: String): Boolean = withContext(Dispatchers.IO) {
        val pipe = File(home, "run/pipe")
        return@withContext try {
            val attrs = java.nio.file.Files.readAttributes(pipe.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java)
            val run = File(home.canonicalPath, "run")
            if (pipe.canonicalFile.parentFile != run) return@withContext false
            // magisk/service.sh uses `touch`: the real module command channel
            // is an app-private regular file. FIFO is kept for compatibility.
            if (!attrs.isRegularFile && !attrs.isOther) return@withContext false
            val fd = if (attrs.isRegularFile) {
                Os.open(pipe.path, OsConstants.O_WRONLY or OsConstants.O_TRUNC or OsConstants.O_CLOEXEC, 0)
            } else {
                // FIFO write blocks without a reader. O_NONBLOCK fails fast
                // instead of leaving an ambiguous, half-delivered command.
                Os.open(pipe.path, OsConstants.O_WRONLY or OsConstants.O_NONBLOCK or OsConstants.O_CLOEXEC, 0)
            }
            FileOutputStream(fd).use { output ->
                val bytes = (command + "\n").toByteArray(Charsets.US_ASCII)
                val channel = output.channel
                var offset = 0
                while (offset < bytes.size) {
                    // Small commands fit in one write to either channel type.
                    val count = channel.write(java.nio.ByteBuffer.wrap(bytes, offset, bytes.size - offset))
                    if (count <= 0) return@withContext false
                    offset += count
                }
                true
            }
        } catch (_: IOException) {
            false
        } catch (_: android.system.ErrnoException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
