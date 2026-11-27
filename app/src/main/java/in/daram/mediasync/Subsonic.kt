package `in`.daram.mediasync

import android.net.Uri
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom

data class Playlist(val id: String, val name: String, val songCount: Int)

/** @param path 서버 라이브러리 기준 상대경로 (구분자 '/') */
data class Track(val id: String, val path: String)

private const val API_VERSION = "1.16.1"
private const val CLIENT_NAME = "MediaSync"
private val random = SecureRandom()

private fun md5Hex(input: String): String =
    MessageDigest.getInstance("MD5").digest(input.toByteArray()).joinToString("") { "%02x".format(it) }

private fun buildUrl(host: String, username: String, password: String, method: String, params: Map<String, String> = emptyMap()): URL {
    val salt = ByteArray(8).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
    val builder = Uri.parse(host.trim().trimEnd('/')).buildUpon()
        .appendPath("rest")
        .appendPath(method)
        .appendQueryParameter("u", username)
        .appendQueryParameter("t", md5Hex(password + salt))
        .appendQueryParameter("s", salt)
        .appendQueryParameter("v", API_VERSION)
        .appendQueryParameter("c", CLIENT_NAME)
        .appendQueryParameter("f", "json")
    for ((k, v) in params)
        builder.appendQueryParameter(k, v)
    return URL(builder.build().toString())
}

private fun open(url: URL): HttpURLConnection {
    val connection = url.openConnection() as HttpURLConnection
    connection.requestMethod = "GET"
    connection.connectTimeout = 15_000
    connection.readTimeout = 30_000
    return connection
}

private fun requestJson(host: String, username: String, password: String, method: String, params: Map<String, String> = emptyMap()): JSONObject {
    val connection = open(buildUrl(host, username, password, method, params))
    try {
        if (connection.responseCode != 200)
            throw IOException("HTTP ${connection.responseCode}")

        val text = connection.inputStream.bufferedReader().use { it.readText() }
        val response = JSONObject(text).getJSONObject("subsonic-response")
        if (response.optString("status") != "ok") {
            val message = response.optJSONObject("error")?.optString("message") ?: "Unknown error"
            throw IOException(message)
        }
        return response
    } finally {
        connection.disconnect()
    }
}

fun fetchPlaylists(host: String, username: String, password: String): List<Playlist> {
    val array = requestJson(host, username, password, "getPlaylists")
        .optJSONObject("playlists")?.optJSONArray("playlist") ?: return emptyList()

    return (0 until array.length()).map {
        val item = array.getJSONObject(it)
        Playlist(item.getString("id"), item.optString("name"), item.optInt("songCount"))
    }
}

fun fetchPlaylistTracks(host: String, username: String, password: String, playlistId: String): List<Track> {
    val array = requestJson(host, username, password, "getPlaylist", mapOf("id" to playlistId))
        .getJSONObject("playlist").optJSONArray("entry") ?: return emptyList()

    val tracks = ArrayList<Track>(array.length())
    for (i in 0 until array.length()) {
        val entry = array.getJSONObject(i)
        val path = sanitizeRelativePath(entry.optString("path"))
        if (path == null) {
            Log.w("MediaSync", "Skip track without usable path: ${entry.optString("id")}")
            continue
        }
        tracks.add(Track(entry.getString("id"), path))
    }

    Log.i("MediaSync", "Playlist track count: ${tracks.size}")
    return tracks
}

private fun sanitizeRelativePath(raw: String): String? {
    val path = raw.replace('\\', '/').trim('/')
    if (path.isEmpty())
        return null
    if (path.split('/').any { it == ".." || it.isEmpty() })
        return null
    return path
}

/** 원본 파일을 [targetDir]/[Track.path] 로 저장한다. 임시 파일로 받은 뒤 이름을 바꿔 중도 실패 시 잘린 파일이 남지 않게 한다. */
fun downloadTrack(host: String, username: String, password: String, track: Track, targetDir: String): Boolean {
    val connection = open(buildUrl(host, username, password, "download", mapOf("id" to track.id)))
    try {
        if (connection.responseCode != 200)
            return false

        val localFile = File(targetDir, track.path)
        localFile.parentFile?.mkdirs()
        val partFile = File(localFile.path + ".part")

        val size = connection.inputStream.use { input ->
            partFile.outputStream().use { output -> input.copyTo(output) }
        }
        if (size == 0L) {
            partFile.delete()
            return false
        }

        localFile.delete()
        if (!partFile.renameTo(localFile)) {
            partFile.delete()
            return false
        }
        return true
    } catch (e: IOException) {
        Log.e("MediaSync", "Download failed: ${track.path}", e)
        File(targetDir, track.path + ".part").delete()
        return false
    } finally {
        connection.disconnect()
    }
}
