@file: JvmName("FilesHelper")

package `in`.daram.mediasync

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Environment
import android.os.storage.StorageManager
import android.util.Log
import androidx.core.app.ActivityCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

fun requestPermissions(activity: Activity) {
    ActivityCompat.requestPermissions(activity, arrayOf(android.Manifest.permission.READ_MEDIA_AUDIO), 0)
}

fun checkPermissions(activity: Activity): Boolean {
    return ActivityCompat.checkSelfPermission(
        activity,
        android.Manifest.permission.READ_MEDIA_AUDIO
    ) == PackageManager.PERMISSION_GRANTED
}

fun getMusicFolderPath(context: Context): String {
    val storageService = (context.getSystemService(Context.STORAGE_SERVICE) as StorageManager)
    val storageVolumes = storageService.storageVolumes

    storageVolumes.sortBy { volume ->
        if (volume.isRemovable && volume.state == Environment.MEDIA_MOUNTED)
            return@sortBy -1
        if (volume.isPrimary)
            return@sortBy 1
        return@sortBy 0
    }

    val selectedVolume = storageVolumes.first()
    if (selectedVolume.isPrimary) {
        Log.i("MediaSync", "No SDCard. Selected Primary Storage")
        return "/storage/self/primary/Music"
    }

    val uuid = selectedVolume.uuid
    Log.i("MediaSync", "SDCard: \"$uuid\"")
    return "/storage/$uuid/Music"
}

fun getMusicFolderFiles(context: Context): Array<String> {
    val path = getMusicFolderPath(context)
    val root = File(path)
    val result = ArrayList<String>(128)
    enumerateFolderFiles(root, result)

    val count = result.size
    Log.i("MediaSync", "Total Storage Music file count: $count")
    return result.toTypedArray()
}

private fun enumerateFolderFiles(root: File, result: ArrayList<String>) {
    val fileList = root.listFiles()
    if (fileList == null || fileList.size == 0) {
        return
    }

    for (file in fileList) {
        if (file.isDirectory) {
            enumerateFolderFiles(file, result)
        } else if (file.isFile) {
            val valid = file.path.endsWith(".mp3") || file.path.endsWith(".m4a") ||
                    file.path.endsWith(".flac") || file.path.endsWith(".alac") ||
                    file.path.endsWith(".wma") || file.path.endsWith(".mka") ||
                    file.path.endsWith(".opus") || file.path.endsWith(".ogg") ||
                    file.path.endsWith(".wav") || file.path.endsWith(".aiff") ||
                    file.path.endsWith(".aac")

            if (valid) {
                result.add(file.absolutePath)
            }
        }
    }
}

/** 절대경로 목록을 [root] 기준 상대경로로 변환한다. */
fun toRelativePaths(root: String, files: Array<String>): Map<String, String> {
    val prefixLength = root.length + (if (root.endsWith('/')) 0 else 1)
    return files.associateBy { it.substring(prefixLength) }
}

fun deleteFile(file: String): Boolean {
    val fileObj = File(file)
    if (!fileObj.isFile)
        return true

    return try {
        fileObj.delete()
    } catch (ex: Exception) {
        Log.e("MediaSync", "File remove failed: $file", ex)
        false
    }
}

suspend fun deleteFileAsync(file: String): Boolean {
    return withContext(Dispatchers.IO) { deleteFile(file) }
}
