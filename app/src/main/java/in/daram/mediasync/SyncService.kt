package `in`.daram.mediasync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import `in`.daram.mediasync.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SyncService : Service() {
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    companion object {
        const val CHANNEL_ID = "SyncServiceChannel"
        const val NOTIFICATION_ID = 1
        
        const val ACTION_START_SYNC = "ACTION_START_SYNC"
        const val EXTRA_HOST = "EXTRA_HOST"
        const val EXTRA_USERNAME = "EXTRA_USERNAME"
        const val EXTRA_PASSWORD = "EXTRA_PASSWORD"
        
        const val ACTION_SYNC_PROGRESS = "ACTION_SYNC_PROGRESS"
        const val EXTRA_NOTICE = "EXTRA_NOTICE"
        const val EXTRA_FILE = "EXTRA_FILE"
        const val EXTRA_PROGRESS = "EXTRA_PROGRESS"
        const val EXTRA_MAX = "EXTRA_MAX"
        const val EXTRA_INDETERMINATE = "EXTRA_INDETERMINATE"
        const val EXTRA_STATE_ON = "EXTRA_STATE_ON"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_START_SYNC) {
            val host = intent.getStringExtra(EXTRA_HOST) ?: ""
            val username = intent.getStringExtra(EXTRA_USERNAME) ?: ""
            val password = intent.getStringExtra(EXTRA_PASSWORD) ?: ""

            startForegroundServiceWithNotification()
            startSync(host, username, password)
        }
        return START_NOT_STICKY
    }

    private fun startForegroundServiceWithNotification() {
        val notification = createNotification(getString(R.string.notice_initializing), "")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is android.app.ForegroundServiceStartNotAllowedException) {
                Log.e("MediaSync", "Foreground service start not allowed", e)
            } else {
                Log.e("MediaSync", "Error starting foreground service", e)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Sync Service Channel",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    private fun createNotification(title: String, text: String, progress: Int = 0, max: Int = 0, indeterminate: Boolean = true): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setProgress(max, progress, indeterminate)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(title: String, text: String, progress: Int = 0, max: Int = 0, indeterminate: Boolean = true) {
        val notification = createNotification(title, text, progress, max, indeterminate)
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun sendProgressBroadcast(notice: String, file: String = "", progress: Int = 0, max: Int = 0, indeterminate: Boolean = false, stateOn: Boolean? = null) {
        val intent = Intent(ACTION_SYNC_PROGRESS).apply {
            setPackage(packageName)
            putExtra(EXTRA_NOTICE, notice)
            putExtra(EXTRA_FILE, file)
            putExtra(EXTRA_PROGRESS, progress)
            putExtra(EXTRA_MAX, max)
            putExtra(EXTRA_INDETERMINATE, indeterminate)
            stateOn?.let { putExtra(EXTRA_STATE_ON, it) }
        }
        sendBroadcast(intent)
    }

    private fun startSync(hostText: String, usernameText: String, passwordText: String) {
        serviceScope.launch {
            try {
                sendProgressBroadcast(getString(R.string.notice_connecting_to_host))
                updateNotification(getString(R.string.notice_connecting_to_host), "")

                val connection = connectToMusicListFileAsync(hostText, usernameText, passwordText)
                if (connection == null) {
                    val msg = getString(R.string.notice_failed_connect_to_host)
                    sendProgressBroadcast(msg, stateOn = true)
                    updateNotification(msg, "", indeterminate = false)
                    stopForeground(STOP_FOREGROUND_DETACH)
                    stopSelf()
                    return@launch
                }

                sendProgressBroadcast(getString(R.string.notice_receiving_filelist), indeterminate = true)
                updateNotification(getString(R.string.notice_receiving_filelist), "")
                
                val m3u8List = downloadMusicListFileAsync(hostText, connection)
                if (m3u8List.isEmpty()) {
                    val msg = getString(R.string.notice_failed_download_playlist)
                    sendProgressBroadcast(msg, stateOn = true)
                    updateNotification(msg, "", indeterminate = false)
                    stopForeground(STOP_FOREGROUND_DETACH)
                    stopSelf()
                    return@launch
                }

                sendProgressBroadcast(getString(R.string.notice_compare_to_filelist), indeterminate = true)
                updateNotification(getString(R.string.notice_compare_to_filelist), "")
                
                val musicDirPath = getMusicFolderPath(this@SyncService)
                val fileList = getMusicFolderFiles(this@SyncService)

                Log.i("MediaSync", "Compare File list for delete local storage...")
                val deleteList = compareFileListAsync(musicDirPath, fileList, hostText, m3u8List)
                Log.i("MediaSync", "Compare File list for download from network...")
                val downloadList = compareFileListAsync(hostText, m3u8List, musicDirPath, fileList)

                val noticeDelete = getString(R.string.notice_delete_files)
                sendProgressBroadcast(noticeDelete, progress = 0, max = deleteList.size, indeterminate = false)
                updateNotification(noticeDelete, "", 0, deleteList.size, false)
                
                var currentProgress = 0
                for (file in deleteList) {
                    sendProgressBroadcast(noticeDelete, file, currentProgress, deleteList.size, false)
                    updateNotification(noticeDelete, file, currentProgress, deleteList.size, false)
                    
                    Log.i("MediaSync", "Trying to delete file: $file")
                    val succeed = deleteFileAsync(file)
                    if (succeed) {
                        Log.i("MediaSync", "SUCCEED")
                    } else {
                        Log.e("MediaSync", "FAILED")
                    }
                    currentProgress++
                }

                val noticeDownload = getString(R.string.notice_downloading_files)
                sendProgressBroadcast(noticeDownload, progress = 0, max = downloadList.size, indeterminate = false)
                updateNotification(noticeDownload, "", 0, downloadList.size, false)
                
                currentProgress = 0
                for (file in downloadList) {
                    sendProgressBroadcast(noticeDownload, file, currentProgress, downloadList.size, false)
                    updateNotification(noticeDownload, file, currentProgress, downloadList.size, false)
                    
                    Log.i("MediaSync", "Trying to download file: $file")
                    downloadMusicFileAsync(hostText, usernameText, passwordText, file, musicDirPath)
                    currentProgress++
                }

                Log.i("MediaSync", "Done.")
                val noticeDone = getString(R.string.notice_done)
                sendProgressBroadcast(noticeDone, stateOn = true)
                updateNotification(noticeDone, "", indeterminate = false)

            } catch (e: Exception) {
                Log.e("MediaSync", "Error during sync", e)
                sendProgressBroadcast("Error: ${e.message}", stateOn = true)
            } finally {
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
    }
}
