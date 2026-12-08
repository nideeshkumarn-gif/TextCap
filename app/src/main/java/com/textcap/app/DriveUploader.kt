package com.textcap.app

import android.app.Activity
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Uploads files into a "TextCap Histories" folder in the user's Google Drive.
 * Uses the drive.file permission: the app can only see files it created itself.
 */
object DriveUploader {
    const val FOLDER_NAME = "TextCap Histories"
    private const val SCOPE = "https://www.googleapis.com/auth/drive.file"

    private val request: AuthorizationRequest =
        AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()

    /** Returns a result that either has an access token or needs the user to approve (hasResolution). */
    suspend fun authorize(activity: Activity): AuthorizationResult = suspendCancellableCoroutine { cont ->
        Identity.getAuthorizationClient(activity).authorize(request)
            .addOnSuccessListener { cont.resume(it) }
            .addOnFailureListener { cont.resumeWithException(it) }
    }

    suspend fun upload(ctx: Context, token: String, fileName: String, mime: String, bytes: ByteArray) =
        withContext(Dispatchers.IO) {
            val prefs = AppPrefs(ctx)
            var folder = prefs.driveFolderId
            if (folder.isBlank() || !exists(token, folder)) {
                folder = findFolder(token) ?: createFolder(token)
                prefs.driveFolderId = folder
            }
            val boundary = "textcap" + System.currentTimeMillis()
            val meta = JSONObject().put("name", fileName).put("parents", org.json.JSONArray().put(folder))
            val body = ByteArrayOutputStream().apply {
                write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n".toByteArray())
                write("--$boundary\r\nContent-Type: $mime\r\n\r\n".toByteArray())
                write(bytes)
                write("\r\n--$boundary--\r\n".toByteArray())
            }.toByteArray()
            request(
                "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id",
                "POST", token, "multipart/related; boundary=$boundary", body
            )
        }

    private fun exists(token: String, id: String): Boolean = runCatching {
        val r = JSONObject(request("https://www.googleapis.com/drive/v3/files/$id?fields=id,trashed", "GET", token))
        !r.optBoolean("trashed", false)
    }.getOrDefault(false)

    private fun findFolder(token: String): String? {
        val q = URLEncoder.encode(
            "name='$FOLDER_NAME' and mimeType='application/vnd.google-apps.folder' and trashed=false", "UTF-8"
        )
        val r = JSONObject(request("https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id)", "GET", token))
        val files = r.optJSONArray("files") ?: return null
        return if (files.length() > 0) files.getJSONObject(0).getString("id") else null
    }

    private fun createFolder(token: String): String {
        val meta = JSONObject().put("name", FOLDER_NAME).put("mimeType", "application/vnd.google-apps.folder")
        val r = request(
            "https://www.googleapis.com/drive/v3/files?fields=id", "POST", token,
            "application/json; charset=UTF-8", meta.toString().toByteArray()
        )
        return JSONObject(r).getString("id")
    }

    private fun request(url: String, method: String, token: String, type: String? = null, body: ByteArray? = null): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 20_000
            c.readTimeout = 60_000
            c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", type)
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault(text.take(200))
                throw IOException("Drive ($code): $msg")
            }
            return text
        } finally {
            c.disconnect()
        }
    }
}
