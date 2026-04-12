package `in`.daram.mediasync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : ComponentActivity(), View.OnClickListener {
    private lateinit var editHost: EditText
    private lateinit var editUsername: EditText
    private lateinit var editPassword: EditText

    private lateinit var progress: ProgressBar
    private lateinit var textNotice: TextView
    private lateinit var textFile: TextView
    private lateinit var buttonSync: Button

    private lateinit var sharedPreferences: SharedPreferences

    private val syncReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == SyncService.ACTION_SYNC_PROGRESS) {
                val notice = intent.getStringExtra(SyncService.EXTRA_NOTICE) ?: ""
                val file = intent.getStringExtra(SyncService.EXTRA_FILE) ?: ""
                val progressVal = intent.getIntExtra(SyncService.EXTRA_PROGRESS, 0)
                val maxVal = intent.getIntExtra(SyncService.EXTRA_MAX, 0)
                val indeterminate = intent.getBooleanExtra(SyncService.EXTRA_INDETERMINATE, false)
                val stateOn = intent.hasExtra(SyncService.EXTRA_STATE_ON) && intent.getBooleanExtra(SyncService.EXTRA_STATE_ON, true)

                textNotice.text = notice
                textFile.text = file
                progress.isIndeterminate = indeterminate
                progress.max = maxVal
                progress.progress = progressVal

                if (intent.hasExtra(SyncService.EXTRA_STATE_ON)) {
                    setState(stateOn)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        sharedPreferences = getPreferences(Context.MODE_PRIVATE)

        requestPermissions(this)

        setContentView(R.layout.main_layout)

        val mainView = findViewById<View>(R.id.main)
        ViewCompat.setOnApplyWindowInsetsListener(mainView) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        editHost = findViewById(R.id.edit_host)
        editUsername = findViewById(R.id.edit_username)
        editPassword = findViewById(R.id.edit_password)

        progress = findViewById(R.id.progress)
        textNotice = findViewById(R.id.text_notice)
        textFile = findViewById(R.id.text_file)
        buttonSync = findViewById(R.id.sync_button)

        progress.min = 0
        progress.max = 1
        progress.progress = 0
        progress.isIndeterminate = false

        val savedHost = sharedPreferences.getString("HOST", null)
        if (savedHost != null) {
            editHost.text.clear()
            editHost.text.insert(0, savedHost)
        }

        val savedUsername = sharedPreferences.getString("USERNAME", null)
        if (savedUsername != null) {
            editUsername.text.insert(0, savedUsername)
        }

        val savedPassword = sharedPreferences.getString("PASSWORD", null)
        if (savedPassword != null) {
            editPassword.text.insert(0, savedPassword)
        }

        buttonSync.setOnClickListener(this)

        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(SyncService.ACTION_SYNC_PROGRESS)
        registerReceiver(syncReceiver, filter, RECEIVER_NOT_EXPORTED)
    }

    override fun onStop() {
        super.onStop()
        unregisterReceiver(syncReceiver)
    }

    override fun onClick(view: View?) {
        if (view != buttonSync)
            return

        if (!checkPermissions(this)) {
            textNotice.text = getString(R.string.notice_failed_because_no_permission)
            return
        }

        setState(false)
        progress.progress = 0
        progress.isIndeterminate = true

        textNotice.text = getString(R.string.notice_initializing)
        textFile.text = ""

        val hostText = editHost.text.toString()
        val usernameText = editUsername.text.toString()
        val passwordText = editPassword.text.toString()

        with (sharedPreferences.edit()) {
            putString("HOST", hostText)
            putString("USERNAME", usernameText)
            putString("PASSWORD", passwordText)
            apply()
        }

        val intent = Intent(this, SyncService::class.java).apply {
            action = SyncService.ACTION_START_SYNC
            putExtra(SyncService.EXTRA_HOST, hostText)
            putExtra(SyncService.EXTRA_USERNAME, usernameText)
            putExtra(SyncService.EXTRA_PASSWORD, passwordText)
        }

        startForegroundService(intent)
    }

    private fun setState(on: Boolean) {
        editHost.isEnabled = on
        editUsername.isEnabled = on
        editPassword.isEnabled = on
        buttonSync.isEnabled = on
    }
}